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

package io.wifi.starrailexpress.mixin.entity;

import io.wifi.starrailexpress.api.mirror.MirrorCopies;
import io.wifi.starrailexpress.content.item.SleepingBagManager;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.content.entity.WheelchairEntity;
import org.agmas.noellesroles.wheelchair.WheelchairModuleEntity;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Optional;
import java.util.function.Predicate;

/**
 * 射线命中判定的统一接管处，在原有逻辑上叠加两类特殊受击盒：
 *
 * <ul>
 *   <li>训练假人 / NPC 的 {@code canReceiveHits()} 目标放行；</li>
 *   <li>睡袋躺卧玩家改用覆盖躺姿身体的受击盒（{@link SleepingBagManager#clipLyingHitBox}）：
 *       原版 {@code Pose.SLEEPING} 的碰撞箱只有 0.2×0.2×0.2 且贴在脚部锚点上，
 *       平躺的身体完全覆盖不到，刀、枪这类射线判定几乎不可能打中。</li>
 * </ul>
 */
@Mixin(ProjectileUtil.class)
public class ProjectileUtilMixin {

    @Inject(method = "getEntityHitResult(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;F)Lnet/minecraft/world/phys/EntityHitResult;", at = @At("HEAD"), cancellable = true)
    private static void onGetEntityHitResult(Level level, Entity entity, Vec3 vec3, Vec3 vec32, AABB aABB,
            Predicate<Entity> predicate, float f, CallbackInfoReturnable<EntityHitResult> cir) {
        double closestDistance = Double.MAX_VALUE;
        Entity closestEntity = null;
        // 只有躺卧受击盒的命中点会被记录下来，其余保持原版「命中实体坐标」的老行为。
        Vec3 closestLyingHit = null;
        Predicate<Entity> widened = candidate -> predicate.test(candidate)
                || candidate instanceof io.wifi.starrailexpress.traindummy.TrainDummyEntity dummy
                        && dummy.canReceiveHits()
                || candidate instanceof net.exmo.sre.npc.entity.SreNpcEntity npc
                        && npc.canReceiveHits();
        for (Entity candidate : level.getEntities(entity, aABB, widened)) {
            // 镜像副本只存在于客户端世界，服务端根本没有它们的 id：一旦被拾取并把 id 发给服务端，
            // 服务端按 id 查实体会得到 null，下游逻辑解引用就会崩溃。所以这里直接跳过。
            if (MirrorCopies.isCopy(candidate)) {
                continue;
            }
            // 忽略轮椅实体与其挂点模块：轮椅（包含汽车修理工的改装轮椅）不应挡住射线 / 投射物，
            // 命中只由乘员与车体后的玩家结算。
            if (candidate instanceof WheelchairEntity || candidate instanceof WheelchairModuleEntity) {
                continue;
            }

            AABB expandedBox = candidate.getBoundingBox().inflate(f);
            Optional<Vec3> hitOptional = expandedBox.clip(vec3, vec32);
            if (hitOptional.isPresent()) {
                double distanceSq = vec3.distanceToSqr(hitOptional.get());
                if (distanceSq < closestDistance) {
                    closestEntity = candidate;
                    closestDistance = distanceSq;
                    closestLyingHit = null;
                }
            }
        }

        // 睡袋躺卧玩家：直接按躺姿身体的受击盒逐个求交。
        // 这里不走 level.getEntities，因为原版碰撞箱只有脚部 0.2 格，站在头部一侧瞄准时
        // 调用方给的搜索盒可能根本框不到那个小方块，实体就不会出现在候选列表里。
        for (Player lying : SleepingBagManager.lyingPlayers(level)) {
            if (lying == entity || !widened.test(lying)) {
                continue;
            }
            Vec3 hit = SleepingBagManager.clipLyingHitBox(lying, vec3, vec32);
            if (hit == null) {
                continue;
            }
            double distanceSq = vec3.distanceToSqr(hit);
            if (distanceSq < closestDistance) {
                closestEntity = lying;
                closestDistance = distanceSq;
                closestLyingHit = hit;
            }
        }

        if (closestEntity == null) {
            cir.setReturnValue(null);
        } else if (closestLyingHit != null) {
            cir.setReturnValue(new EntityHitResult(closestEntity, closestLyingHit));
        } else {
            cir.setReturnValue(new EntityHitResult(closestEntity));
        }
        cir.cancel();
    }

    /**
     * 准星/近战拾取走的重载（{@code GameRenderer#pick}）：原版没命中时补一次躺卧受击盒检测，
     * 命中点更近时以躺卧结果为准。
     */
    @Inject(method = "getEntityHitResult(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;D)Lnet/minecraft/world/phys/EntityHitResult;", at = @At("RETURN"), cancellable = true)
    private static void sre$sleepingBagLyingHit(Entity shooter, Vec3 start, Vec3 end, AABB searchBox,
            Predicate<Entity> predicate, double maxDistSqr, CallbackInfoReturnable<EntityHitResult> cir) {
        if (shooter == null) {
            return;
        }
        EntityHitResult lyingHit = findLyingHit(shooter, start, end, predicate, maxDistSqr);
        if (lyingHit == null) {
            return;
        }
        EntityHitResult current = cir.getReturnValue();
        if (current == null
                || start.distanceToSqr(lyingHit.getLocation()) < start.distanceToSqr(current.getLocation())) {
            cir.setReturnValue(lyingHit);
        }
    }

    /**
     * 在躺卧玩家中找出被射线命中最近的一个。
     *
     * @param maxDistSqr 命中距离上限（平方）；{@code Double.MAX_VALUE} 表示不限制
     */
    @Nullable
    private static EntityHitResult findLyingHit(Entity shooter, Vec3 start, Vec3 end, Predicate<Entity> predicate,
            double maxDistSqr) {
        EntityHitResult best = null;
        double bestDistanceSq = Double.MAX_VALUE;
        for (Player lying : SleepingBagManager.lyingPlayers(shooter.level())) {
            if (lying == shooter || !predicate.test(lying)) {
                continue;
            }
            Vec3 hit = SleepingBagManager.clipLyingHitBox(lying, start, end);
            if (hit == null) {
                continue;
            }
            double distanceSq = start.distanceToSqr(hit);
            if (distanceSq < bestDistanceSq && distanceSq <= maxDistSqr) {
                bestDistanceSq = distanceSq;
                best = new EntityHitResult(lying, hit);
            }
        }
        return best;
    }
}
