package net.exmo.sre.npc.patch;

import net.exmo.sre.npc.data.NpcConfigData;
import net.exmo.sre.npc.entity.SreNpcEntity;
import net.minecraft.network.chat.Component;

import java.util.List;

/** NPC 头顶气泡台词补丁。 */
public final class ChatterPatch {
    private static final String COOLDOWN = "chatter";
    public static final String DEFAULT_GREETING = "sre.auto.2e606e49e5f3";

    private ChatterPatch() {
    }

    public static void reset(SreNpcEntity npc) {
        npc.setGlobalCooldown(COOLDOWN, 0L);
        npc.setChatterBubble(null, 0);
    }

    public static void tickChatter(SreNpcEntity npc) {
        // 路径点与其他模块也会发气泡，不能随日常对话开关停止计时。
        npc.tickChatterBubble();
        NpcConfigData cfg = npc.getConfig();
        if (!cfg.chatter.enabled) return;

        // 应用配置、生成和重生时实体会清空冷却，下一刻即可看到第一句。
        long now = npc.level().getGameTime();
        if (npc.getGlobalCooldownRemainingTicks(COOLDOWN, now) > 0) return;
        if (!npc.getChatterBubble().getString().isEmpty()) return;
        npc.setGlobalCooldown(COOLDOWN, now + Math.max(20, cfg.chatter.intervalTicks));

        if (cfg.witness.enabled && !cfg.chatter.witnessPanicLines.isEmpty()
                && WitnessPatch.getValidMemory(npc) != null) {
            sayRandomPanicLine(npc);
        } else if (!cfg.chatter.lines.isEmpty()) {
            say(npc, cfg.chatter.lines);
        } else if (cfg.chatter.witnessPanicLines.isEmpty()) {
            // 空白配置启用后也有可见反馈；只配了惊恐台词的旧地图仍保持平时沉默。
            npc.setChatterBubble(Component.translatable(DEFAULT_GREETING), cfg.chatter.bubbleDurationTicks);
        }
    }

    public static void sayRandomPanicLine(SreNpcEntity npc) {
        NpcConfigData.ChatterPatchConfig chatter = npc.getConfig().chatter;
        if (chatter.enabled && !chatter.witnessPanicLines.isEmpty()) say(npc, chatter.witnessPanicLines);
    }

    private static void say(SreNpcEntity npc, List<String> pool) {
        String line = pool.get(npc.getRandom().nextInt(pool.size()));
        npc.setChatterBubble(Component.literal(line), npc.getConfig().chatter.bubbleDurationTicks);
    }
}
