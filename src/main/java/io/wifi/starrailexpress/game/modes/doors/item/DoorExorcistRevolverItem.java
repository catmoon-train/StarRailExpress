package io.wifi.starrailexpress.game.modes.doors.item;

import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.content.item.api.SREItemProperties;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.modes.doors.DoorCombatManager;
import io.wifi.starrailexpress.game.modes.doors.SREDoorGameMode;
import io.wifi.starrailexpress.game.modes.doors.killer.DoorKillerRoles;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.vehicle.VehicleEntity;
import org.agmas.noellesroles.vehicle.VehicleGunfire;

import java.util.List;

/**
 * 驱魔圣光左轮：好人在商店购买的反杀武器，命中实体降临态的特殊杀手时击碎其一颗灵核。
 */
public class DoorExorcistRevolverItem extends Item implements SREItemProperties.HeldLikeRevolver {
    public static final double RANGE = 32.0;
    public static final int COOLDOWN_TICKS = 70;

    public DoorExorcistRevolverItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.getCooldowns().isOnCooldown(this)) {
            return InteractionResultHolder.fail(stack);
        }
        if (level.isClientSide) {
            return InteractionResultHolder.success(stack);
        }
        if (!(level instanceof ServerLevel serverLevel) || !(player instanceof ServerPlayer shooter)) {
            return InteractionResultHolder.pass(stack);
        }
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(serverLevel);
        if (!game.isRunning() || !(game.getGameMode() instanceof SREDoorGameMode doorMode)) {
            return InteractionResultHolder.pass(stack);
        }
        if (!GameUtils.isPlayerAliveAndSurvival(shooter) || DoorKillerRoles.isDoorKiller(game.getRole(shooter))) {
            return InteractionResultHolder.fail(stack);
        }

        shooter.getCooldowns().addCooldown(this, COOLDOWN_TICKS);
        serverLevel.playSound(null, shooter.blockPosition(), SoundEvents.FIREWORK_ROCKET_BLAST, SoundSource.PLAYERS, 1.2F, 1.35F);

        Vec3 eye = shooter.getEyePosition();
        Vec3 look = shooter.getViewVector(1.0F);
        Vec3 end = eye.add(look.scale(RANGE));
        var blockHit = serverLevel.clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, shooter));
        double maxDistSq = blockHit.getType() != HitResult.Type.MISS ? blockHit.getLocation().distanceToSqr(eye) : RANGE * RANGE;
        Vec3 tracedEnd = blockHit.getType() != HitResult.Type.MISS ? blockHit.getLocation() : end;
        var car = VehicleGunfire.clip(shooter, eye, tracedEnd);
        if (car != null) tracedEnd = car.point();

        AABB box = shooter.getBoundingBox().expandTowards(look.scale(RANGE)).inflate(0.8);
        EntityHitResult entityHit = ProjectileUtil.getEntityHitResult(
                serverLevel,
                shooter,
                eye,
                tracedEnd,
                box,
                e -> !(e instanceof VehicleEntity) && e.isPickable() && e != shooter && !e.isSpectator(),
                0.35F
        );

        Vec3 beamEnd = tracedEnd;
        if (entityHit != null && entityHit.getLocation().distanceToSqr(eye) <= maxDistSq) {
            beamEnd = entityHit.getLocation();
            var target = entityHit.getEntity();
            if (target instanceof ServerPlayer hitPlayer && DoorKillerRoles.isDoorKiller(game.getRole(hitPlayer))) {
                DoorCombatManager.onExorcistShotHitKiller(doorMode, shooter, hitPlayer);
            } else if (doorMode.isDupeDecoy(target.getUUID())) {
                doorMode.popDupeDecoy(serverLevel, shooter, target);
            }
        } else if (car != null) {
            car.damage(shooter, VehicleGunfire.HANDGUN);
        }

        spawnBeamParticles(serverLevel, eye.add(0, -0.1, 0), beamEnd);
        if (!shooter.isCreative()) {
            stack.hurtAndBreak(1, shooter, shooter.getEquipmentSlotForItem(stack));
        }
        return InteractionResultHolder.consume(stack);
    }

    private static void spawnBeamParticles(ServerLevel level, Vec3 start, Vec3 end) {
        Vec3 delta = end.subtract(start);
        double len = delta.length();
        if (len < 1e-3) return;
        Vec3 dir = delta.normalize();
        Vec3 upRef = Math.abs(dir.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
        Vec3 sideA = dir.cross(upRef).normalize();
        Vec3 sideB = dir.cross(sideA).normalize();
        int steps = Math.max(6, Math.min(56, (int) (len * 2.4)));
        for (int i = 1; i <= steps; i++) {
            double t = i / (double) steps;
            Vec3 p = start.add(delta.scale(t));
            level.sendParticles(ParticleTypes.END_ROD, p.x, p.y, p.z, 1, 0.01, 0.01, 0.01, 0.0);
            float theta = (float) (i * 0.75);
            Vec3 spiral = p.add(sideA.scale(Mth.cos(theta) * 0.14)).add(sideB.scale(Mth.sin(theta) * 0.14));
            level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, spiral.x, spiral.y, spiral.z, 1, 0.0, 0.0, 0.0, 0.0);
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.sre.door_exorcist_revolver").withStyle(ChatFormatting.GRAY));
    }
}
