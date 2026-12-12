package net.exmo.sre.npc.data;

/**
 * NPC 巡逻路径点。
 */
public class NpcWaypoint {
    public double x;
    public double y;
    public double z;
    public float yaw;
    public int pauseTicks = 20;
    public double speed = 1.0;
    public String action = "";

    public NpcWaypoint() {
    }

    public NpcWaypoint(double x, double y, double z, float yaw, int pauseTicks, double speed, String action) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.yaw = yaw;
        this.pauseTicks = pauseTicks;
        this.speed = speed;
        this.action = action;
        normalize();
    }

    public void normalize() {
        if (!Double.isFinite(x)) x = 0.0;
        if (!Double.isFinite(y)) y = 0.0;
        if (!Double.isFinite(z)) z = 0.0;
        if (!Float.isFinite(yaw)) yaw = 0.0f;
        if (pauseTicks < 0) pauseTicks = 0;
        if (!Double.isFinite(speed) || speed <= 0.0) speed = 1.0;
        if (speed > 4.0) speed = 4.0;
        action = action == null ? "" : action.trim();
    }

    public NpcWaypoint offset(double dx, double dy, double dz) {
        return new NpcWaypoint(x + dx, y + dy, z + dz, yaw, pauseTicks, speed, action);
    }

    public NpcWaypoint copy() {
        return new NpcWaypoint(x, y, z, yaw, pauseTicks, speed, action);
    }
}
