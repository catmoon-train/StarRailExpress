package org.agmas.noellesroles.game.roles.shinjuku;

import io.wifi.starrailexpress.anticheat.ClickAntiCheat;
import io.wifi.starrailexpress.api.hit.HitType;
import io.wifi.starrailexpress.api.hit.SREHitManager;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerMoodComponent;
import io.wifi.starrailexpress.content.item.KnifeItem;
import io.wifi.starrailexpress.content.item.api.SREItemProperties.DropRevolverWhenDead;
import io.wifi.starrailexpress.content.item.api.SREItemProperties.HeldLikeRevolver;
import io.wifi.starrailexpress.event.AllowShootRevolverDrop;
import io.wifi.starrailexpress.event.IsShootBackFire;
import io.wifi.starrailexpress.event.ItemGameplayEvents;
import io.wifi.starrailexpress.event.OnGameEnd;
import io.wifi.starrailexpress.event.OnRevolverUsed;
import io.wifi.starrailexpress.event.ShopEvents;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.traindummy.TrainDummyCombat;
import io.wifi.starrailexpress.traindummy.TrainDummyEntity;
import io.wifi.starrailexpress.training.TrainingRules;
import io.wifi.starrailexpress.util.ParticleFx;
import io.wifi.starrailexpress.util.SREItemUtils;
import io.wifi.starrailexpress.util.TrueFalseResult;
import net.exmo.sre.npc.entity.SreNpcEntity;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.content.effects.StatusAilmentHandler;
import org.agmas.noellesroles.content.entity.PuppeteerBodyEntity;
import org.agmas.noellesroles.content.entity.UndeadEntity;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role.TraitorAndModifiers;
import org.agmas.noellesroles.role_data.killer.SpellbreakerRoleData;
import org.agmas.noellesroles.utils.RoleUtils;
import org.agmas.noellesroles.vehicle.VehicleCombat;
import org.agmas.noellesroles.vehicle.VehicleEntity;
import org.agmas.noellesroles.vehicle.VehicleGunfire;
import org.joml.Vector3f;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/** 仅供返车后使用的单体术式。两种物品只在服务端取目标，不接收客户端提供的命中实体。 */
public final class ShinjukuWeapons {
    private static final double RED_RANGE = 20.0D;
    private static final DustParticleOptions RED = new DustParticleOptions(new Vector3f(1, 0.02F, 0.09F), 1.15F);
    private static final Set<UUID> DISARMED = new HashSet<>();
    private static final ThreadLocal<ServerPlayer> CHECKING_ATTACK = new ThreadLocal<>();

    private ShinjukuWeapons() {}

    public static void register() {
        OnGameEnd.EVENT.register((level, game) -> DISARMED.clear());
        ShopEvents.ALLOW_BUY.register((player, entry) -> !isOrdinaryWeapon(entry.stack())
                || !SREGameWorldComponent.KEY.get(player.level()).isRole(player, ModRoles.SUKUNA));
        ItemGameplayEvents.ALLOW_WORLD_PICKUP.register((player, stack) -> !ShinjukuDuel.locked(player));
        ItemGameplayEvents.ALLOW_KNIFE_ATTACK.register((player, targetId) -> {
            // 原刀击包的部分分支不复核主手，切到空手也不能跳过「解」的蓄力或冷却。
            var role = SREGameWorldComponent.KEY.get(player.level()).getRole(player);
            if (role == ModRoles.SUKUNA || role == ModRoles.GOJO) return CHECKING_ATTACK.get() == player;
            return allowAttack(player, targetId);
        });
        ItemGameplayEvents.ALLOW_GUN_FIRE.register(ShinjukuWeapons::allowAttack);
    }

    static boolean isOrdinaryWeapon(ItemStack stack) {
        return stack.is(TMMItems.KNIFE) || stack.is(TMMItems.REVOLVER) || stack.is(ModItems.SHERIFF_REVOLVER);
    }

    /** 初次赋职和返车共用。原位替换同用途普通武器，不覆盖存档里的物品，也不写入任何冷却。 */
    public static void equip(ServerPlayer player) {
        var role = SREGameWorldComponent.KEY.get(player.level()).getRole(player);
        if ((role != ModRoles.SUKUNA && role != ModRoles.GOJO) || ShinjukuDuel.locked(player)) return;
        boolean knife = role == ModRoles.SUKUNA;
        Item technique = knife ? ModItems.SUKUNA_DISMANTLE : ModItems.GOJO_RED;
        if (!knife && DISARMED.contains(player.getUUID())) return;
        boolean present = SREItemUtils.hasItem(player, technique) || player.containerMenu.getCarried().is(technique);
        var inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            boolean ordinary = knife ? stack.is(TMMItems.KNIFE)
                    : stack.is(TMMItems.REVOLVER) || stack.is(ModItems.SHERIFF_REVOLVER);
            if (!ordinary) continue;
            inventory.setItem(i, present ? ItemStack.EMPTY : technique.getDefaultInstance());
            present = true;
        }
        if (!present) {
            if (SREItemUtils.hasHotbarFreeSlot(player)) SREItemUtils.insertStackInFreeSlot(player, technique.getDefaultInstance());
            else inventory.add(technique.getDefaultInstance());
        }
    }

    // 专属物品不接受普通刀枪包。只有本类在完成服务端校验后才会主动查询同一组武器许可事件。
    private static boolean allowAttack(ServerPlayer player, int targetId) {
        if (ShinjukuDuel.locked(player)) return false;
        var stack = player.getMainHandItem();
        return !(stack.is(ModItems.SUKUNA_DISMANTLE) || stack.is(ModItems.GOJO_RED)) || CHECKING_ATTACK.get() == player;
    }

    private static boolean permitted(ServerPlayer player, Entity target, HitType type) {
        if (target != null && !TrainingRules.canInteract(player, target)) return false;
        if (target instanceof Player victim && ShinjukuDuel.locked(victim)) return false;
        if (target instanceof PuppeteerBodyEntity body && ShinjukuDuel.locked(body.getOwner())) return false;
        CHECKING_ATTACK.set(player);
        try {
            var gate = type == HitType.KNIFE ? ItemGameplayEvents.ALLOW_KNIFE_ATTACK : ItemGameplayEvents.ALLOW_GUN_FIRE;
            return gate.invoker().allow(player, target == null ? -1 : target.getId());
        } finally {
            CHECKING_ATTACK.remove();
        }
    }

    private static boolean ready(ServerPlayer player, HitType type) {
        boolean knife = type == HitType.KNIFE;
        Item weapon = knife ? ModItems.SUKUNA_DISMANTLE : ModItems.GOJO_RED;
        Item original = knife ? TMMItems.KNIFE : TMMItems.REVOLVER;
        var game = SREGameWorldComponent.KEY.get(player.level());
        return (game.getGameStatus() == SREGameWorldComponent.GameStatus.ACTIVE || TrainingRules.isTrainingServer(player.getServer()))
                && player.isAlive() && !player.isSpectator() && GameUtils.isPlayerAliveAndSurvival(player)
                && game.isRole(player, knife ? ModRoles.SUKUNA : ModRoles.GOJO)
                && !ShinjukuDuel.locked(player) && player.getMainHandItem().is(weapon)
                && (knife || !DISARMED.contains(player.getUUID()))
                && !player.hasEffect(ModEffects.SAFE_TIME) && !player.hasEffect(ModEffects.USED_BANED)
                && !ClickAntiCheat.isLocked(player) && !StatusAilmentHandler.isIntellectLocked(player)
                && !SpellbreakerRoleData.blocksRoleItem(player, player.getMainHandItem())
                && !player.getCooldowns().isOnCooldown(weapon) && !player.getCooldowns().isOnCooldown(original);
    }

    /** 先用实际碰撞面截断线段，再找最近的一个实体；不按客户端上报的编号补判。 */
    private static HitResult trace(ServerPlayer player, HitType type, double range) {
        Vec3 eye = player.getEyePosition();
        Vec3 end = eye.add(player.getLookAngle().scale(range));
        var wall = player.level().clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        Vec3 stop = wall.getLocation();
        var hit = ProjectileUtil.getEntityHitResult(player.level(), player, eye, stop, new AABB(eye, stop).inflate(1.0D),
                entity -> entity != player && (SREHitManager.isTarget(entity, player, type)
                        || entity instanceof TrainDummyEntity dummy && dummy.canReceiveHits()
                        || entity instanceof SreNpcEntity npc && npc.canReceiveHits()
                        || entity instanceof PuppeteerBodyEntity || type == HitType.KNIFE && entity instanceof VehicleEntity), 0.0F);
        return hit == null ? wall : hit;
    }

    private static boolean hitObject(ServerPlayer player, Entity entity, HitType type) {
        var reason = type == HitType.KNIFE ? GameConstants.DeathReasons.KNIFE : GameConstants.DeathReasons.REVOLVER;
        if (entity instanceof TrainDummyEntity dummy) return TrainDummyCombat.applyLethal(dummy, player, reason);
        if (entity instanceof SreNpcEntity npc) {
            npc.killByWeapon(player, reason);
            return true;
        }
        return SREHitManager.tryHit(player, entity, type);
    }

    /** 「解」保留刀的蓄力阈值；松手时在服务端重新确认身份、保护和实际命中。 */
    public static final class DismantleItem extends KnifeItem {
        public DismantleItem() {
            super(new Item.Properties().stacksTo(1));
        }

        @Override
        public String getItemSkinType() {
            return "sukuna_dismantle";
        }

        @Override
        public boolean canStartKnifeCharge(Level level, Player user, InteractionHand hand, ItemStack stack) {
            return hand == InteractionHand.MAIN_HAND && (!(user instanceof ServerPlayer player)
                    || ready(player, HitType.KNIFE) && ModRoles.SUKUNA.onUseKnife(player));
        }

        @Override
        public boolean onKnifeChargeReleased(ItemStack stack, Level level, Player user, int usedTicks) {
            if (user instanceof ServerPlayer player && usedTicks > getMinKnifeChargeTicks(stack, player)
                    && ready(player, HitType.KNIFE)) dismantle(player);
            return true;
        }
    }

    private static void dismantle(ServerPlayer player) {
        var hit = trace(player, HitType.KNIFE, 4.0D);
        if (!(hit instanceof EntityHitResult contact)) return;
        Entity entity = contact.getEntity();
        if (!permitted(player, entity, HitType.KNIFE)) return;
        if (entity instanceof VehicleEntity vehicle) {
            VehicleCombat.knifeStab(player, vehicle);
            return;
        }
        if (entity instanceof ServerPlayer target) {
            if (!ModRoles.SUKUNA.onUseKnifeHit(player, target)) return;
            GameUtils.killPlayer(target, true, player, GameConstants.DeathReasons.KNIFE);
        } else if (entity instanceof PuppeteerBodyEntity body) {
            body.playerHurt(player);
        } else if (!hitObject(player, entity, HitType.KNIFE)) return;

        int ticks = GameConstants.ITEM_COOLDOWNS.getOrDefault(TMMItems.KNIFE, 600);
        if (TraitorAndModifiers.DESPERATE_FAITH_ACTIVATED.contains(player.getUUID())
                && RoleUtils.isPlayerTheModifier(player, TraitorAndModifiers.DESPERATE_FAITH)) ticks /= 2;
        ItemGameplayEvents.BEFORE_KNIFE_COOLDOWN.invoker().beforeCooldown(player, entity.getId());
        player.getCooldowns().addCooldown(TMMItems.KNIFE, ticks);
        player.getCooldowns().addCooldown(ModItems.SUKUNA_DISMANTLE, ticks);
        player.swing(InteractionHand.MAIN_HAND);
        var level = player.serverLevel();
        Vec3 end = contact.getLocation();
        ParticleFx.segment(level, RED, player.getEyePosition(), end, 16, 0.015D, 0.01D);
        ParticleFx.sphere(level, ParticleTypes.SWEEP_ATTACK, end, 1, 0.0D, 0.0D);
        level.playSound(null, end.x, end.y, end.z, SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.0F, 1.5F);
        level.playSound(null, end.x, end.y, end.z, SoundEvents.TRIDENT_THROW.value(), SoundSource.PLAYERS, 0.6F, 1.8F);
    }

    /** 「赫」不是连射枪；每次使用只结算一道直线，死亡时与其他警长专属枪一样掉普通左轮。 */
    public static final class RedItem extends Item implements DropRevolverWhenDead, HeldLikeRevolver {
        public RedItem() {
            super(new Item.Properties().stacksTo(1));
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player user, InteractionHand hand) {
            ItemStack stack = user.getItemInHand(hand);
            if (hand != InteractionHand.MAIN_HAND) return InteractionResultHolder.fail(stack);
            if (user instanceof ServerPlayer player) {
                if (!ready(player, HitType.GUN) || !ModRoles.GOJO.onUseGun(player)) return InteractionResultHolder.fail(stack);
                fireRed(player, stack);
            }
            return InteractionResultHolder.consume(user.getItemInHand(hand));
        }
    }

    private static void fireRed(ServerPlayer player, ItemStack stack) {
        HitResult trace = trace(player, HitType.GUN, RED_RANGE);
        var shot = VehicleGunfire.resolve(player, trace instanceof EntityHitResult hit ? hit.getEntity() : null, RED_RANGE, false);
        Entity entity = shot.target();
        if (!permitted(player, entity, HitType.GUN)) return;
        ServerPlayer target = entity instanceof ServerPlayer p ? p : null;
        if (entity instanceof PuppeteerBodyEntity body && body.getOwner() instanceof ServerPlayer owner) target = owner;
        boolean drop = false;
        if (target != null) {
            if (!ModRoles.GOJO.onGunHit(player, target)) return;
            boolean backfire = IsShootBackFire.EVENT.invoker().isShootBackFire(player, target);
            var result = AllowShootRevolverDrop.EVENT.invoker().allowDrop(player, target);
            drop = !backfire && !TrainingRules.suppressFriendlyPenalty(player) && (result == TrueFalseResult.TRUE
                    || result == TrueFalseResult.PASS && SREGameWorldComponent.KEY.get(player.level()).isInnocent(target));
            if (backfire) GameUtils.killPlayer(player, true, null, GameConstants.DeathReasons.BACKFIRE);
            else if (entity instanceof PuppeteerBodyEntity body) body.playerHurt(player);
            else GameUtils.killPlayer(target, true, player, GameConstants.DeathReasons.REVOLVER);
        } else if (entity instanceof VehicleEntity) {
            shot.damageHandgun(player, stack);
        } else if (entity != null) {
            hitObject(player, entity, HitType.GUN);
        }
        // 由通用左轮事件写入全枪械共冷却，专属物品只镜像实际剩余值，不重复刷新原枪。
        OnRevolverUsed.EVENT.invoker().onPlayerShoot(player, target);
        var cooldowns = player.getCooldowns();
        var current = cooldowns.cooldowns.get(TMMItems.REVOLVER);
        if (!UndeadEntity.wasUndeadGunKill(player) && !cooldowns.isOnCooldown(ModItems.GOJO_RED)) {
            int ticks = current == null ? GameConstants.ITEM_COOLDOWNS.getOrDefault(TMMItems.REVOLVER, 0)
                    : current.endTime - cooldowns.tickCount;
            if (ticks > 0) cooldowns.addCooldown(ModItems.GOJO_RED, ticks);
        }
        ItemGameplayEvents.AFTER_WEAPON_FIRE.invoker().afterFire(player, stack);
        if (drop) disarm(player);
        var level = player.serverLevel();
        Vec3 origin = player.getEyePosition().add(player.getLookAngle().scale(0.5D));
        Vec3 end = shot.point() == null ? trace.getLocation() : shot.point();
        ParticleFx.sphere(level, RED, origin, 14, 0.18D, 0.02D);
        ParticleFx.segment(level, RED, origin, end, 32, 0.025D, 0.01D);
        ParticleFx.sphere(level, ParticleTypes.CRIT, end, 9, 0.3D, 0.08D);
        level.playSound(null, origin.x, origin.y, origin.z, SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS, 2.5F, 1.65F);
    }

    private static void disarm(ServerPlayer player) {
        DISARMED.add(player.getUUID());
        if (SREItemUtils.clearItem(player, ModItems.GOJO_RED, 1) == 0) return;
        var gun = player.drop(TMMItems.REVOLVER.getDefaultInstance(), false, false);
        if (gun != null) {
            gun.setPickUpDelay(10);
            gun.setThrower(player);
        }
        SREPlayerMoodComponent.KEY.get(player).setMood(0);
    }
}
