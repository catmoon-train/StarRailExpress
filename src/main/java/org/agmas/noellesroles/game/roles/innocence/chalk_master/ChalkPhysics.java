package org.agmas.noellesroles.game.roles.innocence.chalk_master;

public final class ChalkPhysics {

    public static final float FORBID_CLIENT_BLOCK_RADIUS = 0.46F;
    public static final float FORBID_CLIENT_PUSH_RADIUS = 0.475F;
    public static final float FORBID_SERVER_BLOCK_RADIUS = 0.30F;
    public static final float EFFECT_TRIGGER_RADIUS = 0.55F;
    public static final float AIM_HIT_RADIUS = 0.35F;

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

    public static boolean verticalOverlapsMark(double entityMinY, double entityMaxY, double markY) {
        return entityMaxY >= markY - 0.35D && entityMinY <= markY + 1.65D;
    }

    public static boolean isGroundNormal(float nx, float ny, float nz) {
        float len = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (len < 1.0E-4F) {
            return false;
        }
        return (ny / len) >= 0.7F;
    }
}
