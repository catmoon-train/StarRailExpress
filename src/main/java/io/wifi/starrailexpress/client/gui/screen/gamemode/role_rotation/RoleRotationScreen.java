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

package io.wifi.starrailexpress.client.gui.screen.gamemode.role_rotation;

import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.SREClientConfig;
import io.wifi.starrailexpress.api.RoleDisplayDisguise;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.gui.screen.WithParentScreenPauseScreen;
import io.wifi.starrailexpress.content.vote.client.RoleRotationCache;
import io.wifi.starrailexpress.network.packet.RoleRotationConfirmC2SPacket;
import io.wifi.starrailexpress.network.packet.RoleRotationRerollC2SPacket;
import io.wifi.starrailexpress.network.packet.RoleRotationSelectC2SPacket;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FastColor.ARGB32;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import org.agmas.noellesroles.client.NoellesrolesClient;
import org.agmas.noellesroles.client.screen.RoleIntroduceScreen;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.client.intro.IntroMarkup;
import org.agmas.noellesroles.utils.RoleUtils;

import java.util.*;

public class RoleRotationScreen extends Screen {
    private static final int PAD = 12;
    private static final int GAP = 8;
    private static final int MIN_LEFT_W = 180;
    private static final int MAX_LEFT_W = 280;
    private static final int PLAYER_ROW_H = 28;
    private static final int CARD_H = 104;
    private static final int DETAIL_LINE_H = 11;
    private static final int TOOLTIP_W = 200;
    private static final int AUTO_TOGGLE_H = 20; // 底部"自动滚动"开关高度
    private static final int CONFIRM_W = 220; // 手动确认按钮宽度
    private static final int CONFIRM_H = 24; // 手动确认按钮高度
    private static final int REROLL_W = 144;
    private static final int REROLL_H = 22;

    private static final int BG_TOP = SRETheme.withAlpha(SRETheme.SCREEN_TOP, 0xF0);
    private static final int BG_BOTTOM = SRETheme.withAlpha(SRETheme.SCREEN_BOTTOM, 0xF0);
    private static final int PANEL_BG_TOP = SRETheme.withAlpha(SRETheme.SURFACE_TOP_SOFT, 0xD8);
    private static final int PANEL_BG_BOTTOM = SRETheme.withAlpha(SRETheme.SURFACE_BOTTOM_ALT, 0xD8);
    private static final int BORDER = SRETheme.BORDER;
    private static final int GOLD = SRETheme.GOLD;
    private static final int TEXT = SRETheme.TEXT;
    private static final int MUTED = SRETheme.MUTED;
    private static final int BLUE = SRETheme.BLUE;
    private static final int GREEN = SRETheme.GREEN;
    private static final int RED = SRETheme.RED;

    private int leftX, leftY, leftW, panelH;
    private int rightX, rightY, rightW, cardW, cardY;
    private int detailX, detailY, detailW, detailH;

    private int tickCounter;
    private int playerListScroll;
    private int maxPlayerListScroll;
    private int hoveredCardIndex = -1;
    private int hoveredDetailIndex = -1;
    private int hoveredPlayerIndex = -1;

    // 底部控件几何（每次 render / computeLayout 刷新）
    private int autoToggleX, autoToggleY, autoToggleW;
    private int confirmX, confirmY;
    private int rerollX, rerollY;

    private boolean scrolling;
    private double scrollBarClickOffset;

    private int lastAutoScrollRow = -1;
    private int autoScrollTarget;
    private boolean autoScrolling;

    public RoleRotationScreen() {
        super(Component.translatable("gui.sre.role_rotation.title").withStyle(ChatFormatting.GOLD));
    }

    @Override
    protected void init() {
        super.init();
        computeLayout();
        calculateScroll();
    }

    private void computeLayout() {
        leftX = PAD;
        leftY = PAD + 22;
        panelH = Math.max(120, height - leftY - PAD);
        leftW = Mth.clamp((int) (width * 0.26F), MIN_LEFT_W, MAX_LEFT_W);
        rightX = leftX + leftW + GAP;
        rightY = leftY;
        rightW = Math.max(160, width - rightX - PAD);
        cardY = rightY + 42;
        cardW = Math.max(74, (rightW - GAP * 3 - PAD * 2) / 4);
        detailX = rightX + PAD;
        detailY = cardY + CARD_H + GAP;
        detailW = rightW - PAD * 2;
        detailH = Math.max(70, rightY + panelH - detailY - PAD);

        // 底部控件几何
        confirmX = (width - CONFIRM_W) / 2;
        confirmY = height - CONFIRM_H - 16;
        autoToggleX = leftX + PAD;
        autoToggleY = leftY + panelH - AUTO_TOGGLE_H - 10;
        autoToggleW = Math.max(120, leftW - PAD * 2);
        rerollX = detailX + detailW - PAD - REROLL_W;
        rerollY = detailY + detailH - REROLL_H - 6;
    }

    private void calculateScroll() {
        int listH = getPlayerListHeight();
        int totalContent = RoleRotationCache.getTotalPlayers() * PLAYER_ROW_H;
        maxPlayerListScroll = Math.max(0, totalContent - listH);
        playerListScroll = Mth.clamp(playerListScroll, 0, maxPlayerListScroll);
    }

    private int getPlayerListHeight() {
        return Math.max(48, panelH - 78);
    }

    private int scrollBarX() {
        return leftX + leftW - PAD - 4;
    }

    private int scrollBarY() {
        return leftY + PAD + 28;
    }

    private int scrollBarH() {
        return getPlayerListHeight();
    }

    private int thumbHeight() {
        int h = scrollBarH();
        int content = Math.max(h, RoleRotationCache.getTotalPlayers() * PLAYER_ROW_H);
        return Math.max(18, h * h / content);
    }

    private int thumbTopY() {
        int h = scrollBarH();
        int thumb = thumbHeight();
        return scrollBarY() + (int) ((h - thumb) * (playerListScroll / (double) Math.max(1, maxPlayerListScroll)));
    }

    @Override
    public void tick() {
        super.tick();
        tickCounter++;
        RoleRotationCache.tickTimers(); // 客户端本地倒计时 tick
        updateAutoScroll();
    }

    private void renderOverlayMessageOnScreen(GuiGraphics context, int mouseX, int mouseY, float delta) {
        if (SREClient.areaComponent != null && SREClient.areaComponent.mapDisplayName != null) {
            var mapInfo = Component
                    .translatable("message.tip.map_name", Component
                            .translatable(SREClient.areaComponent.mapDisplayName))
                    .withStyle(ChatFormatting.WHITE);
            context.drawString(font, mapInfo, width - 10 - font.width(mapInfo), 21, 0xffffffff);
        }
        var message = minecraft.gui.overlayMessageString;
        int displaytime = minecraft.gui.overlayMessageTime;
        if (message == null || displaytime <= 0)
            return;
        float f = (float) displaytime - delta;
        int i = (int) (f * 255.0F / 20.0F);
        if (i > 255) {
            i = 255;
        }

        if (i > 8) {
            int j;
            if (minecraft.gui.animateOverlayMessageColor) {
                j = Mth.hsvToArgb(f / 50.0F, 0.7F, 0.6F, i);
            } else {
                j = ARGB32.color(i, -1);
            }
            int x = width;
            int y = 5;
            int twidth = font.width(message);
            {
                context.drawStringWithBackdrop(font, message, (x - twidth) / 2, y, twidth, j);
            }
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        computeLayout();
        calculateScroll();
        hoveredCardIndex = -1;
        hoveredDetailIndex = -1;
        hoveredPlayerIndex = -1;

        drawTitleBar(g);
        drawPanel(g, leftX, leftY, leftW, panelH);
        drawPanel(g, rightX, rightY, rightW, panelH);
        drawPlayerList(g, mouseX, mouseY);
        drawTurnInfo(g);
        drawRoleArea(g, mouseX, mouseY);
        drawFooter(g);
        drawAutoScrollToggle(g, mouseX, mouseY);
        drawConfirmButton(g, mouseX, mouseY);
        drawRerollButton(g, mouseX, mouseY);

        renderPlayerRoleTooltip(g, mouseX, mouseY);

        renderOverlayMessageOnScreen(g, mouseX, mouseY, partialTick);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float delta) {
        g.fillGradient(0, 0, width, height, BG_TOP, BG_BOTTOM);
        g.fillGradient(0, 0, width, 34, 0xAA000000, 0x22000000);
    }

    private void drawTitleBar(GuiGraphics g) {
        Component shownTitle;
        if (RoleRotationCache.isHideSelectedRoles()) {
            shownTitle = Component.translatable("gui.sre.role_rotation.dark_title").withStyle(ChatFormatting.GOLD);
        } else if (RoleRotationCache.isRerollEnabled()) {
            shownTitle = Component.translatable("gui.sre.role_rotation.reroll_title").withStyle(ChatFormatting.GOLD);
        } else {
            shownTitle = title;
        }
        g.drawString(font, shownTitle, PAD, 10, GOLD, false);
        // 显示当前轮次，而不是“当前玩家序号”
        Component turn = Component.translatable("gui.sre.role_rotation.current_round",
                RoleRotationCache.getCurrentRoundIndex());
        g.drawString(font, turn, width - PAD - font.width(turn), 10, TEXT, false);
        // 轮选期间服务端给所有人挂了禁言效果（见 RotationVoiceMute）：标题栏常驻提示，
        // 免得玩家以为自己的麦克风坏了——动作栏提示只闪一次，很容易被错过
        if (minecraft != null && minecraft.player != null
                && minecraft.player.hasEffect(ModEffects.VOICE_SILENCE)) {
            Component muted = Component.translatable("gui.sre.role_rotation.voice_muted");
            int mutedX = width - PAD - font.width(turn) - 12 - font.width(muted);
            // 窗口太窄时宁可不画，也不去压到左边的标题
            if (mutedX > PAD + font.width(shownTitle) + 8) {
                g.drawString(font, muted, mutedX, 10, RED, false);
            }
        }
    }

    private void drawPanel(GuiGraphics g, int x, int y, int w, int h) {
        g.fillGradient(x, y, x + w, y + h, PANEL_BG_TOP, PANEL_BG_BOTTOM);
        g.renderOutline(x, y, w, h, BORDER);
        g.fill(x + 1, y + 1, x + w - 1, y + 2, SRETheme.withAlpha(SRETheme.BRASS_BRIGHT, 0x33));
    }

    private void drawPlayerList(GuiGraphics g, int mouseX, int mouseY) {
        int x = leftX + PAD;
        int y = leftY + PAD + 28;
        int w = leftW - PAD * 2;
        int h = getPlayerListHeight();

        Component listTitle = Component.translatable("gui.sre.role_rotation.player_list");
        g.drawString(font, listTitle, x, leftY + PAD, TEXT, false);

        List<Map.Entry<UUID, Integer>> players = getSortedPlayers();

        // 获取本轮参与的玩家 UUID 集合
        Set<UUID> roundPlayers = RoleRotationCache.getRoundCandidates().keySet();

        // 有滚动条时右侧留出滚动条命中区，避免悬停/点击与拖动冲突
        int hoverZoneW = maxPlayerListScroll > 0 ? w - 6 : w;
        g.enableScissor(x, y, x + w, y + h);
        int drawY = y - playerListScroll;
        for (int i = 0; i < players.size(); i++) {
            Map.Entry<UUID, Integer> entry = players.get(i);
            UUID uuid = entry.getKey();
            int rowY = drawY + i * PLAYER_ROW_H;
            if (rowY + PLAYER_ROW_H < y || rowY > y + h) {
                continue;
            }
            boolean rowHover = inside(mouseX, mouseY, x, rowY, hoverZoneW, PLAYER_ROW_H);
            if (rowHover) {
                hoveredPlayerIndex = i;
            }
            // 高亮：该玩家正在本轮选择中
            boolean inThisRound = roundPlayers.contains(uuid);
            int bg = inThisRound ? 0x552A5A42 : SRETheme.withAlpha(SRETheme.SURFACE_TOP_SOFT, 0x33);
            int bgBottom = SRETheme.withAlpha(SRETheme.SCROLL_TRACK, 0x33);
            if (rowHover) {
                bg = 0x553A2E12;
                bgBottom = 0x44302010;
            }
            g.fillGradient(x, rowY, x + w, rowY + PLAYER_ROW_H - 3, bg, bgBottom);
            g.renderOutline(x, rowY, w, PLAYER_ROW_H - 3, rowHover ? GOLD : (inThisRound ? GREEN : SRETheme.withAlpha(SRETheme.CARD_BORDER, 0x66)));
            if (rowHover) {
                g.fill(x, rowY + 1, x + 3, rowY + PLAYER_ROW_H - 3, GOLD);
            }

            String index = "#" + entry.getValue();
            g.drawString(font, index, x + 6, rowY + 8, rowHover ? GOLD : (inThisRound ? GREEN : MUTED), false);
            // 手动确认模式下，标记已确认的玩家
            if (RoleRotationCache.getConfirmedPlayers().contains(uuid)) {
                g.drawString(font, "✔", x + 32, rowY + 8, GREEN, false);
            }

            Component roleName = selectedRoleText(uuid);
            int roleColor = roleName.getStyle().getColor() != null ? roleName.getStyle().getColor().getValue() : BLUE;
            if (rowHover && getConcreteRoleAtRow(i) != null) {
                roleColor = GOLD;
            }
            g.drawString(font, trim(roleName.getString(), Math.max(30, w - 104)), x + w - 58, rowY + 8, roleColor,
                    false);
        }
        g.disableScissor();

        if (maxPlayerListScroll > 0) {
            int barX = scrollBarX();
            int barY = scrollBarY();
            int barH = scrollBarH();
            int thumbH = thumbHeight();
            int thumbY = thumbTopY();
            g.fill(barX, barY, barX + 3, barY + barH, SRETheme.withAlpha(SRETheme.SURFACE_TOP_SOFT, 0x66));
            g.fill(barX, thumbY, barX + 3, thumbY + thumbH, GOLD);
        }
    }

    private Component selectedRoleText(UUID uuid) {
        String rolePath = RoleRotationCache.getSelectedRoles().get(uuid);
        if (rolePath == null) {
            return Component.literal("?").withStyle(ChatFormatting.DARK_GRAY);
        }
        if (RoleRotationCache.isHideSelectedRoles()) {
            return Component.translatable("gui.sre.role_rotation.picked_hidden").withStyle(ChatFormatting.DARK_GRAY);
        }
        if (RoleRotationCache.getRandomChoosers().contains(uuid)) {
            return Component.translatable("gui.sre.role_rotation.random").withStyle(ChatFormatting.GOLD);
        }
        SRERole role = getRoleByPath(rolePath);
        if (role == null) {
            return Component.literal(rolePath).withStyle(ChatFormatting.AQUA);
        }
        if (role.isFlag("inner.role_rotation.hidden")) {
            return Component.translatable("gui.sre.role_rotation.random").withStyle(ChatFormatting.GOLD);
        }
        int factionColor = getFactionColor(role);
        return RoleUtils.getRoleName(role).withStyle(style -> style.withColor(factionColor));
    }

    private int getFactionColor(SRERole role) {
        // 阵营 → 颜色 的唯一来源：RoleTeam（不再在本类维护一份 if-else 映射）
        io.wifi.starrailexpress.api.RoleTeam team = io.wifi.starrailexpress.api.RoleTeam.of(role);
        return team != null ? team.color() : BLUE;
    }
    private int getRoleDisplayColor(SRERole role) {
        if (role.isNeutralForKiller())
            return 0xFFAA44CC;
        // 其余沿用职业自身颜色（不改为阵营色）
        return role.getColor() | 0xFF000000;
    }

    private List<Map.Entry<UUID, Integer>> getSortedPlayers() {
        List<Map.Entry<UUID, Integer>> players = new ArrayList<>(RoleRotationCache.getRotationOrder().entrySet());
        players.sort(Comparator.comparingInt(Map.Entry::getValue));
        return players;
    }

    // 该行是否显示“具体职业”（已选、非随机、非隐藏且能解析出 SRERole）
    private SRERole getConcreteRoleAtRow(int row) {
        if (RoleRotationCache.isHideSelectedRoles())
            return null;
        List<Map.Entry<UUID, Integer>> players = getSortedPlayers();
        if (row < 0 || row >= players.size())
            return null;
        UUID uuid = players.get(row).getKey();
        String rolePath = RoleRotationCache.getSelectedRoles().get(uuid);
        if (rolePath == null)
            return null;
        if (RoleRotationCache.getRandomChoosers().contains(uuid))
            return null;
        SRERole role = getRoleByPath(rolePath);
        if (role == null || role.isFlag("inner.role_rotation.hidden"))
            return null;
        return role;
    }

    private void renderPlayerRoleTooltip(GuiGraphics g, int mouseX, int mouseY) {
        if (scrolling || hoveredPlayerIndex < 0)
            return;
        SRERole role = getConcreteRoleAtRow(hoveredPlayerIndex);
        if (role == null)
            return;
        List<FormattedCharSequence> lines = new ArrayList<>();
        lines.add(RoleUtils.getRoleName(role).copy()
                .withStyle(style -> style.withBold(true).withColor(role.getColor() | 0xFF000000))
                .getVisualOrderText());
        // font.split 保留翻译文本自身的格式，并把 \n 作为换行、超长行自动折行
        lines.addAll(font.split(IntroMarkup.readable(RoleUtils.getRoleSimpleDescription(role), role), TOOLTIP_W));
        g.renderTooltip(font, lines, mouseX, mouseY);
    }

    private void drawTurnInfo(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null)
            return;
        int x = rightX + PAD;
        int y = rightY + PAD;

        // 个人剩余时间或确认倒计时
        int seconds = RoleRotationCache.getDisplaySeconds();
        int color = seconds <= 10 ? (tickCounter % 20 < 10 ? RED : 0xFFFFA0A0) : seconds <= 30 ? 0xFFFFAA33 : BLUE;
        String time = String.format("%d:%02d", Math.max(0, seconds) / 60, Math.max(0, seconds) % 60);
        Component timer = Component.literal(time).withStyle(style -> style.withColor(color).withBold(true));
        g.drawString(font, timer, x, y, color, false);

        if (!RoleRotationCache.isSelecting()) {
            Component phase = Component.translatable("gui.sre.role_rotation.adjust_phase");
            g.drawString(font, phase, x + 54, y, TEXT, false);
        }

        // 显示玩家自己的序号（靠右）
        int myIndex = RoleRotationCache.getMyRotationIndex();
        if (myIndex > 0) {
            Component mine = Component.translatable("gui.sre.role_rotation.your_index", myIndex)
                    .withStyle(ChatFormatting.AQUA);
            int textW = font.width(mine);
            g.drawString(font, mine, rightX + rightW - PAD - textW, y, BLUE, false);
        }
    }

    private void drawRoleArea(GuiGraphics g, int mouseX, int mouseY) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null)
            return;
        UUID myUuid = mc.player.getUUID();
        boolean hasSelected = RoleRotationCache.getSelectedRoles().containsKey(myUuid);
        boolean isMyTurn = RoleRotationCache.isMyTurn();
        boolean canChoose = isMyTurn && !hasSelected && RoleRotationCache.isSelecting();

        // 自己不在本轮且未选择 → 等待画面
        if (!isMyTurn && !hasSelected) {
            drawWaitingText(g);
            return;
        }

        // 获取自己的候选职业列表
        List<String> myCandidates = RoleRotationCache.getMyCandidates();

        // 已选完职业 → 只显示详情
        if (hasSelected) {
            String selectedPath = RoleRotationCache.getSelectedRoles().get(myUuid);
            hoveredDetailIndex = detailIndexForSelected(selectedPath, myCandidates);
            drawDetail(g, selectedPath, myCandidates);
            return;
        }

        // 绘制 3 个候选卡片 + 随机卡片
        for (int i = 0; i < 4; i++) {
            int x = detailX + i * (cardW + GAP);
            boolean hover = canChoose && inside(mouseX, mouseY, x, cardY, cardW, CARD_H);
            if (hover) {
                hoveredCardIndex = i;
                hoveredDetailIndex = i;
            }
            drawRoleCard(g, x, cardY, cardW, CARD_H, i, myCandidates, hover, canChoose);
        }

        // 悬停预览详情
        String selectedPath = null;
        drawDetail(g, selectedPath, myCandidates);
    }

    private void drawRoleCard(GuiGraphics g, int x, int y, int w, int h, int index, List<String> candidates,
            boolean hover, boolean enabled) {
        int border = hover ? GOLD : SRETheme.CARD_BORDER;
        int top = hover ? 0xFF2B2112 : SRETheme.SURFACE_TOP_SOFT;
        int bottom = hover ? 0xFF112536 : SRETheme.SURFACE_BOTTOM_ALT;
        g.fillGradient(x, y, x + w, y + h, top, bottom);
        g.renderOutline(x, y, w, h, border);
        g.fill(x + 1, y + 1, x + w - 1, y + 3, hover ? GOLD : SRETheme.withAlpha(SRETheme.BRASS_BRIGHT, 0x33));

        if (index == 3) {
            drawRandomCard(g, x, y, w, h, enabled);
            return;
        }
        if (index >= candidates.size()) {
            drawEmptyCard(g, x, y, w, h);
            return;
        }
        SRERole role = getRoleByPath(candidates.get(index));
        if (role == null) {
            drawCenteredWrapped(g, Component.literal(candidates.get(index)), x + 8, y + 32, w - 16, 0xFFFFFFFF);
            return;
        }
        int roleColor = getRoleDisplayColor(role);
        g.fill(x + 8, y + 14, x + w - 8, y + 34, (roleColor & 0x00FFFFFF) | 0x66000000);
        // 职业名沿用统一默认色；阵营色只在阵营文本（getRoleFactionText → RoleTeam）上体现
        int nameColor = 0xFFFFFFFF;
        g.drawCenteredString(font, trim(RoleUtils.getRoleName(role).getString(), w - 16), x + w / 2, y + 20,
                nameColor);
        Component faction = getRoleFactionText(role);
        g.drawCenteredString(font, trim(faction.getString(), w - 16), x + w / 2, y + 48,
                faction.getStyle().getColor() != null ? faction.getStyle().getColor().getValue() : TEXT);
        Component hint = Component.translatable("gui.sre.role_rotation.click_to_select");
        g.drawCenteredString(font, trim(hint.getString(), w - 16), x + w / 2, y + h - 18,
                enabled ? GREEN : MUTED);
    }

    private void drawRandomCard(GuiGraphics g, int x, int y, int w, int h, boolean enabled) {
        g.fill(x + 8, y + 14, x + w - 8, y + 34, SRETheme.withAlpha(SRETheme.GOLD, 0x55));
        g.drawCenteredString(font, Component.translatable("gui.sre.role_rotation.random"), x + w / 2, y + 20, GOLD);
        g.drawCenteredString(font, "?", x + w / 2, y + 49, GOLD);
        Component hint = Component.translatable("gui.sre.role_rotation.click_to_random");
        g.drawCenteredString(font, trim(hint.getString(), w - 16), x + w / 2, y + h - 18,
                enabled ? GOLD : MUTED);
    }

    private void drawEmptyCard(GuiGraphics g, int x, int y, int w, int h) {
        g.drawCenteredString(font, "-", x + w / 2, y + h / 2 - 4, MUTED);
    }

    private void drawDetail(GuiGraphics g, String selectedPath, List<String> candidates) {
        g.fillGradient(detailX, detailY, detailX + detailW, detailY + detailH, SRETheme.withAlpha(SRETheme.SURFACE_TOP_SOFT, 0xAA), SRETheme.withAlpha(SRETheme.SURFACE_BOTTOM_ALT, 0xAA));
        g.renderOutline(detailX, detailY, detailW, detailH, SRETheme.CARD_BORDER);

        SRERole role = null;
        if (hoveredDetailIndex >= 0 && hoveredDetailIndex < 3 && hoveredDetailIndex < candidates.size()) {
            role = getRoleByPath(candidates.get(hoveredDetailIndex));
        } else if (selectedPath != null) {
            role = getRoleByPath(selectedPath);
        }

        if (role == null) {
            Component text = hoveredDetailIndex == 3
                    ? Component.translatable("gui.sre.role_rotation.random")
                    : Component.translatable("gui.sre.role_rotation.waiting");
            g.drawCenteredString(font, text, detailX + detailW / 2, detailY + detailH / 2 - 4,
                    hoveredDetailIndex == 3 ? GOLD : MUTED);
            return;
        }

        int x = detailX + PAD;
        int y = detailY + PAD;
        int roleColor = getRoleDisplayColor(role);
        Component name = RoleUtils.getRoleName(role).withStyle(style -> style.withColor(roleColor).withBold(true));
        g.drawString(font, name, x, y, roleColor | 0xFF000000, false);
        Component faction = getRoleFactionText(role);
        g.drawString(font, faction, detailX + detailW - PAD - font.width(faction), y,
                faction.getStyle().getColor() != null ? faction.getStyle().getColor().getValue() : TEXT, false);

        int textY = y + 18;
        int wrapW = detailW - PAD * 2;
        List<FormattedCharSequence> lines = getRoleIntroLines(role, wrapW);
        int visible = Math.max(1, (detailY + detailH - PAD - textY) / DETAIL_LINE_H);
        for (int i = 0; i < visible && i < lines.size(); i++) {
            g.drawString(font, lines.get(i), x, textY + i * DETAIL_LINE_H, 0xFFFFF4DC, false);
        }
    }

    private List<FormattedCharSequence> getRoleIntroLines(SRERole role, int wrapW) {
        return font.split(IntroMarkup.readable(RoleUtils.getRoleSimpleDescription(role), role), wrapW);
    }

    private int detailIndexForSelected(String selectedPath, List<String> candidates) {
        for (int i = 0; i < Math.min(3, candidates.size()); i++) {
            if (selectedPath.equals(candidates.get(i)))
                return i;
        }
        return RoleRotationCache.getRandomChoosers().contains(Minecraft.getInstance().player.getUUID()) ? 3 : -1;
    }

    private void drawFooter(GuiGraphics g) {
        Component hint = Component.translatable("gui.sre.role_rotation.scroll_hint").withStyle(ChatFormatting.GRAY);
        g.drawCenteredString(font, hint, width / 2, height - 12, MUTED);
    }

    // ---------- 底部"自动滚动"开关（写入客户端配置） ----------
    private void drawAutoScrollToggle(GuiGraphics g, int mouseX, int mouseY) {
        boolean enabled = SREClientConfig.instance().roleRotationAutoScroll;
        boolean hover = inside(mouseX, mouseY, autoToggleX, autoToggleY, autoToggleW, AUTO_TOGGLE_H);
        g.fillGradient(autoToggleX, autoToggleY, autoToggleX + autoToggleW, autoToggleY + AUTO_TOGGLE_H,
                hover ? 0x553A2E12 : SRETheme.withAlpha(SRETheme.SURFACE_TOP_SOFT, 0x33), hover ? 0x44112536 : SRETheme.withAlpha(SRETheme.SURFACE_BOTTOM_ALT, 0x22));
        g.renderOutline(autoToggleX, autoToggleY, autoToggleW, AUTO_TOGGLE_H,
                hover ? GOLD : (enabled ? SRETheme.withAlpha(SRETheme.CARD_BORDER, 0x66) : 0x443B2F1E));
        Component label = Component.translatable(enabled
                ? "gui.sre.role_rotation.auto_scroll_on"
                : "gui.sre.role_rotation.auto_scroll_off");
        g.drawCenteredString(font, label, autoToggleX + autoToggleW / 2,
                autoToggleY + AUTO_TOGGLE_H / 2 - 4, enabled ? GREEN : MUTED);
    }

    // 点击自动滚动开关：切换并保存到客户端配置
    private void toggleAutoScroll() {
        SREClientConfig config = SREClientConfig.instance();
        config.roleRotationAutoScroll = !config.roleRotationAutoScroll;
        SREClientConfig.HANDLER.save();
        if (!config.roleRotationAutoScroll) {
            autoScrolling = false;
            cancelAutoScroll();
        }
    }

    // ---------- 最终确认按钮（手动确认模式） ----------
    private boolean isConfirmStageActive() {
        return !RoleRotationCache.isSelecting()
                && RoleRotationCache.getConfirmCountdown() > 0
                && RoleRotationCache.isConfirmRequired();
    }

    private boolean isConfirmButtonClickable() {
        return isConfirmStageActive() && !RoleRotationCache.isLocalPlayerConfirmed();
    }

    private void drawConfirmButton(GuiGraphics g, int mouseX, int mouseY) {
        if (!isConfirmStageActive())
            return;
        boolean confirmed = RoleRotationCache.isLocalPlayerConfirmed();
        boolean hover = !confirmed && inside(mouseX, mouseY, confirmX, confirmY, CONFIRM_W, CONFIRM_H);
        g.fillGradient(confirmX, confirmY, confirmX + CONFIRM_W, confirmY + CONFIRM_H,
                hover ? 0xFF3A2E12 : SRETheme.withAlpha(SRETheme.SURFACE_TOP_SOFT, 0xE0), hover ? 0xFF112536 : SRETheme.withAlpha(SRETheme.SURFACE_BOTTOM_ALT, 0xE0));
        g.renderOutline(confirmX, confirmY, CONFIRM_W, CONFIRM_H,
                hover ? GOLD : (confirmed ? SRETheme.withAlpha(SRETheme.CARD_BORDER, 0x66) : BORDER));
        g.fill(confirmX + 1, confirmY + 1, confirmX + CONFIRM_W - 1, confirmY + 3,
                hover ? GOLD : SRETheme.withAlpha(SRETheme.BRASS_BRIGHT, 0x33));
        Component label = Component.translatable(confirmed
                ? "gui.sre.role_rotation.confirm_waiting"
                : "gui.sre.role_rotation.confirm_ready");
        g.drawCenteredString(font, label, confirmX + CONFIRM_W / 2, confirmY + CONFIRM_H / 2 - 4,
                confirmed ? MUTED : TEXT);
    }

    private boolean isRerollButtonVisible() {
        return RoleRotationCache.isRerollEnabled() && canChooseNow();
    }

    private boolean isRerollButtonClickable() {
        return isRerollButtonVisible() && RoleRotationCache.getMyRemainingRerolls() > 0;
    }

    private void drawRerollButton(GuiGraphics g, int mouseX, int mouseY) {
        if (!isRerollButtonVisible())
            return;
        int remaining = RoleRotationCache.getMyRemainingRerolls();
        int used = RoleRotationCache.getMyUsedRerolls();
        boolean canClick = remaining > 0;
        boolean hover = canClick && inside(mouseX, mouseY, rerollX, rerollY, REROLL_W, REROLL_H);
        g.fillGradient(rerollX, rerollY, rerollX + REROLL_W, rerollY + REROLL_H,
                hover ? 0xFF472318 : SRETheme.withAlpha(SRETheme.SURFACE_TOP_SOFT, 0xE0),
                hover ? 0xFF28120B : SRETheme.withAlpha(SRETheme.SURFACE_BOTTOM_ALT, 0xE0));
        g.renderOutline(rerollX, rerollY, REROLL_W, REROLL_H,
                hover ? GOLD : (canClick ? RED : SRETheme.withAlpha(SRETheme.CARD_BORDER, 0x66)));
        Component label = Component.translatable("gui.sre.role_rotation.reroll_button", remaining);
        g.drawCenteredString(font, label, rerollX + REROLL_W / 2, rerollY + REROLL_H / 2 - 4,
                canClick ? TEXT : MUTED);
        if (used > 0) {
            Component penaltyHint = Component.translatable("gui.sre.role_rotation.reroll_penalty_count", used)
                    .withStyle(ChatFormatting.RED);
            g.drawString(font, penaltyHint, rerollX - font.width(penaltyHint) - 8, rerollY + 7, RED, false);
        }
    }

    private void drawCenteredWrapped(GuiGraphics g, Component text, int x, int y, int w, int color) {
        List<FormattedCharSequence> lines = font.split(text, w);
        for (int i = 0; i < Math.min(3, lines.size()); i++) {
            g.drawCenteredString(font, lines.get(i), x + w / 2, y + i * font.lineHeight, color);
        }
    }

    private void drawWaitingText(GuiGraphics g) {
        Component waiting = Component.translatable("gui.sre.role_rotation.wait_for_others");
        int textW = font.width(waiting);
        int availW = rightW - PAD * 2;
        float scale = Math.min(1.0f, (float) availW / Math.max(1, textW));
        int centerX = rightX + rightW / 2;
        int centerY = rightY + panelH / 2;
        g.pose().pushPose();
        g.pose().translate(centerX, centerY, 0);
        g.pose().scale(scale, scale, 1.0f);
        g.drawCenteredString(font, waiting, 0, -font.lineHeight / 2, TEXT);
        g.pose().popPose();
    }

    private Component getRoleFactionText(SRERole role) {
        // 阵营 → 名称 + 颜色，完全由 RoleTeam 决定
        io.wifi.starrailexpress.api.RoleTeam team = io.wifi.starrailexpress.api.RoleTeam.of(role);
        return team != null ? team.displayName() : Component.literal("Unknown").withStyle(ChatFormatting.GRAY);
    }

    private void updateAutoScroll() {
        if (!SREClientConfig.instance().roleRotationAutoScroll) {
            autoScrolling = false;
            return;
        }
        int anchor = computeAnchorRow();
        if (anchor != lastAutoScrollRow) {
            lastAutoScrollRow = anchor;
            autoScrolling = anchor >= 0;
            if (anchor >= 0) {
                int listH = scrollBarH();
                int rowTop = anchor * PLAYER_ROW_H;
                int rowBottom = rowTop + PLAYER_ROW_H;
                int margin = PLAYER_ROW_H;
                if (rowTop < playerListScroll + margin) {
                    autoScrollTarget = Math.max(0, rowTop - margin);
                } else if (rowBottom > playerListScroll + listH - margin) {
                    autoScrollTarget = Math.min(maxPlayerListScroll, rowBottom + margin - listH);
                } else {
                    autoScrollTarget = playerListScroll;
                }
            }
        }
        if (!autoScrolling)
            return;
        int diff = autoScrollTarget - playerListScroll;
        if (diff == 0) {
            autoScrolling = false;
            return;
        }
        int step = Math.min(60, Math.max(1, (int) Math.ceil(Math.abs(diff) * 0.25)));
        playerListScroll = Mth.clamp(playerListScroll + Integer.signum(diff) * step, 0, maxPlayerListScroll);
        if (playerListScroll == autoScrollTarget) {
            autoScrolling = false;
        }
    }

    // 当前“选择进度”锚点：本轮按轮换顺序第一个尚未选择的玩家行号
    private int computeAnchorRow() {
        if (!RoleRotationCache.isSelecting())
            return -1;
        List<Map.Entry<UUID, Integer>> players = getSortedPlayers();
        Set<UUID> roundPlayers = RoleRotationCache.getRoundCandidates().keySet();
        for (int i = 0; i < players.size(); i++) {
            UUID uuid = players.get(i).getKey();
            if (roundPlayers.contains(uuid) && !RoleRotationCache.getSelectedRoles().containsKey(uuid)) {
                return i;
            }
        }
        return -1;
    }

    private void cancelAutoScroll() {
        autoScrolling = false;
        lastAutoScrollRow = computeAnchorRow();
    }

    private boolean handleScrollBarClick(double mouseX, double mouseY) {
        if (maxPlayerListScroll <= 0)
            return false;
        int barX = scrollBarX();
        int barY = scrollBarY();
        int barH = scrollBarH();
        if (mouseX < barX - 2 || mouseX > barX + 5 || mouseY < barY || mouseY > barY + barH)
            return false;
        int thumb = thumbHeight();
        int thumbY = thumbTopY();
        if (mouseY >= thumbY && mouseY <= thumbY + thumb) {
            scrolling = true;
            scrollBarClickOffset = mouseY - thumbY;
        } else {
            int trackLen = barH - thumb;
            if (trackLen > 0) {
                double ratio = Mth.clamp((mouseY - barY - thumb / 2.0) / trackLen, 0.0, 1.0);
                playerListScroll = (int) Math.round(ratio * maxPlayerListScroll);
            }
        }
        cancelAutoScroll();
        return true;
    }

    private void playClickSound() {
        this.minecraft.getSoundManager().play(
                SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            if (inside(mouseX, mouseY, autoToggleX, autoToggleY, autoToggleW, AUTO_TOGGLE_H)) {
                playClickSound();
                toggleAutoScroll();
                return true;
            }
            if (isConfirmButtonClickable()
                    && inside(mouseX, mouseY, confirmX, confirmY, CONFIRM_W, CONFIRM_H)) {
                playClickSound();
                ClientPlayNetworking.send(new RoleRotationConfirmC2SPacket());
                return true;
            }
            if (isRerollButtonClickable()
                    && inside(mouseX, mouseY, rerollX, rerollY, REROLL_W, REROLL_H)) {
                playClickSound();
                ClientPlayNetworking.send(new RoleRotationRerollC2SPacket());
                return true;
            }
            if (handleScrollBarClick(mouseX, mouseY))
                return true;
            if (hoveredPlayerIndex >= 0) {
                SRERole role = getConcreteRoleAtRow(hoveredPlayerIndex);
                if (role != null) {
                    playClickSound();
                    Minecraft mc = Minecraft.getInstance();
                    mc.setScreen(new RoleIntroduceScreen(this, role));
                    return true;
                }
            }
            if (hoveredCardIndex >= 0 && canChooseNow()) {
                playClickSound();
                ClientPlayNetworking.send(new RoleRotationSelectC2SPacket(hoveredCardIndex));
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private boolean canChooseNow() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null
                && RoleRotationCache.isSelecting()
                && RoleRotationCache.isMyTurn()
                && !RoleRotationCache.getSelectedRoles().containsKey(mc.player.getUUID());
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (inside(mouseX, mouseY, leftX, leftY, leftW, panelH) && maxPlayerListScroll > 0) {
            cancelAutoScroll();
            playerListScroll = Mth.clamp(playerListScroll - (int) Math.signum(scrollY) * PLAYER_ROW_H, 0,
                    maxPlayerListScroll);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dx, double dy) {
        if (scrolling) {
            int barY = scrollBarY();
            int barH = scrollBarH();
            int thumb = thumbHeight();
            int trackLen = barH - thumb;
            if (trackLen > 0) {
                double pos = Mth.clamp(mouseY - barY - scrollBarClickOffset, 0.0, trackLen);
                playerListScroll = (int) Math.round(pos / trackLen * maxPlayerListScroll);
            }
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (scrolling) {
            scrolling = false;
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == 256) {
            minecraft.setScreen(new WithParentScreenPauseScreen(this, true));
            return true;
        }
        if (NoellesrolesClient.roleIntroClientBind.matches(keyCode, scanCode)) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player != null) {
                String rolePath = RoleRotationCache.getSelectedRoles().get(mc.player.getUUID());
                SRERole role = getRoleByPath(rolePath);
                if (role != null) {
                    mc.setScreen(new RoleIntroduceScreen(this, role));
                } else {
                    if (SREClient.areaComponent != null && SREClient.areaComponent.areasSettings != null)
                        mc.setScreen(new RoleIntroduceScreen(this, SREClient.areaComponent.areasSettings));
                }
            }
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    public void updateData() {
        calculateScroll();
    }

    /**
     * 由职业 id 取「界面上要展示的职业」。
     *
     * <p>候选卡片、左侧已选列表、悬停提示与简介都走这里，因此统一套用展示替身：
     * 迷航者在这套界面上完全按船长展示（职业名、颜色、阵营、简介都与普通船长一致）。
     */
    private SRERole getRoleByPath(String path) {
        return RoleDisplayDisguise.display(resolveRole(path));
    }

    /** 由职业 id 取真实职业（不做展示替身转换）。 */
    private SRERole resolveRole(String path) {
        if (path == null || path.isBlank())
            return null;
        ResourceLocation id = ResourceLocation.tryParse(path);
        if (id != null) {
            SRERole role = TMMRoles.ROLES.get(id);
            if (role != null)
                return role;
        }
        for (var role : TMMRoles.ROLES.entrySet()) {
            if (role.getKey().getPath().equals(path))
                return role.getValue();
        }
        return null;
    }

    private String trim(String value, int maxWidth) {
        return font.plainSubstrByWidth(value, Math.max(4, maxWidth));
    }

    private static boolean inside(double mouseX, double mouseY, int x, int y, int w, int h) {
        return mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
    }
}