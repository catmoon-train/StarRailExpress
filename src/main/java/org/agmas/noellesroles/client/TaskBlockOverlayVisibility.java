package org.agmas.noellesroles.client;

/** 任务方块透视的可见性判断；不读取世界、不分配对象。 */
final class TaskBlockOverlayVisibility {
    private TaskBlockOverlayVisibility() {
    }

    /** 仅用于房间指引，忽略工程师道具前缀，不改变服务端开门权限。 */
    static boolean matchesRoom(String keyName, String room) {
        if (keyName == null || room == null || room.isEmpty() || !keyName.endsWith(room)) return false;
        int prefixLength = keyName.length() - room.length();
        int offset = 0;
        while (offset < prefixLength) {
            if (keyName.startsWith("locked:", offset)) offset += "locked:".length();
            else if (keyName.startsWith("alarmed:", offset)) offset += "alarmed:".length();
            else if (keyName.startsWith("reinforced:", offset)) offset += "reinforced:".length();
            else return false;
        }
        return offset == prefixLength;
    }

    static int maxDistanceSquared(boolean ultraPerfMode) {
        return ultraPerfMode ? 64 * 64 : 128 * 128;
    }

    static boolean isOutsideDistance(int blockX, int blockY, int blockZ,
            double cameraX, double cameraY, double cameraZ, int maxDistanceSquared) {
        double dx = blockX + 0.5 - cameraX;
        double dy = blockY + 0.5 - cameraY;
        double dz = blockZ + 0.5 - cameraZ;
        return dx * dx + dy * dy + dz * dz > maxDistanceSquared;
    }
}
