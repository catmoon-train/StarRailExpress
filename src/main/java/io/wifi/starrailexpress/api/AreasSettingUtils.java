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

package io.wifi.starrailexpress.api;

public class AreasSettingUtils {
    /**
     * 地图特殊属性。用于特定职业生成。
     */
    public static enum MapSpecialFeatures {
        ALL,
        QIYUCUN,
        BIGMAP,
        UNDERWATER,
        FLY,
        TRAP,
        /** 仅骑马地图生成（驯马师、猎人） */
        HORSE,
        /** 仅可跳跃地图生成 */
        CAN_JUMP,
        /** 仅可召开会议地图生成 */
        MEETING,
        /** 仅可召开会议且启用了投票的地图生成 */
        MEETING_VOTE,
        /** 仅可游玩小游戏地图生成 */
        MINIGAME_QUEST,
        /** 仅拥有状态栏地图生成（mapStatusBar != NONE） */
        MAP_STATUS_BAR,
        /** 仅实验室地图生成（实验室专属职业） */
        LAB,
        /** 仅爬山地图生成（童子军！！！） */
        PEAK,
        /** 仅攻城手地图生成（攻城手） */
        SIEGE,
        /** 仅激光装置地图生成（场景方块「激光轰击中心」相关职业） */
        LASER,
        /** 仅圣诞节地图生成（圣诞爷爷 / 捣蛋地精 / 驯鹿信使） */
        CHRISTMAS,
        /** 仅特警地图生成（特警，由 NoellesRolesConfig.swastMaps 指定；大图特性 BIGMAP 由地图自身声明） */
        SWAST
    }

    public static class StoreableAABB {
        public final double minX;
        public final double minY;
        public final double minZ;
        public final double maxX;
        public final double maxY;
        public final double maxZ;

        public StoreableAABB(net.minecraft.world.phys.AABB aabb) {
            this.minX = aabb.minX;
            this.minY = aabb.minY;
            this.minZ = aabb.minZ;
            this.maxX = aabb.maxX;
            this.maxY = aabb.maxY;
            this.maxZ = aabb.maxZ;
        }

        public StoreableAABB(net.minecraft.world.phys.Vec3 pos1, net.minecraft.world.phys.Vec3 pos2) {
            this.minX = Math.min(pos1.x, pos2.x);
            this.minY = Math.min(pos1.y, pos2.y);
            this.minZ = Math.min(pos1.z, pos2.z);
            this.maxX = Math.max(pos1.x, pos2.x);
            this.maxY = Math.max(pos1.y, pos2.y);
            this.maxZ = Math.max(pos1.z, pos2.z);
        }

        public StoreableAABB(double d, double e, double f, double g, double h, double i) {
            this.minX = Math.min(d, g);
            this.minY = Math.min(e, h);
            this.minZ = Math.min(f, i);
            this.maxX = Math.max(d, g);
            this.maxY = Math.max(e, h);
            this.maxZ = Math.max(f, i);
        }

        public StoreableAABB setMinX(double d) {
            return new StoreableAABB(d, this.minY, this.minZ, this.maxX, this.maxY, this.maxZ);
        }

        public StoreableAABB setMinY(double d) {
            return new StoreableAABB(this.minX, d, this.minZ, this.maxX, this.maxY, this.maxZ);
        }

        public StoreableAABB setMinZ(double d) {
            return new StoreableAABB(this.minX, this.minY, d, this.maxX, this.maxY, this.maxZ);
        }

        public StoreableAABB setMaxX(double d) {
            return new StoreableAABB(this.minX, this.minY, this.minZ, d, this.maxY, this.maxZ);
        }

        public StoreableAABB setMaxY(double d) {
            return new StoreableAABB(this.minX, this.minY, this.minZ, this.maxX, d, this.maxZ);
        }

        public StoreableAABB setMaxZ(double d) {
            return new StoreableAABB(this.minX, this.minY, this.minZ, this.maxX, this.maxY, d);
        }

        public net.minecraft.world.phys.AABB toAABB() {
            return new net.minecraft.world.phys.AABB(this.minX, this.minY, this.minZ, this.maxX, this.maxY, this.maxZ);
        }
    }

    public static class PosWithOrientation {
        public final StoreableVec3 pos;
        public final float yaw;
        public final float pitch;

        public PosWithOrientation(StoreableVec3 pos, float yaw, float pitch) {
            this.pos = pos;
            this.yaw = yaw;
            this.pitch = pitch;
        }

        public PosWithOrientation(double x, double y, double z, float yaw, float pitch) {
            this(new StoreableVec3(x, y, z), yaw, pitch);
        }

    }

    public static class StoreableBlockPos {
        public int x = 0, y = 0, z = 0;

        public int x() {
            return x;
        }

        public int y() {
            return y;
        }

        public int z() {
            return z;
        }

        public StoreableBlockPos(int x, int y, int z) {
            this.x = x;
            this.y = y;
            this.z = z;
        }

        public StoreableBlockPos(net.minecraft.core.BlockPos blockPos) {
            this.x = blockPos.getX();
            this.y = blockPos.getY();
            this.z = blockPos.getZ();
        }

        public net.minecraft.core.BlockPos toBlockPos() {
            return new net.minecraft.core.BlockPos(x, y, z);
        }
    }

    public static class StoreableVec3 {
        public double x = 0, y = 0, z = 0;

        public double x() {
            return x;
        }

        public double y() {
            return y;
        }

        public double z() {
            return z;
        }

        public StoreableVec3(net.minecraft.world.phys.Vec3 vec) {
            this.x = vec.x;
            this.y = vec.y;
            this.z = vec.z;
        }

        public StoreableVec3(double x, double y, double z) {
            this.x = x;
            this.z = z;
            this.y = y;
        }

        public net.minecraft.world.phys.Vec3 toVec3() {
            return new net.minecraft.world.phys.Vec3(x, y, z);
        }
    }
}
