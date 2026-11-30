package org.agmas.noellesroles.content.item;

import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.util.ParticleFx;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.ClipContext;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.content.effects.GravityFlipEffect;
import org.agmas.noellesroles.utils.PlayerMotionManager;

/**
 * 钩索：对准 10 格内的方块使用，任何人都能使用。一次性用品，使用后进入 60 秒物品冷却。
 * 绳索外观由客户端按 {@link #ROPE_FX} 绘制，服务端只发一个自定义形状包。
 */
public class GrappleHookItem extends Item {
    /** 绳索外观的自定义粒子 id。 */
    public static final ResourceLocation ROPE_FX = Noellesroles.id("grapple_rope");
    /** 射击距离：10 格。 */
    public static final double RANGE = 10.0D;
    /** 物品冷却：60 秒。 */
    public static final int COOLDOWN_TICKS = 60 * 20;
    /** 绳索外观持续 1.5 秒，足够看清飞行方向。 */
    private static final int ROPE_DURATION_TICKS = 30;

    public GrappleHookItem(Item.Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!(player instanceof ServerPlayer serverPlayer) || !(level instanceof ServerLevel serverLevel)) {
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
        }
        if (!GameUtils.isPlayerAliveAndSurvival(player)) {
            return InteractionResultHolder.fail(stack);
        }
        if (serverPlayer.getCooldowns().isOnCooldown(this)) {
            serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.grapple_hook.cooldown")
                    .withStyle(ChatFormatting.RED), true);
            return InteractionResultHolder.fail(stack);
        }

        Vec3 eye = player.getEyePosition();
        Vec3 aim = eye.add(player.getViewVector(1.0F).scale(RANGE));
        BlockHitResult hit = level.clip(new ClipContext(eye, aim, ClipContext.Block.OUTLINE,
                ClipContext.Fluid.NONE, player));
        if (hit.getType() == HitResult.Type.MISS) {
            serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.grapple_hook.no_target")
                    .withStyle(ChatFormatting.RED), true);
            return InteractionResultHolder.fail(stack);
        }

        grapple(serverPlayer, hit);
        Vec3 end = hit.getLocation();
        ParticleFx.sendCustom(serverLevel, ROPE_FX, eye, ROPE_DURATION_TICKS,
                (float) end.x, (float) end.y, (float) end.z);
        level.playSound(null, eye.x, eye.y, eye.z, SoundEvents.TRIDENT_THROW,
                SoundSource.PLAYERS, 0.7F, 1.1F);

        serverPlayer.getCooldowns().addCooldown(this, COOLDOWN_TICKS);
        if (!serverPlayer.isCreative()) {
            stack.shrink(1);
        }
        return InteractionResultHolder.consume(stack);
    }

    /**
     * 按落点类型排入逐 tick 位移。玩家高度随钩索角度改变；撞墙音效由位移管理器在实际碰撞时播放。
     */
    private static void grapple(ServerPlayer player, BlockHitResult hit) {
        Direction direction = hit.getDirection();
        BlockPos pos = hit.getBlockPos();
        Vec3 hitPoint = hit.getLocation();
        Vec3 view = horizontalView(player);
        Runnable onImpact = () -> player.serverLevel().playSound(null,
                player.getX(), player.getY(), player.getZ(), SoundEvents.ANVIL_LAND,
                SoundSource.PLAYERS, 0.5F, 1.4F);

        boolean flipped = GravityFlipEffect.isFlipped(player);
        // 反重力玩家上下颠倒：头顶天花板是方块上表面（UP），脚下地面是下表面（DOWN）。
        boolean perceivedCeiling = flipped ? direction == Direction.UP : direction == Direction.DOWN;
        boolean perceivedGround = flipped ? direction == Direction.DOWN : direction == Direction.UP;

        // 天花板：先向上拉到落点，再沿视角方向前移，位移距离由发射仰角决定。
        if (perceivedCeiling) {
            double pitch = Math.toRadians(player.getXRot());
            double forwardDistance = Math.max(2.0D, RANGE * Math.cos(pitch));
            PlayerMotionManager.startCeiling(player, hitPoint, view, forwardDistance, onImpact);
            return;
        }

        // 地面：真实拉向玩家所处重力方向的支撑面，到达后停下，不触发反跳。
        if (perceivedGround) {
            double targetY = flipped
                    ? pos.getY() - player.getDimensions(player.getPose()).height() - 0.001D
                    : pos.getY() + 1.0D;
            Vec3 target = new Vec3(pos.getX() + 0.5D, targetY, pos.getZ() + 0.5D);
            Vec3 delta = target.subtract(player.position());
            if (delta.lengthSqr() > 0.0001D) {
                PlayerMotionManager.startLinear(player, delta, delta.length(), false, null);
            }
            return;
        }

        // 墙壁侧面：按真实角度拉向墙面；撞墙后切换为沿视角水平反跳并自由下落。
        Vec3 pull = hitPoint.subtract(player.position());
        if (pull.lengthSqr() > 0.0001D) {
            PlayerMotionManager.startLinear(player, pull, pull.length(), true, onImpact);
        }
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
}
