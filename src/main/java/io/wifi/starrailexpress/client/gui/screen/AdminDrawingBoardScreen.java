package io.wifi.starrailexpress.client.gui.screen;

import io.wifi.starrailexpress.content.item.AdminDrawingBoardItem;
import io.wifi.starrailexpress.util.drawing.DrawingBoardPalette;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.minecraft.world.item.ItemStack;

/**
 * 管理员模式画板界面：完整继承快捷绘图工具，并增加「模版库 / 快速添加」与「导出模版」。
 */
@Environment(EnvType.CLIENT)
public class AdminDrawingBoardScreen extends DrawingBoardScreen {

    public AdminDrawingBoardScreen(ItemStack stack) {
        super(stack);
    }

    @Override
    protected int initExtraWidgets(int panelX, int startY, int panelWidth) {
        int gap = 4;
        int w2 = (panelWidth - gap) / 2;

        addRenderableWidget(Button.builder(
                Component.translatable("starrailexpress.admin_drawing_board.view_templates"), b -> {
                    if (minecraft != null) {
                        minecraft.setScreen(new AdminDrawingBoardPatternScreen(this));
                    }
                }).bounds(panelX, startY, w2, 18).build());

        addRenderableWidget(Button.builder(
                Component.translatable("starrailexpress.admin_drawing_board.export_template"), b -> exportTemplate())
                .bounds(panelX + w2 + gap, startY, w2, 18).build());

        return startY + 22;
    }

    public byte[][] copyCurrentPixels() {
        return DrawingBoardPalette.copyCanvas(canvas);
    }

    private void exportTemplate() {
        byte[][] pixels = copyCurrentPixels();

        StringBuilder sb = new StringBuilder();
        sb.append("byte[][] p = createEmptyCanvas();\n");
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                int color = pixels[y][x] & 0xFF;
                if (color != BACKGROUND_WHITE) {
                    sb.append("p[").append(y).append("][").append(x).append("] = ").append(color).append(";\n");
                }
            }
        }
        sb.append("// pattern code end");

        String patternCode = sb.toString();
        if (minecraft != null) {
            minecraft.keyboardHandler.setClipboard(patternCode);
            if (minecraft.player != null) {
                Component header = Component
                        .translatable("starrailexpress.admin_drawing_board.template_copied")
                        .withStyle(style -> style.withColor(TextColor.fromRgb(0x55FF55)));
                Component codeComponent = Component.literal(patternCode)
                        .withStyle(style -> style.withColor(TextColor.fromRgb(0xAAAAAA))
                                .withClickEvent(new ClickEvent(ClickEvent.Action.COPY_TO_CLIPBOARD, patternCode)));
                minecraft.player.displayClientMessage(header, false);
                minecraft.player.displayClientMessage(codeComponent, false);
            }
        }
    }

    @Override
    public void tick() {
        super.tick();
        var player = Minecraft.getInstance().player;
        if (player != null) {
            ItemStack mainHand = player.getMainHandItem();
            ItemStack offHand = player.getOffhandItem();
            if (!(mainHand.getItem() instanceof AdminDrawingBoardItem)
                    && !(offHand.getItem() instanceof AdminDrawingBoardItem)) {
                this.onClose();
            }
        }
    }
}
