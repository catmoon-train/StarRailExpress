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
import org.agmas.noellesroles.utils.PlayerMotionManager;

import java.util.List;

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
     * 按落点类型排入逐 tick 位移；全程不改变玩家高度。
     * 撞击音效由位移管理器在实际撞到方块时播放，不再在发射瞬间播放。
     */
    private static void grapple(ServerPlayer player, BlockHitResult hit) {
        Direction direction = hit.getDirection();
        BlockPos pos = hit.getBlockPos();
        Vec3 hitPoint = hit.getLocation();
        Vec3 view = horizontalView(player);
        Runnable onImpact = () -> player.serverLevel().playSound(null,
                player.getX(), player.getY(), player.getZ(), SoundEvents.ANVIL_LAND,
                SoundSource.PLAYERS, 0.5F, 1.4F);

        // 头顶天花板：射线命中的是方块下表面（Direction.DOWN），向前荡出且不改变高度。
        if (direction == Direction.DOWN) {
            double pitch = Math.toRadians(player.getXRot());
            double distance = Math.max(1.0D, RANGE * Math.cos(pitch));
            PlayerMotionManager.start(player,
                    List.of(new PlayerMotionManager.Segment(view, distance, false)), true, onImpact);
            return;
        }

        // 地面：射线命中方块上表面（Direction.UP），贴近地面水平移动到目标方块，高度不变。
        if (direction == Direction.UP) {
            Vec3 delta = new Vec3(pos.getX() + 0.5D - player.getX(), 0.0D,
                    pos.getZ() + 0.5D - player.getZ());
            double distance = delta.length();
            if (distance > 0.0001D) {
                PlayerMotionManager.start(player,
                        List.of(new PlayerMotionManager.Segment(delta.scale(1.0D / distance), distance, false)),
                        true, onImpact);
            }
            return;
        }

        // 墙壁侧面：先拉向墙面，撞墙后再沿视角方向移动相同格数，全程同一高度。
        if (direction.getAxis().isHorizontal()) {
            Vec3 pull = new Vec3(hitPoint.x - player.getX(), 0.0D, hitPoint.z - player.getZ());
            double distance = pull.length();
            if (distance <= 0.0001D) {
                return;
            }
            Vec3 pullDir = pull.scale(1.0D / distance);
            double actual = PlayerMotionManager.freeDistance(player, pullDir, distance);
            PlayerMotionManager.start(player, List.of(
                            new PlayerMotionManager.Segment(pullDir, actual, true),
                            new PlayerMotionManager.Segment(view, actual, false)),
                    true, onImpact);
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
