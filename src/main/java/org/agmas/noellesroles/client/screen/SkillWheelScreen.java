/*
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package org.agmas.noellesroles.client.screen;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import io.wifi.starrailexpress.api.RoleSkill;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.client.ui.UiText;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.agmas.noellesroles.client.ClientAbilityHandler;
import org.joml.Matrix4f;
import org.lwjgl.glfw.GLFW;

import java.util.List;

/**
 * 统一技能轮盘界面：
 * - {@link Mode#CAST}：长按技能键呼出，鼠标瞄准扇区并松开后直接释放该技能；
 * - {@link Mode#SELECT}：按住切换技能键呼出，鼠标瞄准扇区并松开后将该技能设为当前选中技能。
 */
public class SkillWheelScreen extends Screen {
    public enum Mode {
        CAST,
        SELECT
    }

    private static final float INNER_RADIUS = 38.0F;
    private static final float OUTER_RADIUS = 118.0F;
    private static final float DEADZONE_RADIUS = 30.0F;
    private static final float LABEL_RADIUS = 78.0F;
    private static final int ARC_STEPS = 48;

    private static final int BG_DIM = 0x5508090C;
    private static final int SLICE_BG = SRETheme.withAlpha(SRETheme.SURFACE_TOP, 0xD8);
    private static final int SLICE_HOVER_BG = SRETheme.withAlpha(SRETheme.GOLD, 0x4C);
    private static final int SLICE_SELECTED_BG = SRETheme.withAlpha(SRETheme.BRASS, 0x36);
    private static final int SLICE_BORDER = SRETheme.withAlpha(SRETheme.BORDER, 0xEE);
    private static final int SLICE_HOVER_BORDER = SRETheme.GOLD;
    private static final int HUB_BG = SRETheme.withAlpha(SRETheme.INK, 0xE6);

    private final Mode mode;
    private final KeyMapping triggerKey;
    private final SRERole role;
    private final List<RoleSkill.Definition> skills;
    private int hoveredIndex = -1;
    private boolean finalized = false;

    public SkillWheelScreen(Mode mode, KeyMapping triggerKey, SRERole role, List<RoleSkill.Definition> skills) {
        super(Component.translatable(mode == Mode.CAST
                ? "screen.sre.skill_wheel.cast"
                : "screen.sre.skill_wheel.select"));
        this.mode = mode;
        this.triggerKey = triggerKey;
        this.role = role;
        this.skills = skills;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void tick() {
        super.tick();
        if (finalized || minecraft == null || minecraft.player == null) {
            return;
        }
        if (!isKeyPhysicallyDown(minecraft, triggerKey)) {
            confirmAndClose();
        }
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            finalized = true;
            ClientAbilityHandler.onWheelClosed();
            onClose();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void removed() {
        super.removed();
        ClientAbilityHandler.onWheelClosed();
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (!finalized && minecraft != null && !isKeyPhysicallyDown(minecraft, triggerKey)) {
            confirmAndClose();
            return;
        }

        graphics.fill(0, 0, width, height, BG_DIM);

        int cx = width / 2;
        int cy = height / 2;
        updateHovered(mouseX - cx, mouseY - cy);

        if (skills.isEmpty()) {
            super.render(graphics, mouseX, mouseY, partialTick);
            return;
        }

        var player = minecraft != null ? minecraft.player : null;
        SREAbilityPlayerComponent ability = player != null ? SREAbilityPlayerComponent.KEY.get(player) : null;
        int currentSelected = -1;
        if (ability != null && mode == Mode.SELECT) {
            currentSelected = Mth.clamp(ability.getSelectedSkill(), 0, skills.size() - 1);
        } else if (ability != null && mode == Mode.CAST) {
            // 按技能 id 反查选中项：轮盘列表已过滤掉不可见技能，
            // 直接用索引会在有隐藏技能时错位。
            List<RoleSkill.Definition> selectable = RoleSkill.getSelectableDefinitions(role, player);
            if (!selectable.isEmpty()) {
                RoleSkill.Definition selDef = selectable.get(Mth.clamp(ability.getSelectedSkill(), 0, selectable.size() - 1));
                currentSelected = indexOfSkill(skills, selDef);
            }
        }

        int count = skills.size();
        float sectorAngle = Mth.TWO_PI / count;
        float startBase = -Mth.HALF_PI - sectorAngle * 0.5F;

        // 1. 绘制扇区背景
        for (int i = 0; i < count; i++) {
            float a0 = startBase + i * sectorAngle;
            float a1 = a0 + sectorAngle;
            boolean hovered = (i == hoveredIndex);
            boolean selected = (i == currentSelected);
            int fill = hovered ? SLICE_HOVER_BG : (selected ? SLICE_SELECTED_BG : SLICE_BG);
            drawRingSector(graphics, cx, cy, INNER_RADIUS, OUTER_RADIUS, a0, a1, fill);
        }

        // 2. 绘制外圈与内圈描边、扇区分隔线
        for (int i = 0; i < count; i++) {
            float a0 = startBase + i * sectorAngle;
            float a1 = a0 + sectorAngle;
            boolean hovered = (i == hoveredIndex);
            int borderColor = hovered ? SLICE_HOVER_BORDER : SLICE_BORDER;
            drawArcOutline(graphics, cx, cy, OUTER_RADIUS, a0, a1, hovered ? 2.0F : 1.0F, borderColor);
            drawArcOutline(graphics, cx, cy, INNER_RADIUS, a0, a1, 1.0F, borderColor);
            if (count > 1) {
                drawRadialLine(graphics, cx, cy, INNER_RADIUS, OUTER_RADIUS, a0, SLICE_BORDER);
            }
        }

        // 3. 中心圆盘
        drawDisc(graphics, cx, cy, INNER_RADIUS - 2.0F, HUB_BG);
        drawArcOutline(graphics, cx, cy, INNER_RADIUS - 2.0F, 0.0F, Mth.TWO_PI, 1.0F,
                hoveredIndex >= 0 ? SLICE_HOVER_BORDER : SLICE_BORDER);

        // 4. 每个扇区的技能名称与状态
        for (int i = 0; i < count; i++) {
            RoleSkill.Definition def = skills.get(i);
            float midAngle = (count == 1) ? -Mth.HALF_PI : (startBase + (i + 0.5F) * sectorAngle);
            int lx = cx + Math.round(Mth.cos(midAngle) * LABEL_RADIUS);
            int ly = cy + Math.round(Mth.sin(midAngle) * LABEL_RADIUS);

            boolean hovered = (i == hoveredIndex);
            Component name = UiText.of(def.nameKey());
            if (def.shifted()) {
                name = name.copy().append(Component.literal(" [Shift]")
                        .withStyle(s -> s.withColor(SRETheme.MUTED & SRETheme.RGB)));
            }

            SREAbilityPlayerComponent.SkillState state = ability != null ? ability.getSkillState(def.id()) : null;
            Component stateLine = buildStateText(state);
            int stateColor = getStateColor(state);
            int nameColor = hovered ? SRETheme.BRASS_BRIGHT : SRETheme.TEXT;

            int totalH = font.lineHeight * 2 + 2;
            UiText.drawCentered(graphics, font, name, lx, ly - totalH / 2, nameColor);
            UiText.drawCentered(graphics, font, stateLine, lx, ly - totalH / 2 + font.lineHeight + 2, stateColor);
        }

        // 5. 中心文字：当前模式 + 悬停技能提示
        Component modeLabel = this.title;
        UiText.drawCentered(graphics, font, modeLabel, cx, cy - font.lineHeight - 1, SRETheme.GOLD);
        if (hoveredIndex >= 0 && hoveredIndex < skills.size()) {
            RoleSkill.Definition hoveredDef = skills.get(hoveredIndex);
            UiText.drawCentered(graphics, font, UiText.of(hoveredDef.nameKey()), cx, cy + 2, SRETheme.TEXT);
        } else {
            UiText.drawCentered(graphics, font,
                    Component.translatable("screen.sre.skill_wheel.cancel"), cx, cy + 2, SRETheme.MUTED);
        }
    }

    private void updateHovered(double dx, double dy) {
        if (skills.isEmpty()) {
            hoveredIndex = -1;
            return;
        }
        double dist = Math.sqrt(dx * dx + dy * dy);
        if (dist < DEADZONE_RADIUS) {
            hoveredIndex = -1;
            return;
        }
        if (skills.size() == 1) {
            hoveredIndex = 0;
            return;
        }
        float sectorAngle = Mth.TWO_PI / skills.size();
        float startBase = -Mth.HALF_PI - sectorAngle * 0.5F;
        double angle = Math.atan2(dy, dx);
        double rel = angle - startBase;
        rel = ((rel % Mth.TWO_PI) + Mth.TWO_PI) % Mth.TWO_PI;
        hoveredIndex = Mth.clamp((int) (rel / sectorAngle), 0, skills.size() - 1);
    }

    private void confirmAndClose() {
        if (finalized) {
            return;
        }
        finalized = true;
        if (hoveredIndex >= 0 && hoveredIndex < skills.size() && minecraft != null) {
            RoleSkill.Definition chosen = skills.get(hoveredIndex);
            if (mode == Mode.CAST) {
                ClientAbilityHandler.castWheelSkill(minecraft, role, chosen);
            } else {
                ClientAbilityHandler.selectWheelSkill(minecraft, role, chosen, hoveredIndex);
            }
        }
        ClientAbilityHandler.onWheelClosed();
        onClose();
    }

    private Component buildStateText(SREAbilityPlayerComponent.SkillState state) {
        if (state == null) {
            return UiText.of("hud.sre.skill.ready");
        }
        if (state.cooldown > 0) {
            return UiText.of("hud.sre.skill.cooldown", String.format("%.1f", state.cooldown / 20.0F));
        }
        if (state.charges == 0) {
            return UiText.of("hud.sre.skill.empty");
        }
        if (state.maxCharges > 0) {
            return Component.literal("x" + Math.max(0, state.charges));
        }
        return UiText.of("hud.sre.skill.ready");
    }

    private int getStateColor(SREAbilityPlayerComponent.SkillState state) {
        if (state == null) {
            return SRETheme.GREEN;
        }
        if (state.cooldown > 0) {
            return SRETheme.BLUE;
        }
        if (state.charges == 0) {
            return SRETheme.MUTED;
        }
        return SRETheme.GREEN;
    }

    /** 按技能 id 在列表里查找下标，找不到时返回 -1。 */
    private static int indexOfSkill(List<RoleSkill.Definition> list, RoleSkill.Definition target) {
        if (target == null) {
            return -1;
        }
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).id().equals(target.id())) {
                return i;
            }
        }
        return -1;
    }

    public static boolean isKeyPhysicallyDown(Minecraft client, KeyMapping mapping) {
        if (client == null || client.getWindow() == null || mapping == null) {
            return false;
        }
        InputConstants.Key key = KeyBindingHelper.getBoundKeyOf(mapping);
        if (key == null || key.equals(InputConstants.UNKNOWN)) {
            return false;
        }
        long window = client.getWindow().getWindow();
        if (key.getType() == InputConstants.Type.MOUSE) {
            return GLFW.glfwGetMouseButton(window, key.getValue()) == GLFW.GLFW_PRESS;
        }
        if (key.getType() == InputConstants.Type.KEYSYM) {
            return InputConstants.isKeyDown(window, key.getValue());
        }
        return false;
    }

    private static void drawRingSector(GuiGraphics graphics, float cx, float cy,
            float rIn, float rOut, float a0, float a1, int color) {
        PoseStack pose = graphics.pose();
        pose.pushPose();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();

        Matrix4f mat = pose.last().pose();
        var buf = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLE_STRIP, DefaultVertexFormat.POSITION_COLOR);
        int steps = Math.max(8, Math.round(ARC_STEPS * ((a1 - a0) / Mth.TWO_PI)));
        for (int s = 0; s <= steps; s++) {
            float t = s / (float) steps;
            float a = Mth.lerp(t, a0, a1);
            float cos = Mth.cos(a);
            float sin = Mth.sin(a);
            buf.addVertex(mat, cx + cos * rIn, cy + sin * rIn, 0).setColor(color);
            buf.addVertex(mat, cx + cos * rOut, cy + sin * rOut, 0).setColor(color);
        }
        BufferUploader.drawWithShader(buf.buildOrThrow());

        RenderSystem.enableCull();
        RenderSystem.disableBlend();
        pose.popPose();
    }

    private static void drawDisc(GuiGraphics graphics, float cx, float cy, float radius, int color) {
        PoseStack pose = graphics.pose();
        pose.pushPose();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();

        Matrix4f mat = pose.last().pose();
        var buf = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLE_FAN, DefaultVertexFormat.POSITION_COLOR);
        buf.addVertex(mat, cx, cy, 0).setColor(color);
        for (int s = 0; s <= ARC_STEPS; s++) {
            float a = (s / (float) ARC_STEPS) * Mth.TWO_PI;
            buf.addVertex(mat, cx + Mth.cos(a) * radius, cy + Mth.sin(a) * radius, 0).setColor(color);
        }
        BufferUploader.drawWithShader(buf.buildOrThrow());

        RenderSystem.enableCull();
        RenderSystem.disableBlend();
        pose.popPose();
    }

    private static void drawArcOutline(GuiGraphics graphics, float cx, float cy,
            float radius, float a0, float a1, float thickness, int color) {
        drawRingSector(graphics, cx, cy, radius - thickness * 0.5F, radius + thickness * 0.5F, a0, a1, color);
    }

    private static void drawRadialLine(GuiGraphics graphics, float cx, float cy,
            float rIn, float rOut, float angle, int color) {
        PoseStack pose = graphics.pose();
        pose.pushPose();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();

        float cos = Mth.cos(angle);
        float sin = Mth.sin(angle);
        float nx = -sin * 0.6F;
        float ny = cos * 0.6F;

        Matrix4f mat = pose.last().pose();
        var buf = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLE_STRIP, DefaultVertexFormat.POSITION_COLOR);
        buf.addVertex(mat, cx + cos * rIn - nx, cy + sin * rIn - ny, 0).setColor(color);
        buf.addVertex(mat, cx + cos * rIn + nx, cy + sin * rIn + ny, 0).setColor(color);
        buf.addVertex(mat, cx + cos * rOut - nx, cy + sin * rOut - ny, 0).setColor(color);
        buf.addVertex(mat, cx + cos * rOut + nx, cy + sin * rOut + ny, 0).setColor(color);
        BufferUploader.drawWithShader(buf.buildOrThrow());

        RenderSystem.enableCull();
        RenderSystem.disableBlend();
        pose.popPose();
    }
}
