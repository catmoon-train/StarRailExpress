package org.agmas.noellesroles.game.roles.shinjuku;

import java.util.ArrayDeque;
import java.util.HashSet;

/** 门局部坐标：前后沿门法线，左右平行门板。只依赖实际可站立的高度，不依赖门扇的开合方向。 */
final class ShinjukuPassage {
    private static final int[][] STEPS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

    interface Floor {
        /** 无地板、撞头、门格、危险格或不在游玩区时返回 NaN。 */
        double height(int normal, int lateral);
    }

    record Spot(int normal, int lateral, double y) { }

    private ShinjukuPassage() { }

    static boolean matches(String key, Integer room) {
        // 锁、警报与加固可能为钥匙名叠加前缀；不能把 1 号房和 11 号房混淆。
        if (key == null || room == null) return false;
        while (key.startsWith("locked:") || key.startsWith("alarmed:") || key.startsWith("reinforced:")) {
            key = key.substring(key.indexOf(':') + 1);
        }
        return key.equals("Room " + room);
    }

    /** 从遗体到房间锚点只能经同层可走格连通，门格即使已经打开也视为房界。 */
    static boolean sharesRoom(int x, int z, Floor floor) {
        if (Math.abs(x) > 12 || Math.abs(z) > 12) return false;
        var start = new Spot(0, 0, floor.height(0, 0));
        if (!Double.isFinite(start.y)) return false;
        var queue = new ArrayDeque<Spot>();
        var visited = new HashSet<Spot>();
        queue.add(start);
        visited.add(start);
        while (!queue.isEmpty()) {
            Spot at = queue.removeFirst();
            if (at.normal == x && at.lateral == z) return true;
            for (int[] step : STEPS) {
                int a = at.normal + step[0], b = at.lateral + step[1];
                if (Math.abs(a) > 12 || Math.abs(b) > 12) continue;
                double y = floor.height(a, b);
                if (!Double.isFinite(y) || Math.abs(y - at.y) > .6) continue;
                Spot next = new Spot(a, b, y);
                if (visited.add(next)) queue.addLast(next);
            }
        }
        return false;
    }

    static Spot outside(double roomOffset, Floor floor) {
        for (int normal : new int[]{1, -1}) {
            if (roomOffset * normal > 0) continue;
            for (int lateral : new int[]{0, -1, 1}) {
                Spot start = new Spot(normal, lateral, floor.height(normal, lateral));
                if (Double.isFinite(start.y) && connected(start, floor)) return start;
            }
        }
        return null;
    }

    /** 不穿墙、不穿门、不跨楼层。门外至少有一条能向外或沿走廊走出四格的连续路线。 */
    private static boolean connected(Spot start, Floor floor) {
        var queue = new ArrayDeque<Spot>();
        var visited = new HashSet<Spot>();
        queue.add(start);
        visited.add(start);
        while (!queue.isEmpty()) {
            Spot here = queue.removeFirst();
            for (int[] step : STEPS) {
                int n = here.normal + step[0], l = here.lateral + step[1];
                if (n == 0) continue;
                double y = floor.height(n, l);
                if (!Double.isFinite(y) || Math.abs(y - here.y) > 0.6) continue;
                if (Math.abs(n - start.normal) >= 4 || Math.abs(l - start.lateral) >= 4) return true;
                Spot next = new Spot(n, l, y);
                if (visited.add(next)) queue.addLast(next);
            }
        }
        return false;
    }
}
