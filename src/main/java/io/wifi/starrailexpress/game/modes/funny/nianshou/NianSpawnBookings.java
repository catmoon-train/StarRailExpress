package io.wifi.starrailexpress.game.modes.funny.nianshou;

import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;

/** 编号只在同一局内递增，删除的编号决不指向另一个坐标。预约不含玩家名，也不下发其他年兽的身份。 */
final class NianSpawnBookings {
    private final UUID roundId;
    private int sequence;
    final Map<Integer, Vec3> sites = new LinkedHashMap<>();
    private final Map<UUID, Integer> picks = new HashMap<>();

    NianSpawnBookings(UUID roundId) { this.roundId = roundId; }

    boolean separate(Vec3 pos) {
        for (Vec3 point : sites.values()) if (point.distanceToSqr(pos) < 16) return false;
        return true;
    }

    void offer(Vec3 pos) {
        if (pos != null && separate(pos)) sites.put(++sequence, pos);
    }

    void discard(int id) {
        sites.remove(id);
        picks.values().removeIf(choice -> choice == id);
    }

    int selected(UUID owner) { return picks.getOrDefault(owner, 0); }
    void retain(Collection<UUID> active) { picks.keySet().retainAll(active); }

    boolean taken(UUID owner, int id) { return selected(owner) != id && picks.containsValue(id); }

    boolean choose(UUID round, UUID owner, int id, Predicate<Vec3> safe) {
        Vec3 site = sites.get(id);
        if (!roundId.equals(round) || site == null || taken(owner, id) || !safe.test(site)) return false;
        picks.put(owner, id);
        return true;
    }

    List<Vec3> others(UUID owner) {
        return picks.entrySet().stream().filter(e -> !e.getKey().equals(owner)).map(e -> sites.get(e.getValue())).toList();
    }

    @FunctionalInterface
    interface Space {
        NianSpawnSpace forBeast(UUID beast, Collection<Vec3> reservations);
    }

    /** 先复核所有已预约点，再给漏选或失效的年兽分散补点。整组可行后调用方才准传送第一人。 */
    Map<UUID, Vec3> plan(List<UUID> beasts, Space spaces, Function<NianSpawnSpace, Vec3> extra) {
        Map<UUID, Vec3> result = new LinkedHashMap<>();
        for (UUID id : beasts) {
            Vec3 chosen = sites.get(selected(id));
            if (chosen != null && spaces.forBeast(id, result.values()).valid(chosen)) result.put(id, chosen);
        }
        for (UUID id : beasts) {
            if (result.containsKey(id)) continue;
            var space = spaces.forBeast(id, result.values());
            var available = new ArrayList<>(sites.values());
            available.removeAll(result.values());
            if (!result.isEmpty()) available.sort(Comparator.comparingDouble((Vec3 point) -> result.values().stream()
                    .mapToDouble(point::distanceToSqr).min().orElse(0)).reversed());
            Vec3 point = available.stream().filter(space::valid).findFirst().orElseGet(() -> extra.apply(space));
            if (point == null) return Map.of();
            result.put(id, point);
        }
        return result;
    }
}
