package org.agmas.noellesroles.game.modes.breach.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.game.modes.biohazard.content.BiohazardItems;
import org.agmas.noellesroles.game.modes.breach.ArmorTrade;
import org.agmas.noellesroles.game.modes.breach.Arsenal;
import org.agmas.noellesroles.game.modes.breach.BreachNet.Action;
import org.agmas.noellesroles.game.modes.breach.BreachNet.Agent;
import org.agmas.noellesroles.game.modes.breach.BreachNet.Phase;
import org.agmas.noellesroles.game.modes.breach.SkillStock.Skill;

import java.util.ArrayList;
import java.util.List;

import static org.agmas.noellesroles.game.modes.breach.client.BreachClient.*;

final class BuyScreen extends Screen {
    private static final int W = 540, H = 322, ARMOR = 20, SKILL = 22;
    private static final int MINT = 0xff70ffdb, GOLD = 0xffffd487, DIM = 0xff92a8b9, WHITE = 0xffeffaff, RED = 0xffff958b;
    private static final Arsenal[] GUNS = Arsenal.values();
    private static final Agent[] AGENTS = Agent.values();
    private final ItemStack[] icons = new ItemStack[GUNS.length];
    private final List<Card> cards = new ArrayList<>();
    private final List<Heading> headings = new ArrayList<>();

    private record Heading(Arsenal.Kind kind, int x, int y) {}
    private record Card(int id, int x, int y, int w, int h) {}

    BuyScreen() {
        super(Component.translatable("breach.shop"));
        for (var gun : GUNS) icons[gun.ordinal()] = new ItemStack(BiohazardItems.itemForGun(gun.model()));
        category(Arsenal.Kind.SIDE, 0, 32, 216);
        category(Arsenal.Kind.SMG, 1, 32, 122);
        category(Arsenal.Kind.SHOT, 1, 126, 216);
        category(Arsenal.Kind.RIFLE, 2, 32, 216);
        category(Arsenal.Kind.SCOPE, 3, 32, 138);
        category(Arsenal.Kind.HEAVY, 3, 142, 216);
        for (int i = 0; i < 2; i++) cards.add(new Card(ARMOR + i, 8 + i * 102, 234, 98, 38));
        for (int i = 0; i < 3; i++) cards.add(new Card(SKILL + i, 212 + i * 108, 234, 104, 38));
    }

    // 分类按枪种排列，绘制和点击共用同一批矩形，不改变协议中的商品编号。
    private void category(Arsenal.Kind kind, int column, int top, int bottom) {
        int x = 8 + column * 132, y = top + 14;
        headings.add(new Heading(kind, x, top));
        int count = 0;
        for (var gun : GUNS) if (gun.kind == kind) count++;
        int row = 0;
        for (var gun : GUNS) {
            if (gun.kind != kind) continue;
            int start = y + row * (bottom - y + 2) / count;
            int end = y + (++row) * (bottom - y + 2) / count - 2;
            cards.add(new Card(gun.ordinal(), x, start, 128, end - start));
        }
    }

    @Override public boolean isPauseScreen() { return false; }
    private float scale() { return Math.max(.01f, Math.min(2f, Math.min((width - 8f) / W, (height - 8f) / H))); }

    private Card pick(double mx, double my) {
        double x = (mx - width / 2f) / scale() + W / 2f;
        double y = (my - height / 2f) / scale() + H / 2f;
        for (var c : cards) if (x >= c.x && x < c.x + c.w && y >= c.y && y < c.y + c.h) return c;
        return null;
    }

    private static String tr(String key, Object... args) { return Component.translatable("breach." + key, args).getString(); }
    private static int at(String field, int i) {
        int[] values = state.getIntArray(field);
        return i < values.length ? values[i] : 0;
    }
    private static Skill skill(int slot) { return AGENTS[state.getInt("agent")].skills.get(slot); }

    /** 锁定购买与可退次数独立：例如已买一次的双充能技能可以同时购买和退还。 */
    private record Offer(int cost, int credit, int refundable, String locked) {
        boolean shortfall() { return locked == null && cost > state.getInt("cash"); }
        boolean available() { return locked == null && !shortfall(); }
        String amount() {
            String price = cost < 0 ? "+$" + (-cost) : "$" + cost;
            return credit == 0 || refundable > 0 ? price : tr("shop.delta", price);
        }
        String label() {
            if (refundable > 0) return tr("shop.return", credit);
            return locked == null ? amount() : locked;
        }
        String prompt() {
            String left = locked != null ? locked : shortfall() ? tr("shop.short", cost - state.getInt("cash"))
                    : tr("shop.buy", amount());
            String right = refundable > 0 ? tr("shop.refund", credit, refundable) : tr("shop.no_refund");
            return left + "    /    " + right;
        }
    }

    private Offer offer(int id) {
        if (id < ARMOR) {
            var gun = GUNS[id];
            int paid = at("paid", gun.slot());
            boolean owned = state.getInt(gun.slot() == 0 ? "primary" : "secondary") == id;
            return new Offer(gun.price - paid, paid, owned && paid > 0 ? 1 : 0, owned ? tr("shop.owned") : null);
        }
        if (id < SKILL) {
            int paid = state.getInt("armorPaid"), cost = ArmorTrade.price(id), points = (id - ARMOR + 1) * 25;
            String locked = state.getInt("armor") == points ? tr("shop.owned")
                    : state.getInt("oldArmor") >= points ? tr("shop.covered") : null;
            return new Offer(cost - paid, paid, paid == cost ? 1 : 0, locked);
        }
        int i = id - SKILL;
        var skill = skill(i);
        String locked = skill.price() == 0 ? tr("free") : at("charges", i) >= skill.limit ? tr("shop.full") : null;
        int count = at("skillPaid", i);
        return new Offer(skill.price(), count > 0 ? skill.price() : 0, count, locked);
    }

    @Override public boolean mouseClicked(double x, double y, int button) {
        if (!active() || phase() != Phase.BUY || button != 0 && button != 1) return false;
        Card card = pick(x, y);
        if (card == null) return false;
        int id = card.id;
        Offer offer = offer(id);
        if (button == 0 && offer.available()) {
            if (id >= SKILL) send(Action.BUY_SKILL, id - SKILL);
            else send(Action.BUY, id);
        } else if (button == 1 && offer.refundable > 0) {
            if (id >= SKILL) send(Action.SELL_SKILL, id - SKILL);
            else send(id >= ARMOR ? Action.SELL_ARMOR : Action.SELL_GUN, id);
        }
        return true;
    }

    @Override public void render(GuiGraphics g, int mx, int my, float partial) {
        if (!active() || phase() != Phase.BUY) return;
        g.fill(0, 0, width, height, 0xb4050d19);
        Card hover = pick(mx, my);
        g.pose().pushPose();
        g.pose().translate(width / 2f, height / 2f, 0);
        g.pose().scale(scale(), scale(), 1);
        g.pose().translate(-W / 2f, -H / 2f, 0);
        g.fillGradient(0, 0, W, H, 0xff0f2437, 0xff050e18);
        g.fill(0, 0, W, 2, MINT);
        g.fillGradient(0, 2, W, 29, 0xe6133047, 0x00050e18);
        g.fill(8, 29, W - 8, 30, 0x66587f97);
        text(g, title.getString(), 14, 10, 165, MINT, false);
        int seconds = (state.getInt("time") + 19) / 20;
        g.fill(W / 2 - 114, 7, W / 2 + 66, 23, 0xaa10273a);
        text(g, "R" + state.getInt("round") + "   /   " + seconds + "s", W / 2 - 112, 10, 176, seconds <= 5 ? RED : WHITE, true);
        g.fillGradient(W - 112, 6, W - 8, 24, 0xcc3b3a2e, 0xaa1f2b30);
        g.fill(W - 112, 6, W - 110, 24, GOLD);
        text(g, "$ " + state.getInt("cash"), W - 102, 10, 86, GOLD, true);
        for (var h : headings) header(g, tr("type." + h.kind.ordinal()), h.x, h.y, 128);
        header(g, tr("shop.armor", state.getInt("armor")), 8, 220, 200);
        header(g, tr("shop.skills"), 212, 220, 320);
        for (var c : cards) tile(g, c, c == hover, offer(c.id));
        g.fillGradient(8, 276, W - 8, 303, 0xff142d41, 0xff0a1826);
        g.fill(8, 276, W - 8, 278, 0x6665ffdc);
        text(g, hover == null ? tr("stock") : details(hover.id), 14, 281, W - 26, WHITE, true);
        text(g, hover == null ? tr("shop.rules") : offer(hover.id).prompt(), 14, 293, W - 26, MINT, true);
        String usage = tr("exchange");
        if (hover != null && hover.id >= SKILL) {
            Skill skill = skill(hover.id - SKILL);
            usage = tr("skill.cooldown", skill.cooldownTicks() / 20f);
            if (skill.prepareTicks() > 0) usage += "   /   " + tr("skill.equip", minecraft.options.keyUse.getTranslatedKeyMessage());
        }
        text(g, usage, 10, 309, W - 20, DIM, true);
        g.pose().popPose();
    }

    private String details(int id) {
        if (id >= SKILL) return Component.translatable(skill(id - SKILL).key + ".hint").getString();
        if (id >= ARMOR) return tr("shop.restore", ArmorTrade.price(id), state.getInt("oldArmor"));
        var gun = GUNS[id];
        var band = gun.at(0);
        return tr("stats", gun.price, gun.capacity, gun.rate, band.head(), band.body(), band.leg(), gun.pellets);
    }

    private void header(GuiGraphics g, String name, int x, int y, int w) {
        g.fillGradient(x, y + 1, x + w, y + 11, 0x333c6c84, 0x00000000);
        g.fill(x, y + 1, x + 2, y + 11, MINT);
        text(g, name, x + 6, y + 3, w - 10, MINT, false);
    }

    private void tile(GuiGraphics g, Card c, boolean hover, Offer offer) {
        int x = c.x, y = c.y, w = c.w, h = c.h;
        boolean refundable = offer.refundable > 0;
        int tint = refundable ? MINT : offer.shortfall() ? RED : offer.available() ? GOLD : DIM;
        int ink = offer.shortfall() ? DIM : WHITE;
        g.fillGradient(x, y, x + w, y + h, hover ? 0xff25485e : refundable ? 0xff16444b : 0xff172e42,
                hover ? 0xff142b3d : 0xff0d1d2c);
        g.fill(x + 1, y, x + w - 1, y + 1, hover ? GOLD : refundable ? MINT : 0x665b8197);
        if (refundable) g.fill(x + 1, y + 1, x + 3, y + h - 1, MINT);
        if (hover) g.renderOutline(x, y, w, h, GOLD);
        if (c.id < ARMOR) {
            var gun = GUNS[c.id];
            int mid = y + h / 2;
            g.pose().pushPose();
            g.pose().translate(x + 5, mid - 10, 0);
            g.pose().scale(1.25f, 1.25f, 1);
            g.renderItem(icons[c.id], 0, 0);
            g.pose().popPose();
            text(g, icons[c.id].getHoverName().getString(), x + 29, mid - 10, w - 33, ink, false);
            text(g, tr("shop.mag", gun.capacity, gun.rate), x + 29, mid + 2, 43, DIM, false);
            text(g, offer.label(), x + 74, mid + 2, w - 77, tint, true);
            if (offer.locked() != null) g.fill(x, y, x + 3, y + 3, tint);
        } else if (c.id < SKILL) {
            int points = 25 * (c.id - ARMOR + 1);
            BreachIcons.icon(g, Skill.FORTIFY, x + 15, y + 18, 20, tint);
            text(g, tr("shop.plate", points), x + 29, y + 8, w - 33, ink, false);
            text(g, offer.label(), x + 29, y + 21, w - 33, tint, false);
        } else {
            int i = c.id - SKILL, count = at("charges", i);
            Skill skill = skill(i);
            BreachIcons.icon(g, skill, x + 13, y + 15, 16, AGENTS[state.getInt("agent")].color);
            text(g, "[" + key(i) + "] " + Component.translatable(skill.key).getString(), x + 26, y + 5, w - 30, ink, false);
            text(g, offer.label(), x + 26, y + 17, w - 54, tint, false);
            text(g, count + "/" + skill.limit, x + w - 27, y + 17, 23, WHITE, true);
            int step = (w - 8) / skill.limit;
            for (int n = 0; n < skill.limit; n++) {
                int color = n >= count ? 0xff354d62 : n >= count - offer.refundable ? MINT : 0xffa2bdde;
                g.fill(x + 5 + n * step, y + 30, x + 3 + (n + 1) * step, y + 33, color);
            }
        }
    }

    // 标题、热键、物品名和提示均按各自的可用宽度排版；极长文本保留可读字号并省略。
    private void text(GuiGraphics g, String value, int x, int y, int width, int color, boolean centered) {
        int max = (int)(width / .78f);
        if (font.width(value) > max) value = font.plainSubstrByWidth(value, max - font.width("...")) + "...";
        int length = font.width(value);
        float fit = Math.min(1f, (float)width / Math.max(1, length));
        g.pose().pushPose();
        g.pose().translate(x + (centered ? (width - length * fit) / 2 : 0), y + (1 - fit) * 4, 0);
        g.pose().scale(fit, fit, 1);
        g.drawString(font, value, 0, 0, color, false);
        g.pose().popPose();
    }
}
