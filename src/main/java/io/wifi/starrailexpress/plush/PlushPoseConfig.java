/*
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package io.wifi.starrailexpress.plush;

import net.minecraft.network.FriendlyByteBuf;

/**
 * Fumo 玩偶的佩戴位置与姿势配置（不可变值对象）。
 * <p>
 * 由客户端本地保存，并在进服及保存编辑时同步至服务端，由服务端广播给所有客户端。
 * 渲染时按「当前显示皮肤的拥有者 UUID」查询，因此别人变形成带有该 Fumo 的玩家时配置保持不变。
 */
public record PlushPoseConfig(
        PlushMountSlot slot,
        float offsetX,
        float offsetY,
        float offsetZ,
        float rotX,
        float rotY,
        float rotZ,
        float scale,
        float headPitch,
        float headYaw,
        float headRoll,
        float leftArmRaise,
        float leftArmForward,
        float rightArmRaise,
        float rightArmForward,
        float leftLegLift,
        float leftLegSplay,
        float rightLegLift,
        float rightLegSplay) {

    public static final float MIN_OFFSET = -0.60F;
    public static final float MAX_OFFSET = 0.60F;
    public static final float MIN_ROT = -180.0F;
    public static final float MAX_ROT = 180.0F;
    public static final float MIN_SCALE = 0.40F;
    public static final float MAX_SCALE = 1.80F;
    public static final float MIN_HEAD = -90.0F;
    public static final float MAX_HEAD = 90.0F;
    public static final float MIN_ARM_RAISE = -120.0F;
    public static final float MAX_ARM_RAISE = 150.0F;
    public static final float MIN_ARM_FORWARD = -120.0F;
    public static final float MAX_ARM_FORWARD = 120.0F;
    public static final float MIN_LEG_LIFT = -90.0F;
    public static final float MAX_LEG_LIFT = 90.0F;
    public static final float MIN_LEG_SPLAY = -60.0F;
    public static final float MAX_LEG_SPLAY = 60.0F;

    private static final float EPS = 1.0E-4F;

    public static final PlushPoseConfig DEFAULT = new PlushPoseConfig(
            PlushMountSlot.HAND,
            0.0F, 0.0F, 0.0F,
            0.0F, 0.0F, 0.0F,
            1.0F,
            0.0F, 0.0F, 0.0F,
            0.0F, 0.0F,
            0.0F, 0.0F,
            0.0F, 0.0F,
            0.0F, 0.0F);

    public PlushPoseConfig sanitize() {
        return new PlushPoseConfig(
                slot == null ? PlushMountSlot.HAND : slot,
                clampFinite(offsetX, MIN_OFFSET, MAX_OFFSET, 0.0F),
                clampFinite(offsetY, MIN_OFFSET, MAX_OFFSET, 0.0F),
                clampFinite(offsetZ, MIN_OFFSET, MAX_OFFSET, 0.0F),
                clampFinite(rotX, MIN_ROT, MAX_ROT, 0.0F),
                clampFinite(rotY, MIN_ROT, MAX_ROT, 0.0F),
                clampFinite(rotZ, MIN_ROT, MAX_ROT, 0.0F),
                clampFinite(scale, MIN_SCALE, MAX_SCALE, 1.0F),
                clampFinite(headPitch, MIN_HEAD, MAX_HEAD, 0.0F),
                clampFinite(headYaw, MIN_HEAD, MAX_HEAD, 0.0F),
                clampFinite(headRoll, MIN_HEAD, MAX_HEAD, 0.0F),
                clampFinite(leftArmRaise, MIN_ARM_RAISE, MAX_ARM_RAISE, 0.0F),
                clampFinite(leftArmForward, MIN_ARM_FORWARD, MAX_ARM_FORWARD, 0.0F),
                clampFinite(rightArmRaise, MIN_ARM_RAISE, MAX_ARM_RAISE, 0.0F),
                clampFinite(rightArmForward, MIN_ARM_FORWARD, MAX_ARM_FORWARD, 0.0F),
                clampFinite(leftLegLift, MIN_LEG_LIFT, MAX_LEG_LIFT, 0.0F),
                clampFinite(leftLegSplay, MIN_LEG_SPLAY, MAX_LEG_SPLAY, 0.0F),
                clampFinite(rightLegLift, MIN_LEG_LIFT, MAX_LEG_LIFT, 0.0F),
                clampFinite(rightLegSplay, MIN_LEG_SPLAY, MAX_LEG_SPLAY, 0.0F));
    }

    public boolean isDefault() {
        return slot == PlushMountSlot.HAND && !hasCustomTransform() && !hasCustomLimbPose();
    }

    public boolean hasCustomTransform() {
        return Math.abs(offsetX) > EPS || Math.abs(offsetY) > EPS || Math.abs(offsetZ) > EPS
                || Math.abs(rotX) > EPS || Math.abs(rotY) > EPS || Math.abs(rotZ) > EPS
                || Math.abs(scale - 1.0F) > EPS;
    }

    public boolean hasCustomLimbPose() {
        return Math.abs(headPitch) > EPS || Math.abs(headYaw) > EPS || Math.abs(headRoll) > EPS
                || Math.abs(leftArmRaise) > EPS || Math.abs(leftArmForward) > EPS
                || Math.abs(rightArmRaise) > EPS || Math.abs(rightArmForward) > EPS
                || Math.abs(leftLegLift) > EPS || Math.abs(leftLegSplay) > EPS
                || Math.abs(rightLegLift) > EPS || Math.abs(rightLegSplay) > EPS;
    }

    public PlushPoseConfig withSlot(PlushMountSlot newSlot) {
        return new PlushPoseConfig(
                newSlot == null ? PlushMountSlot.HAND : newSlot,
                offsetX, offsetY, offsetZ,
                rotX, rotY, rotZ,
                scale,
                headPitch, headYaw, headRoll,
                leftArmRaise, leftArmForward,
                rightArmRaise, rightArmForward,
                leftLegLift, leftLegSplay,
                rightLegLift, rightLegSplay);
    }

    public static PlushPoseConfig defaultForSlot(PlushMountSlot slot) {
        return DEFAULT.withSlot(slot);
    }

    public void encode(FriendlyByteBuf buf) {
        PlushPoseConfig safe = sanitize();
        buf.writeByte(safe.slot.ordinal());
        buf.writeFloat(safe.offsetX);
        buf.writeFloat(safe.offsetY);
        buf.writeFloat(safe.offsetZ);
        buf.writeFloat(safe.rotX);
        buf.writeFloat(safe.rotY);
        buf.writeFloat(safe.rotZ);
        buf.writeFloat(safe.scale);
        buf.writeFloat(safe.headPitch);
        buf.writeFloat(safe.headYaw);
        buf.writeFloat(safe.headRoll);
        buf.writeFloat(safe.leftArmRaise);
        buf.writeFloat(safe.leftArmForward);
        buf.writeFloat(safe.rightArmRaise);
        buf.writeFloat(safe.rightArmForward);
        buf.writeFloat(safe.leftLegLift);
        buf.writeFloat(safe.leftLegSplay);
        buf.writeFloat(safe.rightLegLift);
        buf.writeFloat(safe.rightLegSplay);
    }

    public static PlushPoseConfig decode(FriendlyByteBuf buf) {
        PlushMountSlot slot = PlushMountSlot.fromOrdinal(buf.readByte());
        return new PlushPoseConfig(
                slot,
                buf.readFloat(), buf.readFloat(), buf.readFloat(),
                buf.readFloat(), buf.readFloat(), buf.readFloat(),
                buf.readFloat(),
                buf.readFloat(), buf.readFloat(), buf.readFloat(),
                buf.readFloat(), buf.readFloat(),
                buf.readFloat(), buf.readFloat(),
                buf.readFloat(), buf.readFloat(),
                buf.readFloat(), buf.readFloat()).sanitize();
    }

    private static float clampFinite(float value, float min, float max, float fallback) {
        if (!Float.isFinite(value)) {
            return fallback;
        }
        if (value < min) {
            return min;
        }
        if (value > max) {
            return max;
        }
        // 避免出现 -0.0F 导致 equals/hashCode 差异
        return value == 0.0F ? 0.0F : value;
    }

    /** 内置姿势预设（保留当前佩戴位置，只替换姿势参数）。 */
    public enum Preset {
        SIT("sit", DEFAULT),
        WAVE("wave", new PlushPoseConfig(
                PlushMountSlot.HAND,
                0.0F, 0.0F, 0.0F,
                0.0F, 0.0F, 0.0F,
                1.0F,
                -6.0F, -10.0F, 14.0F,
                -15.0F, 10.0F,
                105.0F, 25.0F,
                10.0F, 0.0F,
                -5.0F, 5.0F)),
        CHEER("cheer", new PlushPoseConfig(
                PlushMountSlot.HAND,
                0.0F, 0.0F, 0.0F,
                0.0F, 0.0F, 0.0F,
                1.0F,
                -15.0F, 0.0F, 0.0F,
                115.0F, 20.0F,
                115.0F, 20.0F,
                22.0F, 12.0F,
                22.0F, 12.0F)),
        SHY("shy", new PlushPoseConfig(
                PlushMountSlot.HAND,
                0.0F, 0.0F, 0.0F,
                0.0F, 0.0F, 0.0F,
                1.0F,
                14.0F, 16.0F, -18.0F,
                25.0F, 75.0F,
                25.0F, 75.0F,
                0.0F, -18.0F,
                0.0F, -18.0F)),
        SLEEP("sleep", new PlushPoseConfig(
                PlushMountSlot.HAND,
                0.0F, 0.08F, 0.0F,
                -90.0F, 0.0F, 0.0F,
                1.0F,
                10.0F, 8.0F, 12.0F,
                -25.0F, 0.0F,
                -25.0F, 0.0F,
                -8.0F, 15.0F,
                -8.0F, 15.0F)),
        UPSIDE_DOWN("upside_down", new PlushPoseConfig(
                PlushMountSlot.HAND,
                0.0F, 0.45F, 0.0F,
                0.0F, 0.0F, 180.0F,
                1.0F,
                -10.0F, 0.0F, 0.0F,
                95.0F, 0.0F,
                95.0F, 0.0F,
                -28.0F, 10.0F,
                28.0F, 10.0F));

        private final String id;
        private final PlushPoseConfig template;

        Preset(String id, PlushPoseConfig template) {
            this.id = id;
            this.template = template;
        }

        public String id() {
            return id;
        }

        public String translationKey() {
            return "gui.sre.fumo_pose.preset." + id;
        }

        public PlushPoseConfig applyTo(PlushMountSlot slot) {
            return template.withSlot(slot).sanitize();
        }
    }
}
