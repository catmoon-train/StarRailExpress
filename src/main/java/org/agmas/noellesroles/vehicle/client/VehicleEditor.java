package org.agmas.noellesroles.vehicle.client;

import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.agmas.noellesroles.vehicle.VehicleEntity;
import org.agmas.noellesroles.vehicle.VehicleNetwork;
import org.agmas.noellesroles.vehicle.VehiclePart;
import org.agmas.noellesroles.vehicle.MechWeapon;
import org.agmas.noellesroles.vehicle.VehicleSpec;
import org.agmas.noellesroles.vehicle.VehicleSpec.Setting;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;

import static org.agmas.noellesroles.vehicle.VehicleSpec.Setting.*;

final class VehicleEditor extends Screen {
    private static final String[] TABS = {"base", "handling", "supply", "protection", "blast", "shell_settings", "wheels", "doors", "mechanics", "lamps", "axles", "armor"};
    private static final Setting[][] PAGES = {{POLICE, SEATS, AUTO_START, AUTO_CLOSE}, {SPEED, REVERSE, ACCEL, BRAKE, TURN},
            {FUEL, TANK, INITIAL, CONSUMPTION}, {HEALTH, PARTS, CRASH, IMPACT}, {CRITICAL, DELAY, RADIUS, DAMAGE},
            {INFINITE_AMMO, SHELL_CENTER, SHELL_EDGE}};
    private static final VehiclePart[][] PARTS_PAGES = {VehiclePart.WHEELS, VehiclePart.DOORS,
            {VehiclePart.ENGINE, VehiclePart.RESERVOIR, VehiclePart.BRAKES, VehiclePart.STEERING, VehiclePart.GLASS},
            {VehiclePart.LAMP_L, VehiclePart.LAMP_R, VehiclePart.TAIL, VehiclePart.BAR},
            {VehiclePart.TYRE_ML, VehiclePart.TYRE_MR, VehiclePart.ROTOR, VehiclePart.TAIL_ROTOR},
            {VehiclePart.TRACK_L, VehiclePart.TRACK_R, VehiclePart.TURRET, VehiclePart.CANNON}};
    private record Field(Component name, int min, int max, EditBox input) {
        boolean valid() {
            if (input.getValue().isEmpty()) return false;
            double n = Double.parseDouble(input.getValue());
            return n >= min && n <= max;
        }
    }
    private final List<Field> fields = new ArrayList<>();
    private final int target;
    private VehicleSpec spec;
    private int left, top, w, split, tab, flags, copied;
    private float yaw = -50, pitch = 15, zoom = 1;
    private float fold, lastFold;
    private Button previous, next, give, copy, apply;

    VehicleEditor(int target, VehicleSpec spec) {
        super(text("editor"));
        this.target = target;
        this.spec = spec;
    }

    private static Component text(String key) { return Component.translatable("vehicle." + key); }
    private Button button(String key, int x, int y, int width, Button.OnPress click) {
        return addRenderableWidget(Button.builder(text(key), click).bounds(x, y, width, 18).build());
    }
    private void page(int page) {
        int direction = page < tab ? -1 : 1;
        tab = Math.floorMod(page, TABS.length);
        while (tab == 5 && !spec.model().mech() && spec.model() != org.agmas.noellesroles.vehicle.VehicleModel.TANK
                || tab >= PAGES.length && java.util.Arrays.stream(PARTS_PAGES[tab - PAGES.length]).noneMatch(spec.model()::supports)) {
            tab = Math.floorMod(tab + direction, TABS.length);
        }
        rebuildWidgets();
    }

    @Override protected void init() {
        fields.clear();
        w = Math.min(width - 8, 486);
        left = (width - w) / 2;
        top = (height - 228) / 2;
        split = left + w - Math.max(158, w * 43 / 100);
        int end = left + w;
        previous = button("previous", split + 6, top + 26, 20, b -> page(tab - 1));
        next = button("next", end - 26, top + 26, 20, b -> page(tab + 1));
        if (tab == 5 && spec.model().mech()) {
            mount(0, top + 52);
            mount(1, top + 114);
        } else if (tab < PAGES.length) {
            int y = top + 50;
            for (Setting setting : PAGES[tab]) {
                if (setting.max == 1) {
                    String label = setting == POLICE ? spec.model().id : spec.enabled(setting) ? "on" : "off";
                    button(label, end - 68, y, 61, b -> {
                        if (setting == POLICE) {
                            var models = org.agmas.noellesroles.vehicle.VehicleModel.values();
                            int index = Math.floorMod(spec.model().ordinal() + (hasShiftDown() ? -1 : 1), models.length);
                            spec = new VehicleSpec(models[index]);
                            flags = 0;
                            fold = lastFold = 0;
                            zoom = 1;
                        } else spec.set(setting, 1 - spec.get(setting));
                        page(tab);
                    });
                } else if (setting == SEATS && spec.carriages() > 0) {
                    number("carriages", 1, 6, spec.carriages(), y, spec::carriages);
                } else number(setting == TANK ? "capacity" : setting.key, spec.min(setting), spec.max(setting), spec.get(setting), y, v -> spec.set(setting, v));
                y += 25;
            }
            if (tab == 0) {
                EditBox step = new EditBox(font, end - 55, y, 47, 18, text("step_height"));
                step.setMaxLength(4);
                step.setFilter(s -> s.isEmpty() || s.matches("[0-9](?:[.][0-9]{0,2})?"));
                step.setValue(Double.toString(spec.stepHeight()));
                Field input = new Field(text("step_height"), 0, 3, step);
                fields.add(input);
                step.setResponder(s -> {
                    if (input.valid()) spec.stepHeight(Double.parseDouble(s));
                    validate();
                });
                addRenderableWidget(step);
            }
        } else {
            int y = top + 50;
            for (VehiclePart part : PARTS_PAGES[tab - PAGES.length]) {
                if (!spec.model().supports(part)) continue;
                number(part.key, 0, 5000, spec.limit(part), y, v -> spec.limit(part, v));
                y += 25;
            }
        }
        int half = (split - left - 16) / 2;
        if (spec.model().mech()) button("mech.transform", left + 5, top + 174, half, b -> flags ^= 1);
        else button("doors", left + 5, top + 174, half, b -> flags ^= 15).active = spec.model().doors() > 0;
        button("lights", left + 10 + half, top + 174, half, b -> flags ^= VehicleEntity.LIGHTS | VehicleEntity.BEACON);
        int column = (w - 22) / 4;
        button("reset", left + 5, top + 204, column, b -> { spec = new VehicleSpec(spec.model()); page(0); });
        give = button("give", left + 9 + column, top + 204, column, b -> submit(-1));
        copy = button("copy", left + 13 + column * 2, top + 204, column, b -> {
            minecraft.keyboardHandler.setClipboard(spec.command());
            copied = 36;
        });
        apply = button(target >= 0 ? "apply" : "done", left + 17 + column * 3, top + 204, column, b -> {
            if (target >= 0) submit(target);
            else onClose();
        });
        validate();
    }

    private void mount(int slot, int y) {
        MechWeapon weapon = spec.weapon(slot);
        var select = button("mech." + weapon.id, split + 44, y, left + w - split - 52, b -> {
            var choices = MechWeapon.values();
            spec.weapon(slot, choices[Math.floorMod(weapon.ordinal() + (hasShiftDown() ? -1 : 1), choices.length)]);
            page(tab);
        });
        select.setTooltip(net.minecraft.client.gui.components.Tooltip.create(text("mech.tip." + weapon.id)));
        number("mech.damage", 1, 1000, spec.weaponDamage(slot), y + 25, n -> spec.weaponDamage(slot, n));
    }

    private void submit(int id) {
        ClientPlayNetworking.send(new VehicleNetwork.Edit(id, spec.save()));
        onClose();
    }

    private void number(String key, int min, int max, int value, int y, IntConsumer store) {
        EditBox box = new EditBox(font, left + w - 55, y, 47, 18, text(key));
        box.setMaxLength(4);
        box.setFilter(s -> s.matches("[0-9]*"));
        box.setValue(Integer.toString(value));
        Field field = new Field(text(key), min, max, box);
        fields.add(field);
        box.setResponder(s -> {
            if (field.valid()) store.accept(Integer.parseInt(s));
            validate();
        });
        addRenderableWidget(box);
    }

    private void validate() {
        boolean valid = fields.stream().allMatch(Field::valid);
        for (var field : fields) field.input.setTextColor(field.valid() ? 0xe5f7ff : 0xff7070);
        previous.active = next.active = valid;
        give.active = copy.active = valid && spec.get(INITIAL) <= spec.get(TANK) && spec.get(SHELL_EDGE) <= spec.get(SHELL_CENTER);
        apply.active = target < 0 || give.active;
    }

    @Override public void tick() {
        if (copied > 0) copied--;
        lastFold = fold;
        fold = Mth.approach(fold, (flags & 1) == 0 ? 0 : 1, 1f / 32);
    }
    @Override public boolean isPauseScreen() { return false; }
    private boolean preview(double x, double y) { return x > left && x < split && y > top + 23 && y < top + 172; }
    @Override public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        if (preview(x, y) && button == 0) {
            yaw += (float) dx;
            pitch = Mth.clamp(pitch + (float) dy, -10, 78);
            return true;
        }
        return super.mouseDragged(x, y, button, dx, dy);
    }
    @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (!preview(x, y)) return super.mouseScrolled(x, y, horizontal, vertical);
        zoom = Mth.clamp(zoom + (float) vertical * .12f, .6f, 2.4f);
        return true;
    }

    @Override public void renderBackground(GuiGraphics g, int mx, int my, float delta) {
        super.renderBackground(g, mx, my, delta);
        int end = left + w;
        g.fill(left - 1, top - 1, end + 1, top + 229, 0xff65849b);
        g.fill(left, top, end, top + 228, 0xff111e2b);
        g.fillGradient(left, top + 22, split, top + 199, 0xff24394c, 0xff101720);
        g.fill(left, top, left + 3, top + 21, 0xff55e4ce);
        g.drawString(font, title, left + 9, top + 7, 0xffffff);
        g.drawString(font, "SRE   /   " + (tab + 1) + "  :  " + TABS.length, end - 81, top + 7, 0x85c7dc);
        boolean weapons = tab == 5 && spec.model().mech();
        g.drawCenteredString(font, text(weapons ? "mech.loadout" : TABS[tab]), (split + end) / 2, top + 32, 0x75e5d5);
        if (weapons) {
            g.drawString(font, text("mech.left"), split + 8, top + 57, 0x81e9ff);
            g.drawString(font, text("mech.right"), split + 8, top + 119, 0xffbc79);
        } else if (tab < PAGES.length) {
            int y = top + 55;
            for (Setting key : PAGES[tab]) {
                if (key.max == 1) g.drawString(font, text(key.key), split + 8, y, 0xe2eaf3);
                y += 25;
            }
        }
        for (var f : fields) {
            int y = f.input.getY();
            g.drawString(font, f.name, split + 8, y, 0xe2eaf3);
            g.drawString(font, f.min + " – " + f.max, split + 8, y + 10, 0x7c9caf, false);
        }
        String hint = !previous.active ? "invalid" : spec.get(SHELL_EDGE) > spec.get(SHELL_CENTER) ? "shell_error"
                : !give.active ? "tank_error" : tab >= PAGES.length ? "zero" : tab == 0 ? "preset_hint" : "drag";
        g.drawCenteredString(font, text(hint), (split + end) / 2, top + 181, give.active ? 0x94b2c9 : 0xff8181);
        int mid = (left + split) / 2;
        g.drawCenteredString(font, text(spec.model().id), mid, top + 32, 0xc3f7ff);
        g.enableScissor(left + 2, top + 44, split - 2, top + 155);
        g.flush();
        var pose = g.pose();
        pose.pushPose();
        pose.translate(mid, top + 100, 170);
        float size = spec.model().flying() ? 10.7f : spec.model() == org.agmas.noellesroles.vehicle.VehicleModel.TANK ? 10.4f : (float) Math.hypot(spec.model().length, spec.model().width + 1);
        float scale = Math.min((split - left - 6) / size, 103f / ((float) spec.model().height + .21f * size)) * zoom;
        pose.scale(scale, -scale, scale);
        pose.mulPose(Axis.XP.rotationDegrees(pitch));
        pose.mulPose(Axis.YP.rotationDegrees(yaw));
        float preview = spec.model().mech() ? Mth.lerp(delta, lastFold, fold) : 0;
        pose.translate(0, -spec.model().height * .49 + preview * 1.8, 0);
        CarModel.render(spec, null, flags, minecraft.player.tickCount, delta, pose, g.bufferSource(), LightTexture.FULL_BRIGHT, preview);
        g.flush();
        pose.popPose();
        g.disableScissor();
        g.drawCenteredString(font, copied > 0 ? text("copied") : Component.literal(spec.get(SPEED) + " km/h  ·  " + spec.get(HEALTH) + " HP"), mid, top + 158, 0x8ae2d8);
    }
}
