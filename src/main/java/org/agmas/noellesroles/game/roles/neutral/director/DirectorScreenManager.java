package org.agmas.noellesroles.game.roles.neutral.director;

import io.github.mortuusars.exposure.Exposure;
import io.github.mortuusars.exposure.world.entity.CameraStandEntity;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.content.item.FilmItem;
import org.agmas.noellesroles.packet.DirectorScreensSyncS2CPacket;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.ReplayEventLog;
import org.agmas.noellesroles.utils.RoleUtils;
import org.agmas.noellesroles.utils.WeaponDestructibleTargets;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 导演银幕与 Exposure 相机架服务端管理器。
 */
public final class DirectorScreenManager {

    public static final int MAX_SCREENS = 3;
    public static final String STAND_TAG = "sre.director_camera_stand";

    /**
     * 相机架的实体名翻译键：自定义名仅用于客户端识别，不显示为名牌。
     */
    public static final String STAND_NAME_KEY = "entity.exposure.camera_stand";

    /**
     * 判断一个名称是否是导演相机架的标识名。兼容旧世界里以字面量标签作自定义名的相机架。
     */
    public static boolean isDirectorStandName(Component name) {
        if (name == null) {
            return false;
        }
        if (STAND_TAG.equals(name.getString())) {
            return true;
        }
        return name.getContents() instanceof TranslatableContents contents
                && STAND_NAME_KEY.equals(contents.getKey());
    }

    /**
     * 相机架「拍照显现」时长（tick）：仅在记录到杀人现场时显现，4 秒后重新变为仅导演可见。
     */
    public static final int REVEAL_DURATION_TICKS = 4 * 20;

    private static final Map<ServerLevel, List<ScreenRecord>> SCREENS = new IdentityHashMap<>();

    public static final class ScreenRecord {
        public final int standEntityId;
        public final UUID standUuid;
        public final UUID ownerUuid;
        public final double ox;
        public final double oy;
        public final double oz;
        public final float yaw;
        public boolean revealed;
        /** 本次拍照显现的到期时间（世界游戏时间）；{@code <= 0} 表示当前未显现。 */
        public long revealUntilTick;

        public ScreenRecord(int standEntityId, UUID standUuid, UUID ownerUuid,
                double ox, double oy, double oz, float yaw, boolean revealed) {
            this.standEntityId = standEntityId;
            this.standUuid = standUuid;
            this.ownerUuid = ownerUuid;
            this.ox = ox;
            this.oy = oy;
            this.oz = oz;
            this.yaw = yaw;
            this.revealed = revealed;
        }

        public boolean contains(Vec3 pos) {
            return DirectorScreenGeometry.contains(ox, oy, oz, yaw, pos.x, pos.y, pos.z);
        }

        public DirectorScreensSyncS2CPacket.Entry toPacketEntry() {
            return new DirectorScreensSyncS2CPacket.Entry(standEntityId, ownerUuid, ox, oy, oz, yaw, revealed);
        }
    }

    private DirectorScreenManager() {
    }

    public static void registerDestructibleHandler() {
        WeaponDestructibleTargets.register(new WeaponDestructibleTargets.Handler() {
            @Override
            public boolean matches(Entity entity) {
                if (!(entity instanceof CameraStandEntity stand) || entity.isRemoved()) {
                    return false;
                }
                if (entity.level().isClientSide) {
                    return DirectorScreenGeometry.isClientStandRevealed(entity.getId());
                }
                return ((SreDirectorCameraStand) stand).sre$isDirectorCameraStand()
                        && ((SreDirectorCameraStand) stand).sre$isDirectorCameraRevealed();
            }

            @Override
            public boolean tryDestroy(ServerPlayer attacker, Entity target) {
                return destroyCameraStand(attacker, target);
            }
        });
    }

    public static InteractionResult tryPlaceScreen(ServerPlayer player, UseOnContext context) {
        if (!(player.level() instanceof ServerLevel level)) {
            return InteractionResult.FAIL;
        }
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(level);
        if (!player.isCreative() && (!game.isRole(player, ModRoles.DIRECTOR)
                || !GameUtils.isPlayerAliveAndSurvival(player))) {
            player.displayClientMessage(
                    Component.translatable("message.noellesroles.director.only_director")
                            .withStyle(ChatFormatting.RED),
                    true);
            return InteractionResult.FAIL;
        }

        List<ScreenRecord> records = pruneAndGet(level);
        if (records.size() >= MAX_SCREENS) {
            player.displayClientMessage(
                    Component.translatable("message.noellesroles.director.max_screens", MAX_SCREENS)
                            .withStyle(ChatFormatting.RED),
                    true);
            return InteractionResult.FAIL;
        }

        BlockPos placePos = context.getClickedPos().above();
        if (!level.getBlockState(placePos).getCollisionShape(level, placePos).isEmpty()) {
            player.displayClientMessage(
                    Component.translatable("message.noellesroles.director.blocked_spot")
                            .withStyle(ChatFormatting.RED),
                    true);
            return InteractionResult.FAIL;
        }

        CameraStandEntity stand = Exposure.EntityTypes.CAMERA_STAND.get().create(level);
        if (stand == null) {
            return InteractionResult.FAIL;
        }

        Vec3 center = Vec3.atBottomCenterOf(placePos);
        float yaw = Mth.wrapDegrees(player.getYRot());
        stand.moveTo(center.x, center.y, center.z, yaw, 0.0F);
        stand.setYRot(yaw);
        stand.yRotO = yaw;
        stand.setYHeadRot(yaw);
        stand.setOwnerPlayer(player);
        stand.setCamera(Exposure.Items.CAMERA.get().getDefaultInstance());
        stand.addTag(STAND_TAG);
        // 不再用字面量标签当实体名；名称改为可翻译键，且始终不显示名牌。
        stand.setCustomName(Component.translatable(STAND_NAME_KEY));
        stand.setCustomNameVisible(false);
        ((SreDirectorCameraStand) stand).sre$setDirectorCameraStand(true);
        ((SreDirectorCameraStand) stand).sre$setDirectorCameraRevealed(false);

        ScreenRecord record = new ScreenRecord(
                stand.getId(), stand.getUUID(), player.getUUID(),
                center.x, center.y, center.z, yaw, false);
        records.add(record);

        // 先广播银幕记录再生成实体，客户端收到实体包时即可同步隐藏未暴露相机架。
        syncAll(level);
        level.addFreshEntity(stand);
        stand.syncRotationToClients();
        stand.playPlaceSound();

        if (!player.isCreative()) {
            ItemStack handStack = player.getItemInHand(context.getHand());
            if (!handStack.isEmpty()) {
                handStack.shrink(1);
            }
            player.swing(context.getHand() == InteractionHand.OFF_HAND
                    ? InteractionHand.OFF_HAND
                    : InteractionHand.MAIN_HAND, true);
        }

        player.displayClientMessage(
                Component.translatable("message.noellesroles.director.screen_placed", records.size(), MAX_SCREENS)
                        .withStyle(ChatFormatting.GOLD),
                true);
        return InteractionResult.CONSUME;
    }

    public static void onPlayerDeath(ServerPlayer victim, ResourceLocation deathReason) {
        if (victim == null || deathReason == null || !(victim.level() instanceof ServerLevel level)) {
            return;
        }
        DirectorWeaponType weapon = DirectorWeaponType.fromDeathReason(deathReason);
        if (weapon == null) {
            return;
        }
        List<ScreenRecord> records = pruneAndGet(level);
        if (records.isEmpty()) {
            return;
        }

        Vec3 deathPos = victim.position();
        ScreenRecord best = null;
        double bestDistSq = Double.MAX_VALUE;
        for (ScreenRecord record : records) {
            if (!record.contains(deathPos)) {
                continue;
            }
            double distSq = (deathPos.x - record.ox) * (deathPos.x - record.ox)
                    + (deathPos.y - record.oy) * (deathPos.y - record.oy)
                    + (deathPos.z - record.oz) * (deathPos.z - record.oz);
            if (distSq < bestDistSq) {
                bestDistSq = distSq;
                best = record;
            }
        }
        if (best == null) {
            return;
        }

        Entity standEntity = level.getEntity(best.standUuid);
        if (!(standEntity instanceof CameraStandEntity stand) || stand.isRemoved()) {
            return;
        }

        if (!best.revealed) {
            best.revealed = true;
            ((SreDirectorCameraStand) stand).sre$setDirectorCameraRevealed(true);
            syncAll(level);
        }
        // 相机架只在拍照时显现：每次记录到杀人现场重新计时，4 秒后重新变为仅导演可见。
        best.revealUntilTick = level.getGameTime() + REVEAL_DURATION_TICKS;

        level.playSound(null, best.ox, best.oy + 1.0D, best.oz,
                Exposure.SoundEvents.SHUTTER_OPEN.get(), SoundSource.PLAYERS, 1.3F, 1.0F);
        level.sendParticles(ParticleTypes.END_ROD, best.ox, best.oy + 1.4D, best.oz,
                12, 0.25D, 0.25D, 0.25D, 0.04D);

        ServerPlayer director = resolveDirector(level, best.ownerUuid);
        if (director != null && GameUtils.isPlayerAliveAndSurvival(director)) {
            ItemStack film = FilmItem.createFor(weapon);
            if (!RoleUtils.insertStackInFreeSlot(director, film)) {
                director.drop(film, false);
            }
            // 回放记录：导演用银幕成功记录一次死因
            ReplayEventLog.record("replay.event.director.film_recorded",
                    ReplayEventLog.player(director), weapon.displayName());
            director.displayClientMessage(
                    Component.translatable("message.noellesroles.director.film_captured", weapon.displayName())
                            .withStyle(ChatFormatting.GOLD),
                    true);
        }
    }

    private static boolean destroyCameraStand(ServerPlayer attacker, Entity target) {
        if (!(attacker.level() instanceof ServerLevel level) || !(target instanceof CameraStandEntity stand)) {
            return false;
        }
        SreDirectorCameraStand duck = (SreDirectorCameraStand) stand;
        if (!duck.sre$isDirectorCameraStand() || !duck.sre$isDirectorCameraRevealed()) {
            return false;
        }

        List<ScreenRecord> records = pruneAndGet(level);
        ScreenRecord matched = null;
        for (ScreenRecord record : records) {
            if (record.standUuid.equals(stand.getUUID()) || record.standEntityId == stand.getId()) {
                matched = record;
                break;
            }
        }
        if (matched != null && matched.ownerUuid.equals(attacker.getUUID())) {
            attacker.displayClientMessage(
                    Component.translatable("message.noellesroles.director.cannot_break_own")
                            .withStyle(ChatFormatting.RED),
                    true);
            return false;
        }

        if (matched != null) {
            records.remove(matched);
        }
        Vec3 pos = stand.position();
        stand.discard();
        level.sendParticles(ParticleTypes.CRIT, pos.x, pos.y + 0.9D, pos.z, 16, 0.3D, 0.4D, 0.3D, 0.05D);
        level.playSound(null, pos.x, pos.y, pos.z,
                Exposure.SoundEvents.CAMERA_STAND_BREAK.get(), SoundSource.PLAYERS, 0.9F, 1.0F);
        syncAll(level);

        attacker.displayClientMessage(
                Component.translatable("message.noellesroles.director.stand_destroyed")
                        .withStyle(ChatFormatting.GREEN),
                true);
        if (matched != null) {
            ServerPlayer owner = level.getServer().getPlayerList().getPlayer(matched.ownerUuid);
            if (owner != null && owner.level() == level) {
                owner.displayClientMessage(
                        Component.translatable("message.noellesroles.director.stand_lost", records.size(), MAX_SCREENS)
                                .withStyle(ChatFormatting.RED),
                        true);
            }
        }
        return true;
    }

    public static int getActiveScreenCount(ServerLevel level) {
        if (level == null) {
            return 0;
        }
        return pruneAndGet(level).size();
    }

    public static void syncToPlayer(ServerPlayer player) {
        if (player == null || !(player.level() instanceof ServerLevel level)) {
            return;
        }
        List<ScreenRecord> records = pruneAndGet(level);
        List<DirectorScreensSyncS2CPacket.Entry> entries = new ArrayList<>(records.size());
        for (ScreenRecord record : records) {
            entries.add(record.toPacketEntry());
        }
        ServerPlayNetworking.send(player, new DirectorScreensSyncS2CPacket(entries));
    }

    public static void syncAll(ServerLevel level) {
        if (level == null) {
            return;
        }
        List<ScreenRecord> records = SCREENS.get(level);
        List<DirectorScreensSyncS2CPacket.Entry> entries = new ArrayList<>();
        if (records != null) {
            for (ScreenRecord record : records) {
                entries.add(record.toPacketEntry());
            }
        }
        DirectorScreensSyncS2CPacket packet = new DirectorScreensSyncS2CPacket(entries);
        for (ServerPlayer player : level.players()) {
            ServerPlayNetworking.send(player, packet);
        }
    }

    public static void clear(ServerLevel level) {
        if (level == null) {
            return;
        }
        SCREENS.remove(level);
        List<Entity> toDiscard = new ArrayList<>();
        for (Entity entity : level.getAllEntities()) {
            if (entity instanceof CameraStandEntity stand
                    && (((SreDirectorCameraStand) stand).sre$isDirectorCameraStand()
                            || entity.getTags().contains(STAND_TAG)
                            || isDirectorStandName(entity.getCustomName()))) {
                toDiscard.add(entity);
            }
        }
        for (Entity entity : toDiscard) {
            entity.discard();
        }
        syncAll(level);
    }

    public static void clearAll(MinecraftServer server) {
        if (server == null) {
            SCREENS.clear();
            return;
        }
        for (ServerLevel level : server.getAllLevels()) {
            clear(level);
        }
    }

    public static void clearAllMaps() {
        SCREENS.clear();
    }

    /**
     * 世界逐 tick：相机架的拍照显现到期（默认 4 秒）后重新变为「仅导演可见」。
     */
    public static void tickWorld(ServerLevel level) {
        if (level == null) {
            return;
        }
        List<ScreenRecord> records = SCREENS.get(level);
        if (records == null || records.isEmpty()) {
            return;
        }
        long now = level.getGameTime();
        boolean changed = false;
        for (ScreenRecord record : records) {
            if (!record.revealed || record.revealUntilTick <= 0L || now < record.revealUntilTick) {
                continue;
            }
            record.revealed = false;
            record.revealUntilTick = 0L;
            Entity entity = level.getEntity(record.standUuid);
            if (entity instanceof CameraStandEntity stand) {
                ((SreDirectorCameraStand) stand).sre$setDirectorCameraRevealed(false);
            }
            changed = true;
        }
        if (changed) {
            syncAll(level);
        }
    }

    private static List<ScreenRecord> pruneAndGet(ServerLevel level) {
        List<ScreenRecord> list = SCREENS.computeIfAbsent(level, l -> new ArrayList<>());
        boolean removed = false;
        Iterator<ScreenRecord> it = list.iterator();
        while (it.hasNext()) {
            ScreenRecord rec = it.next();
            Entity entity = level.getEntity(rec.standUuid);
            if (!(entity instanceof CameraStandEntity) || entity.isRemoved()) {
                it.remove();
                removed = true;
            }
        }
        if (removed) {
            syncAll(level);
        }
        return list;
    }

    private static ServerPlayer resolveDirector(ServerLevel level, UUID ownerUuid) {
        if (ownerUuid != null) {
            ServerPlayer owner = level.getServer().getPlayerList().getPlayer(ownerUuid);
            if (owner != null && owner.level() == level
                    && SREGameWorldComponent.KEY.get(level).isRole(owner, ModRoles.DIRECTOR)) {
                return owner;
            }
        }
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(level);
        for (ServerPlayer player : level.players()) {
            if (game.isRole(player, ModRoles.DIRECTOR) && GameUtils.isPlayerAliveAndSurvival(player)) {
                return player;
            }
        }
        return null;
    }

    /** 供客户端收到同步包时更新通用 ID 缓存。 */
    public static void applyClientSyncCache(List<DirectorScreensSyncS2CPacket.Entry> entries) {
        IntSet all = new IntOpenHashSet();
        IntSet revealed = new IntOpenHashSet();
        if (entries != null) {
            for (DirectorScreensSyncS2CPacket.Entry e : entries) {
                all.add(e.standEntityId());
                if (e.revealed()) {
                    revealed.add(e.standEntityId());
                }
            }
        }
        DirectorScreenGeometry.updateClientStandStates(all, revealed);
    }
}
