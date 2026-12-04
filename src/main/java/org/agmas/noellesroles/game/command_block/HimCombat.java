package org.agmas.noellesroles.game.command_block;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.game.command_block.item.GazeRays;
import org.agmas.noellesroles.game.roles.killer.dream.DreamHealthComponent;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.packet.HimFxS2CPacket;
import org.agmas.noellesroles.role.ModRoles;

import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.event.OnGameEnd;
import io.wifi.starrailexpress.event.OnKillPlayerTriggered;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.util.TrueFalseResult;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundHurtAnimationPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 重写版 Him（白瞳神明 / 虚空雷霆）服务端核心战斗系统。
 *
 * <ul>
 *   <li>被动「神威雷印」：直视或靠近 Him 施加「神罚印记」与威压；法术命中带印记目标引爆额外连环天雷（伤害 ×1.5）。</li>
 *   <li>技能「虚空雷闪」：裂空瞬移并在原地留下「白瞳虚影分身」，起止点震退敌人（无伤害且不叠加伤害）。</li>
 *   <li>法器 1「雷霆万钧」：召唤 3 道悬浮苍白雷枪齐射，场上所有虚影分身同步发射 2 道雷枪夹击。</li>
 *   <li>法器 2「星陨天火」：高空撕裂虚空裂隙，0.8 秒后巨型猩红陨石砸落，核心直击重创、外圈引爆印记（不再秒杀）。</li>
 *   <li>法器 3「虚空雷狱」：展开半径 11 格、持续 10 秒的穹顶黑雷领域，持续挂印记+天雷追劈（伤害 ×1.5），Him 在领域内强化。</li>
 *   <li>击杀处决「神罚升天·裂空贯雷」：Him 击杀任意目标时降下通天处决雷柱与全屏震屏雷鸣。</li>
 * </ul>
 */
public final class HimCombat {
    public static final ResourceLocation DEATH_BLINK = Noellesroles.id("him_void_blink");
    public static final ResourceLocation DEATH_SPEAR = Noellesroles.id("him_thunder_spear");
    public static final ResourceLocation DEATH_METEOR = Noellesroles.id("him_meteor");
    public static final ResourceLocation DEATH_DOMAIN = Noellesroles.id("him_void_domain");
    public static final ResourceLocation DEATH_JUDGMENT = Noellesroles.id("him_judgment");

    public static final int SPEAR_COOLDOWN = 6 * 20;
    public static final int SPEAR_DOMAIN_COOLDOWN = 3 * 20;
    public static final int METEOR_COOLDOWN = 22 * 20;
    public static final int DOMAIN_COOLDOWN = 45 * 20;
    public static final float MARK_TRIGGER_CHANCE = 0.65F;

    private static final int CLONE_DURATION = 10 * 20;
    private static final int MAX_CLONES_PER_HIM = 2;
    private static final int MARK_DURATION = 6 * 20;
    private static final double GAZE_RANGE_SQR = 18.0D * 18.0D;
    private static final double PROXIMITY_RANGE_SQR = 7.0D * 7.0D;
    private static final double BLINK_MAX_RANGE = 14.0D;
    private static final double VANISH_BLINK_RANGE = 10.0D;
    private static final double SPEAR_RANGE = 28.0D;
    private static final double METEOR_RANGE = 30.0D;
    private static final int METEOR_FALL_TICKS = 16;
    private static final double DOMAIN_RADIUS = 11.0D;
    private static final int DOMAIN_DURATION = 10 * 20;
    /** 天雷伤害倍率：神罚连环天雷与虚空雷狱追劈的伤害统一 ×1.5（向上取整，6→9、4→6）。 */
    private static final double THUNDER_DAMAGE_MULTIPLIER = 1.5D;

    private static final Set<UUID> VANISHED = new HashSet<>();
    private static final Map<UUID, MarkEntry> MARKS = new HashMap<>();
    private static final Map<UUID, List<VoidClone>> CLONES = new HashMap<>();
    private static final List<PendingSpear> PENDING_SPEARS = new ArrayList<>();
    private static final List<PendingMeteor> PENDING_METEORS = new ArrayList<>();
    private static final List<VoidDomain> DOMAINS = new ArrayList<>();
    private static boolean registered;

    private HimCombat() {
    }

    /**
     * 独立注册服务端 tick、对局结束清理与击杀处决事件，
     * 确保无论是否处于命令方块事件会话中（例如手动切职业或测试对局），Him 的所有技能都能正常结算伤害。
     */
    public static void register() {
        if (registered) {
            return;
        }
        registered = true;
        ServerTickEvents.END_WORLD_TICK.register(HimCombat::tick);
        OnGameEnd.EVENT.register((level, game) -> clearAndNotify(level));
        net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents.AFTER_DEATH.register((entity, damageSource) -> {
            if (entity instanceof ServerPlayer player && player.level() instanceof ServerLevel serverLevel) {
                removeMark(serverLevel, player);
            }
        });
        io.wifi.starrailexpress.event.OnPlayerDeathWithKiller.EVENT.register((victim, killer, reason) -> {
            if (victim instanceof ServerPlayer player && player.level() instanceof ServerLevel serverLevel) {
                removeMark(serverLevel, player);
            }
        });
        OnKillPlayerTriggered.EVENT.register((victim, spawnBody, killer, reason, force) -> {
            if (killer instanceof ServerPlayer attacker && victim instanceof ServerPlayer dead
                    && !CommandBlockDirector.isActive(attacker.serverLevel())
                    && SREGameWorldComponent.KEY.get(attacker.level()).isRole(attacker, ModRoles.HIM)) {
                onKill(attacker, dead);
            }
            return TrueFalseResult.PASS;
        });
    }

    public static void clear() {
        VANISHED.clear();
        MARKS.clear();
        CLONES.clear();
        PENDING_SPEARS.clear();
        PENDING_METEORS.clear();
        DOMAINS.clear();
    }

    public static void clearAndNotify(ServerLevel level) {
        if (level != null) {
            for (ServerPlayer player : level.players()) {
                if (VANISHED.contains(player.getUUID())) {
                    player.removeEffect(MobEffects.INVISIBILITY);
                }
            }
        }
        clear();
        if (level != null) {
            broadcast(level, new HimFxS2CPacket(HimFxS2CPacket.CLEAR_ALL, 0, 0, 0, 0, 0, 0, 0, 0, 0, -1));
        }
    }

    public static void strip(ServerPlayer player) {
        if (player == null) {
            return;
        }
        UUID id = player.getUUID();
        if (VANISHED.remove(id)) {
            player.removeEffect(MobEffects.INVISIBILITY);
        }
        removeMark(player.serverLevel(), player);
        CLONES.remove(id);
        DOMAINS.removeIf(domain -> domain.owner.equals(id));
    }

    public static boolean isVanished(net.minecraft.world.entity.player.Player player) {
        return player != null && VANISHED.contains(player.getUUID());
    }

    /**
     * 第二主动技能：虚空隐匿（常驻隐身，再次按下退出）。
     * <ul>
     *   <li>进入隐身时向前方寻找安全落脚点瞬移，隐藏身体、装备与手持武器；</li>
     *   <li>隐身期间不无敌，且无法攻击或释放任何攻击法术。</li>
     * </ul>
     */
    public static boolean toggleVanish(ServerPlayer him) {
        if (him == null || him.isSpectator() || !him.isAlive()) {
            return false;
        }
        ServerLevel level = him.serverLevel();
        UUID id = him.getUUID();
        if (VANISHED.remove(id)) {
            him.removeEffect(MobEffects.INVISIBILITY);
            playGlobalLikeSound(level, him.position(), SoundEvents.ENDERMAN_TELEPORT, 0.8F, 1.15F);
            him.displayClientMessage(Component.translatable("message.noellesroles.him.vanish_off"), true);
            return true;
        }

        // 进入常驻隐身：向前方沿视线找安全位置传送
        Vec3 startPos = him.position();
        Vec3 eye = him.getEyePosition();
        Vec3 look = him.getLookAngle();
        Vec3 rawEnd = eye.add(look.scale(VANISH_BLINK_RANGE));
        BlockHitResult hit = level.clip(new ClipContext(eye, rawEnd,
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, him));
        Vec3 candidate = hit.getType() == HitResult.Type.MISS
                ? rawEnd.subtract(0.0D, 1.2D, 0.0D)
                : hit.getLocation().subtract(look.scale(0.85D));
        Vec3 dest = findSafeStandPos(level, candidate, startPos);

        VANISHED.add(id);
        him.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 20 * 60, 0, false, false, false));
        him.fallDistance = 0.0F;
        him.teleportTo(level, dest.x, dest.y, dest.z, him.getYRot(), him.getXRot());

        playGlobalLikeSound(level, startPos, SoundEvents.ENDERMAN_TELEPORT, 0.75F, 0.6F);
        him.displayClientMessage(Component.translatable("message.noellesroles.him.vanish_on"), true);
        return true;
    }

    private static boolean blockIfVanished(ServerPlayer him) {
        if (isVanished(him)) {
            him.displayClientMessage(Component.translatable("message.noellesroles.him.vanish_cannot_attack"), true);
            return true;
        }
        return false;
    }

    /** 主动技能：虚空雷闪（12秒冷却由 RoleSkill 控制）。 */
    public static boolean castVoidBlink(ServerPlayer him) {
        if (him == null || him.isSpectator() || !him.isAlive() || blockIfVanished(him)) {
            return false;
        }
        ServerLevel level = him.serverLevel();
        Vec3 startPos = him.position();
        Vec3 eye = him.getEyePosition();
        Vec3 look = him.getLookAngle();
        Vec3 rawEnd = eye.add(look.scale(BLINK_MAX_RANGE));

        BlockHitResult hit = level.clip(new ClipContext(eye, rawEnd,
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, him));
        Vec3 dest = hit.getType() == HitResult.Type.MISS
                ? rawEnd.subtract(0.0D, 1.2D, 0.0D)
                : hit.getLocation().subtract(look.scale(0.85D));

        dest = findSafeStandPos(level, dest, startPos);

        // 原地留下白瞳虚影分身
        long now = level.getGameTime();
        List<VoidClone> list = CLONES.computeIfAbsent(him.getUUID(), k -> new ArrayList<>());
        list.removeIf(c -> c.expiresAt <= now);
        if (list.size() >= MAX_CLONES_PER_HIM) {
            list.remove(0);
        }
        list.add(new VoidClone(startPos, him.getYRot(), now + CLONE_DURATION));

        // 瞬移
        him.fallDistance = 0.0F;
        him.teleportTo(level, dest.x, dest.y, dest.z, him.getYRot(), him.getXRot());
        him.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 35, 1, false, false, false));

        // 广播 3D 裂空雷电 + 虚影分身特效
        broadcast(level, new HimFxS2CPacket(
                HimFxS2CPacket.VOID_BLINK,
                startPos.x, startPos.y, startPos.z,
                dest.x, dest.y, dest.z,
                him.getYRot(), 0.0F, CLONE_DURATION, him.getId()));

        playGlobalLikeSound(level, startPos, SoundEvents.LIGHTNING_BOLT_THUNDER, 1.3F, 1.35F);
        playGlobalLikeSound(level, dest, SoundEvents.TRIDENT_THUNDER.value(), 1.2F, 1.1F);
        playGlobalLikeSound(level, dest, SoundEvents.ENDERMAN_TELEPORT, 1.0F, 0.65F);

        // 起止点周围仅施加强力击退与受击反馈（无伤害、不挂印记、不叠加伤害）
        repelAround(level, him, startPos, 3.5D, 0.85D);
        repelAround(level, him, dest, 3.8D, 0.95D);
        return true;
    }

    /** 法器 1（开局自带）：雷霆万钧·虚影共鸣。 */
    public static boolean castSpearVolley(ServerPlayer him) {
        if (him == null || him.isSpectator() || !him.isAlive() || blockIfVanished(him)) {
            return false;
        }
        ServerLevel level = him.serverLevel();
        long now = level.getGameTime();

        // 锁定目标点（优先轻度吸附准星方向最近的存活敌人）
        Vec3 aimPoint = resolveAimPoint(level, him, SPEAR_RANGE);

        Vec3 look = him.getLookAngle().normalize();
        Vec3 right = look.cross(new Vec3(0.0D, 1.0D, 0.0D));
        if (right.lengthSqr() < 1.0E-4D) {
            right = new Vec3(1.0D, 0.0D, 0.0D);
        } else {
            right = right.normalize();
        }
        Vec3 base = him.getEyePosition().subtract(look.scale(0.8D));
        Vec3[] offsets = new Vec3[] {
                right.scale(-1.25D).add(0.0D, 0.55D, 0.0D),
                new Vec3(0.0D, 1.15D, 0.0D),
                right.scale(1.25D).add(0.0D, 0.55D, 0.0D)
        };

        for (int i = 0; i < offsets.length; i++) {
            Vec3 origin = base.add(offsets[i]);
            int delay = 6 + i * 2;
            int spearDmg = (i == 1) ? 4 : 2; // 中间主枪4点，两侧副枪2点（3发全中8点，原10点削减约15%）
            PENDING_SPEARS.add(new PendingSpear(him.getUUID(), origin, aimPoint, now + delay, spearDmg, false));
            broadcast(level, new HimFxS2CPacket(
                    HimFxS2CPacket.SPEAR_VOLLEY,
                    origin.x, origin.y, origin.z,
                    aimPoint.x, aimPoint.y, aimPoint.z,
                    delay, 0.0F, 18, him.getId()));
        }

        // 场上所有白瞳虚影分身同步发射 2 道共鸣雷枪
        List<VoidClone> clones = CLONES.get(him.getUUID());
        if (clones != null) {
            clones.removeIf(c -> c.expiresAt <= now);
            for (VoidClone clone : clones) {
                Vec3 cloneEye = clone.pos.add(0.0D, 1.6D, 0.0D);
                Vec3 toAim = aimPoint.subtract(cloneEye);
                Vec3 cRight = toAim.cross(new Vec3(0.0D, 1.0D, 0.0D));
                cRight = cRight.lengthSqr() < 1.0E-4D ? new Vec3(1.0D, 0.0D, 0.0D) : cRight.normalize();
                for (int j = -1; j <= 1; j += 2) {
                    Vec3 origin = cloneEye.add(cRight.scale(j * 0.95D)).add(0.0D, 0.65D, 0.0D);
                    int delay = 8 + (j > 0 ? 2 : 0);
                    PENDING_SPEARS.add(new PendingSpear(him.getUUID(), origin, aimPoint, now + delay, 2, true));
                    broadcast(level, new HimFxS2CPacket(
                            HimFxS2CPacket.SPEAR_VOLLEY,
                            origin.x, origin.y, origin.z,
                            aimPoint.x, aimPoint.y, aimPoint.z,
                            delay, 1.0F, 18, him.getId()));
                }
            }
        }

        playGlobalLikeSound(level, him.position(), SoundEvents.TRIDENT_THROW.value(), 1.1F, 1.45F);
        playGlobalLikeSound(level, him.position(), SoundEvents.BEACON_ACTIVATE, 0.7F, 1.8F);

        int cd = isInsideOwnDomain(him) ? SPEAR_DOMAIN_COOLDOWN : SPEAR_COOLDOWN;
        him.getCooldowns().addCooldown(ModItems.HIM_SWORD, cd);
        return true;
    }

    /** 法器 2（商店）：星陨天火。 */
    public static boolean castMeteorStrike(ServerPlayer him) {
        if (him == null || him.isSpectator() || !him.isAlive() || blockIfVanished(him)) {
            return false;
        }
        ServerLevel level = him.serverLevel();
        long now = level.getGameTime();
        Vec3 impact = resolveGroundTarget(level, him, METEOR_RANGE);
        Vec3 riftSky = impact.add(
                (level.random.nextDouble() - 0.5D) * 5.0D,
                16.0D,
                (level.random.nextDouble() - 0.5D) * 5.0D);

        PENDING_METEORS.add(new PendingMeteor(him.getUUID(), riftSky, impact, now + METEOR_FALL_TICKS));

        broadcast(level, new HimFxS2CPacket(
                HimFxS2CPacket.METEOR_STRIKE,
                impact.x, impact.y, impact.z,
                riftSky.x, riftSky.y, riftSky.z,
                6.5F, 0.0F, METEOR_FALL_TICKS, him.getId()));

        playGlobalLikeSound(level, impact, SoundEvents.WITHER_SPAWN, 0.9F, 0.65F);
        playGlobalLikeSound(level, impact, SoundEvents.FIRECHARGE_USE, 1.2F, 0.55F);
        him.getCooldowns().addCooldown(ModItems.HIM_FIREBALL, METEOR_COOLDOWN);
        return true;
    }

    /** 法器 3（商店终极大招）：虚空雷狱。 */
    public static boolean castVoidDomain(ServerPlayer him) {
        if (him == null || him.isSpectator() || !him.isAlive() || blockIfVanished(him)) {
            return false;
        }
        ServerLevel level = him.serverLevel();
        long now = level.getGameTime();
        Vec3 center = him.position();

        // 同一 Him 展开新领域时顶替旧领域
        DOMAINS.removeIf(d -> d.owner.equals(him.getUUID()));
        DOMAINS.add(new VoidDomain(him.getUUID(), center, DOMAIN_RADIUS, now + DOMAIN_DURATION, now + 20));

        broadcast(level, new HimFxS2CPacket(
                HimFxS2CPacket.VOID_DOMAIN,
                center.x, center.y, center.z,
                0.0D, 0.0D, 0.0D,
                (float) DOMAIN_RADIUS, 0.0F, DOMAIN_DURATION, him.getId()));

        playGlobalLikeSound(level, center, SoundEvents.LIGHTNING_BOLT_THUNDER, 1.6F, 0.55F);
        playGlobalLikeSound(level, center, SoundEvents.WARDEN_SONIC_BOOM, 1.0F, 0.65F);
        him.getCooldowns().addCooldown(ModItems.HIM_DOMAIN, DOMAIN_COOLDOWN);
        return true;
    }

    /** Him 击杀任意玩家时的专属处决演出「神罚升天·裂空贯雷」。 */
    public static void onKill(ServerPlayer him, ServerPlayer victim) {
        if (him == null || victim == null) {
            return;
        }
        ServerLevel level = him.serverLevel();
        Vec3 pos = victim.position();
        removeMark(level, victim);
        broadcast(level, new HimFxS2CPacket(
                HimFxS2CPacket.EXECUTION_ASCENSION,
                pos.x, pos.y, pos.z,
                0.0D, 0.0D, 0.0D,
                1.2F, 0.0F, 36, victim.getId()));
        playGlobalLikeSound(level, pos, SoundEvents.LIGHTNING_BOLT_THUNDER, 1.8F, 0.65F);
        playGlobalLikeSound(level, pos, SoundEvents.TRIDENT_THUNDER.value(), 1.4F, 0.8F);
    }

    /** 每 tick 驱动：神威雷印被动、延迟雷枪、陨石落地、虚空雷狱与虚影清理。 */
    public static void tick(ServerLevel level) {
        long now = level.getGameTime();
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(level);

        // 1. 维护常驻隐身状态（死亡/非 Him 自动解除；存活则续杯无粒子隐身）
        for (ServerPlayer player : level.players()) {
            if (VANISHED.contains(player.getUUID())) {
                if (player.isSpectator() || !player.isAlive() || !game.isRole(player, ModRoles.HIM)) {
                    VANISHED.remove(player.getUUID());
                    player.removeEffect(MobEffects.INVISIBILITY);
                } else if (!player.hasEffect(MobEffects.INVISIBILITY) || now % 40L == 0L) {
                    player.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 100, 0, false, false, false));
                }
            }
        }

        // 2. 清理过期与已死亡目标的虚影与印记
        CLONES.values().forEach(list -> list.removeIf(c -> c.expiresAt <= now));
        CLONES.entrySet().removeIf(e -> e.getValue().isEmpty());
        Iterator<Map.Entry<UUID, MarkEntry>> markIt = MARKS.entrySet().iterator();
        while (markIt.hasNext()) {
            Map.Entry<UUID, MarkEntry> entry = markIt.next();
            ServerPlayer victim = level.getServer().getPlayerList().getPlayer(entry.getKey());
            if (victim == null || !victim.isAlive() || victim.isSpectator() || !GameUtils.isPlayerAliveAndSurvival(victim)) {
                markIt.remove();
                if (victim != null) {
                    removeMarkSync(level, victim);
                }
            } else if (entry.getValue().expiresAt <= now) {
                markIt.remove();
                removeMarkSync(level, victim);
            }
        }

        // 2. 处理待发射的苍白雷枪
        Iterator<PendingSpear> spearIt = PENDING_SPEARS.iterator();
        while (spearIt.hasNext()) {
            PendingSpear spear = spearIt.next();
            if (now >= spear.fireAt) {
                spearIt.remove();
                resolveSpear(level, spear);
            }
        }

        // 3. 处理坠落中的星陨天火
        Iterator<PendingMeteor> meteorIt = PENDING_METEORS.iterator();
        while (meteorIt.hasNext()) {
            PendingMeteor meteor = meteorIt.next();
            if (now >= meteor.impactAt) {
                meteorIt.remove();
                resolveMeteor(level, meteor);
            }
        }

        // 4. 驱动虚空雷狱
        Iterator<VoidDomain> domainIt = DOMAINS.iterator();
        while (domainIt.hasNext()) {
            VoidDomain domain = domainIt.next();
            if (now >= domain.expiresAt) {
                domainIt.remove();
                continue;
            }
            tickDomain(level, game, domain, now);
        }

        // 5. 每 5 tick 处理被动「神威雷印」
        if (now % 5L == 0L) {
            tickPassiveGazeAndPressure(level, game, now);
        }
    }

    private static void tickPassiveGazeAndPressure(ServerLevel level, SREGameWorldComponent game, long now) {
        List<ServerPlayer> hims = new ArrayList<>();
        for (ServerPlayer player : level.players()) {
            if (game.isRole(player, ModRoles.HIM) && !player.isSpectator() && player.isAlive()
                    && !isVanished(player)) {
                hims.add(player);
            }
        }
        if (hims.isEmpty()) {
            return;
        }
        for (ServerPlayer victim : level.players()) {
            if (!GameUtils.isPlayerAliveAndSurvival(victim) || game.isRole(victim, ModRoles.HIM)) {
                continue;
            }
            float maxPressure = 0.0F;
            boolean shouldMark = false;
            for (ServerPlayer him : hims) {
                double distSqr = victim.distanceToSqr(him);
                if (distSqr > GAZE_RANGE_SQR) {
                    continue;
                }
                boolean close = distSqr <= PROXIMITY_RANGE_SQR;
                boolean looking = GazeRays.lookingAt(victim, him, 0.78D);
                if (close || looking) {
                    shouldMark = true;
                    float distFactor = 1.0F - (float) Mth.clamp(Math.sqrt(distSqr) / 18.0D, 0.0D, 1.0D);
                    float pressure = looking ? Math.max(0.55F, distFactor) : Math.max(0.4F, distFactor);
                    if (pressure > maxPressure) {
                        maxPressure = pressure;
                    }
                }
            }
            if (shouldMark) {
                applyMark(level, victim, now, maxPressure);
            } else {
                MarkEntry existing = MARKS.get(victim.getUUID());
                if (existing != null && now % 15L == 0L) {
                    sendMarkSync(level, victim, 0.25F, (int) Math.max(10L, existing.expiresAt - now));
                }
            }
        }
    }

    private static void tickDomain(ServerLevel level, SREGameWorldComponent game, VoidDomain domain, long now) {
        ServerPlayer owner = level.getServer().getPlayerList().getPlayer(domain.owner);
        if (owner == null || owner.isSpectator() || !owner.isAlive()) {
            return;
        }
        double rSqr = domain.radius * domain.radius;

        // Him 本人在领域内获得速度 II
        if (now % 10L == 0L && owner.position().distanceToSqr(domain.center) <= rSqr) {
            owner.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 25, 1, false, false, false));
        }

        // 每秒自动给领域内敌人挂神罚印记 + 威压减速
        if (now % 20L == 0L) {
            for (ServerPlayer p : level.players()) {
                if (p == owner || !GameUtils.isPlayerAliveAndSurvival(p) || game.isRole(p, ModRoles.HIM)) {
                    continue;
                }
                if (p.position().distanceToSqr(domain.center) <= rSqr) {
                    applyMark(level, p, now, 0.85F);
                    p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30, 0, false, false, false));
                }
            }
        }

        // 每 1.5 秒随机追劈领域内最多 2 名存活敌人
        if (now >= domain.nextBoltAt) {
            domain.nextBoltAt = now + 30;
            List<ServerPlayer> targets = new ArrayList<>();
            for (ServerPlayer p : level.players()) {
                if (p == owner || !GameUtils.isPlayerAliveAndSurvival(p) || game.isRole(p, ModRoles.HIM)) {
                    continue;
                }
                if (p.position().distanceToSqr(domain.center) <= rSqr) {
                    targets.add(p);
                }
            }
            Collections.shuffle(targets);
            int strikes = Math.min(2, targets.size());
            for (int i = 0; i < strikes; i++) {
                ServerPlayer target = targets.get(i);
                Vec3 pos = target.position();
                broadcast(level, new HimFxS2CPacket(
                        HimFxS2CPacket.JUDGMENT_BOLT,
                        pos.x, pos.y, pos.z,
                        0.0D, 0.0D, 0.0D,
                        0.85F, 0.0F, 18, target.getId()));
                playGlobalLikeSound(level, pos, SoundEvents.LIGHTNING_BOLT_THUNDER, 1.2F, 1.25F);
                dealHimDamage(level, owner, target, thunderDamage(4), DEATH_DOMAIN, true, domain.center, 0.55D);
            }
        }
    }

    private static void resolveSpear(ServerLevel level, PendingSpear spear) {
        ServerPlayer owner = level.getServer().getPlayerList().getPlayer(spear.owner);
        if (owner == null || owner.isSpectator() || !owner.isAlive()) {
            return;
        }
        Vec3 from = spear.origin;
        Vec3 toTarget = spear.target.subtract(from);
        double distToTarget = toTarget.length();
        Vec3 dir = distToTarget < 1.0E-4D ? owner.getLookAngle() : toTarget.scale(1.0D / distToTarget);
        Vec3 end = from.add(dir.scale(SPEAR_RANGE));

        // 跳过起点前 1.6 格，防止雷枪生成在 Him 脑后/车厢墙边时被背后方块瞬间截断吞伤害
        Vec3 clipStart = from.add(dir.scale(Math.min(1.6D, distToTarget * 0.5D)));
        BlockHitResult blockHit = level.clip(new ClipContext(clipStart, end,
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, owner));
        if (blockHit.getType() != HitResult.Type.MISS) {
            end = blockHit.getLocation();
        }

        playGlobalLikeSound(level, from, SoundEvents.TRIDENT_RIPTIDE_3.value(), 0.75F, 1.65F);

        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(level);
        AABB sweep = new AABB(from, end).inflate(1.2D).minmax(new AABB(spear.target, spear.target).inflate(2.2D));
        for (ServerPlayer victim : level.getEntitiesOfClass(ServerPlayer.class, sweep)) {
            if (victim == owner || !GameUtils.isPlayerAliveAndSurvival(victim) || game.isRole(victim, ModRoles.HIM)) {
                continue;
            }
            boolean lineHit = victim.getBoundingBox().inflate(0.95D).clip(from, end).isPresent();
            boolean splashHit = victim.getBoundingBox().getCenter().distanceToSqr(spear.target) <= 2.1D * 2.1D;
            if (lineHit || splashHit) {
                dealHimDamage(level, owner, victim, spear.damage, DEATH_SPEAR, true, from, 0.6D);
            }
        }
    }

    private static void resolveMeteor(ServerLevel level, PendingMeteor meteor) {
        ServerPlayer owner = level.getServer().getPlayerList().getPlayer(meteor.owner);
        if (owner == null || owner.isSpectator() || !owner.isAlive()) {
            return;
        }
        Vec3 center = meteor.impact;
        playGlobalLikeSound(level, center, SoundEvents.GENERIC_EXPLODE.value(), 1.8F, 0.55F);
        playGlobalLikeSound(level, center, SoundEvents.LIGHTNING_BOLT_THUNDER, 1.5F, 0.75F);

        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(level);
        double outerRadius = 6.5D;
        double coreRadius = 3.2D;
        AABB box = new AABB(center, center).inflate(outerRadius);
        for (ServerPlayer victim : level.getEntitiesOfClass(ServerPlayer.class, box)) {
            if (victim == owner || !GameUtils.isPlayerAliveAndSurvival(victim) || game.isRole(victim, ModRoles.HIM)) {
                continue;
            }
            double dist = victim.position().distanceTo(center);
            if (dist > outerRadius) {
                continue;
            }
            victim.setRemainingFireTicks(60);
            int dmg = dist <= coreRadius ? 8 : 5;
            dealHimDamage(level, owner, victim, dmg, DEATH_METEOR, true, center, 1.15D);
        }
    }

    private static void repelAround(ServerLevel level, ServerPlayer owner, Vec3 center, double radius,
            double knockStrength) {
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(level);
        AABB box = new AABB(center, center).inflate(radius);
        for (ServerPlayer victim : level.getEntitiesOfClass(ServerPlayer.class, box)) {
            if (victim == owner || !GameUtils.isPlayerAliveAndSurvival(victim) || game.isRole(victim, ModRoles.HIM)) {
                continue;
            }
            if (victim.position().distanceTo(center) <= radius) {
                applyVanillaHurtAndKnockback(level, victim, center, knockStrength);
            }
        }
    }

    /** 统一虚拟伤害结算 + 必定触发原版受击变红/击退/音效 + 神罚印记引爆。 */
    private static void dealHimDamage(ServerLevel level, ServerPlayer attacker, ServerPlayer victim, int amount,
            ResourceLocation reason, boolean allowDetonate, Vec3 knockSource, double knockStrength) {
        if (!CommandBlockCombat.allowScriptDeath(victim, attacker, reason, false)) {
            return;
        }
        DreamHealthComponent.KEY.get(victim).hurt(attacker, amount, reason);
        if (GameUtils.isPlayerAliveAndSurvival(victim)) {
            applyVanillaHurtAndKnockback(level, victim, knockSource != null ? knockSource : attacker.position(),
                    knockStrength);
            if (allowDetonate && hasActiveMark(victim, level.getGameTime())) {
                if (level.random.nextFloat() < MARK_TRIGGER_CHANCE) {
                    detonateMark(level, attacker, victim, true);
                }
            }
        }
    }

    private static void detonateMark(ServerLevel level, ServerPlayer attacker, ServerPlayer victim, boolean chain) {
        removeMark(level, victim);
        Vec3 pos = victim.position();
        broadcast(level, new HimFxS2CPacket(
                HimFxS2CPacket.JUDGMENT_BOLT,
                pos.x, pos.y, pos.z,
                0.0D, 0.0D, 0.0D,
                1.1F, 1.0F, 22, victim.getId()));
        playGlobalLikeSound(level, pos, SoundEvents.LIGHTNING_BOLT_THUNDER, 1.35F, 1.35F);

        if (CommandBlockCombat.allowScriptDeath(victim, attacker, DEATH_JUDGMENT, false)) {
            DreamHealthComponent.KEY.get(victim).hurt(attacker, thunderDamage(6), DEATH_JUDGMENT);
            if (GameUtils.isPlayerAliveAndSurvival(victim)) {
                applyVanillaHurtAndKnockback(level, victim, attacker != null ? attacker.position() : pos, 0.7D);
            }
        }

        // 连锁引爆 3.5 格内其他带印记的猎物
        if (chain) {
            long now = level.getGameTime();
            SREGameWorldComponent game = SREGameWorldComponent.KEY.get(level);
            AABB box = new AABB(pos, pos).inflate(3.5D);
            for (ServerPlayer nearby : level.getEntitiesOfClass(ServerPlayer.class, box)) {
                if (nearby == victim || nearby == attacker || !GameUtils.isPlayerAliveAndSurvival(nearby)
                        || game.isRole(nearby, ModRoles.HIM)) {
                    continue;
                }
                if (hasActiveMark(nearby, now) && level.random.nextFloat() < MARK_TRIGGER_CHANCE) {
                    detonateMark(level, attacker, nearby, false);
                }
            }
        }
    }

    /** 天雷伤害换算：基础值 × {@link #THUNDER_DAMAGE_MULTIPLIER}，向上取整避免小数被虚拟血量截断。 */
    private static int thunderDamage(int base) {
        return (int) Math.ceil(base * THUNDER_DAMAGE_MULTIPLIER);
    }

    /**
     * 强制触发原版身体变红动画（ClientboundHurtAnimationPacket）、受击音效与真实方向性击退。
     * 即使原版血量伤害在 SRE 模式下被禁用，也能保证清晰爽快的受击反馈。
     */
    private static void applyVanillaHurtAndKnockback(ServerLevel level, ServerPlayer victim, Vec3 sourcePos,
            double strength) {
        double dx = sourcePos.x - victim.getX();
        double dz = sourcePos.z - victim.getZ();
        if (dx * dx + dz * dz < 1.0E-4D) {
            dx = (level.random.nextDouble() - 0.5D) * 0.2D;
            dz = (level.random.nextDouble() - 0.5D) * 0.2D;
        }
        // 原版身体变红 + 受击镜头倾斜
        victim.hurtDuration = 10;
        victim.hurtTime = 10;
        victim.indicateDamage(dx, dz);
        ClientboundHurtAnimationPacket hurtPacket = new ClientboundHurtAnimationPacket(victim);
        for (ServerPlayer viewer : level.players()) {
            viewer.connection.send(hurtPacket);
        }
        // 原版受击音效
        level.playSound(null, victim.getX(), victim.getY(), victim.getZ(),
                SoundEvents.PLAYER_HURT, SoundSource.PLAYERS, 1.0F, 0.9F + level.random.nextFloat() * 0.2F);
        // 原版方向性击退 + 立即同步速度到客户端
        victim.knockback(strength, dx, dz);
        Vec3 vel = victim.getDeltaMovement();
        if (vel.y < 0.22D) {
            victim.setDeltaMovement(vel.x, Math.min(0.42D, vel.y + 0.22D), vel.z);
        }
        victim.hurtMarked = true;
    }

    public static void removeMark(ServerLevel level, ServerPlayer victim) {
        if (victim == null) {
            return;
        }
        if (MARKS.remove(victim.getUUID()) != null) {
            removeMarkSync(level, victim);
        }
    }

    private static void removeMarkSync(ServerLevel level, ServerPlayer victim) {
        Vec3 pos = victim.position();
        broadcast(level, new HimFxS2CPacket(
                HimFxS2CPacket.MARK_STATE,
                pos.x, pos.y, pos.z,
                0.0D, 0.0D, 0.0D,
                0.0F, 0.0F, 0, victim.getId()));
    }

    private static void applyMark(ServerLevel level, ServerPlayer victim, long now, float pressure) {
        MARKS.put(victim.getUUID(), new MarkEntry(now + MARK_DURATION));
        sendMarkSync(level, victim, pressure, MARK_DURATION);
    }

    private static void sendMarkSync(ServerLevel level, ServerPlayer victim, float pressure, int durationTicks) {
        Vec3 pos = victim.position();
        broadcast(level, new HimFxS2CPacket(
                HimFxS2CPacket.MARK_STATE,
                pos.x, pos.y, pos.z,
                0.0D, 0.0D, 0.0D,
                pressure, 0.0F, durationTicks, victim.getId()));
    }

    private static boolean hasActiveMark(ServerPlayer victim, long now) {
        MarkEntry entry = MARKS.get(victim.getUUID());
        return entry != null && entry.expiresAt > now;
    }

    private static boolean isInsideOwnDomain(ServerPlayer him) {
        for (VoidDomain domain : DOMAINS) {
            if (domain.owner.equals(him.getUUID())
                    && him.position().distanceToSqr(domain.center) <= domain.radius * domain.radius) {
                return true;
            }
        }
        return false;
    }

    private static Vec3 resolveAimPoint(ServerLevel level, ServerPlayer him, double range) {
        ServerPlayer target = GazeRays.firstVisiblePlayer(him, range, 1.1D);
        if (target != null) {
            return target.getBoundingBox().getCenter();
        }
        Vec3 eye = him.getEyePosition();
        Vec3 end = eye.add(him.getLookAngle().scale(range));
        BlockHitResult hit = level.clip(new ClipContext(eye, end,
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, him));
        return hit.getType() == HitResult.Type.MISS ? end : hit.getLocation();
    }

    private static Vec3 resolveGroundTarget(ServerLevel level, ServerPlayer him, double range) {
        ServerPlayer target = GazeRays.firstVisiblePlayer(him, range, 1.2D);
        if (target != null) {
            return target.position();
        }
        Vec3 eye = him.getEyePosition();
        Vec3 end = eye.add(him.getLookAngle().scale(range));
        BlockHitResult hit = level.clip(new ClipContext(eye, end,
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, him));
        Vec3 point = hit.getType() == HitResult.Type.MISS ? end : hit.getLocation();
        // 向下找地面，避免陨石砸在半空
        BlockHitResult down = level.clip(new ClipContext(point.add(0.0D, 0.5D, 0.0D), point.subtract(0.0D, 12.0D, 0.0D),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, him));
        return down.getType() == HitResult.Type.MISS ? point : down.getLocation();
    }

    private static Vec3 findSafeStandPos(ServerLevel level, Vec3 candidate, Vec3 fallback) {
        BlockPos base = BlockPos.containing(candidate);
        for (int dy = 0; dy <= 2; dy++) {
            BlockPos feet = base.above(dy);
            BlockPos head = feet.above();
            if (level.getBlockState(feet).getCollisionShape(level, feet).isEmpty()
                    && level.getBlockState(head).getCollisionShape(level, head).isEmpty()) {
                return new Vec3(candidate.x, feet.getY(), candidate.z);
            }
        }
        for (int dy = -1; dy >= -2; dy--) {
            BlockPos feet = base.above(dy);
            BlockPos head = feet.above();
            if (level.getBlockState(feet).getCollisionShape(level, feet).isEmpty()
                    && level.getBlockState(head).getCollisionShape(level, head).isEmpty()) {
                return new Vec3(candidate.x, feet.getY(), candidate.z);
            }
        }
        return fallback;
    }

    private static void broadcast(ServerLevel level, HimFxS2CPacket packet) {
        for (ServerPlayer player : level.players()) {
            ServerPlayNetworking.send(player, packet);
        }
    }

    private static void playGlobalLikeSound(ServerLevel level, Vec3 pos, net.minecraft.sounds.SoundEvent sound,
            float volume, float pitch) {
        level.playSound(null, pos.x, pos.y, pos.z, sound, SoundSource.PLAYERS, volume, pitch);
    }

    private record MarkEntry(long expiresAt) {
    }

    private record VoidClone(Vec3 pos, float yaw, long expiresAt) {
    }

    private record PendingSpear(UUID owner, Vec3 origin, Vec3 target, long fireAt, int damage, boolean fromClone) {
    }

    private record PendingMeteor(UUID owner, Vec3 riftSky, Vec3 impact, long impactAt) {
    }

    private static final class VoidDomain {
        private final UUID owner;
        private final Vec3 center;
        private final double radius;
        private final long expiresAt;
        private long nextBoltAt;

        private VoidDomain(UUID owner, Vec3 center, double radius, long expiresAt, long nextBoltAt) {
            this.owner = owner;
            this.center = center;
            this.radius = radius;
            this.expiresAt = expiresAt;
            this.nextBoltAt = nextBoltAt;
        }
    }
}
