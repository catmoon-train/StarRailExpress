package org.agmas.noellesroles.game.modes.breach.client;

import com.mojang.math.Axis;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.game.modes.breach.BreachNet;
import net.minecraft.sounds.SoundEvents;
import org.agmas.noellesroles.game.modes.breach.BreachNet.Agent;
import org.agmas.noellesroles.game.modes.breach.BreachNet.Action;
import org.lwjgl.glfw.GLFW;

import java.util.BitSet;
import static org.agmas.noellesroles.game.modes.breach.client.BreachClient.*;

/** 浮港悬城选角：左侧定位列与角色卡，右侧大预览和技能详情；锁定与占用以服务端名单为准。 */
final class DraftScreen extends Screen {
    private static final int W = 544, H = 300;
    private static final int MINT = 0xff65ffdc, GOLD = 0xffffce72, MUTED = 0xff8fa9be, RED = 0xffff697c;
    private static final int PANEL = 0xe60a1a2a, PANEL_LINE = 0x554c7892, CARD = 0xe1112639, CARD_HOVER = 0xf01b394e;
    private static final Agent[] AGENTS = Agent.values();
    private final BitSet taken = new BitSet();
    private int selected;
    private float yaw = -19;

    DraftScreen() {
        super(Component.translatable("breach.draft"));
        selected = state.getInt("agent");
    }
    @Override public boolean isPauseScreen() { return false; }
    @Override public boolean shouldCloseOnEsc() { return false; }
    private float scale() { return Math.min(2f, Math.min((width - 12f) / W, (height - 12f) / H)); }
    private double localX(double x) { return (x - width / 2.0) / scale() + W / 2.0; }
    private double localY(double y) { return (y - height / 2.0) / scale() + H / 2.0; }
    private int pick(double mx, double my) {
        double x = localX(mx), y = localY(my);
        if (x >= 336 && x < 526 && y >= 252 && y < 286) return AGENTS.length;
        if (x < 18 || y < 64 || x >= 328 || y >= 234) return -1;
        int col = (int)((x - 18) / 62), row = (int)((y - 64) / 83);
        if ((x - 18) % 62 >= 58 || (y - 64) % 83 >= 77) return -1;
        return col + 5 * row;
    }
    /** 选角界面点击音效（与职业轮选 / 志愿海选界面保持一致）。 */
    private void playClickSound() {
        if (minecraft != null) {
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
        }
    }
    private void choose(int id) {
        if (!active() || state.getBoolean("locked") || id < 0 || taken.get(id)) return;
        if (id == AGENTS.length) {
            if (!taken.get(Agent.DRAFT.indexOf(AGENTS[selected]))) {
                playClickSound();
                send(Action.LOCK, selected);
            }
        } else {
            playClickSound();
            selected = Agent.DRAFT.get(id).ordinal();
            send(Action.SELECT, selected);
        }
    }
    @Override public boolean mouseClicked(double x, double y, int button) {
        if (button != 0) return false;
        choose(pick(x, y));
        return true;
    }
    @Override public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        if (button == 0 && localX(x) > 332) { yaw += (float)dx / scale() * 1.5f; return true; }
        return false;
    }
    @Override public boolean keyPressed(int key, int scan, int mods) {
        if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) { choose(AGENTS.length); return true; }
        if (key >= GLFW.GLFW_KEY_0 && key <= GLFW.GLFW_KEY_9) { choose((key - GLFW.GLFW_KEY_0 + 9) % 10); return true; }
        return super.keyPressed(key, scan, mods);
    }
    private static Component text(String key) { return Component.translatable("breach." + key); }
    private static void card(GuiGraphics g, int x, int y, int w, int h, int bg, int line) {
        g.fill(x + 1, y, x + w - 1, y + h, bg);
        g.fill(x, y + 1, x + w, y + h - 1, bg);
        g.fill(x + 1, y, x + w - 1, y + 1, line);
        g.fill(x + 1, y + h - 1, x + w - 1, y + h, line);
    }
    @Override public void render(GuiGraphics g, int mx, int my, float partial) {
        if (!active() || minecraft.player == null) return;
        String self = minecraft.player.getStringUUID();
        boolean locked = lineup.getCompound(self).getBoolean("locked");
        if (locked) selected = lineup.getCompound(self).getInt("agent");
        int hover = pick(mx, my), ticks = state.getInt("time");
        Agent current = AGENTS[selected];
        int accent = current.color;

        g.fillGradient(0, 0, width, height, 0xff050d19, 0xff102337);
        g.fillGradient(0, 0, width, 28, 0xee0b1b2e, 0x000b1b2e);
        var pose = g.pose();
        pose.pushPose();
        pose.translate(width / 2f, height / 2f, 0);
        pose.scale(scale(), scale(), 1);
        pose.translate(-W / 2f, -H / 2f, 0);
        card(g, 0, 0, W, H, 0xff0a1727, 0x66557d99);
        g.fill(0, 0, W, 2, accent);
        g.fillGradient(0, 2, W, 34, 0xff102638, 0xff0a1727);
        g.drawString(font, title.getString(), 18, 13, MINT);
        g.drawString(font, text(state.getBoolean("attack") ? "attack" : "defend").getString(), 154, 13, MUTED);
        int time = (ticks + 19) / 20;
        String clock = time / 60 + ":" + (time % 60 < 10 ? "0" : "") + time % 60;
        int cp = W - 92;
        card(g, cp, 8, 74, 20, 0xcc142d3f, 0x5565ffdc);
        g.drawCenteredString(font, clock + "  " + text("draft.clock").getString(), cp + 37, 15, ticks < 100 ? RED : MINT);

        // 定位列头：每列两人，金色减号表示尚无人预选，薄荷色 +N 表示已锁定人数。
        int[] assigned = new int[BreachNet.Role.values().length];
        taken.clear();
        int index = 0;
        for (String key : lineup.getAllKeys().stream().sorted().toList()) {
            var row = lineup.getCompound(key);
            int id = row.getInt("agent");
            boolean ready = row.getBoolean("locked");
            if (ready && row.getBoolean("online")) assigned[AGENTS[id].role.ordinal()]++;
            if (!key.equals(self) && ready) taken.set(Agent.DRAFT.indexOf(AGENTS[id]));
            if (index < 10) {
                int x = 18 + (index / 5) * 62, y = 246 + (index % 5) * 8;
                g.fill(x, y, x + 3, y + 5, AGENTS[id].color);
                g.drawString(font, font.plainSubstrByWidth(row.getString("name"), 46), x + 6, y - 1,
                        !row.getBoolean("online") ? 0xff5d7287 : key.equals(self) ? MINT : 0xffd8e8f2);
                if (ready) g.drawString(font, text("draft.locked").getString(), x + 49, y - 1, MINT);
            }
            index++;
        }
        if (taken.cardinality() == AGENTS.length) taken.clear();
        for (var role : BreachNet.Role.values()) {
            int column = role.ordinal(), count = assigned[column];
            int x = 18 + column * 62;
            String label = Component.translatable(role.key).getString();
            g.drawString(font, label, x + 4, 48, count > 0 ? MINT : MUTED);
            String countText = count == 0 ? "-" : "+" + count;
            g.drawString(font, countText, x + 54 - font.width(countText), 48, count == 0 ? GOLD : MINT);
            g.fill(x, 58, x + 58, 59, count > 0 ? 0x7765ffdc : 0x3357869c);
        }
        for (int i = 0; i < AGENTS.length; i++) {
            int col = i % 5, row = i / 5;
            int x = 18 + col * 62, y = 64 + row * 83;
            Agent agent = Agent.DRAFT.get(i);
            int color = agent.color;
            boolean blocked = taken.get(i), isCurrent = agent == current;
            card(g, x, y, 58, 77, blocked ? 0xa60b1524 : isCurrent ? 0xf0183a4e : hover == i ? CARD_HOVER : CARD, isCurrent ? color : PANEL_LINE);
            if (isCurrent) g.renderOutline(x, y, 58, 77, color);
            g.fill(x + 1, y + 1, x + 4, y + 76, color);
            g.drawString(font, "" + ((i + 1) % 10), x + 7, y + 5, isCurrent ? color : MUTED);
            BreachIcons.agent(g, agent.ordinal(), x + 27, y + 12, 12, color);
            g.drawCenteredString(font, text("agent." + agent.ordinal()).getString(), x + 29, y + 57, blocked ? MUTED : isCurrent ? -1 : 0xffd6e7f2);
        }
        // 右栏：大比例三维角色预览、定位、生命与三条技能。
        card(g, 336, 40, 194, 250, PANEL, 0x6665ffdc);
        g.fillGradient(340, 44, 526, 166, 0xff1a334a, 0xff0d1c2b);
        g.fill(340, 44, 526, 47, accent);
        g.drawString(font, text("agent." + selected).getString(), 348, 52, accent);
        String roleLabel = Component.translatable(current.role.key).getString();
        g.drawString(font, roleLabel + "   /   HP " + BreachNet.MAX_HP, 348, 66, MUTED);
        int detail = 0;
        double px = localX(mx), py = localY(my);
        if (px >= 344 && px < 522 && py >= 176 && py < 224) detail = (int)((py - 176) / 16);
        detail = Math.clamp(detail, 0, 2);
        for (int slot = 0; slot < 3; slot++) {
            var skill = current.skills.get(slot);
            int y = 176 + slot * 16;
            boolean chosen = detail == slot;
            card(g, 344, y, 178, 14, chosen ? 0xff214b62 : 0xff13283a, chosen ? accent : 0x334c748a);
            g.fill(346, y + 2, 349, y + 12, chosen ? accent : 0xff4f6577);
            String key = "[" + key(slot) + "]";
            g.drawString(font, key, 352, y + 3, chosen ? accent : MINT);
            String name = Component.translatable(skill.key).getString();
            g.drawString(font, font.plainSubstrByWidth(name, 96), 374, y + 3, chosen ? -1 : 0xffd4e6f2);
            String price = skill.smoke() ? "$" + org.agmas.noellesroles.game.modes.breach.SkillStock.EXTRA_SMOKE_COST
                    : slot == 0 ? text("free").getString() : "$" + skill.cost + " x" + skill.limit;
            g.drawString(font, price, 517 - font.width(price), y + 3, chosen ? GOLD : MUTED);
        }
        g.fill(344, 228, 522, 229, 0x555d8ba5);
        g.drawWordWrap(font, Component.translatable(current.skills.get(detail).key + ".hint"), 346, 234, 172, 0xffcfe0ec);
        boolean blocked = !locked && taken.get(Agent.DRAFT.indexOf(current));
        boolean canLock = !locked && !blocked;
        card(g, 340, 278, 184, 28, canLock ? (hover == AGENTS.length ? accent : 0xff164456) : 0xff26384a,
                canLock ? accent : 0x44495e70);
        g.drawCenteredString(font, text(locked ? "waiting" : blocked ? "taken" : "lock").getString(), 432, 289,
                canLock ? -1 : 0xff8698a8);
        g.drawCenteredString(font, text("draft.hint").getString(), 236, 290, 0xff6c8ba2);

        AgentRenderer.previews(g, () -> {
            for (int i = 0; i < AGENTS.length; i++) {
                int x = 18 + i % 5 * 62 + 30, y = 64 + i / 5 * 83 + 45;
                AgentRenderer.preview(g, Agent.DRAFT.get(i), x, y, 27, -15, true);
            }
            AgentRenderer.preview(g, current, 433, 184, 73, yaw, false);
        });
        pose.pushPose();
        pose.translate(0, 0, 180);
        for (int i = taken.nextSetBit(0); i >= 0; i = taken.nextSetBit(i + 1)) {
            int x = 18 + i % 5 * 62, y = 64 + i / 5 * 83;
            card(g, x, y, 58, 77, 0xb40a1320, 0x33495d70);
            g.drawCenteredString(font, text("taken").getString(), x + 29, y + 35, 0xff8ea6bb);
        }
        pose.popPose();
        pose.popPose();
    }
}
