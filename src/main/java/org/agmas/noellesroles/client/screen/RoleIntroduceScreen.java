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

import io.wifi.starrailexpress.client.ui.SRETheme;

import com.mojang.blaze3d.vertex.VertexConsumer;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.*;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.gui.HudMoodRenderer;
import io.wifi.starrailexpress.client.gui.screen.ingame.LimitedInventoryScreen;
import io.wifi.starrailexpress.client.util.ShopItemTooltipIndex;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.IntroMobEffect;
import io.wifi.starrailexpress.index.TMMDescEffects;
import io.wifi.starrailexpress.index.TMMDescItems;
import io.wifi.starrailexpress.index.TermIntroEntry;
import io.wifi.starrailexpress.customitem.CustomItemData;
import io.wifi.starrailexpress.customitem.CustomItemIntroEntry;
import io.wifi.starrailexpress.customitem.CustomItemLoader;
import io.wifi.starrailexpress.util.ShopEntry;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import org.agmas.harpymodloader.SREDisableManager;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.harpymodloader.modded_murder.PlayerRoleWeightManager;
import org.agmas.harpymodloader.modifiers.HMLModifiers;
import org.agmas.harpymodloader.modifiers.SREModifier;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.client.intro.IntroDocument;
import org.agmas.noellesroles.client.intro.IntroLink;
import org.agmas.noellesroles.client.intro.IntroSearchIndex;
import org.agmas.noellesroles.game.modes.echo.EchoRoles;
import org.agmas.noellesroles.component.DeathPenaltyComponent;
import org.agmas.noellesroles.config.SpawnInfoConfig.SpawnInfo;
import org.agmas.noellesroles.init.RoleInitialItems;
import org.agmas.noellesroles.init.RoleShopHandler;
import org.agmas.noellesroles.utils.FlagUtils;
import org.agmas.noellesroles.utils.MCItemsUtils;
import org.agmas.noellesroles.utils.RoleEntranceHints;
import org.agmas.noellesroles.utils.RoleUtils;
import org.agmas.noellesroles.utils.TestRoleHelper;
import org.agmas.noellesroles.utils.VersionComparator;
import org.joml.Matrix4f;

import java.util.*;
import java.util.function.Predicate;

public class RoleIntroduceScreen extends Screen {
    /**
     * 绘制带四个角颜色的矩形（双线性插值，实现任意二维渐变）
     */
    /**
     * 绘制一个二维渐变矩形（每个角独立颜色），使用原版渲染管道保证透明度正确。
     */
    private void fillGradient2D(GuiGraphics guiGraphics,
            int x1, int y1, int x2, int y2,
            int colorTL, int colorTR, int colorBL, int colorBR) {
        VertexConsumer consumer = guiGraphics.bufferSource().getBuffer(RenderType.gui());
        Matrix4f matrix = guiGraphics.pose().last().pose();
        int z = 0; // 深度值，通常为 0

        // 顶点顺序：左上 → 左下 → 右下 → 右上（与原版 fillGradient 一致）
        consumer.addVertex(matrix, (float) x1, (float) y1, (float) z).setColor(colorTL);
        consumer.addVertex(matrix, (float) x1, (float) y2, (float) z).setColor(colorBL);
        consumer.addVertex(matrix, (float) x2, (float) y2, (float) z).setColor(colorBR);
        consumer.addVertex(matrix, (float) x2, (float) y1, (float) z).setColor(colorTR);

        // 立即刷新缓冲区，确保绘制
        guiGraphics.flush();
    }

    // ══════════════════════════════════════════════════════════════════
    // 【模式切换】全部、当前、谋杀、过滤
    // ══════════════════════════════════════════════════════════════════
    public enum IntroductionGameMode {
        ALL("screen.roleintroduce.mode.all", 0xFF55DD88),
        CURRENT("screen.roleintroduce.mode.current", 0xFF56A5AE),
        CURRENT_ROUND("screen.roleintroduce.mode.current_round", 0xFF56A5AE),
        MURDER("screen.roleintroduce.mode.murder", 0xFFCC2233),
        ECHO("screen.roleintroduce.mode.echo", 0xFF44BB66),
        FILTER("screen.roleintroduce.mode.flag", 0xFF11AA33);

        public final String labelKey;
        public final int color;

        IntroductionGameMode(String labelKey, int color) {
            this.labelKey = labelKey;
            this.color = color;
        }
    }

    private IntroductionGameMode currentMode = IntroductionGameMode.ALL;
    public static HashSet<String> filterFlags = new HashSet<>();
    public static HashSet<String> excludeFlags = new HashSet<>();

    /** 刷新概率满值（万分比，1 = 1/10000）：等于满值即 100%，不再参与概率抽签。 */
    private static final int SPAWN_CHANCE_FULL = 10000;

    private int modeButtonX = 0;
    private int modeButtonY = 0;
    public int modeButtonW = 0;
    private int modeButtonH = 16;
    private static final int MODE_GAP = 4;

    Screen parent = null;

    public static class RoleCategory {
        public final String labelKey;
        public final int activeColor;
        public final Predicate<Object> filter;

        public RoleCategory(String labelKey, int activeColor, Predicate<Object> filter) {
            this.labelKey = labelKey;
            this.activeColor = activeColor;
            this.filter = filter;
        }
    }

    /**
     * 一级分类：所有、平民阵营、警长阵营、杀手阵营、中立阵营（聚合，可点开展开二级）、修饰符、物品、药水、地图模式、专有名词、赞助者。
     */
    public static final List<RoleCategory> CATEGORIES = new ArrayList<>();
    /**
     * 「中立阵营」展开后的二级细分：返回、杀手方中立、偏好中立、独立胜利中立、特殊中立、事件中立。
     */
    public static final List<RoleCategory> NEUTRAL_SUBCATEGORIES = new ArrayList<>();
    /** 「所有」与二级菜单里「返回」按钮的颜色（中性白）。 */
    private static final int COLOR_NEUTRAL_BAR = 0xFFEEEEEE;
    // 阵营配色统一取自 RoleTeam#color()，本类不再另建一份映射

    /** 二级菜单中「返回」按钮所在下标。 */
    public static final int BACK_INDEX = 0;
    /** 一级菜单中「中立阵营」所在下标。 */
    public static final int NEUTRAL_CATEGORY_INDEX = 4;
    /** 一级菜单中「修饰符」所在下标。 */
    public static final int MODIFIER_CATEGORY_INDEX = 5;
    /** 一级菜单中「赞助者」所在下标。 */
    public static final int SPONSOR_CATEGORY_INDEX = 10;
    /** 一级菜单中「地图模式」（原「其他」）所在下标。 */
    public static final int MAP_MODE_CATEGORY_INDEX = 8;

    static {
        CATEGORIES.add(new RoleCategory("screen.roleintroduce.category.all", COLOR_NEUTRAL_BAR, item -> true));
        CATEGORIES.add(new RoleCategory("display.type.role.innocent", 0xFF55FF55,
                item -> item instanceof SRERole r && (PlayerRoleWeightManager.getRoleType(r) == 0
                        || PlayerRoleWeightManager.getRoleType(r) == 1)));
        CATEGORIES.add(new RoleCategory("display.type.role.vigilante", 0xFF22BBCC,
                item -> item instanceof SRERole r && PlayerRoleWeightManager.getRoleType(r) == 5));
        CATEGORIES.add(new RoleCategory("display.type.role.killer", 0xFFCC2233,
                item -> item instanceof SRERole r && PlayerRoleWeightManager.getRoleType(r) == 4));
        // 中立阵营：聚合入口，点开后展开为二级细分（NEUTRAL_SUBCATEGORIES）
        CATEGORIES.add(new RoleCategory("display.type.role.neutral_all", 0xFFCCAA22,
                item -> item instanceof SRERole r && RoleTeam.NEUTRAL.matches(r)));
        CATEGORIES.add(new RoleCategory("screen.roleintroduce.category.modifier", 0xFF8877BB,
                item -> item instanceof SREModifier));
        CATEGORIES.add(new RoleCategory("screen.roleintroduce.category.item", 0x55FF22BB,
                item -> item instanceof Item || item instanceof CustomItemIntroEntry));
        CATEGORIES.add(new RoleCategory("screen.roleintroduce.category.potion", 0xFF66CCEE,
                item -> item instanceof IntroMobEffect || (item instanceof Item it && TMMDescEffects.isPotionItem(it))));
        // 地图模式：本张地图的信息 + 全部游戏模式（含分类、最少开局人数与模式介绍）
        CATEGORIES.add(new RoleCategory("screen.roleintroduce.category.other", 0xFFFF66AA,
                item -> item instanceof AreasSettings || item instanceof GameModeIntroEntry));
        // 专有名词：条目与文案全部来自独立语言文件夹 assets/term_intro/lang
        CATEGORIES.add(new RoleCategory("term_intro.category", TermIntroEntry.CATEGORY_COLOR,
                item -> item instanceof TermIntroEntry));
        // 赞助者：名单、说明、赞助入口与专属玩偶
        CATEGORIES.add(new RoleCategory("screen.roleintroduce.detail.sponsors", 0xFFE08AB0,
                item -> item instanceof Item it && io.wifi.starrailexpress.client.data.ClientSponsorCache.isSponsorPlush(it)));
    }

    static {
        // 下标 0 是「返回」：点击时不改变过滤，只退出二级菜单回到一级
        NEUTRAL_SUBCATEGORIES
                .add(new RoleCategory("screen.roleintroduce.category.back", COLOR_NEUTRAL_BAR, item -> true));
        // 展示顺序：偏好中立 → 杀手方中立 → 事件中立 → 特殊中立 → 独立胜利中立
        // 名称与配色直接取 RoleTeam（唯一权威来源）
        NEUTRAL_SUBCATEGORIES.add(new RoleCategory(RoleTeam.NEUTRAL_INNOCENT.displayKey(),
                RoleTeam.NEUTRAL_INNOCENT.color(),
                item -> item instanceof SRERole r && RoleTeam.NEUTRAL_INNOCENT.matches(r)));
        NEUTRAL_SUBCATEGORIES.add(new RoleCategory(RoleTeam.NEUTRAL_KILLER.displayKey(),
                RoleTeam.NEUTRAL_KILLER.color(),
                item -> item instanceof SRERole r && RoleTeam.NEUTRAL_KILLER.matches(r)));
        NEUTRAL_SUBCATEGORIES.add(new RoleCategory(RoleTeam.NEUTRAL_EVENT.displayKey(),
                RoleTeam.NEUTRAL_EVENT.color(),
                item -> item instanceof SRERole r && RoleTeam.NEUTRAL_EVENT.matches(r)));
        NEUTRAL_SUBCATEGORIES.add(new RoleCategory(RoleTeam.NEUTRAL_SPECIAL.displayKey(),
                RoleTeam.NEUTRAL_SPECIAL.color(),
                item -> item instanceof SRERole r && RoleTeam.NEUTRAL_SPECIAL.matches(r)));
        NEUTRAL_SUBCATEGORIES.add(new RoleCategory(RoleTeam.NEUTRAL_INDEPENDENT_WIN.displayKey(),
                RoleTeam.NEUTRAL_INDEPENDENT_WIN.color(),
                item -> item instanceof SRERole r && RoleTeam.NEUTRAL_INDEPENDENT_WIN.matches(r)));
    }

    private static final int MAX_USABLE_WIDTH = 700;
    private static final float USABLE_RATIO = 0.9f;
    private static final float LEFT_RATIO = 0.30f;

    private static final int PANEL_PAD = 6;
    private static final int CARD_H = 42;
    private static final int CARD_SPACING = 4;
    private static final int ICON_SIZE = 26;
    private static final int SCROLL_W = 7;
    private static final int SCROLL_MIN_THUMB = 20;
    private static final int BANNER_H = 26;

    private static final int TOP_BAR_H = 18;
    private static final int TOP_BAR_GAP = 6;
    private static final int TAB_GAP = 2;

    private static final int DETAIL_TAB_H = 18;
    private static final int DETAIL_TAB_GAP = 2;
    private static final int PONDER_BTN_W = 62;
    private static final int PONDER_BTN_H = 16;

    private static final ResourceLocation ICON_DEFAULT = SRE.watheId("textures/gui/sprites/hud/mood_happy.png");
    private static final Map<String, ResourceLocation> TYPE_ICON_MAP = new HashMap<>();
    static {
        TYPE_ICON_MAP.put("role_1", SRE.watheId("textures/gui/sprites/hud/mood_happy.png"));
        TYPE_ICON_MAP.put("role_2", Noellesroles.id("textures/gui/sprites/hud/mood_neu.png"));
        TYPE_ICON_MAP.put("role_3", Noellesroles.id("textures/gui/sprites/hud/mood_jester.png"));
        TYPE_ICON_MAP.put("role_4", SRE.watheId("textures/gui/sprites/hud/mood_killer.png"));
        TYPE_ICON_MAP.put("role_5", Noellesroles.id("textures/gui/sprites/hud/mood_vig.png"));
        TYPE_ICON_MAP.put("modifier", SRE.watheId("textures/gui/sprites/hud/mood_happy.png"));
    }

    private static ResourceLocation getTypeIcon(Object role) {
        if (role instanceof SRERole rrole)
            return HudMoodRenderer.getMoodTextureByTeam(rrole);
        return TYPE_ICON_MAP.getOrDefault("modifier", ICON_DEFAULT);
    }

    private final List<SRERole> availableRoles = new ArrayList<>();
    private final List<Object> filteredItems = new ArrayList<>();
    /** 搜索索引条目（职业 / 修饰符 / 物品 / 自定义物品 / 药水 / 地图模式 / 赞助者玩偶 / 专有名词 / 本张地图信息）。 */
    private final List<IntroSearchIndex.Entry> searchEntries = new ArrayList<>();
    /** 已通过「类别 + 玩法模式 + 标签」筛选的候选：与搜索词无关，只有筛选动作会重算。 */
    private final List<IntroSearchIndex.Entry> baseEntries = new ArrayList<>();
    /** 自定义物品条目按 id 复用，避免每次筛选重建对象导致「已选中项」失配。 */
    private final Map<String, CustomItemIntroEntry> customItemEntries = new HashMap<>();
    /** 搜索框输入后待应用的文本：下一帧渲染前统一应用，同一帧内的多次输入合并成一次过滤。 */
    private boolean searchPending = false;
    private String pendingSearchText = null;
    /** 标签页可见性缓存：只在选中条目 / 标签结构变化时重算，避免每帧重新计算各栏内容。 */
    private boolean[] tabVisibleCache = new boolean[0];
    /** 标签结构版本号：识别 {@code canSwitchTo} 内部返回上一页时重建了标签页。 */
    private int tabsGeneration = 0;
    /** 全部游戏模式条目缓存（惰性构建：按分类与展示顺序排列，注册完成后不会再变）。 */
    private List<GameModeIntroEntry> allGameModesCache = null;
    /** 全部游戏模式条目缓存对应的模式注册数量：数量变化时重建该缓存。 */
    private int allGameModesSize = -1;
    /** 索引构建时的内容签名；与当前签名不符说明语言 / 条目来源变了，需要重建索引。 */
    private long searchIndexSignature = Long.MIN_VALUE;

    /** 搜索索引条目的种类：把类别 / 模式筛选分派到各自的规则。 */
    private enum EntryKind {
        ROLE, MODIFIER, ITEM, CUSTOM_ITEM, EFFECT, GAME_MODE, SPONSOR_PLUSH, TERM, AREA
    }


    private int usableWidth, leftW, rightW;
    private int panelX, panelY, panelH;
    private int leftX, rightX;
    private int topBarY;

    private int selectedCategoryIndex = 0;
    /** 是否处于「中立阵营」展开后的二级细分菜单。 */
    private boolean inNeutralSubMenu = false;
    private final int[] tabX = new int[64];
    private final int[] tabW = new int[64];

    private final int[] modeBtnX = new int[IntroductionGameMode.values().length + 2];
    private final int[] modeBtnW = new int[IntroductionGameMode.values().length + 2];

    private int listScrollOffset = 0;
    private int maxListScroll = 0;
    private boolean isDraggingListScroll = false;
    private double dragListStartY = 0;
    private int dragListStartOffset = 0;

    private final Map<Object, Float> hoverAnims = new HashMap<>();

    private Object selectedRole = null;
    private int activeTabIndex = 0;
    private final List<DetailTab> tabs = new ArrayList<>();
    private boolean selectedRoleHasPonder = false;
    private long ponderHintUntil = 0L;

    private enum FocusArea {
        SEARCH, CATEGORY_BAR, LEFT_LIST, MODE_BUTTONS, RIGHT_TABS
    }

    private FocusArea currentFocusArea = FocusArea.SEARCH;

    private boolean isDraggingDetailScroll = false;
    private double dragDetailStartY = 0;
    private int dragDetailStartOffset = 0;

    private EditBox searchWidget = null;
    private String searchContent = null;
    private record Visit(Object entry, int tab, int scroll) {}
    private final Deque<Visit> history = new ArrayDeque<>();
    private String initialSkill;
    private final HashSet<ResourceLocation> NOW_ROUND_ROLES = new HashSet<>();
    private final HashSet<ResourceLocation> NOW_ROUND_MODIFIERS = new HashSet<>();

    public RoleIntroduceScreen() {
        super(Component.translatable("gui.roleintroduce.select_role.title"));
        availableRoles.addAll(Noellesroles.getAllRolesSorted(false));
        TMMDescEffects.ensureRegistered();
        filterFlags.clear();
        excludeFlags.clear();
        if (!RoleShopHandler.haveRegistered) {
            RoleShopHandler.shopRegister();
        }
        refreshNowRoundAllRolesAndModifiers();
    }

    private void refreshNowRoundAllRolesAndModifiers() {
        NOW_ROUND_ROLES.clear();
        NOW_ROUND_MODIFIERS.clear();
        if (SREClient.gameComponent != null) {
            NOW_ROUND_ROLES.addAll(SREClient.gameComponent.roleWorldComponent.getRoles().values().stream()
                    .map(t -> t.identifier()).toList());
        }
        if (SREClient.modifierComponent != null) {
            for (Set<SREModifier> value : SREClient.modifierComponent.getModifiers().values()) {
                NOW_ROUND_MODIFIERS.addAll(value.stream()
                        .map(t -> t.identifier()).toList());
            }
        }
    }

    public RoleIntroduceScreen(Screen parent) {
        this();
        this.parent = parent;
    }

    public RoleIntroduceScreen(Screen parent, Object sreRole) {
        this();
        this.parent = parent;
        this.selectedRole = sreRole;
        this.currentMode = IntroductionGameMode.CURRENT;
    }

    private static SRERole getRole(Player player) {
        if (SREClient.gameComponent != null)
            return SREClient.gameComponent.getRole(player);
        return null;
    }

    public RoleIntroduceScreen(Player player) {
        this(player, getRole(player));
        if (this.selectedRole != null)
            this.currentMode = IntroductionGameMode.CURRENT;

    }

    public RoleIntroduceScreen(Player player, SRERole sreRole) {
        this();
        this.selectedRole = sreRole;
        this.currentMode = IntroductionGameMode.CURRENT;

    }
    /** 从信件等入口打开，并停在这个职业上。用全部模式，避免本局过滤把隐藏池职业丢掉。 */
    public static void openOn(SRERole role) {
        openOn(role, null);
    }

    /** 打开职业介绍并停在指定职业上，返回时回到 {@code parent}。 */
    public static void openOn(SRERole role, Screen parent) {
        RoleIntroduceScreen screen = new RoleIntroduceScreen(parent);
        screen.selectedRole = role;
        screen.currentMode = IntroductionGameMode.ALL;
        screen.selectedCategoryIndex = categoryFor(role);
        Minecraft.getInstance().setScreen(screen);
    }

    /** 打开职业介绍的「修饰符」栏目并停在指定修饰符上，返回时回到 {@code parent}。 */
    public static void openOn(SREModifier modifier, Screen parent) {
        RoleIntroduceScreen screen = new RoleIntroduceScreen(parent);
        screen.selectedRole = modifier;
        screen.currentMode = IntroductionGameMode.ALL;
        screen.selectedCategoryIndex = MODIFIER_CATEGORY_INDEX;
        Minecraft.getInstance().setScreen(screen);
    }

    /**
     * 打开职业介绍的「地图模式」类别并停在指定的游戏模式上，返回时回到 {@code parent}。
     * <p>
     * 「开始模式」页面里每个模式后面的「?」按钮走这里。
     */
    public static void openOn(GameModeIntroEntry entry, Screen parent) {
        if (entry == null)
            return;
        RoleIntroduceScreen screen = new RoleIntroduceScreen(parent);
        screen.selectedRole = entry;
        screen.currentMode = IntroductionGameMode.ALL;
        screen.selectedCategoryIndex = MAP_MODE_CATEGORY_INDEX;
        Minecraft.getInstance().setScreen(screen);
    }

    /** 从地图等其他介绍界面跳入，关闭时返回原界面。 */
    public static void openReference(IntroLink link, Screen parent) {
        if (link.entry() == null) return;
        RoleIntroduceScreen screen = new RoleIntroduceScreen(parent);
        screen.selectedRole = link.entry();
        screen.initialSkill = link.skill();
        Minecraft.getInstance().setScreen(screen);
    }

    private static int categoryFor(SRERole role) {
        for (int i = 1; i < CATEGORIES.size(); i++) {
            if (CATEGORIES.get(i).filter.test(role)) {
                return i;
            }
        }
        return 0;
    }


    @Override
    protected void init() {
        super.init();
        if (currentMode == IntroductionGameMode.CURRENT && !SREClient.gameComponent.hasRole(SREClient.cached_player)
                && !SREClient.hasPenalty()) {
            currentMode = IntroductionGameMode.CURRENT_ROUND;
        }
        if ((currentMode == IntroductionGameMode.CURRENT || currentMode == IntroductionGameMode.CURRENT_ROUND)
                && (SREClient.gameComponent == null
                        || !SREClient.gameComponent.isRunning())) {
            currentMode = IntroductionGameMode.ALL;
        }
        computeLayout();
        initSearchBox();
        refreshFilter();
        if (selectedRole == null && !filteredItems.isEmpty())
            selectedRole = filteredItems.get(0);
        ensurePinnedVisible();
        onSelectionChanged(-1, initialSkill);
        initialSkill = null;
        setFocusArea(FocusArea.SEARCH);
    }
    private void ensurePinnedVisible() {
        if (!(selectedRole instanceof SRERole role)) {
            int idx = selectedRole == null ? -1 : filteredItems.indexOf(selectedRole);
            if (idx >= 0) {
                listScrollOffset = Mth.clamp(idx * (CARD_H + CARD_SPACING), 0, maxListScroll);
            }
            return;
        }
        if (indexOfSelected(role) < 0) {
            selectedCategoryIndex = 0;
            inNeutralSubMenu = false;
            refreshFilter();
        }
        int idx = indexOfSelected(role);
        if (idx < 0) {
            return;
        }
        if (filteredItems.get(idx) != selectedRole) {
            selectedRole = filteredItems.get(idx);
        }
        listScrollOffset = Mth.clamp(idx * (CARD_H + CARD_SPACING), 0, maxListScroll);
    }

    private int indexOfSelected(SRERole role) {
        for (int i = 0; i < filteredItems.size(); i++) {
            if (filteredItems.get(i) instanceof SRERole other && other.identifier().equals(role.identifier())) {
                return i;
            }
        }
        return -1;
    }


    private void goBack() {
        if (history.isEmpty()) return;
        Visit previous = history.removeLast();
        selectedRole = previous.entry();
        onSelectionChanged(previous.tab(), null);
        if (!tabs.isEmpty()) tabs.get(activeTabIndex).setScrollOffset(previous.scroll());
        setFocusArea(FocusArea.RIGHT_TABS);
    }

    private void clearPrevStatus() {
        if (history.isEmpty())
            return;
        history.clear();
        // 「返回」栏位的可见性依赖 history：清空后立刻重算缓存，否则会留下点了没反应的返回页签
        refreshTabVisibilityCache();
    }

    private void computeLayout() {
        boolean isSmall = this.height <= 300;
        usableWidth = Math.min((int) (width * USABLE_RATIO), MAX_USABLE_WIDTH);
        leftW = (int) (usableWidth * LEFT_RATIO);
        rightW = usableWidth - leftW;
        panelX = (width - usableWidth) / 2;
        panelY = 48;
        panelH = isSmall ? height - panelY - 20 : height - panelY - 42;
        leftX = panelX;
        rightX = panelX + leftW;
        topBarY = panelY - TOP_BAR_H - 4;

        int totalModeW = 0;
        for (IntroductionGameMode mode : IntroductionGameMode.values())
            totalModeW += font.width(Component.translatable(mode.labelKey)) + 20 + MODE_GAP;
        totalModeW -= MODE_GAP;
        modeButtonX = panelX + PANEL_PAD;
        modeButtonY = panelY + panelH - 24;
        modeButtonW = totalModeW;
    }

    private void initSearchBox() {
        int sx = leftX, sw = leftW - 2;
        if (searchWidget == null) {
            searchWidget = new EditBox(font, sx, topBarY, sw, TOP_BAR_H, Component.empty());
            searchWidget.setHint(
                    Component.translatable("screen.noellesroles.search.placeholder").withStyle(ChatFormatting.GRAY));
            // 输入不在这里直接过滤：只记下待应用文本，由下一帧渲染前统一处理。
            // 这样同一帧内的多次输入（粘贴 / 输入法连打）合并成一次过滤，按键回调里也不做重活。
            searchWidget.setResponder(text -> {
                pendingSearchText = text == null || text.isEmpty() ? null : text;
                searchPending = true;
            });
        } else {
            searchWidget.setPosition(sx, topBarY);
            searchWidget.setWidth(sw);
            removeWidget(searchWidget);
        }
        addRenderableWidget(searchWidget);
        updateSearchBoxColor();
    }

    /** 没有命中任何条目时把搜索框文字标红提示。 */
    private void updateSearchBoxColor() {
        if (searchWidget == null)
            return;
        boolean noResult = filteredItems.isEmpty() && searchContent != null && !searchContent.isEmpty();
        searchWidget.setTextColor(noResult ? 0xFFAA2222 : 0xFFFFFFFF);
    }

    /**
     * 应用搜索框里尚未生效的文本：每帧渲染前最多执行一次。
     * <p>
     * 只按查询文本过滤 {@link #baseEntries}（索引里已缓存小写名称 / ID / 拼音），
     * 并且只在选中条目真的变化时才重建右侧标签页与文档，避免每次按键整页重新排版。
     */
    private void applyPendingSearch() {
        if (!searchPending)
            return;
        searchPending = false;
        String text = pendingSearchText;
        if (Objects.equals(text, searchContent))
            return;
        clearPrevStatus();
        searchContent = text;
        listScrollOffset = 0;
        // 「当前 / 本局」筛选的结果取决于背包、当前职业与玩家状态，对局中会变：
        // 与旧实现一致，这两个模式下每次按键都重算基础列表，其它模式只按文本过滤缓存
        if (currentMode == IntroductionGameMode.CURRENT || currentMode == IntroductionGameMode.CURRENT_ROUND) {
            rebuildBaseEntries();
        }
        applyQueryFilter();
        Object newSelection = filteredItems.isEmpty() ? null : filteredItems.get(0);
        if (newSelection != selectedRole) {
            selectedRole = newSelection;
            onSelectionChanged();
        }
        updateSearchBoxColor();
    }

    @Override
    public void onClose() {
        this.minecraft.setScreen(parent);
    }

    /** 完整重算：类别、玩法模式、标签或条目内容变化时走这里（每次筛选动作只算一次）。 */
    private void refreshFilter() {
        rebuildSearchEntries();
        rebuildBaseEntries();
        applyQueryFilter();
    }

    /**
     * 枚举全部可搜索条目，名称与 ID 以惰性供应商的形式放进索引：
     * 条目第一次参与文本匹配时才解析文本、转小写、转拼音并缓存，界面没搜索时没有额外开销。
     * 只有筛选动作会重建这里，搜索按键不会。
     */
    private void rebuildSearchEntries() {
        searchEntries.clear();
        for (SRERole role : availableRoles) {
            searchEntries.add(new IntroSearchIndex.Entry(role, EntryKind.ROLE,
                    () -> RoleUtils.getRoleName(role).getString(),
                    () -> role.identifier().toString()));
        }
        for (SREModifier mod : HMLModifiers.MODIFIERS) {
            searchEntries.add(new IntroSearchIndex.Entry(mod, EntryKind.MODIFIER,
                    () -> mod.getName().getString(),
                    () -> mod.identifier().toString()));
        }
        for (Item item : TMMDescItems.introItems) {
            searchEntries.add(new IntroSearchIndex.Entry(item, EntryKind.ITEM,
                    () -> item.getDescription().getString(),
                    () -> BuiltInRegistries.ITEM.getKey(item).toString()));
        }
        CustomItemLoader.ensureClientIndexLoaded();
        List<CustomItemData> customItemData = CustomItemLoader.getAllData();
        Set<String> liveCustomItemIds = new HashSet<>();
        for (CustomItemData data : customItemData)
            liveCustomItemIds.add(data.id);
        // 只保留当前配置里还在的自定义物品条目，避免重载换 id 后旧条目在缓存里越积越多
        customItemEntries.keySet().retainAll(liveCustomItemIds);
        for (CustomItemData data : customItemData) {
            // 自定义物品按 id 复用条目对象，避免每次筛选都新建对象让「已选中项」失配
            CustomItemIntroEntry entry = customItemEntries.computeIfAbsent(data.id, CustomItemIntroEntry::new);
            searchEntries.add(new IntroSearchIndex.Entry(entry, EntryKind.CUSTOM_ITEM,
                    () -> entry.displayName().getString(),
                    entry::id));
        }
        for (IntroMobEffect effect : TMMDescEffects.introEffects) {
            searchEntries.add(new IntroSearchIndex.Entry(effect, EntryKind.EFFECT,
                    () -> effect.getDisplayName().getString(),
                    () -> effect.id().toString()));
        }
        if (SREClient.areaComponent != null && SREClient.areaComponent.areasSettings != null) {
            searchEntries.add(new IntroSearchIndex.Entry(SREClient.areaComponent.areasSettings, EntryKind.AREA,
                    null, null));
        }
        for (GameModeIntroEntry entry : allGameModes()) {
            searchEntries.add(new IntroSearchIndex.Entry(entry, EntryKind.GAME_MODE,
                    () -> entry.getName().getString(),
                    () -> entry.identifier().toString()));
        }
        for (Item item : io.wifi.starrailexpress.client.data.ClientSponsorCache.getPlushItems()) {
            searchEntries.add(new IntroSearchIndex.Entry(item, EntryKind.SPONSOR_PLUSH,
                    () -> item.getDescription().getString(),
                    () -> BuiltInRegistries.ITEM.getKey(item).toString()));
        }
        for (TermIntroEntry term : TermIntroEntry.ALL) {
            searchEntries.add(new IntroSearchIndex.Entry(term, EntryKind.TERM,
                    () -> term.getName().getString(),
                    () -> term.identifier().toString()));
        }
        searchIndexSignature = searchContentSignature();
    }

    /** 缓存全部游戏模式条目：按分类与展示顺序排列；模式注册数量变化（数据包重载）时重建。 */
    private List<GameModeIntroEntry> allGameModes() {
        int count = SREGameModes.GAME_MODES.size();
        if (allGameModesCache == null || allGameModesSize != count) {
            allGameModesCache = GameModeIntroEntry.all();
            allGameModesSize = count;
        }
        return allGameModesCache;
    }

    /**
     * 影响索引文本与条目集合的外部状态签名：语言实例、自定义物品代次、各类条目来源数量、
     * 游戏模式数量与本张地图信息的有无。
     * <p>
     * 任何一项变化都说明缓存里的名称 / 拼音 / 条目已经过期，必须重建索引，
     * 否则切语言或重载自定义物品后还会搜到旧名字。
     */
    private long searchContentSignature() {
        long h = 17;
        h = h * 31 + System.identityHashCode(Language.getInstance());
        h = h * 31 + CustomItemLoader.getGeneration();
        h = h * 31 + availableRoles.size();
        h = h * 31 + HMLModifiers.MODIFIERS.size();
        h = h * 31 + TMMDescItems.introItems.size();
        h = h * 31 + TMMDescEffects.introEffects.size();
        h = h * 31 + TermIntroEntry.ALL.size();
        h = h * 31 + io.wifi.starrailexpress.client.data.ClientSponsorCache.getPlushItems().size();
        h = h * 31 + SREGameModes.GAME_MODES.size();
        h = h * 31 + (SREClient.areaComponent != null && SREClient.areaComponent.areasSettings != null ? 1 : 0);
        return h;
    }

    /** 索引文本或条目来源变了（切语言、自定义物品重载、注册变化）就重建索引与基础列表。 */
    private void rebuildIndexIfStale() {
        if (searchIndexSignature == searchContentSignature())
            return;
        rebuildSearchEntries();
        rebuildBaseEntries();
    }

    /** 类别 + 玩法模式 + 标签筛选：与搜索词无关，搜索按键不会重算这里。 */
    private void rebuildBaseEntries() {
        baseEntries.clear();
        RoleCategory category = currentCategory();
        for (IntroSearchIndex.Entry entry : searchEntries) {
            if (!category.filter.test(entry.item()))
                continue;
            if (!passesMode(entry))
                continue;
            baseEntries.add(entry);
        }
    }

    /** 按条目种类分派到各自的模式筛选规则（与原逐类循环里的判定一一对应）。 */
    private boolean passesMode(IntroSearchIndex.Entry entry) {
        if (!(entry.tag() instanceof EntryKind kind))
            return false;
        return switch (kind) {
            case ROLE -> matchesMode((SRERole) entry.item());
            case MODIFIER -> matchesModifierMode((SREModifier) entry.item());
            case ITEM, SPONSOR_PLUSH -> matchesItemMode((Item) entry.item());
            case CUSTOM_ITEM -> matchesCustomItemMode((CustomItemIntroEntry) entry.item());
            case EFFECT -> matchesEffectMode((IntroMobEffect) entry.item());
            case GAME_MODE -> passesGameModeEntry((GameModeIntroEntry) entry.item());
            case TERM -> matchesTermMode();
            // 本张地图的信息只在「当前 / 本局」筛选下列出（原实现只在这两种模式下收集它）
            case AREA -> currentMode == IntroductionGameMode.CURRENT
                    || currentMode == IntroductionGameMode.CURRENT_ROUND;
        };
    }

    /**
     * 地图模式条目：对局中处于「当前 / 本局」筛选时只列本局正在跑的模式，其它情况列出全部已注册模式；
     * 再叠加上标签筛选下的可见性规则。
     */
    private boolean passesGameModeEntry(GameModeIntroEntry entry) {
        if (currentMode == IntroductionGameMode.CURRENT || currentMode == IntroductionGameMode.CURRENT_ROUND) {
            GameMode running = runningGameMode();
            if (running == null || !entry.isRunningMode(running))
                return false;
        }
        return matchesGameModeIntroMode();
    }

    /**
     * 只按搜索框文本过滤 {@link #baseEntries}，再整理列表顺序与滚动范围。
     * <p>
     * 每条目的名称 / ID / 拼音都已缓存在索引里，这里只做 {@code String#contains}
     * （以及把查询词转一次小写），没有翻译解析与拼音转换。
     */
    private void applyQueryFilter() {
        // 切语言 / 自定义物品重载 / 注册变化后索引里的名称与拼音会过期，先按内容签名校验一次
        rebuildIndexIfStale();
        filteredItems.clear();
        String query = searchContent == null || searchContent.isEmpty()
                ? null
                : searchContent.toLowerCase(Locale.ROOT);
        for (IntroSearchIndex.Entry entry : baseEntries) {
            // 本张地图的信息与旧实现一致：不受搜索词影响
            if (query != null && entry.tag() != EntryKind.AREA && !entry.matches(query))
                continue;
            filteredItems.add(entry.item());
        }
        // 所有列表视图都按统一的「大阵营顺序 + 中立细分顺序」排序：
        // 平民 → 警长 → 杀手 → 中立（偏好→杀手方→事件→特殊→独立胜利）→ 其它（修饰符/物品等）
        // 「中立」这个大阵营不会整体提前，只是在轮到展示中立那一段时，内部再细分排序。
        sortItemsByFaction();
        int totalH = filteredItems.size() * (CARD_H + CARD_SPACING) - CARD_SPACING;
        maxListScroll = Math.max(0, totalH - listAreaH());
        listScrollOffset = Mth.clamp(listScrollOffset, 0, maxListScroll);
    }

    /**
     * 把所有 {@link SRERole} 条目按阵营顺序排序，非 SRERole 条目（修饰符 / 物品 / 药水 / 其他）保持原有相对顺序置于最后。
     * 同阵营内部保持原顺序（{@code List.sort} 稳定）。
     */
    private void sortItemsByFaction() {
        List<Object> roles = new ArrayList<>();
        List<Object> others = new ArrayList<>();
        for (Object o : filteredItems) {
            if (o instanceof SRERole) {
                roles.add(o);
            } else {
                others.add(o);
            }
        }
        if (!roles.isEmpty()) {
            roles.sort(java.util.Comparator.comparingInt(o -> factionDisplayOrder((SRERole) o)));
        }
        filteredItems.clear();
        filteredItems.addAll(roles);
        filteredItems.addAll(others);
    }

    /** 大阵营顺序 + 中立细分顺序，数值越小越靠前。 */
    private static int factionDisplayOrder(SRERole role) {
        RoleTeam team = RoleTeam.of(role);
        if (team == null) {
            return 400; // 未归类职业置于最后
        }
        return switch (team) {
            case CIVILIAN -> 0; // 平民
            case SHERIFF -> 1; // 警长
            case KILLER -> 2; // 杀手
            // 中立内部细分：偏好 → 杀手方 → 事件 → 特殊 → 独立胜利
            case NEUTRAL_INNOCENT -> 310;
            case NEUTRAL_KILLER -> 320;
            case NEUTRAL_EVENT -> 330;
            case NEUTRAL_SPECIAL -> 340;
            case NEUTRAL_INDEPENDENT_WIN -> 350;
            case NEUTRAL -> 360; // 其它未细分中立兜底
            default -> 400;
        };
    }

    private boolean matchesMode(SRERole role) {
        return switch (currentMode) {
            case ALL -> true;
            case MURDER -> !role.isOtherModeRole();
            case ECHO -> role.getFlags().contains(EchoRoles.ECHO_MODE_FLAG);
            case FILTER -> matchesFlagFilter(role);
            case CURRENT -> {
                if (this.minecraft.player == null || SREClient.gameComponent == null)
                    yield false;
                var nowRole = SREClient.gameComponent.getRole(this.minecraft.player);
                if (nowRole == null)
                    yield false;
                yield RoleUtils.compareRole(role, nowRole);
            }
            case CURRENT_ROUND -> {
                if (this.minecraft.player == null || SREClient.gameComponent == null)
                    yield false;
                if (!GameUtils.isPlayerEliminated(minecraft.player)) {
                    yield false;
                }
                if (DeathPenaltyComponent.hasPenalty(minecraft.player)) {
                    yield false;
                }
                // yield SREClient.gameComponent.roleWorldComponent.hasRole(role);
                if (role == null)
                    yield false;
                yield NOW_ROUND_ROLES.contains(role.identifier());
            }
        };
    }

    private boolean matchesFlagFilter(SREAbstractInfoClass obj) {
        if (!filterFlags.isEmpty() && !obj.isFlagWithInner(filterFlags))
            return false;
        if (!excludeFlags.isEmpty() && obj.hasAnyFlagWithInner(excludeFlags))
            return false;
        return true;
    }


    private boolean matchesModifierMode(SREModifier mod) {
        return switch (currentMode) {
            case ALL -> true;
            case MURDER -> !mod.isOtherModeRole();
            case ECHO -> false;
            case FILTER -> matchesFlagFilter(mod);
            case CURRENT -> {
                if (this.minecraft.player == null || SREClient.modifierComponent == null)
                    yield false;
                if ((GameUtils.isPlayerAliveAndSurvival(this.minecraft.player)
                        || DeathPenaltyComponent.hasStrictPenalty(this.minecraft.player))) {
                    // 未似不可见
                    if (SREClient.modifierComponent.isHiddenForPlayer(this.minecraft.player.getUUID(), mod))
                        yield false;
                }
                yield SREClient.modifierComponent.isModifier(minecraft.player, mod);
            }
            case CURRENT_ROUND -> {
                if (this.minecraft.player == null || SREClient.modifierComponent == null)
                    yield false;
                if ((GameUtils.isPlayerAliveAndSurvival(this.minecraft.player)
                        || DeathPenaltyComponent.hasStrictPenalty(this.minecraft.player))) {
                    // 未似不可见
                    yield false;
                }
                if (mod == null)
                    yield false;
                yield NOW_ROUND_MODIFIERS.contains(mod.identifier());
            }
        };
    }

    private boolean matchesItemMode(Item item) {
        String path = BuiltInRegistries.ITEM.getKey(item).getPath();
        return switch (currentMode) {
            case ALL -> true;
            case MURDER -> !isOtherModeItem(path);
            case ECHO -> false;
            case FILTER -> filterFlags.isEmpty();
            case CURRENT -> {
                if (this.minecraft.player == null || this.minecraft.player.getInventory() == null)
                    yield false;
                yield this.minecraft.player.getInventory().hasAnyMatching((it) -> it.is(item));
            }
            case CURRENT_ROUND -> {
                yield false;
            }
        };
    }


    /** 自定义列车物品按 id 过滤：所有自定义物品共用同一个注册物品，只能按栈上的自定义 id 区分。 */
    private boolean matchesCustomItemMode(CustomItemIntroEntry entry) {
        return switch (currentMode) {
            case ALL, MURDER -> true;
            case ECHO -> false;
            case FILTER -> filterFlags.isEmpty();
            case CURRENT -> {
                if (this.minecraft.player == null || this.minecraft.player.getInventory() == null)
                    yield false;
                String id = entry.id();
                yield this.minecraft.player.getInventory().hasAnyMatching(
                        (stack) -> id.equals(CustomItemLoader.getCustomItemId(stack)));
            }
            case CURRENT_ROUND -> false;
        };
    }

    private boolean isOtherModeItem(String path) {
        return path.equals("magnifying_glass") || path.equals("chewing") || path.equals("clip")
                || path.equals("steel_ball") || path.equals("reversing_card") || path.equals("telephone")
                || path.equals("hot_potato");
    }

    private boolean matchesEffectMode(IntroMobEffect effect) {
        return switch (currentMode) {
            case ALL, MURDER -> true;
            case ECHO -> false;
            case FILTER -> filterFlags.isEmpty();
            case CURRENT -> this.minecraft != null && this.minecraft.player != null
                    && this.minecraft.player.hasEffect(effect.holder);
            case CURRENT_ROUND -> {
                if (this.minecraft == null || this.minecraft.level == null)
                    yield false;
                for (Player player : this.minecraft.level.players()) {
                    if (player.hasEffect(effect.holder))
                        yield true;
                }
                yield false;
            }
        };
    }

    /**
     * 地图模式条目在各筛选模式下的可见性。
     *
     * <p>地图模式条目没有职业/修饰符那样的标签，标签筛选时与物品、效果保持一致：
     * 选了「包含标签」就不再混进列表，只设「排除标签」时才保留。
     */
    private boolean matchesGameModeIntroMode() {
        return switch (currentMode) {
            case ALL, MURDER, CURRENT, CURRENT_ROUND, ECHO -> true;
            case FILTER -> filterFlags.isEmpty();
        };
    }

    /**
     * 专有名词在各筛选模式下的可见性。
     *
     * <p>专有名词与对局无关，除标签筛选外都可查阅；标签筛选时与物品、效果一致，
     * 只在未选包含标签时列出，避免筛选结果里永远夹着全部专有名词。
     */
    private boolean matchesTermMode() {
        return switch (currentMode) {
            case ALL, MURDER, CURRENT, CURRENT_ROUND, ECHO -> true;
            case FILTER -> filterFlags.isEmpty();
        };
    }

    /** 赞助者玩偶（物品）在各筛选模式下的可见性：标签筛选时与物品一致。 */
    private boolean matchesSponsorPlushMode() {
        return switch (currentMode) {
            case ALL, MURDER, CURRENT, CURRENT_ROUND, ECHO -> true;
            case FILTER -> filterFlags.isEmpty();
        };
    }

    /** 当前正在展示的分类列表：二级细分菜单或一级分类。 */
    private List<RoleCategory> currentCategories() {
        return inNeutralSubMenu ? NEUTRAL_SUBCATEGORIES : CATEGORIES;
    }

    private RoleCategory currentCategory() {
        List<RoleCategory> cats = currentCategories();
        return (selectedCategoryIndex >= 0 && selectedCategoryIndex < cats.size())
                ? cats.get(selectedCategoryIndex)
                : cats.get(0);
    }

    private boolean isSponsorCategory() {
        return !inNeutralSubMenu && selectedCategoryIndex >= 0 && selectedCategoryIndex < CATEGORIES.size()
                && "screen.roleintroduce.detail.sponsors".equals(CATEGORIES.get(selectedCategoryIndex).labelKey);
    }

    /** 切换分类后：若原先选中的条目已不在新过滤结果里，改为选中第一条。 */
    private void resetSelectionAfterFilter() {
        if (isSponsorCategory()) {
            clearPrevStatus();
            selectedRole = null;
            onSelectionChanged();
            return;
        }
        // 「地图模式」类别：优先停在本局正在进行的模式（对局外则停在本张地图的信息）
        if (isMapModeCategory() && !filteredItems.contains(selectedRole)) {
            Object preferred = preferredMapModeEntry();
            if (preferred != null) {
                clearPrevStatus();
                selectedRole = preferred;
                onSelectionChanged();
                return;
            }
        }
        if (selectedRole != null && !filteredItems.contains(selectedRole)) {
            clearPrevStatus();
            selectedRole = filteredItems.isEmpty() ? null : filteredItems.get(0);
            onSelectionChanged();
        }
    }

    /** 一级菜单里当前是否是「地图模式」类别。 */
    private boolean isMapModeCategory() {
        return !inNeutralSubMenu && selectedCategoryIndex == MAP_MODE_CATEGORY_INDEX;
    }

    /**
     * 「地图模式」类别切换过来时的默认选中项：
     * 本局正在运行的模式 → 本张地图的信息 → 列表第一条。
     */
    private Object preferredMapModeEntry() {
        GameMode running = runningGameMode();
        if (running != null) {
            for (Object o : filteredItems) {
                if (o instanceof GameModeIntroEntry entry && entry.isRunningMode(running))
                    return o;
            }
        }
        for (Object o : filteredItems) {
            if (o instanceof AreasSettings)
                return o;
        }
        return filteredItems.isEmpty() ? null : filteredItems.get(0);
    }

    /** 本局正在运行的游戏模式；当前没有对局时返回 {@code null}。 */
    private static GameMode runningGameMode() {
        if (SREClient.gameComponent == null || !SREClient.gameComponent.isRunning())
            return null;
        return SREClient.gameComponent.getGameMode();
    }

    private int listAreaH() {
        return panelH - PANEL_PAD * 2 - 24;
    }

    // ══════════════════════════════════════════════════════════════════
    // 标签页系统
    // ══════════════════════════════════════════════════════════════════
    public interface DetailTab {
        Component getTitle();

        default boolean mouseClicked(double mouseX, double mouseY, int button,
                int contentX, int contentY, int contentW, int contentH) {
            return false; // 默认不处理
        }

        boolean isVisible();

        void render(GuiGraphics g, int x, int y, int w, int h, int mouseX, int mouseY, float partialTick);

        int getScrollOffset();

        int getMaxScroll();

        void setScrollOffset(int offset);

        int getContentHeight();

        default boolean canSwitchTo() {
            return isVisible();
        };

        void onSwitchTo();

        default int getColor() {
            return 0xFFDDDDDD;
        }

        default void onSwitchAway() {
        }
    }

    public abstract class AbstractTextTab implements DetailTab {
        protected IntroDocument document;
        private int scrollOffset;
        private int maxScroll;

        @Override
        public void render(GuiGraphics g, int x, int y, int w, int h, int mouseX, int mouseY, float partialTick) {
            document.render(g, x, y, h, scrollOffset, mouseX, mouseY);
        }

        @Override
        public boolean mouseClicked(double mx, double my, int button, int x, int y, int w, int h) {
            if (button != 0) return false;
            IntroLink link = document.linkAt(mx - x, my - y, h, scrollOffset);
            if (link != null && link.entry() != null) {
                navigateTo(link.entry(), link.skill());
                minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1f));
                return true;
            }
            if (document.handleMediaClick(mx - x, my - y, h, scrollOffset, RoleIntroduceScreen.this)) {
                minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1f));
                return true;
            }
            return false;
        }

        @Override
        public int getScrollOffset() {
            return scrollOffset;
        }

        @Override
        public int getMaxScroll() {
            return maxScroll;
        }

        @Override
        public void setScrollOffset(int offset) {
            this.scrollOffset = Mth.clamp(offset, 0, maxScroll);
        }

        @Override
        public int getContentHeight() {
            return document.height();
        }

        @Override
        public void onSwitchTo() {
            document = new IntroDocument(font, rightW - PANEL_PAD * 2 - SCROLL_W - 2, selectedRole);
            prepareLines();
            maxScroll = Math.max(0, document.height() - getRightContentHeight());
            scrollOffset = 0;
        }

        @Override
        public boolean isVisible() {
            if (selectedRole == null)
                return false;
            if ((selectedRole instanceof AreasSettings))
                return false;
            // 游戏模式条目只使用自己的「模式介绍」栏位
            if (selectedRole instanceof GameModeIntroEntry)
                return false;
            return true;
        }

        protected abstract void prepareLines();
    }

    private class RelatedObjectTab implements DetailTab {
        private int scrollOffset = 0;
        private int maxScroll = 0;
        private int contentHeight = 0;

        // 三个角色分组
        private final List<SRERole> occupationRoles = new ArrayList<>();
        private final List<SRERole> oppositeRoles = new ArrayList<>();
        private final List<SRERole> otherRoles = new ArrayList<>();
        // 修饰符和物品
        private final List<SREModifier> relatedModifiers = new ArrayList<>();
        // 互斥修饰符（选中项为修饰符时才有内容），对应互斥职业的 oppositeRoles
        private final List<SREModifier> oppositeModifiers = new ArrayList<>();
        private final List<Item> relatedItems = new ArrayList<>();
        private MutableComponent otherRoleName = Component.translatable("screen.roleintroduce.related.other");

        private static final int ITEM_H = 30;
        private static final int TITLE_H = 18;
        private static final int GAP = 4;

        @Override
        public Component getTitle() {
            return Component.translatable("screen.roleintroduce.detail.related");
        }

        @Override
        public boolean isVisible() {
            if (selectedRole == null)
                return false;
            if (!(selectedRole instanceof SREAbstractInfoClass))
                return false;
            fetchRelatedObjects();
            if (occupationRoles.isEmpty() &&
                    oppositeRoles.isEmpty() &&
                    oppositeModifiers.isEmpty() &&
                    otherRoles.isEmpty() &&
                    relatedModifiers.isEmpty() &&
                    relatedItems.isEmpty())
                return false;
            return true;
        }

        @Override
        public void onSwitchTo() {
            fetchRelatedObjects();
            computeContentHeight();
            scrollOffset = 0;
        }

        private void fetchRelatedObjects() {
            {
                occupationRoles.clear();
                oppositeRoles.clear();
                oppositeModifiers.clear();
                otherRoles.clear();
                relatedModifiers.clear();
                relatedItems.clear();
            }
            {
                List<SRERole> localoccupationRoles = new ArrayList<>();
                List<SRERole> localoppositeRoles = new ArrayList<>();
                List<SREModifier> localoppositeModifiers = new ArrayList<>();
                List<SRERole> localotherRoles = new ArrayList<>();
                List<SREModifier> localrelatedModifiers = new ArrayList<>();
                List<Item> localrelatedItems = new ArrayList<>();
                if (selectedRole instanceof SREAbstractInfoClass abic) {
                    if (abic instanceof SRERole role) {
                        localoccupationRoles.addAll(role.getoccupationRoles());
                        localotherRoles.addAll(role.occupationedRoles);
                        localoppositeRoles.addAll(role.getOpposingRoles());
                    }
                    if (abic instanceof SREModifier modifier) {
                        localoppositeModifiers.addAll(modifier.getOpposingModifiers());
                    }
                    localotherRoles.addAll(abic.getRelatedRoles());
                    localrelatedModifiers.addAll(abic.getRelatedModifiers());
                    localrelatedItems.addAll(abic.getRelatedItems());
                }
                if (localoccupationRoles.isEmpty() && localoppositeRoles.isEmpty()) {
                    otherRoleName = Component.translatable("screen.roleintroduce.related.other.only");
                } else {
                    otherRoleName = Component.translatable("screen.roleintroduce.related.other");
                }
                {
                    occupationRoles.addAll(new LinkedHashSet<>(localoccupationRoles));
                    oppositeRoles.addAll(new LinkedHashSet<>(localoppositeRoles));
                    oppositeModifiers.addAll(new LinkedHashSet<>(localoppositeModifiers));
                    otherRoles.addAll(new LinkedHashSet<>(localotherRoles));
                    relatedModifiers.addAll(new LinkedHashSet<>(localrelatedModifiers));
                    relatedItems.addAll(new LinkedHashSet<>(localrelatedItems));
                }
            }

        }

        private void computeContentHeight() {
            int h = 0;
            h += getGroupHeight(occupationRoles);
            h += getGroupHeight(oppositeRoles);
            h += getGroupHeight(oppositeModifiers);
            h += getGroupHeight(otherRoles);
            h += getGroupHeight(relatedModifiers);
            h += getGroupHeight(relatedItems);
            contentHeight = h;
            maxScroll = Math.max(0, h - getRightContentHeight());
        }

        private int getGroupHeight(Collection<?> list) {
            if (list.isEmpty())
                return 0;
            return TITLE_H + GAP + list.size() * (ITEM_H + GAP);
        }

        @Override
        public void render(GuiGraphics g, int x, int y, int w, int h, int mouseX, int mouseY, float partialTick) {
            g.enableScissor(x, y, x + w, y + h);

            int curY = y - scrollOffset;
            curY = drawGroup(g, x, y, h, curY, w, occupationRoles,
                    Component.translatable("screen.roleintroduce.related.occupation").withStyle(ChatFormatting.BOLD,
                            ChatFormatting.GREEN),
                    mouseX, mouseY);
            curY = drawGroup(g, x, y, h, curY, w, oppositeRoles,
                    Component.translatable("screen.roleintroduce.related.opposite").withStyle(ChatFormatting.BOLD,
                            ChatFormatting.RED),
                    mouseX, mouseY);
            curY = drawGroup(g, x, y, h, curY, w, oppositeModifiers,
                    Component.translatable("screen.roleintroduce.related.opposite_modifiers")
                            .withStyle(ChatFormatting.BOLD, ChatFormatting.RED),
                    mouseX, mouseY);
            curY = drawGroup(g, x, y, h, curY, w, otherRoles,
                    otherRoleName.withStyle(ChatFormatting.BOLD,
                            ChatFormatting.AQUA),
                    mouseX, mouseY);
            curY = drawGroup(g, x, y, h, curY, w, relatedModifiers,
                    Component.translatable("screen.roleintroduce.related.modifiers").withStyle(ChatFormatting.BOLD,
                            ChatFormatting.LIGHT_PURPLE),
                    mouseX, mouseY);
            curY = drawGroup(g, x, y, h, curY, w, relatedItems,
                    Component.translatable("screen.roleintroduce.related.items").withStyle(ChatFormatting.BOLD,
                            ChatFormatting.YELLOW),
                    mouseX, mouseY);

            g.disableScissor();
            maxScroll = Math.max(0, contentHeight - h);
        }

        private int drawGroup(GuiGraphics g, int contentX, int contentY, int contentH, int y, int w,
                Collection<?> list, Component title, int mouseX, int mouseY) {
            if (list.isEmpty())
                return y;

            if (y + TITLE_H > contentY && y < contentY + contentH) {
                g.drawString(font, title, contentX + 2, y + GAP + TITLE_H / 2 - font.lineHeight / 2, 0xFFFFFF);
            }
            y += TITLE_H + GAP;
            int i = 1;
            for (Object obj : list) {
                if (y + ITEM_H > contentY && y < contentY + contentH) {
                    boolean hovered = isInRect(mouseX, mouseY, contentX, y, w, ITEM_H);
                    if (hovered) {
                        g.fill(contentX, y, contentX + w, y + ITEM_H, 0x22FFFFFF);
                    }
                    Component name = RoleUtils.getRoleOrModifierOrItemName(obj);
                    String numText = "" + i;
                    Component idtext = Component.literal(RoleUtils.getRoleOrModifierOrItemIdentifier(obj).toString());
                    int num_w = 32;
                    int color = RoleUtils.getRoleOrModifierOrItemColor(obj);
                    g.drawString(font,
                            numText,
                            contentX + (num_w - font.width(numText)) / 2,
                            y + (ITEM_H - font.lineHeight) / 2, 0xffffffff);
                    g.fill(contentX + num_w - 2, y + 2, contentX + num_w - 1, y + ITEM_H - 3, 0x20FFFFFF);
                    // 职业名前显示所属阵营的阵营旗帜图标（修饰符 / 物品没有阵营，不画）
                    int nameX = contentX + 6 + num_w;
                    int nameY = y + (ITEM_H / 2 - font.lineHeight - 1);
                    ResourceLocation factionFlag = obj instanceof SRERole teamRole
                            ? HudMoodRenderer.getMoodTextureByTeam(teamRole)
                            : null;
                    if (factionFlag != null) {
                        int flagSize = 10;
                        g.blit(factionFlag, nameX, nameY + (font.lineHeight - flagSize) / 2, 0f, 0f,
                                flagSize, flagSize, flagSize, flagSize);
                        nameX += flagSize + 2;
                    }
                    g.drawString(font,
                            Component.translatable("%s", name.copy().withColor(color))
                                    .withStyle(ChatFormatting.WHITE),
                            nameX,
                            nameY, 0xffffffff);
                    g.drawString(font, idtext.copy()
                            .withStyle(ChatFormatting.DARK_GRAY),
                            contentX + 6 + num_w,
                            y + (ITEM_H / 2 + 1), 0xffffffff);
                    g.fill(contentX + 4, y + ITEM_H - 1, contentX + w - 4, y + ITEM_H, 0x20FFFFFF);
                    if (hovered) {
                        List<FormattedCharSequence> tooltip = new ArrayList<>();
                        tooltip.addAll(font.split(name, w));
                        tooltip.addAll(font.split(idtext.copy().withStyle(ChatFormatting.DARK_GRAY), w));
                        g.renderTooltip(font, tooltip, mouseX, mouseY);
                    }
                }
                i++;
                y += ITEM_H + GAP;
            }
            return y;
        }

        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int button,
                int contentX, int contentY, int contentW, int contentH) {
            if (button != 0)
                return false;

            int relY = (int) mouseY - contentY + scrollOffset;
            int curY = 0;

            // 依次检查每个分组，按顺序：relatedRoles → oppositeRoles → otherRoles → modifiers → items
            if (!occupationRoles.isEmpty()) {
                curY += TITLE_H + GAP;
                int idx = (relY - curY) / (ITEM_H + GAP);
                if (relY >= curY && idx >= 0 && idx < occupationRoles.size()) {
                    RoleIntroduceScreen.this.navigateToItem(occupationRoles.get(idx));
                    minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1f));
                    return true;
                }
                curY += occupationRoles.size() * (ITEM_H + GAP);
            }

            if (!oppositeRoles.isEmpty()) {
                curY += TITLE_H + GAP;
                int idx = (relY - curY) / (ITEM_H + GAP);
                if (relY >= curY && idx >= 0 && idx < oppositeRoles.size()) {
                    RoleIntroduceScreen.this.navigateToItem(oppositeRoles.get(idx));
                    minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1f));
                    return true;
                }
                curY += oppositeRoles.size() * (ITEM_H + GAP);
            }

            if (!oppositeModifiers.isEmpty()) {
                curY += TITLE_H + GAP;
                int idx = (relY - curY) / (ITEM_H + GAP);
                if (relY >= curY && idx >= 0 && idx < oppositeModifiers.size()) {
                    RoleIntroduceScreen.this.navigateToItem(oppositeModifiers.get(idx));
                    minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1f));
                    return true;
                }
                curY += oppositeModifiers.size() * (ITEM_H + GAP);
            }

            if (!otherRoles.isEmpty()) {
                curY += TITLE_H + GAP;
                int idx = (relY - curY) / (ITEM_H + GAP);
                if (relY >= curY && idx >= 0 && idx < otherRoles.size()) {
                    RoleIntroduceScreen.this.navigateToItem(otherRoles.get(idx));
                    minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1f));
                    return true;
                }
                curY += otherRoles.size() * (ITEM_H + GAP);
            }

            if (!relatedModifiers.isEmpty()) {
                curY += TITLE_H + GAP;
                int idx = (relY - curY) / (ITEM_H + GAP);
                if (relY >= curY && idx >= 0 && idx < relatedModifiers.size()) {
                    RoleIntroduceScreen.this.navigateToItem(relatedModifiers.get(idx));
                    minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1f));
                    return true;
                }
                curY += relatedModifiers.size() * (ITEM_H + GAP);
            }

            if (!relatedItems.isEmpty()) {
                curY += TITLE_H + GAP;
                int idx = (relY - curY) / (ITEM_H + GAP);
                if (relY >= curY && idx >= 0 && idx < relatedItems.size()) {
                    RoleIntroduceScreen.this.navigateToItem(relatedItems.get(idx));
                    minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1f));
                    return true;
                }
            }

            return false;
        }

        @Override
        public int getScrollOffset() {
            return scrollOffset;
        }

        @Override
        public int getMaxScroll() {
            return maxScroll;
        }

        @Override
        public void setScrollOffset(int offset) {
            this.scrollOffset = Mth.clamp(offset, 0, maxScroll);
        }

        @Override
        public int getContentHeight() {
            return contentHeight;
        }

        @Override
        public void onSwitchAway() {
            // 无需操作
        }

        @Override
        public int getColor() {
            return 0xFFBB88AA;
        }
    }

    private class InitialItemTab implements DetailTab {
        private int scrollOffset = 0;
        private int maxScroll = 0;
        private final ArrayList<ItemStack> entries = new ArrayList<>();
        private List<FormattedCharSequence> headerLines = new ArrayList<>(); // 顶部描述文本
        private static final int ITEM_H = 32;
        private static final int TEXT_GAP = 2;
        private static final int LINE_H = 9 + 2; // 描述行高

        @Override
        public Component getTitle() {
            return Component.translatable("screen.roleintroduce.detail.initial_item");
        }

        @Override
        public boolean isVisible() {
            if (!(selectedRole instanceof SRERole role))
                return false;
            entries.clear();
            entries.addAll(getInitialItems(role));
            return !entries.isEmpty();
        }

        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int button,
                int contentX, int contentY, int contentW, int contentH) {
            if (button != 0)
                return false;
            Item item = getItemAt(mouseX, mouseY, contentX, contentY, contentW, contentH);
            if (item != null && navigateToItem(item)) {
                minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1f));
                return true;
            }
            return false;
        }

        public Item getItemAt(double mouseX, double mouseY, int x, int y, int w, int h) {
            int headerOffset = headerLines.isEmpty() ? 0 : headerLines.size() * LINE_H + 2;
            int relY = (int) mouseY - y + scrollOffset - headerOffset;
            int idx = relY / ITEM_H;
            if (relY >= 0 && idx >= 0 && idx < entries.size()) {
                return entries.get(idx).getItem();
            }
            return null;
        }

        private ArrayList<ItemStack> getInitialItems(SRERole role) {
            return RoleInitialItems.getInitialItemsForRole(role);
        }

        @Override
        public void render(GuiGraphics g, int x, int y, int w, int h, int mouseX, int mouseY, float partialTick) {
            g.enableScissor(x, y, x + w, y + h);
            int currentY = y - scrollOffset;
            // 绘制顶部描述文本（支持多行自动换行）
            if (headerLines != null && !headerLines.isEmpty()) {
                for (FormattedCharSequence line : headerLines) {
                    if (currentY + LINE_H > y && currentY < y + h) {
                        g.drawString(font, line, x + 4, currentY, 0xFFAAAAAA);
                    }
                    currentY += LINE_H;
                }
                currentY += 2; // 与物品列表的间隔
            }
            int headerOffset = headerLines.isEmpty() ? 0 : headerLines.size() * LINE_H + 2;

            int hoveredIdx = -1;
            if (mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h) {
                int relY = mouseY - y + scrollOffset - headerOffset;
                int idx = relY / ITEM_H;
                if (relY >= 0 && idx >= 0 && idx < entries.size()) {
                    hoveredIdx = idx;
                }
            }
            int itemY = currentY;
            // 绘制物品列表
            for (int i = 0; i < entries.size(); i++) {
                ItemStack stack = entries.get(i);
                if (stack != null && itemY + ITEM_H > y && itemY < y + h) {
                    if (i == hoveredIdx) {
                        g.fill(x, itemY, x + w, itemY + ITEM_H, 0x22FFFFFF);
                    }
                    g.renderItem(stack, x + 10, itemY + (ITEM_H - 16) / 2);
                    Component nameText = stack.getHoverName().copy().withStyle(ChatFormatting.WHITE);
                    Component idText = Component.literal(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString())
                            .withStyle(ChatFormatting.DARK_GRAY);
                    int textX = x + 32;
                    int lineH = font.lineHeight;
                    int blockHeight = lineH * 2 + TEXT_GAP;
                    int blockTop = itemY + (ITEM_H - blockHeight) / 2;
                    g.drawString(font, nameText, textX, blockTop, 0xFFFFFF);
                    g.drawString(font, idText, textX, blockTop + lineH + TEXT_GAP, 0xFFFFFFFF);
                    if (i < entries.size() - 1) {
                        g.fill(x + 4, itemY + ITEM_H - 1, x + w - 4, itemY + ITEM_H, 0x20FFFFFF);
                    }
                }
                itemY += ITEM_H;
            }
            g.disableScissor();

            // 更新最大滚动
            int totalH = getContentHeight();
            maxScroll = Math.max(0, totalH - h);

            // 物品悬停提示（不含描述区域）
            if (mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h) {
                int relY = mouseY - y + scrollOffset - headerOffset;
                if (relY >= 0) {
                    int idx = relY / ITEM_H;
                    if (idx >= 0 && idx < entries.size()) {
                        ItemStack stack = entries.get(idx);
                        if (stack != null && !stack.isEmpty()) {
                            try {
                                List<Component> tooltipLines;
                                TooltipFlag tooltipFlag = minecraft.options.advancedItemTooltips ? TooltipFlag.ADVANCED
                                        : TooltipFlag.NORMAL;
                                Item.TooltipContext tooltipContext = minecraft.level == null ? Item.TooltipContext.EMPTY
                                        : Item.TooltipContext.of(minecraft.level);
                                tooltipLines = stack.getTooltipLines(tooltipContext, minecraft.player,
                                        tooltipFlag);

                                g.renderTooltip(font, tooltipLines, stack.getTooltipImage(), mouseX, mouseY);
                            } catch (Exception e) {
                                final var tooltip = font.split(Component.translatable("screen.roleintroduce.error",
                                        e.getMessage()), w);

                                g.renderTooltip(font, tooltip, mouseX, mouseY);
                            }
                        }
                    }
                }
            }
        }

        @Override
        public int getScrollOffset() {
            return scrollOffset;
        }

        @Override
        public int getMaxScroll() {
            return maxScroll;
        }

        @Override
        public void setScrollOffset(int offset) {
            this.scrollOffset = Mth.clamp(offset, 0, maxScroll);
        }

        @Override
        public int getContentHeight() {
            int headerH = headerLines.isEmpty() ? 0 : headerLines.size() * LINE_H + 2;
            return headerH + entries.size() * ITEM_H;
        }

        @Override
        public void onSwitchTo() {
            scrollOffset = 0;
            entries.clear();
            headerLines = null;
            if (selectedRole instanceof SRERole role) {
                entries.addAll(getInitialItems(role));
                // 准备顶部描述文本（从语言文件读取，支持自动换行）
                Component desc = Component.translatable("screen.roleintroduce.detail.initial_item.tip");
                int textW = rightW - PANEL_PAD * 2 - SCROLL_W - 4; // 使用内容区宽度1
                headerLines = font.split(desc, textW);
                maxScroll = Math.max(0, getContentHeight() - getRightContentHeight());
            }
        }
    }

    /**
     * 技能栏位：显示职业的技能介绍。
     * <p>
     * 职业本体介绍（{@code assets/role_modifier_intro/lang}）里同样会写技能介绍；
     * 本栏位只是把职业的技能介绍在独立语言文件夹 {@code assets/skill_intro/lang}（与 item_intro / effect_intro 同级）里再写一遍：
     * <ul>
     * <li>单个技能：{@code <技能名键>.desc}，例如 {@code skill.noellesroles.phantom.invisibility.desc}</li>
     * <li>整个职业：{@code skill.intro.role.<职业路径>}，没有该键时退回
     * {@code skill.intro.role.<职业路径>.simple}</li>
     * </ul>
     * 技能列表本身直接来自 {@link RoleSkill} / {@link RolePassive} 的注册结果（名称、冷却、充能、触发方式），
     * 即使没有写文案也会显示；两者都没有的职业不显示此栏位。
     */
    private class SkillIntroTab extends AbstractTextTab {
        @Override
        public Component getTitle() {
            return Component.translatable("screen.roleintroduce.detail.skill");
        }

        @Override
        public boolean isVisible() {
            return selectedRole instanceof SRERole role && IntroLink.hasSkills(role);
        }

        @Override
        protected void prepareLines() {
            if (!(selectedRole instanceof SRERole role)) return;
            String textKey = IntroLink.skillTextKey(role);
            if (textKey != null) document.markdown(Component.translatable(textKey));

            List<RoleSkill.Definition> actives = RoleSkill.getDefinitions(role);
            if (!actives.isEmpty()) {
                document.section("screen.roleintroduce.skill.active");
                for (RoleSkill.Definition def : actives) appendActiveSkill(def);
            }
            List<RolePassive.Definition> passives = RolePassive.getDefinitions(role);
            if (!passives.isEmpty()) {
                document.section("screen.roleintroduce.skill.passive");
                for (RolePassive.Definition def : passives) {
                    appendSkillTitle(def.nameKey());
                    appendSkillDescription(def.nameKey());
                }
            }
        }

        private void appendActiveSkill(RoleSkill.Definition def) {
            appendSkillTitle(def.nameKey());
            List<Component> info = new ArrayList<>();
            Component trigger = Component
                    .translatable(def.continuous() ? "screen.roleintroduce.skill.hold"
                            : "screen.roleintroduce.skill.press");
            if (def.shifted())
                trigger = Component.translatable("screen.roleintroduce.skill.shift", trigger);
            info.add(trigger.copy().append(" ").append(Component.keybind("key.noellesroles.ability")
                    .withStyle(ChatFormatting.GOLD)));
            if (def.withTarget())
                info.add(Component.translatable("screen.roleintroduce.skill.target"));
            if (def.cooldownTicks() > 0)
                info.add(Component.translatable("screen.roleintroduce.skill.cooldown", def.cooldownTicks() / 20));
            if (def.initialCooldownTicks() > 0)
                info.add(Component.translatable("screen.roleintroduce.skill.initial_cooldown",
                        def.initialCooldownTicks() / 20));
            if (def.maxCharges() > 1)
                info.add(Component.translatable("screen.roleintroduce.skill.charges", def.maxCharges()));
            if (def.toggleable())
                info.add(Component.translatable("screen.roleintroduce.skill.toggle"));
            if (def.modeSwitch())
                info.add(Component.translatable("screen.roleintroduce.skill.mode_switch"));

            MutableComponent infoLine = Component.empty();
            for (int i = 0; i < info.size(); i++) {
                if (i > 0)
                    infoLine.append(Component.literal(" · "));
                infoLine.append(info.get(i));
            }
            document.text(infoLine.withColor(0xC4B8A3));
            appendSkillDescription(def.nameKey());
        }

        private void appendSkillTitle(String nameKey) {
            document.anchor(nameKey);
            document.subtitle(Component.translatable(nameKey).withColor(0x88DDF9));
        }

        /** 单个技能的文案：{@code <技能名键>.desc}，没写就不显示。 */
        private void appendSkillDescription(String nameKey) {
            String descKey = nameKey + ".desc";
            if (!Language.getInstance().has(descKey))
                return;
            document.markdown(Component.translatable(descKey));
        }
    }

    private boolean navigateToItem(Object item) {
        return navigateTo(item, null);
    }

    /** 跳转不更改左侧搜索和过滤；即使目标不在当前列表内，也可以返回原来读到的行。 */
    private boolean navigateTo(Object entry, String skill) {
        if (entry == null || tabs.isEmpty()) return false;
        if (history.size() >= 64) history.removeFirst();
        history.addLast(new Visit(selectedRole, activeTabIndex, tabs.get(activeTabIndex).getScrollOffset()));
        int index = filteredItems.indexOf(entry);
        selectedRole = index >= 0 ? filteredItems.get(index) : entry;
        onSelectionChanged(-1, skill);
        setFocusArea(FocusArea.RIGHT_TABS);
        return true;
    }

    private class ShopTab implements DetailTab {
        private int scrollOffset = 0;
        private int maxScroll = 0;
        private final List<ShopEntry> entries = new ArrayList<>();
        private static final int ITEM_H = 32;
        private static final int TEXT_GAP = 2;

        @Override
        public Component getTitle() {
            return Component.translatable("screen.roleintroduce.detail.shop");
        }

        @Override
        public boolean isVisible() {
            if (!(selectedRole instanceof SRERole))
                return false;
            entries.clear();
            entries.addAll(LimitedInventoryScreen.getRoleShopEntries((SRERole) selectedRole, null));
            return !entries.isEmpty();
        }

        /**
         * 获取鼠标悬停的物品，用于点击跳转
         * 
         * @return 物品的 Item，若未悬停在有效条目上则返回 null
         */
        public Item getItemAt(double mouseX, double mouseY, int x, int y, int w, int h) {
            int relY = (int) mouseY - y + scrollOffset;
            int idx = relY / ITEM_H;
            if (relY >= 0 && idx >= 0 && idx < entries.size()) {
                return entries.get(idx).stack().getItem();
            }
            return null;
        }

        // 在 ShopTab 内部
        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int button,
                int contentX, int contentY, int contentW, int contentH) {
            if (button != 0)
                return false;
            Item item = getItemAt(mouseX, mouseY, contentX, contentY, contentW, contentH);
            if (item != null && navigateToItem(item)) {
                minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1f));
                return true;
            }
            return false;
        }

        @Override
        public void render(GuiGraphics g, int x, int y, int w, int h, int mouseX, int mouseY, float partialTick) {
            g.enableScissor(x, y, x + w, y + h);
            int itemY = y - scrollOffset;
            int hoveredIdx = -1;
            if (mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h) {
                int relY = mouseY - y + scrollOffset;
                int idx = relY / ITEM_H;
                if (relY >= 0 && idx >= 0 && idx < entries.size()) {
                    hoveredIdx = idx;
                }
            }
            for (int i = 0; i < entries.size(); i++) {
                ShopEntry entry = entries.get(i);
                if (itemY + ITEM_H > y && itemY < y + h) {
                    ItemStack stack = entry.stack();
                    // 绘制行高亮背景
                    if (i == hoveredIdx) {
                        g.fill(x, itemY, x + w, itemY + ITEM_H, 0x22FFFFFF); // 半透明白色
                    }
                    g.renderItem(stack, x + 10, itemY + (ITEM_H - 16) / 2);
                    ShopEntry.Currency currency = entry.currency() != null ? entry.currency()
                            : ShopEntry.Currency.MONEY;
                    Component nameText = stack.getHoverName().copy().withStyle(ChatFormatting.WHITE);
                    Component priceText = Component.translatable("screen.roleintroduce.shop.price",
                            currency.amountText(entry.price()))
                            .withColor(currency.color());

                    int textX = x + 32;
                    int lineH = font.lineHeight;
                    int blockHeight = lineH * 2 + TEXT_GAP;
                    int blockTop = itemY + (ITEM_H - blockHeight) / 2;
                    g.drawString(font, nameText, textX, blockTop, 0xFFFFFF);
                    g.drawString(font, priceText, textX, blockTop + lineH + TEXT_GAP, 0xFFFF55);
                    if (i < entries.size() - 1) {
                        g.fill(x + 4, itemY + ITEM_H - 1, x + w - 4, itemY + ITEM_H, 0x20FFFFFF);
                    }
                }
                itemY += ITEM_H;
            }
            g.disableScissor();
            int totalH = entries.size() * ITEM_H;
            maxScroll = Math.max(0, totalH - h);
            if (mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h) {
                int relY = mouseY - y + scrollOffset;
                int idx = relY / ITEM_H;
                if (idx >= 0 && idx < entries.size()) {
                    ItemStack stack = entries.get(idx).stack();
                    try {
                        List<Component> tooltipLines;
                        TooltipFlag tooltipFlag = minecraft.options.advancedItemTooltips ? TooltipFlag.ADVANCED
                                : TooltipFlag.NORMAL;
                        Item.TooltipContext tooltipContext = minecraft.level == null ? Item.TooltipContext.EMPTY
                                : Item.TooltipContext.of(minecraft.level);
                        tooltipLines = stack.getTooltipLines(tooltipContext, minecraft.player, tooltipFlag);

                        g.renderTooltip(font, tooltipLines, stack.getTooltipImage(), mouseX, mouseY);
                    } catch (Exception e) {
                        var tooltipLines = font
                                .split(Component.translatable("screen.roleintroduce.error", e.getMessage()), w);
                        g.renderTooltip(font, tooltipLines, mouseX, mouseY);
                    }
                }
            }
        }

        @Override
        public int getScrollOffset() {
            return scrollOffset;
        }

        @Override
        public int getMaxScroll() {
            return maxScroll;
        }

        @Override
        public void setScrollOffset(int offset) {
            this.scrollOffset = Mth.clamp(offset, 0, maxScroll);
        }

        @Override
        public int getContentHeight() {
            return entries.size() * ITEM_H;
        }

        @Override
        public void onSwitchTo() {
            scrollOffset = 0;
            entries.clear();
            if (selectedRole instanceof SRERole)
                entries.addAll(LimitedInventoryScreen.getRoleShopEntries((SRERole) selectedRole, null));
            maxScroll = Math.max(0, getContentHeight() - getRightContentHeight());
        }
    }

    /**
     * 「赞助者」栏目：列出当前名单里的玩家，头像是按名字在客户端异步解析的皮肤；
     * 另外提供赞助入口与赞助相关说明（仅用于服务器维护、未成年人请勿赞助、感谢、免责声明）。
     * <p>
     * 名单来自服务端同步的 {@code SponsorListPayload}（见 {@code ClientSponsorCache}），
     * 顺序即名单顺序，界面文案里也写明排名不分前后。
     */
    private class SponsorTab implements DetailTab {
        private static final int AVATAR_SIZE = 16;
        private static final int CELL_H = 22;
        private static final int LINK_H = 16;
        private static final int GAP = 4;

        private int scrollOffset = 0;
        private int maxScroll = 0;
        private int contentHeight = 0;

        private final List<String> names = new ArrayList<>();
        private final List<FormattedCharSequence> aboutLines = new ArrayList<>();
        private int columns = 3;
        private int cellW = 150;
        private int titleTop, orderTop, sepTop, gridTop, aboutTitleTop, aboutTop, linkTop;
        private int linkW;
        private boolean hasLink;

        @Override
        public Component getTitle() {
            return Component.translatable("screen.roleintroduce.detail.sponsors");
        }

        @Override
        public boolean isVisible() {
            // 赞助与具体条目无关：即使左侧没有选中任何条目，本栏目也始终可进入
            return true;
        }

        @Override
        public int getColor() {
            return 0xFFE08AB0;
        }

        @Override
        public void onSwitchTo() {
            scrollOffset = 0;
            layout(rightW - PANEL_PAD * 2 - SCROLL_W - 4);
        }

        private int cachedWidth = -1;
        private List<String> cachedNames;
        private String cachedUrl;

        /** 按当前面板宽度排一次版：所有 Y 都是「相对内容区顶部」的位置。 */
        private void layout(int w) {
            List<String> current = io.wifi.starrailexpress.client.data.ClientSponsorCache.getSponsorNames();
            String url = io.wifi.starrailexpress.client.data.ClientSponsorCache.getSponsorPageUrl();
            if (w == cachedWidth && current == cachedNames && java.util.Objects.equals(url, cachedUrl)) {
                return;
            }
            cachedWidth = w;
            cachedNames = current;
            cachedUrl = url;

            names.clear();
            names.addAll(current);
            columns = Mth.clamp(w / 150, 1, 4);
            cellW = Math.max(1, w / columns);

            int y = 0;
            titleTop = y;
            y += font.lineHeight;
            orderTop = y;
            y += font.lineHeight + 2;
            sepTop = y;
            y += font.lineHeight + GAP;
            gridTop = y;
            int rows = names.isEmpty() ? 1 : (names.size() + columns - 1) / columns;
            y += rows * CELL_H;
            y += GAP;
            aboutTitleTop = y;
            y += font.lineHeight + 2;
            aboutTop = y;
            aboutLines.clear();
            aboutLines.addAll(font.split(
                    Component.translatable("screen.roleintroduce.sponsors.about.body")
                            .withStyle(ChatFormatting.WHITE),
                    w));
            y += aboutLines.size() * (font.lineHeight + 2) + GAP;
            linkTop = y;
            hasLink = url != null && !url.isBlank();
            linkW = font.width(Component.translatable("screen.roleintroduce.sponsors.link")) + 18;
            y += (hasLink ? LINK_H : font.lineHeight) + GAP;
            contentHeight = y;
        }

        @Override
        public void render(GuiGraphics g, int x, int y, int w, int h, int mouseX, int mouseY, float partialTick) {
            layout(w);
            maxScroll = Math.max(0, contentHeight - h);
            scrollOffset = Mth.clamp(scrollOffset, 0, maxScroll);
            g.enableScissor(x, y, x + w, y + h);
            int top = y - scrollOffset;

            g.drawString(font, Component.translatable("screen.roleintroduce.sponsors.title")
                    .withStyle(ChatFormatting.BOLD), x, top + titleTop, SRETheme.GOLD);
            g.drawString(font, Component.translatable("screen.roleintroduce.sponsors.order")
                    .withStyle(ChatFormatting.GRAY), x, top + orderTop, SRETheme.MUTED);

            int dashCount = Math.max(1, w / Math.max(1, font.width("─")));
            Component dashes = Component.literal("─".repeat(dashCount)).withStyle(ChatFormatting.DARK_GRAY);
            g.drawString(font, dashes, x, top + sepTop, SRETheme.CARD_BORDER);

            if (names.isEmpty()) {
                g.drawString(font, Component.translatable("screen.roleintroduce.sponsors.empty")
                        .withStyle(ChatFormatting.GRAY), x + 2, top + gridTop + (CELL_H - font.lineHeight) / 2,
                        SRETheme.MUTED);
            } else {
                renderSponsorGrid(g, x, top, w, h, mouseX, mouseY);
            }

            g.drawString(font, dashes, x, top + aboutTitleTop - GAP, SRETheme.CARD_BORDER);
            g.drawString(font, Component.translatable("screen.roleintroduce.sponsors.about")
                    .withStyle(ChatFormatting.BOLD), x, top + aboutTitleTop, SRETheme.GOLD);
            int lineY = top + aboutTop;
            for (FormattedCharSequence line : aboutLines) {
                if (lineY + font.lineHeight > y && lineY < y + h) {
                    g.drawString(font, line, x, lineY, SRETheme.BODY);
                }
                lineY += font.lineHeight + 2;
            }

            if (hasLink) {
                int btnY = top + linkTop;
                if (btnY + LINK_H > y && btnY < y + h) {
                    boolean hovered = isInRect(mouseX, mouseY, x, btnY, linkW, LINK_H);
                    g.fillGradient(x, btnY, x + linkW, btnY + LINK_H,
                            hovered ? SRETheme.BORDER : 0xFF3A2A16, hovered ? 0xFF6B502A : 0xFF241A0F);
                    g.renderOutline(x, btnY, linkW, LINK_H, SRETheme.GOLD_DIM);
                    g.fill(x, btnY + LINK_H - 2, x + linkW, btnY + LINK_H, SRETheme.GOLD_DIM);
                    g.drawCenteredString(font, Component.translatable("screen.roleintroduce.sponsors.link"),
                            x + linkW / 2, btnY + (LINK_H - font.lineHeight) / 2,
                            hovered ? SRETheme.TITLE : SRETheme.TEXT);
                }
            } else {
                g.drawString(font, Component.translatable("screen.roleintroduce.sponsors.link.none")
                        .withStyle(ChatFormatting.GRAY), x, top + linkTop, SRETheme.MUTED);
            }
            g.disableScissor();
        }

        /** 画头像网格：头像 + 名字，悬停显示完整名字。 */
        private void renderSponsorGrid(GuiGraphics g, int x, int contentTop, int w, int h, int mouseX, int mouseY) {
            int hovered = -1;
            for (int i = 0; i < names.size(); i++) {
                int col = i % columns, row = i / columns;
                int cellX = x + col * cellW;
                int cellY = contentTop + gridTop + row * CELL_H;
                if (cellY + CELL_H < contentTop || cellY > contentTop + h) {
                    continue;
                }
                boolean hover = isInRect(mouseX, mouseY, cellX, cellY, cellW - 2, CELL_H);
                if (hover) {
                    hovered = i;
                    g.fill(cellX, cellY, cellX + cellW - 2, cellY + CELL_H, 0x22D9A441);
                }
                int faceX = cellX + 2, faceY = cellY + (CELL_H - AVATAR_SIZE) / 2;
                g.fill(faceX, faceY, faceX + AVATAR_SIZE, faceY + AVATAR_SIZE, 0xFF141414);
                String name = names.get(i);
                ResourceLocation texture = io.wifi.starrailexpress.client.util.SponsorAvatarCache.get(name);
                if (texture != null) {
                    PlayerFaceRenderer.draw(g, texture, faceX, faceY, AVATAR_SIZE);
                } else {
                    // 还没解析出来（在线档案查询 / 皮肤下载中）：先画名字首字占位
                    String initial = name.isEmpty() ? "?" : name.substring(0, 1).toUpperCase(Locale.ROOT);
                    g.drawCenteredString(font, Component.literal(initial), faceX + AVATAR_SIZE / 2,
                            faceY + (AVATAR_SIZE - font.lineHeight) / 2, SRETheme.MUTED);
                }
                g.renderOutline(faceX, faceY, AVATAR_SIZE, AVATAR_SIZE, SRETheme.CARD_BORDER);
                int textX = faceX + AVATAR_SIZE + 4;
                int textW = Math.max(4, cellX + cellW - 4 - textX);
                g.drawString(font, font.plainSubstrByWidth(name, textW), textX,
                        cellY + (CELL_H - font.lineHeight) / 2, hover ? SRETheme.TITLE : SRETheme.TEXT);
            }
            if (hovered >= 0) {
                g.renderTooltip(font, Component.literal(names.get(hovered)), mouseX, mouseY);
            }
        }

        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int button,
                int contentX, int contentY, int contentW, int contentH) {
            if (button != 0 || !hasLink) {
                return false;
            }
            int btnY = contentY + linkTop - scrollOffset;
            if (isInRect((int) mouseX, (int) mouseY, contentX, btnY, linkW, LINK_H)) {
                minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1f));
                String url = io.wifi.starrailexpress.client.data.ClientSponsorCache.getSponsorPageUrl();
                if (url != null && !url.isBlank()) {
                    ConfirmLinkScreen.confirmLinkNow(RoleIntroduceScreen.this, url);
                }
                return true;
            }
            return false;
        }

        @Override
        public int getScrollOffset() {
            return scrollOffset;
        }

        @Override
        public int getMaxScroll() {
            return maxScroll;
        }

        @Override
        public void setScrollOffset(int offset) {
            this.scrollOffset = Mth.clamp(offset, 0, maxScroll);
        }

        @Override
        public int getContentHeight() {
            return contentHeight;
        }
    }

    public class AreasSettingsDescriptionTab extends AbstractTextTab {

        @Override
        public boolean isVisible() {
            return selectedRole instanceof AreasSettings;
        }

        @Override
        public Component getTitle() {
            return Component.translatable("screen.roleintroduce.detail.map_areas_settings");
        }

        @Override
        protected void prepareLines() {
            if (!(selectedRole instanceof AreasSettings settings)) return;
            document.section("screen.roleintroduce.detail.map_areas_settings");
            List<Component> rawLines = new ArrayList<>();
            {
                rawLines.add(Component.translatable("screen.detail.areas_settings.warp_boolean",
                        Component.translatable(getDisplayNameKey("canJump")),
                        Component.translatable("screen.detail.areas_settings." + (settings.canJump ? "yes" : "no"))));
            }
            {
                rawLines.add(Component.translatable("screen.detail.areas_settings.warp_boolean",
                        Component.translatable(getDisplayNameKey("canSwim")),
                        Component.translatable("screen.detail.areas_settings."
                                + (settings.canSwim
                                        && settings.canSimpleSwim
                                        && settings.canUnderWater ? "yes" : "no"))));
            }
            {
                rawLines.add(Component.translatable("screen.detail.areas_settings.warp_boolean",
                        Component.translatable(getDisplayNameKey("canInLava")),
                        Component.translatable("screen.detail.areas_settings."
                                + (settings.canInLava ? "yes" : "no"))));
            }
            {
                rawLines.add(Component.translatable("screen.detail.areas_settings.warp_boolean",
                        Component.translatable(getDisplayNameKey("enableOxygenDrowning")),
                        Component.translatable("screen.detail.areas_settings."
                                + (settings.enableOxygenDrowning ? "yes" : "no"))));
            }
            {
                rawLines.add(Component.translatable("screen.detail.areas_settings.warp_enum",
                        Component.translatable(getDisplayNameKey("mapStatusBar")),
                        getEnumDisplayName("mapStatusBar", settings.mapStatusBar.name())));
            }

            {
                rawLines.add(Component.translatable("screen.detail.areas_settings.warp_str",
                        Component.translatable(getDisplayNameKey("fallToDeathHeight")),
                        settings.fallToDeathHeight > 0 ? Component.literal("" + settings.fallToDeathHeight)
                                : Component.translatable("screen.detail.areas_settings.none")));
            }

            {
                rawLines.add(Component.translatable("screen.detail.areas_settings.warp_str",
                        Component.translatable(getDisplayNameKey("gravityModifier")),
                        settings.gravityModifier != 0 ? Component.literal("" + settings.gravityModifier)
                                : Component.translatable("screen.detail.areas_settings.none")));
            }
            {

                {
                    rawLines.add(Component.translatable("screen.detail.areas_settings.warp_boolean",
                            Component.translatable(getDisplayNameKey("minigameQuestEnabled")),
                            Component.translatable("screen.detail.areas_settings."
                                    + (settings.minigameQuestEnabled
                                            ? "yes"
                                            : "no"))));
                }
            }
            {
                rawLines.add(Component.translatable("screen.detail.areas_settings.warp_boolean",
                        Component.translatable(getDisplayNameKey("meetingEnabled")),
                        Component.translatable("screen.detail.areas_settings."
                                + (settings.meetingEnabled
                                        ? "yes"
                                        : "no"))));
            }
            {
                rawLines.add(Component.translatable("screen.detail.areas_settings.warp_boolean",
                        Component.translatable(getDisplayNameKey("bellMeetingEnabled")),
                        Component.translatable("screen.detail.areas_settings."
                                + (settings.meetingEnabled && settings.bellMeetingEnabled
                                        ? "yes"
                                        : "no"))));
            }
            if (!settings.bannedBlock.isEmpty()) {
                rawLines.add(Component.empty());
                rawLines.add(Component.translatable("screen.detail.areas_settings.warp_str",
                        Component.translatable(getDisplayNameKey("bannedBlock")),
                        Component.literal("")));
                for (var info : settings.bannedBlock) {
                    var block = MCItemsUtils.getBlockById(info.blockId()).orElse(null);
                    if (block != null) {
                        rawLines.add(Component.empty());
                        rawLines.add(
                                Component.translatable("screen.detail.areas_settings.banned_blocks",
                                        block.getName().withStyle(ChatFormatting.AQUA),
                                        info.deathTimeForKillers(), info.deathTimeForInnocent()));
                    }
                }
            }
            for (Component line : rawLines) document.markdown(line);
        }

        private String getDisplayNameKey(String path) {
            return "sre.map_helper.settings." + path;
        }

        private Component getEnumDisplayName(String path, String enumName) {
            return Component.translatableWithFallback(getEnumDisplayNameKey(path, enumName), enumName);
        }

        private String getEnumDisplayNameKey(String path, String enumName) {
            return "sre.map_helper.settings." + path + "." + enumName;
        }
    }

    /**
     * 「模式介绍」栏位：显示「地图模式」类别下某个游戏模式的分类、最少开局人数、地图要求与玩法介绍。
     * <p>
     * 最少开局人数与模式 ID 直接读代码里的 {@link GameMode}，不在语言文件里硬编码；
     * 面向玩家的文案全部来自独立语言文件夹 {@code assets/gamemode_intro/lang}。
     */
    private class GameModeIntroTab extends AbstractTextTab {
        @Override
        public Component getTitle() {
            return Component.translatable("gamemode_intro.tab");
        }

        @Override
        public boolean isVisible() {
            return selectedRole instanceof GameModeIntroEntry;
        }

        @Override
        public int getColor() {
            return 0xFF66CCFF;
        }

        @Override
        protected void prepareLines() {
            if (!(selectedRole instanceof GameModeIntroEntry entry)) return;
            document.text(entry.getName().copy().withStyle(ChatFormatting.BOLD)
                    .append(Component.translatable("screen.roleintroduce.detail.name.id.warp", entry.identifier().toString())
                            .withStyle(ChatFormatting.GRAY)));
            GameMode running = runningGameMode();
            if (running != null && entry.isRunningMode(running))
                document.text(Component.translatable("gamemode_intro.detail.running")
                        .withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD));
            document.text(Component.translatable("gamemode_intro.detail.group",
                    entry.getTypeName().withStyle(ChatFormatting.AQUA)));
            document.text(Component.translatable("gamemode_intro.detail.min_players",
                    entry.minPlayerCount()).withStyle(ChatFormatting.YELLOW));
            if (entry.hasMapNote())
                document.markdown(Component.translatable("gamemode_intro.detail.map",
                        entry.getMapNote().copy().withStyle(ChatFormatting.WHITE)).withStyle(ChatFormatting.GOLD));
            document.section("gamemode_intro.tab");
            document.markdown(entry.getDescription());
        }
    }

    private int descriptionTabIndex;

    private void buildTabs() {
        tabs.clear();
        tabsGeneration++;
        if (selectedRole == null) {
            // 赞助者分类下没有选中条目时，展示「赞助者」栏目（名单、说明与赞助入口）
            if (isSponsorCategory()) {
                tabs.add(new SponsorTab());
            }
            refreshTabVisibilityCache();
            return;
        }
        // 简介
        tabs.add(new AbstractTextTab() {
            @Override
            public Component getTitle() {
                return Component.translatable("screen.roleintroduce.detail.intro");
            }

            @Override
            protected void prepareLines() {
                Component name = RoleUtils.getRoleOrModifierOrItemNameWithColor(selectedRole).copy()
                        .withStyle(ChatFormatting.BOLD);
                Component id = Component.translatable("screen.roleintroduce.detail.name.id.warp",
                        RoleUtils.getRoleOrModifierOrItemIdentifier(selectedRole).toString()).withColor(0xA89C8C);
                document.text(Component.empty().append(name).append(id));
                if (selectedRole instanceof SRERole role) {
                    document.markdown(role.getGoal());
                    if (!role.canBeRandomedDefination())
                        document.text(Component.translatable("screen.roleintroduce.role.cant_be_randomed")
                                .withStyle(ChatFormatting.RED));
                } else if (selectedRole instanceof IntroMobEffect effect) {
                    document.text(RoleUtils.getEffectCategoryName(effect));
                }

                document.section("screen.roleintroduce.detail.simple_description");
                document.markdown(IntroLink.summary(selectedRole));

                // 出场提示（自动生成）：有出场提示的职业才生成该分类，文案直接取对应翻译键 / 自定义职业配置
                if (selectedRole instanceof SRERole hintRole) {
                    Component entranceHint = RoleEntranceHints.introHint(hintRole);
                    if (entranceHint != null) {
                        document.section("screen.roleintroduce.detail.entrance_hint");
                        document.text(entranceHint);
                    }
                }

                // 「仅生成在以下模式」分类（自动生成）：打了模式标记的职业/修饰符才生成该分类，
                // 模式名称按模式注册信息解析，自动索引到对应模式介绍页。
                if (selectedRole instanceof SREAbstractInfoClass info && info.hasExclusiveModes()) {
                    List<IntroLink> modes = new ArrayList<>();
                    for (GameModeIntroEntry mode : allGameModes()) {
                        if (info.isExclusiveToMode(mode.identifier())) modes.add(IntroLink.of(mode));
                    }
                    if (!modes.isEmpty()) {
                        document.section("screen.roleintroduce.detail.exclusive_modes");
                        document.links(modes);
                    }
                }

                // 从注册信息生成快捷入口，无需在每份旧文案里重复编写引用。
                if (selectedRole instanceof SRERole role) {
                    List<IntroLink> skills = new ArrayList<>();
                    for (var def : RoleSkill.getDefinitions(role)) skills.add(IntroLink.skill(role, def.nameKey()));
                    for (var def : RolePassive.getDefinitions(role)) skills.add(IntroLink.skill(role, def.nameKey()));
                    if (!skills.isEmpty()) {
                        document.section("screen.roleintroduce.detail.skill");
                        document.links(skills);
                    }
                    document.section("screen.roleintroduce.detail.spawn_info");
                    int minPlayers = role.spawnInfo == null ? -1 : role.spawnInfo.minEnabledPlayer;
                    MutableComponent minPlayersLine = minPlayers >= 0
                            ? Component.translatable("screen.roleintroduce.role.min_players", minPlayers)
                            : Component.translatable("screen.roleintroduce.role.min_players.none");
                    document.text(minPlayersLine.withStyle(ChatFormatting.YELLOW));
                    document.text(buildRoleSpawnChanceLine(role).withStyle(ChatFormatting.YELLOW));
                } else if (selectedRole instanceof SREModifier mod) {
                    // 修饰符类型：由修饰符自己声明（SREModifier#setModifierType），未声明时为中性
                    document.section("screen.roleintroduce.detail.modifier_type");
                    document.text(mod.getModifierType().getDisplayName());
                    document.section("screen.roleintroduce.detail.spawn_info");
                    document.text(buildModifierSpawnChanceLine(mod).withStyle(ChatFormatting.YELLOW));
                } else if (selectedRole instanceof Item item) {
                    appendSources("tooltip.starrailexpress.item.start_header", ShopItemTooltipIndex.startingRolesFor(item));
                    appendSources("tooltip.starrailexpress.item.shop_header", ShopItemTooltipIndex.rolesFor(item));
                } else if (selectedRole instanceof CustomItemIntroEntry entry) {
                    ItemStack stack = entry.iconStack();
                    if (!stack.isEmpty()) {
                        appendSources("tooltip.starrailexpress.item.start_header",
                                ShopItemTooltipIndex.startingRolesFor(stack));
                        appendSources("tooltip.starrailexpress.item.shop_header",
                                ShopItemTooltipIndex.rolesFor(stack));
                    }
                }
                if (selectedRole instanceof SREAbstractInfoClass info && !info.getFlags().isEmpty()) {
                    document.section("screen.roleintroduce.detail.flags");
                    document.text(getFlagText(info));
                }
            }

            private void appendSources(String key, List<SRERole> roles) {
                if (roles.isEmpty()) return;
                document.section(key);
                document.links(roles.stream().map(IntroLink::of).toList());
            }
        });

        // 技能（技能文案与职业本体介绍分开，见 SkillIntroTab）
        tabs.add(new SkillIntroTab());

        // 详细介绍
        descriptionTabIndex = tabs.size();
        tabs.add(new AbstractTextTab() {
            @Override
            public Component getTitle() {
                return Component.translatable("screen.roleintroduce.detail.description");
            }

            @Override
            public boolean isVisible() {
                if (selectedRole instanceof Item item) {
                    return RoleUtils.hasItemExtraDescription(item) || IntroLink.hasItemSummary(item)
                            && Language.getInstance().has(item.getDescriptionId() + ".desc");
                }
                if (selectedRole instanceof CustomItemIntroEntry) {
                    // 配置里的描述已经显示在「简介」栏，自定义物品没有额外长文
                    return false;
                }
                if (selectedRole instanceof IntroMobEffect effect) {
                    return RoleUtils.hasEffectExtraDescription(effect);
                }
                return super.isVisible();
            }

            @Override
            protected void prepareLines() {
                if (selectedRole instanceof Item item && RoleUtils.hasItemExtraDescription(item)) {
                    if (IntroLink.hasItemSummary(item) && Language.getInstance().has(item.getDescriptionId() + ".desc")) {
                        document.markdown(RoleUtils.getRoleOrModifierOrItemDescription(item));
                        document.rule();
                    }
                    document.markdown(RoleUtils.getItemExtraDescription(item));
                } else if (selectedRole instanceof IntroMobEffect effect && RoleUtils.hasEffectExtraDescription(effect))
                    document.markdown(RoleUtils.getEffectExtraDescription(effect));
                else document.markdown(RoleUtils.getRoleOrModifierOrItemDescription(selectedRole));
            }
        });

        // 商店
        tabs.add(new ShopTab());

        // 可能的初始物品
        tabs.add(new InitialItemTab());
        // 小故事
        tabs.add(new AbstractTextTab() {
            @Override
            public Component getTitle() {
                return Component.translatable("screen.roleintroduce.detail.story");
            }

            @Override
            public boolean isVisible() {
                if (selectedRole == null)
                    return false;
                if ((selectedRole instanceof AreasSettings))
                    return false;
                if (selectedRole instanceof io.wifi.starrailexpress.customrole.CustomNormalRole customRole
                        && customRole.hasStory()) {
                    return true;
                }
                if (selectedRole instanceof io.wifi.starrailexpress.custommodifier.CustomModifierEntry customModifier
                        && customModifier.hasStory()) {
                    return true;
                }
                String key = "star.story." + getObjectType(selectedRole) + "." + getObjectPath(selectedRole);
                return Language.getInstance().has(key);
            }

            @Override
            protected void prepareLines() {
                if (selectedRole instanceof io.wifi.starrailexpress.customrole.CustomNormalRole role
                        && role.hasStory()) {
                    document.markdown(Component.literal(role.getRawStory()));
                } else if (selectedRole instanceof io.wifi.starrailexpress.custommodifier.CustomModifierEntry modifier
                        && modifier.hasStory()) {
                    document.markdown(Component.literal(modifier.getRawStory()));
                } else {
                    String key = "star.story." + getObjectType(selectedRole) + "." + getObjectPath(selectedRole);
                    document.markdown(Component.translatable(key));
                }
            }
        });

        // 设定
        tabs.add(new AbstractTextTab() {
            @Override
            public Component getTitle() {
                return Component.translatable("screen.roleintroduce.detail.settings");
            }

            @Override
            public boolean isVisible() {
                if (selectedRole == null)
                    return false;
                String settingsKey = "star.settings." + getObjectType(selectedRole) + "." + getObjectPath(selectedRole);
                return Language.getInstance().has(settingsKey);
            }

            @Override
            protected void prepareLines() {
                String key = "star.settings." + getObjectType(selectedRole) + "." + getObjectPath(selectedRole);
                document.markdown(Component.translatable(key));
            }
        });
        tabs.add(new RelatedObjectTab());

        // 模式介绍（仅「地图模式」类别下的游戏模式条目使用）
        tabs.add(new GameModeIntroTab());
        // 返回
        tabs.add(new AbstractTextTab() {
            @Override
            public int getColor() {
                return new java.awt.Color(103, 255, 98).getRGB();
            }

            @Override
            public Component getTitle() {
                return Component.translatable("screen.roleintroduce.detail.back_to_role").withStyle(ChatFormatting.BOLD,
                        ChatFormatting.GREEN);
            }

            @Override
            public boolean isVisible() {
                return selectedRole != null && !history.isEmpty();
            }

            @Override
            public boolean canSwitchTo() {
                goBack();
                return false;
            }

            @Override
            protected void prepareLines() {
                // 仅用于触发返回，没有独立正文。
            }
        });
        // 地图介绍
        tabs.add(new AreasSettingsDescriptionTab());

        // 仅在赞助者分类下查看条目时，保留「赞助者」栏目以供随时切回名单
        if (isSponsorCategory()) {
            tabs.add(new SponsorTab());
        }
        refreshTabVisibilityCache();
    }

    /**
     * 重新计算各栏位可见性并缓存。栏位可见性只跟选中条目与标签结构有关，
     * 而 {@code ShopTab} / {@code InitialItemTab} / {@code RelatedObjectTab} 的 {@code isVisible()}
     * 会顺带拉取商店、初始物品与关联对象，逐帧调用代价很高，因此每次选中变化只算一次。
     */
    private void refreshTabVisibilityCache() {
        tabVisibleCache = new boolean[tabs.size()];
        for (int i = 0; i < tabs.size(); i++) {
            tabVisibleCache[i] = tabs.get(i).isVisible();
        }
    }

    /** 读取缓存后的栏位可见性（未命中缓存时退回现算）。 */
    private boolean isTabVisible(int index) {
        if (index < 0 || index >= tabs.size())
            return false;
        if (index >= tabVisibleCache.length)
            return tabs.get(index).isVisible();
        return tabVisibleCache[index];
    }

    private void onSelectionChanged(int tab, String skill) {
        selectedRoleHasPonder = selectedRole instanceof SRERole role && RolePonderTutorial.hasTutorial(role);
        ponderHintUntil = 0L;
        buildTabs();
        // 专有名词的旧简介只有第一句；直接展示全文，手动切回简介后仍能准确返回。
        if (tab < 0 && selectedRole instanceof TermIntroEntry) tab = descriptionTabIndex;
        if (skill != null) {
            for (int i = 0; i < tabs.size(); i++) {
                if (tabs.get(i) instanceof SkillIntroTab skills && skills.isVisible()) {
                    activeTabIndex = i;
                    skills.onSwitchTo();
                    skills.setScrollOffset(skills.document.focus(skill));
                    return;
                }
            }
        }
        if (tab < 0 || tab >= tabs.size() || !isTabVisible(tab)) {
            tab = -1;
            for (int i = 0; i < tabs.size(); i++) {
                if (!isTabVisible(i))
                    continue;
                int generation = tabsGeneration;
                if (tabs.get(i).canSwitchTo()) {
                    tab = i;
                    break;
                }
                // canSwitchTo 内部可能直接跳回上一页（已重建标签页并完成切换），此时不再继续找。
                if (generation != tabsGeneration)
                    return;
            }
        }
        if (tab < 0)
            tab = 0;
        activeTabIndex = tab;
        if (!tabs.isEmpty())
            tabs.get(activeTabIndex).onSwitchTo();
    }

    private void onSelectionChanged() {
        onSelectionChanged(-1, null);
    }

    private static MutableComponent getFlagText(SREAbstractInfoClass flagInfoable) {
        return ComponentUtils.formatList(flagInfoable.getFlags(), Component.literal(", "),
                t -> FlagUtils.getFlagName(t));
    }

    /**
     * 刷新概率展示文本（职业 / 修饰符共用；直接读各自的 {@code spawnInfo}，
     * 因此自定义职业、自定义修饰符同样自动生效）。
     * <p>
     * 判定顺序：
     * <ol>
     * <li><b>被绑定生成</b>：与别的职业有绑定生成关系、自己是被绑定的那一方，且自身最大生成数量被设成 0
     * ——「在有特定职业的情况下必然出现」；</li>
     * <li>刷新概率未设置（{@code -1}）或设成满值（{@link #SPAWN_CHANCE_FULL}，即 100%）
     * ——「不参与概率抽签」；</li>
     * <li>其余：万分比换算成百分比，保留两位小数（1 = 0.01%）。</li>
     * </ol>
     */
    private static MutableComponent buildSpawnChanceLine(SpawnInfo spawnInfo, int defaultMaxCount,
            boolean boundCompanion, boolean forModifier) {
        int chance = spawnInfo == null ? -1 : spawnInfo.enableChance;
        int maxSpawn = spawnInfo == null ? defaultMaxCount : spawnInfo.maxSpawn;
        if (boundCompanion && maxSpawn == 0) {
            return Component.translatable("screen.roleintroduce.spawn.chance.bound");
        }
        if (chance < 0 || chance >= SPAWN_CHANCE_FULL) {
            return Component.translatable(forModifier
                    ? "screen.roleintroduce.spawn.chance.none.modifier"
                    : "screen.roleintroduce.spawn.chance.none.role");
        }
        return Component.translatable("screen.roleintroduce.spawn.chance",
                String.format(Locale.ROOT, "%.2f%%", chance / 100.0));
    }

    /** 职业的刷新概率行：被绑定的那一方由 {@code occupationedRoles}（会带上本职业一起生成的职业）判定。 */
    private static MutableComponent buildRoleSpawnChanceLine(SRERole role) {
        boolean boundCompanion = role.occupationedRoles != null
                && role.occupationedRoles.stream().anyMatch(other -> other != null && other != role);
        return buildSpawnChanceLine(role.spawnInfo, role.defaultMaxCount, boundCompanion, false);
    }

    /** 修饰符的刷新概率行（修饰符没有绑定生成关系，只按概率判定）。 */
    private static MutableComponent buildModifierSpawnChanceLine(SREModifier mod) {
        return buildSpawnChanceLine(mod.spawnInfo, mod.defaultMaxCount, false, true);
    }

    private String getObjectPath(Object it) {
        if (it instanceof CustomItemIntroEntry entry)
            return entry.id();
        if (it instanceof Item)
            return RoleUtils.getRoleOrModifierOrItemIdentifier(it).toLanguageKey();
        return RoleUtils.getRoleOrModifierOrItemIdentifier(it).getPath();
    }

    private String getObjectType(Object it) {
        if (it instanceof IntroMobEffect)
            return "effect";
        if (it instanceof Item)
            return "item";
        if (it instanceof CustomItemIntroEntry)
            return "customitem";
        if (it instanceof SREModifier)
            return "modifier";
        if (it instanceof SRERole)
            return "role";
        if (it instanceof TermIntroEntry)
            return "term";
        return "unknown";
    }

    // ══════════════════════════════════════════════════════════════════
    // 渲染
    // ══════════════════════════════════════════════════════════════════
    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        io.wifi.starrailexpress.event.client.ClientGameplayEvents.SCREEN_RENDER.invoker()
                .render(this, () -> renderReadable(g, mouseX, mouseY, partialTick));
    }

    private void renderReadable(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        applyPendingSearch();
        super.render(g, mouseX, mouseY, partialTick);
        renderLeftPanel(g, mouseX, mouseY);
        renderRightPanel(g, mouseX, mouseY);
        if (System.currentTimeMillis() < ponderHintUntil) {
            g.renderTooltip(font, Component.translatable("screen.roleintroduce.ponder.no_tutorial"), mouseX, mouseY);
        } else if (isPonderButtonVisible()
                && isInRect(mouseX, mouseY, getPonderButtonX(), getPonderButtonY(), PONDER_BTN_W, PONDER_BTN_H)) {
            g.renderTooltip(font, Component.translatable("screen.roleintroduce.ponder.tip"), mouseX, mouseY);
        }
        boolean isSmall = this.height <= 300;

        int catBarX = rightX + TOP_BAR_GAP;
        int catBarW = rightW - TOP_BAR_GAP;
        renderCategoryBar(g, mouseX, mouseY, catBarX, topBarY, catBarW, TOP_BAR_H);
        g.fillGradient(0, 0, width, topBarY - 4, 0xBB000000, 0x00000000);
        g.drawCenteredString(font, this.title, width / 2, 8, SRETheme.TITLE);
        if (isSmall)
            g.drawCenteredString(font,
                    Component.translatable("screen.roleintroduce.hint").withStyle(ChatFormatting.GRAY), width / 2,
                    height - 15, SRETheme.MUTED);
        else
            g.drawCenteredString(font,
                    Component.translatable("screen.roleintroduce.hint").withStyle(ChatFormatting.GRAY), width / 2,
                    height - 24, SRETheme.MUTED);
        renderModeButtons(g, mouseX, mouseY, leftW - PANEL_PAD * 2);
    }

    private boolean isSmallUI() {
        return leftW <= 150;
    }

    // 可重写此方法来定制哪些模式在小 UI 下隐藏
    protected boolean shouldHideModeButton(IntroductionGameMode mode) {
        if (SREClient.gameComponent != null && SREClient.gameComponent.isRunning()) {
            boolean dontShowCurrentRound = !SREClient.isPlayerSpectatingOrCreative() || SREClient.hasPenalty();
            if (!dontShowCurrentRound && mode == IntroductionGameMode.MURDER)
                return true;

            if (dontShowCurrentRound) {
                if (mode == IntroductionGameMode.CURRENT_ROUND)
                    return true;
            }
        } else {
            if (mode == IntroductionGameMode.CURRENT)
                return true;
            if (mode == IntroductionGameMode.CURRENT_ROUND)
                return true;
        }
        return isSmallUI() && (mode == IntroductionGameMode.MURDER
                || mode == IntroductionGameMode.CURRENT_ROUND);
    }

    private void renderModeButtons(GuiGraphics g, int mouseX, int mouseY, int maxWidth) {
        IntroductionGameMode[] modes = IntroductionGameMode.values();
        int n = modes.length;
        if (n == 0)
            return;

        // 1. 确定哪些按钮可见
        boolean[] visible = new boolean[n];
        int visibleCount = 0;
        for (int i = 0; i < n; i++) {
            visible[i] = !shouldHideModeButton(modes[i]);
            if (visible[i])
                visibleCount++;
        }
        if (visibleCount == 0)
            return;

        // 2. 计算可见按钮的自然宽度
        int[] naturalW = new int[n];
        int totalNatural = 0;
        for (int i = 0; i < n; i++) {
            if (!visible[i])
                continue;
            naturalW[i] = font.width(Component.translatable(modes[i].labelKey)) + 20;
            totalNatural += naturalW[i];
        }
        int totalGap = MODE_GAP * (visibleCount - 1);
        int totalNaturalWithGap = totalNatural + totalGap;

        // 3. 缩放（若超出可用宽度）
        float scale = 1.0f;
        if (totalNaturalWithGap > maxWidth) {
            int availableForButtons = maxWidth - totalGap;
            scale = availableForButtons > 0 ? (float) availableForButtons / totalNatural : 0;
        }

        // 4. 计算缩放后每个可见按钮的宽度，并记录实际总宽度（用于居中）
        int[] scaledW = new int[n];
        int totalScaledWidth = 0;
        for (int i = 0; i < n; i++) {
            if (!visible[i])
                continue;
            scaledW[i] = (int) (naturalW[i] * scale);
            totalScaledWidth += scaledW[i];
        }
        totalScaledWidth += totalGap;

        // 5. 居中摆放
        int startX = modeButtonX + (maxWidth - totalScaledWidth) / 2;
        int curX = startX;
        int curY = modeButtonY;
        int btnH = modeButtonH;

        for (int i = 0; i < n; i++) {
            if (!visible[i]) {
                modeBtnW[i] = 0; // 标记为不可点击
                continue;
            }
            int btnW = scaledW[i];
            modeBtnX[i] = curX;
            modeBtnW[i] = btnW;

            IntroductionGameMode mode = modes[i];
            String label = Component.translatable(mode.labelKey).getString();
            String truncated = font.plainSubstrByWidth(label, Math.max(4, btnW - 8));
            boolean isActive = (mode == currentMode);
            boolean isHovered = !isActive && isInRect(mouseX, mouseY, curX, curY, btnW, btnH);

            if (isActive) {
                g.fillGradient(curX, curY, curX + btnW, curY + btnH,
                        blendColors(SRETheme.SURFACE_TOP_SOFT, mode.color, 0.55f), blendColors(SRETheme.SCROLL_TRACK, mode.color, 0.30f));
                g.fill(curX, curY + btnH - 2, curX + btnW, curY + btnH, mode.color);
                g.fill(curX, curY, curX + 1, curY + btnH, (mode.color & 0x00FFFFFF) | 0xAA000000);
                g.fill(curX + btnW - 1, curY, curX + btnW, curY + btnH, (mode.color & 0x00FFFFFF) | 0xAA000000);
            } else if (isHovered) {
                g.fillGradient(curX, curY, curX + btnW, curY + btnH,
                        blendColors(SRETheme.SURFACE_TOP_SOFT, mode.color, 0.25f), blendColors(SRETheme.SCROLL_TRACK, mode.color, 0.12f));
                g.renderOutline(curX, curY, btnW, btnH, (mode.color & 0x00FFFFFF) | 0x44000000);
            } else {
                g.fill(curX, curY, curX + btnW, curY + btnH, SRETheme.withAlpha(SRETheme.SURFACE_TOP_SOFT, 0x55));
                g.renderOutline(curX, curY, btnW, btnH, SRETheme.withAlpha(SRETheme.BORDER, 0x55));
            }

            int textColor = isActive ? (mode.color | 0xFF000000) : isHovered ? SRETheme.TEXT : SRETheme.MUTED;
            g.drawCenteredString(font, truncated, curX + btnW / 2, curY + (btnH - font.lineHeight) / 2, textColor);
            curX += btnW + MODE_GAP;
        }
    }

    private void renderLeftPanel(GuiGraphics g, int mouseX, int mouseY) {
        drawPanelBg(g, leftX, panelY, leftW, panelH);

        int areaX = leftX + PANEL_PAD, areaY = panelY + PANEL_PAD;
        int areaW = leftW - PANEL_PAD * 2 - SCROLL_W - 2, areaH = listAreaH();
        g.enableScissor(areaX, areaY, areaX + areaW, areaY + areaH);

        for (int i = 0; i < filteredItems.size(); i++) {
            Object role = filteredItems.get(i);
            int cardY = areaY + i * (CARD_H + CARD_SPACING) - listScrollOffset;
            if (cardY + CARD_H < areaY || cardY > areaY + areaH)
                continue;

            boolean hovered = isInRect(mouseX, mouseY, areaX, cardY, areaW, CARD_H);
            boolean selected = role.equals(selectedRole);
            float anim = hoverAnims.getOrDefault(role, 0f);
            anim = Mth.lerp(0.3f, anim, (hovered && !selected) ? 1f : 0f);
            hoverAnims.put(role, anim);
            renderListCard(g, role, areaX, cardY, areaW, CARD_H, anim, selected);
        }
        g.disableScissor();

        if (filteredItems.isEmpty()) {
            if (isSponsorCategory() && (searchContent == null || searchContent.isBlank())) {
                g.drawCenteredString(font,
                        Component.translatable("screen.roleintroduce.sponsors.empty_plush")
                                .withStyle(ChatFormatting.GRAY),
                        leftX + leftW / 2, areaY + areaH / 2 - font.lineHeight / 2, SRETheme.MUTED);
            } else {
                final int lineHeight = font.lineHeight + 4;
                g.drawCenteredString(font,
                        Component.translatable("screen.noellesroles.search.empty").withStyle(ChatFormatting.RED),
                        leftX + leftW / 2, areaY + areaH / 2 - lineHeight - font.lineHeight / 2, 0xFF5555);

                g.drawCenteredString(font,
                        Component.translatable("screen.noellesroles.search.empty.2").withStyle(ChatFormatting.RED),
                        leftX + leftW / 2, areaY + areaH / 2 - font.lineHeight / 2, 0xFF5555);

                g.drawCenteredString(font,
                        Component.translatable("screen.noellesroles.search.empty.3").withStyle(ChatFormatting.RED),
                        leftX + leftW / 2, areaY + areaH / 2 + lineHeight - font.lineHeight / 2, 0xFF5555);
            }
        }

        int sbX = leftX + leftW - PANEL_PAD - SCROLL_W;
        int totalH = Math.max(1, filteredItems.size() * (CARD_H + CARD_SPACING));
        renderVScrollbar(g, sbX, areaY, areaH, listScrollOffset, maxListScroll, totalH, mouseX, mouseY,
                isDraggingListScroll);
    }

    private void renderCategoryBar(GuiGraphics g, int mouseX, int mouseY, int barX, int barY, int barW, int barH) {
        List<RoleCategory> cats = currentCategories();
        int n = cats.size();
        // 均匀分配：每个标签等宽，整除余下的 1px 分摊给前面几个，保证末尾刚好贴到 barW 右侧
        int gaps = TAB_GAP * (n - 1);
        int avail = Math.max(n, barW - gaps);
        int baseW = avail / n;
        int extra = avail - baseW * n;
        int curX = barX;
        for (int i = 0; i < n; i++) {
            int tw = baseW + (i < extra ? 1 : 0);
            tabX[i] = curX;
            tabW[i] = tw;

            boolean active = (i == selectedCategoryIndex);
            boolean hovered = !active && isInRect(mouseX, mouseY, curX, barY, tw, barH);
            int baseColor = cats.get(i).activeColor;

            if (active) {
                g.fillGradient(curX, barY, curX + tw, barY + barH,
                        blendColors(SRETheme.SURFACE_TOP_SOFT, baseColor, 0.50f), blendColors(SRETheme.SCROLL_TRACK, baseColor, 0.28f));
                g.fill(curX, barY + barH - 2, curX + tw, barY + barH, baseColor);
                g.fill(curX, barY, curX + 1, barY + barH, (baseColor & 0x00FFFFFF) | 0xAA000000);
                g.fill(curX + tw - 1, barY, curX + tw, barY + barH, (baseColor & 0x00FFFFFF) | 0xAA000000);
                g.fill(curX + 1, barY, curX + tw - 1, barY + 1, (baseColor & 0x00FFFFFF) | 0x55000000);
            } else if (hovered) {
                g.fillGradient(curX, barY, curX + tw, barY + barH,
                        blendColors(SRETheme.SURFACE_TOP_SOFT, baseColor, 0.22f), blendColors(SRETheme.SCROLL_TRACK, baseColor, 0.10f));
                g.fill(curX, barY + barH - 1, curX + tw, barY + barH, (baseColor & 0x00FFFFFF) | 0x66000000);
                g.renderOutline(curX, barY, tw, barH, (baseColor & 0x00FFFFFF) | 0x44000000);
            } else {
                g.fill(curX, barY, curX + tw, barY + barH, SRETheme.withAlpha(SRETheme.SURFACE_TOP_SOFT, 0x33));
                g.renderOutline(curX, barY, tw, barH, SRETheme.withAlpha(SRETheme.BORDER, 0x33));
            }

            String label = Component.translatable(cats.get(i).labelKey).getString();
            String truncated = font.plainSubstrByWidth(label, tw - 4);
            int textColor = active ? (baseColor | 0xFF000000) : hovered ? 0xFFFFF4DC : 0xFF9E8B6E;
            g.drawCenteredString(font, truncated, curX + tw / 2, barY + (barH - font.lineHeight) / 2, textColor);
            curX += tw + TAB_GAP;
        }
    }

    private void renderListCard(GuiGraphics g, Object role, int x, int y, int w, int h, float hover, boolean selected) {
        int rawColor = RoleUtils.getRoleOrModifierColor(role);
        int roleColor = rawColor | 0xFF000000;
        int outerBorder = selected ? SRETheme.GOLD
                : (hover > 0.05f ? blendColors(SRETheme.CARD_BORDER, SRETheme.GOLD_DIM, hover) : SRETheme.CARD_BORDER);
        g.fill(x, y, x + w, y + h, outerBorder);

        int bgL, bgR;
        if (selected) {
            bgL = 0xFF5A4520;
            bgR = 0xFF3A2A10;
        } else if (hover > 0.05f) {
            bgL = blendColors(SRETheme.SURFACE_TOP_SOFT, 0xFF5A4520, hover);
            bgR = blendColors(SRETheme.SCROLL_TRACK, 0xFF3A2A10, hover);
        } else {
            bgL = SRETheme.SURFACE_TOP_SOFT;
            bgR = SRETheme.SCROLL_TRACK;
        }
        g.fillGradient(x + 1, y + 1, x + w - 1, y + h - 1, bgL, bgR);
        g.fill(x + 1, y + 1, x + w - 1, y + 2, selected ? SRETheme.withAlpha(SRETheme.BRASS_BRIGHT, 0x44) : (hover > 0.05f ? 0x25FFFFFF : 0x10FFFFFF));

        int barW = 3;
        g.fill(x + 1, y + 1, x + 1 + barW, y + h - 1, roleColor);
        g.fillGradient(x + 1 + barW, y + 1, x + 1 + barW + 4, y + h - 1, (rawColor & 0x00FFFFFF) | 0x40000000,
                0x00000000);

        int iconX = x + 1 + barW + 5, iconY = y + (h - ICON_SIZE) / 2;
        g.fill(iconX, iconY, iconX + ICON_SIZE, iconY + ICON_SIZE, blendColors(SRETheme.SCROLL_TRACK, roleColor, 0.25f));
        boolean iconOk = false;
        if (role instanceof GameModeIntroEntry modeEntry) {
            iconOk = true;
            g.renderItem(modeEntry.group().icon.getDefaultInstance(), iconX + 5, iconY + 5);
        } else if (role instanceof Item it) {
            iconOk = true;
            g.renderItem(it.getDefaultInstance(), iconX + 5, iconY + 5);
        } else if (role instanceof CustomItemIntroEntry entry) {
            iconOk = true;
            ItemStack stack = entry.iconStack();
            if (!stack.isEmpty())
                g.renderItem(stack, iconX + 5, iconY + 5);
        } else if (role instanceof IntroMobEffect effect && this.minecraft != null) {
            iconOk = true;
            TextureAtlasSprite sprite = this.minecraft.getMobEffectTextures().get(effect.holder);
            g.blit(iconX + 5, iconY + 5, 0, 16, 16, sprite);
        } else if (role instanceof AreasSettings) {
            iconOk = true;
            g.renderItem(Items.MAP.getDefaultInstance(), iconX + 5, iconY + 5);
        } else {
            try {
                g.blit(getTypeIcon(role), iconX, iconY, 0f, 0f, ICON_SIZE, ICON_SIZE, ICON_SIZE, ICON_SIZE);
                iconOk = true;
            } catch (Exception ignored) {
            }
        }
        if (!iconOk) {
            g.fill(iconX, iconY, iconX + ICON_SIZE, iconY + ICON_SIZE, blendColors(SRETheme.SURFACE_TOP_SOFT, roleColor, 0.55f));
            String initial = RoleUtils.getRoleOrModifierOrItemName(role).getString();
            if (!initial.isEmpty())
                g.drawCenteredString(font,
                        Component.literal(String.valueOf(initial.charAt(0)).toUpperCase())
                                .withStyle(ChatFormatting.BOLD),
                        iconX + ICON_SIZE / 2, iconY + (ICON_SIZE - font.lineHeight) / 2, 0xFFFFFF);
        }
        g.renderOutline(iconX, iconY, ICON_SIZE, ICON_SIZE, blendColors(roleColor, 0xFFFFFFFF, 0.3f));

        int textX = iconX + ICON_SIZE + 5, textMaxW = w - (textX - x) - 6;
        g.drawString(font,
                font.plainSubstrByWidth(RoleUtils.getRoleOrModifierOrItemTypeName(role).getString(), textMaxW),
                textX, y + 5, selected ? SRETheme.GOLD : blendColors(SRETheme.MUTED, SRETheme.GOLD_DIM, hover), false);

        int nameY = y + 5 + font.lineHeight + 1;
        List<FormattedCharSequence> nameLines = font.split(RoleUtils.getRoleOrModifierOrItemNameWithColor(role),
                textMaxW);
        if (!nameLines.isEmpty())
            g.drawString(font, nameLines.get(0), textX, nameY,
                    selected ? SRETheme.TITLE : (hover > 0.3f ? SRETheme.TEXT : 0xFFE8D8B0), selected);

        Component subText = getCardSubText(role);
        if (subText != null) {
            int subColor = 0xFFFFFFFF;
            var tc = subText.getStyle().getColor();
            if (tc != null)
                subColor = new java.awt.Color(tc.getValue()).getRGB();
            g.drawString(font, font.plainSubstrByWidth(subText.getString(), textMaxW), textX,
                    nameY + font.lineHeight + 1, subColor, false);
        }

        if (selected) {
            int indX = x + w - 4;
            g.fill(indX, y + 3, indX + 3, y + h - 3, blendColors(roleColor, 0xFFFFFFFF, 0.7f));
            g.renderOutline(x - 1, y - 1, w + 2, h + 2, (rawColor & 0x00FFFFFF) | 0x55000000);
        }
        if (isItemDisabled(role)) {
            g.fill(x + 1, y + 1, x + w - 1, y + h - 1, 0x88000000);
            g.renderOutline(x, y, w, h, 0xFFCC3333);
        }
    }

    private boolean isItemDisabled(Object role) {
        if (role instanceof SRERole r)
            // 展示用判定：不把「角色旅程未解锁」算作禁用（U 键介绍页不因旅程锁显示禁用）
            return SREDisableManager.isRoleDisabledForDisplay(r);
        if (role instanceof SREModifier m)
            return SREDisableManager.isModifierDisabled(m);
        return false;
    }

    private Component getCardSubText(Object role) {
        if (role instanceof SRERole r) {
            // 走 RoleUtils：会按 RoleTeam 把中立细分为偏好 / 杀手方 / 事件 / 特殊 / 独立胜利中立
            return RoleUtils.getRoleTypeName(r);
        }
        if (role instanceof GameModeIntroEntry entry) {
            MutableComponent text = Component
                    .translatable("gamemode_intro.min_players", entry.minPlayerCount())
                    .withColor(entry.group().color);
            GameMode running = runningGameMode();
            if (running != null && entry.isRunningMode(running))
                text.append(Component.translatable("gamemode_intro.running_marker"));
            return text;
        }

        if (role instanceof CustomItemIntroEntry entry) {
            // 卡片副标题显示配置里的 id，方便按 id 对照
            return Component.literal(entry.id()).withColor(0x8FA89E);
        }
        return Component.literal("");
    }

    // 辅助方法：获取标签栏和内容区域坐标
    private int getDetailTabBarTop() {
        return panelY + BANNER_H + PANEL_PAD;
    }

    private int getRightContentTop() {
        if (selectedRole == null) {
            return panelY + PANEL_PAD;
        }
        return getDetailTabBarTop() + DETAIL_TAB_H + 6; // 6px 上边距
    }

    private int getRightContentHeight() {
        return panelY + panelH - getRightContentTop() - PANEL_PAD;
    }

    private void renderRightPanel(GuiGraphics g, int mouseX, int mouseY) {
        drawPanelBg(g, rightX, panelY, rightW, panelH);

        if (selectedRole == null) {
            // 没有选中条目时：若在赞助者分类（或有可见标签页），直接展示内容区，不渲染多余的单项标签栏
            if (activeTabIndex >= 0 && activeTabIndex < tabs.size() && isTabVisible(activeTabIndex)) {
                DetailTab currentTab = tabs.get(activeTabIndex);
                int contentY = getRightContentTop();
                int contentH = getRightContentHeight();
                int contentWidth = rightW - PANEL_PAD * 2 - SCROLL_W - 2;
                currentTab.render(g, rightX + PANEL_PAD, contentY, contentWidth, contentH, mouseX, mouseY, 0);
                int sbX = rightX + rightW - PANEL_PAD - SCROLL_W;
                renderVScrollbar(g, sbX, contentY, contentH, currentTab.getScrollOffset(), currentTab.getMaxScroll(),
                        currentTab.getContentHeight(), mouseX, mouseY, isDraggingDetailScroll);
            } else {
                g.drawCenteredString(font,
                        Component.translatable("screen.roleintroduce.select_hint").withStyle(ChatFormatting.GRAY),
                        rightX + rightW / 2, panelY + panelH / 2, SRETheme.MUTED);
            }
            return;
        }

        int rawColor = RoleUtils.getRoleOrModifierColor(selectedRole);
        // 左半：保持不变
        g.fillGradient(rightX + 1, panelY + 1, rightX + rightW / 2, panelY + BANNER_H,
                (rawColor & 0x00FFFFFF) | 0xCC000000, (rawColor & 0x00FFFFFF) | 0x44000000);

        // 右半：使用二维渐变，水平从左到右渐变为透明，垂直保留层次
        int centerX = rightX + rightW / 2;
        int rightEdge = rightX + rightW - 1;
        int topY = panelY + 1;
        int bottomY = panelY + BANNER_H;

        int colorTopLeft = (rawColor & 0x00FFFFFF) | 0xCC000000; // 高透明度（顶部）
        int colorBottomLeft = (rawColor & 0x00FFFFFF) | 0x44000000; // 低透明度（底部）
        int colorTransparent = 0x00000000; // 完全透明

        fillGradient2D(g,
                centerX, topY, rightEdge, bottomY,
                colorTopLeft, // 左上角：与左半顶部一致
                colorTransparent, // 右上角：透明
                colorBottomLeft, // 左下角：与左半底部一致
                colorTransparent // 右下角：透明
        );

        int bIconSize = BANNER_H - 6;
        int bIconX = rightX + PANEL_PAD, bIconY = panelY + 3;
        g.fill(bIconX, bIconY, bIconX + bIconSize, bIconY + bIconSize,
                blendColors(SRETheme.SCROLL_TRACK, rawColor | 0xFF000000, 0.3f));
        if (selectedRole instanceof GameModeIntroEntry modeEntry) {
            g.renderItem(modeEntry.group().icon.getDefaultInstance(), bIconX + (bIconSize - 16) / 2,
                    bIconY + (bIconSize - 16) / 2);
        } else if (selectedRole instanceof Item it) {
            g.renderItem(it.getDefaultInstance(), bIconX + (bIconSize - 16) / 2, bIconY + (bIconSize - 16) / 2);
        } else if (selectedRole instanceof CustomItemIntroEntry entry) {
            ItemStack stack = entry.iconStack();
            if (!stack.isEmpty())
                g.renderItem(stack, bIconX + (bIconSize - 16) / 2, bIconY + (bIconSize - 16) / 2);
        } else if (selectedRole instanceof IntroMobEffect effect && this.minecraft != null) {
            TextureAtlasSprite sprite = this.minecraft.getMobEffectTextures().get(effect.holder);
            g.blit(bIconX + (bIconSize - 16) / 2, bIconY + (bIconSize - 16) / 2, 0, 16, 16, sprite);
        } else {
            try {
                g.blit(getTypeIcon(selectedRole), bIconX, bIconY, 0f, 0f, bIconSize, bIconSize, bIconSize, bIconSize);
            } catch (Exception ignored) {
                String s = RoleUtils.getRoleOrModifierOrItemName(selectedRole).getString();
                if (!s.isEmpty())
                    g.drawCenteredString(font,
                            Component.literal(String.valueOf(s.charAt(0)).toUpperCase()).withStyle(ChatFormatting.BOLD),
                            bIconX + bIconSize / 2, bIconY + (bIconSize - font.lineHeight) / 2, 0xFFFFFF);
            }
        }
        g.renderOutline(bIconX, bIconY, bIconSize, bIconSize, (rawColor & 0x00FFFFFF) | 0xAA000000);

        Component nameLine = Component.translatable("gui.roleintroduce.right.warp",
                RoleUtils.getRoleOrModifierOrItemTypeName(selectedRole).withStyle(ChatFormatting.BOLD,
                        ChatFormatting.AQUA),
                RoleUtils.getRoleOrModifierOrItemName(selectedRole));
        int nameX = bIconX + bIconSize + 5;
        int nameMaxW = isPonderButtonVisible() ? getPonderButtonX() - nameX - 4 : rightX + rightW - PANEL_PAD - nameX;
        // 「测试中职业」标记：显示在职业名左侧，鼠标悬停给出提醒文案
        boolean testRole = TestRoleHelper.isTestRole(selectedRole instanceof SREAbstractInfoClass info ? info : null);
        Component testBadge = Component.translatable("screen.roleintroduce.test_role.badge")
                .withStyle(ChatFormatting.RED, ChatFormatting.BOLD);
        if (testRole) {
            nameLine = Component.empty()
                    .append(testBadge)
                    .append(Component.literal(" "))
                    .append(nameLine);
        }
        Component displayName = substrByWidth(nameLine, Math.max(16, nameMaxW));
        int nameY = panelY + (BANNER_H - font.lineHeight) / 2;
        g.drawString(font, displayName, nameX, nameY, 0xFFFFFF, true);

        if (testRole) {
            int badgeW = font.width(testBadge) + font.width(" ");
            if (isInRect(mouseX, mouseY, nameX, nameY, badgeW, font.lineHeight)) {
                g.renderTooltip(font, Component.translatable("screen.roleintroduce.test_role.tip"), mouseX, mouseY);
            }
        }

        if (isItemDisabled(selectedRole)) {
            int nameWidth = font.width(displayName);
            g.drawString(font, Component.translatable("screen.roleintroduce.disabled").withStyle(ChatFormatting.RED),
                    nameX + nameWidth + 5, nameY, 0xFFFFFF, true);
        }

        renderPonderButton(g, mouseX, mouseY);

        int tabBarH = DETAIL_TAB_H;
        int contentY = getRightContentTop();
        int contentH = getRightContentHeight();

        renderDetailTabBar(g, mouseX, mouseY, rightX + PANEL_PAD, getDetailTabBarTop(), rightW - PANEL_PAD * 2,
                tabBarH);

        if (activeTabIndex >= 0 && activeTabIndex < tabs.size()) {
            DetailTab currentTab = tabs.get(activeTabIndex);
            int contentWidth = rightW - PANEL_PAD * 2 - SCROLL_W - 2;
            currentTab.render(g, rightX + PANEL_PAD, contentY, contentWidth, contentH, mouseX, mouseY, 0);
            int sbX = rightX + rightW - PANEL_PAD - SCROLL_W;
            renderVScrollbar(g, sbX, contentY, contentH, currentTab.getScrollOffset(), currentTab.getMaxScroll(),
                    currentTab.getContentHeight(), mouseX, mouseY, isDraggingDetailScroll);
        }
    }

    private void renderDetailTabBar(GuiGraphics g, int mouseX, int mouseY, int barX, int barY, int barW, int barH) {
        int visibleCount = 0;
        for (int i = 0; i < tabs.size(); i++)
            if (isTabVisible(i))
                visibleCount++;
        if (visibleCount == 0)
            return;

        int gap = DETAIL_TAB_GAP;
        int totalGap = gap * (visibleCount - 1);
        int btnW = (barW - totalGap) / visibleCount;
        int curX = barX;
        for (int i = 0; i < tabs.size(); i++) {
            DetailTab tab = tabs.get(i);
            if (!isTabVisible(i))
                continue;

            boolean active = (i == activeTabIndex);
            boolean hovered = !active && isInRect(mouseX, mouseY, curX, barY, btnW, barH);
            int baseColor = tab.getColor();
            if (active) {
                g.fillGradient(curX, barY, curX + btnW, barY + barH,
                        blendColors(SRETheme.SURFACE_TOP_SOFT, baseColor, 0.55f), blendColors(SRETheme.SCROLL_TRACK, baseColor, 0.30f));
                g.renderOutline(curX, barY, btnW, barH, SRETheme.withAlpha(SRETheme.BORDER, 0x55));
                g.fill(curX, barY + barH - 2, curX + btnW, barY + barH, baseColor);
            } else if (hovered) {
                g.fillGradient(curX, barY, curX + btnW, barY + barH,
                        blendColors(SRETheme.SURFACE_TOP_SOFT, baseColor, 0.25f), blendColors(SRETheme.SCROLL_TRACK, baseColor, 0.12f));
                g.renderOutline(curX, barY, btnW, barH, (baseColor & 0x00FFFFFF) | 0x44000000);
            } else {
                g.fill(curX, barY, curX + btnW, barY + barH, SRETheme.withAlpha(SRETheme.SURFACE_TOP_SOFT, 0x55));
                g.renderOutline(curX, barY, btnW, barH, SRETheme.withAlpha(SRETheme.BORDER, 0x55));
            }
            // 1px 左右边框
            g.fill(curX, barY, curX + 1, barY + barH, 0x55FFFFFF);
            g.fill(curX + btnW - 1, barY, curX + btnW, barY + barH, 0x55FFFFFF);

            Component title = tab.getTitle();
            Component truncated = substrByWidth(title, btnW - 4);
            int textColor = active ? 0xFFFFF4DC : hovered ? 0xFFFFF4DC : 0xFF9E8B6E;
            g.drawCenteredString(font, truncated, curX + btnW / 2, barY + (barH - font.lineHeight) / 2, textColor);
            if (hovered && font.width(title) > btnW - 4) g.renderTooltip(font, title, mouseX, mouseY);
            curX += btnW + gap;
        }
    }

    /**
     * 截断 Component 使其渲染宽度不超过 maxWidth，保留样式和兄弟顺序。
     * 在截断处末尾添加省略号（如果发生了截断）。
     */
    private Component substrByWidth(Component component, int maxWidth) {
        if (maxWidth <= 0) {
            return Component.empty();
        }
        // 先计算整个组件的宽度，如果不需要截断就直接返回
        int fullWidth = font.width(component);
        if (fullWidth <= maxWidth) {
            return component;
        }

        // 扁平化组件为样式文本片段列表
        List<Component> parts = new ArrayList<>();
        component.visit((style, text) -> {
            if (!text.isEmpty()) {
                parts.add(Component.literal(text).withStyle(style));
            }
            return Optional.empty();
        }, Style.EMPTY);

        // 计算省略号（使用最后一个片段的样式，如果有的话）
        Component ellipsisComponent = parts.isEmpty() ? Component.literal("...")
                : Component.literal("...").withStyle(parts.get(parts.size() - 1).getStyle());
        int ellipsisWidth = font.width(ellipsisComponent);

        MutableComponent result = Component.empty();
        int accumulated = 0;
        boolean truncated = false;

        for (Component part : parts) {
            int partWidth = font.width(part);
            if (accumulated + partWidth <= maxWidth) {
                result.append(part);
                accumulated += partWidth;
            } else {
                // 需要截断当前片段
                int remaining = maxWidth - accumulated;
                if (remaining > 0) {
                    String text = part.getString();
                    Style style = part.getStyle();
                    if (remaining >= ellipsisWidth) {
                        String trimmed = font.plainSubstrByWidth(text, remaining - ellipsisWidth);
                        result.append(Component.literal(trimmed + "...").withStyle(style));
                    } else {
                        result.append(Component.literal("...").withStyle(style));
                    }
                }
                truncated = true;
                break;
            }
        }

        return truncated ? result : component;
    }

    // ══════════════════════════════════════════════════════════════════
    // 焦点切换
    // ══════════════════════════════════════════════════════════════════
    private void setFocusArea(FocusArea area) {
        if (currentFocusArea == area)
            return;
        if (currentFocusArea == FocusArea.SEARCH)
            searchWidget.setFocused(false);
        currentFocusArea = area;
        if (area == FocusArea.SEARCH)
            searchWidget.setFocused(true);
    }

    // ══════════════════════════════════════════════════════════════════
    // 鼠标事件
    // ══════════════════════════════════════════════════════════════════
    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (!history.isEmpty() && (button == 3 || button == 1 && isInRect((int) mx, (int) my, rightX, panelY, rightW, panelH))) {
            goBack();
            return true;
        }
        if (button == 0) {
            if (modeBtnX != null && modeBtnW != null) {
                for (int i = 0; i < modeBtnX.length; i++) {
                    int btnX = modeBtnX[i], btnW = modeBtnW[i];
                    if (btnW > 0 && isInRect((int) mx, (int) my, btnX, modeButtonY, btnW, modeButtonH)) {
                        IntroductionGameMode clickedMode = IntroductionGameMode.values()[i];
                        this.minecraft.getSoundManager()
                                .play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1f));
                        if (clickedMode == IntroductionGameMode.FILTER)
                            openFilterScreen();
                        else if (clickedMode == IntroductionGameMode.CURRENT) {
                            if (minecraft.player != null && SREClient.gameComponent != null
                                    && SREClient.gameComponent.isRunning()) {
                                refreshFilter(clickedMode);
                            }
                        } else if (currentMode != clickedMode) {
                            refreshFilter(clickedMode);
                        }
                        setFocusArea(FocusArea.MODE_BUTTONS);
                        return true;
                    }
                }
            }

            List<RoleCategory> cats = currentCategories();
            for (int i = 0; i < cats.size(); i++) {
                if (tabW[i] > 0 && isInRect((int) mx, (int) my, tabX[i], topBarY, tabW[i], TOP_BAR_H)) {
                    this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1f));
                    if (inNeutralSubMenu && i == BACK_INDEX) {
                        // 二级菜单的「返回」：收起细分菜单，回到一级的「中立阵营」
                        inNeutralSubMenu = false;
                        selectedCategoryIndex = NEUTRAL_CATEGORY_INDEX;
                        refreshFilter();
                        resetSelectionAfterFilter();
                    } else if (!inNeutralSubMenu && i == NEUTRAL_CATEGORY_INDEX) {
                        // 一级的「中立阵营」：展开为二级细分，默认落在「杀手方中立」
                        inNeutralSubMenu = true;
                        selectedCategoryIndex = 1;
                        refreshFilter();
                        resetSelectionAfterFilter();
                    } else if (selectedCategoryIndex != i) {
                        selectedCategoryIndex = i;
                        listScrollOffset = 0;
                        refreshFilter();
                        resetSelectionAfterFilter();
                    } else if (isSponsorCategory() && selectedRole != null) {
                        // 已经在赞助者分类下，再次点击导航栏「赞助者」重置到赞助名单主视图
                        selectedRole = null;
                        listScrollOffset = 0;
                        onSelectionChanged();
                    }
                    setFocusArea(FocusArea.CATEGORY_BAR);
                    return true;
                }
            }

            if (isPonderButtonVisible()
                    && selectedRole instanceof SRERole role
                    && isInRect((int) mx, (int) my, getPonderButtonX(), getPonderButtonY(),
                            PONDER_BTN_W, PONDER_BTN_H)) {
                this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1f));
                if (!RolePonderTutorial.open(role)) {
                    ponderHintUntil = System.currentTimeMillis() + 2500L;
                }
                setFocusArea(FocusArea.RIGHT_TABS);
                return true;
            }

            if (selectedRole != null) {
                int tabBarY = getDetailTabBarTop(), tabBarH = DETAIL_TAB_H;
                int tabXStart = rightX + PANEL_PAD, tabWTotal = rightW - PANEL_PAD * 2;
                int visibleCount = 0;
                for (int i = 0; i < tabs.size(); i++)
                    if (isTabVisible(i))
                        visibleCount++;
                if (visibleCount > 0) {
                    int gap = DETAIL_TAB_GAP, totalGap = gap * (visibleCount - 1);
                    int btnW = (tabWTotal - totalGap) / visibleCount;
                    int curX = tabXStart;
                    for (int i = 0; i < tabs.size(); i++) {
                        DetailTab tab = tabs.get(i);
                        if (!isTabVisible(i))
                            continue;
                        if (isInRect((int) mx, (int) my, curX, tabBarY, btnW, tabBarH)) {
                            if (activeTabIndex != i) {
                                this.minecraft.getSoundManager()
                                        .play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1f));
                                if (!tabs.get(i).canSwitchTo()) {
                                    return true;
                                }
                                tabs.get(activeTabIndex).onSwitchAway();
                                activeTabIndex = i;
                                tabs.get(activeTabIndex).onSwitchTo();
                            }
                            setFocusArea(FocusArea.RIGHT_TABS);
                            return true;
                        }
                        curX += btnW + gap;
                    }
                }
            }

            int areaX = leftX + PANEL_PAD, areaY = panelY + PANEL_PAD;
            int areaW = leftW - PANEL_PAD * 2 - SCROLL_W - 2, areaH = listAreaH();
            if (isInRect((int) mx, (int) my, areaX, areaY, areaW, areaH)) {
                for (int i = 0; i < filteredItems.size(); i++) {
                    int cardY = areaY + i * (CARD_H + CARD_SPACING) - listScrollOffset;
                    if (isInRect((int) mx, (int) my, areaX, cardY, areaW, CARD_H)) {
                        selectedRole = filteredItems.get(i);
                        clearPrevStatus();
                        onSelectionChanged();
                        this.minecraft.getSoundManager()
                                .play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1f));
                        setFocusArea(FocusArea.LEFT_LIST);
                        return true;
                    }
                }
                setFocusArea(FocusArea.LEFT_LIST);
                return true;
            }

            int lsbX = leftX + leftW - PANEL_PAD - SCROLL_W;
            if (isInRect((int) mx, (int) my, lsbX, areaY, SCROLL_W, areaH) && maxListScroll > 0) {
                isDraggingListScroll = true;
                dragListStartY = my;
                dragListStartOffset = listScrollOffset;
                setFocusArea(FocusArea.LEFT_LIST);
                return true;
            }

            if (activeTabIndex >= 0 && activeTabIndex < tabs.size() && isTabVisible(activeTabIndex)) {
                int contentY = getRightContentTop();
                int contentH = getRightContentHeight();
                int rsbX = rightX + rightW - PANEL_PAD - SCROLL_W;
                if (isInRect((int) mx, (int) my, rsbX, contentY, SCROLL_W, contentH)
                        && tabs.get(activeTabIndex).getMaxScroll() > 0) {
                    isDraggingDetailScroll = true;
                    dragDetailStartY = my;
                    dragDetailStartOffset = tabs.get(activeTabIndex).getScrollOffset();
                    setFocusArea(FocusArea.RIGHT_TABS);
                    return true;
                }
            }

            if (isInRect((int) mx, (int) my, leftX, topBarY, leftW - 2, TOP_BAR_H))
                setFocusArea(FocusArea.SEARCH);

            if (activeTabIndex >= 0 && activeTabIndex < tabs.size() && isTabVisible(activeTabIndex)) {
                DetailTab tab = tabs.get(activeTabIndex);
                int contentX = rightX + PANEL_PAD;
                int contentY = getRightContentTop();
                int contentW = rightW - PANEL_PAD * 2 - SCROLL_W - 2;
                int contentH = getRightContentHeight();
                if (isInRect((int) mx, (int) my, contentX, contentY, contentW, contentH)) {
                    if (tab.mouseClicked(mx, my, button, contentX, contentY, contentW, contentH)) {
                        return true;
                    }
                }
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    private void openFilterScreen() {
        LinkedHashMap<String, Component> optionMap = new LinkedHashMap<>();
        optionMap.put("inner.enable", Component.translatable("screen.roleintroduce.flag.inner.enable"));
        optionMap.put("inner.disable", Component.translatable("screen.roleintroduce.flag.inner.disable"));
        for (var it : FlagUtils.getAllFlagsSorted())
            optionMap.put(it, FlagUtils.getFlagName(it));
        ArrayList<String> versions = new ArrayList<>();
        versions.addAll(TMMRoles.getAllAddedVersions());
        versions.addAll(HMLModifiers.getAllAddedVersions());
        versions = new ArrayList<>(new HashSet<>(versions));
        versions.sort(VersionComparator.VERSION_COMPARATOR);
        for (var t : versions) {
            String key = "inner.version." + t;
            optionMap.put(key, FlagUtils.getFlagName(key));
        }
        FilterSelectionScreen screen = FilterSelectionScreen.builder(this)
                .title(Component.translatable("screen.filter_selection.title"))
                .subtitle(Component.translatable("screen.filter_selection.tip_flags"))
                .options(optionMap).multiSelect(true).dualPick(true)
                .defaultSelections(filterFlags)
                .defaultExclusions(excludeFlags)
                .dualCallback((included, excluded) -> {
                    filterFlags.clear();
                    filterFlags.addAll(included);
                    excludeFlags.clear();
                    excludeFlags.addAll(excluded);
                    refreshFilter(IntroductionGameMode.FILTER);
                })
                .build();
        screen.show(this.minecraft);
    }

    public void refreshFilter(IntroductionGameMode clickedMode) {
        clearPrevStatus();
        currentMode = clickedMode;
        listScrollOffset = 0;
        refreshFilter();
        if (selectedRole != null && !filteredItems.contains(selectedRole)) {
            selectedRole = filteredItems.isEmpty() ? null : filteredItems.get(0);
            onSelectionChanged();
        }
    }

    @SuppressWarnings("unused")
    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (isDraggingListScroll && maxListScroll > 0) {
            int areaH = listAreaH();
            int totalH = Math.max(1, filteredItems.size() * (CARD_H + CARD_SPACING));
            int thumbH = Math.max(SCROLL_MIN_THUMB, (int) (areaH * Math.min(1f, (float) areaH / totalH)));
            double trackH = areaH - thumbH;
            if (trackH > 0)
                listScrollOffset = Mth.clamp(
                        (int) (dragListStartOffset + (my - dragListStartY) / trackH * maxListScroll), 0, maxListScroll);
            return true;
        }
        if (isDraggingDetailScroll && !tabs.isEmpty() && activeTabIndex < tabs.size()) {
            DetailTab tab = tabs.get(activeTabIndex);
            if (tab.getMaxScroll() > 0) {
                int contentY = getRightContentTop();
                int contentH = getRightContentHeight();
                int totalH = tab.getContentHeight();
                int thumbH = Math.max(SCROLL_MIN_THUMB, (int) (contentH * Math.min(1f, (float) contentH / totalH)));
                double trackH = contentH - thumbH;
                if (trackH > 0)
                    tab.setScrollOffset(
                            (int) (dragDetailStartOffset + (my - dragDetailStartY) / trackH * tab.getMaxScroll()));
            }
            return true;
        }
        return super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        isDraggingListScroll = isDraggingDetailScroll = false;
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double scrollX, double scrollY) {
        if (mx >= leftX && mx < leftX + leftW && my >= panelY && my < panelY + panelH) {
            listScrollOffset = Mth.clamp((int) (listScrollOffset - scrollY * (CARD_H + CARD_SPACING)), 0,
                    maxListScroll);
            return true;
        }
        if (mx >= rightX && mx < rightX + rightW && my >= panelY && my < panelY + panelH) {
            if (!tabs.isEmpty() && activeTabIndex < tabs.size()) {
                DetailTab tab = tabs.get(activeTabIndex);
                int contentY = getRightContentTop();
                int contentH = getRightContentHeight();
                int areaX = rightX + PANEL_PAD;
                int areaW = rightW - PANEL_PAD * 2 - SCROLL_W - 2;
                if (mx >= areaX && mx < areaX + areaW && my >= contentY && my < contentY + contentH) {
                    tab.setScrollOffset(tab.getScrollOffset() - (int) (scrollY * (font.lineHeight + 2) * 3));
                    return true;
                }
            }
        }
        return super.mouseScrolled(mx, my, scrollX, scrollY);
    }

    // ══════════════════════════════════════════════════════════════════
    // 键盘事件
    // ══════════════════════════════════════════════════════════════════
    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == 258) {
            boolean forward = !hasShiftDown();
            FocusArea[] vals = FocusArea.values();
            int ord = currentFocusArea.ordinal();
            int nextOrd = forward ? (ord + 1) % vals.length : (ord - 1 + vals.length) % vals.length;
            setFocusArea(vals[nextOrd]);
            return true;
        }

        if (keyCode == 266 || keyCode == 267) {
            List<Integer> visibleIndices = new ArrayList<>();
            for (int i = 0; i < tabs.size(); i++)
                if (isTabVisible(i))
                    visibleIndices.add(i);
            if (!visibleIndices.isEmpty()) {
                int currentIdx = visibleIndices.indexOf(activeTabIndex);
                if (currentIdx == -1)
                    currentIdx = 0;
                int delta = keyCode == 266 ? -1 : 1;
                int newPos = Math.floorMod(currentIdx + delta, visibleIndices.size());
                int newActiveTabIndex = visibleIndices.get(newPos);
                if (newActiveTabIndex != activeTabIndex) {
                    if (!tabs.get(newActiveTabIndex).canSwitchTo()) {
                        return true;
                    }
                    tabs.get(activeTabIndex).onSwitchAway();
                    activeTabIndex = newActiveTabIndex;
                    tabs.get(activeTabIndex).onSwitchTo();
                    setFocusArea(FocusArea.RIGHT_TABS);
                }
            }
            return true;
        }

        if (keyCode == 265 || keyCode == 264) {
            int idx = filteredItems.indexOf(selectedRole) + (keyCode == 265 ? -1 : 1);
            idx = Mth.clamp(idx, 0, filteredItems.size() - 1);
            if (idx >= 0 && idx < filteredItems.size()) {
                clearPrevStatus();
                selectedRole = filteredItems.get(idx);
                onSelectionChanged();
                int cardY = idx * (CARD_H + CARD_SPACING);
                if (cardY < listScrollOffset)
                    listScrollOffset = cardY;
                else if (cardY + CARD_H > listScrollOffset + listAreaH())
                    listScrollOffset = cardY + CARD_H - listAreaH();
                listScrollOffset = Mth.clamp(listScrollOffset, 0, maxListScroll);
            }
            return true;
        }

        if (keyCode == 263 || keyCode == 262) {
            if (currentFocusArea == FocusArea.SEARCH) {
                // let EditBox handle
            } else if (currentFocusArea == FocusArea.MODE_BUTTONS) {
                int currentModeIndex = currentMode.ordinal();
                int delta = keyCode == 263 ? -1 : 1;
                int newIndex = Mth.clamp(currentModeIndex + delta, 0, IntroductionGameMode.values().length - 1);
                IntroductionGameMode newMode = IntroductionGameMode.values()[newIndex];
                if (newMode == IntroductionGameMode.FILTER)
                    openFilterScreen();
                else if (newMode != currentMode)
                    refreshFilter(newMode);
                return true;
            } else {
                int newIdx = Mth.clamp(selectedCategoryIndex + (keyCode == 263 ? -1 : 1), 0,
                        currentCategories().size() - 1);
                if (newIdx != selectedCategoryIndex) {
                    selectedCategoryIndex = newIdx;
                    listScrollOffset = 0;
                    refreshFilter();
                    resetSelectionAfterFilter();
                }
                return true;
            }
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    // ══════════════════════════════════════════════════════════════════
    // 工具
    // ══════════════════════════════════════════════════════════════════
    private static boolean isInRect(int px, int py, int x, int y, int w, int h) {
        return px >= x && px < x + w && py >= y && py < y + h;
    }

    private boolean isPonderButtonVisible() {
        return selectedRole instanceof SRERole && selectedRoleHasPonder;
    }

    private int getPonderButtonX() {
        return rightX + rightW - PANEL_PAD - PONDER_BTN_W;
    }

    private int getPonderButtonY() {
        return panelY + (BANNER_H - PONDER_BTN_H) / 2;
    }

    private void renderPonderButton(GuiGraphics g, int mouseX, int mouseY) {
        if (!isPonderButtonVisible()) {
            return;
        }
        int x = getPonderButtonX(), y = getPonderButtonY();
        boolean hovered = isInRect(mouseX, mouseY, x, y, PONDER_BTN_W, PONDER_BTN_H);
        g.fillGradient(x, y, x + PONDER_BTN_W, y + PONDER_BTN_H,
                hovered ? SRETheme.BORDER : 0xFF3A2A16, hovered ? 0xFF6B502A : 0xFF241A0F);
        g.renderOutline(x, y, PONDER_BTN_W, PONDER_BTN_H, 0xFFD8B96C);
        g.fill(x, y + PONDER_BTN_H - 2, x + PONDER_BTN_W, y + PONDER_BTN_H, 0xFFD8B96C);
        Component text = Component.translatable("screen.roleintroduce.ponder.button");
        g.drawCenteredString(font, text, x + PONDER_BTN_W / 2,
                y + (PONDER_BTN_H - font.lineHeight) / 2, hovered ? SRETheme.TEXT : 0xFFE4C982);
    }

    private static int blendColors(int c1, int c2, float t) {
        if (t <= 0f)
            return c1;
        if (t >= 1f)
            return c2;
        int r = (int) (((c1 >> 16) & 0xFF) + (((c2 >> 16) & 0xFF) - ((c1 >> 16) & 0xFF)) * t);
        int g = (int) (((c1 >> 8) & 0xFF) + (((c2 >> 8) & 0xFF) - ((c1 >> 8) & 0xFF)) * t);
        int b = (int) ((c1 & 0xFF) + ((c2 & 0xFF) - (c1 & 0xFF)) * t);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    private void drawPanelBg(GuiGraphics g, int x, int y, int w, int h) {
        g.fillGradient(x, y, x + w, y + h, SRETheme.withAlpha(SRETheme.SURFACE_TOP_SOFT, 0xD8), SRETheme.withAlpha(SRETheme.SURFACE_BOTTOM, 0xD8));
        g.renderOutline(x, y, w, h, SRETheme.BORDER);
        g.fill(x + 1, y + 1, x + w - 1, y + 2, SRETheme.withAlpha(SRETheme.BRASS_BRIGHT, 0x22));
    }

    private void renderVScrollbar(GuiGraphics g, int x, int y, int h,
            int scrollOffset, int maxScroll, int totalContentH,
            int mouseX, int mouseY, boolean dragging) {
        g.fill(x, y, x + SCROLL_W, y + h, SRETheme.SURFACE_TOP_SOFT);
        g.fill(x + 1, y + 1, x + SCROLL_W - 1, y + h - 1, SRETheme.withAlpha(SRETheme.BORDER, 0x55));
        if (maxScroll <= 0)
            return;

        float ratio = Math.min(1f, (float) h / Math.max(1, totalContentH));
        int thumbH = Math.max(SCROLL_MIN_THUMB, (int) (h * ratio));
        int thumbY = y + (int) ((h - thumbH) * ((float) scrollOffset / maxScroll));
        boolean hl = dragging || isInRect(mouseX, mouseY, x, thumbY, SCROLL_W, thumbH);

        g.fill(x, thumbY, x + SCROLL_W, thumbY + thumbH, hl ? SRETheme.GOLD_DIM : SRETheme.BORDER);
        g.fill(x + 1, thumbY + 1, x + SCROLL_W - 1, thumbY + thumbH - 1, hl ? SRETheme.GOLD : 0xFFB8960C);
        g.fill(x + 1, thumbY + 1, x + SCROLL_W - 1, thumbY + 3, 0x44FFFFFF);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
    }
}
