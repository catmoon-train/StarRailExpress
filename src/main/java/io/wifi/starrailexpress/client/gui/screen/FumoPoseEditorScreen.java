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

package io.wifi.starrailexpress.client.gui.screen;

import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.plush.ClientPlushPoseCache;
import io.wifi.starrailexpress.client.plush.ClientPlushPoseStorage;
import io.wifi.starrailexpress.client.plush.PlushPoseClientApi;
import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.plush.PlushMountSlot;
import io.wifi.starrailexpress.plush.PlushPoseConfig;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleFunction;

/**
 * Fumo 姿势与佩戴位置编辑器界面。
 * <p>
 * 在背包中右键 Fumo 物品进入：
 * <ul>
 *   <li>左侧：实时 3D 玩家预览（左键拖动 360° 旋转、滚轮缩放）；</li>
 *   <li>右侧：选择佩戴位置（手上 / 头上 / 左肩 / 右肩），切换「位置与缩放」「四肢姿势」「预设姿势」页签实时调校；</li>
 *   <li>保存后持久化到客户端本地配置并同步至服务端，其他玩家与变形者都能同步看到。</li>
 * </ul>
 */
@Environment(EnvType.CLIENT)
public class FumoPoseEditorScreen extends Screen {

    private enum EditorTab {
        TRANSFORM("gui.sre.fumo_pose.tab.transform"),
        LIMBS("gui.sre.fumo_pose.tab.limbs"),
        PRESETS("gui.sre.fumo_pose.tab.presets");

        private final String key;

        EditorTab(String key) {
            this.key = key;
        }
    }

    private final @Nullable Screen parent;
    private final ItemStack previewStack;

    private PlushPoseConfig draft;
    private EditorTab activeTab = EditorTab.TRANSFORM;

    // 3D 预览相机状态
    private float previewYaw = 28.0F;
    private float previewPitch = -8.0F;
    private float previewZoom = 1.0F;
    private boolean draggingPreview = false;

    // 面板布局缓存
    private int panelX;
    private int panelY;
    private int panelW;
    private int panelH;
    private int previewX;
    private int previewY;
    private int previewW;
    private int previewH;
    private int ctrlX;
    private int ctrlY;
    private int ctrlW;
    private int ctrlH;
    private int contentTop;
    private int contentBottom;

    private final List<AbstractWidget> tabWidgets = new ArrayList<>();

    public FumoPoseEditorScreen(@Nullable Screen parent, ItemStack plushStack) {
        super(Component.translatable("gui.sre.fumo_pose.title"));
        this.parent = parent;
        this.previewStack = plushStack == null ? ItemStack.EMPTY : plushStack.copyWithCount(1);
        this.draft = ClientPlushPoseStorage.getActivePose().sanitize();
    }

    @Override
    protected void init() {
        this.panelW = Math.min(this.width - 20, 560);
        this.panelH = Math.min(this.height - 20, 320);
        this.panelX = (this.width - this.panelW) / 2;
        this.panelY = (this.height - this.panelH) / 2;

        int headerH = 28;
        int footerH = 30;
        int pad = 10;
        int gap = 10;

        this.previewX = this.panelX + pad;
        this.previewY = this.panelY + headerH + 4;
        this.previewW = Math.max(130, (int) ((this.panelW - pad * 2 - gap) * 0.42F));
        this.previewH = this.panelH - headerH - footerH - 8;

        this.ctrlX = this.previewX + this.previewW + gap;
        this.ctrlY = this.previewY;
        this.ctrlW = this.panelX + this.panelW - pad - this.ctrlX;
        this.ctrlH = this.previewH;

        // 预览区右上角：重置视角小按钮
        addRenderableWidget(new BrassButton(
                this.previewX + this.previewW - 56, this.previewY + 5, 51, 16,
                Component.translatable("gui.sre.fumo_pose.reset_view"), false,
                b -> {
                    this.previewYaw = 28.0F;
                    this.previewPitch = -8.0F;
                    this.previewZoom = 1.0F;
                }));

        // 右侧第 1 行：4 个佩戴位置按钮（手上 / 头上 / 左肩 / 右肩）
        int slotY = this.ctrlY + 14;
        PlushMountSlot[] slots = PlushMountSlot.values();
        int slotGap = 4;
        int slotBtnW = (this.ctrlW - slotGap * (slots.length - 1)) / slots.length;
        for (int i = 0; i < slots.length; i++) {
            PlushMountSlot slot = slots[i];
            int bx = this.ctrlX + i * (slotBtnW + slotGap);
            int bw = (i == slots.length - 1) ? (this.ctrlX + this.ctrlW - bx) : slotBtnW;
            addRenderableWidget(new BrassButton(
                    bx, slotY, bw, 18,
                    Component.translatable(slot.translationKey()),
                    this.draft.slot() == slot,
                    b -> {
                        if (this.draft.slot() != slot) {
                            this.draft = this.draft.withSlot(slot);
                            rebuildWidgets();
                        }
                    }));
        }

        // 右侧第 2 行：3 个编辑页签
        int tabY = slotY + 24;
        EditorTab[] tabs = EditorTab.values();
        int tabGap = 4;
        int tabBtnW = (this.ctrlW - tabGap * (tabs.length - 1)) / tabs.length;
        for (int i = 0; i < tabs.length; i++) {
            EditorTab tab = tabs[i];
            int bx = this.ctrlX + i * (tabBtnW + tabGap);
            int bw = (i == tabs.length - 1) ? (this.ctrlX + this.ctrlW - bx) : tabBtnW;
            addRenderableWidget(new BrassButton(
                    bx, tabY, bw, 18,
                    Component.translatable(tab.key),
                    this.activeTab == tab,
                    b -> {
                        if (this.activeTab != tab) {
                            this.activeTab = tab;
                            rebuildWidgets();
                        }
                    }));
        }

        this.contentTop = tabY + 24;
        this.contentBottom = this.ctrlY + this.ctrlH;
        buildTabContent();

        // 底部按钮栏
        int footerY = this.panelY + this.panelH - footerH + 5;
        int btnH = 20;
        addRenderableWidget(new BrassButton(
                this.panelX + pad, footerY, 78, btnH,
                Component.translatable("gui.sre.fumo_pose.reset_pose"), false,
                b -> {
                    this.draft = PlushPoseConfig.defaultForSlot(this.draft.slot());
                    rebuildWidgets();
                }));

        int saveW = 92;
        int cancelW = 66;
        addRenderableWidget(new BrassButton(
                this.panelX + this.panelW - pad - saveW, footerY, saveW, btnH,
                Component.translatable("gui.sre.fumo_pose.save"), true,
                b -> saveAndClose()));
        addRenderableWidget(new BrassButton(
                this.panelX + this.panelW - pad - saveW - 6 - cancelW, footerY, cancelW, btnH,
                Component.translatable("gui.sre.fumo_pose.cancel"), false,
                b -> onClose()));
    }

    private void buildTabContent() {
        this.tabWidgets.clear();
        int x = this.ctrlX;
        int y = this.contentTop;
        int w = this.ctrlW;
        int availH = Math.max(60, this.contentBottom - this.contentTop);

        switch (this.activeTab) {
            case TRANSFORM -> buildTransformSliders(x, y, w, availH);
            case LIMBS -> buildLimbSliders(x, y, w, availH);
            case PRESETS -> buildPresetButtons(x, y, w);
        }
    }

    private void buildTransformSliders(int x, int y, int w, int availH) {
        int rows = 7;
        int gap = 4;
        int rowH = Math.min(20, Math.max(15, (availH - gap * (rows - 1)) / rows));
        int curY = y;

        addPoseSlider(x, curY, w, rowH, "gui.sre.fumo_pose.offset_x",
                PlushPoseConfig.MIN_OFFSET, PlushPoseConfig.MAX_OFFSET, 0.0F, this.draft.offsetX(),
                v -> String.format(Locale.ROOT, "%+.2f", v),
                v -> this.draft = new PlushPoseConfig(
                        draft.slot(), (float) v, draft.offsetY(), draft.offsetZ(),
                        draft.rotX(), draft.rotY(), draft.rotZ(), draft.scale(),
                        draft.headPitch(), draft.headYaw(), draft.headRoll(),
                        draft.leftArmRaise(), draft.leftArmForward(),
                        draft.rightArmRaise(), draft.rightArmForward(),
                        draft.leftLegLift(), draft.leftLegSplay(),
                        draft.rightLegLift(), draft.rightLegSplay()).sanitize());
        curY += rowH + gap;

        addPoseSlider(x, curY, w, rowH, "gui.sre.fumo_pose.offset_y",
                PlushPoseConfig.MIN_OFFSET, PlushPoseConfig.MAX_OFFSET, 0.0F, this.draft.offsetY(),
                v -> String.format(Locale.ROOT, "%+.2f", v),
                v -> this.draft = new PlushPoseConfig(
                        draft.slot(), draft.offsetX(), (float) v, draft.offsetZ(),
                        draft.rotX(), draft.rotY(), draft.rotZ(), draft.scale(),
                        draft.headPitch(), draft.headYaw(), draft.headRoll(),
                        draft.leftArmRaise(), draft.leftArmForward(),
                        draft.rightArmRaise(), draft.rightArmForward(),
                        draft.leftLegLift(), draft.leftLegSplay(),
                        draft.rightLegLift(), draft.rightLegSplay()).sanitize());
        curY += rowH + gap;

        addPoseSlider(x, curY, w, rowH, "gui.sre.fumo_pose.offset_z",
                PlushPoseConfig.MIN_OFFSET, PlushPoseConfig.MAX_OFFSET, 0.0F, this.draft.offsetZ(),
                v -> String.format(Locale.ROOT, "%+.2f", v),
                v -> this.draft = new PlushPoseConfig(
                        draft.slot(), draft.offsetX(), draft.offsetY(), (float) v,
                        draft.rotX(), draft.rotY(), draft.rotZ(), draft.scale(),
                        draft.headPitch(), draft.headYaw(), draft.headRoll(),
                        draft.leftArmRaise(), draft.leftArmForward(),
                        draft.rightArmRaise(), draft.rightArmForward(),
                        draft.leftLegLift(), draft.leftLegSplay(),
                        draft.rightLegLift(), draft.rightLegSplay()).sanitize());
        curY += rowH + gap;

        addPoseSlider(x, curY, w, rowH, "gui.sre.fumo_pose.rot_x",
                PlushPoseConfig.MIN_ROT, PlushPoseConfig.MAX_ROT, 0.0F, this.draft.rotX(),
                v -> String.format(Locale.ROOT, "%+.0f°", v),
                v -> this.draft = new PlushPoseConfig(
                        draft.slot(), draft.offsetX(), draft.offsetY(), draft.offsetZ(),
                        (float) v, draft.rotY(), draft.rotZ(), draft.scale(),
                        draft.headPitch(), draft.headYaw(), draft.headRoll(),
                        draft.leftArmRaise(), draft.leftArmForward(),
                        draft.rightArmRaise(), draft.rightArmForward(),
                        draft.leftLegLift(), draft.leftLegSplay(),
                        draft.rightLegLift(), draft.rightLegSplay()).sanitize());
        curY += rowH + gap;

        addPoseSlider(x, curY, w, rowH, "gui.sre.fumo_pose.rot_y",
                PlushPoseConfig.MIN_ROT, PlushPoseConfig.MAX_ROT, 0.0F, this.draft.rotY(),
                v -> String.format(Locale.ROOT, "%+.0f°", v),
                v -> this.draft = new PlushPoseConfig(
                        draft.slot(), draft.offsetX(), draft.offsetY(), draft.offsetZ(),
                        draft.rotX(), (float) v, draft.rotZ(), draft.scale(),
                        draft.headPitch(), draft.headYaw(), draft.headRoll(),
                        draft.leftArmRaise(), draft.leftArmForward(),
                        draft.rightArmRaise(), draft.rightArmForward(),
                        draft.leftLegLift(), draft.leftLegSplay(),
                        draft.rightLegLift(), draft.rightLegSplay()).sanitize());
        curY += rowH + gap;

        addPoseSlider(x, curY, w, rowH, "gui.sre.fumo_pose.rot_z",
                PlushPoseConfig.MIN_ROT, PlushPoseConfig.MAX_ROT, 0.0F, this.draft.rotZ(),
                v -> String.format(Locale.ROOT, "%+.0f°", v),
                v -> this.draft = new PlushPoseConfig(
                        draft.slot(), draft.offsetX(), draft.offsetY(), draft.offsetZ(),
                        draft.rotX(), draft.rotY(), (float) v, draft.scale(),
                        draft.headPitch(), draft.headYaw(), draft.headRoll(),
                        draft.leftArmRaise(), draft.leftArmForward(),
                        draft.rightArmRaise(), draft.rightArmForward(),
                        draft.leftLegLift(), draft.leftLegSplay(),
                        draft.rightLegLift(), draft.rightLegSplay()).sanitize());
        curY += rowH + gap;

        addPoseSlider(x, curY, w, rowH, "gui.sre.fumo_pose.scale",
                PlushPoseConfig.MIN_SCALE, PlushPoseConfig.MAX_SCALE, 1.0F, this.draft.scale(),
                v -> String.format(Locale.ROOT, "%.2fx", v),
                v -> this.draft = new PlushPoseConfig(
                        draft.slot(), draft.offsetX(), draft.offsetY(), draft.offsetZ(),
                        draft.rotX(), draft.rotY(), draft.rotZ(), (float) v,
                        draft.headPitch(), draft.headYaw(), draft.headRoll(),
                        draft.leftArmRaise(), draft.leftArmForward(),
                        draft.rightArmRaise(), draft.rightArmForward(),
                        draft.leftLegLift(), draft.leftLegSplay(),
                        draft.rightLegLift(), draft.rightLegSplay()).sanitize());
    }

    private void buildLimbSliders(int x, int y, int w, int availH) {
        // 两列排布 11 个关节滑块（共 6 行），在任意窗口尺寸下都清晰易点
        int colGap = 6;
        int colW = (w - colGap) / 2;
        int col2X = x + colW + colGap;
        int col2W = x + w - col2X;
        int rows = 6;
        int rowGap = 4;
        int rowH = Math.min(20, Math.max(15, (availH - rowGap * (rows - 1)) / rows));
        DoubleFunction<String> degFmt = v -> String.format(Locale.ROOT, "%+.0f°", v);

        // 第 1 行：头部俯仰 / 头部转向
        addPoseSlider(x, y, colW, rowH, "gui.sre.fumo_pose.head_pitch",
                PlushPoseConfig.MIN_HEAD, PlushPoseConfig.MAX_HEAD, 0.0F, draft.headPitch(), degFmt,
                v -> draft = new PlushPoseConfig(draft.slot(), draft.offsetX(), draft.offsetY(), draft.offsetZ(),
                        draft.rotX(), draft.rotY(), draft.rotZ(), draft.scale(),
                        (float) v, draft.headYaw(), draft.headRoll(),
                        draft.leftArmRaise(), draft.leftArmForward(), draft.rightArmRaise(), draft.rightArmForward(),
                        draft.leftLegLift(), draft.leftLegSplay(), draft.rightLegLift(), draft.rightLegSplay())
                        .sanitize());
        addPoseSlider(col2X, y, col2W, rowH, "gui.sre.fumo_pose.head_yaw",
                PlushPoseConfig.MIN_HEAD, PlushPoseConfig.MAX_HEAD, 0.0F, draft.headYaw(), degFmt,
                v -> draft = new PlushPoseConfig(draft.slot(), draft.offsetX(), draft.offsetY(), draft.offsetZ(),
                        draft.rotX(), draft.rotY(), draft.rotZ(), draft.scale(),
                        draft.headPitch(), (float) v, draft.headRoll(),
                        draft.leftArmRaise(), draft.leftArmForward(), draft.rightArmRaise(), draft.rightArmForward(),
                        draft.leftLegLift(), draft.leftLegSplay(), draft.rightLegLift(), draft.rightLegSplay())
                        .sanitize());

        // 第 2 行：头部歪头（占满宽，好调）
        int r2 = y + (rowH + rowGap);
        addPoseSlider(x, r2, w, rowH, "gui.sre.fumo_pose.head_roll",
                PlushPoseConfig.MIN_HEAD, PlushPoseConfig.MAX_HEAD, 0.0F, draft.headRoll(), degFmt,
                v -> draft = new PlushPoseConfig(draft.slot(), draft.offsetX(), draft.offsetY(), draft.offsetZ(),
                        draft.rotX(), draft.rotY(), draft.rotZ(), draft.scale(),
                        draft.headPitch(), draft.headYaw(), (float) v,
                        draft.leftArmRaise(), draft.leftArmForward(), draft.rightArmRaise(), draft.rightArmForward(),
                        draft.leftLegLift(), draft.leftLegSplay(), draft.rightLegLift(), draft.rightLegSplay())
                        .sanitize());

        // 第 3 行：左臂抬举 / 右臂抬举
        int r3 = y + 2 * (rowH + rowGap);
        addPoseSlider(x, r3, colW, rowH, "gui.sre.fumo_pose.left_arm_raise",
                PlushPoseConfig.MIN_ARM_RAISE, PlushPoseConfig.MAX_ARM_RAISE, 0.0F, draft.leftArmRaise(), degFmt,
                v -> draft = new PlushPoseConfig(draft.slot(), draft.offsetX(), draft.offsetY(), draft.offsetZ(),
                        draft.rotX(), draft.rotY(), draft.rotZ(), draft.scale(),
                        draft.headPitch(), draft.headYaw(), draft.headRoll(),
                        (float) v, draft.leftArmForward(), draft.rightArmRaise(), draft.rightArmForward(),
                        draft.leftLegLift(), draft.leftLegSplay(), draft.rightLegLift(), draft.rightLegSplay())
                        .sanitize());
        addPoseSlider(col2X, r3, col2W, rowH, "gui.sre.fumo_pose.right_arm_raise",
                PlushPoseConfig.MIN_ARM_RAISE, PlushPoseConfig.MAX_ARM_RAISE, 0.0F, draft.rightArmRaise(), degFmt,
                v -> draft = new PlushPoseConfig(draft.slot(), draft.offsetX(), draft.offsetY(), draft.offsetZ(),
                        draft.rotX(), draft.rotY(), draft.rotZ(), draft.scale(),
                        draft.headPitch(), draft.headYaw(), draft.headRoll(),
                        draft.leftArmRaise(), draft.leftArmForward(), (float) v, draft.rightArmForward(),
                        draft.leftLegLift(), draft.leftLegSplay(), draft.rightLegLift(), draft.rightLegSplay())
                        .sanitize());

        // 第 4 行：左臂前伸 / 右臂前伸
        int r4 = y + 3 * (rowH + rowGap);
        addPoseSlider(x, r4, colW, rowH, "gui.sre.fumo_pose.left_arm_forward",
                PlushPoseConfig.MIN_ARM_FORWARD, PlushPoseConfig.MAX_ARM_FORWARD, 0.0F, draft.leftArmForward(), degFmt,
                v -> draft = new PlushPoseConfig(draft.slot(), draft.offsetX(), draft.offsetY(), draft.offsetZ(),
                        draft.rotX(), draft.rotY(), draft.rotZ(), draft.scale(),
                        draft.headPitch(), draft.headYaw(), draft.headRoll(),
                        draft.leftArmRaise(), (float) v, draft.rightArmRaise(), draft.rightArmForward(),
                        draft.leftLegLift(), draft.leftLegSplay(), draft.rightLegLift(), draft.rightLegSplay())
                        .sanitize());
        addPoseSlider(col2X, r4, col2W, rowH, "gui.sre.fumo_pose.right_arm_forward",
                PlushPoseConfig.MIN_ARM_FORWARD, PlushPoseConfig.MAX_ARM_FORWARD, 0.0F, draft.rightArmForward(), degFmt,
                v -> draft = new PlushPoseConfig(draft.slot(), draft.offsetX(), draft.offsetY(), draft.offsetZ(),
                        draft.rotX(), draft.rotY(), draft.rotZ(), draft.scale(),
                        draft.headPitch(), draft.headYaw(), draft.headRoll(),
                        draft.leftArmRaise(), draft.leftArmForward(), draft.rightArmRaise(), (float) v,
                        draft.leftLegLift(), draft.leftLegSplay(), draft.rightLegLift(), draft.rightLegSplay())
                        .sanitize());

        // 第 5 行：左腿抬起 / 右腿抬起
        int r5 = y + 4 * (rowH + rowGap);
        addPoseSlider(x, r5, colW, rowH, "gui.sre.fumo_pose.left_leg_lift",
                PlushPoseConfig.MIN_LEG_LIFT, PlushPoseConfig.MAX_LEG_LIFT, 0.0F, draft.leftLegLift(), degFmt,
                v -> draft = new PlushPoseConfig(draft.slot(), draft.offsetX(), draft.offsetY(), draft.offsetZ(),
                        draft.rotX(), draft.rotY(), draft.rotZ(), draft.scale(),
                        draft.headPitch(), draft.headYaw(), draft.headRoll(),
                        draft.leftArmRaise(), draft.leftArmForward(), draft.rightArmRaise(), draft.rightArmForward(),
                        (float) v, draft.leftLegSplay(), draft.rightLegLift(), draft.rightLegSplay()).sanitize());
        addPoseSlider(col2X, r5, col2W, rowH, "gui.sre.fumo_pose.right_leg_lift",
                PlushPoseConfig.MIN_LEG_LIFT, PlushPoseConfig.MAX_LEG_LIFT, 0.0F, draft.rightLegLift(), degFmt,
                v -> draft = new PlushPoseConfig(draft.slot(), draft.offsetX(), draft.offsetY(), draft.offsetZ(),
                        draft.rotX(), draft.rotY(), draft.rotZ(), draft.scale(),
                        draft.headPitch(), draft.headYaw(), draft.headRoll(),
                        draft.leftArmRaise(), draft.leftArmForward(), draft.rightArmRaise(), draft.rightArmForward(),
                        draft.leftLegLift(), draft.leftLegSplay(), (float) v, draft.rightLegSplay()).sanitize());

        // 第 6 行：左腿张开 / 右腿张开
        int r6 = y + 5 * (rowH + rowGap);
        addPoseSlider(x, r6, colW, rowH, "gui.sre.fumo_pose.left_leg_splay",
                PlushPoseConfig.MIN_LEG_SPLAY, PlushPoseConfig.MAX_LEG_SPLAY, 0.0F, draft.leftLegSplay(), degFmt,
                v -> draft = new PlushPoseConfig(draft.slot(), draft.offsetX(), draft.offsetY(), draft.offsetZ(),
                        draft.rotX(), draft.rotY(), draft.rotZ(), draft.scale(),
                        draft.headPitch(), draft.headYaw(), draft.headRoll(),
                        draft.leftArmRaise(), draft.leftArmForward(), draft.rightArmRaise(), draft.rightArmForward(),
                        draft.leftLegLift(), (float) v, draft.rightLegLift(), draft.rightLegSplay()).sanitize());
        addPoseSlider(col2X, r6, col2W, rowH, "gui.sre.fumo_pose.right_leg_splay",
                PlushPoseConfig.MIN_LEG_SPLAY, PlushPoseConfig.MAX_LEG_SPLAY, 0.0F, draft.rightLegSplay(), degFmt,
                v -> draft = new PlushPoseConfig(draft.slot(), draft.offsetX(), draft.offsetY(), draft.offsetZ(),
                        draft.rotX(), draft.rotY(), draft.rotZ(), draft.scale(),
                        draft.headPitch(), draft.headYaw(), draft.headRoll(),
                        draft.leftArmRaise(), draft.leftArmForward(), draft.rightArmRaise(), draft.rightArmForward(),
                        draft.leftLegLift(), draft.leftLegSplay(), draft.rightLegLift(), (float) v).sanitize());
    }

    private void buildPresetButtons(int x, int y, int w) {
        PlushPoseConfig.Preset[] presets = PlushPoseConfig.Preset.values();
        int cols = 2;
        int colGap = 6;
        int rowGap = 6;
        int btnW = (w - colGap) / cols;
        int btnH = 26;
        for (int i = 0; i < presets.length; i++) {
            PlushPoseConfig.Preset preset = presets[i];
            int col = i % cols;
            int row = i / cols;
            int bx = x + col * (btnW + colGap);
            int bw = col == cols - 1 ? (x + w - bx) : btnW;
            int by = y + row * (btnH + rowGap);
            BrassButton btn = new BrassButton(bx, by, bw, btnH,
                    Component.translatable(preset.translationKey()),
                    preset.applyTo(this.draft.slot()).equals(this.draft),
                    b -> {
                        this.draft = preset.applyTo(this.draft.slot());
                        rebuildWidgets();
                    });
            this.tabWidgets.add(addRenderableWidget(btn));
        }
    }

    private void addPoseSlider(int x, int y, int w, int h, String labelKey,
            float min, float max, float defaultVal, float current,
            DoubleFunction<String> formatter, DoubleConsumer setter) {
        PoseSlider slider = new PoseSlider(x, y, w, h, labelKey, min, max, defaultVal, current, formatter, setter);
        this.tabWidgets.add(addRenderableWidget(slider));
    }

    private void saveAndClose() {
        ClientPlushPoseCache.saveLocalPoseAndSync(this.draft);
        // 刷新本地手持层隐藏标记，确保切回游戏后 F5 立即生效
        SREClient.hideLocalMainHandItemInLayer = false;
        SREClient.hideLocalOffHandItemInLayer = false;
        if (this.minecraft != null) {
            this.minecraft.setScreen(null);
        }
    }

    @Override
    public void onClose() {
        if (this.minecraft != null) {
            this.minecraft.setScreen(this.parent);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        this.renderTransparentBackground(graphics);

        // 外面板
        graphics.fill(panelX, panelY, panelX + panelW, panelY + panelH, SRETheme.SURFACE_TOP);
        graphics.renderOutline(panelX, panelY, panelW, panelH, SRETheme.BORDER);

        // 标题栏
        int headerBottom = panelY + 28;
        graphics.fill(panelX + 1, panelY + 1, panelX + panelW - 1, headerBottom, SRETheme.SURFACE_BOTTOM_ALT);
        graphics.fill(panelX + 1, headerBottom - 1, panelX + panelW - 1, headerBottom, SRETheme.BORDER);
        if (!this.previewStack.isEmpty()) {
            graphics.renderItem(this.previewStack, panelX + 8, panelY + 6);
            graphics.drawString(this.font, this.title, panelX + 28, panelY + 10, SRETheme.TITLE, false);
            Component itemName = this.previewStack.getHoverName();
            int nameW = this.font.width(itemName);
            graphics.drawString(this.font, itemName, panelX + panelW - 10 - nameW, panelY + 10, SRETheme.MUTED, false);
        } else {
            graphics.drawString(this.font, this.title, panelX + 10, panelY + 10, SRETheme.TITLE, false);
        }

        // 左侧 3D 预览框
        graphics.fill(previewX, previewY, previewX + previewW, previewY + previewH, SRETheme.SURFACE_BOTTOM);
        graphics.renderOutline(previewX, previewY, previewW, previewH, SRETheme.CARD_BORDER);
        renderPlayerPreview(graphics);
        graphics.drawString(this.font, Component.translatable("gui.sre.fumo_pose.preview_hint"),
                previewX + 6, previewY + previewH - 12, SRETheme.MUTED, false);

        // 右侧小标题
        graphics.drawString(this.font, Component.translatable("gui.sre.fumo_pose.slot_label"),
                ctrlX, ctrlY + 2, SRETheme.MUTED, false);

        // 底部操作栏分隔线
        int footerTop = panelY + panelH - 30;
        graphics.fill(panelX + 1, footerTop, panelX + panelW - 1, footerTop + 1, SRETheme.BORDER);

        super.render(graphics, mouseX, mouseY, partialTick);

        if (this.activeTab == EditorTab.LIMBS || this.activeTab == EditorTab.TRANSFORM) {
            Component resetTip = Component.translatable("gui.sre.fumo_pose.slider_reset_hint");
            int tipW = this.font.width(resetTip);
            graphics.drawString(this.font, resetTip,
                    panelX + 94 + Math.max(0, (panelW - 266 - tipW) / 2),
                    footerTop + 11, SRETheme.MUTED, false);
        }
    }

    private void renderPlayerPreview(GuiGraphics graphics) {
        Minecraft client = this.minecraft;
        if (client == null || client.player == null) {
            return;
        }
        LocalPlayer player = client.player;

        int left = this.previewX + 2;
        int top = this.previewY + 2;
        int right = this.previewX + this.previewW - 2;
        int bottom = this.previewY + this.previewH - 16;

        float centerX = (left + right) / 2.0F;
        float centerY = (top + bottom) / 2.0F;
        float baseScale = Math.min(right - left, bottom - top) * 0.34F * this.previewZoom;

        Quaternionf poseQuat = new Quaternionf().rotateZ((float) Math.PI);
        Quaternionf camQuat = new Quaternionf()
                .rotateX((float) Math.toRadians(this.previewPitch))
                .rotateY((float) Math.toRadians(this.previewYaw));
        poseQuat.mul(camQuat);

        float savedBodyRot = player.yBodyRot;
        float savedBodyRotO = player.yBodyRotO;
        float savedYRot = player.getYRot();
        float savedYRotO = player.yRotO;
        float savedXRot = player.getXRot();
        float savedXRotO = player.xRotO;
        float savedHeadRot = player.yHeadRot;
        float savedHeadRotO = player.yHeadRotO;
        boolean savedHideMain = SREClient.hideLocalMainHandItemInLayer;
        boolean savedHideOff = SREClient.hideLocalOffHandItemInLayer;

        try {
            player.yBodyRot = 180.0F;
            player.yBodyRotO = 180.0F;
            player.setYRot(180.0F);
            player.yRotO = 180.0F;
            player.setXRot(0.0F);
            player.xRotO = 0.0F;
            player.yHeadRot = 180.0F;
            player.yHeadRotO = 180.0F;
            SREClient.hideLocalMainHandItemInLayer = false;
            SREClient.hideLocalOffHandItemInLayer = false;

            PlushPoseClientApi.beginPreview(player.getUUID(), this.previewStack, this.draft);

            graphics.enableScissor(left, top, right, bottom);
            graphics.pose().pushPose();
            try {
                graphics.pose().translate(0.0F, 0.0F, 200.0F);
                InventoryScreen.renderEntityInInventory(
                        graphics, centerX, centerY, baseScale,
                        new Vector3f(0.0F, player.getBbHeight() / 2.0F + 0.14F, 0.0F),
                        poseQuat, camQuat, player);
            } finally {
                graphics.pose().popPose();
                graphics.disableScissor();
            }
        } finally {
            PlushPoseClientApi.endPreview();
            player.yBodyRot = savedBodyRot;
            player.yBodyRotO = savedBodyRotO;
            player.setYRot(savedYRot);
            player.yRotO = savedYRotO;
            player.setXRot(savedXRot);
            player.xRotO = savedXRotO;
            player.yHeadRot = savedHeadRot;
            player.yHeadRotO = savedHeadRotO;
            SREClient.hideLocalMainHandItemInLayer = savedHideMain;
            SREClient.hideLocalOffHandItemInLayer = savedHideOff;
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (super.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT && isInPreview(mouseX, mouseY)) {
            this.draggingPreview = true;
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (this.draggingPreview && button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            this.previewYaw = (this.previewYaw - (float) dragX * 1.1F) % 360.0F;
            this.previewPitch = Mth.clamp(this.previewPitch + (float) dragY * 0.8F, -55.0F, 55.0F);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT && this.draggingPreview) {
            this.draggingPreview = false;
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (isInPreview(mouseX, mouseY)) {
            this.previewZoom = Mth.clamp(this.previewZoom * (float) Math.pow(1.12D, scrollY), 0.65F, 2.4F);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    private boolean isInPreview(double mouseX, double mouseY) {
        return mouseX >= this.previewX && mouseX <= this.previewX + this.previewW
                && mouseY >= this.previewY && mouseY <= this.previewY + this.previewH;
    }

    /** 黄铜主题扁平按钮（用于佩戴位置、页签、预设与操作栏）。 */
    private static final class BrassButton extends Button {
        private final boolean highlighted;

        private BrassButton(int x, int y, int width, int height, Component label, boolean highlighted,
                OnPress onPress) {
            super(x, y, width, height, label, onPress, DEFAULT_NARRATION);
            this.highlighted = highlighted;
        }

        @Override
        protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            int bg = this.highlighted ? SRETheme.SELECTED_TOP
                    : (this.isHoveredOrFocused() ? SRETheme.CARD_BG_HOVER : SRETheme.CARD_BG);
            int border = this.highlighted ? SRETheme.GOLD
                    : (this.isHoveredOrFocused() ? SRETheme.BRASS_BRIGHT : SRETheme.BORDER);
            int textColor = this.highlighted ? SRETheme.TITLE : SRETheme.TEXT;

            graphics.fill(getX(), getY(), getX() + getWidth(), getY() + getHeight(), bg);
            graphics.renderOutline(getX(), getY(), getWidth(), getHeight(), border);
            graphics.drawCenteredString(Minecraft.getInstance().font, getMessage(),
                    getX() + getWidth() / 2, getY() + (getHeight() - 8) / 2, textColor);
        }
    }

    /** 黄铜主题滑块：支持左键拖动调值，右键一键归零/回默认。 */
    private static final class PoseSlider extends AbstractSliderButton {
        private final String labelKey;
        private final float min;
        private final float max;
        private final float defaultValue;
        private final DoubleFunction<String> formatter;
        private final DoubleConsumer onChange;

        private PoseSlider(int x, int y, int width, int height, String labelKey,
                float min, float max, float defaultValue, float current,
                DoubleFunction<String> formatter, DoubleConsumer onChange) {
            super(x, y, width, height, Component.empty(), normalize(current, min, max));
            this.labelKey = labelKey;
            this.min = min;
            this.max = max;
            this.defaultValue = defaultValue;
            this.formatter = formatter;
            this.onChange = onChange;
            updateMessage();
        }

        private static double normalize(float current, float min, float max) {
            if (max <= min) {
                return 0.0D;
            }
            return Mth.clamp((current - min) / (double) (max - min), 0.0D, 1.0D);
        }

        private double actualValue() {
            return this.min + this.value * (this.max - this.min);
        }

        @Override
        protected void updateMessage() {
            String valueText = this.formatter.apply(actualValue());
            setMessage(Component.translatable(this.labelKey).append(": ").append(valueText));
        }

        @Override
        protected void applyValue() {
            this.onChange.accept(actualValue());
        }

        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int button) {
            if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT && this.isMouseOver(mouseX, mouseY)) {
                this.value = normalize(this.defaultValue, this.min, this.max);
                applyValue();
                updateMessage();
                Minecraft.getInstance().getSoundManager()
                        .play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                return true;
            }
            return super.mouseClicked(mouseX, mouseY, button);
        }

        @Override
        public void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            int x = getX();
            int y = getY();
            int w = getWidth();
            int h = getHeight();
            int border = this.isHoveredOrFocused() ? SRETheme.GOLD : SRETheme.BORDER;
            graphics.fill(x, y, x + w, y + h, SRETheme.SURFACE_BOTTOM_ALT);

            // 填充当前进度的暗金底条 + 滑块指示线
            int fillW = (int) Math.round((w - 2) * this.value);
            if (fillW > 0) {
                graphics.fill(x + 1, y + 1, x + 1 + fillW, y + h - 1, SRETheme.withAlpha(SRETheme.GOLD_DIM, 0x55));
            }
            int knobX = x + 1 + Mth.clamp((int) Math.round((w - 6) * this.value), 0, Math.max(0, w - 6));
            graphics.fill(knobX, y + 1, knobX + 4, y + h - 1,
                    this.isHoveredOrFocused() ? SRETheme.BRASS_BRIGHT : SRETheme.GOLD);
            graphics.renderOutline(x, y, w, h, border);

            graphics.drawCenteredString(Minecraft.getInstance().font, getMessage(),
                    x + w / 2, y + (h - 8) / 2, SRETheme.BODY);
        }

        @Override
        public void updateWidgetNarration(NarrationElementOutput output) {
            super.updateWidgetNarration(output);
        }
    }
}
