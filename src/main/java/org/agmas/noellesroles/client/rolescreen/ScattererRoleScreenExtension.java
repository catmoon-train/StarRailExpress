package org.agmas.noellesroles.client.rolescreen;

import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.gui.screen.ingame.LimitedInventoryScreen;
import io.wifi.starrailexpress.client.gui.screen.ingame.RoleInventoryScreenExtension;
import io.wifi.starrailexpress.client.gui.widget.SreButton;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.packet.ScattererFormC2SPayload;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role_data.killer.ScattererRoleData;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** 散相客的背包外形选择器，只列出服务端已同步的击杀对象。 */
public final class ScattererRoleScreenExtension implements RoleInventoryScreenExtension {
    private static final String KEY = "screen.noellesroles.scatterer.form.";
    private static final String[] FORMS = {"self", "bat", "pig", "corpse"};
    private static final Component NO_TARGET = Component.translatable(KEY + "no_target");
    private static final int WIDTH = 176;
    private static final int HEIGHT = 18;
    private static final int GAP = 2;

    private final List<Button> widgets = new ArrayList<>();
    private Map<UUID, String> unlocked = Map.of();
    private List<UUID> targets = List.of();
    private int selected;
    private Button previousTarget;
    private Button targetButton;
    private Button nextTarget;

    @Override
    public void onInventoryScreenInitTail(LimitedInventoryScreen screen) {
        widgets.clear();
        int x = (screen.width - WIDTH) / 2;
        int y = screen.height / 2 + 22;
        int cell = (WIDTH + GAP) / FORMS.length;
        for (int i = 0; i < FORMS.length; i++) {
            int form = i;
            int buttonX = x + i * cell;
            int buttonWidth = i + 1 == FORMS.length ? x + WIDTH - buttonX : cell - GAP;
            addButton(screen, Component.translatable(KEY + FORMS[i]), buttonX, y, buttonWidth,
                    button -> sendForm(form, null));
        }

        int targetY = y + HEIGHT + GAP;
        int arrowWidth = 18;
        previousTarget = addButton(screen, Component.literal("<"), x, targetY, arrowWidth, button -> stepTarget(-1));
        targetButton = addButton(screen, NO_TARGET, x + arrowWidth + GAP, targetY, WIDTH - 2 * (arrowWidth + GAP),
                button -> {
                    if (!targets.isEmpty()) sendForm(4, targets.get(selected));
                });
        nextTarget = addButton(screen, Component.literal(">"), x + WIDTH - arrowWidth, targetY, arrowWidth,
                button -> stepTarget(1));
        updateTargetLabel();
    }

    @Override
    public void onInventoryScreenRender(LimitedInventoryScreen screen, GuiGraphics graphics, int mouseX, int mouseY,
            float delta) {
        var game = SREClient.gameComponent;
        ScattererRoleData data = game != null && game.isRunning() && game.isRole(screen.player, ModRoles.SCATTERER)
                && SREClient.isPlayerAliveAndInSurvival() ? RoleData.getNullable(ScattererRoleData.class, screen.player) : null;
        boolean visible = data != null && !screen.isMenuOpen;
        boolean enabled = visible && data.canChooseForm();
        if (visible && !data.getUnlocked().equals(unlocked)) {
            UUID prior = targets.isEmpty() ? null : targets.get(selected);
            unlocked = Map.copyOf(data.getUnlocked());
            targets = unlocked.keySet().stream()
                    .sorted((a, b) -> {
                        int name = unlocked.get(a).compareToIgnoreCase(unlocked.get(b));
                        return name != 0 ? name : a.compareTo(b);
                    }).toList();
            selected = prior == null ? 0 : Math.max(0, targets.indexOf(prior));
            updateTargetLabel();
        }
        for (int i = 0; i < widgets.size(); i++) {
            Button widget = widgets.get(i);
            widget.visible = visible;
            widget.active = enabled;
            if (i < FORMS.length) {
                Component name = Component.translatable(KEY + FORMS[i]);
                widget.setMessage(visible && data.displayedForm() == i ? name.copy().withStyle(net.minecraft.ChatFormatting.AQUA) : name);
            }
        }
        if (targetButton != null) {
            targetButton.active = enabled && !targets.isEmpty();
            previousTarget.active = nextTarget.active = enabled && targets.size() > 1;
            if (!targets.isEmpty() && visible && data.displayedForm() == 4
                    && java.util.Objects.equals(targets.get(selected), data.displayedFace())) {
                targetButton.setMessage(Component.translatable(KEY + "player",
                        unlocked.get(targets.get(selected)), selected + 1, targets.size())
                        .withStyle(net.minecraft.ChatFormatting.AQUA));
            } else {
                updateTargetLabel();
            }
        }
    }

    private Button addButton(LimitedInventoryScreen screen, Component label, int x, int y, int width, Button.OnPress press) {
        var button = SreButton.create(label, press).bounds(x, y, width, HEIGHT).build();
        widgets.add(screen.addRoleWidget(button));
        return button;
    }

    private void stepTarget(int direction) {
        if (targets.isEmpty()) return;
        selected = Math.floorMod(selected + direction, targets.size());
        updateTargetLabel();
    }

    private void updateTargetLabel() {
        targetButton.setMessage(targets.isEmpty() ? NO_TARGET
                : Component.translatable(KEY + "player", unlocked.get(targets.get(selected)), selected + 1, targets.size()));
    }

    private static void sendForm(int form, UUID target) {
        if (ClientPlayNetworking.canSend(ScattererFormC2SPayload.ID)) {
            ClientPlayNetworking.send(new ScattererFormC2SPayload(form, target));
        }
    }
}
