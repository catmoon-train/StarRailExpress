package org.agmas.noellesroles.content.item;

import io.wifi.starrailexpress.api.ChargeableItem;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.util.ParticleFx;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.content.item.katana.KatanaState;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.utils.PlayerMotionManager;

import java.util.List;

/**
 * 扑击手套：任何人都能使用。长按 0.6 秒后释放，击晕前方扇形内的玩家；
 * 未瞄准墙体且未命中玩家时后撤 6 格，瞄准墙体或命中玩家时后撤翻倍为 12 格。
 * 后撤途中会自动跨上半格方块，不会被半格台阶挡住。
 * 蓄力动作复用武士刀第三段的双手举过头顶动作。
 */
public class PounceGloveItem extends Item implements ChargeableItem {
    /** 最短蓄力时间：0.6 秒。 */
    public static final int MIN_CHARGE_TICKS = 12;
    /** 击晕时长：1 秒。 */
    private static final int STUN_TICKS = 20;
    /** 扇形半径：2.5 格。 */
    private static final double FAN_RADIUS = 2.5D;
    /** 扇形半角 45 度的余弦。 */
    private static final double FAN_COS = Math.cos(Math.PI / 4.0D);
    /** 基础后撤距离：6 格。 */
    private static final double BACKWARD_DISTANCE = 6.0D;
    /** 后撤可自动跨上的最大台阶高度：半格。 */
    private static final double BACKWARD_STEP_UP_HEIGHT = 0.5D;
    /** 瞄准墙体或命中玩家时的后撤倍率。 */
    private static final double BACKWARD_DOUBLE_MULTIPLIER = 2.0D;
    /** 判定“正对墙体”的视线距离。 */
    private static final double WALL_CHECK_RANGE = 10.0D;
    /** 物品冷却：100 秒。 */
    public static final int COOLDOWN_TICKS = 100 * 20;

    public PounceGloveItem(Item.Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.getCooldowns().isOnCooldown(this)) {
            if (!level.isClientSide()) {
                player.displayClientMessage(Component.translatable("message.noellesroles.pounce_glove.cooldown")
                        .withStyle(ChatFormatting.RED), true);
            }
            return InteractionResultHolder.fail(stack);
        }
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity livingEntity, int remainingUseTicks) {
        if (!(livingEntity instanceof ServerPlayer player)) {
            return;
        }
        int charged = getUseDuration(stack, player) - remainingUseTicks;
        if (charged < MIN_CHARGE_TICKS) {
            return;
        }
        if (player.getCooldowns().isOnCooldown(this)) {
            return;
        }

        // 复用武士刀第三段的劈砍事件，让客户端播放双手举过头顶后向下的动作。
        KatanaState.broadcast(player, (byte) (KatanaState.EVENT_MOVE_USED_BASE + KatanaState.MOVE_SLASH));
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.PLAYER_ATTACK_KNOCKBACK,
                SoundSource.PLAYERS, 0.8F, 0.9F);

        Vec3 view = horizontalView(player);
        boolean hitPlayer = stunInFan(player, view);
        double distance = (hitPlayer || isAimingAtWall(player))
                ? BACKWARD_DISTANCE * BACKWARD_DOUBLE_MULTIPLIER
                : BACKWARD_DISTANCE;
        moveBackward(player, view, distance);
        player.getCooldowns().addCooldown(this, COOLDOWN_TICKS);
    }

    /** 使前方 2.5 格扇形内的玩家在 1 秒内无法移动、无法使用物品，并返回是否命中了玩家。 */
    private static boolean stunInFan(ServerPlayer player, Vec3 view) {
        boolean hit = false;
        List<ServerPlayer> targets = player.level().getEntitiesOfClass(ServerPlayer.class,
                player.getBoundingBox().inflate(FAN_RADIUS));
        for (ServerPlayer target : targets) {
            if (target == player || !GameUtils.isPlayerAliveAndSurvival(target)) {
                continue;
            }
            Vec3 delta = target.position().subtract(player.position());
            double horizontal = Math.hypot(delta.x, delta.z);
            if (horizontal > FAN_RADIUS || horizontal < 0.0001D) {
                continue;
            }
            if ((delta.x * view.x + delta.z * view.z) / horizontal < FAN_COS) {
                continue;
            }
            target.addEffect(new MobEffectInstance(ModEffects.MOVE_BANED, STUN_TICKS, 0, false, false, false));
            target.addEffect(new MobEffectInstance(ModEffects.USED_BANED, STUN_TICKS, 0, false, false, false));
            // 命中反馈：在目标胸口位置生成一团白色云状粒子，一次发包。
            ParticleFx.burst(player.serverLevel(), ParticleTypes.CLOUD,
                    target.getX(), target.getY() + target.getEyeHeight() * 0.5D, target.getZ(),
                    24, 0.35D, 0.5D, 0.35D, 0.05D);
            target.displayClientMessage(
                    Component.translatable("message.noellesroles.pounce_glove.stunned", player.getName())
                            .withStyle(ChatFormatting.RED), true);
            hit = true;
        }
        return hit;
    }

    /** 视线是否指向 10 格内的墙体侧面。 */
    private static boolean isAimingAtWall(ServerPlayer player) {
        Vec3 eye = player.getEyePosition();
        Vec3 end = eye.add(player.getViewVector(1.0F).scale(WALL_CHECK_RANGE));
        BlockHitResult hit = player.level().clip(new ClipContext(eye, end,
                ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
        return hit.getType() == HitResult.Type.BLOCK && hit.getDirection().getAxis().isHorizontal();
    }

    /** 沿视角反方向贴地后退，逐 tick 移动；半格方块自动跨上，更高的墙仍会让后退停下。 */
    private static void moveBackward(ServerPlayer player, Vec3 view, double distance) {
        PlayerMotionManager.startLinear(player, view.scale(-1.0D), distance, false, null,
                BACKWARD_STEP_UP_HEIGHT);
    }

    /** 视角的水平方向；竖直看向正上/正下时退化为面朝方向。 */
    private static Vec3 horizontalView(Player player) {
        Vec3 view = player.getViewVector(1.0F);
        double length = Math.hypot(view.x, view.z);
        if (length > 0.0001D) {
            return new Vec3(view.x / length, 0.0D, view.z / length);
        }
        double yaw = Math.toRadians(player.getYRot());
        return new Vec3(-Math.sin(yaw), 0.0D, Math.cos(yaw));
    }

    @Override
    public int getMaxChargeTime(ItemStack stack, Player player) {
        return MIN_CHARGE_TICKS;
    }

    @Override
    public float getChargePercentage(ItemStack stack, Player player, int ticksUsingItem) {
        return Math.min(1.0F, (float) ticksUsingItem / (float) MIN_CHARGE_TICKS);
    }

    @Override
    public float getMaxStamina(ItemStack stack, Player player) {
        return (float) MIN_CHARGE_TICKS;
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity user) {
        return 72000;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.SPEAR;
    }
}
