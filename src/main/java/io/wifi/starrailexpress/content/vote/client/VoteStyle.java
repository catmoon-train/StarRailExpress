package io.wifi.starrailexpress.content.vote.client;

import io.wifi.starrailexpress.SREClientConfig;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/** Persist stable IDs, not the position of a style in the menu. */
public enum VoteStyle {
    CLASSIC("classic"),
    CHRISTMAS("christmas"),
    SPRING("spring");

    private static final VoteStyle[] STYLES = values();
    private final String id;
    private final Component label;

    VoteStyle(String id) {
        this.id = id;
        label = Component.translatable("gui.sre.vote_flow.style." + id);
    }

    public static VoteStyle current() {
        String id = SREClientConfig.instance().voteStyle;
        for (VoteStyle style : STYLES) {
            if (style.id.equals(id)) return style;
        }
        return CLASSIC;
    }

    public static boolean isChristmas() {
        return current() == CHRISTMAS;
    }

    public static boolean isSpring() {
        return current() == SPRING;
    }

    /** Each screen owns its open state. Only the chosen style carries over. */
    public static final class Menu {
        private static final int WIDTH = 94;
        private static final int RIGHT = 6;
        private static final int TOP = 3;
        private static final int HEIGHT = 17;
        private static final int LIST_Y = TOP + HEIGHT + 3;
        private static final int ROW = 20;
        private final Runnable onChange;
        private boolean open;
        private int cursor;
        private int lastX, lastY;

        public Menu(Runnable onChange) {
            this.onChange = onChange;
        }

        public boolean isOpen() { return open; }
        public void close() { open = false; }

        private int rowAt(int width, double x, double y) {
            if (x < width - RIGHT - WIDTH || x >= width - RIGHT || y < LIST_Y) return -1;
            int row = (int) ((y - LIST_Y) / ROW);
            return row < STYLES.length ? row : -1;
        }

        public void render(GuiGraphics g, Font font, int width, int mouseX, int mouseY) {
            int x = width - RIGHT - WIDTH;
            int right = width - RIGHT;
            boolean hover = mouseX >= x && mouseX < right && mouseY >= TOP && mouseY < TOP + HEIGHT;
            VoteStyle selected = current();
            int accent = VoteFlowFrame.GOLD;
            int ink = VoteFlowFrame.TEXT;
            int background = switch (selected) {
                case SPRING -> 0xFF621D2B;
                case CHRISTMAS -> 0xFF103931;
                case CLASSIC -> 0xFF211E1B;
            };
            g.pose().pushPose();
            g.pose().translate(0, 0, 200);
            g.fill(x, TOP, right, TOP + HEIGHT, background);
            g.renderOutline(x, TOP, WIDTH, HEIGHT, hover || open ? accent : VoteFlowFrame.GOLD_DIM);
            Component title = Component.translatable("gui.sre.vote_flow.style.title", selected.label);
            g.drawString(font, title, x + 7, TOP + 4, ink, false);
            for (int i = 0; i < 4; i++) {
                int y = TOP + (open ? 10 - i : 7 + i);
                g.fill(right - 13 + i, y, right - 6 - i, y + 1, accent);
            }
            if (open) {
                int bottom = LIST_Y + STYLES.length * ROW;
                g.fill(x + 2, LIST_Y + 2, right + 2, bottom + 3, 0x70000000);
                g.fill(x, LIST_Y, right, bottom, 0xFF151B20);
                int hovered = rowAt(width, mouseX, mouseY);
                if (mouseX != lastX || mouseY != lastY) {
                    if (hovered >= 0) cursor = hovered;
                    lastX = mouseX;
                    lastY = mouseY;
                }
                for (int i = 0; i < STYLES.length; i++) {
                    int y = LIST_Y + i * ROW;
                    boolean active = STYLES[i] == selected;
                    if (active) g.fill(x + 1, y + 1, right - 1, y + ROW - 1, background);
                    if (i == cursor) {
                        g.fill(x + 2, y + 2, right - 2, y + ROW - 2, 0x28FFD98A);
                    }
                    g.drawString(font, STYLES[i].label, x + 8, y + 6, active ? accent : ink, false);
                    if (active) {
                        for (int j = 0; j < 3; j++) g.fill(right - 16 + j, y + 9 + j, right - 14 + j, y + 11 + j, accent);
                        for (int j = 0; j < 6; j++) g.fill(right - 13 + j, y + 12 - j, right - 11 + j, y + 14 - j, accent);
                    }
                }
                g.renderOutline(x, LIST_Y, WIDTH, bottom - LIST_Y, VoteFlowFrame.GOLD_DIM);
            }
            g.pose().popPose();
        }

        public boolean click(int width, double x, double y, int button) {
            if (open) {
                int row = rowAt(width, x, y);
                close();
                if (button == 0 && row >= 0) select(row);
                return true; // Closing outside the list must not vote on the row underneath.
            }
            if (button != 0 || x < width - RIGHT - WIDTH || x >= width - RIGHT || y < TOP || y >= TOP + HEIGHT) {
                return false;
            }
            open = true;
            lastX = (int) x;
            lastY = (int) y;
            cursor = current().ordinal();
            return true;
        }

        public boolean keyPressed(int key) {
            if (!open) return false;
            switch (key) {
                case GLFW.GLFW_KEY_ESCAPE -> close();
                case GLFW.GLFW_KEY_UP -> cursor = Math.floorMod(cursor - 1, STYLES.length);
                case GLFW.GLFW_KEY_DOWN -> cursor = (cursor + 1) % STYLES.length;
                case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER, GLFW.GLFW_KEY_SPACE -> {
                    close();
                    select(cursor);
                }
            }
            return true;
        }

        private void select(int row) {
            VoteStyle style = STYLES[row];
            if (style == current()) return;
            SREClientConfig config = SREClientConfig.instance();
            config.voteStyle = style.id;
            config.save();
            onChange.run();
        }
    }
}
