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

import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.client.gui.anim.GuiAnim;
import io.wifi.starrailexpress.client.util.ClientSkinFavorites;
import io.wifi.starrailexpress.cca.SREPlayerSkinsComponent;
import io.wifi.starrailexpress.content.item.SkinableItem;
import io.wifi.starrailexpress.index.SREDataComponentTypes;
import io.wifi.starrailexpress.util.ItemSkinManager;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * 皮肤选择列表（复古列车风格）。
 * <p>
 * 遵循 docs/ui_style.md 配色：深棕背景 + 金色/米色文字 + 棕褐色描边。
 */
public class SkinSelectionList extends ObjectSelectionList<SkinSelectionList.SkinEntry> {
    public static final int ENTRY_HEIGHT = 54;
    public static final int ENTRY_PADDING = 4;
    public static final int SCROLLBAR_WIDTH = 7;

    public final SkinManagementScreen parentScreen;
    private final String itemTypeName;
    private final ItemStack itemType;

    private final SREPlayerSkinsComponent skinsComponent;
    private final List<String> availableSkins = new ArrayList<>();
    private final Consumer<String> onSkinSelected;

    // 复古列车主题色
    private static final int BACKGROUND_COLOR = SRETheme.withAlpha(SRETheme.SURFACE_TOP_SOFT, 0x80);
    private static final int BORDER_COLOR = SRETheme.withAlpha(SRETheme.BORDER, 0x55);
    private static final int ENTRY_BG = SRETheme.withAlpha(SRETheme.SURFACE_TOP_SOFT, 0x99);
    private static final int ENTRY_BG_HOVER = 0x992A1A08;
    private static final int ENTRY_BG_SELECTED = 0xB0202010;
    private static final int ENTRY_BORDER = SRETheme.withAlpha(SRETheme.BORDER, 0x40);
    private static final int ENTRY_BORDER_HOVER = SRETheme.GOLD;
    private static final int TEXT_COLOR = SRETheme.BODY;
    private static final int TEXT_SELECTED = SRETheme.TEXT;
    private static final int TEXT_SECONDARY_COLOR = SRETheme.MUTED;
    private static final int TEXT_LOCKED = 0xFF5A5340;

    private boolean draggingScrollbar = false;
    private String searchFilter;

    /** 是否只显示 3D（Geo）皮肤；由父界面的筛选按钮下发 */
    private boolean only3d = false;
    private ItemSkinManager.QualityColor qualityFilter;
    /** 当前列表项的皮肤类型（列表页签 = 物品 id 的 path） */
    private String skinTypeName = "";
    /** 当前搜索词（已归一化），供排序与过滤共用 */
    private String searchQuery = "";
    /** Suffix appended when a string is truncated. */
    private static final String ELLIPSIS = "...";

    public SkinSelectionList(SkinManagementScreen parentScreen, Minecraft mc,
            int x, int width, int height, int y, ItemStack itemType,
            SREPlayerSkinsComponent skinsComponent, Consumer<String> onSkinSelected,
            String searchFilter) {
        this(parentScreen, mc, x, width, height, y, itemType, skinsComponent, onSkinSelected,
                searchFilter, false);
    }

    /**
     * @param only3d 是否只显示 3D（Geo）皮肤
     */
    public SkinSelectionList(SkinManagementScreen parentScreen, Minecraft mc,
            int x, int width, int height, int y, ItemStack itemType,
            SREPlayerSkinsComponent skinsComponent, Consumer<String> onSkinSelected,
            String searchFilter, boolean only3d) {
        super(mc, width, height, y, ENTRY_HEIGHT);
        this.setX(x);

        this.parentScreen = parentScreen;
        this.itemType = itemType;
        this.itemTypeName = getItemTypeName(itemType);
        this.skinsComponent = skinsComponent;
        this.onSkinSelected = onSkinSelected;
        this.searchFilter = searchFilter != null ? searchFilter.toLowerCase(java.util.Locale.ROOT) : "";
        this.skinTypeName = skinTypeOf(itemType);
        collectAvailableSkins();
        rebuild(this.searchFilter, only3d);
    }

    /**
     * 物品 → 皮肤类型名（用于 3D 判定）。
     * <p>
     * 优先用 {@link ItemSkinManager#getItemSkinType(Item)}（弓/弩这类原版物品
     * 已显式登记），否则退回物品 id 的 path —— 与翻译键用的是同一个键，
     * 保证「名字键」和「3D 判定键」不会错位。
     */
    private static String skinTypeOf(ItemStack stack) {
        Item item = stack.getItem();
        String registered = ItemSkinManager.getItemSkinType(item);
        if (registered != null) {
            return registered;
        }
        var rl = BuiltInRegistries.ITEM.getKey(item);
        return rl == null ? "" : rl.getPath();
    }

    /** 兼容旧调用：保留当前 3D 筛选状态。 */
    public void rebuild(String filter) {
        rebuild(filter, only3d);
    }

    /**
     * 按关键词重筛已收集的皮肤，不重建控件，搜索框可以保持焦点。
     * <p>
     * 关键词会同时比对「本地化中文名 / 全拼 / 拼音首字母 / 皮肤 ID」，
     * 并<b>按匹配度排序</b>（原来是只按 ID 子串过滤，所以搜中文或拼音
     * 要么命中不到、要么把对应皮肤排到很后面）。
     */
    public void rebuild(String filter, boolean only3d) {
        rebuild(filter, only3d, qualityFilter);
    }

    /** 搜索、3D 与品质条件可同时生效；null 表示全部品质。 */
    public void rebuild(String filter, boolean only3d, ItemSkinManager.QualityColor quality) {
        String nextQuery = ItemSkinSearch.normalize(filter);
        boolean changed = !nextQuery.equals(searchQuery) || this.only3d != only3d || qualityFilter != quality;
        this.qualityFilter = quality;
        this.searchFilter = filter != null ? filter.toLowerCase(java.util.Locale.ROOT) : "";
        this.searchQuery = nextQuery;
        this.only3d = only3d;
        clearEntries();
        for (String skinName : availableSkins) {
            // 「仅显示 3D 皮肤」筛选：刀 / 弓 / 手铐 / 左轮 / 手雷 / 信件都是列表页签，
            // 必须在这里同样过滤，否则勾选按钮对它们完全没反应
            if (only3d && !is3dSkin(skinName)) {
                continue;
            }
            ItemSkinManager.Skin skin = ItemSkinManager.getSkinFromName(skinTypeName, skinName);
            if (quality != null && (skin == null || skin.getColor() != quality.getColor())) {
                continue;
            }
            // 搜索过滤：匹配分 0 表示不命中（输入为空时不过滤）
            if (!searchQuery.isEmpty() && scoreOf(skinName) <= ItemSkinSearch.SCORE_NONE) {
                continue;
            }
            this.addEntry(new SkinEntry(skinName));
        }
        children().sort((o1, o2) -> {
            // 有搜索词时先按匹配度排：搜什么先出什么
            if (!searchQuery.isEmpty()) {
                int s1 = scoreOf(o1.skinName);
                int s2 = scoreOf(o2.skinName);
                if (s1 != s2) {
                    return Integer.compare(s2, s1);
                }
            }
            int favCmp = ClientSkinFavorites.compareFavoriteFirst(
                    isFavorite(o1.skinName), isFavorite(o2.skinName));
            if (favCmp != 0) {
                return favCmp;
            }
            if (o1.isUnlocked != o2.isUnlocked) {
                return o1.isUnlocked ? -1 : 1;
            }
            var qColors = ItemSkinManager.QualityColor.values();
            for (ItemSkinManager.QualityColor qColor : qColors) {
                if (o1.skinColor == qColor.getColor()) {
                    return o2.skinColor == qColor.getColor() ? 0 : -1;
                } else if (o2.skinColor == qColor.getColor()) {
                    return 1;
                }
            }
            return 0;
        });
        // 「未装备」固定第一位，「随机」固定第二位（不参与排序与搜索过滤）
        this.children().addFirst(new SkinEntry("default"));
        this.children().add(1, new SkinEntry(ItemSkinManager.RANDOM_SKIN));
        if (changed) {
            draggingScrollbar = false;
            setScrollAmount(0);
        }
    }
    private boolean isFavorite(String skinName) {
        return ClientSkinFavorites.isFavorite(skinTypeName, skinName);
    }

    /**
     * 该皮肤是否走了 3D（Geo）模型。
     * <p>
     * 判定来源见 {@link io.wifi.starrailexpress.util.ItemSkin3dRegistry}：
     * 内容模组显式登记优先，{@code assets/*}{@code /geo/**.geo.json} 资源探测兜底。
     */
    private boolean is3dSkin(String skinName) {
        return io.wifi.starrailexpress.util.ItemSkin3dRegistry.is3d(skinTypeName, skinName);
    }

    /**
     * 皮肤名的匹配分：中文名 / 全拼 / 首字母 / ID 综合打分。
     * <p>
     * 走的是和网格板（{@code HatSkinGridPanel}）同一套 {@link ItemSkinSearch}，
     * 保证两种列表页的搜索行为一致。
     */
    private int scoreOf(String skinName) {
        if (searchQuery.isEmpty()) {
            return ItemSkinSearch.SCORE_EXACT;
        }
        return ItemSkinSearch.score(searchQuery,
                Component.translatableWithFallback(nameKeyOf(skinName), formatSkinName(skinName)),
                skinName);
    }

    /** 皮肤名对应的本地化键（与 {@code SkinEntry.render} 里用的完全一致）。 */
    private String nameKeyOf(String skinName) {
        var rl = ResourceLocation.tryParse(itemTypeName);
        String itemTypeKey = (rl != null) ? rl.getPath() : itemTypeName;
        return "screen.sre.skins." + itemTypeKey + "." + skinName.toLowerCase(java.util.Locale.ROOT) + ".name";
    }

    /** {@code xinglan_revolver} → {@code Xinglan Revolver}（缺翻译时的兜底显示名）。 */
    private static String formatSkinName(String skinName) {
        String[] parts = skinName.split("[_\\-]");
        StringBuilder result = new StringBuilder();
        for (String part : parts) {
            if (!part.isEmpty()) {
                result.append(Character.toUpperCase(part.charAt(0)))
                        .append(part.substring(1).toLowerCase())
                        .append(' ');
            }
        }
        return result.toString().trim();
    }

    private String getItemTypeName(ItemStack itemStack) {
        Item item = itemStack.getItem();
        return BuiltInRegistries.ITEM.getKey(item).toString();
    }

    private void collectAvailableSkins() {
        availableSkins.clear();
        var unlockedSkins = skinsComponent.getUnlockedSkinsForItemType(itemTypeName);
        for (var entry : unlockedSkins.entrySet()) {
            availableSkins.add(entry.getKey());
        }
        // 支持不能继承 SkinableItem 的原版物品（弓、弩）
        String skinType = ItemSkinManager.getItemSkinType(itemType.getItem());
        if (skinType != null) {
            var allSkins = ItemSkinManager.getSkins(skinType);
            if (allSkins != null) {
                for (String skinName : allSkins.keySet()) {
                    if (!availableSkins.contains(skinName)) {
                        availableSkins.add(skinName);
                    }
                }
            }
        }
    }

    // ─── Ellipsis helper ─────────────────────────────────────────────────────────

    private static Component ellipsis(Component text, int maxWidth) {
        Font font = Minecraft.getInstance().font;
        if (font.width(text) <= maxWidth)
            return text;

        String raw = text.getString();
        String suffix = ELLIPSIS;
        int suffixW = font.width(suffix);
        int budget = maxWidth - suffixW;
        if (budget <= 0)
            return Component.literal(suffix);

        int lo = 0, hi = raw.length();
        while (lo < hi) {
            int mid = (lo + hi + 1) / 2;
            if (font.width(raw.substring(0, mid)) <= budget)
                lo = mid;
            else
                hi = mid - 1;
        }
        return Component.literal(raw.substring(0, lo) + suffix);
    }

    // ─── ObjectSelectionList overrides ───────────────────────────────────────────

    @Override
    protected int getScrollbarPosition() {
        return this.getX() + this.width - SCROLLBAR_WIDTH - 2;
    }

    @Override
    public int getRowWidth() {
        return this.width - SCROLLBAR_WIDTH - 10;
    }

    @Override
    protected void renderHeader(GuiGraphics guiGraphics, int i, int j) {
    }

    @Override
    protected void renderListBackground(@NotNull GuiGraphics g) {
        int x0 = this.getX(), y0 = this.getY();
        int x1 = x0 + this.width, y1 = y0 + this.height;
        g.fillGradient(x0, y0, x1, y1, BACKGROUND_COLOR, BACKGROUND_COLOR);
        g.fill(x0, y0, x1, y0 + 1, BORDER_COLOR);
        g.fill(x0, y1 - 1, x1, y1, BORDER_COLOR);
        g.fill(x0, y0, x0 + 1, y1, BORDER_COLOR);
        g.fill(x1 - 1, y0, x1, y1, BORDER_COLOR);
    }

    @Override
    public void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderListBackground(g);
        g.enableScissor(getX() + 1, getY() + 1, getX() + width - 1, getY() + height - 1);
        super.renderWidget(g, mouseX, mouseY, partialTick);
        g.disableScissor();
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (draggingScrollbar) {
            double scrollAmount = getMaxScroll();
            if (scrollAmount > 0) {
                double trackH = height - 6;
                double thumbH = Math.max(18, (int) (height * (height / (double) (getMaxPosition() + height))));
                double scrollPerPx = scrollAmount / (trackH - thumbH);
                setScrollAmount(getScrollAmount() + dragY * scrollPerPx);
            }
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && getMaxScroll() > 0) {
            int trackX = getScrollbarPosition() + 1;
            int trackW = SCROLLBAR_WIDTH - 2;
            double thumbH = Math.max(18, (int) (height * (height / (double) (getMaxPosition() + height))));
            double thumbY = getY() + (height - thumbH) * (getScrollAmount() / (double) getMaxScroll());
            if (mouseX >= trackX && mouseX <= trackX + trackW
                    && mouseY >= thumbY && mouseY <= thumbY + thumbH) {
                draggingScrollbar = true;
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        draggingScrollbar = false;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    public void refresh() {
        collectAvailableSkins();
        rebuild(this.searchFilter);
    }

    // ═══════════════════════════════════════════════════════════════════════════════
    // SkinEntry
    // ═══════════════════════════════════════════════════════════════════════════════

    public class SkinEntry extends ObjectSelectionList.Entry<SkinEntry> {
        public final String skinName;
        public boolean hovered = false;
        public float hoverAnimation = 0f;
        public final int skinColor;
        public final boolean isUnlocked;

        private final boolean hasStar;
        private int starX;
        private int starY;
        private boolean starRendered;
        private String currentSkin;
        public boolean isCurrent = false;

        public SkinEntry(String skinName) {
            this.skinName = skinName;
            this.hasStar = ClientSkinFavorites.isFavoriteable(skinTypeName, skinName);
            int sskinColor = java.awt.Color.WHITE.getRGB();
            if (ItemSkinManager.isRandomSkin(skinName)) {
                // 「随机」用金色区别于「未装备」
                sskinColor = SRETheme.GOLD;
            } else {
                // 支持不能继承 SkinableItem 的原版物品（弓、弩）
                String skinType = ItemSkinManager.getItemSkinType(itemType.getItem());
                if (skinType != null) {
                    var skin = ItemSkinManager.Skin.fromString(skinType, skinName);
                    if (skin != null)
                        sskinColor = skin.getColor();
                }
            }
            this.skinColor = sskinColor;
            // 「随机」恒可选：未拥有任何皮肤时开局会回退到未装备
            this.isUnlocked = skinName.equals("default") || ItemSkinManager.isRandomSkin(skinName)
                    || skinsComponent.isSkinUnlockedForItemType(itemTypeName, skinName);
            updateCurrentSkin();
        }

        private void updateCurrentSkin() {
            this.currentSkin = skinsComponent.getEquippedSkin(itemTypeName);
            this.isCurrent = skinName.equals(currentSkin);
        }

        @Override
        public void render(GuiGraphics guiGraphics, int index, int y, int x,
                int entryWidth, int entryHeight,
                int mouseX, int mouseY, boolean hovered, float partialTick) {
            this.hovered = hovered;
            float dt = GuiAnim.currentDelta();
            hoverAnimation = GuiAnim.toggle(hoverAnimation, hovered, 14f, dt);
            if (hoverAnimation < 0.005f) {
                hoverAnimation = 0f;
            }
            updateCurrentSkin();

            renderEntryBackground(guiGraphics, x, y, entryWidth, entryHeight);
            renderSkinIcon(guiGraphics, x, y, entryHeight);
            renderSkinInfo(guiGraphics, x, y, entryWidth, entryHeight);
            renderEquipStatus(guiGraphics, x, y, entryWidth, entryHeight);
            if (hasStar) {
                starX = x + entryWidth - 6 - SkinFavoriteStar.SIZE - 2;
                starY = y + 3;
                starRendered = true;
                SkinFavoriteStar.render(guiGraphics, Minecraft.getInstance().font, starX, starY,
                        isFavorite(skinName), SkinFavoriteStar.hit(mouseX, mouseY, starX, starY));
            } else {
                starRendered = false;
            }
        }

        private void renderEntryBackground(GuiGraphics g, int x, int y, int width, int height) {
            // 复古主题背景色
            int backgroundColor = !isUnlocked ? 0x990A0804
                    : (isCurrent ? ENTRY_BG_SELECTED : ENTRY_BG);
            if (hoverAnimation > 0 && isUnlocked) {
                backgroundColor = blendColors(backgroundColor, ENTRY_BG_HOVER, hoverAnimation);
            }

            g.fill(x + 2, y + 2, x + width - 6, y + height - 2, backgroundColor);

            int borderColor = !isUnlocked ? 0x40302010
                    : (isCurrent ? SRETheme.GOLD : ENTRY_BORDER);
            if (hoverAnimation > 0 && isUnlocked) {
                borderColor = blendColors(borderColor, ENTRY_BORDER_HOVER, hoverAnimation);
            }

            g.fill(x + 2, y + 2, x + width - 6, y + 3, borderColor);
            g.fill(x + 2, y + height - 3, x + width - 6, y + height - 2, borderColor);
            g.fill(x + 2, y + 2, x + 3, y + height - 2, borderColor);
            g.fill(x + width - 7, y + 2, x + width - 6, y + height - 2, borderColor);
        }

        private void renderSkinIcon(GuiGraphics g, int x, int y, int height) {
            int iconSize = height - 16;
            int iconX = x + 8;
            int iconY = y + (height - iconSize) / 2;

            int iconBgColor = skinColor;
            if (isCurrent)
                iconBgColor = blendColors(iconBgColor, SRETheme.GOLD, 0.25f);

            drawRoundedRect(g, iconX, iconY, iconSize, iconSize, 0, iconBgColor);

            int textX = iconX + iconSize / 2 - 8;
            int textY = iconY + iconSize / 2 - 8;
            ItemStack skinedItem = itemType.copy();
            if (!ItemSkinManager.isRandomSkin(this.skinName)) {
                skinedItem.set(SREDataComponentTypes.SKIN, this.skinName);
            }
            g.renderFakeItem(skinedItem, textX, textY);

            // 「随机」叠一个问号，避免和「未装备」图标一模一样
            if (ItemSkinManager.isRandomSkin(this.skinName)) {
                var font = Minecraft.getInstance().font;
                g.drawCenteredString(font, Component.literal("?"), textX + 8, textY + 4, SRETheme.TEXT);
            }

            int borderColor = isCurrent ? SRETheme.GOLD : 0x80FFFFFF;
            drawRoundedRectBorder(g, iconX, iconY, iconSize, iconSize, 0, borderColor);
        }

        private void renderSkinInfo(GuiGraphics g, int x, int y, int width, int height) {
            final int ICON_COLUMN_END = 70;
            final int BUTTON_WIDTH = 60;
            final int BUTTON_GAP = 10;
            final int LOCK_ICON_ZONE = 20;

            int infoX = x + ICON_COLUMN_END;
            int maxTextW = width - ICON_COLUMN_END - BUTTON_WIDTH - BUTTON_GAP - LOCK_ICON_ZONE - 6;
            if (maxTextW < 20) maxTextW = 20;
            int infoY = y + 10;

            String skinLowerName = skinName.toLowerCase();
            var rl = ResourceLocation.tryParse(itemTypeName);
            String itemTypeKey = (rl != null) ? rl.getPath() : itemTypeName;

            Component displayName;
            Component description;
            if (ItemSkinManager.isRandomSkin(this.skinName)) {
                displayName = Component.translatableWithFallback("screen.sre.skins.random", "Random");
                description = Component.translatableWithFallback("screen.sre.skins.random.desc",
                        "A random owned skin each round");
            } else {
                displayName = Component.translatableWithFallback(
                        "screen.sre.skins." + itemTypeKey + "." + skinLowerName + ".name",
                        formatSkinName(skinLowerName));
                description = !isUnlocked
                        ? Component.translatable("screen.sre.skins.locked")
                        : Component.translatableWithFallback(
                                "screen.sre.skins." + itemTypeKey + "." + skinLowerName + ".desc",
                                formatSkinName(skinLowerName));
            }

            Component idText = Component.literal("ID: " + skinName);

            Component nameClipped = ellipsis(displayName, maxTextW);
            Component descClipped = ellipsis(description, maxTextW);
            Component idClipped = ellipsis(idText, maxTextW);

            int nameColor = !isUnlocked ? TEXT_LOCKED
                    : (isCurrent ? TEXT_SELECTED : TEXT_COLOR);
            g.drawString(Minecraft.getInstance().font, nameClipped, infoX, infoY, nameColor, false);

            int descColor = !isUnlocked ? TEXT_LOCKED : TEXT_SECONDARY_COLOR;
            g.drawString(Minecraft.getInstance().font, descClipped, infoX, infoY + 12, descColor, false);

            g.drawString(Minecraft.getInstance().font, idClipped, infoX, infoY + 24, 0xFF6A6048, false);
        }

        private void renderEquipStatus(GuiGraphics g, int x, int y, int width, int height) {
            int buttonWidth = 60;
            int buttonHeight = 20;
            int buttonX = x + width - buttonWidth - 10;
            int buttonY = y + (height - buttonHeight) / 2;

            if (!isUnlocked) {
                int buttonColor = 0x802A1A08;
                drawRoundedRect(g, buttonX, buttonY, buttonWidth, buttonHeight, 0, buttonColor);
                drawRoundedRectBorder(g, buttonX, buttonY, buttonWidth, buttonHeight, 0, SRETheme.CARD_BORDER);

                Component buttonText = Component.translatable("screen.sre.skins.locked_short");
                int textColor = 0xFF8B7B5A;
                int textX = buttonX + buttonWidth / 2 - Minecraft.getInstance().font.width(buttonText) / 2;
                int textY = buttonY + (buttonHeight - 8) / 2;
                g.drawString(Minecraft.getInstance().font, buttonText, textX, textY, textColor, false);

                int lockSize = 10;
                int lockX = buttonX - lockSize - 5;
                int lockY = buttonY + (buttonHeight - lockSize) / 2;
                g.fill(lockX, lockY, lockX + lockSize, lockY + lockSize, SRETheme.CARD_BORDER);
                var lockIcon = Component.literal("\uD83D\uDD12").withStyle(ChatFormatting.GRAY);
                var font = Minecraft.getInstance().font;
                g.drawCenteredString(font, lockIcon,
                        lockX + lockSize / 2, lockY + lockSize / 2 - font.lineHeight / 2, 0xAAAAAA);
                return;
            }

            int buttonColor = isCurrent ? 0x802A1A08 : SRETheme.withAlpha(SRETheme.SURFACE_TOP_SOFT, 0x80);
            if (hovered && !isCurrent) buttonColor = 0x80302010;
            drawRoundedRect(g, buttonX, buttonY, buttonWidth, buttonHeight, 0, buttonColor);

            int borderColor = isCurrent ? SRETheme.GOLD
                    : (hovered && !isCurrent ? SRETheme.GOLD_DIM : SRETheme.CARD_BORDER);
            drawRoundedRectBorder(g, buttonX, buttonY, buttonWidth, buttonHeight, 0, borderColor);

            Component buttonText = isCurrent
                    ? Component.translatable("screen.sre.skins.equipped")
                    : Component.translatable("screen.sre.skins.equip");
            int textColor = isCurrent ? SRETheme.GOLD : SRETheme.TEXT;
            int textX = buttonX + buttonWidth / 2 - Minecraft.getInstance().font.width(buttonText) / 2;
            int textY = buttonY + (buttonHeight - 8) / 2;
            g.drawString(Minecraft.getInstance().font, buttonText, textX, textY, textColor, false);

            if (isCurrent) {
                int checkSize = 10;
                int checkX = buttonX - checkSize - 5;
                int checkY = buttonY + (buttonHeight - checkSize) / 2;
                g.fill(checkX, checkY, checkX + checkSize, checkY + checkSize, SRETheme.GOLD);
                var bingo = Component.literal("\u2714").withStyle(ChatFormatting.WHITE);
                var font = Minecraft.getInstance().font;
                g.drawCenteredString(font, bingo,
                        checkX + checkSize / 2, checkY + checkSize / 2 - font.lineHeight / 2, SRETheme.TEXT);
            }
        }

        private String formatSkinName(String skinName) {
            return SkinSelectionList.formatSkinName(skinName);
        }

        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int button) {
            if (button == 0) {
                if (hasStar && starRendered && SkinFavoriteStar.hit(mouseX, mouseY, starX, starY)) {
                    boolean nowFav = ClientSkinFavorites.toggleFavorite(skinTypeName, skinName);
                    SkinFavoriteStar.playToggleSound(nowFav);
                    double prevScroll = getScrollAmount();
                    rebuild(searchFilter, only3d, qualityFilter);
                    setScrollAmount(Mth.clamp(prevScroll, 0, getMaxScroll()));
                    return true;
                }
                if (!isUnlocked) {
                    Minecraft.getInstance().getSoundManager().play(
                            net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(
                                    net.minecraft.sounds.SoundEvents.VILLAGER_NO, 1.0f));
                    return true;
                }
                Minecraft.getInstance().getSoundManager().play(
                        net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(
                                net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1.0f));
                if (onSkinSelected != null)
                    onSkinSelected.accept(skinName);
                return true;
            }
            return false;
        }

        @Override
        public @NotNull Component getNarration() {
            return Component.translatable("screen.sre.skins.narration",
                    skinName.equals("default")
                            ? Component.translatable("screen.sre.skins.default_skin")
                            : Component.literal(skinName));
        }
    }

    // ─── Drawing utilities ──────────────────────────────────────────────────────

    private static void drawRoundedRect(GuiGraphics g,
            int x, int y, int width, int height, int radius, int color) {
        g.fill(x + radius, y, x + width - radius, y + height, color);
        g.fill(x, y + radius, x + width, y + height - radius, color);
        for (int i = 0; i < radius; i++) {
            int alpha = (int) ((1.0 - (double) i / radius) * ((color >> 24) & 0xFF)) << 24;
            int cornerColor = alpha | (color & 0xFFFFFF);
            g.fill(x + i, y + radius - i, x + radius, y + radius - i, cornerColor);
            g.fill(x + width - radius + i, y + radius - i, x + width - i, y + radius - i, cornerColor);
            g.fill(x + i, y + height - radius + i, x + radius, y + height - radius + i, cornerColor);
            g.fill(x + width - radius + i, y + height - radius + i, x + width - i, y + height - radius + i,
                    cornerColor);
        }
    }

    private static void drawRoundedRectBorder(GuiGraphics g,
            int x, int y, int width, int height, int radius, int color) {
        g.fill(x + radius, y, x + width - radius, y + 1, color);
        g.fill(x + radius, y + height - 1, x + width - radius, y + height, color);
        g.fill(x, y + radius, x + 1, y + height - radius, color);
        g.fill(x + width - 1, y + radius, x + width, y + height - radius, color);
    }

    private static int blendColors(int color1, int color2, float ratio) {
        int a1 = (color1 >> 24) & 0xFF, r1 = (color1 >> 16) & 0xFF,
                g1 = (color1 >> 8) & 0xFF, b1 = color1 & 0xFF;
        int a2 = (color2 >> 24) & 0xFF, r2 = (color2 >> 16) & 0xFF,
                g2 = (color2 >> 8) & 0xFF, b2 = color2 & 0xFF;
        return ((int) (a1 + (a2 - a1) * ratio) << 24)
                | ((int) (r1 + (r2 - r1) * ratio) << 16)
                | ((int) (g1 + (g2 - g1) * ratio) << 8)
                | (int) (b1 + (b2 - b1) * ratio);
    }
}
