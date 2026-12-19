/*
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package org.agmas.noellesroles.content.item;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * 星之权杖的选敌规则（纯几何，便于单元测试）。
 * <p>
 * 优先级从高到低：
 * <ol>
 * <li><b>指针正指着的玩家</b>：视线射线穿过其碰撞箱（{@link #rayHitDistance} 命中）最优先，
 * 指针指着谁就锁定谁；多个玩家重叠在这条射线上时，锁定沿射线最近的那个。</li>
 * <li><b>视线锥形兜底</b>：没有命中任何碰撞箱时，沿用原规则在锥形内取夹角最小的玩家；
 * 夹角相同（重叠在同一条判定线上）时取最近的那个。</li>
 * </ol>
 */
public final class StarScepterTargeting {

    /** 视线锥形半角的余弦阈值（约 20 度），与旧实现保持一致。 */
    public static final double CONE_MIN_DOT = 0.94D;

    /** 夹角余弦差小于该值视为「重叠在同一条判定线上」。 */
    private static final double DOT_EPSILON = 1e-7D;

    /** 射线进入距离的比较容差。 */
    private static final double RAY_EPSILON = 1e-6D;

    private StarScepterTargeting() {
    }

    /**
     * 一名候选玩家的打分量。
     *
     * @param rayDistance 视线射线进入该玩家碰撞箱的距离（未命中为 {@link Double#POSITIVE_INFINITY}）
     * @param dot         该玩家眼睛方向与视线方向的夹角余弦
     * @param distance    该玩家眼睛到施法者眼睛的距离
     */
    public record Candidate(double rayDistance, double dot, double distance) {
    }

    /**
     * 视线射线（{@code from} 为起点、{@code dir} 为单位方向向量）首次进入方块盒的距离。
     * <p>
     * 未命中（含射线背向方块盒、平行且落在盒外）返回 {@link Double#POSITIVE_INFINITY}。
     */
    public static double rayHitDistance(Vec3 from, Vec3 dir, AABB box) {
        double tMin = 0.0D;
        double tMax = Double.POSITIVE_INFINITY;
        double[] origin = { from.x, from.y, from.z };
        double[] direction = { dir.x, dir.y, dir.z };
        double[] min = { box.minX, box.minY, box.minZ };
        double[] max = { box.maxX, box.maxY, box.maxZ };
        for (int axis = 0; axis < 3; axis++) {
            if (Math.abs(direction[axis]) < 1e-9D) {
                // 该轴上的射线与盒平行：起点不在区间内则永不相交
                if (origin[axis] < min[axis] || origin[axis] > max[axis]) {
                    return Double.POSITIVE_INFINITY;
                }
                continue;
            }
            double inverse = 1.0D / direction[axis];
            double t1 = (min[axis] - origin[axis]) * inverse;
            double t2 = (max[axis] - origin[axis]) * inverse;
            if (t1 > t2) {
                double swap = t1;
                t1 = t2;
                t2 = swap;
            }
            tMin = Math.max(tMin, t1);
            tMax = Math.min(tMax, t2);
            if (tMin > tMax) {
                return Double.POSITIVE_INFINITY;
            }
        }
        return tMin;
    }

    /**
     * 从候选里挑出要锁定的目标下标；没有可选目标时返回 {@code -1}。
     * <p>
     * 先看指针直接指着的玩家（射线命中碰撞箱），命中多人时取最近的那个；
     * 都没指着时才退回视线锥形，取夹角最小的一个，夹角相同时取最近的。
     */
    public static int pick(List<Candidate> candidates) {
        int bestRay = -1;
        double bestRayDistance = Double.POSITIVE_INFINITY;
        double bestRayEyeDistance = Double.POSITIVE_INFINITY;
        for (int i = 0; i < candidates.size(); i++) {
            Candidate candidate = candidates.get(i);
            if (!Double.isFinite(candidate.rayDistance())) {
                continue;
            }
            boolean nearerEntry = candidate.rayDistance() < bestRayDistance - RAY_EPSILON;
            boolean tiedEntry = Math.abs(candidate.rayDistance() - bestRayDistance) <= RAY_EPSILON
                    && candidate.distance() < bestRayEyeDistance;
            if (bestRay < 0 || nearerEntry || tiedEntry) {
                bestRay = i;
                bestRayDistance = candidate.rayDistance();
                bestRayEyeDistance = candidate.distance();
            }
        }
        if (bestRay >= 0) {
            return bestRay;
        }

        int bestCone = -1;
        double bestDot = CONE_MIN_DOT;
        double bestEyeDistance = Double.POSITIVE_INFINITY;
        for (int i = 0; i < candidates.size(); i++) {
            Candidate candidate = candidates.get(i);
            if (!(candidate.dot() > CONE_MIN_DOT)) {
                continue; // 与旧实现一致：严格大于阈值才算在锥形内
            }
            boolean widerAngle = candidate.dot() > bestDot + DOT_EPSILON;
            boolean tiedAngle = Math.abs(candidate.dot() - bestDot) <= DOT_EPSILON
                    && candidate.distance() < bestEyeDistance;
            if (bestCone < 0 || widerAngle || tiedAngle) {
                bestCone = i;
                bestDot = candidate.dot();
                bestEyeDistance = candidate.distance();
            }
        }
        return bestCone;
    }
}
