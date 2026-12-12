package org.agmas.noellesroles.utils;

import io.wifi.starrailexpress.api.hit.HitPriority;
import io.wifi.starrailexpress.api.hit.HitType;
import io.wifi.starrailexpress.api.hit.SREHitManager;
import io.wifi.starrailexpress.content.item.api.SREItemProperties;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.index.tag.TMMItemTags;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MaceItem;
import net.minecraft.world.item.TieredItem;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import org.agmas.noellesroles.content.effects.StatusAilmentHandler;
import org.agmas.noellesroles.game.command_block.Error404Role;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModItems;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 统一「可被武器打掉的非玩家目标」注册与命中分发（命令方块裂隙、导演相机架等共用）。
 */
public final class WeaponDestructibleTargets {

    public interface Handler {
        boolean matches(Entity entity);

        boolean tryDestroy(ServerPlayer attacker, Entity target);
    }

    private static final List<Handler> HANDLERS = new CopyOnWriteArrayList<>();
    private static final AtomicBoolean AIM_REGISTERED = new AtomicBoolean(false);

    private WeaponDestructibleTargets() {
    }

    public static void register(Handler handler) {
        if (handler != null) {
            HANDLERS.add(handler);
        }
    }

    public static void registerAim() {
        if (!AIM_REGISTERED.compareAndSet(false, true)) {
            return;
        }
        SREHitManager.registerTargetFilter((entity, attacker, type) -> {
            if (type == HitType.GUN && isTarget(entity)) {
                return HitPriority.FALLBACK;
            }
            return null;
        });
        AttackEntityCallback.EVENT.register((attacker, world, hand, target, hit) -> {
            if (!isTarget(target)) {
                return InteractionResult.PASS;
            }
            ItemStack stack = attacker.getItemInHand(hand);
            if (!isMeleeWeapon(stack) || attacker.getCooldowns().isOnCooldown(stack.getItem())) {
                return InteractionResult.FAIL;
            }
            if (attacker instanceof ServerPlayer player && player.distanceTo(target) <= 4.0D
                    && player.getAttackStrengthScale(0.5F) >= 0.9F) {
                if (tryDestroyWithWeapon(player, target)) {
                    player.resetAttackStrengthTicker();
                    if (stack.isDamageableItem() && !player.isCreative()) {
                        stack.hurtAndBreak(1, player, hand == InteractionHand.MAIN_HAND
                                ? EquipmentSlot.MAINHAND
                                : EquipmentSlot.OFFHAND);
                    }
                }
            }
            return InteractionResult.SUCCESS;
        });
    }

    public static boolean isTarget(Entity entity) {
        if (entity == null || entity.isRemoved()) {
            return false;
        }
        for (Handler handler : HANDLERS) {
            if (handler.matches(entity)) {
                return true;
            }
        }
        return false;
    }

    public static boolean isMeleeWeapon(ItemStack stack) {
        return !stack.isEmpty() && !stack.is(TMMItemTags.GUNS)
                && (stack.getItem() instanceof SREItemProperties.TrainWeapon
                        || stack.getItem() instanceof SREItemProperties.LeftClickHurtable
                        || stack.getItem() instanceof TieredItem
                        || stack.getItem() instanceof MaceItem
                        || stack.is(TMMItems.BAT) || stack.is(TMMItems.NUNCHUCK)
                        || stack.is(ModItems.BATON));
    }

    public static boolean tryDestroyWithGun(ServerPlayer shooter, Entity target) {
        return shooter != null && shooter.getMainHandItem().is(TMMItemTags.GUNS)
                && tryDestroyWithWeapon(shooter, target);
    }

    public static boolean tryDestroyWithWeapon(ServerPlayer attacker, Entity target) {
        if (attacker == null || target == null || target.isRemoved() || target.level() != attacker.level()
                || !GameUtils.isPlayerAliveAndSurvival(attacker)
                || Error404Role.isHighDimension(attacker)
                || attacker.hasEffect(ModEffects.USED_BANED)
                || StatusAilmentHandler.isIntellectLocked(attacker)) {
            return false;
        }
        for (Handler handler : HANDLERS) {
            if (handler.matches(target)) {
                return handler.tryDestroy(attacker, target);
            }
        }
        return false;
    }

    public static Entity alongLook(ServerPlayer player, double range) {
        if (player == null) {
            return null;
        }
        HitResult hit = ProjectileUtil.getHitResultOnViewVector(player, WeaponDestructibleTargets::isTarget,
                (float) range);
        if (hit instanceof EntityHitResult entityHit && isTarget(entityHit.getEntity())) {
            return entityHit.getEntity();
        }
        return null;
    }

    /** 优先命中更近的可摧毁目标，避免枪线穿透打到后方玩家。 */
    public static HitResult prefer(Player user, HitResult current, float range) {
        if (user == null) {
            return current;
        }
        HitResult targetHit = ProjectileUtil.getHitResultOnViewVector(user, WeaponDestructibleTargets::isTarget, range);
        if (!(targetHit instanceof EntityHitResult hitEntity) || !isTarget(hitEntity.getEntity())) {
            return current;
        }
        if (!(current instanceof EntityHitResult currentHit)) {
            return targetHit;
        }
        return hitEntity.getEntity().distanceToSqr(user) < currentHit.getEntity().distanceToSqr(user)
                ? targetHit
                : current;
    }
}
