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

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.backpack.BackpackState;
import io.wifi.starrailexpress.backpack.FactionCardCooldown;
import io.wifi.starrailexpress.backpack.PendingCardState;
import io.wifi.starrailexpress.client.data.ClientPlayerDataCache;
import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.progression.ProgressionState.FactionCardType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.agmas.noellesroles.utils.RoleUtils;

import java.util.ArrayList;
import java.util.List;

/**
 * 自定义阵营卡的目标<b>职业</b>选择屏：从背包界面点自定义卡进入。
 *
 * <h2>与旧版的区别</h2>
 * 旧版是「选一个阵营」（杀手 / 平民 / 中立 / 杀手中立）；现在改成在当前玩家
 * <b>今日的个人职业池</b>里选一个具体职业（以服务端下发为准）。
 * 合法目标在下一局优先分配，分不到则退卡。
 *
 * <p>
 * 这里只负责「选哪个职业、把命令发出去」：选中后走
 * {@code /sre:pass activate custom <职业ID>}。关闭（ESC）回到来源界面，不消耗卡。
 */
public class FactionCardTargetScreen extends Screen {

    /** 一屏展示多少个职业（2 列 × 8 行）。 */
    private static final int COLUMNS = 2;
    private static final int ROWS = 8;
    private static final int PAGE_SIZE = COLUMNS * ROWS;

    private static final int PAD = 8;
    private static final int HEADER_H = 44;
    private static final int FOOTER_H = 30;
    private static final int ROW_H = 22;
    private static final int ROW_GAP = 4;
    private static final int COL_GAP = 6;

    private final LocalPlayer player;
    private final Screen parent;
    private final int ownedCustomCards;

    /** 今日个人职业池（已解析成职业实例；注销 / 未知 ID 会被跳过）。 */
    private final List<SRERole> pool = new ArrayList<>();
    /** 服务端同步的背包数据（用于读取各职业的成功兑现冷却记录）。 */
    private BackpackState backpack;
    /** 是否已收到服务端职业池（空池也是有效结果）。 */
    private boolean poolFromServer;

    private int page;
    private int pageCount = 1;

    private int panelX;
    private int panelY;
    private int panelW;
    private int panelH;
    private int rowX;
    private int rowW;
    private int colW;

    public FactionCardTargetScreen(Screen parent) {
        super(Component.translatable("sre.backpack.custom.title"));
        this.player = Minecraft.getInstance().player;
        this.parent = parent;
        this.ownedCustomCards = player == null ? 0
                : ClientPlayerDataCache.backpack(player.getUUID())
                        .cards.getOrDefault(FactionCardType.CUSTOM, 0);
        rebuildPool();
    }

    // =========================================================================
    // 数据
    // =========================================================================

    /** 只显示服务端提供的职业；未同步时不允许本地猜测。 */
    private void rebuildPool() {
        pool.clear();
        backpack = player == null ? BackpackState.createDefault()
                : ClientPlayerDataCache.backpack(player.getUUID());
        poolFromServer = false;
        List<String> ids = dailyPoolIds();
        for (String id : ids) {
            ResourceLocation roleId = ResourceLocation.tryParse(id);
            SRERole role = roleId == null ? null : TMMRoles.getRole(roleId);
            if (role != null && !org.agmas.harpymodloader.SREDisableManager.isRoleDisabled(role)) {
                pool.add(role);
            }
        }
        pageCount = Math.max(1, (pool.size() + PAGE_SIZE - 1) / PAGE_SIZE);
        page = Mth.clamp(page, 0, pageCount - 1);
    }

    private List<String> dailyPoolIds() {
        if (player == null) {
            return List.of();
        }
        PendingCardState pending = ClientPlayerDataCache.pendingCard(player.getUUID());
        poolFromServer = pending.version > 0;
        return pending.dailyPool == null ? List.of() : pending.dailyPool;
    }

    @Override
    public void tick() {
        rebuildPool();
    }

    // =========================================================================
    // 布局
    // =========================================================================

    private void computeLayout() {
        panelW = Mth.clamp((int) (width * 0.72F), 330, 520);
        panelH = PAD * 2 + HEADER_H + ROWS * ROW_H + (ROWS - 1) * ROW_GAP + FOOTER_H;
        panelH = Math.min(panelH, height - 8);
        panelX = (width - panelW) / 2;
        panelY = Math.max(4, (height - panelH) / 2);
        rowX = panelX + PAD;
        rowW = panelW - PAD * 2;
        colW = (rowW - COL_GAP) / COLUMNS;
    }

    private int rowY(int row) {
        return panelY + PAD + HEADER_H + row * (ROW_H + ROW_GAP);
    }

    private int colX(int col) {
        return rowX + col * (colW + COL_GAP);
    }

    /** 本页第 {@code index} 个槽位对应的池子下标。 */
    private int poolIndex(int index) {
        return page * PAGE_SIZE + index;
    }

    // =========================================================================
    // 渲染
    // =========================================================================

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        computeLayout();
        super.render(g, mouseX, mouseY, partialTick);

        g.fillGradient(panelX, panelY, panelX + panelW, panelY + panelH, SRETheme.SURFACE_TOP,
                SRETheme.SURFACE_BOTTOM);
        g.renderOutline(panelX, panelY, panelW, panelH, SRETheme.BORDER);
        g.fill(panelX + 1, panelY + 1, panelX + panelW - 1, panelY + 2, SRETheme.DECOR_LINE);

        g.drawCenteredString(font, title, panelX + panelW / 2, panelY + PAD + 2, SRETheme.TITLE);
        g.drawCenteredString(font, Component.translatable("sre.backpack.custom.subtitle", ownedCustomCards),
                panelX + panelW / 2, panelY + PAD + 16, SRETheme.MUTED);

        if (pool.isEmpty()) {
            g.drawCenteredString(font, Component.translatable("sre.backpack.custom.empty"),
                    panelX + panelW / 2, panelY + PAD + HEADER_H + 8, SRETheme.MUTED);
        } else {
            for (int i = 0; i < PAGE_SIZE; i++) {
                renderRoleSlot(g, i, mouseX, mouseY);
            }
        }

        renderFooter(g);
    }

    private void renderRoleSlot(GuiGraphics g, int index, int mouseX, int mouseY) {
        int poolIndex = poolIndex(index);
        if (poolIndex >= pool.size()) {
            return;
        }
        SRERole role = pool.get(poolIndex);
        int col = index % COLUMNS;
        int row = index / COLUMNS;
        int x = colX(col);
        int y = rowY(row);
        int accent = role.getColor() | 0xFF000000;
        boolean hovered = inside(mouseX, mouseY, x, y, colW, ROW_H);
        long remaining = FactionCardCooldown.remainingCustomRoleMs(backpack, role.identifier(),
                System.currentTimeMillis());
        boolean cooling = remaining > 0L;

        if (cooling) {
            g.fill(x, y, x + colW, y + ROW_H, SRETheme.SCROLL_TRACK);
        } else if (hovered) {
            g.fillGradient(x, y, x + colW, y + ROW_H,
                    SRETheme.blendColors(SRETheme.SURFACE_TOP, accent, 0.42F),
                    SRETheme.blendColors(SRETheme.SURFACE_BOTTOM, accent, 0.24F));
        } else {
            g.fillGradient(x, y, x + colW, y + ROW_H,
                    SRETheme.blendColors(SRETheme.SURFACE_TOP, accent, 0.18F),
                    SRETheme.blendColors(SRETheme.SURFACE_BOTTOM, accent, 0.08F));
        }
        g.renderOutline(x, y, colW, ROW_H,
                cooling ? SRETheme.blendColors(SRETheme.CARD_BORDER, SRETheme.BLACK, 0.45F)
                        : (hovered ? SRETheme.GOLD : SRETheme.CARD_BORDER));
        g.fill(x + 1, y + 1, x + 3, y + ROW_H - 1,
                cooling ? SRETheme.withAlpha(accent, 0x55) : accent);

        Component label = cooling
                ? Component.translatable("sre.backpack.custom.role_cooldown",
                        RoleUtils.getRoleName(role), FactionCardCooldown.formatRemaining(remaining))
                : RoleUtils.getRoleName(role).withColor(role.getColor());
        // 名字太长时截断，避免顶出格子（自定义职业名可能很长）
        String text = label.getString();
        int maxWidth = colW - 12;
        while (font.width(text) > maxWidth && text.length() > 1) {
            text = text.substring(0, text.length() - 1);
        }
        g.drawString(font, Component.literal(text).withStyle(label.getStyle()), x + 7, y + (ROW_H - 8) / 2,
                cooling ? SRETheme.MUTED : (hovered ? SRETheme.TEXT : SRETheme.BODY), false);
    }

    private void renderFooter(GuiGraphics g) {
        int footerY = panelY + panelH - FOOTER_H;
        Component hint = Component.translatable("sre.backpack.custom.hint");
        g.drawString(font, hint, rowX, footerY + 4, SRETheme.MUTED, false);

        Component pageText = Component.translatable("sre.backpack.custom.page", page + 1, pageCount,
                poolFromServer ? Component.translatable("sre.backpack.custom.pool_synced")
                        : Component.translatable("sre.backpack.custom.pool_local"));
        g.drawString(font, pageText, rowX, footerY + 15, SRETheme.GOLD_DIM, false);

        Component close = Component.translatable("sre.backpack.close_hint");
        g.drawString(font, close, rowX + rowW - font.width(close), footerY + 15, SRETheme.MUTED, false);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        g.fillGradient(0, 0, width, height, SRETheme.SCREEN_TOP, SRETheme.SCREEN_BOTTOM);
    }

    // =========================================================================
    // 输入
    // =========================================================================

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && !pool.isEmpty()) {
            for (int i = 0; i < PAGE_SIZE; i++) {
                int poolIndex = poolIndex(i);
                if (poolIndex >= pool.size()) {
                    continue;
                }
                int col = i % COLUMNS;
                int row = i / COLUMNS;
                if (inside(mouseX, mouseY, colX(col), rowY(row), colW, ROW_H)) {
                    SRERole role = pool.get(poolIndex);
                    if (!dailyPoolIds().contains(role.identifier().toString())
                            || org.agmas.harpymodloader.SREDisableManager.isRoleDisabled(role)) {
                        rebuildPool();
                        return true;
                    }
                    long remaining = FactionCardCooldown.remainingCustomRoleMs(backpack, role.identifier(),
                            System.currentTimeMillis());
                    if (remaining > 0L) {
                        if (player != null) {
                            player.displayClientMessage(Component.translatable(
                                    "message.sre.progression.custom_card_role_on_cooldown",
                                    RoleUtils.getRoleName(role),
                                    FactionCardCooldown.formatRemaining(remaining)), true);
                        }
                        return true;
                    }
                    sendCommand("sre:pass activate " + FactionCardType.CUSTOM.questKey + " "
                            + role.identifier());
                    onClose();
                    return true;
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    /** 滚轮翻页：池子大于一屏时才有意义。 */
    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (pageCount > 1 && inside(mouseX, mouseY, panelX, panelY, panelW, panelH)) {
            int next = page + (scrollY > 0 ? -1 : 1);
            int clamped = Mth.clamp(next, 0, pageCount - 1);
            if (clamped != page) {
                page = clamped;
                return true;
            }
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        if (minecraft != null) {
            minecraft.setScreen(parent);
        }
    }

    private static boolean inside(double mouseX, double mouseY, int x, int y, int w, int h) {
        return mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
    }

    private void sendCommand(String command) {
        if (minecraft == null || minecraft.player == null || minecraft.player.connection == null) {
            return;
        }
        minecraft.player.connection.sendCommand(command.startsWith("/") ? command.substring(1) : command);
    }
}
