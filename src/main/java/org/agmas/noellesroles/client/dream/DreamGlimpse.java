package org.agmas.noellesroles.client.dream;

import io.wifi.starrailexpress.api.RoleTeam;
import net.minecraft.client.Minecraft;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/** 只暂时放行原版人物渲染；不复制实体、不改变语音、准星和交互目标。 */
final class DreamGlimpse {
    private final RandomSource random = RandomSource.create();
    private final Set<UUID> visible = new HashSet<>();
    private int delay, remaining;

    void reset() {
        visible.clear();
        remaining = 0;
        delay = 90 + random.nextInt(181);
    }

    boolean active() {
        return remaining > 0;
    }

    private static boolean eligible(Player p, Player self) {
        return p != self && p.isAlive() && !p.isRemoved() && !p.isSpectator() && !p.isInvisible()
                && !p.isInvisibleTo(self) && !(p instanceof DreamActor) && !(p instanceof DreamWalker)
                && RoleTeam.CIVILIAN.matchesPlayer(p);
    }

    boolean shows(Player player, Player self) {
        return self != null && visible.contains(player.getUUID()) && eligible(player, self);
    }

    void tick(Minecraft mc, DreamWalker walker, boolean blocked) {
        if (blocked) {
            if (active()) reset();
            return;
        }
        if (active()) {
            if (--remaining == 0) visible.clear();
            return;
        }
        if (--delay > 0 || mc.player == null || mc.level == null) return;
        delay = 80 + random.nextInt(81);
        if (random.nextInt(3) == 0) return;
        var candidates = new ArrayList<UUID>();
        for (Player p : mc.level.players()) {
            if (p.distanceToSqr(walker) <= 24 * 24 && eligible(p, mc.player) && walker.hasLineOfSight(p)) {
                candidates.add(p.getUUID());
            }
        }
        if (candidates.isEmpty()) return;
        int count = 1 + random.nextInt(Math.min(4, candidates.size()));
        for (int i = 0; i < count; i++) visible.add(candidates.remove(random.nextInt(candidates.size())));
        remaining = 220 + random.nextInt(81);
        delay = 420 + random.nextInt(381);
    }
}
