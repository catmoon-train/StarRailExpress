/*
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package org.agmas.noellesroles.role_data.innocence;

import io.wifi.starrailexpress.api.data.RoleDataContext;
import io.wifi.starrailexpress.api.impl.SimpleRoleData;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.game.roles.innocence.striker.StrikerRole;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.role.ModRoles;
import org.jetbrains.annotations.NotNull;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * 前锋（Striker）职业数据组件。
 *
 * <p>
 * 主动技能「跑位」：基础持续 8 秒、单次施法总上限 30 秒；开启后 +20% 移速与无碰撞并留下淡色传球轨迹；
 * 撞过/经过玩家（单人冷却 5 秒）移速 +10%、持续时间 +1.5 秒；
 * 技能期间再次按技能键向前快速冲锋 1.5 格，若此时处于目标背后则触发一次「射门标记」（单人冷却 5 秒）；
 * 跑位结束后开始计算 60 秒技能冷却。
 */
public class StrikerRoleData extends SimpleRoleData {

    public static final ResourceLocation SPEED_MODIFIER_ID = Noellesroles.id("striker_positioning_speed");

    public static final int BASE_DURATION_TICKS = 8 * 20;
    public static final int MAX_TOTAL_DURATION_TICKS = 30 * 20;
    public static final int EXTEND_DURATION_TICKS = 30; // +1.5s
    public static final double BASE_SPEED_BONUS = 0.20D;
    public static final double BYPASS_SPEED_BONUS = 0.10D;
    public static final int MAX_BYPASS_STACKS = 10;

    public static final int TARGET_COOLDOWN_TICKS = 5 * 20;
    public static final int MARK_GLOW_TICKS = 2 * 20;
    public static final int DEBUFF_DURATION_TICKS = 5 * 20;
    public static final int FALL_DURATION_TICKS = 2 * 20;

    public static final double DASH_DISTANCE = 1.5D;
    public static final int DASH_COOLDOWN_TICKS = 10;
    public static final double BYPASS_RANGE_XZ = 1.35D;
    public static final double BYPASS_RANGE_Y = 1.6D;
    public static final double DASH_MARK_RANGE_XZ = 2.2D;
    public static final double DASH_MARK_RANGE_Y = 1.8D;

    private static final DustParticleOptions PASS_TRAIL_PARTICLE =
            new DustParticleOptions(new Vector3f(0.75F, 0.92F, 1.0F), 0.9F);
    private static final DustParticleOptions MARK_GOLD_PARTICLE =
            new DustParticleOptions(new Vector3f(1.0F, 0.80F, 0.20F), 1.1F);

    private int positioningTicks = 0;
    private int totalActiveTicks = 0;
    private int bypassStacks = 0;
    private long nextDashAllowedTick = 0L;
    /** 服务端记录每个目标的经过加速冷却截止 tick（5 秒）。 */
    private final Map<UUID, Long> targetBypassCooldownUntil = new HashMap<>();
    /** 服务端记录每个目标的射门标记冷却截止 tick（5 秒）。 */
    private final Map<UUID, Long> targetMarkCooldownUntil = new HashMap<>();
    /** 同步给前锋本人客户端：目标在自己视野内发光的截止游戏时间（2 秒）。 */
    private final Map<UUID, Long> targetGlowUntil = new HashMap<>();
    /** 服务端记录上一 tick 位置，用于插值绘制平顺的淡色传球轨迹。 */
    private Vec3 lastTrailPos = null;

    public StrikerRoleData(RoleDataContext context) {
        super(context);
    }

    @Override
    public void init() {
        this.positioningTicks = 0;
        this.totalActiveTicks = 0;
        this.bypassStacks = 0;
        this.nextDashAllowedTick = 0L;
        this.targetBypassCooldownUntil.clear();
        this.targetMarkCooldownUntil.clear();
        this.targetGlowUntil.clear();
        this.lastTrailPos = null;
        if (!player.level().isClientSide()) {
            removeSpeedModifier();
            player.removeEffect(ModEffects.NO_COLLIDE);
        }
        this.sync();
    }

    @Override
    public void clear() {
        init();
    }

    @Override
    public boolean shouldSyncWith(ServerPlayer p) {
        return this.player == p;
    }

    @Override
    public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        tag.putInt("positioningTicks", this.positioningTicks);
        tag.putInt("bypassStacks", this.bypassStacks);
        long now = player.level() != null ? player.level().getGameTime() : 0L;
        CompoundTag glowTag = new CompoundTag();
        for (Map.Entry<UUID, Long> entry : this.targetGlowUntil.entrySet()) {
            if (entry.getValue() > now) {
                glowTag.putLong(entry.getKey().toString(), entry.getValue());
            }
        }
        tag.put("targetGlowUntil", glowTag);
    }

    @Override
    public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        this.positioningTicks = tag.getInt("positioningTicks");
        this.bypassStacks = tag.getInt("bypassStacks");
        this.targetGlowUntil.clear();
        if (tag.contains("targetGlowUntil")) {
            CompoundTag glowTag = tag.getCompound("targetGlowUntil");
            for (String key : glowTag.getAllKeys()) {
                try {
                    UUID uuid = UUID.fromString(key);
                    this.targetGlowUntil.put(uuid, glowTag.getLong(key));
                } catch (IllegalArgumentException ignored) {
                }
            }
        }
    }

    /**
     * 技能键按下统一入口：
     * <ul>
     *   <li>未处于跑位时：开启「跑位」。</li>
     *   <li>跑位期间再次按下：向前快速冲锋 1.5 格，若此时位于目标背后则触发一次「射门标记」。</li>
     * </ul>
     */
    public boolean onSkillPress(ServerPlayer sp) {
        if (!GameUtils.isPlayerAliveAndSurvival(sp)) {
            return false;
        }
        if (this.positioningTicks <= 0) {
            if (!SREAbilityPlayerComponent.KEY.get(sp).canUseSkill(StrikerRole.SKILL_ID)) {
                return false;
            }
            return activatePositioning(sp);
        }
        return performDashAndTryMark(sp);
    }

    private boolean activatePositioning(ServerPlayer sp) {
        this.positioningTicks = BASE_DURATION_TICKS;
        this.totalActiveTicks = 0;
        this.bypassStacks = 0;
        this.nextDashAllowedTick = sp.level().getGameTime() + 4;
        this.lastTrailPos = sp.position();
        applySpeedModifier(sp, BASE_SPEED_BONUS);
        sp.addEffect(new MobEffectInstance(ModEffects.NO_COLLIDE, this.positioningTicks, 0, true, false, false));

        sp.serverLevel().playSound(null, sp.getX(), sp.getY(), sp.getZ(),
                SoundEvents.BREEZE_JUMP, SoundSource.PLAYERS, 0.9F, 1.15F);
        sp.displayClientMessage(
                Component.translatable("message.noellesroles.striker.positioning_started")
                        .withStyle(ChatFormatting.AQUA),
                true);
        this.sync();
        return true;
    }

    private boolean performDashAndTryMark(ServerPlayer sp) {
        long now = sp.level().getGameTime();
        if (now < this.nextDashAllowedTick) {
            return false;
        }
        this.nextDashAllowedTick = now + DASH_COOLDOWN_TICKS;

        Vec3 look = sp.getLookAngle();
        Vec3 forward = new Vec3(look.x, 0.0D, look.z);
        if (forward.lengthSqr() < 1.0E-4D) {
            double rad = Math.toRadians(sp.getYRot());
            forward = new Vec3(-Math.sin(rad), 0.0D, Math.cos(rad));
        }
        forward = forward.normalize();

        ServerLevel level = sp.serverLevel();
        Vec3 startPos = sp.position();
        Vec3 desiredOffset = forward.scale(DASH_DISTANCE);

        // 在脚部与头部两层做射线裁剪，确保快速冲锋 1.5 格不穿入实心墙体
        double allowedDist = DASH_DISTANCE;
        for (double yOff : new double[] { 0.25D, 1.45D }) {
            Vec3 from = startPos.add(0.0D, yOff, 0.0D);
            Vec3 to = from.add(desiredOffset);
            BlockHitResult hit = level.clip(new ClipContext(
                    from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, sp));
            if (hit.getType() != HitResult.Type.MISS) {
                double dist = hit.getLocation().distanceTo(from) - 0.32D;
                allowedDist = Math.min(allowedDist, Math.max(0.0D, dist));
            }
        }

        Vec3 endPos = startPos.add(forward.scale(allowedDist));
        sp.teleportTo(level, endPos.x, endPos.y, endPos.z, sp.getYRot(), sp.getXRot());
        sp.setDeltaMovement(forward.scale(0.45D));
        sp.hurtMarked = true;

        for (int i = 0; i <= 5; i++) {
            double t = i / 5.0D;
            Vec3 p = startPos.lerp(endPos, t);
            level.sendParticles(PASS_TRAIL_PARTICLE, p.x, p.y + 0.65D, p.z, 2, 0.08D, 0.12D, 0.08D, 0.0D);
        }
        this.lastTrailPos = endPos;
        level.playSound(null, endPos.x, endPos.y, endPos.z(),
                SoundEvents.BREEZE_SLIDE, SoundSource.PLAYERS, 0.85F, 1.25F);

        // 冲锋落点处于目标背后盲区时才触发一次「射门标记」
        ServerPlayer target = findBlindSpotMarkTarget(sp, now);
        if (target != null) {
            applyShotMark(sp, target, now);
        }
        return true;
    }

    private ServerPlayer findBlindSpotMarkTarget(ServerPlayer sp, long now) {
        ServerPlayer best = null;
        double bestDistSqr = Double.MAX_VALUE;
        for (ServerPlayer other : sp.serverLevel().players()) {
            if (other == sp || !GameUtils.isPlayerAliveAndSurvival(other)) {
                continue;
            }
            double dx = sp.getX() - other.getX();
            double dz = sp.getZ() - other.getZ();
            double distSqr = dx * dx + dz * dz;
            if (distSqr > DASH_MARK_RANGE_XZ * DASH_MARK_RANGE_XZ) {
                continue;
            }
            if (Math.abs(other.getY() - sp.getY()) > DASH_MARK_RANGE_Y) {
                continue;
            }
            Vec3 targetLook = new Vec3(other.getLookAngle().x, 0.0D, other.getLookAngle().z);
            Vec3 toStriker = new Vec3(dx, 0.0D, dz);
            if (targetLook.lengthSqr() <= 1.0E-4D || toStriker.lengthSqr() <= 1.0E-4D) {
                continue;
            }
            double dot = targetLook.normalize().dot(toStriker.normalize());
            if (dot >= -0.25D || !sp.hasLineOfSight(other)) {
                continue;
            }
            long cdUntil = this.targetMarkCooldownUntil.getOrDefault(other.getUUID(), 0L);
            if (cdUntil > now) {
                continue;
            }
            if (distSqr < bestDistSqr) {
                bestDistSqr = distSqr;
                best = other;
            }
        }
        return best;
    }

    @Override
    public void serverTick() {
        if (!(player instanceof ServerPlayer sp)) {
            return;
        }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(sp.level());
        boolean validStriker = gameWorld.isRole(sp, ModRoles.STRIKER) && GameUtils.isPlayerAliveAndSurvival(sp);
        if (!validStriker) {
            if (this.positioningTicks > 0 || hasSpeedModifier(sp)) {
                endPositioning(sp, false);
            }
            return;
        }

        long now = sp.level().getGameTime();
        boolean glowExpired = pruneExpiredGlow(now);
        if (this.positioningTicks <= 0) {
            if (glowExpired) {
                this.sync();
            }
            return;
        }

        this.positioningTicks--;
        this.totalActiveTicks++;
        spawnPassingTrail(sp, now);
        checkBypassPlayers(sp, now);

        if (this.positioningTicks <= 0 || this.totalActiveTicks >= MAX_TOTAL_DURATION_TICKS) {
            endPositioning(sp, true);
        } else if (this.positioningTicks % 20 == 0 || glowExpired) {
            this.sync();
        }
    }

    private boolean pruneExpiredGlow(long now) {
        boolean removed = false;
        Iterator<Map.Entry<UUID, Long>> it = this.targetGlowUntil.entrySet().iterator();
        while (it.hasNext()) {
            if (it.next().getValue() <= now) {
                it.remove();
                removed = true;
            }
        }
        return removed;
    }

    private void spawnPassingTrail(ServerPlayer sp, long now) {
        Vec3 currentPos = sp.position();
        if (now % 2 == 0) {
            ServerLevel level = sp.serverLevel();
            Vec3 prev = this.lastTrailPos != null ? this.lastTrailPos : currentPos;
            for (int i = 1; i <= 3; i++) {
                double t = i / 3.0D;
                double px = prev.x + (currentPos.x - prev.x) * t;
                double py = prev.y + (currentPos.y - prev.y) * t + 0.25D;
                double pz = prev.z + (currentPos.z - prev.z) * t;
                level.sendParticles(PASS_TRAIL_PARTICLE, px, py, pz, 1, 0.06D, 0.04D, 0.06D, 0.0D);
            }
            this.lastTrailPos = currentPos;
        } else if (this.lastTrailPos == null) {
            this.lastTrailPos = currentPos;
        }
    }

    /** 撞过/经过玩家时增加移速 +10%、持续时间 +1.5 秒（单目标 5 秒冷却，总时长不超过 30 秒）。 */
    private void checkBypassPlayers(ServerPlayer sp, long now) {
        for (ServerPlayer other : sp.serverLevel().players()) {
            if (other == sp || !GameUtils.isPlayerAliveAndSurvival(other)) {
                continue;
            }
            double dx = sp.getX() - other.getX();
            double dz = sp.getZ() - other.getZ();
            if (dx * dx + dz * dz > BYPASS_RANGE_XZ * BYPASS_RANGE_XZ) {
                continue;
            }
            if (Math.abs(other.getY() - sp.getY()) > BYPASS_RANGE_Y) {
                continue;
            }
            long cdUntil = this.targetBypassCooldownUntil.getOrDefault(other.getUUID(), 0L);
            if (cdUntil > now) {
                continue;
            }

            this.targetBypassCooldownUntil.put(other.getUUID(), now + TARGET_COOLDOWN_TICKS);
            if (this.bypassStacks < MAX_BYPASS_STACKS) {
                this.bypassStacks++;
            }
            int remainingCap = Math.max(0, MAX_TOTAL_DURATION_TICKS - this.totalActiveTicks);
            this.positioningTicks = Math.min(remainingCap, this.positioningTicks + EXTEND_DURATION_TICKS);

            double speedBonus = BASE_SPEED_BONUS + this.bypassStacks * BYPASS_SPEED_BONUS;
            applySpeedModifier(sp, speedBonus);
            sp.addEffect(new MobEffectInstance(ModEffects.NO_COLLIDE,
                    Math.max(1, this.positioningTicks), 0, true, false, false));

            sp.playNotifySound(SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.65F, 1.3F);
            int bonusPct = (int) Math.round(speedBonus * 100.0D);
            sp.displayClientMessage(
                    Component.translatable("message.noellesroles.striker.bypassed_player", other.getName(), bonusPct)
                            .withStyle(ChatFormatting.AQUA),
                    true);
            this.sync();
        }
    }

    private void applyShotMark(ServerPlayer striker, ServerPlayer target, long now) {
        this.targetMarkCooldownUntil.put(target.getUUID(), now + TARGET_COOLDOWN_TICKS);
        this.targetGlowUntil.put(target.getUUID(), now + MARK_GLOW_TICKS);

        // 手疾 V（amplifier=4）、真容、瘸腿、无法使用物品，均持续 5s
        target.addEffect(new MobEffectInstance(ModEffects.HAND_TREMOR, DEBUFF_DURATION_TICKS, 4, false, true, true));
        target.addEffect(new MobEffectInstance(ModEffects.TRUE_SKIN, DEBUFF_DURATION_TICKS, 0, false, true, true));
        target.addEffect(new MobEffectInstance(ModEffects.LIMP, DEBUFF_DURATION_TICKS, 0, false, true, true));
        target.addEffect(new MobEffectInstance(ModEffects.USED_BANED, DEBUFF_DURATION_TICKS, 0, false, true, true));
        // 跌倒在地上
        target.addEffect(new MobEffectInstance(ModEffects.SWIM_POSE, FALL_DURATION_TICKS, 0, false, false, true));
        target.setPose(Pose.SWIMMING);

        // 推开目标
        Vec3 pushDir = new Vec3(target.getX() - striker.getX(), 0.0D, target.getZ() - striker.getZ());
        if (pushDir.lengthSqr() < 1.0E-4D) {
            Vec3 look = striker.getLookAngle();
            pushDir = new Vec3(look.x, 0.0D, look.z);
        }
        if (pushDir.lengthSqr() >= 1.0E-4D) {
            pushDir = pushDir.normalize();
            target.setDeltaMovement(pushDir.x * 0.85D, 0.28D, pushDir.z * 0.85D);
            target.hurtMarked = true;
        }

        ServerLevel level = striker.serverLevel();
        level.sendParticles(MARK_GOLD_PARTICLE, target.getX(), target.getY() + 1.0D, target.getZ(),
                18, 0.35D, 0.45D, 0.35D, 0.05D);
        level.sendParticles(ParticleTypes.CRIT, target.getX(), target.getY() + 1.0D, target.getZ(),
                10, 0.3D, 0.3D, 0.3D, 0.1D);
        level.playSound(null, target.getX(), target.getY(), target.getZ(),
                SoundEvents.PLAYER_ATTACK_KNOCKBACK, SoundSource.PLAYERS, 0.9F, 1.1F);

        striker.displayClientMessage(
                Component.translatable("message.noellesroles.striker.shot_marked", target.getName())
                        .withStyle(ChatFormatting.GOLD),
                true);
        target.displayClientMessage(
                Component.translatable("message.noellesroles.striker.marked_by_striker")
                        .withStyle(ChatFormatting.RED),
                true);

        this.sync();
    }

    private void endPositioning(ServerPlayer sp, boolean startCooldown) {
        this.positioningTicks = 0;
        this.totalActiveTicks = 0;
        this.bypassStacks = 0;
        this.lastTrailPos = null;
        removeSpeedModifier();
        sp.removeEffect(ModEffects.NO_COLLIDE);
        if (startCooldown) {
            SREAbilityPlayerComponent ability = SREAbilityPlayerComponent.KEY.get(sp);
            ability.setSkillCooldown(StrikerRole.SKILL_ID, StrikerRole.COOLDOWN_TICKS);
            ability.setCooldown(StrikerRole.COOLDOWN_TICKS);
            sp.displayClientMessage(
                    Component.translatable("message.noellesroles.striker.positioning_ended")
                            .withStyle(ChatFormatting.GRAY),
                    true);
        }
        this.sync();
    }

    private void applySpeedModifier(ServerPlayer sp, double amount) {
        AttributeInstance attr = sp.getAttribute(Attributes.MOVEMENT_SPEED);
        if (attr == null) {
            return;
        }
        attr.removeModifier(SPEED_MODIFIER_ID);
        attr.addTransientModifier(new AttributeModifier(
                SPEED_MODIFIER_ID, amount, AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
    }

    private boolean hasSpeedModifier(ServerPlayer sp) {
        AttributeInstance attr = sp.getAttribute(Attributes.MOVEMENT_SPEED);
        return attr != null && attr.getModifier(SPEED_MODIFIER_ID) != null;
    }

    private void removeSpeedModifier() {
        AttributeInstance attr = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (attr != null) {
            attr.removeModifier(SPEED_MODIFIER_ID);
        }
    }

    public boolean isPositioningActive() {
        return this.positioningTicks > 0;
    }

    public int getPositioningTicks() {
        return this.positioningTicks;
    }

    public int getSpeedBonusPercent() {
        return this.positioningTicks > 0 ? 20 + this.bypassStacks * 10 : 0;
    }

    public boolean isTargetGlowing(UUID uuid, long gameTime) {
        Long until = this.targetGlowUntil.get(uuid);
        return until != null && until > gameTime;
    }
}
