package io.wifi.starrailexpress.game.modes.doors.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.event.AllowItemShowInHand;
import io.wifi.starrailexpress.game.modes.doors.item.DoorFlashlightItem;
import io.wifi.starrailexpress.game.modes.doors.item.DoorItems;
import io.wifi.starrailexpress.game.modes.doors.killer.DoorKillerRoles;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/**
 * Door 模式纯客户端动画控制器：
 * - 注册手电筒 3D 模型开关双态谓词 (starrailexpress:lit)
 * - 驱动第一人称驱魔左轮后坐力上扬、十字架神圣高举、手电按压与呼吸微摆
 * - 提供 HUD 冲击微震与平滑缓动计时
 */
public final class DoorClientAnimHandler {
    private static long revolverKickStartMs = 0L;
    private static long crucifixRaiseStartMs = 0L;
    private static long flashlightClickStartMs = 0L;
    private static long hudShakeUntilMs = 0L;
    private static float hudShakeAmplitude = 0.0f;

    private DoorClientAnimHandler() {
    }

    public static void registerClient() {
        ItemProperties.register(
                DoorItems.DOOR_FLASHLIGHT,
                SRE.id("lit"),
                (stack, level, entity, seed) -> DoorFlashlightItem.isTurnedOn(stack) ? 1.0F : 0.0F
        );
        AllowItemShowInHand.EVENT.register((player, itemStack, mainHand) -> {
            if (player != null && itemStack != null && !itemStack.isEmpty()
                    && SREClient.gameComponent != null
                    && DoorKillerRoles.isDoorKiller(SREClient.gameComponent.getRole(player))) {
                return ItemStack.EMPTY;
            }
            return null;
        });
        UseItemCallback.EVENT.register((player, world, hand) -> {
            ItemStack stack = player.getItemInHand(hand);
            if (world.isClientSide && !player.getCooldowns().isOnCooldown(stack.getItem())) {
                if (stack.is(DoorItems.DOOR_EXORCIST_REVOLVER)) {
                    triggerRevolverKick();
                } else if (stack.is(DoorItems.DOOR_FLASHLIGHT)) {
                    triggerFlashlightClick();
                } else if (stack.is(DoorItems.DOOR_CRUCIFIX)) {
                    triggerCrucifixRaise();
                }
            }
            return InteractionResultHolder.pass(stack);
        });
    }

    public static void triggerRevolverKick() {
        revolverKickStartMs = System.currentTimeMillis();
        triggerHudShake(2.2f, 160L);
    }

    public static void triggerCrucifixRaise() {
        crucifixRaiseStartMs = System.currentTimeMillis();
        triggerHudShake(3.0f, 380L);
    }

    public static void triggerFlashlightClick() {
        flashlightClickStartMs = System.currentTimeMillis();
    }

    public static void triggerHudShake(float amplitudePx, long durationMs) {
        long now = System.currentTimeMillis();
        hudShakeAmplitude = Math.max(hudShakeAmplitude, amplitudePx);
        hudShakeUntilMs = Math.max(hudShakeUntilMs, now + durationMs);
    }

    public static int computeHudShakeX() {
        long now = System.currentTimeMillis();
        if (now >= hudShakeUntilMs) {
            hudShakeAmplitude = 0.0f;
            return 0;
        }
        float decay = Math.min(1.0f, (hudShakeUntilMs - now) / 300.0f);
        return Math.round(Mth.sin(now * 0.085f) * hudShakeAmplitude * decay);
    }

    public static int computeHudShakeY() {
        long now = System.currentTimeMillis();
        if (now >= hudShakeUntilMs) {
            return 0;
        }
        float decay = Math.min(1.0f, (hudShakeUntilMs - now) / 300.0f);
        return Math.round(Mth.cos(now * 0.11f) * hudShakeAmplitude * 0.7f * decay);
    }

    public static void applyFirstPersonTransform(ItemDisplayContext renderMode, ItemStack stack, PoseStack matrices) {
        if (!renderMode.firstPerson() || stack == null || stack.isEmpty()) {
            return;
        }
        long now = System.currentTimeMillis();
        float sign = (renderMode == ItemDisplayContext.FIRST_PERSON_LEFT_HAND) ? -1.0f : 1.0f;

        // 1. 驱魔圣光左轮：开火后坐力上扬 + 快速回弹复位
        if (stack.is(DoorItems.DOOR_EXORCIST_REVOLVER)) {
            long elapsed = now - revolverKickStartMs;
            if (elapsed >= 0L && elapsed < 280L) {
                float p = elapsed / 280.0f;
                float kick = p < 0.22f ? (p / 0.22f) : (1.0f - (p - 0.22f) / 0.78f);
                kick = kick * kick;
                matrices.translate(0.0f, 0.06f * kick, 0.13f * kick);
                matrices.mulPose(Axis.XP.rotationDegrees(26.0f * kick));
                matrices.mulPose(Axis.ZP.rotationDegrees(sign * 4.5f * kick));
            }
            return;
        }

        // 2. 圣光十字架：神圣镇压高举至视野中央并高频圣光微颤
        if (stack.is(DoorItems.DOOR_CRUCIFIX)) {
            long elapsed = now - crucifixRaiseStartMs;
            if (elapsed >= 0L && elapsed < 700L) {
                float p = elapsed / 700.0f;
                float lift = p < 0.25f ? Mth.sin((p / 0.25f) * Mth.HALF_PI)
                        : (p < 0.70f ? 1.0f : (1.0f - (p - 0.70f) / 0.30f));
                float tremor = Mth.sin(now * 0.09f) * 1.8f * lift;
                matrices.translate(-0.22f * sign * lift, 0.16f * lift, -0.12f * lift);
                matrices.mulPose(Axis.YP.rotationDegrees(sign * 14.0f * lift));
                matrices.mulPose(Axis.ZP.rotationDegrees(tremor));
            } else {
                // 日常持握柔和圣光呼吸浮动
                float bob = Mth.sin(now * 0.0035f) * 0.015f;
                matrices.translate(0.0f, bob, 0.0f);
            }
            return;
        }

        // 3. 安神手电筒：按键按压回弹 + 照明呼吸微摆 + 低电量接触抖动
        if (stack.is(DoorItems.DOOR_FLASHLIGHT)) {
            long elapsed = now - flashlightClickStartMs;
            if (elapsed >= 0L && elapsed < 180L) {
                float click = Mth.sin((elapsed / 180.0f) * Mth.PI);
                matrices.translate(0.0f, -0.045f * click, 0.05f * click);
                matrices.mulPose(Axis.XP.rotationDegrees(-7.5f * click));
            }
            if (DoorFlashlightItem.isTurnedOn(stack)) {
                float swayX = Mth.sin(now * 0.0042f) * 0.012f;
                float swayY = Mth.cos(now * 0.0084f) * 0.010f;
                matrices.translate(swayX, swayY, 0.0f);
                int battery = DoorFlashlightItem.getBattery(stack);
                if (battery < DoorFlashlightItem.MAX_BATTERY_TICKS / 5 && (now / 90L) % 7L == 0L) {
                    matrices.mulPose(Axis.ZP.rotationDegrees(Mth.sin(now * 0.2f) * 2.4f));
                }
            }
        }
    }
}
