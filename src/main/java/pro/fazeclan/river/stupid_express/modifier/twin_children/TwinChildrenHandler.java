/*
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package pro.fazeclan.river.stupid_express.modifier.twin_children;

import io.wifi.starrailexpress.api.RoleTeam;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.network.protocol.game.ClientboundSetPassengersPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.noellesroles.content.effects.GravityFlipEffect;
import org.agmas.noellesroles.content.effects.GravityFlipManager;
import org.agmas.noellesroles.utils.GravityFlipLanding;
import org.agmas.noellesroles.utils.RoleUtils;
import org.agmas.harpymodloader.events.GameInitializeEvent;
import org.agmas.harpymodloader.events.ModifierAssigned;
import org.agmas.harpymodloader.events.ModifierRemoved;
import org.agmas.harpymodloader.events.ModdedRoleAssigned;
import org.agmas.harpymodloader.modifiers.ModifierOpposingHelper;
import org.jetbrains.annotations.Nullable;
import pro.fazeclan.river.stupid_express.StupidExpress;
import pro.fazeclan.river.stupid_express.constants.SEModifiers;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Server-side pairing, mounting, and scale lifecycle for Twin Children.
 *
 * <p>Half-scale is only applied while both twins are alive and stacked. Vanilla
 * player passenger attachments sit the rider inside the vehicle, so the upper
 * twin is placed on the lower twin's model head, which is also the top of the
 * lower collision box. The vehicle player never receives vanilla
 * passenger-list packets, and tracker interpolation of a rider looks frozen, so
 * the vehicle client is told about the rider every tick and rider lerp is
 * cancelled on clients.
 *
 * <p>The upper twin cannot be pushed into a block by its own movement, so the
 * lower twin's jump can shove it into a ceiling; wall suffocation is therefore
 * waived while stacked (drowning is unaffected).
 */
public final class TwinChildrenHandler {
    public static final AttributeModifier HALF_SCALE = new AttributeModifier(
            StupidExpress.id("twin_children_half_scale"), -0.5D, AttributeModifier.Operation.ADD_VALUE);

    public static final float VISUAL_STANDING_HEIGHT = TwinChildrenHitbox.VISUAL_STANDING_HEIGHT;
    public static final float STACKED_UNSCALED_HEIGHT = TwinChildrenHitbox.STACKED_UNSCALED_HEIGHT;

    /**
     * 普通玩家站立时的眼高（未缩放），即 {@code Player.STANDING_DIMENSIONS.eyeHeight()} = 1.62。
     *
     * <p>写成常量而不是去读那个静态字段，是为了避免本类在极早期加载时触发 {@code Player}
     * 的静态初始化。
     */
    public static final float NORMAL_EYE_HEIGHT = 1.62F;

    private static final float HEIGHT_REFRESH_EPSILON = 0.05F;

    /**
     * 双生绑定允许的单次瞬间传送距离（格）。
     *
     * <p>咒术师领域 / 游记放逐 / 愚者塔罗会等领域实现，都是把玩家瞬间传送到两万格外
     * 高空的一片建筑区域。若被拉入的是双生子之一，另一人会因叠体逻辑被强制跟随并一起
     * tp 走；领域消散时只有被记录的参与者回传，被拖走的同伴滞留虚空高空，最终以
     * 「掉出列车」死亡。传送目标与同伴距离一旦超过该值，立刻解除绑定（下马 + 回滚半身），
     * 同伴留在原地，直到其重新回到范围内再恢复叠合。
     */
    public static final double MAX_BIND_TELEPORT_DISTANCE = 200.0D;

    private static final double MAX_BIND_TELEPORT_DISTANCE_SQ = MAX_BIND_TELEPORT_DISTANCE * MAX_BIND_TELEPORT_DISTANCE;

    private static final Map<UUID, Pair> PAIRS = new ConcurrentHashMap<>();

    private TwinChildrenHandler() {
    }

    public static void init() {
        ModifierAssigned.EVENT.register((player, modifier) -> {
            if (modifier.equals(SEModifiers.TWIN_CHILDREN) && player instanceof ServerPlayer serverPlayer) {
                assign(serverPlayer);
            }
        });
        ModifierRemoved.EVENT.register((player, modifier) -> {
            if (modifier.equals(SEModifiers.TWIN_CHILDREN) && player instanceof ServerPlayer serverPlayer) {
                removePair(serverPlayer, true);
            }
        });
        // 运行期转成不适用职业时立刻解散（返魂义警、杀手、独立中立等）。
        // 必须走 removePair（会解除叠乘、回滚半身属性、并清掉双方的修饰符）：
        // WorldModifierComponent#removeModifier 是组件级操作、不会触发 ModifierRemoved，
        // 单用它会让 PAIRS 与半身/乘骑状态残留在不适用玩家身上直到本局结束。
        ModdedRoleAssigned.EVENT.register((player, role) -> {
            if (player == null || RoleUtils.isModifierApplicable(SEModifiers.TWIN_CHILDREN, role)) {
                return;
            }
            if (WorldModifierComponent.KEY.get(player.serverLevel())
                    .isModifier(player, SEModifiers.TWIN_CHILDREN)) {
                removePair(player, true);
            }
        });
        GameInitializeEvent.EVENT.register((level, game, players) -> PAIRS.clear());
        net.fabricmc.fabric.api.event.player.AttackEntityCallback.EVENT.register((attacker, level, hand, target, hit) ->
                !level.isClientSide && target instanceof Player victim && areTwins(attacker, victim)
                        ? net.minecraft.world.InteractionResult.FAIL : net.minecraft.world.InteractionResult.PASS);
        io.wifi.starrailexpress.event.GameplayExtensionEvents.ALLOW_KILL_ENTRY.register(
                (victim, body, killer, reason, forced) -> forced || killer == null || !areTwins(killer, victim));
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
            if (entity instanceof Player victim && source.getEntity() instanceof Player attacker
                    && areTwins(attacker, victim)) return false;
            if (!(entity instanceof Player player) || !source.is(DamageTypes.IN_WALL)) {
                return true;
            }
            // 下方玩家跳跃时，上方玩家的坐标由 positionRider 直接写入并穿过方块，
            // 会被顶进天花板。这并非玩家自己卡墙，故免除窒息伤害；溺水等其它伤害照常。
            return !isStackedUpper(player);
        });
    }

    private static boolean areTwins(Player attacker, Player victim) {
        Pair pair = PAIRS.get(attacker.getUUID());
        return pair != null && !attacker.getUUID().equals(victim.getUUID()) && pair == PAIRS.get(victim.getUUID());
    }

    public static float stackedHeightScale(float currentUnscaledHeight) {
        return TwinChildrenHitbox.stackedHeightScale(currentUnscaledHeight);
    }

    public static float upperHeightScale(float currentUnscaledHeight) {
        return TwinChildrenHitbox.upperHeightScale(currentUnscaledHeight);
    }

    public static float stackedWidthScale(float currentUnscaledWidth) {
        return TwinChildrenHitbox.stackedWidthScale(currentUnscaledWidth);
    }

    public static double stackedPassengerAttachmentY(float vehicleScale, double passengerVehicleAttachY) {
        return TwinChildrenHitbox.stackedPassengerAttachmentY(vehicleScale, passengerVehicleAttachY);
    }

    public static float lowerModelScaleFactor() {
        return TwinChildrenHitbox.lowerModelScaleFactor();
    }

    public static float upperModelScaleFactor() {
        return TwinChildrenHitbox.upperModelScaleFactor();
    }

    public static boolean hasHalfScale(Player player) {
        if (player == null) {
            return false;
        }
        AttributeInstance scale = player.getAttribute(Attributes.SCALE);
        return scale != null && scale.hasModifier(HALF_SCALE.id());
    }

    public static boolean isStackedLower(Player player) {
        return hasHalfScale(player)
                && player.getFirstPassenger() instanceof Player passenger
                && hasHalfScale(passenger);
    }

    public static boolean isStackedUpper(Player player) {
        return hasHalfScale(player)
                && player.getVehicle() instanceof Player vehicle
                && hasHalfScale(vehicle);
    }

    /** Either half of a stacked pair (lower twin or the rider on top of it). */
    public static boolean stackedTwin(Player player) {
        return isStackedLower(player) || isStackedUpper(player);
    }

    /**
     * 「头顶（眼睛）是否入水」这类判定对下方双生之子应当使用的眼睛 Y 坐标。
     * <p>下方双生之子被半身缩放后眼高只剩 {@code 1.62 * 0.5 = 0.81}，比正常玩家低一半；但叠起来
     * 整体仍是 1.8 高（下方 0..1.3 + 上方 1.3..1.8），头顶就是普通玩家的头顶，所以必须按普通玩家
     * 站立眼高 {@link #NORMAL_EYE_HEIGHT} 来算。判定入口见 {@code SREGameWorldComponent#isHeadUnderWater}。
     */
    public static double stackedHeadCheckEyeY(Player player) {
        if (player != null && isStackedLower(player)) {
            return player.getY() + NORMAL_EYE_HEIGHT;
        }
        return player == null ? 0.0D : player.getEyeY();
    }

    public static boolean shouldStayRiding(Player player) {
        return isStackedUpper(player);
    }

    /**
     * Interaction / sitting should move the walking twin. The upper twin is
     * already a passenger and cannot mount a chair on their own.
     */
    public static Player stackMover(Player player) {
        if (isStackedUpper(player) && player.getVehicle() instanceof Player lower && hasHalfScale(lower)) {
            return lower;
        }
        return player;
    }

    public static boolean shouldRedirectMount(Entity rider, Entity vehicle) {
        if (!(rider instanceof Player player) || vehicle == null) {
            return false;
        }
        return TwinChildrenRideLogic.redirectMountToLower(
                isStackedUpper(player),
                vehicle == player.getVehicle(),
                vehicle instanceof Player);
    }

    public static boolean shouldKeepLowerOnVehicle(Entity vehicle) {
        return TwinChildrenRideLogic.keepLowerOnVehicle(vehicle instanceof Player);
    }

    public static void positionStackedRider(Player lower) {
        if (isStackedLower(lower) && lower.getFirstPassenger() instanceof Player upper) {
            lower.positionRider(upper);
        }
    }

    private static void assign(ServerPlayer first) {
        Pair existing = PAIRS.get(first.getUUID());
        if (existing != null) {
            updateMount(existing, first.serverLevel());
            return;
        }

        ServerLevel level = first.serverLevel();
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(level);
        SRERole firstRole = game.getRole(first);
        // 复用统一适用性判断（返魂义警黑名单、杀手阵营、独立中立等），
        // 这样强制分配等绕过随机分配层的路径也不会把双生之子给到不适用职业。
        if (!RoleUtils.isModifierApplicable(SEModifiers.TWIN_CHILDREN, firstRole)
                || factionOf(firstRole) == Faction.INDEPENDENT_NEUTRAL
                || isKillerFaction(firstRole)) {
            rejectAssignment(first);
            return;
        }

        ArrayList<ServerPlayer> candidates = new ArrayList<>(level.players());
        Collections.shuffle(candidates);
        ServerPlayer second = candidates.stream()
                .filter(candidate -> !candidate.equals(first))
                .filter(TwinChildrenHandler::isAlivePlayer)
                .filter(candidate -> !PAIRS.containsKey(candidate.getUUID()))
                .filter(candidate -> !WorldModifierComponent.KEY.get(level)
                        .isModifier(candidate, SEModifiers.TWIN_CHILDREN))
                // 同伴也必须满足职业/阵营互斥，例如返魂义警虽是好人阵营但不能成为双生之子
                .filter(candidate -> RoleUtils.isModifierApplicable(
                        SEModifiers.TWIN_CHILDREN, game.getRole(candidate)))
                // 同伴也绝不能落在杀手阵营身上：factionOf 把「有杀手能力 / 与杀手一同胜利」的角色
                // 统统算作 KILLER 桶（含真人杀手），仅凭同桶相等仍可能把杀手配成双生子，故单独排除
                .filter(candidate -> !isKillerFaction(game.getRole(candidate)))
                .filter(candidate -> factionOf(game.getRole(candidate)) == factionOf(firstRole))
                .findFirst().orElse(null);

        if (second == null) {
            rejectAssignment(first);
            return;
        }

        removeSizeConflicts(first);
        removeSizeConflicts(second);
        WorldModifierComponent modifiers = WorldModifierComponent.KEY.get(level);
        modifiers.addModifier(second, SEModifiers.TWIN_CHILDREN);

        Pair pair = new Pair(first.getUUID(), second.getUUID());
        PAIRS.put(first.getUUID(), pair);
        PAIRS.put(second.getUUID(), pair);
        updateMount(pair, level);
    }

    /** Called by the modifier tick for either twin. */
    public static void serverTick(ServerPlayer player) {
        Pair pair = PAIRS.get(player.getUUID());
        if (pair == null) {
            removeHalfScale(player);
            return;
        }
        if (!player.getUUID().equals(pair.lower())
                && player.server.getPlayerList().getPlayer(pair.lower()) != null) {
            return;
        }
        updateMount(pair, player.serverLevel());
    }

    public static void clientTick(Player player) {
        positionStackedRider(player);
        if (isStackedUpper(player) && player.getVehicle() instanceof Player lower) {
            lower.positionRider(player);
        }
    }

    /** The other twin in this player's pair, or null if unpaired / offline. */
    @Nullable
    public static ServerPlayer getPartner(ServerPlayer player) {
        Pair pair = PAIRS.get(player.getUUID());
        if (pair == null) {
            return null;
        }
        UUID partnerId = pair.lower().equals(player.getUUID()) ? pair.upper() : pair.lower();
        return player.server.getPlayerList().getPlayer(partnerId);
    }

    /**
     * 瞬间传送前置钩子（由传送 mixin 在 teleportTo 前调用）。
     *
     * <p>若传送目标与同伴相距超过 {@value #MAX_BIND_TELEPORT_DISTANCE} 格，
     * 立刻解除绑定：先下马、回滚半身，再让传送生效。这样乘客不会在下一 tick 被
     * {@code positionRider} / 重新叠体拖进两万格外的领域虚空，同伴留在原地安全无恙。
     */
    public static void onTeleportStarting(ServerPlayer player, double destX, double destY, double destZ) {
        Pair pair = PAIRS.get(player.getUUID());
        if (pair == null || pair.separated) {
            return;
        }
        ServerPlayer partner = getPartner(player);
        if (partner == null || partner.serverLevel() != player.serverLevel()) {
            // 同伴离线或异层：叠体本来就不会跨层保持，交给 updateMount 的常规解散逻辑
            return;
        }
        double dx = destX - partner.getX();
        double dy = destY - partner.getY();
        double dz = destZ - partner.getZ();
        if (dx * dx + dy * dy + dz * dz <= MAX_BIND_TELEPORT_DISTANCE_SQ) {
            return;
        }
        separate(pair, player.server);
    }

    /** 解除一对双生的绑定：取消叠乘、回滚半身，并标记需回到范围内才恢复。 */
    private static void separate(Pair pair, MinecraftServer server) {
        if (pair == null || pair.separated) {
            return;
        }
        pair.separated = true;
        ServerPlayer lower = server.getPlayerList().getPlayer(pair.lower());
        ServerPlayer upper = server.getPlayerList().getPlayer(pair.upper());
        dismount(lower, upper);
        if (lower != null) {
            removeHalfScale(lower);
        }
        if (upper != null) {
            removeHalfScale(upper);
        }
        if (lower != null) {
            GravityFlipManager.syncFlipState(lower);
        } else if (upper != null) {
            GravityFlipManager.syncFlipState(upper);
        }
    }

    private static double distanceSqr(ServerPlayer a, ServerPlayer b) {
        double dx = a.getX() - b.getX();
        double dy = a.getY() - b.getY();
        double dz = a.getZ() - b.getZ();
        return dx * dx + dy * dy + dz * dz;
    }

    public static boolean isPairedAlivePlayer(ServerPlayer player) {
        return isAlivePlayer(player) && PAIRS.containsKey(player.getUUID());
    }

    private static void updateMount(Pair pair, ServerLevel level) {
        MinecraftServer server = level.getServer();
        ServerPlayer lower = server.getPlayerList().getPlayer(pair.lower());
        ServerPlayer upper = server.getPlayerList().getPlayer(pair.upper());
        if (lower == null || upper == null || lower.serverLevel() != upper.serverLevel()
                || !isAlivePlayer(lower) || !isAlivePlayer(upper)) {
            // 一方被击杀 / 掉线时，另一方要落在相对当前重力方向的安全面上：
            // 反重力时检查头顶方块的下表面，正常重力时检查脚下方块的上表面，且不做穿方块传送。
            ServerPlayer survivor = lower != null && isAlivePlayer(lower) ? lower
                    : upper != null && isAlivePlayer(upper) ? upper : null;
            // 不能在这里现场查 isFlipped：下方双生子刚被击杀就变旁观者，
            // isFlippedRaw 会因 !isAlive/isSpectator 失效；若 raw 状态本来就只在下方
            // 玩家身上，上方玩家也失去联动来源。必须用叠合期间缓存的方向，
            // 否则跳过落位、removeHalfScale 会把倒立的上方玩家顶进天花板。
            boolean survivorFlipped = pair.flippedWhileStacked;
            boolean wasStacked = TwinChildrenHandler.isStackedLower(lower)
                    && lower.getFirstPassenger() == upper;
            dismount(lower, upper);
            if (lower != null) {
                removeHalfScale(lower);
            }
            if (upper != null) {
                removeHalfScale(upper);
            }
            if (survivor != null && wasStacked && survivorFlipped) {
                GravityFlipLanding.relocateAfterSeparation(survivor, survivor.position(), true);
            }
            if (survivor != null) {
                GravityFlipManager.syncFlipState(survivor);
            }
            return;
        }

        if (pair.separated) {
            // 绑定已因远距离传送解除：保持解散，直至双方都存活且回到范围内才恢复叠合
            dismount(lower, upper);
            if (distanceSqr(lower, upper) > MAX_BIND_TELEPORT_DISTANCE_SQ) {
                removeHalfScale(lower);
                removeHalfScale(upper);
                return;
            }
            pair.separated = false;
        } else if (distanceSqr(lower, upper) > MAX_BIND_TELEPORT_DISTANCE_SQ) {
            // 兜底：未经 teleportTo 钩子的远距离位移同样立刻解除绑定，
            // 绝不让叠体逻辑把同伴拖向两万格外的虚空
            separate(pair, server);
            return;
        }

        applyHalfScale(lower);
        applyHalfScale(upper);
        if (lower.isPassenger() && !shouldKeepLowerOnVehicle(lower.getVehicle())) {
            lower.stopRiding();
        }
        boolean remounted = false;
        if (upper.getVehicle() != lower) {
            Entity vehicle = upper.getVehicle();
            if (vehicle != null && shouldKeepLowerOnVehicle(vehicle) && !lower.isPassenger()) {
                lower.startRiding(vehicle, true);
            }
            upper.stopRiding();
            upper.startRiding(lower, true);
            remounted = true;
        }
        if (upper.getVehicle() != lower) {
            removeHalfScale(lower);
            removeHalfScale(upper);
            return;
        }

        refreshStackedCollision(lower, upper);
        // 双方都存活且确认叠合时记下重力方向，供一方死亡后的落位使用。
        // 此刻下方玩家尚未死亡，isFlipped 能同时反映自己与同伴的 raw 状态。
        pair.flippedWhileStacked = GravityFlipEffect.isFlipped(lower)
                || GravityFlipEffect.isFlipped(upper);
        syncStackedRide(lower);
        if (remounted) {
            // 重新成为叠体的双方必须重新下发反重力状态（另一人可能刚踩过反重力方块）。
            GravityFlipManager.syncFlipState(lower);
        }
    }

    private static void refreshStackedCollision(ServerPlayer lower, ServerPlayer upper) {
        float expectedLower = TwinChildrenHitbox.STACKED_UNSCALED_HEIGHT * lower.getScale();
        if (Math.abs(lower.getBbHeight() - expectedLower) > HEIGHT_REFRESH_EPSILON) {
            lower.refreshDimensions();
        }
        float expectedUpper = TwinChildrenHitbox.UPPER_UNSCALED_HEIGHT * upper.getScale();
        if (Math.abs(upper.getBbHeight() - expectedUpper) > HEIGHT_REFRESH_EPSILON) {
            upper.refreshDimensions();
        }
    }

    /**
     * Vanilla never tells a player-vehicle that it has passengers, and tracker
     * interpolation of the rider fights {@code positionRider}. Keep the lower
     * twin's client informed; do not teleport the rider.
     *
     * <p>Only the vehicle's own client gets a manual packet. Vanilla's entity
     * tracker already sends the passenger update to every viewer that actually
     * tracks {@code lower} when {@code startRiding}/{@code stopRiding} ran.
     * Re-broadcasting to the whole player list instead makes clients that do
     * not track the vehicle drop the packet ("Received passengers for unknown
     * entity"), and makes tracking clients run {@code ejectPassengers()} +
     * {@code startRiding(...)} again against possibly stale riding state. That
     * desync is what makes a twin stand straight back up after sitting down.
     */
    private static void syncStackedRide(ServerPlayer lower) {
        positionStackedRider(lower);
        if (lower.hasDisconnected()) {
            return;
        }
        lower.connection.send(new ClientboundSetPassengersPacket(lower));
    }

    private static void removePair(ServerPlayer player, boolean removeModifiers) {
        Pair pair = PAIRS.remove(player.getUUID());
        if (pair == null) {
            removeHalfScale(player);
            if (removeModifiers) {
                WorldModifierComponent.KEY.get(player.serverLevel())
                        .removeModifier(player, SEModifiers.TWIN_CHILDREN);
            }
            return;
        }
        PAIRS.remove(pair.lower());
        PAIRS.remove(pair.upper());
        ServerPlayer lower = player.server.getPlayerList().getPlayer(pair.lower());
        ServerPlayer upper = player.server.getPlayerList().getPlayer(pair.upper());
        dismount(lower, upper);
        if (lower != null) {
            removeHalfScale(lower);
        }
        if (upper != null) {
            removeHalfScale(upper);
        }
        if (removeModifiers) {
            WorldModifierComponent modifiers = WorldModifierComponent.KEY.get(player.serverLevel());
            modifiers.removeModifier(pair.lower(), SEModifiers.TWIN_CHILDREN, false);
            modifiers.removeModifier(pair.upper(), SEModifiers.TWIN_CHILDREN, true);
        }
    }

    private static void rejectAssignment(ServerPlayer player) {
        WorldModifierComponent.KEY.get(player.serverLevel())
                .removeModifier(player, SEModifiers.TWIN_CHILDREN);
        removeHalfScale(player);
    }

    private static void removeSizeConflicts(ServerPlayer player) {
        // 与双子互斥的修饰符（TINY / TALL / DWARF，声明见 SEModifiers#init 与 TraitorAndModifiers#init）
        // 统一由互斥机制清理：走 ModifierRemoved 事件顺带回滚各自的缩放属性
        ModifierOpposingHelper.removeOpposingModifiers(player, SEModifiers.TWIN_CHILDREN);
    }

    private static void applyHalfScale(ServerPlayer player) {
        AttributeInstance scale = player.getAttribute(Attributes.SCALE);
        if (scale != null && !scale.hasModifier(HALF_SCALE.id())) {
            scale.addPermanentModifier(HALF_SCALE);
            player.refreshDimensions();
        }
    }

    private static void removeHalfScale(ServerPlayer player) {
        AttributeInstance scale = player.getAttribute(Attributes.SCALE);
        if (scale != null && scale.hasModifier(HALF_SCALE.id())) {
            scale.removeModifier(HALF_SCALE);
            player.refreshDimensions();
        }
    }

    private static void dismount(ServerPlayer lower, ServerPlayer upper) {
        if (upper == null || upper.getVehicle() == null) {
            return;
        }
        if (lower != null && upper.getVehicle() != lower) {
            return;
        }
        upper.stopRiding();
        if (lower != null) {
            broadcastPassengerList(lower);
        }
    }

    /**
     * Vanilla only syncs a vehicle's passenger list to the players tracking
     * that entity, so a server-initiated dismount never reaches the vehicle's
     * own client and it keeps rendering the rider on the attachment point.
     *
     * <p>Only that vehicle client needs the manual correction. Sending the
     * packet to every player on the server makes clients which do not track
     * the vehicle drop it, and re-runs {@code ejectPassengers()} on clients
     * that do, which can strip a rider that has just sat back down.
     */
    private static void broadcastPassengerList(ServerPlayer vehicle) {
        if (vehicle.hasDisconnected()) {
            return;
        }
        vehicle.connection.send(new ClientboundSetPassengersPacket(vehicle));
    }

    private static boolean isAlivePlayer(ServerPlayer player) {
        return GameUtils.isPlayerAliveAndSurvival(player);
    }

    /**
     * 是否属于杀手团队（杀手阵营 + 杀手方中立），<b>按真实阵营</b>判定。
     *
     * <p>
     * 统一走权威阵营枚举 {@link RoleTeam#isKillerTeamReal(SRERole)}（不看隐藏身份，
     * 例如隐藏为杀手团队的魔术师真实仍是平民），
     * 这样随机分配层的 {@code setCannotAppliedToTeam} 与本类的兜底判定不会出现分歧。
     */
    static boolean isKillerFaction(@Nullable SRERole role) {
        return RoleTeam.isKillerTeamReal(role);
    }

    /**
     * 阵营归类，<b>按真实阵营</b>：杀手团队 → KILLER，好人阵营本体（乘客 / 警长）→ INNOCENT，
     * 其余（含好人方中立、杀手方中立之外的各中立细分）→ INDEPENDENT_NEUTRAL。
     */
    static Faction factionOf(SRERole role) {
        if (role == null) {
            return Faction.INDEPENDENT_NEUTRAL;
        }
        if (RoleTeam.isKillerTeamReal(role)) {
            return Faction.KILLER;
        }
        if (RoleTeam.isInnocentCamp(role)) {
            return Faction.INNOCENT;
        }
        return Faction.INDEPENDENT_NEUTRAL;
    }

    enum Faction { INNOCENT, KILLER, INDEPENDENT_NEUTRAL }

    /**
     * 一对双生之子。{@link #separated} 为 true 表示绑定已因一次性远距离传送
     * （传送目标与同伴相距超过 {@link #MAX_BIND_TELEPORT_DISTANCE} 格）而解除：
     * 双方保持解散、不回滚修饰符，直至都存活且重新回到范围内才由
     * {@link #updateMount} 恢复叠合。
     */
    private static final class Pair {
        private final UUID lower;
        private final UUID upper;
        /** 见 {@link #separate(Pair, MinecraftServer)} 与 {@link #updateMount}。 */
        private volatile boolean separated;
        /**
         * 叠合期间最近一次确认的重力方向。一方死亡后会变旁观者，
         * {@code GravityFlipEffect.isFlipped} 当场查询会失效，落位必须用这个提前缓存的值。
         */
        private volatile boolean flippedWhileStacked;

        private Pair(UUID lower, UUID upper) {
            this.lower = lower;
            this.upper = upper;
        }

        private UUID lower() {
            return lower;
        }

        private UUID upper() {
            return upper;
        }
    }
}
