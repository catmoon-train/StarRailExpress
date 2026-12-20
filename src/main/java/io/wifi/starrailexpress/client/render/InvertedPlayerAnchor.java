package io.wifi.starrailexpress.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Matrix4f;

import java.lang.reflect.Method;
import java.util.function.Consumer;

/** 纯视觉倒立时，以动画后的头顶为下界。只抬升本次绘制，不改共享骨骼或实体。 */
public final class InvertedPlayerAnchor {
    private static final float PLAYER_SCALE = 15F / 16F;
    private static final float FOOT_PIVOT = 1.501F;

    private InvertedPlayerAnchor() {}

    // EMF 在第一个部件 render 时才计算本帧姿势；提前走相同的入口，EMF 用 entityRenderCount 去重。
    // 按部件类型缓存可选接口，不依赖 EMF 的类加载，也不在关闭动画时调用 animateNoPause。
    private static final ClassValue<Consumer<ModelPart>> PREPARE = new ClassValue<>() {
        @Override protected Consumer<ModelPart> computeValue(Class<?> type) {
            if (type.getName().startsWith("traben.entity_model_features.")) {
                try {
                    Method root = type.getMethod("getRoot");
                    Method init = root.getReturnType().getMethod("oneTimeRunnable");
                    Method animate = root.getReturnType().getMethod("animate");
                    return part -> {
                        try {
                            Object model = root.invoke(part);
                            if (model == null) return;
                            init.invoke(model);
                            animate.invoke(model);
                        } catch (ReflectiveOperationException ignored) {
                            // 不兼容版本仍按现有姿势计算，原始渲染流程照常执行。
                        }
                    };
                } catch (NoSuchMethodException ignored) {
                    // 原版骨架或无相应延迟动画入口。
                }
            }
            return part -> {};
        }
    };

    public static float lift(ModelPart head, boolean crouching, float scale) {
        if (!head.visible || scale <= 0) return 0;
        PREPARE.get(head.getClass()).accept(head);
        // 旋转后的方块最低点：每根局部轴按投影符号取一端，等价于遍历八角。
        float[] lowest = { Float.POSITIVE_INFINITY };
        head.visit(new PoseStack(), (pose, path, index, cube) -> {
            Matrix4f m = pose.pose();
            float y = m.m31() + (Math.min(m.m01() * cube.minX, m.m01() * cube.maxX)
                    + Math.min(m.m11() * cube.minY, m.m11() * cube.maxY)
                    + Math.min(m.m21() * cube.minZ, m.m21() * cube.maxZ)) / 16F;
            lowest[0] = Math.min(lowest[0], y);
        });
        if (!Float.isFinite(lowest[0])) return 0;
        // 1.21.1 倒置轴在站立高度 + 0.1 格；潜行额外下移两像素。换回玩家模型局部坐标。
        float pivot = 1.8F + 0.1F / scale - (crouching ? 2F / 16F : 0);
        return Math.max(0, FOOT_PIVOT - lowest[0] - pivot / PLAYER_SCALE);
    }
}
