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
import org.agmas.noellesroles.client.emote.EmoteSkinPanel;
import org.agmas.noellesroles.emote.EmoteCatalog;
import io.wifi.starrailexpress.cca.SREPlayerSkinsComponent;
import io.wifi.starrailexpress.client.gui.anim.GuiAnim;
import io.wifi.starrailexpress.client.gui.SREPanelStyle;
import io.wifi.starrailexpress.client.hat.ClientHatEquipmentCache;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.network.UpdateNameTagSelectedPayload;
import io.wifi.starrailexpress.network.UpdateSkinSelectedPayload;
import io.wifi.starrailexpress.util.ItemSkinManager;
import net.exmo.sre.nametag.NameTagInventoryComponent;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

/**
 * 皮肤装备界面（复古列车风格重写版）。
 * <p>
 * 遵循 docs/ui_style.md 风格约定：
 * <ul>
 * <li>深棕红渐变背景 + 棕褐色描边 + 金色点缀；</li>
 * <li>左侧纵向滚动分类，中间展示皮肤，右侧搜索、人物预览与筛选；</li>
 * <li>切换分类时保留滚动位置、搜索词与筛选状态；</li>
 * <li>"帽子"页使用 {@link HatSkinGridPanel} 卡片网格；</li>
 * <li>"名片"页使用 {@link NameTagList} 列表选择；</li>
 * <li>所有动画基于真实帧间隔驱动（{@link GuiAnim}）。</li>
 * </ul>
 */
public class SkinManagementScreen extends Screen {

    // ─── 分类标签数据 ────────────────────────────────────────────────────────
    private static final class CategoryTabData {
        public static final String FAVORITES_TAB_ID = "favorites";

        final String id;
        final Component label;
        final Item iconItem;

        CategoryTabData(String id, Component label, Item iconItem) {
            this.id = id;
            this.label = label;
            this.iconItem = iconItem;
        }

        boolean isFavoritesTab() {
            return FAVORITES_TAB_ID.equals(id);
        }

        boolean isHatTab() {
            return "hat".equals(id);
        }

        /** 背部 / 手部饰品走帽子同款网格，皮肤类型由页签 id 决定。 */
        boolean isAccessoryTab() {
            return "backpack".equals(id) || "hand_accessory".equals(id) || "costume".equals(id) || "psycho_armor".equals(id);
        }

        /** 音乐盒同样只是一组可装配的皮肤，复用卡片网格。 */
        boolean isMusicBoxTab() {
            return ItemSkinManager.SkinTypes.MUSIC_BOX.equals(id);
        }

        /** 随从：一组可装配的皮肤，没有图标物品，复用卡片网格。 */
        boolean isPetTab() {
            return ItemSkinManager.SkinTypes.PET.equals(id);
        }

        boolean isMvpAnimationTab() {
            return ItemSkinManager.SkinTypes.MVP_ANIMATION.equals(id);
        }

        boolean isGridTab() {
            return isHatTab() || isAccessoryTab() || isMusicBoxTab() || isPetTab() || isMvpAnimationTab();
        }

        boolean isNameTagTab() {
            return "name_tag".equals(id);
        }
    }

    // ─── 主题色（遵循 ui_style.md 复古列车配色） ──────────────────────────
    private static final int ACCENT = SRETheme.GOLD;        // GOLD 强调色
    private static final int BG_TOP = SRETheme.withAlpha(SRETheme.SURFACE_TOP_SOFT, 0xD8);        // 深棕红（面板上）
    private static final int BG_BOTTOM = SRETheme.withAlpha(SRETheme.SURFACE_BOTTOM, 0xD8);     // 棕黑（面板下）
    private static final int SCREEN_BG_TOP = SRETheme.withAlpha(SRETheme.SCREEN_TOP, 0xF0);  // 全屏背景上
    private static final int SCREEN_BG_BOTTOM = SRETheme.withAlpha(SRETheme.SCREEN_BOTTOM, 0xF0); // 全屏背景下
    private static final int PANEL_BORDER = SRETheme.BORDER;  // 棕褐色描边
    private static final int DECOR_LINE = SRETheme.withAlpha(SRETheme.BRASS_BRIGHT, 0x33);    // 顶部装饰线
    private static final int TEXT_TITLE = SRETheme.TITLE;    // 标题文字 浅米色
    private static final int TEXT_DIM = SRETheme.MUTED;      // 次要文字 土褐色
    private static final int NAME_TAG_COLOR = 0xFFF5DFA8; // 称号色

    private static final int MODEL_SCALE_DIVISOR = 3;

    private final SREPlayerSkinsComponent skinsComponent;
    private final Player player;
    private SkinSelectionList skinList;
    private HatSkinGridPanel hatGrid;
    private FavoriteSkinsPanel favoritePanel;
    private EmoteSkinPanel emotePanel;
    private boolean openEmotes;
    private boolean initialCategoryResolved = false;
    private NameTagList nameTagList;
    private EditBox searchBox;
    private Button backButton;
    private Button refreshButton;

    public Screen parentScreen = null;

    private final List<CategoryTabData> categories = new ArrayList<>();
    private CategoryList categoryList;
    private int selectedCategory = 0;
    private boolean rebuildRequested;
    private String searchFilter = "";
    /** 「仅显示 3D 皮肤」筛选：切页签时保留，跨面板共享 */
    private boolean only3dFilter = false;
    private ToggleCheckbox only3dCheck;
    private ItemSkinManager.QualityColor qualityFilter;

    // ─── 动画状态 ───────────────────────────────────────────────────────────
    private long openTimeMs = -1L;
    private float contentAlpha = 1f;

    // 布局缓存
    private int panelX;
    private int categoryPanelWidth;
    private int filterTop;
    private int searchHeight;
    private int contentX;
    private int leftPanelWidth;
    private int listTop;
    private int listHeight;
    private int rightPanelX;
    private int rightPanelWidth;

    public static SkinManagementScreen emotes() {
        var screen = new SkinManagementScreen();
        screen.openEmotes = true;
        return screen;
    }

    public SkinManagementScreen() {
        this(null);
    }

    public SkinManagementScreen(Screen parentScreen) {
        super(Component.translatable("screen.sre.skins.title"));
        this.player = Minecraft.getInstance().player;
        this.skinsComponent = SREPlayerSkinsComponent.KEY.get(this.player);
        this.parentScreen = parentScreen;
    }

    // ─── 初始化 ─────────────────────────────────────────────────────────────

    @Override
    protected void init() {
        super.init();
        this.clearWidgets();
        double categoryScroll = categoryList == null ? 0 : categoryList.getScrollAmount();
        skinList = null;
        hatGrid = null;
        favoritePanel = null;
        emotePanel = null;
        nameTagList = null;
        if (openTimeMs < 0) {
            openTimeMs = System.currentTimeMillis();
            contentAlpha = 0f;
        }

        boolean isCompact = this.height < 420 || this.width < 560;
        this.searchHeight = isCompact ? 18 : 22;
        this.listTop = isCompact ? 34 : 44;
        this.listHeight = this.height - listTop - (isCompact ? 36 : 44);

        int totalContentWidth = Math.min(this.width - 20, 1040);
        this.panelX = (this.width - totalContentWidth) / 2;
        this.categoryPanelWidth = Mth.clamp((int) (totalContentWidth * 0.16f), 66, 144);
        this.rightPanelWidth = Mth.clamp((int) (totalContentWidth * 0.26f), 108, 240);
        this.contentX = panelX + categoryPanelWidth + 6;
        this.leftPanelWidth = totalContentWidth - categoryPanelWidth - rightPanelWidth - 12;
        this.rightPanelX = contentX + leftPanelWidth + 6;
        this.filterTop = listTop + listHeight - (searchHeight * 2 + 20);

        boolean openingEmotes = openEmotes;
        rebuildCategories();
        if (openingEmotes) {
            initialCategoryResolved = true;
        } else if (!initialCategoryResolved) {
            selectedCategory = categories.size() > 1 ? 1 : 0;
            initialCategoryResolved = true;
        }
        if (categories.isEmpty()) {
            selectedCategory = 0;
        } else {
            selectedCategory = Mth.clamp(selectedCategory, 0, categories.size() - 1);
        }

        categoryList = new CategoryList(panelX + 2, listTop + 3,
                categoryPanelWidth - 4, listHeight - 6, isCompact ? 28 : 32);
        categoryList.setScrollAmount(categoryScroll);
        addRenderableWidget(categoryList);
        initSearchBox();
        initContentArea();
        initButtonArea(isCompact);
    }
    private void rebuildCategories() {
        categories.clear();
        categories.add(new CategoryTabData(CategoryTabData.FAVORITES_TAB_ID,
                Component.translatable("screen.sre.skins.favorites_title"), Items.NETHER_STAR));
        if (player != null && TMMItems.SkinableItem != null) {
            for (Item item : TMMItems.SkinableItem) {
                String itemTypeName = BuiltInRegistries.ITEM.getKey(item).toString();
                // 该类型还没有任何皮肤时（例如刚接入、皮肤资源尚未添加的弓/弩）不显示空页签
                String skinType = ItemSkinManager.getItemSkinType(item);
                if (skinType != null && ItemSkinManager.getSkins(skinType).isEmpty()) {
                    continue;
                }
                categories.add(new CategoryTabData(itemTypeName,
                        Component.literal(getItemShortName(item)), item));
            }
        }
        int emoteIndex = Math.min(2, categories.size());
        categories.add(emoteIndex, new CategoryTabData(EmoteCatalog.TYPE,
                Component.translatable("screen.sre.emote.title"), Items.GLOW_INK_SAC));
        if (openEmotes) {
            selectedCategory = emoteIndex;
            openEmotes = false;
        }
        categories.add(new CategoryTabData("hat",
                Component.translatable("screen.sre.skins.hat_title"), Items.LEATHER_HELMET));
        addAccessoryTab("backpack", "screen.sre.skins.backpack", Items.LEATHER_CHESTPLATE);
        addAccessoryTab("hand_accessory", "screen.sre.skins.hand_accessory", Items.LEATHER);
        addAccessoryTab("costume", "screen.sre.skins.costume", Items.LEATHER_LEGGINGS);
        addAccessoryTab("psycho_armor", "screen.sre.skins.psycho_armor", Items.NETHERITE_CHESTPLATE);
        // 音乐盒标签（曲目由内容模组注册，没有音乐盒皮肤时不显示）
        if (ItemSkinManager.getSkins().containsKey(ItemSkinManager.SkinTypes.MUSIC_BOX)) {
            categories.add(new CategoryTabData(ItemSkinManager.SkinTypes.MUSIC_BOX,
                    Component.translatable("screen.sre.skins.music_box_title"), Items.JUKEBOX));
        }
        // 随从标签（随从由内容模组注册，没有随从皮肤时不显示）
        if (ItemSkinManager.getSkins().containsKey(ItemSkinManager.SkinTypes.PET)) {
            categories.add(new CategoryTabData(ItemSkinManager.SkinTypes.PET,
                    Component.translatable("screen.sre.skins.pet_title"), Items.LEAD));
        }
        categories.add(new CategoryTabData(ItemSkinManager.SkinTypes.MVP_ANIMATION,
                Component.translatable("screen.sre.skins.mvp_animation_title"), Items.DRAGON_HEAD));
        // 名片（称号）标签
        categories.add(new CategoryTabData("name_tag",
                Component.translatable("screen.sre.skins.name_tag_title"), Items.NAME_TAG));
    }

    /** 分类单独滚动，不改变当前类别，也不影响中间的皮肤列表。 */
    private class CategoryList extends ObjectSelectionList<CategoryList.CategoryEntry> {
        CategoryList(int x, int y, int width, int height, int rowHeight) {
            super(Minecraft.getInstance(), width, height, y, rowHeight);
            setX(x);
            for (int i = 0; i < categories.size(); i++) {
                addEntry(new CategoryEntry(i, rowHeight - 4));
            }
        }

        void revealCategory(int index) {
            if (index >= 0 && index < children().size()) {
                ensureVisible(children().get(index));
            }
        }

        @Override
        public int getRowWidth() {
            return width - 10;
        }

        @Override
        protected int getScrollbarPosition() {
            return getX() + width - 5;
        }

        @Override
        protected void renderListBackground(GuiGraphics graphics) {}

        @Override
        protected void renderHeader(GuiGraphics graphics, int x, int y) {}

        @Override
        public void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            graphics.enableScissor(getX(), getY(), getX() + width, getY() + height);
            super.renderWidget(graphics, mouseX, mouseY, partialTick);
            graphics.disableScissor();
        }

        @Override
        protected void renderSelection(GuiGraphics graphics, int top, int width, int height, int outer, int inner) {}

        class CategoryEntry extends ObjectSelectionList.Entry<CategoryEntry> {
            private final int index;
            private final CategoryButton button;

            CategoryEntry(int index, int height) {
                this.index = index;
                CategoryTabData tab = categories.get(index);
                button = new CategoryButton(0, 0, getRowWidth(), height,
                        tab.label, tab.iconItem, b -> selectCategory(index), index == selectedCategory);
                button.setTooltip(Tooltip.create(tab.label));
            }

            @Override
            public void render(GuiGraphics graphics, int index, int y, int x, int entryWidth,
                    int entryHeight, int mouseX, int mouseY, boolean hovered, float partialTick) {
                button.setX(x);
                button.setY(y);
                button.setWidth(entryWidth);
                button.render(graphics, mouseX, mouseY, partialTick);
            }

            @Override
            public boolean mouseClicked(double mouseX, double mouseY, int button) {
                if (button != 0) return false;
                // 事件由列表的裁剪区域命中，避免部分可见行按按钮完整高度误判。
                selectCategory(index);
                return true;
            }

            @Override
            public Component getNarration() {
                return categories.get(index).label;
            }
        }
    }

    private void addAccessoryTab(String skinType, String labelKey, Item fallbackIcon) {
        if (!ItemSkinManager.getSkins().containsKey(skinType)) {
            return;
        }
        Item icon = fallbackIcon;
        for (String name : ItemSkinManager.getSkins(skinType).keySet()) {
            if ("default".equals(name)) {
                continue;
            }
            var located = BuiltInRegistries.ITEM.getOptional(
                    ResourceLocation.fromNamespaceAndPath("sre_cosmetics", name));
            if (located.isPresent()) {
                icon = located.get();
                break;
            }
        }
        categories.add(new CategoryTabData(skinType, Component.translatable(labelKey), icon));
    }

    /** 右栏顶部搜索，人物预览下方纵向排列筛选，窄屏也不挤占皮肤区。 */
    private void initSearchBox() {
        Component filterLabel = Component.translatable("screen.sre.skins.only_3d");
        int searchX = rightPanelX + 6;
        int controlWidth = rightPanelWidth - 12;
        int filterY = filterTop + 8;
        searchBox = new EditBox(font, searchX, listTop + 8, controlWidth, searchHeight,
                Component.translatable("screen.sre.skins.search"));
        searchBox.setMaxLength(50);
        searchBox.setBordered(true);
        searchBox.setValue(searchFilter);
        searchBox.setResponder(text -> {
            String next = text.toLowerCase(java.util.Locale.ROOT);
            if (next.equals(searchFilter)) {
                return;
            }
            searchFilter = next;
            applySearchFilter();
        });
        searchBox.setHint(SREPanelStyle.hint(Component.translatable("screen.sre.skins.search_hint")));
        addRenderableWidget(searchBox);
        if (!categories.isEmpty() && EmoteCatalog.TYPE.equals(categories.get(selectedCategory).id)) return;

        only3dCheck = new ToggleCheckbox(searchX, filterY,
                controlWidth, searchHeight, filterLabel, only3dFilter, v -> {
                    only3dFilter = v;
                    applySearchFilter();
                });
        addRenderableWidget(only3dCheck);
        Button qualityButton = Button.builder(qualityFilterLabel(), b -> {
            ItemSkinManager.QualityColor[] qualities = ItemSkinManager.QualityColor.values();
            qualityFilter = qualityFilter == null ? qualities[0]
                    : qualityFilter.ordinal() + 1 < qualities.length ? qualities[qualityFilter.ordinal() + 1] : null;
            b.setMessage(qualityFilterLabel());
            applySearchFilter();
        }).pos(searchX, filterY + searchHeight + 4)
                .size(controlWidth, searchHeight).build();
        qualityButton.setTooltip(Tooltip.create(Component.translatable("screen.sre.skins.quality.tip")));
        boolean skinTab = !categories.isEmpty() && !categories.get(selectedCategory).isNameTagTab();
        only3dCheck.active = skinTab;
        qualityButton.active = skinTab;
        addRenderableWidget(qualityButton);
    }

    private Component qualityFilterLabel() {
        Component qualityName = Component.translatable("screen.sre.skins.quality."
                + (qualityFilter == null ? "all" : qualityFilter.name().toLowerCase(java.util.Locale.ROOT)));
        if (qualityFilter != null) {
            qualityName = qualityName.copy().withColor(qualityFilter.getColor());
        }
        return Component.translatable("screen.sre.skins.quality", qualityName);
    }

    private void selectCategory(int index) {
        if (index == selectedCategory && contentAlpha > 0.95f) {
            return;
        }
        selectedCategory = index;
        if (categoryList != null) categoryList.revealCategory(index);
        onCategoryChanged(true);
    }

    private void onCategoryChanged(boolean playSound) {
        if (playSound) {
            Minecraft.getInstance().getSoundManager().play(
                    net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 0.7f));
        }
        contentAlpha = 0f;
        refreshSkinPanels();
    }

    private void initContentArea() {
        if (categories.isEmpty() || selectedCategory >= categories.size()) {
            addRenderableWidget(new CenteredText(contentX + leftPanelWidth / 2, listTop + listHeight / 2,
                    Component.translatable("screen.sre.skins.no_items"), TEXT_DIM));
            return;
        }
        CategoryTabData selectedTab = categories.get(selectedCategory);
        if (EmoteCatalog.TYPE.equals(selectedTab.id)) {
            emotePanel = new EmoteSkinPanel(contentX, listTop, leftPanelWidth, listHeight,
                    rightPanelX, rightPanelWidth, searchHeight, searchFilter);
            addRenderableWidget(emotePanel);
            return;
        }
        if (selectedTab.isFavoritesTab()) {
            favoritePanel = new FavoriteSkinsPanel(contentX, listTop, leftPanelWidth, listHeight,
                    skinsComponent, this::equipSkin, searchFilter, only3dFilter, qualityFilter);
            addRenderableWidget(favoritePanel);
            return;
        }
        favoritePanel = null;
        if (selectedTab.isGridTab()) {
            hatGrid = new HatSkinGridPanel(contentX, listTop, leftPanelWidth, listHeight,
                    skinsComponent, selectedTab.id, this::equipGridSkin, searchFilter, only3dFilter);
            if (qualityFilter != null) hatGrid.rebuild(searchFilter, only3dFilter, qualityFilter);
            addRenderableWidget(hatGrid);
            return;
        }
        hatGrid = null;

        if (selectedTab.isNameTagTab()) {
            nameTagList = new NameTagList(this, minecraft,
                    contentX, leftPanelWidth, listHeight, listTop, searchFilter);
            addRenderableWidget(nameTagList);
            return;
        }
        nameTagList = null;

        ItemStack itemStack = new ItemStack(selectedTab.iconItem);
        skinList = new SkinSelectionList(this, Minecraft.getInstance(),
                contentX, leftPanelWidth, listHeight, listTop, itemStack, skinsComponent,
                skinName -> ClientPlayNetworking.send(
                        new UpdateSkinSelectedPayload(ItemSkinManager.getItemTypeName(itemStack), skinName)),
                searchFilter, only3dFilter);
        if (qualityFilter != null) skinList.rebuild(searchFilter, only3dFilter, qualityFilter);
        addRenderableWidget(skinList);
    }

    /** 装备帽子 / 饰品 / 随从：发送到服务端；帽子与随从沿用本地乐观更新。 */
    private void equipGridSkin(String skinName) {
        equipSkin(categories.get(selectedCategory).id, skinName);
    }

    private void equipSkin(String skinType, String skinName) {
        ClientPlayNetworking.send(new UpdateSkinSelectedPayload(skinType, skinName));
        // 选中「随机」时不能做本地乐观更新：RANDOM_SKIN 不是真实皮肤 ID，
        // 写进缓存会让渲染端拿着无效 ID 去找模型/贴图。服务端收到后会立刻
        // rollRandomSkin 抽一次并同步回来，等那一次同步即可。
        if (ItemSkinManager.isRandomSkin(skinName)) {
            return;
        }
        if (player != null && "hat".equals(skinType)) {
            ClientHatEquipmentCache.setLocalOptimistic(player.getUUID(), skinName);
        }
        if (player != null && ItemSkinManager.SkinTypes.PET.equals(skinType)) {
            // 自己的随从立刻换上，不必等 5 秒一轮的服务端扫描
            io.wifi.starrailexpress.client.pet.ClientPetCache.applyLocalOptimistic(player.getUUID(), skinName);
        }
    }

    // ─── 名片数据 ────────────────────────────────────────────────────────────

    List<String> getNameTags() {
        List<String> tags = new ArrayList<>();
        NameTagInventoryComponent component = player == null ? null
                : NameTagInventoryComponent.KEY.get(player);
        if (component != null) {
            tags.addAll(component.nameTags);
        }
        return tags;
    }

    String getCurrentNameTag() {
        NameTagInventoryComponent component = player == null ? null
                : NameTagInventoryComponent.KEY.get(player);
        return component != null ? component.getCurrentNameTag() : "";
    }

    void selectNameTag(String tag) {
        NameTagInventoryComponent component = player == null ? null
                : NameTagInventoryComponent.KEY.get(player);
        if (component != null) {
            component.CurrentNameTag = tag;
        }
        ClientPlayNetworking.send(new UpdateNameTagSelectedPayload(tag));
    }

    Component getNameTagDisplayText(String tagId) {
        ResourceLocation tagRl = ResourceLocation.tryParse(tagId);
        if (tagRl != null) {
            return Component.translatableWithFallback(tagId, tagRl.getPath());
        }
        return Component.translatableWithFallback(tagId, tagId);
    }

    // ─── 按钮区 ─────────────────────────────────────────────────────────────

    private void initButtonArea(boolean isCompact) {
        int buttonWidth = isCompact ? 84 : 110;
        int buttonHeight = isCompact ? 16 : 20;
        int buttonY = this.height - (isCompact ? 24 : 38);
        int buttonSpacing = 16;

        refreshButton = Button.builder(Component.translatable("screen.sre.skins.refresh"),
                b -> refreshSkinPanels())
                .pos((this.width - buttonWidth * 2 - buttonSpacing) / 2, buttonY)
                .size(buttonWidth, buttonHeight)
                .build();
        refreshButton.setTooltip(Tooltip.create(Component.translatable("screen.sre.skins.refresh_tooltip")));
        addRenderableWidget(refreshButton);

        backButton = Button.builder(Component.translatable("screen.sre.skins.back"), b -> this.onClose())
                .pos(refreshButton.getX() + buttonWidth + buttonSpacing, buttonY)
                .size(buttonWidth, buttonHeight)
                .build();
        addRenderableWidget(backButton);
    }

    // ─── 渲染（遵循 ui_style.md 第3节渲染范式） ──────────────────────────

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        // 不调用 super，绘制自定义全屏背景
        float dt = GuiAnim.frameDeltaSeconds();
        if (hatGrid != null) {
            hatGrid.setFrameDelta(dt);
        }
        if (favoritePanel != null) {
            favoritePanel.setFrameDelta(dt);
        }
        contentAlpha = GuiAnim.approach(contentAlpha, 1f, 10f, dt);
        float openProgress = GuiAnim.easeOutCubic((System.currentTimeMillis() - openTimeMs) / 400f);

        renderAnimatedBackground(graphics, dt);
        renderPanelBackgrounds(graphics, openProgress);
        renderTitle(graphics, openProgress);
    }

    @Override
    public void render(@NotNull GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (rebuildRequested) {
            rebuildRequested = false;
            init();
        }
        // 先调用 super.render 绘制组件（内部自动调用 renderBackground）
        super.render(graphics, mouseX, mouseY, partialTick);

        // 在组件上方绘制附加元素
        float openProgress = GuiAnim.easeOutCubic((System.currentTimeMillis() - openTimeMs) / 400f);
        float dt = GuiAnim.frameDeltaSeconds();
        if (emotePanel == null) renderPreviewPanel(graphics, mouseX, mouseY, dt, openProgress);
        renderFooterStats(graphics);
    }

    // ─── 背景渲染 ───────────────────────────────────────────────────────────

    private void renderAnimatedBackground(GuiGraphics graphics, float dt) {
        // 全屏深棕渐变背景
        graphics.fillGradient(0, 0, width, height, SCREEN_BG_TOP, SCREEN_BG_BOTTOM);

        // 金色微粒（替代之前的蓝色粒点）
        long time = System.currentTimeMillis();
        for (int i = 0; i < 24; i++) {
            float x = (time * 0.015f * (1 + i % 3) + i * 67f) % (width + 20) - 10;
            float y = height / 2f + (float) Math.sin(time * 0.0008 + i * 1.7) * (height * 0.45f);
            float twinkle = 0.5f + 0.5f * (float) Math.sin(time * 0.0012 + i * 2.3);
            int alpha = (int) (15 + 45 * twinkle);
            graphics.fill((int) x, (int) y, (int) x + 2, (int) y + 2, GuiAnim.withAlpha(SRETheme.GOLD, alpha));
        }
        // 顶部金色氛围光
        graphics.fillGradient(0, 0, width, 60, 0x252A1A08, 0x002A1A08);
    }

    /** 三栏共用同一外框，右栏在人物预览与筛选之间增加分隔线。 */
    private void renderPanelBackgrounds(GuiGraphics graphics, float openProgress) {
        int panelWidth = rightPanelX + rightPanelWidth - panelX;
        drawPanelBox(graphics, panelX, listTop, panelWidth, listHeight, openProgress);
        int border = GuiAnim.withAlpha(PANEL_BORDER, GuiAnim.alphaOf(openProgress));
        graphics.fill(contentX - 3, listTop + 1, contentX - 2, listTop + listHeight - 1, border);
        graphics.fill(rightPanelX - 3, listTop + 1, rightPanelX - 2, listTop + listHeight - 1, border);
        if (emotePanel == null) graphics.fill(rightPanelX, filterTop, rightPanelX + rightPanelWidth - 1, filterTop + 1, border);
    }

    /** 单一面板盒子：渐变背景 + 棕褐色描边 + 顶部装饰线 */
    private void drawPanelBox(GuiGraphics g, int x, int y, int w, int h, float alpha) {
        int bgTop = GuiAnim.withAlpha(BG_TOP, GuiAnim.alphaOf(alpha));
        int bgBot = GuiAnim.withAlpha(BG_BOTTOM, GuiAnim.alphaOf(alpha));
        g.fillGradient(x, y, x + w, y + h, bgTop, bgBot);
        // 棕褐色描边
        int borderColor = GuiAnim.withAlpha(PANEL_BORDER, GuiAnim.alphaOf(alpha));
        g.fill(x, y, x + w, y + 1, borderColor);
        g.fill(x, y + h - 1, x + w, y + h, borderColor);
        g.fill(x, y, x + 1, y + h, borderColor);
        g.fill(x + w - 1, y, x + w, y + h, borderColor);
        // 顶部装饰线
        int decorAlpha = Math.min(0x33, GuiAnim.alphaOf(alpha));
        g.fill(x + 1, y + 1, x + w - 1, y + 2, decorAlpha | SRETheme.withAlpha(SRETheme.BRASS_BRIGHT, 0x00));
    }

    private void renderTitle(GuiGraphics graphics, float openProgress) {
        boolean isCompact = this.height < 420 || this.width < 560;
        int titleY = isCompact ? 6 : 10;
        int titleHeight = isCompact ? 18 : 24;
        float slide = (1f - openProgress) * -18f;

        graphics.pose().pushPose();
        graphics.pose().translate(0, slide, 0);

        int titleW = Math.min(240, (int) ((width - 40) * 0.75));
        int titleX = (width - titleW) / 2;

        // 标题背景面板
        graphics.fillGradient(titleX, titleY, titleX + titleW, titleY + titleHeight,
                GuiAnim.withAlpha(BG_TOP, GuiAnim.alphaOf(openProgress)),
                GuiAnim.withAlpha(BG_BOTTOM, GuiAnim.alphaOf(openProgress)));
        // 棕褐色上下边
        int borderColor = GuiAnim.withAlpha(PANEL_BORDER, GuiAnim.alphaOf(openProgress));
        graphics.fill(titleX, titleY, titleX + titleW, titleY + 1, borderColor);
        graphics.fill(titleX, titleY + titleHeight - 1, titleX + titleW, titleY + titleHeight, borderColor);
        graphics.fill(titleX, titleY, titleX + 1, titleY + titleHeight, borderColor);
        graphics.fill(titleX + titleW - 1, titleY, titleX + titleW, titleY + titleHeight, borderColor);
        // 顶部装饰线
        int decorAlpha = Math.min(0x33, GuiAnim.alphaOf(openProgress));
        graphics.fill(titleX + 1, titleY + 1, titleX + titleW - 1, titleY + 2, decorAlpha | SRETheme.withAlpha(SRETheme.BRASS_BRIGHT, 0x00));

        graphics.drawCenteredString(font, this.title,
                width / 2, titleY + (titleHeight - 8) / 2,
                GuiAnim.withAlpha(TEXT_TITLE, GuiAnim.alphaOf(openProgress)));

        // 标题下金色短线（随打开动画延展）
        int underlineW = (int) (64 * openProgress);
        int underlineColor = GuiAnim.withAlpha(ACCENT, GuiAnim.alphaOf(openProgress));
        graphics.fill(width / 2 - underlineW / 2, titleY + titleHeight + 2,
                width / 2 + underlineW / 2, titleY + titleHeight + 4, underlineColor);

        graphics.pose().popPose();
    }


    // ─── 右侧预览面板 ───────────────────────────────────────────────────────

    private void renderPreviewPanel(GuiGraphics graphics, int mouseX, int mouseY, float dt, float openProgress) {
        if (player == null) {
            return;
        }
        graphics.pose().pushPose();

        boolean isNameTagTab = !categories.isEmpty() && selectedCategory < categories.size()
                && categories.get(selectedCategory).isNameTagTab();


        int labelY = listTop + searchHeight + 14;
        Component previewLabel = Component.translatable("screen.sre.skins.preview");
        if (isNameTagTab) {
            String current = getCurrentNameTag();
            previewLabel = current.isEmpty() ? Component.translatable("screen.sre.skins.no_title")
                    : getNameTagDisplayText(current);
        }
        graphics.drawCenteredString(font,
                net.minecraft.locale.Language.getInstance().getVisualOrder(
                        font.substrByWidth(previewLabel, rightPanelWidth - 12)),
                rightPanelX + rightPanelWidth / 2, labelY,
                isNameTagTab ? NAME_TAG_COLOR : TEXT_DIM);

        int previewX1 = rightPanelX + 6;
        int previewY1 = labelY + 12;
        int previewX2 = rightPanelX + rightPanelWidth - 6;
        int previewY2 = filterTop - 4;
        int previewSize = Math.min(previewX2 - previewX1, previewY2 - previewY1);
        if (previewSize <= 0) {
            graphics.pose().popPose();
            return;
        }
        int modelScale = Math.max(1, previewSize / MODEL_SCALE_DIVISOR);

        ItemStack previewStack = getPreviewStackForCurrentTab();
        ItemStack originalMainhand = player.getMainHandItem().copy();
        try {
            if (!previewStack.isEmpty()) {
                player.setItemSlot(EquipmentSlot.MAINHAND, previewStack);
            }
            graphics.pose().pushPose();
            try {
                graphics.pose().translate(0, 0, 400F);
                InventoryScreen.renderEntityInInventoryFollowsMouse(graphics,
                        previewX1, previewY1, previewX2, previewY2, modelScale, 0.0625F, mouseX, mouseY, player);
            } finally {
                graphics.pose().popPose();
            }
        } finally {
            player.setItemSlot(EquipmentSlot.MAINHAND, originalMainhand);
        }

        graphics.pose().popPose();
    }

    private ItemStack getPreviewStackForCurrentTab() {
        if (categories.isEmpty() || selectedCategory < 0 || selectedCategory >= categories.size()) {
            return ItemStack.EMPTY;
        }
        CategoryTabData selectedTab = categories.get(selectedCategory);
        if (selectedTab.isFavoritesTab() || selectedTab.isMusicBoxTab() || selectedTab.isPetTab() || selectedTab.isMvpAnimationTab()) {
            // 非手持外观，预览里不摆道具。
            return ItemStack.EMPTY;
        }
        if (selectedTab.isGridTab() || selectedTab.isNameTagTab()) {
        }
        ItemStack preview = new ItemStack(selectedTab.iconItem);
        preview.set(io.wifi.starrailexpress.index.SREDataComponentTypes.SKIN,
                skinsComponent.getEquippedSkin(selectedTab.id));
        return preview;
    }

    private void renderFooterStats(GuiGraphics graphics) {
        if (emotePanel != null) {
            graphics.drawCenteredString(font, Component.translatable("screen.sre.emote.edit"),
                    width / 2, height - 10, SRETheme.BRASS_BRIGHT);
            return;
        }
        graphics.drawCenteredString(font, Component.translatable("screen.sre.skins.instructions"),
                width / 2, height - 10, TEXT_DIM);

        int totalSkins = 0;
        int unlockedSkins = 0;
        if (player != null && TMMItems.SkinableItem != null) {
            for (Item item : TMMItems.SkinableItem) {
                var skins = skinsComponent.getUnlockedSkins(new ItemStack(item));
                totalSkins += skins.size() + 1;
                unlockedSkins += (int) skins.values().stream().filter(b -> b).count() + 1;
            }
        }
        var hatSkins = ItemSkinManager.getSkins("hat");
        for (String hatName : hatSkins.keySet()) {
            if ("default".equals(hatName)) continue;
            totalSkins++;
            if (skinsComponent.isSkinUnlockedForItemType("hat", hatName)) unlockedSkins++;
        }
        if (totalSkins > 0) {
            graphics.drawString(font, Component.translatable("screen.sre.skins.stats", unlockedSkins, totalSkins),
                    10, 4, TEXT_DIM, false);
        }
    }

    // ─── 输入 ───────────────────────────────────────────────────────────────

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (searchBox != null && searchBox.isFocused()) {
            if (keyCode == 256) {
                searchBox.setFocused(false);
                return true;
            }
            return searchBox.keyPressed(keyCode, scanCode, modifiers);
        }
        if (super.keyPressed(keyCode, scanCode, modifiers)) {
            return true;
        }
        if (keyCode == 256) { // ESC
            this.onClose();
            return true;
        }
        if (keyCode == 82) { // R — 刷新
            refreshSkinPanels();
            return true;
        }
        if (keyCode == 263 && selectedCategory > 0) { // ←
            selectCategory(selectedCategory - 1);
            return true;
        }
        if (keyCode == 262 && selectedCategory < categories.size() - 1) { // →
            selectCategory(selectedCategory + 1);
            return true;
        }
        return false;
    }

    @Override
    public boolean charTyped(char codePoint, int modifiers) {
        if (searchBox != null && searchBox.isFocused()) {
            return searchBox.charTyped(codePoint, modifiers);
        }
        return super.charTyped(codePoint, modifiers);
    }

    /**
     * 只重筛当前列表，不重建搜索框，避免输入时焦点被清掉。
     * <p>
     * 搜索词与「仅显示 3D 皮肤」由同一入口下发，保证两者可以叠加：
     * 先按 3D 筛，再按匹配度排序。
     */
    private void applySearchFilter() {
        if (emotePanel != null) {
            emotePanel.filter(searchFilter);
            return;
        }
        if (favoritePanel != null) {
            favoritePanel.rebuild(searchFilter, only3dFilter, qualityFilter);
            return;
        }
        if (skinList != null) {
            skinList.rebuild(searchFilter, only3dFilter, qualityFilter);
            return;
        }
        if (hatGrid != null) {
            hatGrid.rebuild(searchFilter, only3dFilter, qualityFilter);
            return;
        }
        if (nameTagList != null) {
            nameTagList.rebuild(searchFilter);
        }
    }

    @Override
    public void onClose() {
        this.minecraft.setScreen(parentScreen);
    }

    public void refreshSkinPanels() {
        rebuildRequested = true;
    }

    private static String getItemShortName(Item item) {
        String name = item.getDescription().getString();
        return name.length() <= 12 ? name : name.substring(0, 10) + "...";
    }

    // ═══════════════════════════════════════════════════════════════════════════
    // 内部控件
    // ═══════════════════════════════════════════════════════════════════════════

    // ─── CategoryButton ──────────────────────────────────────────────────────

    private static class CategoryButton extends Button {
        final boolean selected;
        private final ItemStack item;
        private final Component label;
        private float hoverAnim = 0f;
        private float selectAnim = 0f;

        // 复古主题分类按钮色
        private static final int TAB_BG = SRETheme.withAlpha(SRETheme.SURFACE_TOP_SOFT, 0x99);
        private static final int TAB_BG_HOVER = 0x992A1A08;
        private static final int TAB_BG_SELECT = 0x99302010;
        private static final int TAB_BORDER = SRETheme.withAlpha(SRETheme.BORDER, 0x55);
        private static final int TAB_BORDER_ACTIVE = SRETheme.GOLD;
        private static final int TAB_TEXT = SRETheme.BODY;
        private static final int TAB_TEXT_ACTIVE = SRETheme.TEXT;

        CategoryButton(int x, int y, int width, int height, Component label, Item item,
                OnPress onPress, boolean selected) {
            super(x, y, width, height, label, onPress, DEFAULT_NARRATION);
            this.selected = selected;
            this.item = new ItemStack(item);
            this.label = label;
            this.selectAnim = selected ? 1f : 0f;
        }

        @Override
        public void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            float dt = GuiAnim.currentDelta();
            hoverAnim = GuiAnim.toggle(hoverAnim, isHoveredOrFocused(), 14f, dt);
            selectAnim = GuiAnim.toggle(selectAnim, selected, 12f, dt);

            int bg = GuiAnim.blend(TAB_BG, TAB_BG_HOVER, hoverAnim);
            bg = GuiAnim.blend(bg, TAB_BG_SELECT, selectAnim);
            graphics.fill(getX(), getY(), getX() + width, getY() + height, bg);

            int border = GuiAnim.blend(TAB_BORDER, TAB_BORDER_ACTIVE,
                    Math.max(hoverAnim * 0.6f, selectAnim));
            graphics.fill(getX(), getY(), getX() + width, getY() + 1, border);
            graphics.fill(getX(), getY() + height - 1, getX() + width, getY() + height, border);
            graphics.fill(getX(), getY(), getX() + 1, getY() + height, border);
            graphics.fill(getX() + width - 1, getY(), getX() + width, getY() + height, border);

            var font = Minecraft.getInstance().font;
            int textColor = GuiAnim.blend(TAB_TEXT, TAB_TEXT_ACTIVE,
                    Math.max(hoverAnim, selectAnim));

            int iconSize = 16;
            int startX = getX() + 4;
            int textX = startX + iconSize + 4;
            int iconY = getY() + (height - iconSize) / 2;
            int textY = getY() + (height - 8) / 2;
            graphics.renderFakeItem(item, startX, iconY);
            graphics.drawString(font, net.minecraft.locale.Language.getInstance().getVisualOrder(
                            font.substrByWidth(label, Math.max(0, width - 28))),
                    textX, textY, textColor, false);
            if (selected) {
                graphics.fill(getX(), getY() + 2, getX() + 2, getY() + height - 2, ACCENT);
            }
        }
    }

    // ─── CenteredText ────────────────────────────────────────────────────────

    private static class CenteredText extends AbstractWidget {
        private final Component text;
        private final int color;

        CenteredText(int x, int y, Component text, int color) {
            super(x, y, 0, 0, text);
            this.text = text;
            this.color = color;
        }

        @Override
        public void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            var font = Minecraft.getInstance().font;
            graphics.drawString(font, text, getX() - font.width(text) / 2,
                    getY() - font.lineHeight / 2, color, false);
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
            output.add(NarratedElementType.TITLE, text);
        }
    }

    // ─── ToggleCheckbox ──────────────────────────────────────────────────────

    private static class ToggleCheckbox extends AbstractWidget {
        private final Component label;
        private boolean toggled;
        private final java.util.function.Consumer<Boolean> onToggle;
        private float hoverAnim = 0f;

        private static final int BG_OFF = SRETheme.withAlpha(SRETheme.SURFACE_TOP_SOFT, 0x99);
        private static final int BG_ON = 0x992A2010;
        private static final int BG_HOVER = 0x992A1A08;
        private static final int BORDER = SRETheme.withAlpha(SRETheme.BORDER, 0x55);
        private static final int BORDER_ACTIVE = SRETheme.GOLD;
        private static final int CHECK_ON = SRETheme.GOLD;

        ToggleCheckbox(int x, int y, int width, int height, Component label, boolean initial,
                java.util.function.Consumer<Boolean> onToggle) {
            super(x, y, width, height, label);
            this.label = label;
            this.toggled = initial;
            this.onToggle = onToggle;
        }

        @Override
        public void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            float dt = GuiAnim.currentDelta();
            hoverAnim = GuiAnim.toggle(hoverAnim, isHoveredOrFocused(), 14f, dt);

            int bg = GuiAnim.blend(toggled ? BG_ON : BG_OFF, BG_HOVER, hoverAnim);
            int border = GuiAnim.blend(BORDER,
                    toggled ? BORDER_ACTIVE : GuiAnim.blend(SRETheme.withAlpha(SRETheme.BORDER, 0x55), SRETheme.GOLD_DIM, hoverAnim),
                    Math.max(toggled ? 1f : 0f, hoverAnim * 0.5f));

            // 背景
            g.fill(getX(), getY(), getX() + width, getY() + height, bg);
            // 边框
            g.fill(getX(), getY(), getX() + width, getY() + 1, border);
            g.fill(getX(), getY() + height - 1, getX() + width, getY() + height, border);
            g.fill(getX(), getY(), getX() + 1, getY() + height, border);
            g.fill(getX() + width - 1, getY(), getX() + width, getY() + height, border);

            // 勾选框
            int boxSize = Math.min(12, height - 4);
            int boxX = getX() + 3;
            int boxY = getY() + (height - boxSize) / 2;
            g.fill(boxX, boxY, boxX + boxSize, boxY + boxSize, toggled ? CHECK_ON : 0x553A3020);
            g.fill(boxX, boxY, boxX + boxSize, boxY + 1, SRETheme.withAlpha(SRETheme.BORDER, 0x55));
            g.fill(boxX + boxSize - 1, boxY, boxX + boxSize, boxY + boxSize, SRETheme.withAlpha(SRETheme.BORDER, 0x55));
            g.fill(boxX, boxY, boxX + 1, boxY + boxSize, SRETheme.withAlpha(SRETheme.BORDER, 0x55));
            g.fill(boxX, boxY + boxSize - 1, boxX + boxSize, boxY + boxSize, SRETheme.withAlpha(SRETheme.BORDER, 0x55));

            // 勾号
            if (toggled) {
                var font = Minecraft.getInstance().font;
                g.drawString(font, "\u2713", boxX + 1, boxY - 1, SRETheme.SURFACE_TOP_SOFT, false);
            }

            // 标签
            int textColor = GuiAnim.blend(SRETheme.MUTED, SRETheme.TEXT, Math.max(toggled ? 0.6f : 0f, hoverAnim));
            var font = Minecraft.getInstance().font;
            String clipped = font.plainSubstrByWidth(label.getString(), width - boxSize - 8);
            g.drawString(font, clipped, boxX + boxSize + 5, getY() + (height - 8) / 2, textColor, false);
        }

        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int button) {
            if (active && visible && button == 0 && isMouseOver(mouseX, mouseY)) {
                toggled = !toggled;
                Minecraft.getInstance().getSoundManager().play(
                        net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(
                                SoundEvents.UI_BUTTON_CLICK, 0.7f));
                if (onToggle != null) onToggle.accept(toggled);
                return true;
            }
            return false;
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
            output.add(NarratedElementType.TITLE, label);
        }
    }


    // ═══════════════════════════════════════════════════════════════════════════
    // 名片列表（称号选择）
    // ═══════════════════════════════════════════════════════════════════════════

    public static class NameTagList extends ObjectSelectionList<NameTagList.NameTagEntry> {
        private static final int ENTRY_HEIGHT = 32;
        private static final int SCROLLBAR_WIDTH = 7;

        private final SkinManagementScreen parentScreen;
        private boolean draggingScrollbar = false;

        // 复古主题色
        private static final int BG_COLOR = SRETheme.withAlpha(SRETheme.SURFACE_TOP_SOFT, 0x80);
        private static final int BORDER_COLOR = SRETheme.withAlpha(SRETheme.BORDER, 0x55);
        private static final int ENTRY_BG = SRETheme.withAlpha(SRETheme.SURFACE_TOP_SOFT, 0x99);
        private static final int ENTRY_BG_HOVER = 0x992A1A08;
        private static final int ENTRY_BG_SELECTED = 0xB0302010;
        private static final int TEXT_COLOR = SRETheme.BODY;
        private static final int TEXT_SELECTED = SRETheme.TITLE;
        private static final int SELECTED_MARKER = SRETheme.GOLD;

        public NameTagList(SkinManagementScreen parentScreen, Minecraft mc,
                int x, int width, int height, int y, String searchFilter) {
            super(mc, width, height, y, ENTRY_HEIGHT);
            this.setX(x);
            this.parentScreen = parentScreen;
            rebuild(searchFilter);
        }

        public void rebuild() {
            rebuild("");
        }

        public void rebuild(String filter) {
            clearEntries();
            List<String> tags = parentScreen.getNameTags();
            setScrollAmount(0);
            String current = parentScreen.getCurrentNameTag();
            String f = filter != null ? filter.toLowerCase() : "";
            for (String tag : tags) {
                if (!f.isEmpty()) {
                    Component display = parentScreen.getNameTagDisplayText(tag);
                    if (!tag.toLowerCase().contains(f) && !display.getString().toLowerCase().contains(f)) {
                        continue;
                    }
                }
                addEntry(new NameTagEntry(tag, tag.equals(current)));
            }
            if (tags.isEmpty() || (filter != null && !filter.isEmpty() && children().isEmpty())) {
                addEntry(new NameTagEntry("__empty__", false));
            }
        }

        @Override
        protected int getScrollbarPosition() {
            return getX() + width - SCROLLBAR_WIDTH - 2;
        }

        @Override
        public int getRowWidth() {
            return width - SCROLLBAR_WIDTH - 10;
        }

        @Override
        protected void renderListBackground(@NotNull GuiGraphics g) {
            int x0 = getX(), y0 = getY();
            int x1 = x0 + width, y1 = y0 + height;
            g.fillGradient(x0, y0, x1, y1, BG_COLOR, BG_COLOR);
            g.fill(x0, y0, x1, y0 + 1, BORDER_COLOR);
            g.fill(x0, y1 - 1, x1, y1, BORDER_COLOR);
            g.fill(x0, y0, x0 + 1, y1, BORDER_COLOR);
            g.fill(x1 - 1, y0, x1, y1, BORDER_COLOR);
        }

        @Override
        protected void renderHeader(GuiGraphics g, int i, int j) {}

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

        @Override
        protected void renderSelection(GuiGraphics g, int top, int w, int h, int outer, int inner) {
            // 自定义选中行背景
            int y0 = top;
            int y1 = top + h;
            g.fillGradient(getX() + 2, y0, getX() + getRowWidth(), y1,
                    SRETheme.withAlpha(SRETheme.SURFACE_TOP_SOFT, 0x40), SRETheme.withAlpha(SRETheme.SURFACE_BOTTOM, 0x40));
            // 左侧金色标记
            g.fill(getX() + 2, y0 + 2, getX() + 5, y1 - 2, SELECTED_MARKER);
        }

        public class NameTagEntry extends ObjectSelectionList.Entry<NameTagEntry> {
            final String tagId;
            final boolean isCurrent;
            float hoverAnim = 0f;

            NameTagEntry(String tagId, boolean isCurrent) {
                this.tagId = tagId;
                this.isCurrent = isCurrent;
            }

            @Override
            public void render(GuiGraphics g, int index, int y, int x,
                    int entryWidth, int entryHeight,
                    int mouseX, int mouseY, boolean hovered, float partialTick) {
                float dt = GuiAnim.currentDelta();
                hoverAnim = GuiAnim.toggle(hoverAnim, hovered, 14f, dt);

                if ("__empty__".equals(tagId)) {
                    g.drawCenteredString(Minecraft.getInstance().font,
                            Component.translatable("screen.sre.skins.no_title"),
                            x + entryWidth / 2, y + entryHeight / 2 - 4, SRETheme.MUTED);
                    return;
                }

                // 背景
                int bg = GuiAnim.blend(ENTRY_BG, ENTRY_BG_HOVER, hoverAnim);
                if (isCurrent) bg = GuiAnim.blend(bg, ENTRY_BG_SELECTED, 0.5f + hoverAnim * 0.3f);
                g.fill(x + 2, y + 2, x + entryWidth - 4, y + entryHeight - 2, bg);

                // 边框
                int border = GuiAnim.blend(SRETheme.withAlpha(SRETheme.BORDER, 0x30), SRETheme.GOLD, hoverAnim);
                if (isCurrent) border = GuiAnim.blend(border, SRETheme.GOLD, 0.6f);
                g.fill(x + 2, y + 2, x + entryWidth - 4, y + 3, border);
                g.fill(x + 2, y + entryHeight - 3, x + entryWidth - 4, y + entryHeight - 2, border);
                g.fill(x + 2, y + 2, x + 3, y + entryHeight - 2, border);
                g.fill(x + entryWidth - 5, y + 2, x + entryWidth - 4, y + entryHeight - 2, border);

                // 当前选中标记
                if (isCurrent) {
                    g.fill(x + 4, y + 4, x + 8, y + entryHeight - 4, SELECTED_MARKER);
                }

                // 文字
                Component display = parentScreen.getNameTagDisplayText(tagId);
                int textColor = isCurrent ? TEXT_SELECTED
                        : (int) GuiAnim.blend(SRETheme.MUTED, SRETheme.TEXT, hoverAnim);
                var font = Minecraft.getInstance().font;
                g.drawString(font, font.plainSubstrByWidth(display.getString(), entryWidth - 30),
                        x + (isCurrent ? 14 : 6), y + (entryHeight - 8) / 2, textColor, false);
            }

            @Override
            public boolean mouseClicked(double mouseX, double mouseY, int button) {
                if ("__empty__".equals(tagId)) return false;
                if (button == 0) {
                    Minecraft.getInstance().getSoundManager().play(
                            net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(
                                    SoundEvents.UI_BUTTON_CLICK, 1.0f));
                    parentScreen.selectNameTag(tagId);
                    parentScreen.refreshSkinPanels();
                    return true;
                }
                return false;
            }

            @Override
            public @NotNull Component getNarration() {
                return parentScreen.getNameTagDisplayText(tagId);
            }
        }
    }
}
