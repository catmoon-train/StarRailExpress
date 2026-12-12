package org.agmas.noellesroles.game.modes.biohazard.crisis;

import io.wifi.starrailexpress.util.ParticleFx;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.modes.biohazard.BiohazardRules;

import java.util.*;

public final class BiohazardDoorManager {
    private final Map<BlockPos, Long> fatigueUntil = new HashMap<>();
    private long shortCircuitUntil = 0L;

    public void clear() {
        fatigueUntil.clear();
        shortCircuitUntil = 0L;
    }

    public boolean isShortCircuit(long gameTime) {
        return gameTime < shortCircuitUntil;
    }

    public void triggerShortCircuit(long gameTime, int durationTicks) {
        shortCircuitUntil = Math.max(shortCircuitUntil, gameTime + durationTicks);
    }

    public int remainingFatigueSeconds(BlockPos pos, long gameTime) {
        Long until = fatigueUntil.get(pos);
        if (until == null || gameTime >= until) {
            return 0;
        }
        return (int) Math.ceil((until - gameTime) / 20.0D);
    }

    public void markFatigue(BlockPos pos, long gameTime, int ticks) {
        fatigueUntil.put(pos.immutable(), gameTime + Math.max(20, ticks));
    }

    public void markDefaultFatigue(BlockPos pos, long gameTime) {
        markFatigue(pos, gameTime, BiohazardRules.DOOR_FATIGUE_TICKS);
    }

    public void tick(ServerLevel level) {
        long now = level.getGameTime();
        if (fatigueUntil.isEmpty()) {
            return;
        }
        Iterator<Map.Entry<BlockPos, Long>> it = fatigueUntil.entrySet().iterator();
        boolean emit = (now % 10L) == 0L;
        while (it.hasNext()) {
            Map.Entry<BlockPos, Long> e = it.next();
            if (now >= e.getValue()) {
                it.remove();
            } else if (emit) {
                BlockPos p = e.getKey();
                ParticleFx.burst(level, ParticleTypes.ELECTRIC_SPARK,
                        p.getX() + 0.5D, p.getY() + 1.0D, p.getZ() + 0.5D,
                        4, 0.25D, 0.45D, 0.25D, 0.02D);
            }
        }
    }

    public List<BlockPos> activeFatiguePositions(long gameTime) {
        List<BlockPos> list = new ArrayList<>();
        for (Map.Entry<BlockPos, Long> e : fatigueUntil.entrySet()) {
            if (gameTime < e.getValue()) {
                list.add(e.getKey());
            }
        }
        return list;
    }
}
