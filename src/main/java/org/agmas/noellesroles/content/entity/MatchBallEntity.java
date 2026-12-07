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

package org.agmas.noellesroles.content.entity;

import io.wifi.starrailexpress.api.RoleSkill;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.content.entity.no_water_influenced.NoHeavyWaterInfluencedThrowableItemProjectile;
import io.wifi.starrailexpress.customitem.CustomItemCooldownKeys;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.network.CustomItemCooldownS2CPayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemCooldowns;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.roles.innocence.striker.StrikerRole;
import org.agmas.noellesroles.game.roles.killer.dream.DreamHealthComponent;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role.ModRoles;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * 比赛用球投掷物实体（3D 弹跳与滚动物理）：
 * <ul>
 *   <li>飞行首次命中玩家前：命中造成击退、短暂减速、所有技能冷却 +40%、无法使用物品 5 秒、造成虚拟伤害（基础 6 点），随后同样成为滚动球。</li>
 *   <li>触碰方块反弹/落地：变为滚动球继续按 3D 物理弹跳滚动 5 秒，前锋走近回收返还 50 金币，其他玩家右键滚动球可将其踩碎且不返还。</li>
 * </ul>
 */
public class MatchBallEntity extends NoHeavyWaterInfluencedThrowableItemProjectile {

    private static final EntityDataAccessor<Boolean> DATA_ROLLING_BALL =
            SynchedEntityData.defineId(MatchBallEntity.class, EntityDataSerializers.BOOLEAN);

    private static final int BASE_VIRTUAL_DAMAGE = 6;
    private static final int ROLLING_BALL_DURATION_TICKS = 5 * 20;
    private static final int RECOVER_REFUND_COINS = 50;
    private static final double ROLLING_BALL_PICKUP_RADIUS = 1.25D;
    private static final DustParticleOptions ROLLING_BALL_PARTICLE =
            new DustParticleOptions(new Vector3f(1.0F, 0.88F, 0.35F), 0.9F);

    public float rollAngle = 0.0F;
    public float prevRollAngle = 0.0F;
    private float visualYaw = 0.0F;

    private int virtualDamage = BASE_VIRTUAL_DAMAGE;
    private int rollingTicks = 0;
    private boolean hitPlayer = false;

    public MatchBallEntity(EntityType<? extends NoHeavyWaterInfluencedThrowableItemProjectile> entityType, Level world) {
        super(entityType, world);
    }

    @Override
    protected Item getDefaultItem() {
        return ModItems.MATCH_BALL;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_ROLLING_BALL, false);
    }

    public boolean isRollingBall() {
        return this.entityData.get(DATA_ROLLING_BALL);
    }

    public void setRollingBall(boolean rolling) {
        this.entityData.set(DATA_ROLLING_BALL, rolling);
    }

    @Override
    public boolean isPickable() {
        return isRollingBall();
    }

    /** 前锋之外任意阵营的玩家右键滚动球即可踩碎；前锋仍靠走近回收。 */
    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        if (!isRollingBall() || !(this.level() instanceof ServerLevel serverLevel)
                || !(player instanceof ServerPlayer serverPlayer)
                || !GameUtils.isPlayerAliveAndSurvival(player)) {
            return InteractionResult.PASS;
        }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(serverLevel);
        if (gameWorld.isRole(player, ModRoles.STRIKER)) {
            return InteractionResult.PASS;
        }
        stompRollingBall(serverLevel, serverPlayer);
        return InteractionResult.CONSUME;
    }

    private void stompRollingBall(ServerLevel serverLevel, ServerPlayer player) {
        serverLevel.playSound(null, getX(), getY(), getZ(),
                SoundEvents.TURTLE_EGG_CRACK, SoundSource.PLAYERS, 0.9F, 0.9F);
        serverLevel.sendParticles(ParticleTypes.SMOKE, getX(), getY() + 0.15D, getZ(),
                10, 0.2D, 0.15D, 0.2D, 0.03D);
        serverLevel.sendParticles(ParticleTypes.CRIT, getX(), getY() + 0.15D, getZ(),
                8, 0.2D, 0.15D, 0.2D, 0.05D);
        player.displayClientMessage(
                Component.translatable("message.noellesroles.striker.ball_stomped_killer")
                        .withStyle(ChatFormatting.YELLOW),
                true);
        if (getOwner() instanceof ServerPlayer owner && owner.isAlive()) {
            owner.displayClientMessage(
                    Component.translatable("message.noellesroles.striker.ball_stomped_owner")
                            .withStyle(ChatFormatting.RED),
                    true);
        }
        this.discard();
    }

    public void setVirtualDamage(int damage) {
        this.virtualDamage = Math.max(BASE_VIRTUAL_DAMAGE, damage);
    }

    public float getVisualYaw() {
        return this.visualYaw;
    }

    @Override
    protected boolean canHitEntity(Entity entity) {
        return !isRollingBall() && entity != getOwner() && super.canHitEntity(entity);
    }

    private void handlePlayerHit(ServerLevel serverLevel, ServerPlayer victim) {
        if (this.hitPlayer || !GameUtils.isPlayerAliveAndSurvival(victim) || victim == getOwner()) {
            return;
        }
        this.hitPlayer = true;

        // 击退方向优先取球水平飞行方向，若水平速度过小则取球到目标的方向
        Vec3 motion = this.getDeltaMovement();
        Vec3 dir = new Vec3(motion.x, 0.0D, motion.z);
        if (dir.lengthSqr() < 1.0E-4D) {
            dir = new Vec3(victim.getX() - this.getX(), 0.0D, victim.getZ() - this.getZ());
        }
        if (dir.lengthSqr() >= 1.0E-4D) {
            dir = dir.normalize();
            victim.setDeltaMovement(dir.x * 0.90D, 0.32D, dir.z * 0.90D);
            victim.hurtMarked = true;
        }

        // 短暂减速（3 秒缓慢 III）与 5 秒无法使用物品
        victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 2, false, true, true));
        victim.addEffect(new MobEffectInstance(ModEffects.USED_BANED, 100, 0, false, true, true));

        // 所有技能冷却 +40%
        extendAllCooldowns(serverLevel, victim, 0.40D);

        // 造成虚拟伤害（基础 6 点，随速度加成）
        int dmg = Math.max(BASE_VIRTUAL_DAMAGE, this.virtualDamage);
        ServerPlayer attacker = getOwner() instanceof ServerPlayer sp ? sp : null;
        if (attacker != null) {
            // 与玉将军飞踹、里昂格斗体术一致：记录前锋为最近攻击者，
            // 使被比赛用球击飞出列车/摔落时的死亡能归属到前锋。
            victim.setLastHurtByMob(attacker);
        }
        DreamHealthComponent.KEY.get(victim).hurt(attacker, dmg, StrikerRole.BALL_DEATH_REASON);

        serverLevel.sendParticles(ParticleTypes.CRIT, victim.getX(), victim.getY() + 1.0D, victim.getZ(),
                18, 0.35D, 0.45D, 0.35D, 0.12D);
        serverLevel.playSound(null, victim.getX(), victim.getY(), victim.getZ(),
                SoundEvents.PLAYER_ATTACK_STRONG, SoundSource.PLAYERS, 1.0F, 1.0F);

        if (attacker != null) {
            attacker.displayClientMessage(
                    Component.translatable("message.noellesroles.striker.ball_hit_attacker", victim.getName(), dmg)
                            .withStyle(ChatFormatting.GOLD),
                    true);
        }
        victim.displayClientMessage(
                Component.translatable("message.noellesroles.striker.ball_hit_victim", dmg)
                        .withStyle(ChatFormatting.RED),
                true);

        // 命中后不再直接碎裂：继续按滚动球存在 5 秒，其他玩家可以右键踩碎。
        setRollingBall(true);
        this.rollingTicks = ROLLING_BALL_DURATION_TICKS;
    }

    private void extendAllCooldowns(ServerLevel level, ServerPlayer victim, double percent) {
        SREGameWorldComponent gw = SREGameWorldComponent.KEY.get(level);
        SRERole victimRole = gw.getRole(victim);
        List<RoleSkill.Definition> skills = victimRole != null ? RoleSkill.getDefinitions(victimRole) : List.of();
        SREAbilityPlayerComponent.KEY.get(victim).increaseAllCooldownsByPercent(percent, skills);

        ItemCooldowns cooldowns = victim.getCooldowns();
        if (!cooldowns.cooldowns.isEmpty()) {
            for (Item item : new ArrayList<>(cooldowns.cooldowns.keySet())) {
                ItemCooldowns.CooldownInstance inst = cooldowns.cooldowns.get(item);
                if (inst == null) {
                    continue;
                }
                int remaining = inst.endTime - cooldowns.tickCount;
                if (remaining <= 0) {
                    continue;
                }
                int next = remaining + Math.max(1, (int) Math.round(remaining * percent));
                cooldowns.addCooldown(item, next);
                if (CustomItemCooldownKeys.isCustomKey(item)) {
                    String customId = CustomItemCooldownKeys.idOf(item);
                    if (customId != null) {
                        ServerPlayNetworking.send(victim, CustomItemCooldownS2CPayload.of(List.of(customId), next));
                    }
                }
            }
        }
    }

    @Override
    public void tick() {
        this.baseTick();

        Vec3 prevPos = this.position();
        Vec3 preVel = this.getDeltaMovement();

        // 飞行阶段（尚未成为滚动球）：射线扫掠检测玩家命中
        if (this.level() instanceof ServerLevel serverLevel && !isRollingBall() && !this.hitPlayer) {
            Vec3 nextPos = prevPos.add(preVel);
            EntityHitResult entityHit = ProjectileUtil.getEntityHitResult(
                    this,
                    prevPos,
                    nextPos,
                    this.getBoundingBox().expandTowards(preVel).inflate(0.25D),
                    this::canHitEntity,
                    preVel.lengthSqr() + 0.5D);
            if (entityHit != null && entityHit.getEntity() instanceof ServerPlayer victim) {
                handlePlayerHit(serverLevel, victim);
                return;
            }
        }

        // 真实 3D 移动 + 方块碰撞弹性反弹与地面滚动阻力
        this.move(MoverType.SELF, preVel);
        Vec3 actual = this.position().subtract(prevPos);

        double vx = preVel.x;
        double vy = preVel.y;
        double vz = preVel.z;
        boolean bounced = false;

        if (this.horizontalCollision) {
            if (Math.abs(preVel.x) > 1.0E-4D && Math.abs(actual.x) < Math.abs(preVel.x) * 0.55D) {
                vx = -preVel.x * 0.65D;
                bounced = true;
            }
            if (Math.abs(preVel.z) > 1.0E-4D && Math.abs(actual.z) < Math.abs(preVel.z) * 0.55D) {
                vz = -preVel.z * 0.65D;
                bounced = true;
            }
        }

        if (this.verticalCollision) {
            if (preVel.y < -0.14D) {
                vy = -preVel.y * 0.58D;
                vx *= 0.86D;
                vz *= 0.86D;
                bounced = true;
            } else if (preVel.y > 0.05D) {
                vy = -preVel.y * 0.50D;
                bounced = true;
            } else {
                vy = 0.0D;
                vx *= 0.88D;
                vz *= 0.88D;
            }
        }

        if (!this.onGround()) {
            vy -= 0.055D;
            vx *= 0.99D;
            vz *= 0.99D;
        } else {
            if (Math.abs(vx) < 0.008D) vx = 0.0D;
            if (Math.abs(vz) < 0.008D) vz = 0.0D;
        }

        this.setDeltaMovement(vx, vy, vz);

        // 更新 3D 视觉朝向与滚转角度
        this.prevRollAngle = this.rollAngle;
        double horizSpeed = Math.hypot(actual.x, actual.z);
        if (horizSpeed > 0.005D) {
            this.visualYaw = (float) (Mth.atan2(-actual.x, actual.z) * Mth.RAD_TO_DEG);
        } else if (this.visualYaw == 0.0F && (Math.abs(preVel.x) > 0.005D || Math.abs(preVel.z) > 0.005D)) {
            this.visualYaw = (float) (Mth.atan2(-preVel.x, preVel.z) * Mth.RAD_TO_DEG);
        }
        double speed3d = actual.length();
        this.rollAngle += (float) ((speed3d / 0.19D) * Mth.RAD_TO_DEG);

        if (bounced && this.level() instanceof ServerLevel serverLevel) {
            float volume = (float) Mth.clamp(preVel.length() * 0.8D, 0.25D, 0.85D);
            serverLevel.playSound(null, getX(), getY(), getZ(),
                    SoundEvents.SLIME_BLOCK_STEP, SoundSource.PLAYERS, volume, 1.15F);
        }

        // 首次触碰任何方块后转为滚动球，同时继续保留 3D 弹跳/滚动物理
        if (!this.level().isClientSide && !isRollingBall() && !this.hitPlayer
                && (this.horizontalCollision || this.verticalCollision || this.onGround())) {
            setRollingBall(true);
            this.rollingTicks = ROLLING_BALL_DURATION_TICKS;
        }

        if (isRollingBall()) {
            if (this.level() instanceof ServerLevel serverLevel) {
                this.rollingTicks--;
                if (this.rollingTicks <= 0) {
                    serverLevel.sendParticles(ParticleTypes.POOF, getX(), getY() + 0.1D, getZ(),
                            6, 0.15D, 0.1D, 0.15D, 0.02D);
                    this.discard();
                    return;
                }

                if (this.rollingTicks % 5 == 0) {
                    serverLevel.sendParticles(ROLLING_BALL_PARTICLE, getX(), getY() + 0.18D, getZ(),
                            2, 0.12D, 0.08D, 0.12D, 0.0D);
                }

                SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(serverLevel);
                AABB area = this.getBoundingBox().inflate(ROLLING_BALL_PICKUP_RADIUS);
                List<ServerPlayer> nearby = serverLevel.getEntitiesOfClass(ServerPlayer.class, area,
                        GameUtils::isPlayerAliveAndSurvival);
                nearby.sort(Comparator.comparingDouble(p -> p.distanceToSqr(this)));

                for (ServerPlayer player : nearby) {
                    if (player == getOwner() && gameWorld.isRole(player, ModRoles.STRIKER)) {
                        SREPlayerShopComponent.KEY.get(player).addToBalance(RECOVER_REFUND_COINS);
                        serverLevel.playSound(null, player.getX(), player.getY(), player.getZ(),
                                SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.8F, 1.2F);
                        player.displayClientMessage(
                                Component.translatable("message.noellesroles.striker.ball_recovered", RECOVER_REFUND_COINS)
                                        .withStyle(ChatFormatting.GREEN),
                                true);
                        this.discard();
                        return;
                    }
                }
            }
        } else if (!this.level().isClientSide && this.tickCount > 200) {
            this.discard();
        }
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("VirtualDamage", this.virtualDamage);
        tag.putInt("RollingTicks", this.rollingTicks);
        tag.putBoolean("IsRollingBall", isRollingBall());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("VirtualDamage")) {
            this.virtualDamage = Math.max(BASE_VIRTUAL_DAMAGE, tag.getInt("VirtualDamage"));
        }
        this.rollingTicks = tag.contains("RollingTicks") ? tag.getInt("RollingTicks") : tag.getInt("LiveBallTicks");
        setRollingBall(tag.contains("IsRollingBall") ? tag.getBoolean("IsRollingBall") : tag.getBoolean("IsLiveBall"));
    }
}
