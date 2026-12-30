package io.wifi.starrailexpress.client.gui.screen;

import io.wifi.starrailexpress.client.InputHandler;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.hud.NianBeastHud;
import io.wifi.starrailexpress.client.hud.NianGuide;
import io.wifi.starrailexpress.game.modes.funny.nianshou.NianShouKit;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** 年兽没有可整理的背包。仍用本地绑定的背包键或 Esc 收起。 */
public final class NianGuideScreen extends Screen {
    private final Component[] keys = new Component[3];

    public NianGuideScreen() {
        super(Component.translatable("screen.sre.nianguide.beast"));
    }

    @Override
    protected void init() {
        keys[0] = skillKey("CLAW");
        keys[1] = skillKey("CHARGE");
        keys[2] = skillKey("ROAR");
    }

    private Component skillKey(String name) {
        var inventory = minecraft.player.getInventory();
        var item = NianShouKit.displayItem(name);
        var bindings = minecraft.options.keyHotbarSlots;
        for (int i = 0; i < bindings.length; i++) {
            if (inventory.getItem(i).is(item) && NianBeastHud.beastSkillSlot(inventory, i)) {
                return NianGuide.key(bindings[i]);
            }
        }
        return Component.translatable("hud.sre.nianshou.missing");
    }

    @Override
    public boolean isPauseScreen() { return false; }

    @Override
    public void tick() {
        if (!NianBeastHud.beastActive()) onClose();
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (!minecraft.options.keyInventory.matches(keyCode, scanCode)) return super.keyPressed(keyCode, scanCode, modifiers);
        onClose();
        return true;
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        if (!minecraft.options.keyInventory.matchesMouse(button)) return super.mouseClicked(x, y, button);
        onClose();
        return true;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        renderTransparentBackground(graphics);
        NianGuide.beast(graphics, font, keys, minecraft.options, SREClient.instinctKeybind,
                InputHandler.getOpenVotingScreenKeybind());
    }
}
