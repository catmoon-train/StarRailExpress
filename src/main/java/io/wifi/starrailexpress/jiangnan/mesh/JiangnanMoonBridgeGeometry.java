package io.wifi.starrailexpress.jiangnan.mesh;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.List;

import static java.lang.Math.*;

/** 对应青溪镇 moonbridge.cjs 的桥面装饰，所有变换相对锚点方块的最小角。 */
public final class JiangnanMoonBridgeGeometry {
    private static final double BASE = 62.45;
    private static final double CROWN = 5.65;
    private static final int CENTER_DISTANCE = 4;

    public static int transverseShift(boolean reversed) {
        return reversed ? 2 * CENTER_DISTANCE : 0;
    }

    private final boolean alongZ;
    private final int half;
    private final double bay;
    private final List<Part> parts = new ArrayList<>();

    public record Part(Block material, double x, double y, double z, Quaternionf rotation,
                       float scaleX, float scaleY, float scaleZ, int lightX, int lightY, int lightZ) {}

    private JiangnanMoonBridgeGeometry(boolean alongZ, int n) {
        this.alongZ = alongZ;
        half = n + 4;
        bay = n - .7;
        for (int side : new int[]{-1, 1}) {
            arch(side, alongZ ? 19 : 23, false);
            railing(side, -half, -3);
            railing(side, -3, 3);
            railing(side, 3, half);
            for (int distance : new int[]{3, n - 1}) {
                double h = floor(deck(distance));
                for (int sign : new int[]{-1, 1}) {
                    add(distance * sign, h + 1.99, side * 3, .74, .19, .74, Blocks.POLISHED_ANDESITE, 0);
                    add(distance * sign, h + 1.71, side * 3, .545, .33, .545, Blocks.CHISELED_STONE_BRICKS, 0);
                }
            }
            arch(side, 11, true);
        }
    }

    public static List<Part> build(boolean alongZ, boolean wide) {
        return List.copyOf(new JiangnanMoonBridgeGeometry(alongZ, wide ? 10 : 8).parts);
    }

    private double deck(int a) {
        return 70 - round(max(0, abs(a) - 2) * 8.0 / (half - 2)) / 2.0;
    }

    private void arch(int side, int count, boolean rim) {
        double rx = bay + (rim ? .54 : 0), ry = CROWN + (rim ? .54 : 0);
        for (int k = 0; k < count; k++) {
            double lo = PI * k / count, hi = PI * (k + 1) / count, t = (lo + hi) / 2;
            double dx = rx * (cos(hi) - cos(lo)), dy = ry * (sin(hi) - sin(lo));
            double x = rx * cos(t), y = BASE + ry * sin(t), angle = atan2(dy, dx);
            if (rim) {
                add(x, y, side * 3.652, hypot(dx, dy) * 1.02, .118, .145, Blocks.POLISHED_TUFF, angle);
            } else {
                boolean key = k == (count - 1) / 2;
                Block stone = key ? Blocks.CHISELED_STONE_BRICKS : k % 4 == 0 ? Blocks.ANDESITE : Blocks.POLISHED_ANDESITE;
                add(x, y, side * 3.59, hypot(dx, dy) * 1.025, key ? 1.14 : .88, key ? .36 : .225, stone, angle);
            }
        }
    }

    private void railing(int side, int a, int b) {
        double y0 = deck(a), y1 = deck(b), angle = atan2(y1 - y0, b - a), len = hypot(b - a, y1 - y0);
        double x = (a + b) / 2.0, y = (y0 + y1) / 2;
        add(x, y + 1.09, side * 3, len + .09, .21, 1.11, Blocks.SMOOTH_STONE, angle);
        add(x, y + .82, side * 3.505, len + .02, .38, .077, Blocks.POLISHED_ANDESITE, angle);
        add(x, y - .62, side * 3.52, len + .04, .17, .14, Blocks.POLISHED_TUFF, angle);
    }

    private void add(double a, double height, double b, double w, double h, double d, Block stone, double angle) {
        // 锚点在桥心正侧四格、标高 69。绕构件中心旋转，Z 向桥交换长宽并绕负 X 轴旋转。
        double x = .5 + (alongZ ? b - CENTER_DISTANCE : a), y = height - 69, z = .5 + (alongZ ? a : b - CENTER_DISTANCE);
        float sine = (float) sin(angle / 2);
        Quaternionf rotation = new Quaternionf(alongZ ? -sine : 0, 0, alongZ ? 0 : sine, (float) cos(angle / 2));
        // 栏杆和望柱的中心可能在实心石材内，沿桥侧向外取光。
        int across = b > 0 ? 0 : -2 * CENTER_DISTANCE;
        parts.add(new Part(stone, x, y, z, rotation, (float) (alongZ ? d : w), (float) h, (float) (alongZ ? w : d),
                alongZ ? across : (int) floor(x), (int) floor(y), alongZ ? (int) floor(z) : across));
    }
}
