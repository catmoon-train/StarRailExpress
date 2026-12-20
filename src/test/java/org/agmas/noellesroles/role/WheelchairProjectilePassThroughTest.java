package org.agmas.noellesroles.role;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/**
 * 改装轮椅不阻挡投射物的回归测试。
 *
 * <p>轮椅由车体（{@code ModularWheelchairEntity}）与若干挂点模块（{@code WheelchairModuleEntity}）
 * 组成，两者都是可被射线 / 投射物扫描到的实体。要让飞刀、飞斧、手榴弹、箭矢等投掷物直接穿过轮椅，
 * 它们必须在 {@code canBeHitByProjectile()} 上拒绝命中，同时射线重建处也要把挂点模块一并跳过。
 * 这些判定依赖运行中的服务端与实体扫描，无法在纯 JVM 单测里构造，因此按项目既有做法用源码结构断言锁住。</p>
 */
class WheelchairProjectilePassThroughTest {

    private static final String CHASSIS_PATH = "src/main/java/org/agmas/noellesroles/wheelchair/ModularWheelchairEntity.java";
    private static final String PART_PATH = "src/main/java/org/agmas/noellesroles/wheelchair/WheelchairModuleEntity.java";
    private static final String MIXIN_PATH = "src/main/java/io/wifi/starrailexpress/mixin/entity/ProjectileUtilMixin.java";

    private static String read(String path) throws Exception {
        return Files.readString(Path.of(path));
    }

    /** 改装轮椅车体不得被投射物命中（交互仍走 isPickable，不受影响）。 */
    @Test
    void chassisIsNotHittableByProjectiles() throws Exception {
        String source = read(CHASSIS_PATH);
        assertTrue(source.contains("public boolean canBeHitByProjectile() { return false; }"),
                "改装轮椅车体仍可被投射物命中，会挡住投掷物");
        // 交互选中依赖 isPickable：不能靠它来挡投射物，否则右键操作轮椅会失效。
        assertFalse(source.contains("public boolean isPickable()"),
                "改装轮椅车体不应改写 isPickable()，交互选中等价于可命中");
    }

    /** 轮椅挂点模块（座椅 / 车轮 / 发动机仓等）同样不得挡住投射物。 */
    @Test
    void chairPartsAreNotHittableByProjectiles() throws Exception {
        String source = read(PART_PATH);
        assertTrue(source.contains("public boolean canBeHitByProjectile() { return false; }"),
                "轮椅挂点模块仍可被投射物命中，会挡住投掷物");
        assertTrue(source.contains("public boolean isPickable() { return !entityData.get(COVERED); }"),
                "挂点模块的交互选中判定被改动，右键安装 / 拆下会失效");
    }

    /** 射线命中重建处必须同时跳过车体与挂点模块。 */
    @Test
    void rayRebuildSkipsChassisAndParts() throws Exception {
        String source = read(MIXIN_PATH);
        int start = source.indexOf("for (Entity candidate : level.getEntities(entity, aABB, widened))");
        assertTrue(start > -1, "射线命中重建循环不见了");
        String loop = source.substring(start, source.indexOf("// 睡袋躺卧玩家", start));
        int skip = loop.indexOf("candidate instanceof WheelchairEntity");
        assertTrue(skip > -1, "射线命中重建没有跳过轮椅车体");
        assertTrue(loop.contains("candidate instanceof WheelchairModuleEntity"),
                "射线命中重建没有跳过轮椅挂点模块，射线仍会被模块挡住");
        assertTrue(skip < loop.indexOf("candidate.getBoundingBox().inflate(f)"),
                "跳过判定必须在求交之前");
    }
}
