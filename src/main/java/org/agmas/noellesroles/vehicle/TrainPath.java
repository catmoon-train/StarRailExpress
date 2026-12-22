package org.agmas.noellesroles.vehicle;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;

/** 按水平弧长回溯车头轨迹；与行驶速度、停车时间和转弯次数无关。 */
final class TrainPath {
    static final double SPACING = 5.65;
    private final double length;
    private final ArrayList<Vec3> nodes;
    private double[] distances;

    TrainPath(Vec3 head, float yaw, int count) {
        length = count * SPACING + 3;
        nodes = new ArrayList<>();
        nodes.add(head);
        nodes.add(head.subtract(Vec3.directionFromRotation(0, yaw).scale(length)));
    }

    TrainPath(TrainPath path) {
        length = path.length;
        nodes = new ArrayList<>(path.nodes);
    }

    static int damage(double speed) { return Math.clamp(Math.round(Math.abs(speed) * 40), 5, 40); }

    Vec3 at(double distance) {
        // 铺轨和轮轴会在同一帧反复取样。每条新路径只累计一次弧长。
        if (distances == null) {
            distances = new double[nodes.size()];
            for (int i = 1; i < nodes.size(); i++)
                distances[i] = distances[i-1] + nodes.get(i).subtract(nodes.get(i-1)).horizontalDistance();
        }
        int index = java.util.Arrays.binarySearch(distances, distance);
        if (index >= 0) return nodes.get(index);
        int end = Math.clamp(-index - 1, 1, nodes.size() - 1);
        double span = distances[end] - distances[end-1];
        return span < .00001 ? nodes.get(end) : nodes.get(end-1).lerp(nodes.get(end), (distance - distances[end-1]) / span);
    }

    float yaw(double distance) {
        Vec3 front = at(distance - 1.65).subtract(at(distance + 1.65));
        return (float) Math.toDegrees(Math.atan2(-front.x, front.z));
    }

    void move(Vec3 head, boolean reverse) {
        distances = null;
        Vec3 old = nodes.getFirst();
        double travel = head.subtract(old).horizontalDistance();
        if (travel < .00001) {
            if (old.y != head.y) nodes.replaceAll(p -> p.add(0, head.y - old.y, 0));
            return;
        }
        if (reverse) {
            Vec3 tail = at(length + travel);
            // at() 刚建立的是倒车前的距离表，截短首段后必须按新节点重建。
            distances = null;
            while (nodes.size() > 2) {
                double d = nodes.get(1).subtract(nodes.getFirst()).horizontalDistance();
                if (d > travel + .00001) break;
                travel -= d;
                nodes.removeFirst();
            }
            nodes.set(0, head);
            nodes.set(nodes.size() - 1, tail);
        } else {
            if (nodes.size() > 2 && old.distanceToSqr(nodes.get(1)) < .04) nodes.set(0, head);
            else nodes.addFirst(head);
            double remaining = length;
            for (int i = 1; i < nodes.size(); i++) {
                Vec3 a = nodes.get(i - 1), b = nodes.get(i);
                double d = b.subtract(a).horizontalDistance();
                if (d >= remaining) {
                    nodes.set(i, a.lerp(b, remaining / d));
                    nodes.subList(i + 1, nodes.size()).clear();
                    break;
                }
                remaining -= d;
            }
        }
    }

    void save(CompoundTag data) {
        int[] offsets = new int[(nodes.size() - 1) * 3];
        int n = 0;
        for (int i = 1; i < nodes.size(); i++) {
            Vec3 p = nodes.get(i).subtract(nodes.getFirst());
            offsets[n++] = (int)Math.round(p.x * 1000);
            offsets[n++] = (int)Math.round(p.y * 1000);
            offsets[n++] = (int)Math.round(p.z * 1000);
        }
        data.putIntArray("TrainPath", offsets);
    }

    void load(CompoundTag data) {
        distances = null;
        int[] offsets = data.getIntArray("TrainPath");
        if (offsets.length < 3 || offsets.length % 3 != 0 || offsets.length > 900) return;
        var points = new ArrayList<Vec3>();
        for (int i = 0; i < offsets.length; i += 3) {
            Vec3 delta = new Vec3(offsets[i], offsets[i+1], offsets[i+2]).scale(.001);
            if (delta.horizontalDistance() > length + .1 || Math.abs(delta.y) > 40) return;
            points.add(nodes.getFirst().add(delta));
        }
        nodes.removeLast();
        nodes.addAll(points);
    }
}
