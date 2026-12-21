package io.wifi.starrailexpress.event.client;

import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.OptionalInt;

/**
 * 直觉的可选视野限制，在原有触发、颜色计算和缓存之后生效，不会让本来不发光的目标发光。
 * 客户端初始化时注册一次：{@code InstinctVisibility.VIEW_ONLY.register((viewer, target) -> ...)}。
 * 返回 true 的目标须在当前镜头视野内，且眼睛或身体中心至少一处未被方块挡住。
 */
public final class InstinctVisibility {
    @FunctionalInterface
    public interface Rule {
        boolean applies(LocalPlayer viewer, Entity target);
    }

    public static final Event<Rule> VIEW_ONLY = EventFactory.createArrayBacked(Rule.class, rules -> (viewer, target) -> {
        for (Rule rule : rules) if (rule.applies(viewer, target)) return true;
        return false;
    });

    private static Frustum view;
    private static int lastId;
    private static boolean checked;
    private static boolean visible;

    private InstinctVisibility() {}

    public static void beginFrame(WorldRenderContext context) {
        view = context.frustum();
        checked = false;
    }

    /** 对已有直觉颜色应用注册规则；不要把与相机有关的返回值写回跨帧缓存。 */
    public static OptionalInt filter(Entity target, OptionalInt color) {
        if (color.isEmpty()) return color;
        LocalPlayer viewer = Minecraft.getInstance().player;
        if (viewer == null || !VIEW_ONLY.invoker().applies(viewer, target)) return color;
        return inViewOnly(target, color);
    }

    /** 供单独绘制的高亮直接调用。原版同一帧会先问是否描边，再问颜色，复用这两次查询。 */
    public static OptionalInt inViewOnly(Entity target, OptionalInt color) {
        if (color.isEmpty() || view == null || target.level() != Minecraft.getInstance().level) return OptionalInt.empty();
        if (!checked || lastId != target.getId()) {
            lastId = target.getId();
            checked = true;
            var camera = Minecraft.getInstance().gameRenderer.getMainCamera();
            var box = target.getBoundingBox();
            visible = view.isVisible(box) && (clearPath(target, camera.getPosition(), target.getEyePosition())
                    || clearPath(target, camera.getPosition(), box.getCenter()));
        }
        return visible ? color : OptionalInt.empty();
    }

    private static boolean clearPath(Entity target, Vec3 from, Vec3 to) {
        return target.level().clip(new ClipContext(from, to, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE,
                Minecraft.getInstance().getCameraEntity())).getType() == HitResult.Type.MISS;
    }
}
