package org.agmas.noellesroles.game.modes.breach.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.game.modes.breach.BreachNet.Agent;
import org.agmas.noellesroles.game.modes.breach.BreachNet.Phase;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import static org.agmas.noellesroles.game.modes.breach.client.BreachClient.*;

/**
 * 局内战况页：按住原版玩家列表键（默认 Tab）显示双方每个人的击败、阵亡与 K/D。
 * 数据来自 Match 随状态包下发的 kd 字段，不额外发包；松开即关闭。
 */
final class BreachScoreboard {
    private static final int BG = 0xe6081523, LINE = 0x8865ffdc, TEXT = 0xffe6f6ff, MUTED = 0xff8fa6b6;
    private static final int ALLY = 0xff79adff, FOE = 0xffff697c, GOLD = 0xffffce72;
    private static final int ALIVE = 0xff65ffdc, DEAD = 0xffff697c;
    private static final int ROW = 11, COL = 196, GAP = 10, PAD = 12, HEAD = 40;
    // 列偏移按最长名字与两位击杀预留，避免数字与角色名重叠。
    private static final int NAME = 8, AGENT = 86, KILLS = 132, DEATHS = 152, RATIO = 172;

    private record Row(String name, int agent, int kills, int deaths, boolean alive) {}
    private static final Agent[] AGENTS = Agent.values();
    private BreachScoreboard() {}

    static void render(GuiGraphics g) {
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui || !mc.options.keyPlayerList.isDown()) return;
        if (mc.screen instanceof BuyScreen || mc.screen instanceof DraftScreen || mc.screen instanceof TacticalMapScreen
                || mc.screen instanceof SmokeMapScreen) return;
        if (phase() == Phase.DRAFT || !state.contains("kd")) return;
        CompoundTag kd = state.getCompound("kd");
        int own = lineup.getCompound(mc.player.getStringUUID()).getInt("team");
        List<Row> us = rows(kd, own), them = rows(kd, 1 - own);
        var f = mc.font;
        int width = PAD * 2 + COL * 2 + GAP;
        int height = HEAD + Math.max(us.size(), them.size()) * ROW + PAD;
        int left = (g.guiWidth() - width) / 2, top = 18;
        g.fill(left, top, left + width, top + height, BG);
        g.renderOutline(left, top, width, height, LINE);
        g.drawCenteredString(f, Component.translatable("breach.kd.title"), left + width / 2, top + 6, GOLD);
        g.drawCenteredString(f, Component.translatable("breach.kd.score", state.getInt("round"),
                state.getInt("us"), state.getInt("them"), state.getInt("target")),
                left + width / 2, top + 18, MUTED);
        boolean attack = state.getBoolean("attack");
        side(g, f, us, left + PAD, top + HEAD, true, attack);
        side(g, f, them, left + PAD + COL + GAP, top + HEAD, false, !attack);
    }

    private static void side(GuiGraphics g, Font f, List<Row> rows, int x, int y, boolean ally, boolean attacking) {
        g.drawString(f, Component.translatable(ally ? "breach.kd.side.us" : "breach.kd.side.them"), x, y,
                ally ? ALLY : FOE);
        g.drawString(f, Component.translatable(attacking ? "breach.side.attack" : "breach.side.defense"),
                x + 56, y, GOLD);
        int head = y + 13;
        g.drawString(f, Component.translatable("breach.kd.col.player"), x + NAME, head, MUTED);
        g.drawString(f, Component.translatable("breach.kd.col.agent"), x + AGENT, head, MUTED);
        g.drawString(f, Component.translatable("breach.kd.col.k"), x + KILLS, head, MUTED);
        g.drawString(f, Component.translatable("breach.kd.col.d"), x + DEATHS, head, MUTED);
        g.drawString(f, Component.translatable("breach.kd.col.ratio"), x + RATIO, head, MUTED);
        for (int i = 0; i < rows.size(); i++) {
            Row row = rows.get(i);
            int ly = head + 12 + i * ROW;
            g.fill(x + 2, ly + 3, x + 5, ly + 6, row.alive ? ALIVE : DEAD);
            g.drawString(f, f.plainSubstrByWidth(row.name, AGENT - NAME - 8), x + NAME, ly, row.alive ? TEXT : MUTED);
            Component agent = row.agent >= 0 && row.agent < AGENTS.length
                    ? Component.translatable("breach.agent." + row.agent) : Component.empty();
            g.drawString(f, agent, x + AGENT, ly, row.agent >= 0 && row.agent < AGENTS.length
                    ? AGENTS[row.agent].color : MUTED);
            g.drawString(f, String.valueOf(row.kills), x + KILLS, ly, GOLD);
            g.drawString(f, String.valueOf(row.deaths), x + DEATHS, ly, MUTED);
            g.drawString(f, ratio(row.kills, row.deaths), x + RATIO, ly, TEXT);
        }
    }

    private static List<Row> rows(CompoundTag kd, int team) {
        List<Row> rows = new ArrayList<>();
        for (String id : kd.getAllKeys()) {
            CompoundTag who = lineup.getCompound(id);
            if (!who.contains("agent") || who.getInt("team") != team) continue;
            int[] data = kd.getIntArray(id);
            if (data.length < 2) continue;
            rows.add(new Row(who.getString("name"), who.getInt("agent"), data[0], data[1],
                    data.length < 3 || data[2] != 0));
        }
        rows.sort(Comparator.comparingInt(Row::kills).reversed()
                .thenComparingInt(Row::deaths).thenComparing(Row::name));
        return rows;
    }

    /** 与终局回放共用同一套显示规则：无阵亡时直接给出击败数。 */
    private static String ratio(int kills, int deaths) {
        return String.format(Locale.ROOT, "%.2f", deaths == 0 ? kills : (double) kills / deaths);
    }
}
