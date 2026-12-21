package org.agmas.noellesroles.vehicle.pump.client;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.vehicle.pump.FuelPump;
import org.agmas.noellesroles.vehicle.pump.PumpSettings;
import org.agmas.noellesroles.vehicle.pump.PumpSettings.Edit;
import org.jetbrains.annotations.Nullable;

final class PumpScreen extends Screen {
    private static final String KEY = "screen.noellesroles.fuel_pump.";
    private final Edit edit;
    private EditBox price, litres, radius;
    private Button save;
    private int left, top;

    PumpScreen(Edit edit) {
        super(Component.translatable(KEY + "title"));
        this.edit = edit;
    }

    @Override
    protected void init() {
        left = (width - 264) / 2;
        top = (height - 182) / 2;
        PumpSettings initial = edit.settings();
        price = field("price", 35, price == null ? Integer.toString(initial.price()) : price.getValue(), false);
        litres = field("litres", 67, litres == null ? PumpSettings.number(initial.litres()) : litres.getValue(), true);
        radius = field("radius", 99, radius == null ? PumpSettings.number(initial.radius()) : radius.getValue(), true);
        save = addRenderableWidget(Button.builder(Component.translatable(KEY + "save"), button -> submit())
                .bounds(left + 14, top + 150, 114, 20).build());
        addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, button -> onClose())
                .bounds(left + 136, top + 150, 114, 20).build());
        save.active = readSettings() != null;
        setInitialFocus(price);
    }

    private EditBox field(String key, int y, String value, boolean decimal) {
        EditBox box = new EditBox(font, left + 155, top + y, 94, 20, Component.translatable(KEY + key));
        box.setMaxLength(10);
        box.setFilter(text -> text.matches(decimal ? "[0-9]*(?:[.,][0-9]{0,2})?" : "[0-9]*"));
        box.setValue(value);
        box.setResponder(ignored -> save.active = readSettings() != null);
        return addRenderableWidget(box);
    }

    private @Nullable PumpSettings readSettings() {
        try {
            var input = new PumpSettings(Integer.parseInt(price.getValue()),
                    Float.parseFloat(litres.getValue().replace(',', '.')), Float.parseFloat(radius.getValue().replace(',', '.')));
            return input.valid() ? input : null;
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    private void submit() {
        PumpSettings settings = readSettings();
        if (settings == null) return;
        ClientPlayNetworking.send(new Edit(edit.pos(), edit.token(), settings));
        onClose();
    }

    @Override
    public void tick() {
        if (minecraft.player == null || !minecraft.player.isCreative() || minecraft.level == null
                || minecraft.player.distanceToSqr(Vec3.atCenterOf(edit.pos())) > 64
                || !minecraft.level.getBlockState(edit.pos()).is(FuelPump.BLOCK)) onClose();
    }

    @Override public boolean isPauseScreen() { return false; }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        g.fill(left - 1, top - 1, left + 265, top + 183, 0xFF515B62);
        g.fillGradient(left, top, left + 264, top + 182, 0xFF20282F, 0xFF111519);
        g.fillGradient(left, top, left + 264, top + 24, 0xFFDA3544, 0xFF9F1727);
        g.drawCenteredString(font, title, left + 132, top + 8, 0xFFFFFF);
        label(g, price, "0 – 999999");
        label(g, litres, "0.01 – 9999.99");
        label(g, radius, "1 – 32");
        g.drawCenteredString(font, Component.translatable(KEY + (save.active ? "hint" : "invalid")),
                left + 132, top + 130, save.active ? 0x94E3C2 : 0xFF8989);
    }

    private void label(GuiGraphics g, EditBox box, String range) {
        g.drawString(font, box.getMessage(), left + 15, box.getY(), 0xF2F3F5);
        g.drawString(font, range, left + 15, box.getY() + 12, 0x9EAFBD, false);
    }
}
