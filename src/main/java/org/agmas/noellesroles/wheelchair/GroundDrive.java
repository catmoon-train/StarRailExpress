package org.agmas.noellesroles.wheelchair;

import org.joml.Vector3f;

/** Combines contact velocities for unit throttle and unit differential steering. */
final class GroundDrive {
    private final Side left=new Side(), right=new Side();

    private static final class Side {
        final Vector3f drive=new Vector3f(), steer=new Vector3f();
        float fastest, guide;
        int count;
        void add(float speed,float yaw,float differential,float moment) {
            if (speed==0) { guide+=moment; return; }
            if (speed<fastest) return;
            if (speed>fastest) {
                drive.zero(); steer.zero(); count=0; fastest=speed;
            }
            double rad=Math.toRadians(yaw);
            var response=new Vector3f(-(float)Math.sin(rad)*speed,(float)Math.cos(rad)*speed,4*moment);
            drive.add(response);
            steer.fma(differential,response);
            count++;
        }
        Vector3f response(boolean differential) {
            return new Vector3f(differential?steer:drive).div(Math.max(1,count));
        }
    }
    void contact(float speed,float yaw,float side,float differential,float moment) {
        if (side>=0) left.add(speed,yaw,differential,moment);
        if (side<=0) right.add(speed,yaw,differential,moment);
    }
    Vector3f forward(float multiplier) {
        var result=left.response(false).add(right.response(false));
        if (left.count+right.count>0) result.z+=4*(left.guide+right.guide);
        return result.mul(.5f*multiplier);
    }
    Vector3f differential(float multiplier) {
        return left.response(true).add(right.response(true)).mul(.5f*multiplier);
    }
}
