package io.wifi.starrailexpress.game.modes.doors.killer;

import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerMoodComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.modes.doors.DoorCombatManager;
import io.wifi.starrailexpress.game.modes.doors.DoorSanityHandler;
import io.wifi.starrailexpress.game.modes.doors.DoorScalingProfile;
import io.wifi.starrailexpress.game.modes.doors.SREDoorGameMode;
import io.wifi.starrailexpress.game.modes.doors.item.DoorDirectorToolItem;
import io.wifi.starrailexpress.game.modes.doors.item.DoorItems;
import io.wifi.starrailexpress.game.modes.doors.map.DoorMapManager;
import io.wifi.starrailexpress.game.modes.doors.map.DoorRoomInstance;
import io.wifi.starrailexpress.game.modes.doors.network.DoorStateS2CPayload;
import io.wifi.starrailexpress.index.TMMSounds;
import io.wifi.starrailexpress.util.SREItemUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.*;

/**
 * 特殊杀手「暗影导演 + 实体降临」双态状态机与 8 大机制调度中心。
 */
public final class DoorKillerDirector {
    public enum Phase {
        DIRECTOR,
        WARNING,
        MANIFESTED
    }

    private static final int COST_BLACKOUT = 30;
    private static final int COST_LOCK = 45;
    private static final long ASSIST_TAG_DURATION_TICKS = 300L;
    private static final int ASSIST_GOLD_REWARD = 20;

    private record AssistTag(UUID directorUuid, long expireTick) {
    }

    private static final class KillerSession {
        final UUID uuid;
        final DoorKillerType type;
        int cores;
        final int maxCores;
        Phase phase = Phase.DIRECTOR;
        long phaseEndTick = 0L;
        long cooldownUntilTick = 0L;
        long lastCoreBreakTick = -1000L;
        boolean dead = false;

        // 专属猎杀运行时字段
        int rushReboundLeft = 1;
        UUID screechTargetId = null;
        long screechCheckTick = 0L;
        long haltNextTurnTick = 0L;
        final List<UUID> decoyEntityIds = new ArrayList<>();
        final Map<UUID, Long> lastHitTicks = new HashMap<>();

        KillerSession(UUID uuid, DoorKillerType type, int cores) {
            this.uuid = uuid;
            this.type = type;
            this.cores = cores;
            this.maxCores = cores;
        }
    }

    private final Map<UUID, KillerSession> sessions = new HashMap<>();
    private final Set<UUID> dupeDecoys = new HashSet<>();
    private final Map<Integer, Long> roomManifestStaggerUntil = new HashMap<>();
    private final Map<Integer, UUID> roomManifestOwner = new HashMap<>();
    private final Map<Integer, AssistTag> roomAssistTags = new HashMap<>();

    public void clear(ServerLevel level) {
        for (UUID id : dupeDecoys) {
            if (level != null) {
                Entity e = level.getEntity(id);
                if (e != null) e.discard();
            }
        }
        dupeDecoys.clear();
        roomManifestStaggerUntil.clear();
        roomManifestOwner.clear();
        roomAssistTags.clear();
        sessions.clear();
    }

    public void initKiller(ServerPlayer killer, DoorKillerType type, int cores) {
        sessions.put(killer.getUUID(), new KillerSession(killer.getUUID(), type, cores));
        killer.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 60, 0, true, false, false));
        killer.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 240, 0, true, false, false));
    }

    public boolean isManifested(UUID uuid) {
        KillerSession s = sessions.get(uuid);
        return s != null && !s.dead && s.phase == Phase.MANIFESTED;
    }

    public boolean anyManifestedNearby(ServerPlayer viewer) {
        for (KillerSession s : sessions.values()) {
            if (!s.dead && s.phase == Phase.MANIFESTED) {
                ServerPlayer k = viewer.serverLevel().getServer().getPlayerList().getPlayer(s.uuid);
                if (k != null && k.distanceToSqr(viewer) <= 36.0 * 36.0) {
                    return true;
                }
            }
        }
        return false;
    }

    public int getCores(UUID uuid) {
        KillerSession s = sessions.get(uuid);
        return s == null ? 0 : s.cores;
    }

    public int getTotalLivingCores() {
        int sum = 0;
        for (KillerSession s : sessions.values()) {
            if (!s.dead) sum += Math.max(0, s.cores);
        }
        return sum;
    }

    public int getMaxTotalCores() {
        int sum = 0;
        for (KillerSession s : sessions.values()) {
            sum += s.maxCores;
        }
        return sum;
    }

    public boolean hasLivingKiller(ServerLevel level) {
        for (KillerSession s : sessions.values()) {
            if (s.dead || s.cores <= 0) continue;
            ServerPlayer p = level.getServer().getPlayerList().getPlayer(s.uuid);
            if (p != null && GameUtils.isPlayerAliveAndSurvival(p)) {
                return true;
            }
        }
        return false;
    }

    public boolean isDupeDecoy(UUID id) {
        return dupeDecoys.contains(id);
    }

    public void popDupeDecoy(ServerLevel level, ServerPlayer shooter, Entity decoy) {
        dupeDecoys.remove(decoy.getUUID());
        level.sendParticles(ParticleTypes.SMOKE, decoy.getX(), decoy.getY() + 1.0, decoy.getZ(), 20, 0.3, 0.5, 0.3, 0.04);
        level.playSound(null, decoy.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.HOSTILE, 0.8F, 0.7F);
        decoy.discard();
        SREPlayerMoodComponent.KEY.get(shooter).addMood(-0.08f);
        shooter.displayClientMessage(Component.translatable("message.sre.door_mode.dupe_decoy_hit")
                .withStyle(ChatFormatting.DARK_PURPLE), true);
    }

    public void markFinalDeath(UUID uuid) {
        KillerSession s = sessions.get(uuid);
        if (s != null) {
            s.cores = 0;
            s.dead = true;
            s.phase = Phase.DIRECTOR;
        }
    }

    public boolean isInCoreBreakGrace(ServerLevel level, SREDoorGameMode mode, UUID uuid) {
        KillerSession s = sessions.get(uuid);
        if (s == null || s.dead) return false;
        int grace = mode != null ? mode.getActiveProfile().coreBreakGraceTicks() : 40;
        return level.getGameTime() - s.lastCoreBreakTick < grace;
    }

    public void breakOneCore(ServerLevel level, ServerPlayer killer, ServerPlayer attacker) {
        KillerSession s = sessions.get(killer.getUUID());
        if (s == null || s.dead) return;
        s.cores = Math.max(0, s.cores - 1);
        s.lastCoreBreakTick = level.getGameTime();
        retreatToDirector(level, killer, s, 240);
        level.playSound(null, killer.blockPosition(), SoundEvents.WITHER_HURT, SoundSource.HOSTILE, 1.3F, 0.9F);
        level.sendParticles(ParticleTypes.SOUL, killer.getX(), killer.getY() + 1.0, killer.getZ(),
                30, 0.5, 0.7, 0.5, 0.08);
        DoorCombatManager.rewardCoreBreaker(level, attacker, killer, s.cores);
    }

    public void crucifixBanish(ServerLevel level, ServerPlayer killer, ServerPlayer victim) {
        KillerSession s = sessions.get(killer.getUUID());
        if (s == null || s.dead) return;
        killer.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 80, 9, false, true, true));
        killer.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 80, 0, false, true, false));
        if (s.cores > 1) {
            breakOneCore(level, killer, victim);
        } else {
            markFinalDeath(killer.getUUID());
            GameUtils.killPlayer(killer, true, victim,
                    ResourceLocation.fromNamespaceAndPath("starrailexpress", "door_crucifix"));
        }
    }

    /**
     * 响应特殊杀手快捷栏导演工具右键。
     */
    public boolean handleToolAction(ServerLevel level, SREDoorGameMode mode, DoorMapManager map,
                                    ServerPlayer killer, DoorDirectorToolItem.Action action) {
        KillerSession s = sessions.get(killer.getUUID());
        if (s == null || s.dead) return false;
        long now = level.getGameTime();
        SREPlayerShopComponent shop = SREPlayerShopComponent.KEY.get(killer);
        int roomNum = map.resolvePlayerRoomNumber(killer);

        switch (action) {
            case BLACKOUT -> {
                if (s.phase != Phase.DIRECTOR) {
                    notifyBusy(killer);
                    return false;
                }
                if (shop.balance < COST_BLACKOUT) {
                    notifyNoGold(killer, COST_BLACKOUT);
                    return false;
                }
                shop.addToBalance(-COST_BLACKOUT);
                map.setRoomBlackout(level, roomNum, false, 0);
                map.setRoomBlackout(level, Math.min(100, roomNum + 1), false, 0);
                registerDirectorAssist(level, killer, roomNum, "message.sre.door_mode.director.team_blackout");
                killer.getCooldowns().addCooldown(DoorItems.DOOR_DIRECTOR_BLACKOUT, 300);
                level.playSound(null, killer.blockPosition(), TMMSounds.AMBIENT_BLACKOUT, SoundSource.HOSTILE, 0.8F, 0.9F);
                killer.displayClientMessage(Component.translatable("message.sre.door_mode.director.blackout_ok")
                        .withStyle(ChatFormatting.DARK_PURPLE), true);
                return true;
            }
            case LOCK_DOOR -> {
                if (s.phase != Phase.DIRECTOR) {
                    notifyBusy(killer);
                    return false;
                }
                DoorRoomInstance room = map.getRoom(roomNum);
                if (room == null || room.doorOpened || room.milestone || room.locked) {
                    killer.displayClientMessage(Component.translatable("message.sre.door_mode.director.lock_invalid")
                            .withStyle(ChatFormatting.RED), true);
                    return false;
                }
                if (shop.balance < COST_LOCK) {
                    notifyNoGold(killer, COST_LOCK);
                    return false;
                }
                shop.addToBalance(-COST_LOCK);
                room.locked = true;
                if (!room.drawerPositions.isEmpty()) {
                    BlockPos pick = room.drawerPositions.iterator().next();
                    room.keyHintDrawerPos = pick;
                    room.resetDrawerKeyState(pick);
                } else {
                    for (ServerPlayer p : level.players()) {
                        if (GameUtils.isPlayerAliveAndSurvival(p) && !DoorKillerRoles.isDoorKiller(
                                SREGameWorldComponent.KEY.get(level).getRole(p))) {
                            SREItemUtils.insertStackInFreeSlot(p, DoorItems.createRoomKey(room.roomNumber + 1));
                            break;
                        }
                    }
                }
                registerDirectorAssist(level, killer, roomNum, "message.sre.door_mode.director.team_lock");
                killer.getCooldowns().addCooldown(DoorItems.DOOR_DIRECTOR_LOCK, 440);
                level.playSound(null, room.exitDoorLowerPos, TMMSounds.BLOCK_DOOR_LOCKED, SoundSource.BLOCKS, 1.0F, 0.85F);
                killer.displayClientMessage(Component.translatable("message.sre.door_mode.director.lock_ok",
                        room.roomNumber + 1).withStyle(ChatFormatting.GOLD), true);
                return true;
            }
            case SPECIAL_EVENT -> {
                if (s.phase != Phase.DIRECTOR) {
                    notifyBusy(killer);
                    return false;
                }
                int cost = s.type.eventCost;
                if (shop.balance < cost) {
                    notifyNoGold(killer, cost);
                    return false;
                }
                if (!triggerUniqueEvent(level, map, killer, s, roomNum)) {
                    return false;
                }
                shop.addToBalance(-cost);
                registerDirectorAssist(level, killer, roomNum, "message.sre.door_mode.director.team_event");
                killer.getCooldowns().addCooldown(DoorItems.DOOR_DIRECTOR_EVENT, 320);
                return true;
            }
            case MANIFEST -> {
                if (s.phase == Phase.MANIFESTED && s.type == DoorKillerType.RUSH && s.rushReboundLeft > 0) {
                    // Rush 实体态下可按大招键主动折返冲锋 1 次
                    s.rushReboundLeft--;
                    Vec3 rev = killer.getLookAngle().scale(-1.6);
                    killer.setDeltaMovement(rev.x, 0.05, rev.z);
                    killer.hurtMarked = true;
                    level.playSound(null, killer.blockPosition(), SoundEvents.RAVAGER_ROAR, SoundSource.HOSTILE, 1.4F, 0.8F);
                    return true;
                }
                if (s.phase != Phase.DIRECTOR) {
                    return false;
                }
                if (now < s.cooldownUntilTick) {
                    int sec = (int) Math.max(1L, (s.cooldownUntilTick - now + 19L) / 20L);
                    killer.displayClientMessage(Component.translatable("message.sre.door_mode.director.cooldown", sec)
                            .withStyle(ChatFormatting.RED), true);
                    return false;
                }
                if (map.isInSafeMilestoneShop(killer)) {
                    killer.displayClientMessage(Component.translatable("message.sre.door_mode.director.safe_room")
                            .withStyle(ChatFormatting.RED), true);
                    return false;
                }
                int staggerTicks = map.getScalingProfile().sameZoneManifestStaggerTicks();
                if (staggerTicks > 0) {
                    long conflictRemain = findZoneManifestConflictTicks(now, killer.getUUID(), roomNum);
                    if (conflictRemain > 0L) {
                        int sec = (int) Math.max(1L, (conflictRemain + 19L) / 20L);
                        killer.displayClientMessage(Component.translatable("message.sre.door_mode.director.zone_stagger", sec)
                                .withStyle(ChatFormatting.YELLOW), true);
                        return false;
                    }
                    lockZoneManifest(now + staggerTicks, killer.getUUID(), roomNum);
                }
                beginWarning(level, mode, map, killer, s, roomNum);
                return true;
            }
        }
        return false;
    }

    private boolean triggerUniqueEvent(ServerLevel level, DoorMapManager map, ServerPlayer killer,
                                       KillerSession s, int roomNum) {
        switch (s.type) {
            case RUSH -> {
                map.triggerRoomFlicker(level, roomNum, 80);
                map.triggerRoomFlicker(level, Math.min(100, roomNum + 1), 80);
                level.playSound(null, killer.blockPosition(), SoundEvents.WARDEN_NEARBY_CLOSER, SoundSource.HOSTILE, 1.2F, 0.7F);
                killer.displayClientMessage(Component.translatable("message.sre.door_mode.event.rush").withStyle(ChatFormatting.GRAY), true);
                return true;
            }
            case SEEK -> {
                map.addSeekHazard(killer.blockPosition(), level.getGameTime() + 300L);
                level.playSound(null, killer.blockPosition(), SoundEvents.SCULK_BLOCK_SPREAD, SoundSource.HOSTILE, 1.2F, 0.8F);
                killer.displayClientMessage(Component.translatable("message.sre.door_mode.event.seek").withStyle(ChatFormatting.RED), true);
                return true;
            }
            case FIGURE -> {
                if (!map.triggerFigureLockdown(level, roomNum)) {
                    return false;
                }
                level.playSound(null, killer.blockPosition(), SoundEvents.IRON_DOOR_CLOSE, SoundSource.HOSTILE, 1.2F, 0.65F);
                killer.displayClientMessage(Component.translatable("message.sre.door_mode.event.figure").withStyle(ChatFormatting.GOLD), true);
                return true;
            }
            case SCREECH -> {
                for (int r = roomNum; r <= Math.min(100, roomNum + 2); r++) {
                    map.setRoomBlackout(level, r, true, 300);
                }
                level.playSound(null, killer.blockPosition(), SoundEvents.PHANTOM_AMBIENT, SoundSource.HOSTILE, 1.0F, 0.5F);
                killer.displayClientMessage(Component.translatable("message.sre.door_mode.event.screech").withStyle(ChatFormatting.DARK_PURPLE), true);
                return true;
            }
            case EYES -> {
                level.sendParticles(ParticleTypes.WITCH, killer.getX(), killer.getY() + 1.2, killer.getZ(), 40, 1.2, 0.8, 1.2, 0.05);
                for (ServerPlayer p : level.players()) {
                    if (GameUtils.isPlayerAliveAndSurvival(p) && !isKiller(level, p) && p.distanceToSqr(killer) <= 100.0) {
                        SREPlayerMoodComponent.KEY.get(p).addMood(-0.08f);
                        p.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 80, 0, false, false, false));
                    }
                }
                killer.displayClientMessage(Component.translatable("message.sre.door_mode.event.eyes").withStyle(ChatFormatting.LIGHT_PURPLE), true);
                return true;
            }
            case DUPE -> {
                boolean ok = map.spawnDupeTrap(level, roomNum);
                if (ok) {
                    level.playSound(null, killer.blockPosition(), SoundEvents.WOODEN_DOOR_CLOSE, SoundSource.HOSTILE, 1.0F, 0.7F);
                    killer.displayClientMessage(Component.translatable("message.sre.door_mode.event.dupe").withStyle(ChatFormatting.RED), true);
                }
                return ok;
            }
            case HALT -> {
                for (ServerPlayer p : level.players()) {
                    if (GameUtils.isPlayerAliveAndSurvival(p) && !isKiller(level, p)
                            && map.resolvePlayerRoomNumber(p) == roomNum) {
                        p.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 100, 0, false, false, false));
                    }
                }
                level.playSound(null, killer.blockPosition(), SoundEvents.BELL_RESONATE, SoundSource.HOSTILE, 1.2F, 0.6F);
                killer.displayClientMessage(Component.translatable("message.sre.door_mode.event.halt").withStyle(ChatFormatting.AQUA), true);
                return true;
            }
            case HIDE -> {
                map.addSnareTrap(killer.blockPosition(), killer.getUUID(), level.getGameTime() + 900L);
                level.playSound(null, killer.blockPosition(), SoundEvents.MOSS_CARPET_PLACE, SoundSource.HOSTILE, 0.9F, 0.7F);
                killer.displayClientMessage(Component.translatable("message.sre.door_mode.event.hide").withStyle(ChatFormatting.DARK_RED), true);
                return true;
            }
        }
        return false;
    }

    private void beginWarning(ServerLevel level, SREDoorGameMode mode, DoorMapManager map,
                              ServerPlayer killer, KillerSession s, int roomNum) {
        s.phase = Phase.WARNING;
        s.phaseEndTick = level.getGameTime() + s.type.warningTicks;
        for (int r = Math.max(0, roomNum - 1); r <= Math.min(100, roomNum + 1); r++) {
            map.triggerRoomFlicker(level, r, s.type.warningTicks);
        }
        for (ServerPlayer p : level.players()) {
            if (!GameUtils.isPlayerAliveAndSurvival(p)) continue;
            if (!isKiller(level, p) && Math.abs(map.resolvePlayerRoomNumber(p) - roomNum) <= 2) {
                mode.sendClientAlert(p, DoorStateS2CPayload.ALERT_MANIFEST_FLICKER, s.type.warningTicks);
                p.playNotifySound(SoundEvents.WARDEN_AMBIENT, SoundSource.HOSTILE, 0.9F, 0.75F);
            }
        }
        killer.displayClientMessage(Component.translatable("message.sre.door_mode.director.manifest_warning")
                .withStyle(ChatFormatting.YELLOW), true);
    }

    private void enterManifested(ServerLevel level, SREDoorGameMode mode, DoorMapManager map,
                                 ServerPlayer killer, KillerSession s) {
        long now = level.getGameTime();
        s.phase = Phase.MANIFESTED;
        s.phaseEndTick = now + s.type.manifestDurationTicks;
        s.rushReboundLeft = 1;
        s.screechTargetId = null;
        s.haltNextTurnTick = now + 20L;
        killer.removeEffect(MobEffects.INVISIBILITY);
        killer.addEffect(new MobEffectInstance(MobEffects.GLOWING, s.type.manifestDurationTicks, 0, true, false, false));

        int roomNum = map.resolvePlayerRoomNumber(killer);
        switch (s.type) {
            case RUSH -> {
                killer.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, s.type.manifestDurationTicks, 4, false, false, true));
                level.playSound(null, killer.blockPosition(), SoundEvents.RAVAGER_ROAR, SoundSource.HOSTILE, 1.8F, 0.65F);
            }
            case SEEK -> {
                killer.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, s.type.manifestDurationTicks, 2, false, false, true));
                level.playSound(null, killer.blockPosition(), SoundEvents.ENDER_DRAGON_GROWL, SoundSource.HOSTILE, 1.3F, 0.85F);
            }
            case FIGURE -> {
                killer.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, s.type.manifestDurationTicks, 0, false, false, false));
                killer.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, s.type.manifestDurationTicks, 1, false, false, true));
                level.playSound(null, killer.blockPosition(), SoundEvents.WARDEN_ROAR, SoundSource.HOSTILE, 1.5F, 0.7F);
            }
            case SCREECH -> {
                ServerPlayer target = findNearestSurvivor(level, killer, 22.0, true, map);
                if (target != null) {
                    teleportBehindPlayer(level, killer, target, 2.2);
                    s.screechTargetId = target.getUUID();
                    s.screechCheckTick = now + 40L;
                    target.playNotifySound(SoundEvents.CAT_HISS, SoundSource.HOSTILE, 1.0F, 0.65F);
                    mode.sendClientAlert(target, DoorStateS2CPayload.ALERT_SCREECH_PSST, 40);
                }
            }
            case EYES -> {
                killer.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, s.type.manifestDurationTicks, 1, false, false, false));
                level.playSound(null, killer.blockPosition(), SoundEvents.ENDER_EYE_DEATH,
                        SoundSource.HOSTILE, 1.2F, 0.75F);
            }
            case DUPE -> {
                spawnDupeDecoys(level, killer, s);
                killer.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, s.type.manifestDurationTicks, 1, false, false, true));
            }
            case HALT -> {
                killer.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, s.type.manifestDurationTicks, 1, false, false, true));
            }
            case HIDE -> {
                int ejected = mode.getClosetManager().blastClosetsNear(level, mode, killer, map, roomNum);
                killer.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, s.type.manifestDurationTicks, 2, false, false, true));
                level.playSound(null, killer.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 1.0F, 0.9F);
                killer.displayClientMessage(Component.translatable("message.sre.door_mode.hide_blasted", ejected)
                        .withStyle(ChatFormatting.RED), true);
            }
        }
    }

    private void retreatToDirector(ServerLevel level, ServerPlayer killer, KillerSession s, int cooldownTicks) {
        s.phase = Phase.DIRECTOR;
        s.cooldownUntilTick = level.getGameTime() + cooldownTicks;
        s.screechTargetId = null;
        clearDecoys(level, s);
        killer.removeEffect(MobEffects.GLOWING);
        killer.removeEffect(MobEffects.BLINDNESS);
        killer.removeEffect(MobEffects.MOVEMENT_SPEED);
        killer.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
        killer.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 60, 0, true, false, false));
        killer.getCooldowns().addCooldown(DoorItems.DOOR_DIRECTOR_MANIFEST, cooldownTicks);
    }

    public void tick(ServerLevel level, SREDoorGameMode mode, DoorMapManager map, SREGameWorldComponent game) {
        long now = level.getGameTime();
        if (now % 40L == 0L) {
            roomManifestStaggerUntil.entrySet().removeIf(e -> now >= e.getValue());
            roomAssistTags.entrySet().removeIf(e -> now >= e.getValue().expireTick());
        }
        for (KillerSession s : sessions.values()) {
            if (s.dead) continue;
            ServerPlayer killer = level.getServer().getPlayerList().getPlayer(s.uuid);
            if (killer == null || !GameUtils.isPlayerAliveAndSurvival(killer)) {
                continue;
            }
            // 安全区保护：若杀手踏入第 0 关或第 52 关商店，实体化被迫取消
            if (s.phase == Phase.MANIFESTED && map.isInSafeMilestoneShop(killer)) {
                retreatToDirector(level, killer, s, 120);
                killer.displayClientMessage(Component.translatable("message.sre.door_mode.director.safe_room")
                        .withStyle(ChatFormatting.YELLOW), true);
                continue;
            }

            if (s.phase == Phase.DIRECTOR) {
                if (now % 20L == 0L) {
                    killer.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 45, 0, true, false, false));
                    killer.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 240, 0, true, false, false));
                    killer.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 45, 1, true, false, false));
                }
                continue;
            }

            if (s.phase == Phase.WARNING) {
                if (now >= s.phaseEndTick) {
                    enterManifested(level, mode, map, killer, s);
                }
                continue;
            }

            // MANIFESTED 期间各自执行特殊猎杀逻辑
            if (now >= s.phaseEndTick) {
                retreatToDirector(level, killer, s, s.type.manifestCooldownTicks);
                continue;
            }
            tickManifestedBehavior(level, mode, map, game, killer, s, now);
        }
    }

    private void tickManifestedBehavior(ServerLevel level, SREDoorGameMode mode, DoorMapManager map,
                                        SREGameWorldComponent game, ServerPlayer killer, KillerSession s, long now) {
        switch (s.type) {
            case RUSH -> {
                int rNum = map.resolvePlayerRoomNumber(killer);
                DoorRoomInstance room = map.getRoom(rNum);
                if (room != null && !room.darkRoom) {
                    map.setRoomBlackout(level, rNum, false, 0);
                }
                level.sendParticles(ParticleTypes.LARGE_SMOKE, killer.getX(), killer.getY() + 1.0, killer.getZ(),
                        5, 0.5, 0.5, 0.5, 0.02);
                for (ServerPlayer sp : level.players()) {
                    if (!isTargetableSurvivor(mode, game, sp)) continue;
                    if (sp.distanceToSqr(killer) <= 2.3 * 2.3 && canHitNow(s, sp.getUUID(), now, 40)) {
                        DoorCombatManager.executeSurvivor(mode, sp, killer,
                                ResourceLocation.fromNamespaceAndPath("starrailexpress", "door_rush"));
                    }
                }
            }
            case SEEK -> {
                if (now % 10L == 0L) {
                    DoorRoomInstance room = map.findRoomAt(killer.getX(), killer.getY(), killer.getZ());
                    if (room != null && !room.locked) {
                        DoorMapManager.forceOpenDoor(level, room.exitDoorLowerPos);
                    }
                }
                level.sendParticles(ParticleTypes.CRIMSON_SPORE, killer.getX(), killer.getY() + 1.1, killer.getZ(),
                        6, 0.4, 0.6, 0.4, 0.02);
                for (ServerPlayer sp : level.players()) {
                    if (!isTargetableSurvivor(mode, game, sp)) continue;
                    if (sp.distanceToSqr(killer) <= 1.85 * 1.85 && canHitNow(s, sp.getUUID(), now, 40)) {
                        DoorCombatManager.executeSurvivor(mode, sp, killer,
                                ResourceLocation.fromNamespaceAndPath("starrailexpress", "door_seek"));
                    }
                }
            }
            case FIGURE -> {
                if (now % 12L == 0L) {
                    for (ServerPlayer sp : level.players()) {
                        if (!isTargetableSurvivor(mode, game, sp)) continue;
                        boolean noisy = (!sp.isShiftKeyDown() && sp.getDeltaMovement().horizontalDistanceSqr() > 0.004)
                                || SREPlayerMoodComponent.KEY.get(sp).getMood() < DoorSanityHandler.SAN_PANIC_THRESHOLD;
                        if (noisy && sp.distanceToSqr(killer) <= 24.0 * 24.0) {
                            level.sendParticles(killer, ParticleTypes.SONIC_BOOM, true,
                                    sp.getX(), sp.getY() + 1.2, sp.getZ(), 1, 0, 0, 0, 0);
                        }
                    }
                }
                for (ServerPlayer sp : level.players()) {
                    if (!isTargetableSurvivor(mode, game, sp)) continue;
                    if (sp.distanceToSqr(killer) <= 2.0 * 2.0 && canHitNow(s, sp.getUUID(), now, 40)) {
                        DoorCombatManager.executeSurvivor(mode, sp, killer,
                                ResourceLocation.fromNamespaceAndPath("starrailexpress", "door_figure"));
                    }
                }
            }
            case SCREECH -> {
                if (s.screechTargetId != null) {
                    ServerPlayer target = level.getServer().getPlayerList().getPlayer(s.screechTargetId);
                    if (target == null || !GameUtils.isPlayerAliveAndSurvival(target)) {
                        s.screechTargetId = null;
                        return;
                    }
                    Vec3 toKiller = killer.getEyePosition().subtract(target.getEyePosition()).normalize();
                    double dot = target.getViewVector(1.0F).normalize().dot(toKiller);
                    if (dot > 0.82 && hasLineOfSight(level, target, killer)) {
                        // 成功回头驱散：击退杀手并僵直 3.5s
                        s.screechTargetId = null;
                        killer.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 70, 4, false, true, true));
                        Vec3 push = toKiller.scale(0.8);
                        killer.setDeltaMovement(push.x, 0.25, push.z);
                        killer.hurtMarked = true;
                        level.playSound(null, killer.blockPosition(), SoundEvents.GHAST_HURT, SoundSource.HOSTILE, 1.0F, 1.5F);
                        target.displayClientMessage(Component.translatable("message.sre.door_mode.screech_repelled")
                                .withStyle(ChatFormatting.GREEN), true);
                    } else if (now >= s.screechCheckTick) {
                        s.screechTargetId = null;
                        DoorCombatManager.damageSurvivor(mode, target, 8.0f, killer,
                                ResourceLocation.fromNamespaceAndPath("starrailexpress", "door_screech"));
                        SREPlayerMoodComponent.KEY.get(target).addMood(-0.25f);
                        level.playSound(null, target.blockPosition(), SoundEvents.GHAST_SCREAM, SoundSource.HOSTILE, 1.1F, 1.3F);
                    }
                }
            }
            case EYES -> {
                level.sendParticles(ParticleTypes.PORTAL, killer.getX(), killer.getY() + 1.3, killer.getZ(),
                        10, 0.5, 0.6, 0.5, 0.05);
                if (now % 10L == 0L) {
                    for (ServerPlayer sp : level.players()) {
                        if (!isTargetableSurvivor(mode, game, sp)) continue;
                        if (sp.distanceToSqr(killer) <= 18.0 * 18.0) {
                            Vec3 toKiller = killer.getEyePosition().subtract(sp.getEyePosition()).normalize();
                            double dot = sp.getViewVector(1.0F).normalize().dot(toKiller);
                            if (dot > 0.57 && hasLineOfSight(level, sp, killer)) {
                                DoorCombatManager.damageSurvivor(mode, sp, 3.0f, killer,
                                        ResourceLocation.fromNamespaceAndPath("starrailexpress", "door_eyes"));
                                SREPlayerMoodComponent.KEY.get(sp).addMood(-0.06f);
                            }
                        }
                    }
                }
            }
            case DUPE -> {
                for (ServerPlayer sp : level.players()) {
                    if (!isTargetableSurvivor(mode, game, sp)) continue;
                    if (sp.distanceToSqr(killer) <= 1.8 * 1.8 && canHitNow(s, sp.getUUID(), now, 30)) {
                        DoorCombatManager.damageSurvivor(mode, sp, 6.0f, killer,
                                ResourceLocation.fromNamespaceAndPath("starrailexpress", "door_dupe"));
                    }
                }
            }
            case HALT -> {
                if (now >= s.haltNextTurnTick) {
                    s.haltNextTurnTick = now + 70L;
                    ServerPlayer front = findNearestSurvivor(level, killer, 24.0, false, map);
                    if (front != null) {
                        Vec3 ahead = front.position().add(front.getLookAngle().multiply(1, 0, 1).normalize().scale(5.5));
                        killer.teleportTo(level, ahead.x, front.getY(), ahead.z, Set.of(), front.getYRot() + 180f, 0f);
                        mode.sendClientAlert(front, DoorStateS2CPayload.ALERT_HALT_TURN, 36);
                        front.playNotifySound(SoundEvents.BELL_BLOCK, SoundSource.HOSTILE, 1.0F, 0.65F);
                    }
                }
                for (ServerPlayer sp : level.players()) {
                    if (!isTargetableSurvivor(mode, game, sp)) continue;
                    if (sp.distanceToSqr(killer) <= 1.8 * 1.8 && canHitNow(s, sp.getUUID(), now, 30)) {
                        DoorCombatManager.damageSurvivor(mode, sp, 9.0f, killer,
                                ResourceLocation.fromNamespaceAndPath("starrailexpress", "door_halt"));
                        SREPlayerMoodComponent.KEY.get(sp).addMood(-0.20f);
                    }
                }
            }
            case HIDE -> {
                level.sendParticles(ParticleTypes.SMOKE, killer.getX(), killer.getY() + 1.0, killer.getZ(),
                        4, 0.3, 0.5, 0.3, 0.01);
                for (ServerPlayer sp : level.players()) {
                    if (!isTargetableSurvivor(mode, game, sp)) continue;
                    if (sp.distanceToSqr(killer) <= 1.85 * 1.85 && canHitNow(s, sp.getUUID(), now, 30)) {
                        DoorCombatManager.damageSurvivor(mode, sp, 7.0f, killer,
                                ResourceLocation.fromNamespaceAndPath("starrailexpress", "door_hide"));
                    }
                }
            }
        }
    }

    private void spawnDupeDecoys(ServerLevel level, ServerPlayer killer, KillerSession s) {
        clearDecoys(level, s);
        double[][] offsets = {{-2.2, 1.5}, {2.2, -1.5}};
        for (double[] off : offsets) {
            ArmorStand stand = EntityType.ARMOR_STAND.create(level);
            if (stand != null) {
                stand.setPos(killer.getX() + off[0], killer.getY(), killer.getZ() + off[1]);
                stand.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.WITHER_SKELETON_SKULL));
                stand.setCustomName(killer.getDisplayName());
                stand.setCustomNameVisible(true);
                stand.setGlowingTag(true);
                level.addFreshEntity(stand);
                dupeDecoys.add(stand.getUUID());
                s.decoyEntityIds.add(stand.getUUID());
            }
        }
    }

    private void clearDecoys(ServerLevel level, KillerSession s) {
        for (UUID id : s.decoyEntityIds) {
            dupeDecoys.remove(id);
            Entity e = level.getEntity(id);
            if (e != null) e.discard();
        }
        s.decoyEntityIds.clear();
    }

    private static boolean canHitNow(KillerSession s, UUID victimId, long now, int minGapTicks) {
        Long last = s.lastHitTicks.get(victimId);
        if (last != null && now - last < minGapTicks) {
            return false;
        }
        s.lastHitTicks.put(victimId, now);
        return true;
    }

    private static boolean isTargetableSurvivor(SREDoorGameMode mode, SREGameWorldComponent game, ServerPlayer sp) {
        return GameUtils.isPlayerAliveAndSurvival(sp)
                && !DoorKillerRoles.isDoorKiller(game.getRole(sp))
                && !mode.getClosetManager().isHiding(sp.getUUID());
    }

    private static ServerPlayer findNearestSurvivor(ServerLevel level, ServerPlayer killer, double range,
                                                    boolean preferDark, DoorMapManager map) {
        ServerPlayer best = null;
        double bestScore = Double.MAX_VALUE;
        for (ServerPlayer sp : level.players()) {
            if (!GameUtils.isPlayerAliveAndSurvival(sp) || isKiller(level, sp)) continue;
            double dSq = sp.distanceToSqr(killer);
            if (dSq > range * range) continue;
            double score = dSq;
            if (preferDark && map.isPlayerInDarkRoom(sp)) {
                score *= 0.25;
            }
            if (score < bestScore) {
                bestScore = score;
                best = sp;
            }
        }
        return best;
    }

    private static void teleportBehindPlayer(ServerLevel level, ServerPlayer killer, ServerPlayer target, double dist) {
        Vec3 look = target.getLookAngle().multiply(1, 0, 1);
        if (look.lengthSqr() < 1e-4) look = new Vec3(0, 0, 1);
        Vec3 back = target.position().subtract(look.normalize().scale(dist));
        killer.teleportTo(level, back.x, target.getY(), back.z, Set.of(), target.getYRot(), 0f);
    }

    private static boolean hasLineOfSight(ServerLevel level, ServerPlayer from, ServerPlayer to) {
        var hit = level.clip(new ClipContext(
                from.getEyePosition(), to.getEyePosition(),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, from));
        return hit.getType() == HitResult.Type.MISS;
    }

    private static boolean isKiller(ServerLevel level, ServerPlayer sp) {
        return DoorKillerRoles.isDoorKiller(SREGameWorldComponent.KEY.get(level).getRole(sp));
    }

    private long findZoneManifestConflictTicks(long now, UUID selfId, int roomNum) {
        long maxRemain = 0L;
        for (int r = Math.max(0, roomNum - 2); r <= Math.min(100, roomNum + 2); r++) {
            Long until = roomManifestStaggerUntil.get(r);
            UUID owner = roomManifestOwner.get(r);
            if (until != null && now < until && owner != null && !owner.equals(selfId)) {
                maxRemain = Math.max(maxRemain, until - now);
            }
        }
        return maxRemain;
    }

    private void lockZoneManifest(long untilTick, UUID ownerId, int roomNum) {
        for (int r = Math.max(0, roomNum - 2); r <= Math.min(100, roomNum + 2); r++) {
            roomManifestStaggerUntil.put(r, untilTick);
            roomManifestOwner.put(r, ownerId);
        }
    }

    private void registerDirectorAssist(ServerLevel level, ServerPlayer director, int roomNum, String msgKey) {
        long expire = level.getGameTime() + ASSIST_TAG_DURATION_TICKS;
        AssistTag tag = new AssistTag(director.getUUID(), expire);
        for (int r = Math.max(0, roomNum - 1); r <= Math.min(100, roomNum + 1); r++) {
            roomAssistTags.put(r, tag);
        }
        Component alert = Component.translatable(msgKey, director.getName(), String.format("%04d", roomNum))
                .withStyle(ChatFormatting.DARK_PURPLE);
        for (KillerSession other : sessions.values()) {
            if (other.dead || other.uuid.equals(director.getUUID())) continue;
            ServerPlayer partner = level.getServer().getPlayerList().getPlayer(other.uuid);
            if (partner != null && GameUtils.isPlayerAliveAndSurvival(partner)) {
                partner.sendSystemMessage(alert);
            }
        }
    }

    public void onSurvivorDamagedOrExecuted(ServerLevel level, DoorMapManager map,
                                            ServerPlayer attackerKiller, ServerPlayer victim) {
        if (map == null || attackerKiller == null || victim == null) return;
        int roomNum = map.resolvePlayerRoomNumber(victim);
        AssistTag tag = roomAssistTags.get(roomNum);
        if (tag == null || level.getGameTime() >= tag.expireTick() || tag.directorUuid().equals(attackerKiller.getUUID())) {
            return;
        }
        roomAssistTags.remove(roomNum);
        ServerPlayer partner = level.getServer().getPlayerList().getPlayer(tag.directorUuid());
        if (partner != null && GameUtils.isPlayerAliveAndSurvival(partner)) {
            SREPlayerShopComponent.KEY.get(partner).addToBalance(ASSIST_GOLD_REWARD);
            partner.displayClientMessage(Component.translatable("message.sre.door_mode.director.assist_reward",
                    victim.getName(), ASSIST_GOLD_REWARD).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), true);
            attackerKiller.displayClientMessage(Component.translatable("message.sre.door_mode.director.combo_hit",
                    partner.getName()).withStyle(ChatFormatting.LIGHT_PURPLE), true);
        }
    }

    private static void notifyBusy(ServerPlayer killer) {
        killer.displayClientMessage(Component.translatable("message.sre.door_mode.director.busy")
                .withStyle(ChatFormatting.YELLOW), true);
    }

    private static void notifyNoGold(ServerPlayer killer, int cost) {
        killer.displayClientMessage(Component.translatable("message.sre.door_mode.director.no_gold", cost)
                .withStyle(ChatFormatting.RED), true);
    }
}
