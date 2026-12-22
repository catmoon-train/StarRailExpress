package org.agmas.noellesroles.content.entity;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** 竹子只有水平位移能传递给乘客。 */
final class BambooRidePath {
    private BambooRidePath() {}

    static Vec3 atHeight(Vec3 position, double feetY) {
        return new Vec3(position.x, feetY, position.z);
    }

    static AABB sweep(AABB box, Vec3 from, Vec3 to) {
        return box.move(0, to.y - from.y, 0).expandTowards(to.x - from.x, 0, to.z - from.z);
    }
}
