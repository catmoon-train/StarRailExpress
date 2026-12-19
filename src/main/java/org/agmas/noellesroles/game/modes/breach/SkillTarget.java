package org.agmas.noellesroles.game.modes.breach;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.modes.breach.SkillStock.Skill;

import java.util.ArrayList;
import java.util.List;

/** 两端独立计算准星落点。客户端只画预览，确认包不携带坐标、方向或命中结果。 */
public record SkillTarget(Vec3 center, Vec3 a, Vec3 b, List<BlockPos> cells) {
    private static SkillTarget point(Vec3 pos) { return new SkillTarget(pos, pos, pos, List.of()); }

    public static SkillTarget trace(Player player, Skill skill) {
        if (skill == Skill.ECLIPSE) return point(player.getEyePosition());
        if (skill.aimRange() == 0) return point(player.position());
        Vec3 eye = player.getEyePosition(), look = player.getLookAngle();
        var hit = player.level().clip(new ClipContext(eye, eye.add(look.scale(skill.aimRange())),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        boolean device = switch (skill) {
            case SEED, SNARE, TRAP, THREAD, FORTIFY -> true;
            default -> false;
        };
        if (hit.getType() == HitResult.Type.MISS) return device ? null : point(hit.getLocation());
        Vec3 at = hit.getLocation().add(Vec3.atLowerCornerOf(hit.getDirection().getNormal()).scale(device ? .08 : .06));
        if (!device) return point(at);
        if (skill == Skill.FORTIFY) return ward(player, at, Math.abs(look.x) < Math.abs(look.z));
        double rise = switch (skill) {
            case TRAP -> .25;
            case THREAD -> .55;
            case SNARE -> .35;
            default -> .3;
        };
        Vec3 mid = at.add(0, rise, 0);
        if (!player.level().noCollision(new AABB(mid, mid).inflate(.025))) return null;
        if (skill == Skill.SEED || skill == Skill.SNARE) return point(mid);
        Vec3 right = Vec3.directionFromRotation(0, player.getYRot() + 90).scale(skill == Skill.TRAP ? 4 : 3.8);
        Vec3 a = clip(player, mid, mid.subtract(right)), b = clip(player, mid, mid.add(right));
        return a.distanceToSqr(b) < 4 ? null : new SkillTarget(mid, a, b, List.of());
    }

    private static Vec3 clip(Player p, Vec3 start, Vec3 end) {
        return p.level().clip(new ClipContext(start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p)).getLocation();
    }

    private static SkillTarget ward(Player p, Vec3 at, boolean alongX) {
        BlockPos base = BlockPos.containing(at.add(0, .5, 0));
        int dx = alongX ? 1 : 0, dz = alongX ? 0 : 1;
        int lo = 0, hi = 0;
        while (lo > -2 && p.level().isEmptyBlock(base.offset((lo-1)*dx, 0, (lo-1)*dz))) lo--;
        while (hi < 2 && p.level().isEmptyBlock(base.offset((hi+1)*dx, 0, (hi+1)*dz))) hi++;
        if (hi == lo) return null;
        List<BlockPos> cells = new ArrayList<>(15);
        for (int i = lo; i <= hi; i++) for (int y = 0; y < 3; y++) {
            var pos = base.offset(i*dx, y, i*dz);
            if (!p.level().isEmptyBlock(pos)) return null;
            cells.add(pos);
        }
        if (!p.level().getEntities(null, new AABB(cells.getFirst()).minmax(new AABB(cells.getLast()))).isEmpty()) return null;
        return new SkillTarget(at, Vec3.atBottomCenterOf(cells.getFirst()),
                Vec3.atBottomCenterOf(cells.get(cells.size()-3)), cells);
    }
}
