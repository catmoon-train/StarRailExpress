package org.agmas.harpymodloader.modded_murder;

import io.wifi.starrailexpress.api.SRERole;
import org.agmas.noellesroles.game.roles.neutral.leader.LeaderFollowerEffects;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Predicate;
import java.util.stream.Stream;

/** 本局只决定一次余数的归属。补抽时从同一份初始配额扣除仍在场的职业。 */
public final class NeutralRoleDraw {
    private enum Kind { INDEPENDENT, KILLER, OTHER }

    private final NeutralSlots initial;
    private final List<SRERole> forced;

    public NeutralRoleDraw(int total, List<SRERole> forced) {
        initial = NeutralSlots.split(total, ThreadLocalRandom.current().nextBoolean());
        this.forced = new ArrayList<>(forced);
    }

    public static NeutralRoleDraw forRound(int participants, int remaining, ForcedRolePlanner.ForcedSet forced) {
        if (!NeutralSlots.enabled(participants)) return null;
        // 所有谋杀选角入口都已经扣过强制职业。先还原总额再分组，不能把余量重新三等分。
        int total = remaining + forced.neutralSlots();
        return total > 0 ? new NeutralRoleDraw(total, forced.members()) : null;
    }

    public void release(SRERole voided) {
        forced.remove(voided);
    }

    private Kind kind(SRERole role) {
        if (ForcedRolePlanner.isLeaderRole(role)) {
            return initial.independent() < 2 ? Kind.OTHER : Kind.INDEPENDENT;
        }
        if (role.isNeutralForKiller()) return Kind.KILLER;
        return role.isIndependentWinNeutral() ? Kind.INDEPENDENT : Kind.OTHER;
    }

    static boolean isNeutral(SRERole role) {
        // 部分旧职业同时保留平民标记；与谋杀模式中立池的显式入池判断保持一致。
        return role != null && (role.isNeutrals() || ForcedRolePlanner.poolTypeOf(role) == ForcedRolePlanner.POOL_NEUTRAL);
    }

    /** 与普通绑定展开一样只处理直接搭档；自绑定保留第二个实例，不递归。 */
    public static Stream<SRERole> companions(SRERole role) {
        return role.occupationRoles.stream().filter(NeutralRoleDraw::isNeutral);
    }

    private static int cost(SRERole role) {
        return ForcedRolePlanner.slotCount(role) + companions(role).mapToInt(ForcedRolePlanner::slotCount).sum();
    }

    private final class Balance {
        private final int[] seats = { initial.independent(), initial.killer(), initial.other() };

        int left() {
            return seats[0] + seats[1] + seats[2];
        }

        void takeGroup(SRERole role) {
            if (isNeutral(role)) take(role);
            if (reservesPartners(role)) companions(role).forEach(this::take);
        }

        void take(SRERole role) {
            int start = kind(role).ordinal();
            int need = ForcedRolePlanner.slotCount(role);
            // 先用尽本类，再按独胜 → 杀手方 → 好人/特殊 → 独胜借位。
            for (int i = 0; i < seats.length && need > 0; i++) {
                int index = (start + i) % seats.length;
                int used = Math.min(need, seats[index]);
                seats[index] -= used;
                need -= used;
            }
        }
    }

    // 平民在中立池之后抽取，未提前预留，仍由原绑定流程置换。
    public static boolean reservesPartners(SRERole role) {
        return role.isNeutrals() || ForcedRolePlanner.poolTypeOf(role) != ForcedRolePlanner.POOL_CIVILIAN;
    }

    /** 每个主职业和预留的中立搭档都需要一名玩家，与占用的阵营名额数无关。 */
    public static int playerCount(List<SRERole> roles) {
        return roles.size() + (int) roles.stream().filter(NeutralRoleDraw::reservesPartners)
                .flatMap(NeutralRoleDraw::companions).count();
    }

    public boolean hasRecruit(List<SRERole> roles) {
        return Stream.concat(forced.stream(), roles.stream().flatMap(r -> Stream.concat(Stream.of(r), companions(r))))
                .anyMatch(LeaderFollowerEffects::isRecruitableRole);
    }

    /** 返回主职业，绑定实例由统一展开流程加入。禁止重新抽取与保留职业或其搭档互斥的候选。 */
    public List<SRERole> select(RoleAssignmentPool pool, List<SRERole> existing) {
        return select(pool, existing, Integer.MAX_VALUE);
    }

    public List<SRERole> select(RoleAssignmentPool pool, List<SRERole> existing, int maxPlayers) {
        List<SRERole> drawn = new ArrayList<>();
        fill(pool, existing, drawn, maxPlayers, true);
        if (drawn.stream().anyMatch(ForcedRolePlanner::isLeaderRole)
                && !hasRecruit(existing) && !hasRecruit(drawn)) {
            drawn.removeIf(ForcedRolePlanner::isLeaderRole);
            fill(pool, existing, drawn, maxPlayers, false);
        }
        return drawn;
    }

    private void fill(RoleAssignmentPool pool, List<SRERole> existing, List<SRERole> drawn,
            int maxPlayers, boolean allowLeader) {
        Balance balance = new Balance();
        // 强制职业列表已由 ForcedRolePlanner 展开，不能再递归扣一遍搭档。
        forced.stream().filter(NeutralRoleDraw::isNeutral).forEach(balance::take);
        existing.forEach(balance::takeGroup);
        drawn.forEach(balance::takeGroup);
        List<SRERole> kept = new ArrayList<>(forced);
        kept.addAll(existing);
        kept.addAll(drawn);
        int players = playerCount(drawn);
        while (balance.left() > 0 && players < maxPlayers) {
            int room = maxPlayers - players;
            Predicate<SRERole> fits = r -> (allowLeader || !ForcedRolePlanner.isLeaderRole(r))
                    && cost(r) <= balance.left() && companions(r).count() < room
                    && !RoleAssignmentManager.conflictsWithExisting(r, kept);
            // 同一加权池保留地图强制、职业卡、权重与数量上限；本类无候选时才循环补缺。
            SRERole role = null;
            for (int offset = 0; offset < balance.seats.length && role == null; offset++) {
                int shift = offset;
                role = pool.selectRole(r -> (pool.hasPendingMapForce(r)
                        || balance.seats[Math.floorMod(kind(r).ordinal() - shift, balance.seats.length)] > 0)
                        && fits.test(r));
            }
            if (role == null) break;
            drawn.add(role);
            kept.add(role);
            balance.takeGroup(role);
            players += 1 + (int) companions(role).count();
        }
    }
}
