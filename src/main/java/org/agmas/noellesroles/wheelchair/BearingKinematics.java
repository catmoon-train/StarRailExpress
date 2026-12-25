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

    // 旧存档只有回转轴承使用世界角，首次按父子顺序解算时转换为局部角。
    private boolean legacyWorldAngles;

    void begin() { frames.clear(); restHeadings.clear(); nextTorques.clear(); }
    void clearDrive() { torques.clear(); }
    void finish() {
        legacyWorldAngles = false;
        angles.keySet().retainAll(frames.keySet());
        torques.clear();
        torques.putAll(nextTorques);
    }
    void forget(String path) { angles.remove(path); torques.remove(path); }
    SlotSpec resolve(String id,SlotSpec rest,ModuleInstance module,String kind,float chassisYaw,float steer,float lookYaw) {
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
            float current = angles.getOrDefault(id, 0f);
            // 轮毂转向采用渐进式输入。原先默认 4°/tick 对四轮车过于迟钝，
            // 提高接近速度，同时让松开方向键时更快回正，避免高抓地轮组拖着错误转角前进。
            float rate = module.steeringRate() * (steer == 0 ? 2.0f : 1.75f);
            float angle = Mth.clamp(Mth.approach(current,
                steer * limit, rate), -limit, limit);
            angles.put(id,angle);
            turn+=angle;
            steered=true;
        } else if (kind.equals("vehicle_door") && module.enabled()) {
            // 门板沿局部 X 轴展开，两侧的铰链都固定在靠近车头的一端（车头为 +Z）。
            // 门绕铰链向外张开 swing 度：局部 X 经 yRot(yaw) 后正好指向车头，
            // 再按 swing 旋转就是铰链到门板的连线开合后的方向，门板位置由此反推。
            float side = id.contains("_right_door") ? -1f : 1f;
            float yaw = rest.yaw() + module.rotation() + parent.turn;
            float swing = -75f * side;
            var hinge = new Vec3(.39 * side, 0, 0);
            pivot = pivot.add(hinge.yRot((float)Math.toRadians(yaw)))
                .subtract(hinge.yRot((float)Math.toRadians(yaw + swing)));
            // 门板的朝向随开合同步旋转；yRot 的角度与 MC yaw 反向，因此这里取负。
            turn -= swing;
        } else if (kind.equals("slew_bearing")) {
            // 静态挂点已包含装配方向，只累加祖先的动态转角。
            float restYaw = rest.yaw() + module.rotation();
            restHeadings.put(id, restYaw);
            float base = chassisYaw + restYaw + parent.turn;
            float local = angles.getOrDefault(id, 0f);
            if (legacyWorldAngles && angles.containsKey(id)) local = Mth.wrapDegrees(local - base);
            float rate = module.steeringRate();
            if (Float.isFinite(lookYaw)) {
                local = Mth.approachDegrees(local, lookYaw - base, rate);
            } else {
                local += Mth.clamp(torques.getOrDefault(id, 0f), -rate, rate);
            }
            local = Mth.wrapDegrees(local);
            angles.put(id, local);
            turn = Mth.wrapDegrees(parent.turn + local);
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
    boolean legacyWorldAngles() { return legacyWorldAngles; }
    void load(net.minecraft.nbt.CompoundTag tag, boolean legacy) {
        legacyWorldAngles = legacy;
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
