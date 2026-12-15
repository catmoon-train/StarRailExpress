package org.agmas.noellesroles.game.roles.neutral.rival_blades;

import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.cca.SREArmorPlayerComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.event.OnShieldBroken;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMSounds;
import io.wifi.starrailexpress.network.BreakArmorPayload;
import io.wifi.starrailexpress.SRE;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.content.item.RivalDuelWeaponItem;
import org.agmas.noellesroles.content.item.RivalDuelWeaponItem.Kind;
import org.agmas.noellesroles.content.item.RivalDuelWeaponItem.Move;
import org.agmas.noellesroles.content.item.RivalDuelWeaponItem.Strike;
import org.agmas.noellesroles.content.item.RivalLongbladeItem;
import org.agmas.noellesroles.content.item.SpecialWeaponHitFeedback;
import org.agmas.noellesroles.game.roles.killer.dream.DreamHealthComponent;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.init.NRSounds;
import org.agmas.noellesroles.packet.RivalBladeClashInputC2SPacket;
import org.agmas.noellesroles.packet.RivalBladeCombatFxS2CPacket;
import org.agmas.noellesroles.role_data.neutral.RivalBladesRoleData;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 「对立双刃」决斗战斗逻辑：
 * <ul>
 * <li>空挥与命中共用武器连招，长刀突进还可在移动中命中；</li>
 * <li>右键架势格挡，命中方格挡或双方同时挥刀触发拼刀 AB 角力；</li>
 * <li>随时间解锁闪避、更快攻速、更短僵直、破阵重击；</li>
 * <li>护盾增加虚拟血量上限，血量清零时判死。</li>
 * </ul>
 */
public final class RivalBladeCombat {
    private RivalBladeCombat() {
    }

    public static final ResourceLocation DEATH_REASON_LONGBLADE = Noellesroles.id("rival_longblade");
    public static final ResourceLocation DEATH_REASON_DECAY = Noellesroles.id("rival_out_of_combat");

    /**
     * 格挡有效窗口（tick）。原为 12，只有 0.6s，而客户端到服务端还有至少 1 个 tick 的输入延迟，
     * 实际留给玩家的判定只剩半秒左右，很容易「明明按了却没挡住」。放宽到 16（0.8s）。
     */
    public static final int PARRY_WINDOW_TICKS = 16;
    /** 精准格挡窗口（tick）：命中时按 `-15` 优势开拼刀，比普通格挡的 `-8` 明显更划算。 */
    public static final int PARRY_PERFECT_TICKS = 8;
    /**
     * 输入缓冲（tick）：冷却结束后这么长时间内按下的格挡仍然生效，
     * 避免玩家在冷却尾巴上按了却被直接吞掉、只能乱按。
     */
    public static final int PARRY_INPUT_BUFFER_TICKS = 6;
    /** 格挡窗口内再次按下可续接的宽限（tick），让连续格挡不再出现空档。 */
    public static final int PARRY_REPRESS_GRACE_TICKS = 6;

    private static final class ActiveLunge {
        final ServerLevel level;
        final UUID attackerId;
        final UUID rivalId;
        boolean heavyArmed;
        final long endGameTime;
        boolean hit;

        ActiveLunge(ServerLevel level, UUID attackerId, UUID rivalId, long endGameTime) {
            this.level = level;
            this.attackerId = attackerId;
            this.rivalId = rivalId;
            this.endGameTime = endGameTime;
        }
    }

    private static final Map<UUID, ActiveLunge> ACTIVE_LUNGES = new HashMap<>();

    public static void killRivalAuthorized(
            ServerPlayer victim, @Nullable ServerPlayer attacker, ResourceLocation deathReason) {
        RivalBladesRoleData data = RoleData.getNullable(RivalBladesRoleData.class, victim);
        if (data == null || data.pendingKill != null) {
            return;
        }
        // 普攻处理网络包时，GameDeath 的 server.execute 会排队，不能用调用栈内的临时标记。
        var pending = new RivalBladesRoleData.PendingKill(attacker == null ? null : attacker.getUUID(), deathReason);
        data.pendingKill = pending;
        try {
            GameUtils.forceKillPlayer(victim, true, attacker, deathReason);
        } finally {
            // 同一队列中排在击杀之后；若被其他监听器提前否决，只回收这一次未使用的授权。
            victim.serverLevel().getServer().execute(() -> {
                if (data.pendingKill == pending) {
                    data.pendingKill = null;
                }
            });
        }
    }

    public static boolean tryStartParry(ServerPlayer player, RivalBladesRoleData data) {
        if (RivalBladeClashManager.isInClash(player.getUUID())) {
            RivalBladeClashManager.handleInput(player, RivalBladeClashInputC2SPacket.INPUT_B);
            return false;
        }
        long now = player.level().getGameTime();
        if (now < data.staggerUntil) {
            return false;
        }
        // ① 续接：格挡窗口尚未结束时再次按下，说明玩家在连续防御，直接把窗口往后顺延，
        //    不再出现「一直按住/连按反而被冷却吞掉」的空档。
        boolean extending = now <= data.parryUntil;
        // ② 输入缓冲：冷却刚结束的一小段时间内按下，顺延为下一次格挡而不是被吞掉。
        //    原实现在整个冷却期直接返回 false，玩家会以为「按键没反应」，只能反复乱按。
        boolean buffered = now < data.parryCooldownUntil
                && data.parryCooldownUntil - now <= PARRY_INPUT_BUFFER_TICKS;
        if (!extending && now < data.parryCooldownUntil && !buffered) {
            return false;
        }
        if (buffered && !extending) {
            // 把缓冲的成功判定对齐到冷却结束时刻，避免窗口从冷却中段就开始消耗。
            now = Math.max(now, data.parryCooldownUntil);
        }
        // 冷却只覆盖「窗口结束之后」：窗口越长冷却同步压缩，保证总节奏仍然轻快。
        int cd = data.unlockedTier >= 3 ? 14 : 24;
        if (extending) {
            // 续接时保留剩余冷却，只付出很短的额外代价，避免无脑长按无敌。
            data.parryCooldownUntil = Math.max(data.parryCooldownUntil,
                    now + PARRY_REPRESS_GRACE_TICKS);
        } else {
            data.parryCooldownUntil = now + cd;
        }
        data.parryUntil = now + PARRY_WINDOW_TICKS;
        data.parryPerfectUntil = now + PARRY_PERFECT_TICKS;
        data.sync();
        RivalBladesRole.syncAll(player.serverLevel());

        player.serverLevel().playSound(null, player.getX(), player.getY() + 1.0, player.getZ(),
                NRSounds.KATANA_PARRY_2, SoundSource.PLAYERS, 0.85F, 1.25F);
        // 振刀：只给「挡下这一刀」的自己震屏，对手与旁观者不跟着晃
        RivalBladeFx.parryTo(player, player.getEyePosition().add(player.getLookAngle().scale(0.8)), 0.55F);
        broadcastCombatFx(player.serverLevel(), player.getUUID(),
                RivalBladeCombatFxS2CPacket.FX_PARRY, sideColor(data),
                player.getEyePosition().add(player.getLookAngle().scale(0.8)),
                player.getLookAngle(), 0.0F);
        return true;
    }

    /** 左键直接命中某玩家时触发（从 ServerPlayerEntityMixin 分派）。 */
    public static boolean handleLeftClickHit(ServerPlayer attacker, ServerPlayer target, ItemStack stack) {
        if (!GameUtils.isPlayerAliveAndSurvival(attacker) || !GameUtils.isPlayerAliveAndSurvival(target)) {
            return false;
        }
        if (!RivalLongbladeItem.canPlayerUse(attacker)) {
            return false;
        }
        if (attacker.hasEffect(ModEffects.SAFE_TIME) || target.hasEffect(ModEffects.SAFE_TIME)) {
            return false;
        }
        if (RivalBladeClashManager.isInClash(attacker.getUUID())) {
            RivalBladeClashManager.handleInput(attacker, RivalBladeClashInputC2SPacket.INPUT_A);
            return false;
        }
        if (RivalLongbladeItem.isBlank(stack)) {
            if (attacker.getCooldowns().isOnCooldown(stack.getItem())) {
                return false;
            }
            if (attacker.getAttackStrengthScale(0.5F) < 0.9F) {
                return false;
            }
            attacker.resetAttackStrengthTicker();
            SpecialWeaponHitFeedback.melee(attacker, target, false);
            attacker.serverLevel().playSound(null, attacker.getX(), attacker.getY() + 1.0, attacker.getZ(),
                    SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.9F, 1.1F);
            DreamHealthComponent.KEY.get(target).hurt(attacker, 7, DEATH_REASON_LONGBLADE, false, false);
            return false;
        }

        RivalBladesRoleData data = RoleData.getNullable(RivalBladesRoleData.class, attacker);
        if (data == null || data.phase != RivalBladesRoleData.Phase.DUELING) {
            return false;
        }
        long now = attacker.level().getGameTime();
        if (now < data.staggerUntil || now - data.lastSwingTick <= 2L
                || attacker.getAttackStrengthScale(0.5F) < 0.85F) {
            return false;
        }
        // 对立双刀的伤害无法攻击其他玩家
        if (!RivalBladesRole.isDuelRival(attacker, target)) {
            return false;
        }

        attacker.resetAttackStrengthTicker();
        return executeDuelStrike(attacker, target, data, now);
    }

    /** 空挥同样消耗攻击蓄力并推进连招，但不触发命中效果。 */
    public static void handleAirSwing(ServerPlayer attacker, ItemStack stack) {
        if (!GameUtils.isPlayerAliveAndSurvival(attacker) || !RivalLongbladeItem.canPlayerUse(attacker)
                || !RivalDuelWeaponItem.isAwakenedDuelWeapon(stack) || attacker.hasEffect(ModEffects.SAFE_TIME)) {
            return;
        }
        if (RivalBladeClashManager.isInClash(attacker.getUUID())) {
            return;
        }
        RivalBladesRoleData data = RoleData.getNullable(RivalBladesRoleData.class, attacker);
        if (data == null || data.phase != RivalBladesRoleData.Phase.DUELING || data.rivalUuid == null) {
            return;
        }
        long now = attacker.level().getGameTime();
        if (now < data.staggerUntil || now - data.lastSwingTick <= 2L) {
            return;
        }
        if (attacker.getAttackStrengthScale(0.5F) < 0.85F) {
            return;
        }

        // 若正面向宿敌且宿敌也在 6 tick 内挥刀或格挡，空挥近距离也可拼刀
        ServerPlayer rival = getAliveRival(attacker, data);
        if (rival != null && attacker.distanceToSqr(rival) <= 4.2D * 4.2D && isFacing(attacker, rival, 0.35D)) {
            if (tryTriggerMutualClash(attacker, rival, data, now)) {
                attacker.resetAttackStrengthTicker();
                return;
            }
        }

        attacker.resetAttackStrengthTicker();
        Kind kind = RivalDuelWeaponItem.kindOf(stack);
        Strike strike = advanceCombo(data, kind, now);
        data.sync();
        if (kind == Kind.LONGBLADE && strike.move() == Move.THRUST) {
            startLungeThrust(attacker, data, now);
            return;
        }
        broadcastCombatFx(attacker.serverLevel(), attacker.getUUID(),
                visualType(strike.move()), sideColor(data),
                attacker.getEyePosition().add(attacker.getLookAngle().scale(1.1)),
                attacker.getLookAngle(), 0.0F);
        attacker.serverLevel().playSound(null, attacker.getX(), attacker.getY() + 1.0, attacker.getZ(),
                SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.90F, 1.20F);
        attacker.serverLevel().playSound(null, attacker.getX(), attacker.getY() + 1.0, attacker.getZ(),
                SoundEvents.TRIDENT_THROW.value(), SoundSource.PLAYERS, 0.45F, 1.55F);
    }

    private static Strike advanceCombo(RivalBladesRoleData data, Kind kind, long now) {
        int step = kind.progress(data.comboStep, data.comboResetAt, now);
        data.comboStep = step % kind.combo.size() + 1;
        data.comboResetAt = now + RivalBladesRules.COMBO_WINDOW_TICKS;
        data.lastSwingTick = now;
        return kind.next(step);
    }

    private static int visualType(Move move) {
        return switch (move) {
            case SWEEP -> RivalBladeCombatFxS2CPacket.FX_SWEEP;
            case UPPERCUT -> RivalBladeCombatFxS2CPacket.FX_UP_SLASH;
            case THRUST -> RivalBladeCombatFxS2CPacket.FX_THRUST;
            case CLEAVE -> RivalBladeCombatFxS2CPacket.FX_CLEAVE;
        };
    }

    private static boolean executeDuelStrike(
            ServerPlayer attacker, ServerPlayer rival, RivalBladesRoleData data, long now) {
        if (tryTriggerMutualClash(attacker, rival, data, now)) {
            return false;
        }
        RivalBladesRoleData rivalData = RoleData.getNullable(RivalBladesRoleData.class, rival);
        if (rivalData != null && now <= rivalData.dodgeIFramesUntil) {
            attacker.serverLevel().playSound(null, rival.getX(), rival.getY() + 1.0, rival.getZ(),
                    SoundEvents.ENDER_DRAGON_FLAP, SoundSource.PLAYERS, 0.7F, 1.6F);
            broadcastCombatFx(attacker.serverLevel(), rival.getUUID(),
                    RivalBladeCombatFxS2CPacket.FX_DODGE, sideColor(rivalData),
                    rival.position().add(0, 1.0, 0), rival.getLookAngle(), 0.0F);
            attacker.displayClientMessage(Component.translatable("message.noellesroles.rival_blades.dodged")
                    .withStyle(ChatFormatting.AQUA), true);
            return false;
        }

        Kind kind = RivalDuelWeaponItem.kindOf(attacker.getMainHandItem());
        Strike strike = advanceCombo(data, kind, now);
        if (consumeHeavyHit(attacker, rival, data, now)) return false;
        data.sync();
        if (kind == Kind.LONGBLADE && strike.move() == Move.THRUST) {
            startLungeThrust(attacker, data, now);
            // 若已在贴身范围，立即结算突刺命中
            if (attacker.distanceToSqr(rival) <= 3.8D * 3.8D) {
                ACTIVE_LUNGES.remove(attacker.getUUID());
                resolveLungeHit(attacker, rival, data, now, false);
            }
            return false;
        }

        int damage = kind.damage(strike, data.unlockedTier);
        boolean finisher = data.comboStep == kind.combo.size();
        double kb = switch (kind) {
            case LONGBLADE -> finisher ? 1.05 : strike.move() == Move.UPPERCUT ? 0.50 : 0.45;
            case SCYTHE -> finisher ? 0.85 : 0.35;
            case HAMMER -> finisher ? 1.20 : 0.65;
            case DAGGER -> finisher ? 0.50 : 0.20;
        };
        float shake = (float) kb * 0.6F;
        float pitch = kind == Kind.HAMMER ? 0.72F : kind == Kind.DAGGER ? 1.55F : finisher ? 0.80F : 1.15F;
        SpecialWeaponHitFeedback.melee(attacker, rival, finisher);
        SpecialWeaponHitFeedback.knockback(rival, kb,
                attacker.getX() - rival.getX(), attacker.getZ() - rival.getZ());
        broadcastCombatFx(attacker.serverLevel(), attacker.getUUID(),
                visualType(strike.move()), sideColor(data),
                attacker.getEyePosition().add(attacker.getLookAngle().scale(1.15)),
                attacker.getLookAngle(), shake);
        attacker.serverLevel().playSound(null, rival.getX(), rival.getY() + 1.0, rival.getZ(),
                finisher ? SoundEvents.PLAYER_ATTACK_CRIT : SoundEvents.PLAYER_ATTACK_SWEEP,
                SoundSource.PLAYERS, 1.10F, pitch);
        attacker.serverLevel().playSound(null, rival.getX(), rival.getY() + 1.0, rival.getZ(),
                NRSounds.KATANA_PARRY_2, SoundSource.PLAYERS, finisher ? 1.0F : 0.60F, pitch);
        if (finisher && kind != Kind.DAGGER) {
            attacker.serverLevel().playSound(null, rival.getX(), rival.getY() + 1.0, rival.getZ(),
                    SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.45F, 1.60F);
        }

        applyRivalVirtualDamage(rival, attacker, damage, DEATH_REASON_LONGBLADE);
        return false;
    }

    private static void startLungeThrust(ServerPlayer attacker, RivalBladesRoleData data, long now) {
        Vec3 horizLook = new Vec3(attacker.getLookAngle().x, 0.0, attacker.getLookAngle().z);
        Vec3 dir = horizLook.lengthSqr() > 1e-4 ? horizLook.normalize() : new Vec3(0, 0, 1);
        attacker.setDeltaMovement(dir.x * 0.95D, Math.max(attacker.getDeltaMovement().y, 0.08D), dir.z * 0.95D);
        attacker.hurtMarked = true;
        attacker.connection.send(new ClientboundSetEntityMotionPacket(attacker));
        attacker.addEffect(new MobEffectInstance(ModEffects.NO_COLLIDE, 10, 0, false, false, false));

        broadcastCombatFx(attacker.serverLevel(), attacker.getUUID(),
                RivalBladeCombatFxS2CPacket.FX_THRUST, sideColor(data),
                attacker.getEyePosition(), dir, 0.35F);
        attacker.serverLevel().playSound(null, attacker.getX(), attacker.getY() + 1.0, attacker.getZ(),
                SoundEvents.TRIDENT_RIPTIDE_2.value(), SoundSource.PLAYERS, 0.9F, 1.35F);

        if (data.rivalUuid != null) {
            var lunge = new ActiveLunge(attacker.serverLevel(), attacker.getUUID(), data.rivalUuid, now + 8L);
            lunge.heavyArmed = now < data.heavyReadyUntil;
            ACTIVE_LUNGES.put(attacker.getUUID(), lunge);
        }
    }

    private static void resolveLungeHit(
            ServerPlayer attacker, ServerPlayer rival, RivalBladesRoleData data, long now, boolean heavyArmed) {
        RivalBladesRoleData rivalData = RoleData.getNullable(RivalBladesRoleData.class, rival);
        if (rivalData != null && now <= rivalData.dodgeIFramesUntil) {
            return;
        }
        if (tryTriggerMutualClash(attacker, rival, data, now)) {
            return;
        }
        if (heavyArmed && consumeHeavyHit(attacker, rival, data, now)) return;
        int dmg = Kind.LONGBLADE.damage(Kind.LONGBLADE.next(2), data.unlockedTier);
        SpecialWeaponHitFeedback.melee(attacker, rival, true);
        SpecialWeaponHitFeedback.knockback(rival, 0.65D,
                attacker.getX() - rival.getX(), attacker.getZ() - rival.getZ());
        broadcastCombatFx(attacker.serverLevel(), attacker.getUUID(),
                RivalBladeCombatFxS2CPacket.FX_THRUST, sideColor(data),
                rival.position().add(0, 1.0, 0), attacker.getLookAngle(), 0.45F);
        attacker.serverLevel().playSound(null, rival.getX(), rival.getY() + 1.0, rival.getZ(),
                SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 1.0F, 1.25F);
        // 突刺命中：比普通斩击更重的顿帧与震屏
        RivalBladeFx.hit(attacker, rival, 0.72F, false);
        applyRivalVirtualDamage(rival, attacker, dmg, DEATH_REASON_LONGBLADE);
    }

    public static void tickLunges(ServerLevel level) {
        if (ACTIVE_LUNGES.isEmpty()) {
            return;
        }
        long now = level.getGameTime();
        for (ActiveLunge lunge : java.util.List.copyOf(ACTIVE_LUNGES.values())) {
            if (lunge.level != level) {
                continue;
            }
            if (lunge.hit || now > lunge.endGameTime) {
                ACTIVE_LUNGES.remove(lunge.attackerId, lunge);
                continue;
            }
            ServerPlayer attacker = level.getServer().getPlayerList().getPlayer(lunge.attackerId);
            ServerPlayer rival = level.getServer().getPlayerList().getPlayer(lunge.rivalId);
            if (attacker == null || rival == null || !GameUtils.isPlayerAliveAndSurvival(attacker)
                    || !GameUtils.isPlayerAliveAndSurvival(rival) || !RivalBladesRole.isDuelRival(attacker, rival)
                    || attacker.level() != level || rival.level() != level || rival.hasEffect(ModEffects.SAFE_TIME)
                    || attacker.hasEffect(ModEffects.SAFE_TIME) || RivalBladeClashManager.isInClash(lunge.attackerId)) {
                ACTIVE_LUNGES.remove(lunge.attackerId, lunge);
                continue;
            }
            // 撞墙提前终止
            Vec3 eye = attacker.getEyePosition();
            Vec3 ahead = eye.add(attacker.getLookAngle().multiply(1, 0, 1).normalize().scale(0.55D));
            BlockHitResult wallHit = level.clip(new ClipContext(
                    eye, ahead, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, attacker));
            if (wallHit.getType() == HitResult.Type.BLOCK) {
                ACTIVE_LUNGES.remove(lunge.attackerId, lunge);
                continue;
            }
            AABB box = attacker.getBoundingBox().inflate(0.85D);
            if (box.intersects(rival.getBoundingBox())) {
                lunge.hit = true;
                ACTIVE_LUNGES.remove(lunge.attackerId, lunge);
                RivalBladesRoleData data = RoleData.getNullable(RivalBladesRoleData.class, attacker);
                if (data != null) {
                    resolveLungeHit(attacker, rival, data, now, lunge.heavyArmed);
                }
            }
        }
    }

    /** 阶位 1（40s）解锁：幻影闪避（提供 0.35s 无敌帧并沿移动/视线高速位移）。 */
    public static boolean executeDodge(ServerPlayer player) {
        RivalBladesRoleData data = RoleData.getNullable(RivalBladesRoleData.class, player);
        if (data == null || data.phase != RivalBladesRoleData.Phase.DUELING || data.unlockedTier < 1) {
            return false;
        }
        if (RivalBladeClashManager.isInClash(player.getUUID())) {
            return false;
        }
        long now = player.level().getGameTime();
        if (now < data.staggerUntil) {
            return false;
        }
        Vec3 move = player.getDeltaMovement();
        Vec3 horiz = new Vec3(move.x, 0.0, move.z);
        Vec3 dir;
        if (horiz.lengthSqr() > 0.01D) {
            dir = horiz.normalize();
        } else {
            Vec3 look = new Vec3(player.getLookAngle().x, 0.0, player.getLookAngle().z);
            dir = look.lengthSqr() > 1e-4 ? look.normalize() : new Vec3(0, 0, 1);
        }
        player.setDeltaMovement(dir.x * 1.15D, Math.max(player.getDeltaMovement().y, 0.14D), dir.z * 1.15D);
        player.hurtMarked = true;
        player.connection.send(new ClientboundSetEntityMotionPacket(player));
        player.addEffect(new MobEffectInstance(ModEffects.NO_COLLIDE, 8, 0, false, false, false));

        data.dodgeIFramesUntil = now + (data.unlockedTier >= 5 ? 9L : 7L);
        data.sync();

        broadcastCombatFx(player.serverLevel(), player.getUUID(),
                RivalBladeCombatFxS2CPacket.FX_DODGE, sideColor(data),
                player.position().add(0, 0.9, 0), dir, 0.15F);
        player.serverLevel().playSound(null, player.getX(), player.getY() + 1.0, player.getZ(),
                SoundEvents.ENDER_DRAGON_FLAP, SoundSource.PLAYERS, 0.85F, 1.55F);
        return true;
    }

    /** 阶位 4 解锁，按键仅开启重击窗口。 */
    public static boolean prepareHeavyStrike(ServerPlayer player) {
        RivalBladesRoleData data = RoleData.getNullable(RivalBladesRoleData.class, player);
        if (data == null || data.phase != RivalBladesRoleData.Phase.DUELING || data.unlockedTier < 4) {
            return false;
        }
        if (RivalBladeClashManager.isInClash(player.getUUID())) {
            return false;
        }
        long now = player.level().getGameTime();
        if (now < data.staggerUntil || now < data.heavyReadyUntil || getAliveRival(player, data) == null) {
            return false;
        }
        data.heavyReadyUntil = now + RivalBladesRules.HEAVY_READY_WINDOW_TICKS;
        data.sync();
        return true;
    }

    /** 只由通过闪避、拼刀检测的近战命中调用，替换本段的普通伤害。 */
    private static boolean consumeHeavyHit(ServerPlayer player, ServerPlayer rival, RivalBladesRoleData data, long now) {
        if (now >= data.heavyReadyUntil) return false;
        data.heavyReadyUntil = 0L;
        data.sync();
        Vec3 look = player.getLookAngle();
        broadcastCombatFx(player.serverLevel(), player.getUUID(),
                RivalBladeCombatFxS2CPacket.FX_HEAVY, sideColor(data),
                player.getEyePosition().add(look.scale(1.4)), look, 0.85F);
        player.serverLevel().playSound(null, player.getX(), player.getY() + 1.0, player.getZ(),
                SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 1.25F, 0.70F);
        player.serverLevel().playSound(null, player.getX(), player.getY() + 1.0, player.getZ(),
                SoundEvents.WITHER_BREAK_BLOCK, SoundSource.PLAYERS, 0.80F, 1.40F);
        player.serverLevel().playSound(null, player.getX(), player.getY() + 1.0, player.getZ(),
                NRSounds.KATANA_PARRY_1, SoundSource.PLAYERS, 1.05F, 0.72F);

        SpecialWeaponHitFeedback.melee(player, rival, true);
        SpecialWeaponHitFeedback.knockback(rival, 1.2D,
                player.getX() - rival.getX(), player.getZ() - rival.getZ());
        var rivalData = RoleData.getNullable(RivalBladesRoleData.class, rival);
        if (rivalData != null) {
            rivalData.staggerUntil = now + RivalBladesRules.scaledStaggerTicks(14, rivalData.unlockedTier);
            rivalData.sync();
        }
        RivalBladeFx.hit(player, rival, 0.95F, false);
        applyRivalVirtualDamage(rival, player, data.unlockedTier >= 5 ? 20 : 16, DEATH_REASON_LONGBLADE);
        return true;
    }

    private static boolean tryTriggerMutualClash(
            ServerPlayer attacker, ServerPlayer rival, RivalBladesRoleData attackerData, long now) {
        if (now < attackerData.clashCooldownUntil) {
            return false;
        }
        RivalBladesRoleData rivalData = RoleData.getNullable(RivalBladesRoleData.class, rival);
        if (rivalData == null || now < rivalData.clashCooldownUntil) {
            return false;
        }
        // 条件1：宿敌正处于格挡有效帧
        if (now <= rivalData.parryUntil) {
            int favorA = now <= rivalData.parryPerfectUntil ? -15 : -8;
            return RivalBladeClashManager.startClash(attacker, rival, favorA);
        }
        // 条件2：双方几乎同时挥刀对劈（6 tick 窗口内）
        if (now - rivalData.lastSwingTick <= 6L) {
            return RivalBladeClashManager.startClash(attacker, rival, 0);
        }
        return false;
    }

    /** 左轮 / 德林加等枪械对「对立双刀」命中时使用的虚拟伤害。 */
    public static final int GUN_DAMAGE = 10;

    /** 该死亡原因是否属于枪械（左轮 / 德林加 / 通用枪击）。 */
    public static boolean isGunDeathReason(@Nullable ResourceLocation reason) {
        if (reason == null) {
            return false;
        }
        String path = reason.getPath();
        return path.equals("revolver_shot") || path.equals("derringer_shot") || path.equals("gun_shot");
    }

    /**
     * 枪械命中「对立双刀」时的伤害入口。
     *
     * <p>原版枪械命中会直接走 {@code killPlayer} 强制处死，从而完全绕过护盾与虚拟血量——
     * 这正是「左轮打不掉血」的根因。这里把枪械命中改成与长刀一致的虚拟伤害结算：
     * 直接扣除包含护盾加成的虚拟血量，归零时致死。</p>
     *
     * @return {@code true} 表示本次枪击已由本方法结算（调用方必须取消原版致死）
     */
    public static boolean handleGunHit(
            ServerPlayer victim, @Nullable ServerPlayer shooter, ResourceLocation deathReason) {
        if (!GameUtils.isPlayerAliveAndSurvival(victim)) {
            return false;
        }
        RivalBladesRoleData victimData = RoleData.getNullable(RivalBladesRoleData.class, victim);
        if (victimData == null || victimData.phase != RivalBladesRoleData.Phase.DUELING) {
            return false;
        }
        long now = victim.level().getGameTime();
        // 翻滚无敌帧内免疫枪械伤害
        if (now <= victimData.dodgeIFramesUntil) {
            if (shooter != null) {
                shooter.displayClientMessage(Component.translatable("message.noellesroles.rival_blades.dodged")
                        .withStyle(ChatFormatting.AQUA), true);
            }
            return true;
        }
        // 格挡架势中以「优势」触发拼刀，等同于格挡成功
        if (shooter != null && now <= victimData.parryUntil) {
            RivalBladesRoleData shooterData = RoleData.getNullable(RivalBladesRoleData.class, shooter);
            if (shooterData != null && now >= shooterData.clashCooldownUntil) {
                int favorA = now <= victimData.parryPerfectUntil ? -15 : -8;
                if (RivalBladeClashManager.startClash(shooter, victim, favorA)) {
                    return true;
                }
            }
        }
        applyRivalVirtualDamage(victim, shooter, GUN_DAMAGE, deathReason);
        return true;
    }

    /**
     * 对「对立双刀」玩家结算虚拟伤害。
     *
     * <p>护盾已改为「增加虚拟血量上限」：每层护盾折算 {@link RivalBladesRules#VIRTUAL_HP_PER_SHIELD}
     * 点额外虚拟血量上限（见 {@link #syncShieldVirtualHealth}），因此这里不再把护盾当作独立的吸收层，
     * 伤害<b>直接扣虚拟血量</b>，只有血量归零才判死。</p>
     *
     * <p>每次扣血后根据「剩余血量能撑几层护盾」同步护盾层数，表现为：</p>
     * <ul>
     *   <li>血量跌破一层护盾的折算值时，盾层随之减少（与原先「破盾」观感一致）；</li>
     *   <li>盾层减少会同步压低血量上限，再次受击不会额外吃亏；</li>
     *   <li>盾层耗尽后才真正开始掉最后一段血，直到 0 判死。</li>
     * </ul>
     */
    public static boolean applyRivalVirtualDamage(
            ServerPlayer victim, @Nullable ServerPlayer attacker, int damage, ResourceLocation deathReason) {
        if (victim == null || damage <= 0 || !GameUtils.isPlayerAliveAndSurvival(victim)) {
            return false;
        }
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(victim.level());
        if (game == null || !game.isRole(victim, org.agmas.noellesroles.role.ModRoles.RIVAL_BLADES)) {
            return false;
        }

        DreamHealthComponent healthComp = DreamHealthComponent.KEY.get(victim);
        SREArmorPlayerComponent armorComp = SREArmorPlayerComponent.KEY.get(victim);
        long gameTime = victim.level().getGameTime();
        int shieldsBefore = armorComp.getArmor();
        // 先把上限对齐到当前护盾层数，避免上限与盾层不一致导致「多出来的血量」
        syncShieldVirtualHealth(victim, shieldsBefore);

        int currentHp = healthComp.getEffectiveHealth(gameTime);
        int newHp = Math.max(0, currentHp - damage);
        boolean died = newHp <= 0;

        // 基础虚拟血量不算护盾；只有额外血量区间还能覆盖的层数会保留。
        int shieldsAfter = died ? 0
                : RivalBladesRules.shieldLayersForVirtualHealth(newHp, DreamHealthComponent.maxHealth());
        int broken = Math.max(0, shieldsBefore - shieldsAfter);

        // 先写入最终盾层与血量，再通知破盾事件，避免监听器读取旧的上限。
        healthComp.setHealth(newHp);
        if (shieldsAfter != shieldsBefore) {
            armorComp.setArmor(shieldsAfter, true);
            syncShieldVirtualHealth(victim, shieldsAfter);
        }
        for (int i = 0; i < broken; i++) {
            victim.displayClientMessage(Component.translatable("message.bartender.armor_broke_self")
                    .withStyle(ChatFormatting.YELLOW), true);
            victim.playNotifySound(TMMSounds.ITEM_PSYCHO_ARMOUR, SoundSource.MASTER, 4.0F, 1.0F);
            if (SRE.REPLAY_MANAGER != null) {
                SRE.REPLAY_MANAGER.breakArmor(victim.getUUID());
            }
            if (attacker != null) {
                ServerPlayNetworking.send(attacker,
                        new BreakArmorPayload(victim.getX(), victim.getY(), victim.getZ()));
            }
            OnShieldBroken.EVENT.invoker().onShieldBroken(victim, attacker);
        }
        if (attacker != null) {
            SpecialWeaponHitFeedback.hit(attacker, victim);
            markCombat(attacker, victim, victim.level().getGameTime());
        }

        // 命中 / 受击的画面反馈：打出者轻微顿帧感，挨打者更强的红闪与震屏；破盾时再加重一档
        if (attacker != null) {
            float strength = Math.min(1.0F, 0.30F + damage / 40.0F);
            RivalBladeFx.hit(attacker, victim, strength, broken > 0);
        }

        if (died) {
            killRivalAuthorized(victim, attacker, deathReason);
        }
        return true;
    }

    /**
     * 把虚拟血量上限同步为「基础血量 + 当前护盾层数 × 10」。
     *
     * <p>只改上限，不动“本来就没超”的当前血量；但上限被压低时（例如护盾层数被钳制、
     * 或从高盾状态回落），当前血量会高于新上限，表现为血条溢出、回满后数值异常。
     * 因此这里在上限变化后把当前血量夹回 {@code [0, 新上限]}。需要直接回满时，
     * 请调用 {@link #setShieldsAndVirtualHealth} 并传 {@code refill = true}。</p>
     */
    public static void syncShieldVirtualHealth(ServerPlayer player, int shields) {
        DreamHealthComponent healthComp = DreamHealthComponent.KEY.get(player);
        int bonus = RivalBladesRules.bonusVirtualHealthForShields(shields);
        if (healthComp.bonusMaxHealth == bonus) return;
        int current = healthComp.getEffectiveHealth(player.level().getGameTime());
        healthComp.setBonusMaxHealth(bonus);
        int newMax = healthComp.effectiveMaxHealth();
        if (current > newMax) healthComp.setHealth(newMax);
    }

    /**
     * 设置护盾层数并同步虚拟血量上限；{@code refill} 为 {@code true} 时把血量一起补满。
     *
     * <p>这里是<b>护盾层数的唯一收口点</b>：层数会被钳制到
     * {@link RivalBladesRules#MAX_VIRTUAL_HP_SHIELDS}，因此无论常规开局、锦标赛击杀奖励
     * 还是补配目标，都不可能把盾堆到上限之上。</p>
     */
    public static void setShieldsAndVirtualHealth(ServerPlayer player, int shields, boolean refill) {
        int capped = clampShields(shields);
        SREArmorPlayerComponent armorComp = SREArmorPlayerComponent.KEY.get(player);
        armorComp.setArmor(capped, true);
        syncShieldVirtualHealth(player, capped);
        if (refill) {
            DreamHealthComponent.KEY.get(player)
                    .setHealth(DreamHealthComponent.KEY.get(player).effectiveMaxHealth());
        }
    }

    /** 把护盾层数钳制到 {@code [0, MAX_VIRTUAL_HP_SHIELDS]} 的合法区间。 */
    public static int clampShields(int shields) {
        return Math.max(0, Math.min(shields, RivalBladesRules.MAX_VIRTUAL_HP_SHIELDS));
    }

    public static void markCombat(ServerPlayer a, ServerPlayer b, long now) {
        RivalBladesRoleData dA = RoleData.getNullable(RivalBladesRoleData.class, a);
        RivalBladesRoleData dB = RoleData.getNullable(RivalBladesRoleData.class, b);
        if (dA != null) {
            dA.lastCombatGameTime = now;
            dA.outOfCombatTicks = 0;
        }
        if (dB != null) {
            dB.lastCombatGameTime = now;
            dB.outOfCombatTicks = 0;
        }
    }

    @Nullable
    private static ServerPlayer getAliveRival(ServerPlayer self, RivalBladesRoleData data) {
        if (data.rivalUuid == null) {
            return null;
        }
        ServerPlayer rival = self.serverLevel().getServer().getPlayerList().getPlayer(data.rivalUuid);
        if (rival == null || rival.serverLevel() != self.serverLevel()
                || !GameUtils.isPlayerAliveAndSurvival(rival) || !RivalBladesRole.isDueling(rival)) {
            return null;
        }
        return rival;
    }

    private static boolean isFacing(ServerPlayer attacker, ServerPlayer target, double minDot) {
        Vec3 look = attacker.getLookAngle();
        Vec3 toTarget = target.getEyePosition().subtract(attacker.getEyePosition());
        if (toTarget.lengthSqr() < 1e-6) {
            return true;
        }
        return look.normalize().dot(toTarget.normalize()) >= minDot;
    }

    public static int sideColor(RivalBladesRoleData data) {
        return data.side == 1 ? RivalBladesRules.COLOR_AZURE : RivalBladesRules.COLOR_CRIMSON;
    }

    public static void broadcastCombatFx(
            ServerLevel level, UUID actorId, int fxType, int colorRgb,
            Vec3 origin, Vec3 dir, float shakeIntensity) {
        RivalBladeCombatFxS2CPacket packet = new RivalBladeCombatFxS2CPacket(
                actorId, fxType, colorRgb,
                origin.x, origin.y, origin.z,
                dir.x, dir.y, dir.z, shakeIntensity);
        for (ServerPlayer viewer : level.players()) {
            if (viewer.distanceToSqr(origin) <= 64.0D * 64.0D) {
                ServerPlayNetworking.send(viewer, packet);
            }
        }
    }

    public static void grantTacticalItem(ServerPlayer player, ItemStack stack, String translationKey) {
        if (player == null || stack.isEmpty()) {
            return;
        }
        player.getInventory().placeItemBackInInventory(stack);
        player.inventoryMenu.broadcastChanges();
        player.playNotifySound(SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.9F, 1.2F);
        player.displayClientMessage(Component.translatable(translationKey).withStyle(ChatFormatting.GOLD), true);
    }

    public static void clearLungeFor(UUID uuid) {
        ACTIVE_LUNGES.remove(uuid);
    }

    public static ItemStack[] replenishCandidates() {
        return new ItemStack[]{
                ModItems.SLIME_GRENADE.getDefaultInstance(),
                ModItems.INCENDIARY_GRENADE.getDefaultInstance(),
                io.wifi.starrailexpress.index.TMMItems.GRENADE.getDefaultInstance(),
                io.wifi.starrailexpress.index.TMMItems.REVOLVER.getDefaultInstance()
        };
    }
}
