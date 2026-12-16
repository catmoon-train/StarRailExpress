package org.agmas.noellesroles.game.modes.breach.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.game.modes.biohazard.content.BiohazardItems;
import org.agmas.noellesroles.game.modes.breach.Arsenal;
import org.agmas.noellesroles.game.modes.breach.BreachNet.Action;
import org.agmas.noellesroles.game.modes.breach.BreachNet.Agent;
import static org.agmas.noellesroles.game.modes.breach.client.BreachClient.*;

final class BuyScreen extends Screen {
    private static final int W = 490, H = 248, MINT = 0xff76ffe0, GOLD = 0xffffcb76;
    private final ItemStack[] icons = new ItemStack[20];
    BuyScreen() {
        super(Component.translatable("breach.shop"));
        for (var gun : Arsenal.values()) icons[gun.ordinal()] = new ItemStack(BiohazardItems.itemForGun(gun.model()));
    }
    @Override public boolean isPauseScreen() { return false; }
    private float scale() { return Math.min(1.5f, Math.min((width - 8f) / W, (height - 8f) / H)); }
    private int pick(double mx, double my) {
        double x = (mx - width / 2f) / scale() + W / 2f - 7;
        double y = (my - height / 2f) / scale() + H / 2f - 28;
        if (x < 0 || x >= 476 || y < 0) return -1;
        if (y < 140) return (int)(x / 119) * 5 + (int)(y / 28);
        if (y < 162) return 20 + (int)(x / 238);
        if (y < 186 && x < 474) return 22 + (int)(x / 158);
        return -1;
    }
    @Override public boolean mouseClicked(double x, double y, int button) {
        int id = pick(x, y);
        if (button == 1 && (id == 20 || id == 21)) {
            send(Action.SELL_ARMOR, id);
            return true;
        }
        if (id < 0 || button != 0) return false;
        if (id >= 22) send(Action.BUY_SKILL, id - 22);
        else send(Action.BUY, id);
        return true;
    }
    @Override public void render(GuiGraphics g, int mx, int my, float partial) {
        if (!active()) return;
        g.fill(0, 0, width, height, 0xa7050d19);
        int hover = pick(mx, my), cash = state.getInt("cash"), agent = state.getInt("agent");
        g.pose().pushPose();
        g.pose().translate(width / 2f, height / 2f, 0);
        g.pose().scale(scale(), scale(), 1);
        g.pose().translate(-W / 2f, -H / 2f, 0);
        g.fillGradient(0, 0, W, H, 0xff142739, 0xff08141f);
        g.fill(0, 0, W, 2, MINT);
        g.drawString(font, title, 10, 10, MINT);
        g.drawCenteredString(font, "R" + state.getInt("round") + "   /   " + ((state.getInt("time") + 19) / 20) + "s", W/2, 10, -1);
        g.drawString(font, "$ " + cash, W - 85, 10, GOLD);
        int[] paid = state.getIntArray("paid");
        for (var gun : Arsenal.values()) {
            int i = gun.ordinal(), x = 7 + i / 5 * 119, y = 28 + i % 5 * 28;
            boolean owned = state.getInt(gun.slot() == 0 ? "primary" : "secondary") == i;
            int price = gun.price - paid[gun.slot()];
            int tint = owned ? MINT : price <= cash ? -1 : 0xff81909d;
            tile(g, x, y, 117, 26, hover == i, owned);
            g.renderItem(icons[i], x+3, y+5);
            g.drawString(font, icons[i].getHoverName(), x+23, y+3, tint);
            g.drawString(font, Component.translatable("breach.type." + gun.kind.ordinal()), x+23, y+15, 0xff95acbf);
            String amount = owned ? "OK" : "$" + price;
            g.drawString(font, amount, x+113-font.width(amount), y+15, tint);
        }
        for (int i = 0; i < 2; i++) {
            int x = 7 + 238*i;
            int cost = org.agmas.noellesroles.game.modes.breach.ArmorTrade.price(20+i);
            int price = cost - state.getInt("armorPaid");
            boolean owned = price == 0, blocked = state.getInt("oldArmor") >= 25*(i+1);
            tile(g, x, 168, 236, 20, hover == 20+i, owned);
            Component label = owned ? Component.translatable("breach.sell", 25*(i+1), cost)
                    : Component.translatable("breach.armor", 25*(i+1), price < 0 ? "+"+(-price) : price);
            g.drawCenteredString(font, label, x+118, 174, owned ? MINT : blocked || cash < price ? 0xff81909d : GOLD);
        }
        var kit = Agent.values()[agent].skills;
        int[] charges = state.getIntArray("charges");
        for (int i = 0; i < kit.size(); i++) {
            var skill = kit.get(i);
            int x = 7 + i * 158;
            boolean full = charges[i] >= skill.limit;
            int unitPrice = skill.smoke() ? org.agmas.noellesroles.game.modes.breach.SkillStock.EXTRA_SMOKE_COST : skill.cost;
            int tint = full ? MINT : cash >= unitPrice ? -1 : 0xff91a1af;
            tile(g, x, 190, 156, 24, hover == i+22, full);
            String name = "[" + key(i) + "] " + Component.translatable(skill.key).getString();
            String cost = skill.smoke() ? (full ? "MAX" : "+1 $" + unitPrice)
                    : i == 0 ? Component.translatable("breach.free").getString() : "$" + skill.cost;
            BreachIcons.icon(g,skill,x+10,197,11,tint);
            g.drawString(font, font.plainSubstrByWidth(name, 131-font.width(cost)), x+19, 193, tint);
            g.drawString(font, cost, x+150-font.width(cost), 193, tint);
            for (int n = 0; n < skill.limit; n++) {
                int step = 112 / skill.limit;
                g.fill(x+6+n*step,207,x+4+(n+1)*step,210,n<charges[i]?MINT:0xff445970);
            }
            g.drawString(font, charges[i]+"/"+skill.limit, x+126, 204, tint);
        }
        Component hint = hover >= 22 ? Component.translatable(kit.get(hover-22).key + ".hint")
                : Component.translatable("breach.stock");
        if (hover >= 0 && hover < 20) {
            var gun = Arsenal.values()[hover];
            var band = gun.at(0);
            hint = Component.translatable("breach.stats", gun.price, gun.capacity, gun.rate, band.head(), band.body(), band.leg(), gun.pellets);
        }
        float fit = Math.min(1f, (W-16f)/Math.max(1,font.width(hint)));
        g.pose().pushPose();
        g.pose().translate(W/2f,219,0);
        g.pose().scale(fit,fit,1);
        g.drawCenteredString(font, hint, 0, 0, MINT);
        g.pose().popPose();
        g.drawCenteredString(font, Component.translatable("breach.exchange"), W/2, 233, 0xffa4bdd0);
        g.pose().popPose();
    }
    private void tile(GuiGraphics g, int x, int y, int w, int h, boolean hover, boolean owned) {
        g.fill(x,y,x+w,y+h,hover ? 0xff30566a : owned ? 0xff185055 : 0xff1e3344);
        if (hover || owned) g.fill(x,y,x+2,y+h,hover ? GOLD : MINT);
    }
}
