package org.agmas.noellesroles.game.modes.breach;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.Vec3;

/** 每次射击一个起点和全部落点。用相对坐标避免远离世界原点时精度下降。 */
public record ShotTrails(Vec3 from, int[] offsets) {
    private static final int PRECISION = 4096;

    static void write(CompoundTag tag, Vec3 from, Vec3[] ends) {
        tag.putDouble("mx", from.x);
        tag.putDouble("my", from.y);
        tag.putDouble("mz", from.z);
        int[] data = new int[ends.length*3];
        int n = 0;
        for (var end : ends) {
            data[n++] = (int)Math.round((end.x-from.x)*PRECISION);
            data[n++] = (int)Math.round((end.y-from.y)*PRECISION);
            data[n++] = (int)Math.round((end.z-from.z)*PRECISION);
        }
        tag.putIntArray("trails", data);
    }

    public static ShotTrails read(CompoundTag tag, int pellets) {
        int[] data = tag.getIntArray("trails");
        if (data.length == 0 || data.length != pellets*3) return null;
        Vec3 from = new Vec3(tag.getDouble("mx"),tag.getDouble("my"),tag.getDouble("mz"));
        return Double.isFinite(from.lengthSqr()) ? new ShotTrails(from,data) : null;
    }

    public Vec3 end(int index) {
        int i = index*3;
        return from.add((double)offsets[i]/PRECISION,(double)offsets[i+1]/PRECISION,(double)offsets[i+2]/PRECISION);
    }
}
