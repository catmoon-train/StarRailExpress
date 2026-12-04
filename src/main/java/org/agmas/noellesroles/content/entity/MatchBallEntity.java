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
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemCooldowns;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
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
 * 比赛用球投掷物实体：
 * <ul>
 *   <li>飞行命中玩家：击退、短暂减速、所有技能冷却 +40%、无法使用物品 5 秒、造成虚拟伤害。</li>
 *   <li>未命中任何玩家而落地：变为「活球」持续 5 秒，前锋走近回收返还 50 金币，杀手踩碎直接消失且不返还。</li>
 * </ul>
 */
public class MatchBallEntity extends NoHeavyWaterInfluencedThrowableItemProjectile {

    private static final EntityDataAccessor<Boolean> DATA_LIVE_BALL =
            SynchedEntityData.defineId(MatchBallEntity.class, EntityDataSerializers.BOOLEAN);

    private static final int LIVE_BALL_DURATION_TICKS = 5 * 20;
    private static final int RECOVER_REFUND_COINS = 50;
    private static final double LIVE_BALL_PICKUP_RADIUS = 1.25D;
    private static final DustParticleOptions LIVE_BALL_PARTICLE =
            new DustParticleOptions(new Vector3f(1.0F, 0.88F, 0.35F), 0.9F);

    private int virtualDamage = 9;
    private int liveBallTicks = 0;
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
        builder.define(DATA_LIVE_BALL, false);
    }

    public boolean isLiveBall() {
        return this.entityData.get(DATA_LIVE_BALL);
    }

    public void setLiveBall(boolean live) {
        this.entityData.set(DATA_LIVE_BALL, live);
    }

    public void setVirtualDamage(int damage) {
        this.virtualDamage = Math.max(9, damage);
    }

    @Override
    protected boolean canHitEntity(Entity entity) {
        return !isLiveBall() && entity != getOwner() && super.canHitEntity(entity);
    }

    @Override
    protected void onHitEntity(EntityHitResult hitResult) {
        super.onHitEntity(hitResult);
        if (!(this.level() instanceof ServerLevel serverLevel) || isLiveBall() || this.hitPlayer) {
            return;
        }
        if (!(hitResult.getEntity() instanceof ServerPlayer victim)
                || !GameUtils.isPlayerAliveAndSurvival(victim)
                || victim == getOwner()) {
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

        // 造成虚拟伤害（基础 9 点，随速度加成）
        int dmg = Math.max(9, this.virtualDamage);
        ServerPlayer attacker = getOwner() instanceof ServerPlayer sp ? sp : null;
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

        this.discard();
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
    protected void onHitBlock(BlockHitResult blockHitResult) {
        super.onHitBlock(blockHitResult);
        if (!this.level().isClientSide && !isLiveBall() && !this.hitPlayer) {
            setLiveBall(true);
            this.liveBallTicks = LIVE_BALL_DURATION_TICKS;
            this.setDeltaMovement(Vec3.ZERO);
            this.setNoGravity(true);

            Vec3 loc = blockHitResult.getLocation().add(
                    blockHitResult.getDirection().getStepX() * 0.15D,
                    Math.max(0.15D, blockHitResult.getDirection().getStepY() * 0.15D),
                    blockHitResult.getDirection().getStepZ() * 0.15D);
            this.setPos(loc.x, loc.y, loc.z);

            this.level().playSound(null, this.getX(), this.getY(), this.getZ(),
                    SoundEvents.SLIME_BLOCK_STEP, SoundSource.PLAYERS, 0.7F, 1.2F);
        }
    }

    @Override
    public void tick() {
        if (isLiveBall()) {
            if (this.level() instanceof ServerLevel serverLevel) {
                this.liveBallTicks--;
                if (this.liveBallTicks <= 0) {
                    serverLevel.sendParticles(ParticleTypes.POOF, getX(), getY() + 0.1D, getZ(),
                            6, 0.15D, 0.1D, 0.15D, 0.02D);
                    this.discard();
                    return;
                }

                if (this.liveBallTicks % 5 == 0) {
                    serverLevel.sendParticles(LIVE_BALL_PARTICLE, getX(), getY() + 0.18D, getZ(),
                            2, 0.12D, 0.08D, 0.12D, 0.0D);
                }

                SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(serverLevel);
                AABB area = this.getBoundingBox().inflate(LIVE_BALL_PICKUP_RADIUS);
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
                    } else if (gameWorld.isKillerTeam(player)) {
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
                        return;
                    }
                }
            }
            return;
        }

        super.tick();
        if (!this.level().isClientSide && this.tickCount > 200) {
            this.discard();
        }
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("VirtualDamage", this.virtualDamage);
        tag.putInt("LiveBallTicks", this.liveBallTicks);
        tag.putBoolean("IsLiveBall", isLiveBall());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("VirtualDamage")) {
            this.virtualDamage = Math.max(9, tag.getInt("VirtualDamage"));
        }
        this.liveBallTicks = tag.getInt("LiveBallTicks");
        setLiveBall(tag.getBoolean("IsLiveBall"));
        if (isLiveBall()) {
            this.setNoGravity(true);
            this.setDeltaMovement(Vec3.ZERO);
        }
    }
}
