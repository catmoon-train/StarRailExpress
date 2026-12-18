package org.agmas.noellesroles.wheelchair;

import org.joml.Vector3f;

/** 按接地点约束解算车体平移与偏航方向，速度大小由动力系统积分。 */
final class GroundDrive {
    private int contacts, mediumWheels;
    private float drivenGrip, rolling;
    // 对角正则项保证只剩一个接地点时仍有解。
    private double xx=.01, xz, zz=.01, xr, zr, rr=.02;
    private final double[] throttle=new double[3], steering=new double[3];

    private final double[] axleThrottle=new double[3];

    void contact(boolean driven, float grip, float resistance, float yaw, double x, double z,
                 float differential, boolean track, float mountSize) {
        contacts++;
        if (!track && mountSize >= .46f) mediumWheels++;
        rolling += resistance;
        double angle = Math.toRadians(yaw);
        double sin = Math.sin(angle), cos = Math.cos(angle);
        if (driven && grip > 0) {
            drivenGrip += grip;
            constrain(-sin, cos, x, z, grip, 1, differential);
            if (differential != 0) accumulate(axleThrottle, -sin, cos, x*cos+z*sin, grip);
        }
        // 从动轮也抑制侧滑，履带允许滑移转向。
        constrain(cos, sin, x, z, grip * (track ? .35 : 8), 0, 0);
    }

    float inertia() {
        return contacts == 0 ? 1f : 1f + .35f * mediumWheels / contacts;
    }

    Vector3f factors(float power) {
        return new Vector3f(power, DrivePhysics.traction(drivenGrip, contacts),
            contacts == 0 ? 0 : rolling / contacts);
    }

    private void constrain(double dx,double dz,double x,double z,double grip,double forward,double steer) {
        double arm=x*dz-z*dx;
        xx+=grip*dx*dx;
        xz+=grip*dx*dz;
        zz+=grip*dz*dz;
        xr+=grip*dx*arm;
        zr+=grip*dz*arm;
        rr+=grip*arm*arm;
        accumulate(throttle,dx,dz,arm,grip*forward);
        accumulate(steering,dx,dz,arm,grip*steer);
    }

    private static void accumulate(double[] rhs,double dx,double dz,double arm,double force) {
        rhs[0]+=dx*force;
        rhs[1]+=dz*force;
        rhs[2]+=arm*force;
    }

    private Vector3f solve(double[] rhs) {
        double det=xx*zz-xz*xz;
        double vx=(zz*rhs[0]-xz*rhs[1])/det;
        double vz=(xx*rhs[1]-xz*rhs[0])/det;
        double ax=(zz*xr-xz*zr)/det;
        double az=(xx*zr-xz*xr)/det;
        double omega=(rhs[2]-xr*vx-zr*vz)/(rr-xr*ax-zr*az);
        return new Vector3f((float)(vx-ax*omega),(float)(vz-az*omega),(float)omega);
    }

    Vector3f axleForward() { return solve(axleThrottle); }
    Vector3f forward() { return solve(throttle); }
    Vector3f differential() { return solve(steering); }
}
