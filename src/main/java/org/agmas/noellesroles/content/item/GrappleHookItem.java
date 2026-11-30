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
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.ClipContext;
import org.agmas.noellesroles.Noellesroles;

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

        boolean hitWall = grapple(serverPlayer, hit);
        Vec3 end = hit.getLocation();
        ParticleFx.sendCustom(serverLevel, ROPE_FX, eye, ROPE_DURATION_TICKS,
                (float) end.x, (float) end.y, (float) end.z);
        level.playSound(null, eye.x, eye.y, eye.z, SoundEvents.TRIDENT_THROW,
                SoundSource.PLAYERS, 0.7F, 1.1F);
        if (hitWall) {
            level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.ANVIL_LAND,
                    SoundSource.PLAYERS, 0.5F, 1.4F);
        }

        serverPlayer.getCooldowns().addCooldown(this, COOLDOWN_TICKS);
        if (!serverPlayer.isCreative()) {
            stack.shrink(1);
        }
        return InteractionResultHolder.consume(stack);
    }

    /**
     * 按落点类型处理位移。
     *
     * @return 是否在位移中撞到墙体（用于播放撞击音效）
     */
    private static boolean grapple(ServerPlayer player, BlockHitResult hit) {
        Direction direction = hit.getDirection();
        BlockPos pos = hit.getBlockPos();
        Vec3 hitPoint = hit.getLocation();
        double feet = player.getY();
        double headTop = feet + player.getEyeHeight() + 1.0D;
        Vec3 view = horizontalView(player);

        // 头顶天花板：按发射仰角换算前方位移，越接近平视荡得越远。
        if (direction == Direction.UP && hitPoint.y > headTop) {
            double pitch = Math.toRadians(player.getXRot());
            double distance = Math.max(1.0D, RANGE * Math.cos(pitch));
            double actual = moveHorizontally(player, view, distance);
            return actual < distance - 0.1D;
        }

        // 地面：贴地移动到目标方块上方。
        if (direction == Direction.DOWN) {
            double targetY = pos.getY() + 1.0D;
            Vec3 delta = new Vec3(pos.getX() + 0.5D - player.getX(), 0.0D,
                    pos.getZ() + 0.5D - player.getZ());
            double distance = delta.length();
            double actual = moveHorizontally(player, distance > 0.0001D ? delta.scale(1.0D / distance) : view,
                    distance);
            if (actual >= distance - 0.1D && canStandAt(player, player.getX(), targetY, player.getZ())) {
                player.teleportTo(player.getX(), targetY, player.getZ());
                return false;
            }
            return true;
        }

        // 墙壁侧面：先拉到墙面，再沿视角方向再走同样距离，全程保持高度不变。
        if (direction.getAxis().isHorizontal()) {
            Vec3 pull = new Vec3(hitPoint.x - player.getX(), 0.0D, hitPoint.z - player.getZ());
            double distance = pull.length();
            double actual = distance > 0.0001D
                    ? moveHorizontally(player, pull.scale(1.0D / distance), distance)
                    : 0.0D;
            boolean hitWall = actual < distance - 0.1D;
            if (actual > 0.01D) {
                double forward = hitPoint.y > headTop ? distance : actual;
                double moved = moveHorizontally(player, view, forward);
                hitWall |= moved < forward - 0.1D;
            }
            return hitWall;
        }

        return false;
    }

    /** 逐 0.2 格检测碰撞的贴地水平位移，返回实际移动距离。 */
    private static double moveHorizontally(ServerPlayer player, Vec3 direction, double distance) {
        Vec3 origin = player.position();
        Vec3 last = origin;
        double step = 0.2D;
        int steps = (int) Math.ceil(distance / step);
        var dimensions = player.getDimensions(player.getPose());
        double halfWidth = dimensions.width() / 2.0D;
        double height = dimensions.height();
        for (int i = 1; i <= steps; i++) {
            double d = Math.min(i * step, distance);
            Vec3 candidate = origin.add(direction.x * d, 0.0D, direction.z * d);
            if (!canStandAt(player, candidate.x, candidate.y, candidate.z, halfWidth, height)) {
                break;
            }
            last = candidate;
        }
        if (!last.equals(origin)) {
            player.teleportTo(last.x, last.y, last.z);
        }
        return Math.hypot(last.x - origin.x, last.z - origin.z);
    }

    private static boolean canStandAt(ServerPlayer player, double x, double y, double z) {
        var dimensions = player.getDimensions(player.getPose());
        return canStandAt(player, x, y, z, dimensions.width() / 2.0D, dimensions.height());
    }

    private static boolean canStandAt(ServerPlayer player, double x, double y, double z,
            double halfWidth, double height) {
        AABB box = new AABB(x - halfWidth, y, z - halfWidth, x + halfWidth, y + height, z + halfWidth);
        return player.level().noCollision(player, box);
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
