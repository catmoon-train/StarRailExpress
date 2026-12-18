package org.agmas.noellesroles.game.roles.innocence.chalk_master;

public final class ChalkPhysics {

    public static final float FORBID_CLIENT_BLOCK_RADIUS = 0.46F;
    public static final float FORBID_CLIENT_PUSH_RADIUS = 0.475F;
    public static final float FORBID_SERVER_BLOCK_RADIUS = 0.30F;
    /**
     * 特殊粉笔的效果触发半径（水平）。
     *
     * <p>必须和画出来的痕迹对得上：玩家碰撞箱半宽 0.3 格，痕迹渲染半径约 0.105 格，
     * 半径取 0.40 表示玩家身体真的压在痕迹上才算「踩中」。取值过大时站在痕迹旁边
     * （视觉上完全没有踩到）也会触发效果。</p>
     */
    public static final float EFFECT_TRIGGER_RADIUS = 0.40F;
    public static final float AIM_HIT_RADIUS = 0.35F;
    /** 站在痕迹上时脚底与痕迹高度允许的偏差（格）：薄台阶 / 压力板这类高度差仍算还踩着这层痕迹。 */
    private static final double STAND_ON_TOLERANCE = 0.35D;

    private ChalkPhysics() {
    }

    public record Vec3f(float x, float y, float z) {
    }

    public record XZPos(double x, double z) {
    }

    /** 将实体世界命中点及法线转换为相对实体脚底与朝向的局部坐标系。 */
    public static Vec3f worldToEntityLocalOffset(double worldX, double worldY, double worldZ,
            double entityX, double entityY, double entityZ, float entityYawDeg) {
        double dx = worldX - entityX;
        double dy = worldY - entityY;
        double dz = worldZ - entityZ;
        double rad = Math.toRadians(entityYawDeg);
        double cos = Math.cos(rad);
        double sin = Math.sin(rad);
        // 反向绕 Y 轴旋转 bodyYaw
        float lx = (float) (dx * cos + dz * sin);
        float lz = (float) (-dx * sin + dz * cos);
        return new Vec3f(lx, (float) dy, lz);
    }

    /** 将实体局部坐标/法线旋转回世界坐标系（偏移需另加实体坐标）。 */
    public static Vec3f entityLocalToWorldDelta(float lx, float ly, float lz, float entityYawDeg) {
        double rad = Math.toRadians(entityYawDeg);
        double cos = Math.cos(rad);
        double sin = Math.sin(rad);
        float wx = (float) (lx * cos - lz * sin);
        float wz = (float) (lx * sin + lz * cos);
        return new Vec3f(wx, ly, wz);
    }

    /** 计算 2D 水平线段 (ax,az)->(bx,bz) 上距离点 (px,pz) 最近的坐标。 */
    public static XZPos closestPointOnSegment2D(double ax, double az, double bx, double bz, double px, double pz) {
        double abx = bx - ax;
        double abz = bz - az;
        double lenSq = abx * abx + abz * abz;
        if (lenSq <= 1.0E-12D) {
            return new XZPos(ax, az);
        }
        double t = Math.max(0.0D, Math.min(1.0D, ((px - ax) * abx + (pz - az) * abz) / lenSq));
        return new XZPos(ax + abx * t, az + abz * t);
    }

    /** 计算 2D 水平线段 (ax,az)->(bx,bz) 到点 (px,pz) 的最近距离平方。 */
    public static double segmentDistanceSq2D(double ax, double az, double bx, double bz, double px, double pz) {
        XZPos c = closestPointOnSegment2D(ax, az, bx, bz, px, pz);
        double dx = px - c.x();
        double dz = pz - c.z();
        return dx * dx + dz * dz;
    }

    /**
     * 判定玩家是否正跨入某禁止粉笔点的水平禁区，并计算切向滑动后的安全外沿位置；
     * 若未跨入或正在远离则返回 null。
     */
    public static XZPos resolveForbidSlide(double prevX, double prevZ, double curX, double curZ,
            double markX, double markZ, double blockRadius, double pushRadius) {
        double prevDx = prevX - markX;
        double prevDz = prevZ - markZ;
        double prevDistSq = prevDx * prevDx + prevDz * prevDz;
        double curDx = curX - markX;
        double curDz = curZ - markZ;
        double curDistSq = curDx * curDx + curDz * curDz;

        // 已经在内部时允许向外走出，避免卡死在红粉线上
        if (curDistSq > prevDistSq + 1.0E-8D && prevDistSq < blockRadius * blockRadius) {
            return null;
        }
        double segDistSq = segmentDistanceSq2D(prevX, prevZ, curX, curZ, markX, markZ);
        if (segDistSq >= blockRadius * blockRadius) {
            return null;
        }

        // 优先使用当前相对向量推回，若过于靠近中心则沿来向推回
        double nx = curDx;
        double nz = curDz;
        double len = Math.hypot(nx, nz);
        if (len < 1.0E-5D) {
            nx = prevDx;
            nz = prevDz;
            len = Math.hypot(nx, nz);
        }
        if (len < 1.0E-5D) {
            nx = prevX - curX;
            nz = prevZ - curZ;
            len = Math.hypot(nx, nz);
        }
        if (len < 1.0E-5D) {
            return new XZPos(prevX, prevZ);
        }
        nx /= len;
        nz /= len;
        return new XZPos(markX + nx * pushRadius, markZ + nz * pushRadius);
    }

    /** 计算 3D 射线到粉笔点的最近距离，超出 maxDist 或不在射线上返回 Double.POSITIVE_INFINITY。 */
    public static double rayDistanceToPoint(double ox, double oy, double oz,
            double dx, double dy, double dz, double maxDist,
            double px, double py, double pz) {
        double vx = px - ox;
        double vy = py - oy;
        double vz = pz - oz;
        double proj = vx * dx + vy * dy + vz * dz;
        if (proj < 0.0D || proj > maxDist) {
            return Double.POSITIVE_INFINITY;
        }
        double cx = ox + dx * proj;
        double cy = oy + dy * proj;
        double cz = oz + dz * proj;
        return Math.sqrt((px - cx) * (px - cx) + (py - cy) * (py - cy) + (pz - cz) * (pz - cz));
    }

    /**
     * 禁止粉笔的滑动屏障用的垂直重叠判定：只要身体与痕迹有交叠就算跨入禁区，
     * 因此允许痕迹落在脚底下方 1.65 格（跳起 / 上下层台阶都算撞到红线）。
     */
    public static boolean verticalOverlapsMark(double entityMinY, double entityMaxY, double markY) {
        return entityMaxY >= markY - 0.35D && entityMinY <= markY + 1.65D;
    }

    /**
     * 特殊粉笔的<b>效果</b>触发判定用的垂直条件：玩家必须真的踩在这层痕迹上。
     *
     * <p>不能复用 {@link #verticalOverlapsMark}：那套判定给禁止粉笔的滑动屏障用，
     * 允许痕迹落在脚底下方 1.65 格，套用到效果上就会让站在上一层地板的玩家白拿药水效果。</p>
     * @param entityMinY 玩家脚底 Y
     * @param markY      痕迹所在高度（画在地面方块顶面）
     */
    public static boolean standsOnMark(double entityMinY, double markY) {
        return Math.abs(entityMinY - markY) <= STAND_ON_TOLERANCE;
    }

    public static boolean isGroundNormal(float nx, float ny, float nz) {
        float len = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (len < 1.0E-4F) {
            return false;
        }
        return (ny / len) >= 0.7F;
    }
}
