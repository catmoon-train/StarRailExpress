package net.exmo.sre.npc.patch;

import net.exmo.sre.npc.data.NpcConfigData;
import net.exmo.sre.npc.entity.SreNpcEntity;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * NPC 头顶气泡台词补丁。
 */
public final class ChatterPatch {

    private ChatterPatch() {
    }

    public static void tickChatter(SreNpcEntity npc) {
        npc.tickChatterBubble();
        NpcConfigData cfg = npc.getConfig();
        if (!cfg.chatter.enabled) return;

        int interval = Math.max(20, cfg.chatter.intervalTicks);
        if ((npc.tickCount + Math.abs(npc.getId() * 17)) % interval != 0) {
            return;
        }

        boolean hasWitnessPanic = WitnessPatch.getValidMemory(npc) != null
                && !cfg.chatter.witnessPanicLines.isEmpty();
        List<String> pool = hasWitnessPanic ? cfg.chatter.witnessPanicLines : cfg.chatter.lines;
        if (pool.isEmpty()) return;

        String line = pool.get(npc.getRandom().nextInt(pool.size()));
        npc.setChatterBubble(Component.literal(line), cfg.chatter.bubbleDurationTicks);
    }

    public static void sayRandomPanicLine(SreNpcEntity npc) {
        NpcConfigData cfg = npc.getConfig();
        if (cfg.chatter.witnessPanicLines.isEmpty()) return;
        String line = cfg.chatter.witnessPanicLines.get(npc.getRandom().nextInt(cfg.chatter.witnessPanicLines.size()));
        npc.setChatterBubble(Component.literal(line), cfg.chatter.bubbleDurationTicks);
    }
}
