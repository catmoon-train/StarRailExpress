package io.wifi.starrailexpress.game.modes.doors.container;

import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerMoodComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.content.block.CabinetBlock;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.modes.doors.DoorCombatManager;
import io.wifi.starrailexpress.game.modes.doors.DoorScalingProfile;
import io.wifi.starrailexpress.game.modes.doors.SREDoorGameMode;
import io.wifi.starrailexpress.game.modes.doors.item.DoorItems;
import io.wifi.starrailexpress.game.modes.doors.killer.DoorKillerRoles;
import io.wifi.starrailexpress.game.modes.doors.killer.DoorKillerType;
import io.wifi.starrailexpress.game.modes.doors.map.DoorMapManager;
import io.wifi.starrailexpress.game.modes.doors.map.DoorRoomInstance;
import io.wifi.starrailexpress.game.modes.doors.network.DoorStateS2CPayload;
import io.wifi.starrailexpress.util.SREItemUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.init.FunnyItems;

import java.util.*;

/**
 * 双类柜体与床底掩体系统：
 * 1. 高大躲藏衣柜（Wardrobe）：非潜行右键躲入/走出，24/32人局支持双人挤柜（幽闭惩罚加快），潜行右键搜刮暗格
 * 2. 酒店床铺（Under-Bed）：潜行右键可钻入床底躲藏，非潜行右键保持原版睡床恢复心情
 * 3. 搜刮抽屉（Drawer）：按玩家分档支持多人次搜刮（首翻满奖+后续队友保底金币/回SAN+未开锁房钥匙兜底）
 */
public final class DoorClosetManager {
    private static final int[] GOLD_AMOUNTS = {5, 10, 15, 25, 50, 100};
    private static final int[] GOLD_WEIGHTS = {35, 30, 15, 12, 6, 2};
    private static final int CLAUSTROPHOBIA_START_TICKS = 10 * 20;
    private static final int FORCE_EJECT_TICKS = 18 * 20;
    private static final int CROWDED_CLAUSTROPHOBIA_START_TICKS = 7 * 20;
    private static final int CROWDED_FORCE_EJECT_TICKS = 14 * 20;
    public static final long EXIT_DEBOUNCE_TICKS = 10L;

    public static boolean shouldIgnoreExitClick(long enteredTick, long nowTick) {
        return nowTick - enteredTick < EXIT_DEBOUNCE_TICKS;
    }

    public static Vec3 computeWardrobeInsidePos(BlockPos base, Direction roomFacing) {
        Direction dir = roomFacing != null ? roomFacing : Direction.NORTH;
        return new Vec3(
                base.getX() + 0.5 - dir.getStepX() * 0.12,
                base.getY() + 0.02,
                base.getZ() + 0.5 - dir.getStepZ() * 0.12
        );
    }

    private record HidingState(
            int roomNumber,
            BlockPos spotPos,
            double insideX,
            double insideY,
            double insideZ,
            double exitX,
            double exitY,
            double exitZ,
            long enteredTick,
            boolean underBed
    ) {
    }

    private record AmbushState(
            int roomNumber,
            BlockPos wardrobePos,
            double insideX,
            double insideY,
            double insideZ,
            double exitX,
            double exitY,
            double exitZ,
            long enteredTick
    ) {
    }

    private final Map<UUID, HidingState> hidingPlayers = new HashMap<>();
    private final Map<UUID, AmbushState> ambushingHideKillers = new HashMap<>();
    private final Set<UUID> waitingShiftRelease = new HashSet<>();
    private final Map<UUID, Long> closetBanUntil = new HashMap<>();
    private final Map<BlockPos, Long> scheduledClosetCloseTicks = new HashMap<>();

    public void clear() {
        hidingPlayers.clear();
        ambushingHideKillers.clear();
        waitingShiftRelease.clear();
        closetBanUntil.clear();
        scheduledClosetCloseTicks.clear();
    }

    public boolean isHiding(UUID uuid) {
        return uuid != null && hidingPlayers.containsKey(uuid);
    }

    public boolean isHideKillerAmbushing(UUID uuid) {
        return uuid != null && ambushingHideKillers.containsKey(uuid);
    }

    public InteractionResult handleBlockUse(ServerLevel level, ServerPlayer player, BlockPos pos,
                                            DoorMapManager mapManager, SREGameWorldComponent game) {
        DoorRoomInstance room = mapManager.findRoomAt(pos);
        if (room == null) {
            return InteractionResult.PASS;
        }
        boolean isKiller = DoorKillerRoles.isDoorKiller(game.getRole(player));
        DoorScalingProfile profile = mapManager.getScalingProfile();

        // 已在躲藏中或潜柜伏击中点击衣柜/床位，防抖后主动走出
        HidingState existingHide = hidingPlayers.get(player.getUUID());
        if (existingHide != null) {
            if (shouldIgnoreExitClick(existingHide.enteredTick(), level.getGameTime())) {
                return InteractionResult.CONSUME;
            }
            exitWardrobe(level, player, false);
            return InteractionResult.CONSUME;
        }
        AmbushState existingAmbush = ambushingHideKillers.get(player.getUUID());
        if (existingAmbush != null) {
            if (shouldIgnoreExitClick(existingAmbush.enteredTick(), level.getGameTime())) {
                return InteractionResult.CONSUME;
            }
            exitHideKillerAmbush(level, player);
            return InteractionResult.CONSUME;
        }

        // 1. 高大躲藏衣柜判定（点击上下两格任一格都识别）
        BlockPos wardrobeBase = resolveWardrobeBase(room, pos);
        if (wardrobeBase != null) {
            if (isKiller) {
                SREDoorGameMode doorMode = game.getGameMode() instanceof SREDoorGameMode dm ? dm : null;
                if (doorMode != null
                        && doorMode.getKillerDirector().getKillerType(player.getUUID()) == DoorKillerType.HIDE
                        && doorMode.getKillerDirector().isInDirectorPhase(player.getUUID())) {
                    return enterHideKillerAmbush(level, player, room, wardrobeBase);
                }
                return InteractionResult.FAIL;
            }
            if (player.isShiftKeyDown()) {
                return searchWardrobeStash(level, player, room, wardrobeBase, profile);
            }
            return enterWardrobe(level, player, room, wardrobeBase, profile, game);
        }

        // 2. 酒店床底躲藏（潜行右键钻床底；非潜行透传给原版睡觉任务）
        if (room.bedHidePositions.contains(pos) && player.isShiftKeyDown()) {
            if (isKiller) {
                return InteractionResult.FAIL;
            }
            BlockPos bedKey = resolveCanonicalBedPos(room, pos);
            return enterUnderBed(level, player, room, bedKey, pos);
        }

        // 3. 搜刮储物柜/抽屉
        if (room.drawerPositions.contains(pos)) {
            if (isKiller) {
                return InteractionResult.FAIL;
            }
            return searchDrawer(level, player, room, pos, profile);
        }

        return InteractionResult.PASS;
    }

    private static BlockPos resolveWardrobeBase(DoorRoomInstance room, BlockPos clicked) {
        if (room.wardrobePositions.contains(clicked)) {
            return clicked;
        }
        BlockPos below = clicked.below();
        if (room.wardrobePositions.contains(below)) {
            return below;
        }
        return null;
    }

    private static BlockPos resolveCanonicalBedPos(DoorRoomInstance room, BlockPos clicked) {
        BlockPos best = clicked;
        for (Direction d : Direction.Plane.HORIZONTAL) {
            BlockPos neighbor = clicked.relative(d);
            if (room.bedHidePositions.contains(neighbor)) {
                if (neighbor.getX() < best.getX()
                        || (neighbor.getX() == best.getX() && neighbor.getZ() < best.getZ())) {
                    best = neighbor;
                }
            }
        }
        return best;
    }

    private InteractionResult enterWardrobe(ServerLevel level, ServerPlayer player,
                                          DoorRoomInstance room, BlockPos wardrobeBase,
                                          DoorScalingProfile profile, SREGameWorldComponent game) {
        UUID uuid = player.getUUID();
        long now = level.getGameTime();

        // 若衣柜内正潜伏着 Hide 柜魔猎手，立即触发破柜伏击惊吓！
        UUID ambusherId = room.ambushingHideKillers.get(wardrobeBase);
        if (ambusherId != null) {
            ServerPlayer hideKiller = level.getServer().getPlayerList().getPlayer(ambusherId);
            SREDoorGameMode doorMode = game.getGameMode() instanceof SREDoorGameMode dm ? dm : null;
            exitHideKillerAmbush(level, hideKiller);
            setWardrobeOpen(level, wardrobeBase, true);
            scheduledClosetCloseTicks.put(wardrobeBase, now + 40L);
            room.wardrobeLockedUntil.put(wardrobeBase, now + 120L);
            closetBanUntil.put(uuid, now + 80L);
            level.sendParticles(ParticleTypes.EXPLOSION, wardrobeBase.getX() + 0.5, wardrobeBase.getY() + 1.1, wardrobeBase.getZ() + 0.5,
                    2, 0.2, 0.3, 0.2, 0.0);
            level.playSound(null, wardrobeBase, SoundEvents.ZOMBIE_BREAK_WOODEN_DOOR, SoundSource.HOSTILE, 1.2F, 0.85F);
            if (doorMode != null) {
                DoorCombatManager.damageSurvivor(doorMode, player, 8.0f, hideKiller,
                        ResourceLocation.fromNamespaceAndPath("starrailexpress", "door_hide"));
                SREPlayerMoodComponent.KEY.get(player).addMood(-0.20f);
                doorMode.sendClientAlert(player, DoorStateS2CPayload.ALERT_CLOSET_AMBUSH, 40);
                if (hideKiller != null && GameUtils.isPlayerAliveAndSurvival(hideKiller)) {
                    DoorMapManager map = SREDoorGameMode.activeMapManager();
                    if (map != null) {
                        doorMode.getKillerDirector().triggerHideClosetAmbushManifest(level, doorMode, map, hideKiller);
                    }
                    hideKiller.displayClientMessage(Component.translatable("message.sre.door_mode.hide_ambush_hit", player.getName())
                            .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), true);
                }
            }
            return InteractionResult.CONSUME;
        }

        Long bannedUntil = closetBanUntil.get(uuid);
        if (bannedUntil != null && now < bannedUntil) {
            player.displayClientMessage(Component.translatable("message.sre.door_mode.closet.cooldown")
                    .withStyle(ChatFormatting.RED), true);
            return InteractionResult.CONSUME;
        }

        Long lockedUntil = room.wardrobeLockedUntil.get(wardrobeBase);
        if (lockedUntil != null && now < lockedUntil) {
            player.displayClientMessage(Component.translatable("message.sre.door_mode.closet.locked_by_hide")
                    .withStyle(ChatFormatting.DARK_RED), true);
            return InteractionResult.CONSUME;
        }

        Set<UUID> occupants = room.getWardrobeOccupantSet(wardrobeBase);
        int maxCap = Math.max(1, profile.wardrobeCapacity());
        if (!occupants.contains(uuid) && occupants.size() >= maxCap) {
            player.displayClientMessage(Component.translatable("message.sre.door_mode.closet.occupied")
                    .withStyle(ChatFormatting.YELLOW), true);
            return InteractionResult.CONSUME;
        }

        Direction facing = resolveWardrobeFacing(level, room, wardrobeBase);
        Vec3 insidePos = computeWardrobeInsidePos(wardrobeBase, facing);
        double exitX = wardrobeBase.getX() + 0.5 + facing.getStepX() * 1.15;
        double exitY = wardrobeBase.getY();
        double exitZ = wardrobeBase.getZ() + 0.5 + facing.getStepZ() * 1.15;

        boolean shared = !occupants.isEmpty();
        if (shared) {
            for (UUID otherId : occupants) {
                ServerPlayer other = level.getServer().getPlayerList().getPlayer(otherId);
                if (other != null) {
                    other.displayClientMessage(Component.translatable("message.sre.door_mode.closet.crowded")
                            .withStyle(ChatFormatting.GOLD), true);
                }
            }
        }

        occupants.add(uuid);
        waitingShiftRelease.remove(uuid);
        hidingPlayers.put(uuid, new HidingState(
                room.roomNumber, wardrobeBase,
                insidePos.x, insidePos.y, insidePos.z,
                exitX, exitY, exitZ, now, false));
        // 先推开门板 7 ticks 再砰然合上，呈现真实进柜关门动画
        setWardrobeOpen(level, wardrobeBase, true);
        scheduledClosetCloseTicks.put(wardrobeBase, now + 7L);
        level.sendParticles(ParticleTypes.CLOUD, exitX, exitY + 0.8, exitZ, 5, 0.2, 0.3, 0.2, 0.01);

        player.setDeltaMovement(Vec3.ZERO);
        player.hurtMarked = true;
        player.teleportTo(level, insidePos.x, insidePos.y, insidePos.z,
                Set.of(), facing.toYRot(), 0f);
        player.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 40, 0, true, false, false));
        level.playSound(null, wardrobeBase, SoundEvents.WOODEN_DOOR_OPEN, SoundSource.BLOCKS, 0.85F, 1.05F);
        player.displayClientMessage(Component.translatable(shared
                ? "message.sre.door_mode.closet.crowded"
                : "message.sre.door_mode.closet.entered")
                .withStyle(shared ? ChatFormatting.GOLD : ChatFormatting.AQUA), true);
        return InteractionResult.CONSUME;
    }

    private InteractionResult enterUnderBed(ServerLevel level, ServerPlayer player,
                                          DoorRoomInstance room, BlockPos bedKey, BlockPos clickedPos) {
        UUID uuid = player.getUUID();
        long now = level.getGameTime();
        Long bannedUntil = closetBanUntil.get(uuid);
        if (bannedUntil != null && now < bannedUntil) {
            player.displayClientMessage(Component.translatable("message.sre.door_mode.closet.cooldown")
                    .withStyle(ChatFormatting.RED), true);
            return InteractionResult.CONSUME;
        }
        Long lockedUntil = room.wardrobeLockedUntil.get(bedKey);
        if (lockedUntil != null && now < lockedUntil) {
            player.displayClientMessage(Component.translatable("message.sre.door_mode.closet.locked_by_hide")
                    .withStyle(ChatFormatting.DARK_RED), true);
            return InteractionResult.CONSUME;
        }
        UUID existing = room.bedOccupants.get(bedKey);
        if (existing != null && !existing.equals(uuid)) {
            player.displayClientMessage(Component.translatable("message.sre.door_mode.bed.occupied")
                    .withStyle(ChatFormatting.YELLOW), true);
            return InteractionResult.CONSUME;
        }

        double insideX = bedKey.getX() + 0.5;
        double insideY = bedKey.getY() + 0.58;
        double insideZ = bedKey.getZ() + 0.5;
        double exitX = player.getX();
        double exitY = clickedPos.getY() + 0.65;
        double exitZ = player.getZ();

        room.bedOccupants.put(bedKey, uuid);
        // 钻床底需按住潜行触发，需等待松开一次 Shift 再判定潜行退出
        waitingShiftRelease.add(uuid);
        hidingPlayers.put(uuid, new HidingState(
                room.roomNumber, bedKey,
                insideX, insideY, insideZ,
                exitX, exitY, exitZ, now, true));
        player.setDeltaMovement(Vec3.ZERO);
        player.hurtMarked = true;
        player.teleportTo(level, insideX, insideY, insideZ,
                Set.of(), player.getYRot(), player.getXRot());
        player.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 40, 0, true, false, false));
        level.playSound(null, clickedPos, SoundEvents.WOOL_STEP, SoundSource.BLOCKS, 0.85F, 0.8F);
        player.displayClientMessage(Component.translatable("message.sre.door_mode.bed.entered")
                .withStyle(ChatFormatting.AQUA), true);
        return InteractionResult.CONSUME;
    }

    private InteractionResult enterHideKillerAmbush(ServerLevel level, ServerPlayer killer,
                                                    DoorRoomInstance room, BlockPos wardrobeBase) {
        if (!room.getWardrobeOccupantSet(wardrobeBase).isEmpty() || room.ambushingHideKillers.containsKey(wardrobeBase)) {
            killer.displayClientMessage(Component.translatable("message.sre.door_mode.closet.occupied")
                    .withStyle(ChatFormatting.YELLOW), true);
            return InteractionResult.CONSUME;
        }
        Direction facing = resolveWardrobeFacing(level, room, wardrobeBase);
        Vec3 insidePos = computeWardrobeInsidePos(wardrobeBase, facing);
        double exitX = wardrobeBase.getX() + 0.5 + facing.getStepX() * 1.15;
        double exitY = wardrobeBase.getY();
        double exitZ = wardrobeBase.getZ() + 0.5 + facing.getStepZ() * 1.15;

        room.ambushingHideKillers.put(wardrobeBase, killer.getUUID());
        ambushingHideKillers.put(killer.getUUID(),
                new AmbushState(room.roomNumber, wardrobeBase,
                        insidePos.x, insidePos.y, insidePos.z,
                        exitX, exitY, exitZ, level.getGameTime()));
        setWardrobeOpen(level, wardrobeBase, false);
        killer.setDeltaMovement(Vec3.ZERO);
        killer.hurtMarked = true;
        killer.teleportTo(level, insidePos.x, insidePos.y, insidePos.z,
                Set.of(), facing.toYRot(), 0f);
        level.playSound(null, wardrobeBase, SoundEvents.WOODEN_TRAPDOOR_CLOSE, SoundSource.HOSTILE, 0.6F, 0.7F);
        killer.displayClientMessage(Component.translatable("message.sre.door_mode.hide_ambush_entered")
                .withStyle(ChatFormatting.RED), true);
        return InteractionResult.CONSUME;
    }

    public void exitHideKillerAmbush(ServerLevel level, ServerPlayer killer) {
        if (killer == null) return;
        AmbushState st = ambushingHideKillers.remove(killer.getUUID());
        if (st == null) return;
        DoorMapManager map = SREDoorGameMode.activeMapManager();
        if (map != null) {
            DoorRoomInstance room = map.getRoom(st.roomNumber());
            if (room != null) {
                room.ambushingHideKillers.remove(st.wardrobePos(), killer.getUUID());
            }
        }
        killer.teleportTo(level, st.exitX(), st.exitY(), st.exitZ(), Set.of(), killer.getYRot(), killer.getXRot());
    }

    public void burstHideKillerOut(ServerLevel level, SREDoorGameMode mode, DoorMapManager map, ServerPlayer killer) {
        AmbushState st = ambushingHideKillers.get(killer.getUUID());
        BlockPos wPos = st != null ? st.wardrobePos() : killer.blockPosition();
        exitHideKillerAmbush(level, killer);
        setWardrobeOpen(level, wPos, true);
        scheduledClosetCloseTicks.put(wPos, level.getGameTime() + 40L);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, wPos.getX() + 0.5, wPos.getY() + 1.0, wPos.getZ() + 0.5,
                18, 0.4, 0.6, 0.4, 0.05);
        level.playSound(null, wPos, SoundEvents.ZOMBIE_BREAK_WOODEN_DOOR, SoundSource.HOSTILE, 1.2F, 0.85F);
        mode.getKillerDirector().triggerHideClosetAmbushManifest(level, mode, map, killer);
    }

    public void exitWardrobe(ServerLevel level, ServerPlayer player, boolean forced) {
        UUID uuid = player.getUUID();
        waitingShiftRelease.remove(uuid);
        HidingState state = hidingPlayers.remove(uuid);
        if (state == null) {
            return;
        }
        DoorMapManager map = SREDoorGameMode.activeMapManager();
        if (map != null) {
            DoorRoomInstance room = map.getRoom(state.roomNumber());
            if (room != null) {
                if (state.underBed()) {
                    room.bedOccupants.remove(state.spotPos(), uuid);
                } else {
                    Set<UUID> set = room.wardrobeOccupants.get(state.spotPos());
                    if (set != null) {
                        set.remove(uuid);
                    }
                }
            }
        }
        if (!state.underBed()) {
            setWardrobeOpen(level, state.spotPos(), true);
            scheduledClosetCloseTicks.put(state.spotPos(), level.getGameTime() + 12L);
        }
        player.removeEffect(MobEffects.INVISIBILITY);
        player.teleportTo(level, state.exitX(), state.exitY(), state.exitZ(),
                Set.of(), player.getYRot(), player.getXRot());
        level.playSound(null, state.spotPos(),
                state.underBed() ? SoundEvents.WOOL_STEP : SoundEvents.WOODEN_DOOR_OPEN,
                SoundSource.BLOCKS, 0.9F, 1.0F);
        if (forced) {
            closetBanUntil.put(uuid, level.getGameTime() + 100L);
            player.displayClientMessage(Component.translatable("message.sre.door_mode.closet.ejected")
                    .withStyle(ChatFormatting.RED), true);
        }
    }

    /**
     * 柜魔猎手（Hide）引爆附近衣柜与床底掩体，弹出所有人并锁死 8 秒。
     */
    public int blastClosetsNear(ServerLevel level, SREDoorGameMode mode, ServerPlayer hideKiller, DoorMapManager mapManager, int centerRoom) {
        long now = level.getGameTime();
        int affected = 0;
        for (int r = Math.max(1, centerRoom - 1); r <= Math.min(100, centerRoom + 1); r++) {
            DoorRoomInstance room = mapManager.getRoom(r);
            if (room == null) continue;
            for (BlockPos wPos : room.wardrobePositions) {
                room.wardrobeLockedUntil.put(wPos, now + 160L);
                setWardrobeOpen(level, wPos, true);
                scheduledClosetCloseTicks.put(wPos, now + 50L);
                level.sendParticles(ParticleTypes.LARGE_SMOKE, wPos.getX() + 0.5, wPos.getY() + 1.0, wPos.getZ() + 0.5,
                        8, 0.3, 0.5, 0.3, 0.03);
                Set<UUID> occSet = new HashSet<>(room.getWardrobeOccupantSet(wPos));
                for (UUID occupantId : occSet) {
                    if (ejectAndHurt(level, mode, hideKiller, occupantId)) {
                        affected++;
                    }
                }
            }
            for (BlockPos bPos : new ArrayList<>(room.bedOccupants.keySet())) {
                room.wardrobeLockedUntil.put(bPos, now + 160L);
                UUID occupantId = room.bedOccupants.get(bPos);
                if (occupantId != null && ejectAndHurt(level, mode, hideKiller, occupantId)) {
                    affected++;
                }
            }
        }
        return affected;
    }

    private boolean ejectAndHurt(ServerLevel level, SREDoorGameMode mode, ServerPlayer hideKiller, UUID occupantId) {
        ServerPlayer sp = level.getServer().getPlayerList().getPlayer(occupantId);
        if (sp != null && GameUtils.isPlayerAliveAndSurvival(sp)) {
            exitWardrobe(level, sp, true);
            DoorCombatManager.damageSurvivor(mode, sp, 6.0f, hideKiller,
                    ResourceLocation.fromNamespaceAndPath("starrailexpress", "door_hide"));
            SREPlayerMoodComponent.KEY.get(sp).addMood(-0.15f);
            return true;
        }
        return false;
    }

    public void tick(ServerLevel level, SREDoorGameMode mode) {
        long now = level.getGameTime();
        closetBanUntil.entrySet().removeIf(e -> now >= e.getValue());
        Iterator<Map.Entry<BlockPos, Long>> closeIt = scheduledClosetCloseTicks.entrySet().iterator();
        while (closeIt.hasNext()) {
            var ce = closeIt.next();
            if (now >= ce.getValue()) {
                setWardrobeOpen(level, ce.getKey(), false);
                level.playSound(null, ce.getKey(), SoundEvents.WOODEN_DOOR_CLOSE, SoundSource.BLOCKS, 0.75F, 0.95F);
                closeIt.remove();
            }
        }
        // 潜伏在衣柜中的 Hide：按潜行主动离开；每 50 ticks 溢出细微暗红粒子作为博弈破绽
        for (var ae : new ArrayList<>(ambushingHideKillers.entrySet())) {
            ServerPlayer hk = level.getServer().getPlayerList().getPlayer(ae.getKey());
            AmbushState st = ae.getValue();
            if (hk == null || !GameUtils.isPlayerAliveAndSurvival(hk)
                    || (now - st.enteredTick() >= 10 && hk.isShiftKeyDown())) {
                exitHideKillerAmbush(level, hk);
                continue;
            }
            if (hk.distanceToSqr(st.insideX(), st.insideY(), st.insideZ()) > 0.36) {
                hk.setDeltaMovement(Vec3.ZERO);
                hk.hurtMarked = true;
                hk.teleportTo(level, st.insideX(), st.insideY(), st.insideZ(),
                        Set.of(), hk.getYRot(), hk.getXRot());
            }
            if ((now - st.enteredTick()) % 50L == 25L) {
                level.sendParticles(ParticleTypes.CRIMSON_SPORE,
                        st.wardrobePos().getX() + 0.5, st.wardrobePos().getY() + 1.1, st.wardrobePos().getZ() + 0.5,
                        3, 0.3, 0.4, 0.3, 0.01);
            }
        }
        DoorMapManager map = SREDoorGameMode.activeMapManager();

        List<UUID> toExit = new ArrayList<>();
        List<UUID> forcedExit = new ArrayList<>();

        for (var entry : hidingPlayers.entrySet()) {
            UUID uuid = entry.getKey();
            HidingState state = entry.getValue();
            ServerPlayer sp = level.getServer().getPlayerList().getPlayer(uuid);
            if (sp == null || !GameUtils.isPlayerAliveAndSurvival(sp)) {
                toExit.add(uuid);
                continue;
            }
            long heldTicks = now - state.enteredTick();
            if (waitingShiftRelease.contains(uuid)) {
                if (!sp.isShiftKeyDown()) {
                    waitingShiftRelease.remove(uuid);
                }
            } else if (heldTicks >= 8 && sp.isShiftKeyDown()) {
                toExit.add(uuid);
                continue;
            }
            if (heldTicks % 20 == 0) {
                sp.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 30, 0, true, false, false));
            }
            if (sp.distanceToSqr(state.insideX(), state.insideY(), state.insideZ()) > 0.36) {
                sp.setDeltaMovement(Vec3.ZERO);
                sp.hurtMarked = true;
                sp.teleportTo(level, state.insideX(), state.insideY(), state.insideZ(),
                        Set.of(), sp.getYRot(), sp.getXRot());
            }

            boolean crowded = false;
            if (!state.underBed() && map != null) {
                DoorRoomInstance room = map.getRoom(state.roomNumber());
                if (room != null && room.getWardrobeOccupantSet(state.spotPos()).size() >= 2) {
                    crowded = true;
                }
            }
            int warnStart = crowded ? CROWDED_CLAUSTROPHOBIA_START_TICKS : CLAUSTROPHOBIA_START_TICKS;
            int forceLimit = crowded ? CROWDED_FORCE_EJECT_TICKS : FORCE_EJECT_TICKS;

            if (heldTicks >= forceLimit) {
                forcedExit.add(uuid);
            } else if (heldTicks >= warnStart && heldTicks % 20 == 0) {
                SREPlayerMoodComponent.KEY.get(sp).addMood(crowded ? -0.09f : -0.06f);
                sp.playNotifySound(SoundEvents.WARDEN_HEARTBEAT, SoundSource.PLAYERS, 0.7F, crowded ? 1.25F : 1.1F);
                sp.displayClientMessage(Component.translatable("message.sre.door_mode.closet.claustrophobia")
                        .withStyle(ChatFormatting.DARK_RED), true);
            }
        }

        for (UUID id : toExit) {
            ServerPlayer sp = level.getServer().getPlayerList().getPlayer(id);
            if (sp != null) {
                exitWardrobe(level, sp, false);
            } else {
                hidingPlayers.remove(id);
            }
        }
        for (UUID id : forcedExit) {
            ServerPlayer sp = level.getServer().getPlayerList().getPlayer(id);
            if (sp != null) {
                exitWardrobe(level, sp, true);
                DoorCombatManager.damageSurvivor(mode, sp, 4.0f, null,
                        ResourceLocation.fromNamespaceAndPath("starrailexpress", "door_hide"));
            } else {
                hidingPlayers.remove(id);
            }
        }
    }

    private InteractionResult searchWardrobeStash(ServerLevel level, ServerPlayer player,
                                                  DoorRoomInstance room, BlockPos wardrobeBase,
                                                  DoorScalingProfile profile) {
        int maxUses = Math.max(1, profile.wardrobeStashMaxSearches());
        int count = room.wardrobeStashCounts.getOrDefault(wardrobeBase, 0);
        Set<UUID> searchers = room.wardrobeStashSearchedBy.computeIfAbsent(wardrobeBase, k -> new HashSet<>());
        if (count >= maxUses) {
            player.displayClientMessage(Component.translatable("message.sre.door_mode.loot.empty")
                    .withStyle(ChatFormatting.GRAY), true);
            return InteractionResult.CONSUME;
        }
        if (!searchers.add(player.getUUID())) {
            player.displayClientMessage(Component.translatable("message.sre.door_mode.loot.already_searched")
                    .withStyle(ChatFormatting.GRAY), true);
            return InteractionResult.CONSUME;
        }
        room.wardrobeStashCounts.put(wardrobeBase, count + 1);
        level.playSound(null, wardrobeBase, SoundEvents.CHEST_OPEN, SoundSource.BLOCKS, 0.7F, 1.1F);

        int roll = level.random.nextInt(100);
        if (roll < 45) {
            grantGold(player, count == 0 ? rollGoldAmount(level.random) : (5 + level.random.nextInt(16)));
        } else if (roll < 85) {
            Item item = level.random.nextBoolean() ? DoorItems.DOOR_SANITY_PILL : DoorItems.DOOR_VITAMINS;
            SREItemUtils.insertStackInFreeSlot(player, new ItemStack(item));
            player.displayClientMessage(Component.translatable("message.sre.door_mode.loot.item",
                    item.getDescription()).withStyle(ChatFormatting.AQUA), true);
        } else {
            SREItemUtils.insertStackInFreeSlot(player, new ItemStack(DoorItems.DOOR_BANDAGE));
            player.displayClientMessage(Component.translatable("message.sre.door_mode.loot.item",
                    DoorItems.DOOR_BANDAGE.getDescription()).withStyle(ChatFormatting.GREEN), true);
        }
        return InteractionResult.CONSUME;
    }

    private InteractionResult searchDrawer(ServerLevel level, ServerPlayer player, DoorRoomInstance room,
                                           BlockPos pos, DoorScalingProfile profile) {
        int maxUses = Math.max(1, profile.drawerMaxSearches());
        int used = room.drawerSearchCounts.getOrDefault(pos, 0);
        if (used >= maxUses) {
            player.displayClientMessage(Component.translatable("message.sre.door_mode.loot.empty")
                    .withStyle(ChatFormatting.GRAY), true);
            return InteractionResult.PASS;
        }
        Set<UUID> searchers = room.drawerSearchedBy.computeIfAbsent(pos, k -> new HashSet<>());
        if (!searchers.add(player.getUUID())) {
            player.displayClientMessage(Component.translatable("message.sre.door_mode.loot.already_searched")
                    .withStyle(ChatFormatting.GRAY), true);
            return InteractionResult.CONSUME;
        }

        room.drawerSearchCounts.put(pos, used + 1);
        if (used + 1 >= maxUses) {
            room.searchedDrawers.add(pos);
        }
        BlockState state = level.getBlockState(pos);
        if (state.hasProperty(CabinetBlock.OPEN) && !state.getValue(CabinetBlock.OPEN)) {
            level.setBlock(pos, state.setValue(CabinetBlock.OPEN, true), 3);
        }
        level.playSound(null, pos, SoundEvents.BARREL_OPEN, SoundSource.BLOCKS, 0.7F, 1.15F);

        // 若该房间仍未开锁且本柜是钥匙点位，首翻及未开锁前的队友翻找都给钥匙兜底，防掉线死锁全队
        if (room.locked && !room.doorOpened && pos.equals(room.keyHintDrawerPos)) {
            int doorNum = room.roomNumber + 1;
            SREItemUtils.insertStackInFreeSlot(player, DoorItems.createRoomKey(doorNum));
            level.playSound(null, pos, SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.8F, 1.3F);
            player.displayClientMessage(Component.translatable("message.sre.door_mode.loot.key",
                    String.format("%04d", doorNum)).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), true);
            return InteractionResult.CONSUME;
        }

        boolean firstSearch = (used == 0);
        int roll = level.random.nextInt(100);
        if (roll < 45) {
            int amount = firstSearch ? rollGoldAmount(level.random) : (5 + level.random.nextInt(3) * 5);
            grantGold(player, amount);
        } else if (roll < 82) {
            Item loot = pickSanityOrHealItem(level);
            SREItemUtils.insertStackInFreeSlot(player, new ItemStack(loot));
            player.displayClientMessage(Component.translatable("message.sre.door_mode.loot.item",
                    loot.getDescription()).withStyle(ChatFormatting.AQUA), true);
        } else if (firstSearch && roll < 91) {
            Item tool = level.random.nextBoolean() ? DoorItems.DOOR_FLASHLIGHT : DoorItems.DOOR_SKELETON_KEY;
            SREItemUtils.insertStackInFreeSlot(player, new ItemStack(tool));
            player.displayClientMessage(Component.translatable("message.sre.door_mode.loot.item",
                    tool.getDescription()).withStyle(ChatFormatting.YELLOW), true);
        } else if (firstSearch && roll >= 97) {
            player.playNotifySound(SoundEvents.SPIDER_AMBIENT, SoundSource.HOSTILE, 1.0F, 1.4F);
            SREPlayerMoodComponent.KEY.get(player).addMood(-0.05f);
            player.displayClientMessage(Component.translatable("message.sre.door_mode.loot.timothy")
                    .withStyle(ChatFormatting.DARK_RED), true);
        } else {
            grantGold(player, 5);
        }
        return InteractionResult.CONSUME;
    }

    private static Item pickSanityOrHealItem(ServerLevel level) {
        int r = level.random.nextInt(4);
        return switch (r) {
            case 0 -> DoorItems.DOOR_SANITY_PILL;
            case 1 -> FunnyItems.ICE_RED_TEA;
            case 2 -> DoorItems.DOOR_BANDAGE;
            default -> DoorItems.DOOR_VITAMINS;
        };
    }

    private static void grantGold(ServerPlayer player, int amount) {
        SREPlayerShopComponent.KEY.get(player).addToBalance(amount);
        player.playNotifySound(SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.7F, 1.45F);
        player.displayClientMessage(Component.translatable("message.sre.door_mode.loot.gold", amount)
                .withStyle(ChatFormatting.GOLD), true);
    }

    private static int rollGoldAmount(net.minecraft.util.RandomSource random) {
        int total = 0;
        for (int w : GOLD_WEIGHTS) total += w;
        int r = random.nextInt(total);
        int acc = 0;
        for (int i = 0; i < GOLD_AMOUNTS.length; i++) {
            acc += GOLD_WEIGHTS[i];
            if (r < acc) return GOLD_AMOUNTS[i];
        }
        return 5;
    }

    private static Direction resolveWardrobeFacing(ServerLevel level, DoorRoomInstance room, BlockPos wardrobeBase) {
        if (room != null) {
            Direction stored = room.wardrobeFacings.get(wardrobeBase);
            if (stored != null) return stored;
        }
        BlockState state = level.getBlockState(wardrobeBase);
        if (state.hasProperty(DoorBlock.FACING)) {
            return state.getValue(DoorBlock.FACING).getOpposite();
        }
        if (state.hasProperty(CabinetBlock.FACING)) {
            return state.getValue(CabinetBlock.FACING);
        }
        return Direction.NORTH;
    }

    private static void setWardrobeOpen(ServerLevel level, BlockPos basePos, boolean open) {
        for (BlockPos p : List.of(basePos, basePos.above())) {
            BlockState s = level.getBlockState(p);
            if (s.hasProperty(DoorBlock.OPEN)) {
                level.setBlock(p, s.setValue(DoorBlock.OPEN, open), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            } else if (s.hasProperty(CabinetBlock.OPEN)) {
                level.setBlock(p, s.setValue(CabinetBlock.OPEN, open), 3);
            }
        }
    }
}
