package org.agmas.noellesroles.client.emote;

import org.agmas.noellesroles.client.motion.Ease;
import org.agmas.noellesroles.client.motion.FloatTrack;
import org.agmas.noellesroles.client.motion.PoseClip;
import org.agmas.noellesroles.emote.EmoteCatalog.Entry;
import org.agmas.noellesroles.emote.EmoteCatalog.Key;

import java.util.List;
import java.util.Locale;
import java.util.function.Function;

/** 只在客户端初始化时编译一次。短轨停在最后一个关键帧，所有骨骼一起用七刻回正。 */
public final class EmoteClips {
    private record Joint(PoseClip.Bone bone, FloatTrack pitch, FloatTrack yaw, FloatTrack roll) {}

    private EmoteClips() {}

    public static PoseClip build(Entry entry) {
        float end = entry.tracks().values().stream().map(keys -> keys.getLast().tick()).max(Float::compare).orElseThrow();
        var joints = entry.tracks().entrySet().stream().map(track -> {
            var bone = PoseClip.Bone.valueOf(track.getKey().toUpperCase(Locale.ROOT));
            var keys = track.getValue();
            return new Joint(bone, axis(keys, Key::pitch), axis(keys, Key::yaw), axis(keys, Key::roll));
        }).toArray(Joint[]::new);
        return new PoseClip(end + 7, (pose, tick) -> {
            float weight = 1 - Ease.SMOOTH.between(end, end + 7, tick);
            for (var joint : joints) {
                float pitch = joint.pitch.sample(tick), yaw = joint.yaw.sample(tick), roll = joint.roll.sample(tick);
                if (joint.bone == PoseClip.Bone.MAIN_ARM || joint.bone == PoseClip.Bone.OFF_ARM) {
                    // 抬手时逐渐抵消行走摆臂和持物角，收势时平滑交还，未参与的手臂保持原姿势。
                    pose.aim(joint.bone, Ease.SMOOTH.between(0, 4, tick) * weight, pitch, yaw, roll);
                } else {
                    pose.rotate(joint.bone, weight * pitch, weight * yaw, weight * roll);
                }
            }
        });
    }

    private static FloatTrack axis(List<Key> keys, Function<Key, Float> value) {
        var curve = new FloatTrack(0);
        for (Key key : keys) curve = curve.to(key.tick(), value.apply(key), Ease.SMOOTH);
        return curve;
    }
}
