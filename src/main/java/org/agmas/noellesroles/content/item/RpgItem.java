package org.agmas.noellesroles.content.item;

import io.wifi.starrailexpress.api.ChargeableItem;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.training.TrainingRules;
import io.wifi.starrailexpress.util.ParticleFx;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.game.modes.biohazard.session.BiohazardSessions;
import org.agmas.noellesroles.vehicle.TankShell;
import org.agmas.noellesroles.vehicle.VehicleGunfire;
import org.agmas.noellesroles.vehicle.Vehicles;

/** 主手抵肩后松手开火，蓄势只决定能否发射，不缩放主炮的初速或伤害。 */
public final class RpgItem extends Item implements ChargeableItem {
    public static final ResourceLocation LAUNCH_FX = Noellesroles.id("shoulder_launch");
    public static final int AIM_TICKS = 12;
    private static final int COOLDOWN_TICKS = 60;

    public RpgItem(Properties properties) { super(properties); }

    @Override public int getUseDuration(ItemStack stack, LivingEntity user) { return 72000; }
    @Override public UseAnim getUseAnimation(ItemStack stack) { return UseAnim.BOW; }
    @Override public int getMaxChargeTime(ItemStack stack, Player player) { return AIM_TICKS; }
    @Override public float getChargePercentage(ItemStack stack, Player player, int ticks) {
        return Math.min(1f, (float) ticks / AIM_TICKS);
    }

    private boolean ready(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND || !player.isAlive() || player.isSpectator()
                || player.getCooldowns().isOnCooldown(this)) return false;
        if (!(player instanceof ServerPlayer owner)) return true;
        if (!TrainingRules.canInteract(owner, owner) || !owner.isCreative() && !GameUtils.isPlayerAliveAndSurvival(owner)) return false;
        var bio = BiohazardSessions.active(owner.serverLevel());
        if (bio == null) return true;
        var state = bio.state(owner.getUUID());
        if (state == null || !state.faction.isHumanAligned() || bio.isTransforming(owner.getUUID())
                || state.permanentlyDead || state.respawnAtTick > 0) return false;
        if (!bio.canUseBioRpg(owner.getUUID())) {
            owner.displayClientMessage(Component.translatable("message.noellesroles.biohazard.need_rpg_upgrade"), true);
            return false;
        }
        return true;
    }

    private static ItemStack ammunition(Player player) {
        var inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); ++i) {
            ItemStack stack = inventory.getItem(i);
            if (stack.is(Vehicles.AMMO)) return stack;
        }
        if (player instanceof ServerPlayer owner) owner.displayClientMessage(Component.translatable("vehicle.no_shell"), true);
        return ItemStack.EMPTY;
    }

    @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!ready(player, hand) || !player.isCreative() && ammunition(player).isEmpty()) return InteractionResultHolder.fail(stack);
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }

    @Override public void releaseUsing(ItemStack stack, Level level, LivingEntity user, int remaining) {
        if (!(user instanceof ServerPlayer owner) || owner.getMainHandItem() != stack || !ready(owner, owner.getUsedItemHand())
                || getUseDuration(stack, owner) - remaining < AIM_TICKS) return;
        ItemStack ammo = owner.isCreative() ? ItemStack.EMPTY : ammunition(owner);
        if (!owner.isCreative() && ammo.isEmpty()) return;
        Vec3 direction = owner.getLookAngle().normalize();
        Vec3 muzzle = owner.getEyePosition().add(direction.scale(.85)).add(0, -.1, 0);
        if (blocked(owner, muzzle)) return;
        TankShell shot = new TankShell(Vehicles.SHELL, level);
        shot.launchRpg(owner, muzzle, direction);
        if (!level.addFreshEntity(shot)) return;
        if (!owner.isCreative()) {
            ammo.shrink(1);
            owner.getInventory().setChanged();
        }
        owner.getCooldowns().addCooldown(this, COOLDOWN_TICKS);
        owner.awardStat(Stats.ITEM_USED.get(this));
        fired(owner, muzzle, direction, false);
    }

    /** 两种发射筒都要检查眼睛到筒口这一小段，不能隔墙、隔车或越过贴脸玩家生成弹体。 */
    static boolean blocked(ServerPlayer owner, Vec3 muzzle) {
        var level = owner.serverLevel();
        Vec3 eye = owner.getEyePosition();
        if (level.hasChunkAt(BlockPos.containing(muzzle))
                && level.clip(new ClipContext(eye, muzzle, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, owner)).getType() == HitResult.Type.MISS
                && VehicleGunfire.clip(owner, eye, muzzle) == null
                && ProjectileUtil.getEntityHitResult(level, owner, eye, muzzle, new AABB(eye, muzzle).inflate(.3),
                e -> e instanceof LivingEntity && e.canBeHitByProjectile() && !owner.isPassengerOfSameVehicle(e)) == null) return false;
        owner.displayClientMessage(Component.translatable("vehicle.gun_blocked"), true);
        return true;
    }

    /** 成功生成后只广播一次，客户端按发射瞬间的手和方向同步后坐、筒口焰和尾烟。 */
    static void fired(ServerPlayer owner, Vec3 muzzle, Vec3 direction, boolean guided) {
        var level = owner.serverLevel();
        level.playSound(null, muzzle.x, muzzle.y, muzzle.z, Vehicles.SOUNDS.get("launcher"), SoundSource.PLAYERS, 2f, guided ? 1.08f : .95f);
        ParticleFx.sendCustom(level, LAUNCH_FX, muzzle, 0, owner.getId(), guided ? 1 : 0,
                owner.getUsedItemHand() == InteractionHand.MAIN_HAND ? 1 : 0,
                (float) direction.x, (float) direction.y, (float) direction.z);
    }
}
