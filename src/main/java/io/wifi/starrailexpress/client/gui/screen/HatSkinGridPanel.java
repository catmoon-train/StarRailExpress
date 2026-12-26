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
import io.wifi.starrailexpress.client.util.ClientSkinFavorites;
import io.wifi.starrailexpress.cca.SREPlayerSkinsComponent;
import io.wifi.starrailexpress.client.gui.anim.GuiAnim;
import io.wifi.starrailexpress.util.ItemSkinManager;
import io.wifi.starrailexpress.util.ItemSkin3dRegistry;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * 帽子皮肤网格面板（复古列车风格）。
 * <p>
 * 以卡片网格形式展示皮肤系统中类型为 {@code "hat"} 的所有皮肤。
 * 支持平滑滚动、悬停放大、选中高亮与未解锁置灰。
 * 配色遵循 docs/ui_style.md：深棕背景 + 金色描边 + 米色文字。
 */
@Environment(EnvType.CLIENT)
public class HatSkinGridPanel extends AbstractWidget {
    private static final int CARD_WIDTH = 64;
    private static final int CARD_HEIGHT = 74;
    private static final int CARD_GAP = 6;
    private static final int PADDING = 6;

    /** 帽子物品的命名空间（附属模组将帽子模组物品注册为皮肤） */
    private static final String HAT_ITEM_NAMESPACE = "hats";

    // 复古列车主题色
    private static final int PANEL_BG = SRETheme.withAlpha(SRETheme.SURFACE_TOP_SOFT, 0x80);
    private static final int PANEL_BORDER = SRETheme.withAlpha(SRETheme.BORDER, 0x55);
    private static final int CARD_BG = SRETheme.withAlpha(SRETheme.SURFACE_TOP_SOFT, 0xB0);
    private static final int CARD_BG_HOVER = 0xB02A1A08;
    private static final int CARD_BG_EQUIPPED = 0xB02A2010;
    private static final int CARD_BG_LOCKED = 0xB0140E08;
    private static final int CARD_BORDER_LOCKED = 0xFF3A3020;
    private static final int TEXT_NAME = 0xFFE8C88A;
    private static final int TEXT_EQUIPPED = SRETheme.GOLD;
    private static final int TEXT_EQUIP = SRETheme.GOLD_DIM;
    private static final int TEXT_LOCKED = 0xFF5A5340;
    private static final int TEXT_EMPTY = SRETheme.MUTED;
    private static final int SCROLL_TRACK = SRETheme.withAlpha(SRETheme.SURFACE_TOP_SOFT, 0x33);
    private static final int SCROLL_THUMB = SRETheme.withAlpha(SRETheme.BORDER, 0xAA);
    private static final int SCROLL_THUMB_HL = SRETheme.withAlpha(SRETheme.GOLD, 0xAA);

    private final SREPlayerSkinsComponent skinsComponent;
    private final String skinType;
    private final Consumer<String> onHatSelected;
    private final List<HatCard> cards = new ArrayList<>();

    private String equippedHat = "default";
    private float scroll = 0f;
    private float targetScroll = 0f;
    private float contentHeight = 0f;
    /** 由父界面每帧注入的帧间隔（秒），保证全界面动画使用同一时间步 */
    private float frameDelta = 0.016f;
    private boolean draggingScrollbar = false;
    /** 当前搜索词（已归一化），用于重建时复用 */
    private String searchQuery = "";
    /** 是否只显示 3D 皮肤（由父界面的筛选按钮控制） */
    private boolean only3d = false;
    private ItemSkinManager.QualityColor qualityFilter;

    public void setFrameDelta(float frameDelta) {
        this.frameDelta = frameDelta;
    }

    public HatSkinGridPanel(int x, int y, int width, int height,
            SREPlayerSkinsComponent skinsComponent, Consumer<String> onHatSelected, String searchFilter) {
        this(x, y, width, height, skinsComponent, "hat", onHatSelected, searchFilter);
    }

    public HatSkinGridPanel(int x, int y, int width, int height,
            SREPlayerSkinsComponent skinsComponent, String skinType,
            Consumer<String> onHatSelected, String searchFilter) {
        this(x, y, width, height, skinsComponent, skinType, onHatSelected, searchFilter, false);
    }

    /**
     * @param only3d 是否只显示 3D（Geo）皮肤
     */
    public HatSkinGridPanel(int x, int y, int width, int height,
            SREPlayerSkinsComponent skinsComponent, String skinType,
            Consumer<String> onHatSelected, String searchFilter, boolean only3d) {
        super(x, y, width, height, Component.empty());
        this.skinsComponent = skinsComponent;
        this.skinType = skinType == null || skinType.isBlank() ? "hat" : skinType;
        this.onHatSelected = onHatSelected;
        rebuild(searchFilter, only3d);
    }

    /** 重新收集帽子皮肤数据（刷新或装备变化后调用） */
    public final void rebuild() {
        rebuild("");
    }

    public final void rebuild(String filter) {
        rebuild(filter, only3d);
    }

    /**
     * 重建卡片列表。
     * <p>
     * 过滤顺序：先按「仅显示 3D 皮肤」筛掉非 3D 条目，再按搜索匹配度排序。
     * 排序规则（关键，修「搜中文/拼音不先出对应皮肤」的问题）：
     * <ol>
     *   <li>有搜索词时<b>按匹配分从高到低</b>排；</li>
     *   <li>分数相同时未解锁的沉底，再按皮肤 ID 保证顺序稳定；</li>
     *   <li>没有搜索词时匹配分恒为 0，等价于原来的「未解锁沉底 + 字典序」。</li>
     * </ol>
     * 「未装备 / 随机」两张伪卡片不参与搜索过滤，始终钉在最前面。
     */
    public final void rebuild(String filter, boolean only3d) {
        rebuild(filter, only3d, qualityFilter);
    }

    /** 搜索、3D 与品质条件可同时生效；null 表示全部品质。 */
    public final void rebuild(String filter, boolean only3d, ItemSkinManager.QualityColor quality) {
        String nextQuery = ItemSkinSearch.normalize(filter);
        boolean changed = !nextQuery.equals(searchQuery) || this.only3d != only3d || qualityFilter != quality;
        this.qualityFilter = quality;
        cards.clear();
        this.only3d = only3d;
        this.searchQuery = nextQuery;
        this.equippedHat = skinsComponent.getEquippedSkin(skinType);

        cards.add(new HatCard("default", null, 0xFF9AA0AA, true));
        // 「随机」：每局开局由服务端在已拥有的皮肤里重抽一次（见
        // SREPlayerSkinsComponent#rollAllRandomSkins）。以前只有列表式
        // SkinSelectionList 有这个条目，网格式的帽子 / 饰品 / 音乐盒 /
        // 随从 / MVP 因此无法选随机，这里补齐，让所有皮肤类型都支持。
        cards.add(new HatCard(ItemSkinManager.RANDOM_SKIN, null, SRETheme.GOLD, true));

        Map<String, ItemSkinManager.Skin> hatSkins = ItemSkinManager.getSkins(skinType);
        List<Map.Entry<String, ItemSkinManager.Skin>> sorted = new ArrayList<>(hatSkins.entrySet());
        // 先按「匹配分高 → 收藏优先 → 未解锁沉底 → 皮肤 ID」排一次
        sorted.sort(Comparator
                .comparingInt((Map.Entry<String, ItemSkinManager.Skin> e) -> -scoreOf(e.getKey()))
                .thenComparing(e -> !isFavorite(e.getKey()))
                .thenComparing(e -> !isUnlocked(e.getKey()))
                .thenComparing(Map.Entry::getKey));
        for (Map.Entry<String, ItemSkinManager.Skin> entry : sorted) {
            String name = entry.getKey();
            // 「随机」是伪皮肤，不参与普通卡片列表（上面已单独加过）
            if ("default".equals(name) || ItemSkinManager.isRandomSkin(name)) {
                continue;
            }
            // 「仅显示 3D 皮肤」筛选
            if (only3d && !is3dSkin(name)) {
                continue;
            }
            if (quality != null && (entry.getValue() == null || entry.getValue().getColor() != quality.getColor())) {
                continue;
            }
            // 搜索过滤：匹配分 0 表示不命中（输入为空时恒为满分，不过滤）
            if (!searchQuery.isEmpty() && scoreOf(name) <= ItemSkinSearch.SCORE_NONE) {
                continue;
            }
            Item item = iconFor(name);
            int color = entry.getValue() != null ? entry.getValue().getColor() : 0xFFFFFFFF;
            cards.add(new HatCard(name, new ItemStack(item), color, isUnlocked(name)));
        }

        int columns = columns();
        contentHeight = PADDING * 2f + (float) Math.ceil(cards.size() / (double) columns) * (CARD_HEIGHT + CARD_GAP);
        if (changed) {
            draggingScrollbar = false;
            targetScroll = 0;
            scroll = 0;
        } else {
            targetScroll = Mth.clamp(targetScroll, 0, maxScroll());
            scroll = Mth.clamp(scroll, 0, maxScroll());
        }
    }

    /** 当前皮肤名对应的匹配分（按中文名 / 拼音 / 首字母 / ID 综合打分）。 */
    private int scoreOf(String skinName) {
        if (searchQuery.isEmpty()) {
            return ItemSkinSearch.SCORE_EXACT;
        }
        return ItemSkinSearch.score(searchQuery, displayNameOf(skinName), skinName);
    }

    private boolean isFavorite(String skinName) {
        return ClientSkinFavorites.isFavorite(skinType, skinName);
    }

    private boolean isUnlocked(String skinName) {
        return "default".equals(skinName) || skinsComponent.isSkinUnlockedForItemType(skinType, skinName);
    }

    /**
     * 该皮肤是否走了 3D（Geo）模型。
     * <p>
     * 判定来源见 {@link ItemSkin3dRegistry}：内容模组显式登记优先，
     * 资源探测（{@code assets/*}{@code /geo/**.geo.json}）兜底。
     */
    private boolean is3dSkin(String skinName) {
        return ItemSkin3dRegistry.is3d(skinType, skinName);
    }

    /**
     * 皮肤的显示名（搜索与卡片标题共用同一套翻译键）。
     * <p>
     * 伪皮肤（未装备 / 随机）返回空串，避免「无帽子」这类字样被搜索命中。
     */
    private Component displayNameOf(String skinName) {
        if (skinName == null || "default".equals(skinName) || ItemSkinManager.isRandomSkin(skinName)) {
            return Component.empty();
        }
        return Component.translatableWithFallback(
                "screen.sre.skins." + skinType + "." + skinName.toLowerCase(java.util.Locale.ROOT) + ".name",
                formatSkinName(skinName));
    }

    /** {@code xinglan_revolver} → {@code Xinglan Revolver}（缺翻译时的兜底显示名）。 */
    private static String formatSkinName(String raw) {
        StringBuilder result = new StringBuilder();
        for (String part : raw.split("[_\\-]")) {
            if (!part.isEmpty()) {
                result.append(Character.toUpperCase(part.charAt(0)))
                        .append(part.substring(1).toLowerCase()).append(' ');
            }
        }
        return result.toString().trim();
    }

    /** 当前卡片列表（只读快照，供父界面统计与调试使用）。 */
    public List<String> visibleSkinNames() {
        List<String> names = new ArrayList<>(cards.size());
        for (HatCard card : cards) {
            names.add(card.skinName);
        }
        return names;
    }

    /** 当前类型下总共登记了多少个 3D 皮肤（不受搜索词影响）。 */
    public int total3dSkins() {
        int count = 0;
        for (String name : ItemSkinManager.getSkins(skinType).keySet()) {
            if ("default".equals(name) || ItemSkinManager.isRandomSkin(name)) {
                continue;
            }
            if (is3dSkin(name)) {
                count++;
            }
        }
        return count;
    }

    /** 当前是否处于「仅显示 3D 皮肤」模式。 */
    public boolean isOnly3d() {
        return only3d;
    }

    /**
     * 卡片图标：帽子 / 饰品用各自模组注册的物品，
     * 音乐盒没有对应物品，统一用唱片机图标。
     */
    private Item iconFor(String skinName) {
        if (ItemSkinManager.SkinTypes.MUSIC_BOX.equals(skinType)) {
            return Items.JUKEBOX;
        }
        // 随从：用其载体物品（GeckoLib GeoItem，itemskins:pet_<id>）渲染本体模型，
        // 效果与帽子 / 背饰一致；找不到对应载体物品时回退到「缰绳」图标。
        if (ItemSkinManager.SkinTypes.PET.equals(skinType)) {
            return BuiltInRegistries.ITEM
                    .getOptional(ResourceLocation.fromNamespaceAndPath("itemskins", "pet_" + skinName))
                    .orElse(Items.LEAD);
        }
        if (ItemSkinManager.SkinTypes.MVP_ANIMATION.equals(skinType)) return Items.DRAGON_HEAD;
        String namespace = "hat".equals(skinType) ? HAT_ITEM_NAMESPACE : "sre_cosmetics";
        Item fallback = "hat".equals(skinType) ? Items.LEATHER_HELMET : Items.LEATHER;
        return BuiltInRegistries.ITEM
                .getOptional(ResourceLocation.fromNamespaceAndPath(namespace, skinName))
                .orElse(fallback);
    }

    private int columns() {
        return Math.max(1, (this.width - PADDING * 2 + CARD_GAP) / (CARD_WIDTH + CARD_GAP));
    }

    private float maxScroll() {
        return Math.max(0f, contentHeight - this.height);
    }

    public String getEquippedHat() {
        return equippedHat;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (!this.isMouseOver(mouseX, mouseY)) {
            return false;
        }
        targetScroll = Mth.clamp(targetScroll - (float) scrollY * 28f, 0, maxScroll());
        return true;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0 || !this.isMouseOver(mouseX, mouseY)) {
            return false;
        }
        // 检查是否点击了滚动条
        if (maxScroll() > 0) {
            int barWidth = 4;
            int trackX = getX() + width - barWidth - 3;
            int barHeight = Math.max(18, (int) (height * (height / contentHeight)));
            int barY = getY() + (int) ((height - barHeight) * (scroll / maxScroll()));
            if (mouseX >= trackX && mouseX <= trackX + barWidth && mouseY >= barY && mouseY <= barY + barHeight) {
                draggingScrollbar = true;
                return true;
            }
        }
        int index = cardIndexAt(mouseX, mouseY);
        if (index < 0) {
            return false;
        }
        HatCard card = cards.get(index);
        int starX = cardX(index) + CARD_WIDTH - SkinFavoriteStar.SIZE - 2;
        int starY = cardY(index) + 2;
        if (ClientSkinFavorites.isFavoriteable(skinType, card.skinName)
                && SkinFavoriteStar.hit(mouseX, mouseY, starX, starY)) {
            boolean nowFav = ClientSkinFavorites.toggleFavorite(skinType, card.skinName);
            SkinFavoriteStar.playToggleSound(nowFav);
            rebuild(searchQuery, only3d, qualityFilter);
            return true;
        }
        if (!card.unlocked) {
            Minecraft.getInstance().getSoundManager().play(
                    net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(SoundEvents.VILLAGER_NO, 1.0f));
            return true;
        }
        Minecraft.getInstance().getSoundManager().play(
                net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0f));
        this.equippedHat = card.skinName;
        if (onHatSelected != null) {
            onHatSelected.accept(card.skinName);
        }
        return true;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (draggingScrollbar && maxScroll() > 0) {
            float scrollPerPx = maxScroll() / (height - Math.max(18, (int) (height * (height / contentHeight))));
            targetScroll = Mth.clamp(targetScroll + (float) dragY * scrollPerPx, 0, maxScroll());
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        draggingScrollbar = false;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    private int cardX(int index) {
        return getX() + PADDING + (index % columns()) * (CARD_WIDTH + CARD_GAP);
    }

    private int cardY(int index) {
        return getY() + PADDING + (index / columns()) * (CARD_HEIGHT + CARD_GAP) - (int) scroll;
    }

    private int cardIndexAt(double mouseX, double mouseY) {
        int columns = columns();
        int localX = (int) mouseX - getX() - PADDING;
        int localY = (int) mouseY - getY() - PADDING + (int) scroll;
        if (localX < 0 || localY < 0) {
            return -1;
        }
        int col = localX / (CARD_WIDTH + CARD_GAP);
        int row = localY / (CARD_HEIGHT + CARD_GAP);
        if (col >= columns) {
            return -1;
        }
        int inCardX = localX % (CARD_WIDTH + CARD_GAP);
        int inCardY = localY % (CARD_HEIGHT + CARD_GAP);
        if (inCardX >= CARD_WIDTH || inCardY >= CARD_HEIGHT) {
            return -1;
        }
        int index = row * columns + col;
        return index >= 0 && index < cards.size() ? index : -1;
    }

    private HatCard cardAt(double mouseX, double mouseY) {
        int index = cardIndexAt(mouseX, mouseY);
        return index >= 0 ? cards.get(index) : null;
    }

    @Override
    protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        float dt = this.frameDelta;
        scroll = GuiAnim.approach(scroll, targetScroll, 14f, dt);

        // 面板背景（复古棕色）
        graphics.fillGradient(getX(), getY(), getX() + width, getY() + height, PANEL_BG, PANEL_BG);
        graphics.fill(getX(), getY(), getX() + width, getY() + 1, PANEL_BORDER);
        graphics.fill(getX(), getY() + height - 1, getX() + width, getY() + height, PANEL_BORDER);

        // 只有「未装备」一张卡时说明该类型没有任何皮肤，显示空提示。
        // 「随机」卡也常驻，所以要按「有没有真实皮肤」判断，不能只看 cards.size()。
        boolean hasRealSkin = cards.stream().anyMatch(c -> !"default".equals(c.skinName)
                && !ItemSkinManager.isRandomSkin(c.skinName));
        if (!hasRealSkin) {
            String emptyKey = ItemSkinManager.SkinTypes.MUSIC_BOX.equals(skinType)
                    ? "screen.sre.skins.music_box_empty"
                    : ItemSkinManager.SkinTypes.MVP_ANIMATION.equals(skinType)
                    ? "screen.sre.skins.mvp_animation_empty" : "screen.sre.skins.hat_empty";
            Component hint = Component.translatable(emptyKey);
            graphics.drawCenteredString(Minecraft.getInstance().font, hint,
                    getX() + width / 2, getY() + height / 2 - 4, TEXT_EMPTY);
        }

        graphics.enableScissor(getX(), getY() + 1, getX() + width, getY() + height - 1);
        HatCard hovered = this.isMouseOver(mouseX, mouseY) ? cardAt(mouseX, mouseY) : null;
        for (int i = 0; i < cards.size(); i++) {
            int cxPos = cardX(i);
            int cyPos = cardY(i);
            if (cyPos + CARD_HEIGHT < getY() || cyPos > getY() + height) {
                continue;
            }
            HatCard card = cards.get(i);
            boolean starHovered = hovered == card
                    && ClientSkinFavorites.isFavoriteable(skinType, card.skinName)
                    && SkinFavoriteStar.hit(mouseX, mouseY,
                            cxPos + CARD_WIDTH - SkinFavoriteStar.SIZE - 2, cyPos + 2);
            renderCard(graphics, card, cxPos, cyPos, card == hovered, starHovered, dt);
        }
        graphics.disableScissor();

        // 复古金色滚动条
        if (maxScroll() > 0) {
            int barWidth = 4;
            int trackX = getX() + width - barWidth - 3;
            int barHeight = Math.max(18, (int) (height * (height / contentHeight)));
            int barY = getY() + (int) ((height - barHeight) * (scroll / maxScroll()));
            graphics.fill(trackX, getY(), trackX + barWidth, getY() + height, SCROLL_TRACK);
            boolean hoverScroll = mouseX >= trackX && mouseX <= trackX + barWidth
                    && mouseY >= barY && mouseY <= barY + barHeight;
            int thumbColor = hoverScroll ? SCROLL_THUMB_HL : SCROLL_THUMB;
            graphics.fill(trackX, barY, trackX + barWidth, barY + barHeight, thumbColor);
        }
    }

    private void renderCard(GuiGraphics graphics, HatCard card, int x, int y,
            boolean hovered, boolean starHovered, float dt) {
        card.hover = GuiAnim.toggle(card.hover, hovered && card.unlocked, 16f, dt);
        boolean equipped = card.skinName.equals(equippedHat);
        card.equipPulse = GuiAnim.toggle(card.equipPulse, equipped, 12f, dt);

        // 悬停轻微放大
        float scale = 1f + card.hover * 0.06f;
        int cx = x + CARD_WIDTH / 2;
        int cy = y + CARD_HEIGHT / 2;

        graphics.pose().pushPose();
        graphics.pose().translate(cx, cy, 0);
        graphics.pose().scale(scale, scale, 1f);
        graphics.pose().translate(-cx, -cy, 0);

        int baseColor = !card.unlocked ? CARD_BG_LOCKED : CARD_BG;
        baseColor = GuiAnim.blend(baseColor, CARD_BG_HOVER, card.hover);
        baseColor = GuiAnim.blend(baseColor, CARD_BG_EQUIPPED, card.equipPulse * 0.5f);
        graphics.fill(x, y, x + CARD_WIDTH, y + CARD_HEIGHT, baseColor);

        // 品质色描边
        int borderColor = card.unlocked ? card.qualityColor : CARD_BORDER_LOCKED;
        int borderAlpha = 0x50 + (int) (card.hover * 0x60) + (int) (card.equipPulse * 0x40);
        borderColor = GuiAnim.withAlpha(borderColor, Math.min(255, borderAlpha));
        graphics.fill(x, y, x + CARD_WIDTH, y + 1, borderColor);
        graphics.fill(x, y + CARD_HEIGHT - 1, x + CARD_WIDTH, y + CARD_HEIGHT, borderColor);
        graphics.fill(x, y, x + 1, y + CARD_HEIGHT, borderColor);
        graphics.fill(x + CARD_WIDTH - 1, y, x + CARD_WIDTH, y + CARD_HEIGHT, borderColor);

        // 图标
        var font = Minecraft.getInstance().font;
        if (card.icon != null && !card.icon.isEmpty()) {
            int iconSize = 32;
            int iconX = cx - iconSize / 2;
            int iconY = y + 8;
            graphics.pose().pushPose();
            graphics.pose().translate(iconX, iconY, 0);
            graphics.pose().scale(2f, 2f, 1f);
            if (!card.unlocked) {
                graphics.setColor(0.35f, 0.32f, 0.28f, 1f);
            }
            graphics.renderFakeItem(card.icon, 0, 0);
            graphics.setColor(1f, 1f, 1f, 1f);
            graphics.pose().popPose();
        } else {
            Component none = Component.literal("\u2205");
            graphics.drawCenteredString(font, none, cx, y + 16,
                    card.unlocked ? TEXT_EMPTY : TEXT_LOCKED);
        }

        // 在图标与颜色复位后绘制星标，避免锁定置灰压暗金色星标
        if (ClientSkinFavorites.isFavoriteable(skinType, card.skinName)) {
            SkinFavoriteStar.render(graphics, font,
                    x + CARD_WIDTH - SkinFavoriteStar.SIZE - 2, y + 2,
                    isFavorite(card.skinName), starHovered);
        }

        // 名称
        Component name = card.displayName();
        int nameColor = !card.unlocked ? TEXT_LOCKED : (equipped ? TEXT_EQUIPPED : TEXT_NAME);
        graphics.drawCenteredString(font, font.plainSubstrByWidth(name.getString(), CARD_WIDTH - 8),
                cx, y + CARD_HEIGHT - 26, nameColor);

        // 状态行
        Component status;
        int statusColor;
        if (!card.unlocked) {
            status = Component.translatable("screen.sre.skins.locked_short");
            statusColor = TEXT_LOCKED;
        } else if (equipped) {
            status = Component.translatable("screen.sre.skins.equipped_short");
            statusColor = TEXT_EQUIPPED;
        } else {
            status = Component.translatable("screen.sre.skins.equip_short");
            statusColor = TEXT_EQUIP;
        }
        graphics.drawCenteredString(font, status, cx, y + CARD_HEIGHT - 14, statusColor);

        graphics.pose().popPose();
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
    }

    /** 单顶帽子卡片的数据 */
    private final class HatCard {
        final String skinName;
        final ItemStack icon;
        final int qualityColor;
        final boolean unlocked;
        float hover = 0f;
        float equipPulse = 0f;

        HatCard(String skinName, ItemStack icon, int qualityColor, boolean unlocked) {
            this.skinName = skinName;
            this.icon = icon;
            this.qualityColor = qualityColor;
            this.unlocked = unlocked;
        }

        Component displayName() {
            // 「随机」：显示图标位留空（画骰子符号），名称走通用翻译键。
            if (ItemSkinManager.isRandomSkin(skinName)) {
                return Component.translatableWithFallback("screen.sre.skins.random", "Random");
            }
            if ("default".equals(skinName)) {
                String noneKey = switch (skinType) {
                    case "backpack" -> "screen.sre.skins.no_backpack";
                    case "hand_accessory" -> "screen.sre.skins.no_hand";
                    case "music_box" -> "screen.sre.skins.no_music_box";
                    case "pet" -> "screen.sre.skins.no_pet";
                    case "mvp_animation" -> "screen.sre.skins.no_mvp_animation";
                    default -> "screen.sre.skins.no_hat";
                };
                return Component.translatable(noneKey);
            }
            // 与搜索用的显示名共用同一实现，保证「看到的名字」和「搜得到」一致
            return HatSkinGridPanel.this.displayNameOf(skinName);
        }
    }
}
