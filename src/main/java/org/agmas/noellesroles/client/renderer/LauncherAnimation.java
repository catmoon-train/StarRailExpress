package org.agmas.noellesroles.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import io.wifi.starrailexpress.client.particle.CustomParticleHandlers;
import io.wifi.starrailexpress.content.item.ChargeableThrowableItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.content.item.RpgItem;
import org.agmas.noellesroles.init.ModItems;

import java.util.Map;
import java.util.WeakHashMap;

/** 只在收到成功发射的特效时启动后坐。巡飞弹已消耗的空筒仅短暂保留在渲染层。 */
public final class LauncherAnimation {
    private record Shot(int start, InteractionHand hand, ItemStack launcher) {}
    private static final Map<Player, Shot> SHOTS = new WeakHashMap<>();
    private static final int RECOVER = 11;

    private LauncherAnimation() {}

    public static void register() {
        CustomParticleHandlers.register(RpgItem.LAUNCH_FX, (level, muzzle, ticks, params) -> {
            if (params.length != 6) return;
            if (level.getEntity((int) params[0]) instanceof Player player) {
                ItemStack launcher = (params[1] == 1 ? ModItems.NIAOSHOU_SHOU_MISSILE : ModItems.RPG).getDefaultInstance();
                InteractionHand hand = params[2] == 1 ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
                SHOTS.put(player, new Shot(player.tickCount, hand, launcher));
            }
            jets(level, muzzle, new Vec3(params[3], params[4], params[5]));
        });
    }

    private static void jets(ClientLevel level, Vec3 muzzle, Vec3 forward) {
        Vec3 rear = muzzle.subtract(forward.scale(1.48));
        var random = level.random;
        int count = switch (Minecraft.getInstance().options.particles().get()) {
            case MINIMAL -> 2;
            case DECREASED -> 7;
            default -> 15;
        };
        for (int i = 0; i < count; ++i) {
            Vec3 spread = new Vec3(random.nextGaussian(), random.nextGaussian(), random.nextGaussian()).scale(.045);
            Vec3 flame = forward.scale(.1 + random.nextDouble() * .25).add(spread);
            Vec3 smoke = forward.scale(-.12 - random.nextDouble() * .33).add(spread.scale(1.8));
            level.addParticle(ParticleTypes.FLAME, muzzle.x, muzzle.y, muzzle.z, flame.x, flame.y, flame.z);
            level.addParticle(i % 3 == 0 ? ParticleTypes.LARGE_SMOKE : ParticleTypes.SMOKE,
                    rear.x, rear.y, rear.z, smoke.x, smoke.y + .05, smoke.z);
            if (i % 3 == 0) level.addParticle(ParticleTypes.FLAME, rear.x, rear.y, rear.z, smoke.x, smoke.y, smoke.z);
        }
    }

    private static Shot shot(Player player) {
        Shot shot = SHOTS.get(player);
        if (shot != null && player.tickCount - shot.start >= RECOVER) {
            SHOTS.remove(player);
            return null;
        }
        return shot;
    }

    public static ItemStack visible(Player player, InteractionHand hand, ItemStack held) {
        if (!held.isEmpty()) return held;
        Shot shot = shot(player);
        return shot != null && hand == shot.hand && shot.launcher.is(ModItems.NIAOSHOU_SHOU_MISSILE)
                && player.getItemInHand(hand).isEmpty() ? shot.launcher : held;
    }

    private static boolean launcher(ItemStack stack) {
        return stack.is(ModItems.RPG) || stack.is(ModItems.NIAOSHOU_SHOU_MISSILE);
    }

    private static float ease(float t) {
        t = Mth.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }

    private record Pose(float aim, float kick) {}

    private static Pose sample(Player player, InteractionHand hand, ItemStack held, float partial) {
        Shot shot = shot(player);
        if (shot != null && hand == shot.hand && held.is(shot.launcher.getItem())) {
            float age = player.tickCount - shot.start + partial;
            // 筒身先急退并上扬，回弹略过零位，再沉回持握姿态。
            float kick = ease(age / 1.4f) * (1 - ease((age - 1.4f) / 4f))
                    - .14f * ease((age - 4) / 2) * (1 - ease((age - 6) / 3));
            return new Pose(1 - ease((age - 3) / (RECOVER - 3)), kick);
        }
        int aimTicks = held.is(ModItems.RPG) ? RpgItem.AIM_TICKS : ChargeableThrowableItem.MAX_CHARGE_TIME;
        float aim = player.isUsingItem() && player.getUsedItemHand() == hand
                ? ease((player.getTicksUsingItem() + partial) / aimTicks) : 0;
        return new Pose(aim, 0);
    }

    public static boolean firstPerson(Player player, InteractionHand hand, ItemStack held, float partial, float equip,
                                      float swing, PoseStack ps, MultiBufferSource out, int light) {
        ItemStack stack = visible(player, hand, held);
        if (!launcher(stack)) return false;
        Pose pose = sample(player, hand, stack, partial);
        boolean left = (hand == InteractionHand.MAIN_HAND) == (player.getMainArm() == HumanoidArm.LEFT);
        int side = left ? -1 : 1;
        float low = 1 - pose.aim;
        float bob = Mth.sin((player.tickCount + partial) * .16f) * low;
        float drop = equip * low + .28f * Mth.sin(swing * Mth.PI);
        float kick = pose.kick * (stack.is(ModItems.RPG) ? 1 : .8f);
        ps.pushPose();
        ps.translate(side * (.34f * low + .024f * kick),
                -.233f - .107f * low - .44f * drop + .006f * bob + .033f * kick,
                -.46f - .11f * low + .17f * kick);
        ps.mulPose(Axis.YP.rotationDegrees(side * (12 * low + kick)));
        ps.mulPose(Axis.XP.rotationDegrees(-6 * low - 13 * drop + 9 * kick));
        ps.mulPose(Axis.ZP.rotationDegrees(side * (-7 * low - 4 * kick + bob)));
        Minecraft.getInstance().getItemRenderer().renderStatic(player, stack,
                left ? ItemDisplayContext.FIRST_PERSON_LEFT_HAND : ItemDisplayContext.FIRST_PERSON_RIGHT_HAND,
                left, ps, out, player.level(), light, OverlayTexture.NO_OVERLAY, player.getId());
        ps.popPose();
        return true;
    }

    public static void arms(HumanoidModel<?> model, Player player, float partial) {
        InteractionHand hand = player.isUsingItem() ? player.getUsedItemHand() : InteractionHand.MAIN_HAND;
        ItemStack held = visible(player, hand, player.getItemInHand(hand));
        if (!launcher(held) && !player.isUsingItem()) {
            hand = InteractionHand.OFF_HAND;
            held = visible(player, hand, player.getOffhandItem());
        }
        if (!launcher(held)) return;
        Pose pose = sample(player, hand, held, partial);
        boolean left = (hand == InteractionHand.MAIN_HAND) == (player.getMainArm() == HumanoidArm.LEFT);
        var trigger = left ? model.leftArm : model.rightArm;
        var support = left ? model.rightArm : model.leftArm;
        int side = left ? -1 : 1;
        float pitch = model.head.xRot * (.65f + .35f * pose.aim);
        trigger.xRot = pitch - 1.1f - .47f * pose.aim - .18f * pose.kick;
        trigger.yRot = model.head.yRot - side * .06f;
        trigger.zRot = side * (.09f + .08f * pose.kick);
        support.xRot = pitch - 1.03f - .39f * pose.aim - .12f * pose.kick;
        support.yRot = model.head.yRot + side * .72f;
        support.zRot = -side * .12f;
    }
}
