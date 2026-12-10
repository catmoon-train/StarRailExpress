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

package org.agmas.noellesroles.game.roles.killer.wizard;

import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.util.ParticleFx;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.config.NoellesRolesConfig;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role_data.killer.WizardRoleData;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * 巫师法杖的两种施法：魔法火焰箭（最多贯穿数名玩家、命中即死）与 Explosion! 九环火球术（穿墙 AoE）。
 * 全部为服务端逻辑，配合粒子与音效呈现“华丽”的释放表现。
 */
public final class WizardSpells {

    private WizardSpells() {
    }

    private static NoellesRolesConfig config() {
        return NoellesRolesConfig.HANDLER.instance();
    }

    /**
     * 魔法火焰箭：从视线方向射出一道火焰，遇墙停止，最多贯穿
     * {@link NoellesRolesConfig#wizardFireArrowMaxPierce} 名玩家；命中即直接造成死亡。
     */
    public static void castFireArrow(WizardRoleData comp, ServerPlayer sp) {
        if (!(sp.level() instanceof ServerLevel level)) {
            return;
        }
        Vec3 start = sp.getEyePosition();
        Vec3 dir = sp.getViewVector(1.0f).normalize();
        double range = config().wizardFireArrowRange;
        int maxPierce = config().wizardFireArrowMaxPierce;
        double hitRadius = 1.0;
        double step = 0.25;

        Set<UUID> hit = new HashSet<>();
        Vec3 pos = start;
        int trailPoints = 0;
        Vec3 trailEnd = start;
        for (double traveled = 0; traveled <= range; traveled += step) {
            pos = start.add(dir.scale(traveled));
            // 暗影轨迹：稀疏的灵魂火与黑烟，低调而非张扬——谋杀应当悄无声息
            // 按项目的「一次一包、count=N」规范（见 AGENT.md 粒子发包），
            // 整条轨迹合并成一个包，而不是每格两个包。
            if (traveled % 1.0 < step) {
                trailPoints++;
                trailEnd = pos;
            }
            // 命中玩家（贯穿，命中即死）
            for (Player p : level.players()) {
                if (p == sp || hit.contains(p.getUUID()) || !GameUtils.isPlayerAliveAndSurvival(p)) {
                    continue;
                }
                if (p.getBoundingBox().inflate(hitRadius - 0.5).contains(pos)
                        || p.position().add(0, p.getBbHeight() / 2, 0).distanceToSqr(pos) <= hitRadius * hitRadius) {
                    if (p instanceof ServerPlayer target) {
                        hit.add(p.getUUID());
                        // 命中：低调的灵魂火与黑烟，而非张扬的岩浆迸溅
                        level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, p.getX(), p.getY() + 1.0, p.getZ(),
                                6, 0.2, 0.4, 0.2, 0.01);
                        level.sendParticles(ParticleTypes.SMOKE, p.getX(), p.getY() + 1.0, p.getZ(),
                                4, 0.2, 0.4, 0.2, 0.0);
                        comp.onFireArrowHit(sp, target);
                    }
                }
            }
            // 已达到最大贯穿人数则停止
            if (hit.size() >= maxPierce) {
                break;
            }
            // 遇到实心方块则停止
            BlockPos bp = BlockPos.containing(pos);
            BlockState state = level.getBlockState(bp);
            if (!state.getCollisionShape(level, bp).isEmpty()) {
                break;
            }
        }

        // 用低沉的灵魂气音取代张扬的烈焰咆哮，并压低音量——不再向全场宣告杀手位置
        level.playSound(null, sp.blockPosition(), SoundEvents.SOUL_ESCAPE.value(), SoundSource.PLAYERS, 0.5f, 0.7f);
        // 整条暗影轨迹合并成两个包（灵魂火 + 黑烟），取代原来每格两个包的写法。
        if (trailPoints > 0) {
            ParticleFx.segment(level, ParticleTypes.SOUL_FIRE_FLAME, start, trailEnd,
                    trailPoints, 0.02D, 0.0D);
            ParticleFx.segment(level, ParticleTypes.SMOKE, start, trailEnd,
                    trailPoints, 0.02D, 0.0D);
        }
        level.sendParticles(ParticleTypes.SMOKE, pos.x, pos.y, pos.z, 8, 0.2, 0.2, 0.2, 0.02);
    }

    /**
     * 九环火球术（Explosion!）：沿视线方向飞出（无视墙体），到达首个玩家或最大射程处引爆；
     * 引爆点半径内的玩家（无视墙体阻挡）全部被秒杀。引爆呈“九环”火焰粒子。
     */
    public static void castNineRingFireball(WizardRoleData comp, ServerPlayer sp) {
        if (!(sp.level() instanceof ServerLevel level)) {
            return;
        }
        Vec3 start = sp.getEyePosition();
        Vec3 dir = sp.getViewVector(1.0f).normalize();
        double range = config().wizardFireballRange;
        double radius = config().wizardFireballRadius;
        double step = 0.5;

        // 飞行（穿墙）：遇到玩家附近即引爆。
        // 飞行轨迹的火焰合并成一个包（原来每 0.5 格一个包，range=20 时是 40 个包）。
        Vec3 detonation = start.add(dir.scale(range));
        int flightPoints = 0;
        for (double traveled = 0; traveled <= range; traveled += step) {
            Vec3 pos = start.add(dir.scale(traveled));
            flightPoints++;
            boolean found = false;
            for (Player p : level.players()) {
                if (p == sp || !GameUtils.isPlayerAliveAndSurvival(p)) {
                    continue;
                }
                if (p.position().add(0, p.getBbHeight() / 2, 0).distanceToSqr(pos) <= 1.5 * 1.5) {
                    detonation = pos;
                    found = true;
                    break;
                }
            }
            if (found) {
                break;
            }
        }
        if (flightPoints > 0) {
            ParticleFx.segment(level, ParticleTypes.FLAME, start, detonation,
                    flightPoints * 3, 0.1D, 0.0D);
        }

        explode(level, detonation, radius, sp, comp);
    }

    private static void explode(ServerLevel level, Vec3 center, double radius, ServerPlayer caster,
                                WizardRoleData comp) {
        // “九环”火焰环 + 大爆炸粒子
        // 按项目的「一次一包、count=N」规范（见 AGENT.md 粒子发包）：九环共 162 个点
        // 合并成一个包（原来 162 个包同 tick 喷出），视觉上退化为中心高斯团。
        int ringPoints = 0;
        for (int ring = 1; ring <= 9; ring++) {
            ringPoints += 8 + ring * 2;
        }
        if (ringPoints > 0) {
            ParticleFx.burst(level, ParticleTypes.FLAME, center.x, center.y, center.z,
                    ringPoints, radius * 0.55D, 0.15D, radius * 0.55D, 0.01D);
        }
        level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, center.x, center.y, center.z, 1, 0, 0, 0, 0);
        level.playSound(null, BlockPos.containing(center), SoundEvents.GENERIC_EXPLODE.value(),
                SoundSource.PLAYERS, 4.0f, 0.9f);

        // 无视墙体的 AoE 击杀。
        //
        // 上限必须「先算清目标集合、再动手」，不能靠在遍历中累加计数来 break：
        //  GameUtils.killPlayer 走 server.execute()，死亡结算并非永远在本次调用内完成，
        //  一旦某次击杀被安全时间/护盾/事件否决、或死亡结算延迟，计数就会与实际脱节，
        //  出现单次爆炸把人杀超上限的情况。这里先按上限截断目标列表，
        //  单次击杀数硬性 <= wizardFireballMaxKills。
        //
        //  wizardFireballMaxKills 的语义是「一次九环火球最多杀几人」，
        //  因此这里只做单次上限，不再扣减本局累计击杀数（comp.fireballKills 仅作统计）。
        //  之前的写法用累计额度，巫师杀够 3 人后再次施放会因为额度为 0 而完全不生效。
        int maxKills = Math.max(0, config().wizardFireballMaxKills);
        if (maxKills <= 0) {
            return;
        }

        double r2 = radius * radius;
        // ① 收集爆炸半径内的目标（无视墙体），按距离由近到远排序
        List<Player> candidates = new ArrayList<>();
        for (Player p : level.players()) {
            if (p == caster || !GameUtils.isPlayerAliveAndSurvival(p)) {
                continue;
            }
            if (centerDistanceSqr(p, center) <= r2) {
                candidates.add(p);
            }
        }
        candidates.sort(Comparator.comparingDouble(p -> centerDistanceSqr(p, center)));
        // ② 按单次上限截断，超出的目标只吃爆炸表现、不掉命
        if (candidates.size() > maxKills) {
            candidates = new ArrayList<>(candidates.subList(0, maxKills));
        }

        // ③ 统一结算（数量已受限）
        int killed = 0;
        for (Player p : candidates) {
            // 二次确认：防止同一 tick 内已被其他来源击杀 / 变成不可击杀状态
            if (!GameUtils.isPlayerAliveAndSurvival(p)) {
                continue;
            }
            GameUtils.killPlayer(p, true, caster, Noellesroles.id("wizard_fireball"));
            comp.fireballKills++;
            killed++;
        }
        if (killed > 0) {
            comp.sync();
            comp.onKillWhileShielded();
            caster.getCooldowns().addCooldown(ModItems.WIZARD_STAFF,
                    io.wifi.starrailexpress.game.GameConstants.ITEM_COOLDOWNS.get(
                            io.wifi.starrailexpress.index.TMMItems.KNIFE));
        }
    }

    /** 玩家身体中心到爆炸中心的距离平方（沿用原判定写法，保证爆炸范围不变）。 */
    private static double centerDistanceSqr(Player p, Vec3 center) {
        return p.position().add(0, p.getBbHeight() / 2, 0).distanceToSqr(center);
    }
}
