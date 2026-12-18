package org.agmas.noellesroles.wheelchair;

import java.util.*;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import static org.agmas.noellesroles.wheelchair.ChairData.*;

/** Resolves moving joints over the saved, chassis-relative mounting layout. */
final class BearingKinematics {
    private record Frame(Vec3 rest, Vec3 pivot, float turn, String slew, boolean steered, AxleTransmission transmission, float signal, float restYaw,float offsetYaw) {
        Vec3 point(Vec3 p) {
            return p.subtract(rest).yRot((float)Math.toRadians(-offsetYaw)).add(pivot);
        }
    }
    private static final Frame ROOT = new Frame(Vec3.ZERO,Vec3.ZERO,0,"",false,AxleTransmission.RIGID,0,0,0);
    private final Map<String,Frame> frames = new HashMap<>();
    private final Map<String,Float> angles = new HashMap<>();
    private final Map<String,Float> torques = new HashMap<>();
    private final Map<String,Float> nextTorques = new HashMap<>();

    private final Map<String,Float> trackedHeadings=new HashMap<>();
    private final Map<String,Float> trackingOffsets=new HashMap<>();
    SlotSpec directChildPose(String id,SlotSpec spec,float chassisYaw,Map<String,Float> targets,Map<String,ModuleInstance> modules) {
        int slash=id.lastIndexOf('/');
        if (slash<0) return spec;
        String joint=id.substring(0,slash);
        if (!targets.containsKey(joint)) return spec;
        var frame=frames.get(joint);
        float offset=trackingOffsets.computeIfAbsent(joint,key -> {
            float rest=chassisYaw+heading(key);
            float current=trackedHeadings.getOrDefault(key,rest);
            float next=Mth.approachDegrees(current,targets.get(key),modules.get(key).steeringRate());
            trackedHeadings.put(key,Mth.wrapDegrees(next));
            return Mth.wrapDegrees(next-rest);
        });
        var position=spec.position().subtract(frame.pivot).yRot((float)Math.toRadians(-offset)).add(frame.pivot);
        return new SlotSpec(spec.name(),position,Mth.wrapDegrees(spec.yaw()+offset),spec.size(),spec.load(),spec.allow(),spec.deny(),spec.install(),spec.remove(),spec.sizeRange());
    }
    void begin() { trackingOffsets.clear(); frames.clear(); restHeadings.clear(); nextTorques.clear(); }
    void finish() {
        trackedHeadings.keySet().retainAll(trackingOffsets.keySet());
        angles.keySet().retainAll(frames.keySet());
        torques.clear();
        torques.putAll(nextTorques);
    }
    void forget(String path) { angles.remove(path); torques.remove(path); }
    SlotSpec resolve(String id,SlotSpec rest,ModuleInstance module,String kind,float chassisYaw,float steer,float lookYaw,Vec3 lookPivot) {
        int slash=id.lastIndexOf('/');
        var parent=slash<0 ? ROOT : frames.get(id.substring(0,slash));
        if (parent==null) parent=ROOT;
        double localX=rest.position().subtract(parent.rest).yRot((float)Math.toRadians(parent.restYaw)).x;
        float signal=parent.transmission.output(parent.signal,localX);
        var pivot=parent.point(rest.position());
        float turn=parent.turn;
        String slew=parent.slew;
        boolean steered=parent.steered;
        // 双轮轴承仅偏转轮子。单轮把手连同前叉和灯座一起绕转向柱偏转。
        if (kind.equals("hub_bearing") || kind.equals("handlebar_bearing")) {
            float limit = Math.min(module.steeringLimit(), ModuleDefinition.turnLimit(kind));
            float angle = Mth.clamp(Mth.approach(angles.getOrDefault(id, 0f),
                steer * limit, module.steeringRate()), -limit, limit);
            angles.put(id,angle);
            turn+=angle;
            steered=true;
        } else if (kind.equals("slew_bearing")) {
            // Keep a world heading so ancestor rotation does not rotate this output.
            restHeadings.put(id,rest.yaw()+module.rotation());
            float base=chassisYaw+rest.yaw()+module.rotation();
            float heading=angles.getOrDefault(id,base+turn);
            float velocity=torques.getOrDefault(id,0f);
            heading=Mth.wrapDegrees(heading+Mth.clamp(velocity,-module.steeringRate(),module.steeringRate()));
            if (lookPivot!=null) {
                heading=lookYaw;
                var arm=lookPivot.subtract(rest.position());
                pivot=pivot.add(arm.yRot((float)Math.toRadians(-parent.turn)))
                    .subtract(arm.yRot((float)Math.toRadians(base-heading)));
            }
            angles.put(id,heading);
            turn=Mth.wrapDegrees(heading-base);
            slew=id;
            steered=false;
        }
        frames.put(id,new Frame(rest.position(),pivot,turn,slew,steered,AxleTransmission.forBehavior(kind),signal,
            rest.yaw()+(module==null?0:module.rotation()),kind.equals("hub_bearing")?parent.turn:turn));
        return new SlotSpec(rest.name(),pivot,Mth.wrapDegrees(rest.yaw()+(kind.equals("hub_bearing")?parent.turn:turn)),rest.size(),rest.load(),
            rest.allow(),rest.deny(),rest.install(),rest.remove(),rest.sizeRange());
    }
    float differential(String id) { return frames.get(id).signal; }
    boolean steered(String id) { return frames.get(id).steered; }
    String region(String id) { return frames.get(id).slew; }
    net.minecraft.nbt.CompoundTag save() {
        var tag=new net.minecraft.nbt.CompoundTag();
        angles.forEach(tag::putFloat);
        return tag;
    }
    void load(net.minecraft.nbt.CompoundTag tag) {
        angles.clear(); torques.clear();
        for (String key : tag.getAllKeys()) {
            float angle=tag.getFloat(key);
            if (Float.isFinite(angle)) angles.put(key,angle);
        }
    }
    float heading(String region) { return frames.get(region).turn+restHeadings.get(region); }
    private final Map<String,Float> restHeadings=new HashMap<>();
    void driveSlew(String region,float torque) { nextTorques.merge(region,torque,Float::sum); }
    Vec3 pivot(String region) { return frames.get(region).pivot; }
}
