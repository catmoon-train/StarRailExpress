package io.wifi.starrailexpress.train;

import java.util.*;

/** 先规划再落地。状态仅取决于剩余节数、已覆盖的任务以及上一节的出口。 */
final class TrainPlanner {
    static final int REQUIRED = 0x1ff;
    private static final List<Integer> BASIC = List.of(1, 2, 3, 4, 5, 6, 8, 9);

    static int coverage(Collection<Integer> types, boolean rooms) {
        int mask = rooms ? 256 : 0;
        for (int i = 0; i < BASIC.size(); i++) if (types.contains(BASIC.get(i))) mask |= 1 << i;
        // 卧铺内的其他点不算公共点，门和床仍然有效。
        return types.contains(4) ? mask & (256 | 8) : mask;
    }

    record Option<T>(T part, int kind, int coverage, int entry, int exit) {}
    private record Step(int index, int coverage, int exit) {}

    static <T> List<T> choose(List<Option<T>> library, int cars, Random random) {
        if (cars < 5 || cars > 64) throw new IllegalArgumentException("车厢数须为 5–64");
        int roll = random.nextInt(100);
        int first = roll < 5 ? 3 : roll < 45 ? 2 : 1;
        var pools = List.of(new ArrayList<Option<T>>(), new ArrayList<Option<T>>(), new ArrayList<Option<T>>());
        for (var p : library) pools.get(p.kind).add(p);
        for (int tails : new int[]{first, 1, 2, 3}) {
            int n = 1 + cars + tails;
            List<T> path = new ArrayList<>();
            if (extend(pools, cars, n, random, new HashSet<>(), path, 0, -1)) return path;
        }
        throw new IllegalStateException("无可连通的列车组合，请检查车头、车尾、房间、公共任务点和接口");
    }

    private static <T> boolean extend(List<ArrayList<Option<T>>> pools, int cars, int n, Random random,
            Set<Step> seen, List<T> path, int mask, int exit) {
        int i = path.size();
        if (i == n) return mask == REQUIRED;
        if (!seen.add(new Step(i, mask, exit))) return false;
        var choices = new ArrayList<>(pools.get(i == 0 ? 0 : i <= cars ? 1 : 2));
        Collections.shuffle(choices, random);
        // 保留随机顺序，优先补齐缺项，尽量不重复。
        choices.sort(Comparator.comparingInt(o -> (o.coverage & ~mask) != 0 ? 0 : path.contains(o.part) ? 2 : 1));
        for (var p : choices) {
            if (i > 0 && (exit & p.entry) == 0) continue;
            if (i < n - 1 && p.exit == 0) continue;
            path.add(p.part);
            if (extend(pools, cars, n, random, seen, path, mask | p.coverage, p.exit)) return true;
            path.removeLast();
        }
        return false;
    }
}
