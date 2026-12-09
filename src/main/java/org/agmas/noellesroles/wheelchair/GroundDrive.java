package org.agmas.noellesroles.wheelchair;

import org.joml.Vector3f;

/** Fits a single planar rigid-body velocity to the rolling and side-slip constraints
 * at all ground contacts. Coordinates are chassis-local; positive yaw turns toward -X. */
final class GroundDrive {
    // Normal matrix for lateral velocity, forward velocity and yaw rate.
    // Small diagonal terms keep single-wheel and coincident contacts well-defined.
    private double xx=.01, xz, zz=.01, xr, zr, rr=.02;
    private final double[] throttle=new double[3], steering=new double[3];

    private final double[] axleThrottle=new double[3];

    void contact(float speed,float yaw,double x,double z,float differential,boolean track) {
        double angle=Math.toRadians(yaw);
        double sin=Math.sin(angle), cos=Math.cos(angle);
        // Passive wheels roll freely but still resist lateral slip. Tracks can skid sideways.
        if (speed>0) constrain(-sin,cos,x,z,1,speed,speed*differential);
        if (differential!=0) accumulate(axleThrottle,-sin,cos,x*cos+z*sin,speed);
        constrain(cos,sin,x,z,track ? .35 : 8,0,0);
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

    private Vector3f solve(double[] rhs,float multiplier) {
        double det=xx*zz-xz*xz;
        double vx=(zz*rhs[0]-xz*rhs[1])/det;
        double vz=(xx*rhs[1]-xz*rhs[0])/det;
        double ax=(zz*xr-xz*zr)/det;
        double az=(xx*zr-xz*xr)/det;
        double omega=(rhs[2]-xr*vx-zr*vz)/(rr-xr*ax-zr*az);
        return new Vector3f((float)(vx-ax*omega),(float)(vz-az*omega),(float)omega).mul(multiplier);
    }

    Vector3f axleForward(float multiplier) { return solve(axleThrottle,multiplier); }
    Vector3f forward(float multiplier) { return solve(throttle,multiplier); }
    Vector3f differential(float multiplier) { return solve(steering,multiplier); }
}
