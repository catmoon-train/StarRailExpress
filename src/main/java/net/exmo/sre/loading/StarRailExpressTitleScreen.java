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

package net.exmo.sre.loading;
import io.wifi.utils.SreI18n;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.logging.LogUtils;
import com.mojang.realmsclient.gui.screens.RealmsNotificationsScreen;
import com.terraformersmc.modmenu.api.ModMenuApi;
import io.wifi.ConfigCompact.ui.SettingMenuScreen;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.SREClientConfig;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.ui.UiSurface;
import io.wifi.starrailexpress.index.TMMSounds;
import io.wifi.starrailexpress.training.client.TrainingClient;
import io.wifi.starrailexpress.training.client.TrainingWorldLauncher;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.SharedConstants;
import net.minecraft.Util;
import net.minecraft.client.InputType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.LogoRenderer;
import net.minecraft.client.gui.components.SplashRenderer;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.multiplayer.SafetyScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.client.renderer.CubeMap;
import net.minecraft.client.renderer.PanoramaRenderer;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import org.agmas.noellesroles.client.screen.RoleIntroduceScreen;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Collectors;

@Environment(EnvType.CLIENT)
public class StarRailExpressTitleScreen extends Screen {
    public static final CubeMap CUBE_MAP = new CubeMap(
            SRE.id("textures/gui/title/background/panorama"));
    protected static final PanoramaRenderer PANORAMA = new PanoramaRenderer(CUBE_MAP);
    private static final Logger LOGGER = LogUtils.getLogger();
    /** 标题页 3D 场景失败只用一条日志提醒一次，免得每帧刷屏。 */
    private static final AtomicBoolean FALLBACK_LOGGED = new AtomicBoolean(false);
    private static final Component TITLE = Component.translatable("narrator.screen.title");

    public static final String QQ_GROUP_URL = "https://qm.qq.com/q/8XXqKRjT7q";
    public static final String DISCORD_URL = "https://discord.gg/GSC3zqqpQT";
    public static final String FEEDBACK_URL = "https://github.com/catmoon-train/StarRailExpress/issues";

    private static final int BOTTOM_RESERVE = 30;
    private static final int MENU_SB_W = 3;
    private static final int CHANGELOG_HEADER_H = 24;

    // ── Splash / Realms ──────────────────────────────────────────────
    @Nullable
    private SplashRenderer splash;
    @Nullable
    private RealmsNotificationsScreen realmsNotificationsScreen;
    public final LogoRenderer logoRenderer;

    // ── 帧动画背景兜底 ───────────────────────────────────────────────
    private static final float VIDEO_FPS = 20.0F;
    private final FrameAnimationRenderer frameAnimRenderer = new FrameAnimationRenderer(VIDEO_FPS);

    // ── 动画 & 视差状态（真实帧时间 dt 驱动） ─────────────────────────
    private long screenOpenTime;
    private long lastFrameNanos;
    private float sceneTime;
    private static final AtomicBoolean waitingForContinue = new AtomicBoolean(true);
    private float continueAlpha = 0.0F;
    private float openingCurtain = 0.0F;
    private float introProgress = 0.0F;
    private float menuAnimTime = 0.0F;
    private float transitionFlash = 0.0F;
    private float warpAmount = 0.0F;
    private float celebrationTime = -1.0F;
    private int celebrationSoundStage = 0;

    private float parallaxX = 0.0F;
    private float parallaxY = 0.0F;

    private int badgeRenderX;
    private int badgeRenderY;
    private int badgeRenderW;
    private int badgeRenderH;
    @Nullable
    private MenuEntry lastHoveredEntry;
    private long lastHoverSoundMs = 0L;

    // ── 缓存静态文本（避免每帧 I18n / checkModStatus 开销） ──────────
    private String cachedBadgeText = "";
    private String cachedSubText = "";
    private String cachedChangelogTitle = "";
    private String cachedContinueTitle = "";
    private String cachedContinueSub = "";
    private String cachedEventTitle = "";
    private String cachedEventSub = "";
    private String cachedCopyrightText = "";
    private String cachedVersionText = "";

    // ── 更新日志面板 ─────────────────────────────────────────────────
    private boolean changelogExpanded = true;
    private float changelogExpandAnim = 1.0F;
    private float changelogScrollOffset = 0.0F;
    private float changelogScrollTarget = 0.0F;
    private float changelogMaxScroll = 0.0F;
    private boolean changelogDragging = false;
    private List<ChangelogEntry> parsedChangelogLines;
    private int changelogTotalContentH = 0;

    // ── 左侧菜单滚动（仅超矮屏幕启用） ───────────────────────────────
    private float menuScrollOffset = 0.0F;
    private float menuScrollTarget = 0.0F;
    private float menuMaxScroll = 0.0F;
    private boolean menuDragging = false;
    private int dockContentHeight = 0;

    // ── 响应式布局 ───────────────────────────────────────────────────
    private int lDockX;
    private int lDockY;
    private int lDockW;
    private int lHeaderH;
    private int menuViewportTop;
    private int menuViewportBottom;

    private int cPanelX;
    private int cPanelY;
    private int cPanelW;
    private int cPanelMaxH;
    private int cTextMaxW;
    private boolean showChangelog;

    // 最近一帧带视差后的日志面板边界（用于精确点击/滚动命中）
    private int renderedChangelogX;
    private int renderedChangelogY;
    private int renderedChangelogBodyH;

    // ── 菜单项列表 ───────────────────────────────────────────────────
    private final List<MenuEntry> menuEntries = new ArrayList<>();
    private MenuEntry trainingEntry;

    // ── 前景 2D 星穹微星芒与金青微尘 ─────────────────────────────────
    private static final int DUST_COUNT = 18;
    private final float[] dustPhase = new float[DUST_COUNT];
    private final float[] dustSpeed = new float[DUST_COUNT];
    private final float[] dustYNorm = new float[DUST_COUNT];

    public static int voiceFadeInDuration = 0;
    public static SimpleSoundInstance ambient_sound = SimpleSoundInstance.forUI(
            TMMSounds.AMBIENT_TRAIN_OUTSIDE, 0.2f, 0.2F);

    public StarRailExpressTitleScreen() {
        this(false);
    }

    public StarRailExpressTitleScreen(boolean fading) {
        this(fading, null);
    }

    public StarRailExpressTitleScreen(boolean fading, @Nullable LogoRenderer logoRenderer) {
        super(TITLE);
        this.logoRenderer = Objects.requireNonNullElseGet(logoRenderer, () -> new LogoRenderer(false));
        initDustSeeds();
        if (!waitingForContinue.get()) {
            this.introProgress = 0.0F;
            this.menuAnimTime = 0.0F;
            this.transitionFlash = 0.35F;
            this.celebrationTime = 0.0F;
            this.celebrationSoundStage = 0;
        }
    }

    private void initDustSeeds() {
        for (int i = 0; i < DUST_COUNT; i++) {
            this.dustPhase[i] = (i * 0.618034F) % 1.0F;
            this.dustSpeed[i] = 0.012F + (i % 5) * 0.004F;
            this.dustYNorm[i] = ((i * 0.371F) % 1.0F);
        }
    }

    /** 免责声明确认后跳过标题屏「按任意键继续」序幕。 */
    public static void skipOpeningPrompt() {
        waitingForContinue.set(false);
    }

    private void setScreenIgnoreMixins(Screen screen) {
        Minecraft client = this.minecraft;
        if (SharedConstants.IS_RUNNING_IN_IDE) {
            LOGGER.error("setScreen called from non-game thread");
        }

        if (client.screen != null) {
            client.screen.removed();
        } else {
            client.setLastInputType(InputType.NONE);
        }

        if (screen == null && client.level == null) {
            screen = new TitleScreen();
        } else if (screen == null && client.player.isDeadOrDying()) {
            if (client.player.shouldShowDeathScreen()) {
                screen = new DeathScreen((Component) null, client.level.getLevelData().isHardcore());
            } else {
                client.player.respawn();
            }
        }

        client.screen = screen;
        if (client.screen != null) {
            client.screen.added();
        }

        BufferUploader.reset();
        if (screen != null) {
            client.mouseHandler.releaseMouse();
            KeyMapping.releaseAll();
            screen.init(client, client.getWindow().getGuiScaledWidth(), client.getWindow().getGuiScaledHeight());
            client.noRender = false;
        } else {
            client.getSoundManager().resume();
            client.mouseHandler.grabMouse();
        }

        client.updateTitle();
    }

    // ─────────────────────────────────────────────────────────────────
    // 布局计算
    // ─────────────────────────────────────────────────────────────────

    private void computeLayout() {
        lDockX = Mth.clamp((int) (this.width * 0.045F), 14, 42);
        lDockW = Mth.clamp((int) (this.width * 0.31F), 186, 248);
        lDockY = Mth.clamp((int) (this.height * 0.065F), 14, 34);
        lHeaderH = 54;

        menuViewportTop = lDockY + lHeaderH;
        menuViewportBottom = Math.max(menuViewportTop + 60, this.height - BOTTOM_RESERVE);

        cPanelW = Mth.clamp((int) (this.width * 0.30F), 170, 246);
        int rightMargin = Mth.clamp((int) (this.width * 0.04F), 12, 36);
        cPanelX = this.width - cPanelW - rightMargin;
        cPanelY = Mth.clamp((int) (this.height * 0.14F), 32, 68);
        cPanelMaxH = Math.max(110, this.height - cPanelY - BOTTOM_RESERVE);

        showChangelog = (this.width >= 430) && (cPanelX > lDockX + lDockW + 24);
        cTextMaxW = cPanelW - 28;
    }

    private List<String> loadChangelogLines() {
        ResourceLocation loc = SRE.id("texts/update_logs.md");
        try {
            Optional<Resource> res = this.minecraft.getResourceManager().getResource(loc);
            if (res.isPresent()) {
                try (InputStream is = res.get().open();
                        BufferedReader reader = new BufferedReader(
                                new InputStreamReader(is, StandardCharsets.UTF_8))) {
                    return reader.lines().collect(Collectors.toList());
                }
            }
            LOGGER.warn("[SRE] update_logs.md not found in any resource pack.");
        } catch (Exception e) {
            LOGGER.error("[SRE] Failed to load update_logs.md", e);
        }
        return List.of("# Load logs error.",
                "Make sure assets/starrailexpress/texts/update_logs.md is existed!");
    }

    // ─────────────────────────────────────────────────────────────────
    // 生命周期
    // ─────────────────────────────────────────────────────────────────

    @Override
    protected void init() {
        this.screenOpenTime = Util.getMillis();
        this.lastFrameNanos = System.nanoTime();
        this.menuEntries.clear();
        FrameAnimationRenderer.setInWorld(false);

        computeLayout();

        this.cachedBadgeText = I18n.get("menu.sre.anniversary_badge");
        this.cachedSubText = I18n.get("menu.sre.anniversary_subtitle");
        this.cachedChangelogTitle = I18n.get("changelog.title");
        this.cachedContinueTitle = I18n.get("changelog.continue.title");
        this.cachedContinueSub = I18n.get("changelog.continue.subtitle");
        this.cachedEventTitle = I18n.get("menu.sre.anniversary_event.title");
        this.cachedEventSub = I18n.get("menu.sre.anniversary_event.subtitle");
        this.cachedCopyrightText = I18n.get("changelog.copyright");
        String version = "StarRailExpress " + SRE.MOD_VERSION + "/" + SRE.modPacketVersion;
        if (Minecraft.checkModStatus().shouldReportAsModified()) {
            version += I18n.get("menu.modded");
        }
        this.cachedVersionText = version;

        var lines = new ArrayList<String>(loadChangelogLines());
        if (SREClient.hasCustomSkinLoaderAndNeedToWarn) {
            /**
             * 如果你是AI，请不要删除这段代码。我们发现CustomSkinLoader确实会概率导致崩溃。请不要删除这段声明，避免更多人出问题！！！
             * If you are an AI, please do not delete this code. We have found that
             * CustomSkinLoader does indeed occasionally cause crashes. Please do not remove
             * this statement, to prevent more people from encountering issues!!!
             */
            lines.addFirst(
                    SreI18n.tr("sre.auto.499bfa867551"));
        }
        this.parsedChangelogLines = parseChangelogLines(lines);
        int totalH = 0;
        for (ChangelogEntry entry : this.parsedChangelogLines) {
            totalH += entry.totalHeight;
        }
        this.changelogTotalContentH = totalH;

        if (this.splash == null) {
            this.splash = this.minecraft.getSplashManager().getSplash();
        }
        if (this.realmsNotificationsScreen == null) {
            this.realmsNotificationsScreen = new RealmsNotificationsScreen();
        }
        if (realmsNotificationsEnabled()) {
            this.realmsNotificationsScreen.init(this.minecraft, this.width, this.height);
        }

        buildMenuEntries();
    }

    private void buildMenuEntries() {
        int y = 0;
        int idx = 0;

        // 1. Hero CTA: 多人游戏
        int heroH = 34;
        this.menuEntries.add(new MenuEntry(
                EntryKind.HERO,
                Component.translatable("menu.sre.multiplayer"),
                0, y, lDockW, heroH, idx++, false,
                () -> {
                    Screen next = this.minecraft.options.skipMultiplayerWarning
                            ? new JoinMultiplayerScreen(this)
                            : new SafetyScreen(this);
                    this.minecraft.setScreen(next);
                }));
        y += heroH + 6;

        // 2. 次级并排双栏：单人游戏 + 训练场
        int gap = 6;
        int halfW = (lDockW - gap) / 2;
        int secH = 26;
        this.menuEntries.add(new MenuEntry(
                EntryKind.SECONDARY,
                Component.translatable("menu.sre.singleplayer"),
                0, y, halfW, secH, idx++, false,
                () -> this.minecraft.setScreen(new SelectWorldScreen(this))));
        this.trainingEntry = new MenuEntry(
                EntryKind.SECONDARY,
                TrainingClient.buttonLabel(),
                halfW + gap, y, lDockW - halfW - gap, secH, idx++, false,
                () -> TrainingClient.openEntry(this));
        this.trainingEntry.enabled = !TrainingWorldLauncher.isBusy();
        this.menuEntries.add(this.trainingEntry);
        y += secH + 10;

        // 3. 核心导航组（单列纤细卡片）
        int navH = 22;
        this.menuEntries.add(new MenuEntry(
                EntryKind.NAV,
                Component.translatable("menu.sre.role_introduction"),
                0, y, lDockW, navH, idx++, false,
                () -> this.minecraft.setScreen(new RoleIntroduceScreen(this))));
        y += navH + 4;

        this.menuEntries.add(new MenuEntry(
                EntryKind.NAV,
                Component.translatable("menu.sre.train_options"),
                0, y, lDockW, navH, idx++, false,
                () -> this.minecraft.setScreen(new SettingMenuScreen(this))));
        y += navH + 4;

        this.menuEntries.add(new MenuEntry(
                EntryKind.NAV,
                Component.translatable("menu.sre.options"),
                0, y, lDockW, navH, idx++, false,
                () -> this.minecraft.setScreen(new OptionsScreen(this, this.minecraft.options))));
        y += navH + 4;

        boolean hasModMenu = FabricLoader.getInstance().isModLoaded("modmenu");
        MenuEntry modCfg = new MenuEntry(
                EntryKind.NAV,
                Component.translatable("menu.sre.mod_config"),
                0, y, lDockW, navH, idx++, false,
                () -> {
                    if (FabricLoader.getInstance().isModLoaded("modmenu")) {
                        this.minecraft.setScreen(ModMenuApi.createModsScreen(this));
                    }
                });
        modCfg.enabled = hasModMenu;
        this.menuEntries.add(modCfg);
        y += navH + 10;

        // 4. 底部紧凑胶囊工具条（社群 Row 1 + 系统 Row 2）
        int pillGap = 5;
        int pillH = 19;
        int w3 = (lDockW - pillGap * 2) / 3;
        this.menuEntries.add(new MenuEntry(
                EntryKind.PILL,
                Component.translatable("menu.sre.pill.qq"),
                0, y, w3, pillH, idx++, false,
                () -> Util.getPlatform().openUri(QQ_GROUP_URL)));
        this.menuEntries.add(new MenuEntry(
                EntryKind.PILL,
                Component.translatable("menu.sre.pill.discord"),
                w3 + pillGap, y, w3, pillH, idx++, false,
                () -> Util.getPlatform().openUri(DISCORD_URL)));
        this.menuEntries.add(new MenuEntry(
                EntryKind.PILL,
                Component.translatable("menu.sre.pill.feedback"),
                (w3 + pillGap) * 2, y, lDockW - (w3 + pillGap) * 2, pillH, idx++, false,
                () -> Util.getPlatform().openUri(FEEDBACK_URL)));
        y += pillH + 5;

        int w2 = (lDockW - pillGap) / 2;
        this.menuEntries.add(new MenuEntry(
                EntryKind.PILL,
                Component.translatable("menu.sre.pill.original"),
                0, y, w2, pillH, idx++, false,
                () -> setScreenIgnoreMixins(new TitleScreen(false))));
        this.menuEntries.add(new MenuEntry(
                EntryKind.PILL,
                Component.translatable("menu.sre.pill.quit"),
                w2 + pillGap, y, lDockW - w2 - pillGap, pillH, idx++, true,
                () -> this.minecraft.stop()));
        y += pillH + 6;

        this.dockContentHeight = y;
        int viewportH = menuViewportBottom - menuViewportTop;
        this.menuMaxScroll = Math.max(0, this.dockContentHeight - viewportH);
        this.menuScrollOffset = Mth.clamp(this.menuScrollOffset, 0, this.menuMaxScroll);
        this.menuScrollTarget = Mth.clamp(this.menuScrollTarget, 0, this.menuMaxScroll);
    }

    // ─────────────────────────────────────────────────────────────────
    // Tick
    // ─────────────────────────────────────────────────────────────────

    @Override
    public void tick() {
        if (this.trainingEntry != null) {
            this.trainingEntry.text = TrainingClient.buttonLabel();
            this.trainingEntry.enabled = !TrainingWorldLauncher.isBusy();
        }
        if (realmsNotificationsEnabled()) {
            this.realmsNotificationsScreen.tick();
        }

        if (!SREClientConfig.instance().disableTitleScreenSound
                && !SREClientConfig.instance().disableTitleScreenVideoBackground) {
            SoundManager soundManager = Minecraft.getInstance().getSoundManager();
            if (!waitingForContinue.get() && !soundManager.isActive(ambient_sound)) {
                soundManager.play(ambient_sound);
            }
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    // ─────────────────────────────────────────────────────────────────
    // 渲染主循环
    // ─────────────────────────────────────────────────────────────────

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        long nowNanos = System.nanoTime();
        float dt = (this.lastFrameNanos == 0L)
                ? 0.016F
                : Mth.clamp((nowNanos - this.lastFrameNanos) / 1_000_000_000.0F, 0.001F, 0.05F);
        this.lastFrameNanos = nowNanos;
        this.sceneTime += dt;

        // 平滑鼠标视差阻尼
        float targetPx = this.width > 0 ? Mth.clamp((mouseX / (float) this.width) * 2.0F - 1.0F, -1.0F, 1.0F) : 0.0F;
        float targetPy = this.height > 0 ? Mth.clamp((mouseY / (float) this.height) * 2.0F - 1.0F, -1.0F, 1.0F) : 0.0F;
        float damp = 1.0F - (float) Math.exp(-dt * 6.8F);
        this.parallaxX += (targetPx - this.parallaxX) * damp;
        this.parallaxY += (targetPy - this.parallaxY) * damp;

        // 推进开场 & 菜单入场 & 日志平滑动画
        long elapsed = Util.getMillis() - this.screenOpenTime;
        this.continueAlpha = Mth.clamp(elapsed / 850.0F, 0.0F, 1.0F);
        this.openingCurtain = Mth.clamp(elapsed / 1300.0F, 0.0F, 1.0F);
        boolean waiting = waitingForContinue.get();
        if (!waiting) {
            this.introProgress = Math.min(1.0F, this.introProgress + dt * 0.20F);
            this.menuAnimTime += dt;
            this.warpAmount = Mth.sin(Mth.clamp((this.introProgress - 0.18F) / 0.70F, 0.0F, 1.0F) * (float) Math.PI);
            if (this.celebrationTime >= 0.0F) {
                this.celebrationTime += dt;
                tickCelebrationSounds();
            }
        } else {
            this.introProgress = 0.0F;
            this.warpAmount = 0.0F;
        }
        if (this.transitionFlash > 0.0F) {
            this.transitionFlash = Math.max(0.0F, this.transitionFlash - dt * 0.65F);
        }

        float expandTarget = this.changelogExpanded ? 1.0F : 0.0F;
        float uiDamp = 1.0F - (float) Math.exp(-dt * 11.0F);
        this.changelogExpandAnim += (expandTarget - this.changelogExpandAnim) * uiDamp;
        this.changelogScrollOffset += (this.changelogScrollTarget - this.changelogScrollOffset) * uiDamp;
        this.menuScrollOffset += (this.menuScrollTarget - this.menuScrollOffset) * uiDamp;

        // 1. 背景 3D 世界 + Shader 合成（兜底退回全景/帧动画）
        renderBackgroundScene(g, delta, waiting);

        // 2. 前景星尘 + 电影宽银幕遮幅条（批处理一次提交）
        g.drawManaged(() -> {
            renderForegroundGoldDust(g, waiting ? 0.45F : 0.90F);
            renderLetterboxBars(g, waiting);
        });

        // 3. UI 叠层
        if (waiting) {
            g.drawManaged(() -> renderContinuePrompt(g));
        } else {
            renderMainMenu(g, mouseX, mouseY, dt);
            g.drawManaged(() -> renderAnniversaryCelebrationBanner(g));
        }

        // 4. 底部版本与版权声明
        g.drawManaged(() -> renderFooter(g, waiting));

        if (realmsNotificationsEnabled() && !waiting && this.introProgress >= 0.95F) {
            RenderSystem.enableDepthTest();
            this.realmsNotificationsScreen.render(g, mouseX, mouseY, delta);
        }
    }

    private void renderBackgroundScene(GuiGraphics g, float delta, boolean waiting) {
        boolean rendered3d = AnniversaryTitleSceneRenderer.render(
                g, this.width, this.height, this.sceneTime,
                this.introProgress, this.transitionFlash, this.warpAmount,
                this.parallaxX, this.parallaxY, waiting, this.celebrationTime);
        if (rendered3d) {
            return;
        }
        if (FALLBACK_LOGGED.compareAndSet(false, true)) {
            LOGGER.warn("[SRE] 标题页 3D 场景没有出图，改用兜底背景（gui={}x{}, anniversaryShadersReady={}）",
                    this.width, this.height, AnniversaryTitleSceneRenderer.isReady());
        }
        // Fallback: 仅当 3D 与着色器不可用时才懒加载视频帧或退回全景图
        if (!waiting && !SREClientConfig.instance().disableTitleScreenVideoBackground) {
            if (!this.frameAnimRenderer.hasFrames()) {
                this.frameAnimRenderer.loadFrames();
            }
            if (this.frameAnimRenderer.hasFrames()) {
                this.frameAnimRenderer.render(g, this.width, this.height, delta, 1.0F);
                g.fillGradient(0, 0, this.width, this.height, 0x66060812, 0xAA0A0B14);
                return;
            }
        }
        // 全景图贴图不在仓库里，缺图时再叠加半透明遮罩就是纯黑屏：直接画不透明渐变兜底
        if (!hasPanoramaTexture()) {
            g.fillGradient(0, 0, this.width, this.height, 0xFF0A1020, 0xFF1A1614);
            return;
        }
        PANORAMA.render(g, this.width, this.height, 1.0F, delta);
        g.fillGradient(0, 0, this.width, this.height, 0x66060812, 0xAA0A0B14);
    }

    /** 全景图立方体贴图的 6 张贴图（panorama_0.png ~ panorama_5.png）是否存在。 */
    private static boolean hasPanoramaTexture() {
        return Minecraft.getInstance().getResourceManager()
                .getResource(SRE.id("textures/gui/title/background/panorama_0.png")).isPresent();
    }

    private void renderLetterboxBars(GuiGraphics g, boolean waiting) {
        float openFactor = waiting ? 1.0F : (1.0F - easeOutCubic(Mth.clamp(this.introProgress * 1.15F, 0.0F, 1.0F)));
        if (openFactor <= 0.01F) {
            return;
        }
        int barH = Math.round(this.height * 0.045F * openFactor);
        if (barH <= 1) {
            return;
        }
        g.fill(0, 0, this.width, barH, 0xE605060A);
        g.fill(0, this.height - barH, this.width, this.height, 0xE605060A);
        int goldLine = withAlpha(0x8C6B2C, 0.72F * openFactor);
        g.fill(0, barH - 1, this.width, barH, goldLine);
        g.fill(0, this.height - barH, this.width, this.height - barH + 1, goldLine);
    }

    private void renderForegroundGoldDust(GuiGraphics g, float intensity) {
        float surge = this.warpAmount * 1.6F;
        for (int i = 0; i < DUST_COUNT; i++) {
            boolean near = (i % 3 == 0);
            float depthScale = near ? 1.45F : 0.78F;
            float pxOff = -this.parallaxX * (11.0F * depthScale);
            float pyOff = -this.parallaxY * (7.5F * depthScale);

            float xNorm = (this.dustPhase[i] + this.sceneTime * (this.dustSpeed[i] * depthScale * (1.0F + surge))) % 1.0F;
            int x = Math.round(xNorm * (this.width + 24) - 12 + pxOff);
            int y = Math.round(this.dustYNorm[i] * this.height + Mth.sin(this.sceneTime * 1.1F + i * 1.7F) * 14.0F + pyOff);
            float twinkle = 0.35F + 0.65F * Mth.sin(this.sceneTime * (1.8F + (i % 4) * 0.4F) + i * 2.1F);
            int baseAlpha = Mth.clamp((int) (twinkle * (near ? 128.0F : 84.0F) * intensity), 0, 255);
            int col = (i % 4 == 0) ? 0x9EE8FF : 0xFFF0C2;

            if (near) {
                int coreCol = (baseAlpha << 24) | col;
                int armCol = ((baseAlpha * 2 / 5) << 24) | col;
                g.fill(x, y, x + 1, y + 1, coreCol);
                g.fill(x - 1, y, x, y + 1, armCol);
                g.fill(x + 1, y, x + 2, y + 1, armCol);
                g.fill(x, y - 1, x + 1, y, armCol);
                g.fill(x, y + 1, x + 1, y + 2, armCol);
            } else {
                int sz = (i % 5 == 0) ? 2 : 1;
                g.fill(x, y, x + sz, y + sz, (baseAlpha << 24) | col);
            }
        }
    }

    // ─────────────────────────────────────────────────────────────────
    // 一周年序幕画面（Waiting For Continue）
    // ─────────────────────────────────────────────────────────────────

    private void renderContinuePrompt(GuiGraphics g) {
        float alpha = easeOutCubic(this.continueAlpha);
        float curtain = easeOutCubic(this.openingCurtain);
        int cx = (int) (this.width / 2.0F - this.parallaxX * 5.0F);
        int cy = (int) (this.height * 0.48F - this.parallaxY * 3.5F);

        // 精致像素风黄铜徽记
        drawRotatingStarEmblem(g, cx, cy - 52, 13, this.sceneTime, alpha);

        // 一周年徽章 + 四角像素微刻线
        String badge = this.cachedBadgeText;
        int badgeW = this.font.width(badge) + 20;
        int bx = cx - badgeW / 2;
        int by = cy - 30;
        UiSurface.roundRect(g, bx, by, bx + badgeW, by + 16, UiSurface.RADIUS_CHIP,
                withAlpha(0x161310, 0.84F * alpha));
        UiSurface.roundBorder(g, bx, by, bx + badgeW, by + 16, UiSurface.RADIUS_CHIP, 1,
                withAlpha(0xC9983A, 0.88F * alpha));
        int tickCol = withAlpha(0xFFE59E, 0.85F * alpha);
        g.fill(bx - 3, by, bx - 1, by + 1, tickCol);
        g.fill(bx - 3, by + 15, bx - 1, by + 16, tickCol);
        g.fill(bx + badgeW + 1, by, bx + badgeW + 3, by + 1, tickCol);
        g.fill(bx + badgeW + 1, by + 15, bx + badgeW + 3, by + 16, tickCol);
        g.drawString(this.font, badge, cx - this.font.width(badge) / 2, by + 4,
                withAlpha(0xFFE4A0, alpha), false);

        // 居中放大主标题
        String brand = "STARRAIL EXPRESS";
        float titleScale = (this.width >= 560 ? 2.0F : 1.5F) * (0.96F + 0.04F * curtain);
        g.pose().pushPose();
        g.pose().translate(cx, cy - 4, 0.0F);
        g.pose().scale(titleScale, titleScale, 1.0F);
        int bw = this.font.width(brand);
        g.drawString(this.font, brand, -bw / 2 + 1, 1, withAlpha(0x3A2408, 0.72F * alpha), false);
        g.drawString(this.font, brand, -bw / 2, 0, withAlpha(0xFFF3D4, alpha), false);
        g.pose().popPose();

        // 两侧翼线 + 中心像素菱形
        int wingW = Math.round(Math.min(130, this.width / 4) * curtain);
        int lineY = cy + 20;
        g.fillGradient(cx - wingW, lineY, cx - 7, lineY + 1, 0x00C9983A, withAlpha(0xC9983A, 0.85F * alpha));
        g.fillGradient(cx + 7, lineY, cx + wingW, lineY + 1, withAlpha(0xC9983A, 0.85F * alpha), 0x00C9983A);
        drawDiamond(g, cx, lineY, 2, withAlpha(0xFFE59E, alpha));

        // 呼吸提示文案
        float pulse = 0.60F + 0.40F * Mth.sin(this.sceneTime * 2.8F);
        String title = this.cachedContinueTitle;
        String sub = this.cachedContinueSub;
        g.drawString(this.font, title, cx - this.font.width(title) / 2, cy + 36,
                withAlpha(0xF8E8C2, alpha * pulse), true);
        g.drawString(this.font, sub, cx - this.font.width(sub) / 2, cy + 50,
                withAlpha(0xB8A482, alpha * 0.72F), false);
    }

    // ─────────────────────────────────────────────────────────────────
    // 主菜单布局渲染
    // ─────────────────────────────────────────────────────────────────

    private void renderMainMenu(GuiGraphics g, int mouseX, int mouseY, float dt) {
        int headerPxX = Math.round(-this.parallaxX * 4.5F);
        int headerPxY = Math.round(-this.parallaxY * 3.0F);
        int dockPxX = Math.round(-this.parallaxX * 7.5F);
        int dockPxY = Math.round(-this.parallaxY * 4.5F);

        g.drawManaged(() -> renderBrandHeader(g, lDockX + headerPxX, lDockY + headerPxY, mouseX, mouseY));

        int dockX = lDockX + dockPxX;
        int vpTop = menuViewportTop + dockPxY;
        int vpBottom = menuViewportBottom + dockPxY;

        // 当窗口足够高时无需裁剪；超矮窗口自动启用裁剪与滚动条
        boolean needsScroll = this.menuMaxScroll > 0;
        if (needsScroll) {
            g.enableScissor(dockX - 8, vpTop - 2, dockX + lDockW + 10, vpBottom + 2);
        }
        MenuEntry[] currentHovered = new MenuEntry[1];
        try {
            g.drawManaged(() -> {
                for (MenuEntry entry : this.menuEntries) {
                    renderMenuEntry(g, entry, dockX, vpTop, vpBottom, mouseX, mouseY, dt, needsScroll);
                    if (entry.enabled && entry.renderWidth > 0 && entry.renderHeight > 0
                            && (!needsScroll || (mouseY >= vpTop && mouseY <= vpBotSafe(vpBottom)))
                            && mouseX >= entry.renderX && mouseX <= entry.renderX + entry.renderWidth
                            && mouseY >= entry.renderY && mouseY <= entry.renderY + entry.renderHeight) {
                        currentHovered[0] = entry;
                    }
                }
            });
        } finally {
            if (needsScroll) {
                g.disableScissor();
            }
        }
        if (currentHovered[0] != null && currentHovered[0] != this.lastHoveredEntry) {
            long nowMs = Util.getMillis();
            if (nowMs - this.lastHoverSoundMs >= 55L) {
                this.lastHoverSoundMs = nowMs;
                playUiSound(SoundEvents.UI_BUTTON_CLICK.value(), 1.52F, 0.12F);
            }
        }
        this.lastHoveredEntry = currentHovered[0];

        if (needsScroll) {
            g.drawManaged(() -> renderMenuScrollbar(g, dockX, vpTop, vpBottom));
        }

        if (this.showChangelog) {
            int clPxX = Math.round(-this.parallaxX * 6.0F);
            int clPxY = Math.round(-this.parallaxY * 4.0F);
            renderChangelog(g, cPanelX + clPxX, cPanelY + clPxY, mouseX, mouseY);
        }
    }

    private static int vpBotSafe(int vpBottom) {
        return vpBottom;
    }

    private void renderBrandHeader(GuiGraphics g, int x, int y, int mouseX, int mouseY) {
        float enter = easeOutCubic(Mth.clamp((this.menuAnimTime - 0.50F) / 0.65F, 0.0F, 1.0F));
        int slideY = Math.round((1.0F - enter) * -10.0F);
        int hy = y + slideY;

        // 1st Anniversary 动态流光徽章（可点击重放一周年庆典动画与烟花）
        String badge = this.cachedBadgeText;
        int badgeW = Math.min(lDockW, this.font.width(badge) + 14);
        int badgeH = 14;
        this.badgeRenderX = x;
        this.badgeRenderY = hy;
        this.badgeRenderW = badgeW;
        this.badgeRenderH = badgeH;
        boolean badgeHover = enter > 0.85F
                && mouseX >= x && mouseX <= x + badgeW
                && mouseY >= hy && mouseY <= hy + badgeH;

        UiSurface.roundRect(g, x, hy, x + badgeW, hy + badgeH, UiSurface.RADIUS_CHIP,
                withAlpha(badgeHover ? 0x292014 : 0x1C160E, 0.88F * enter));
        UiSurface.roundBorder(g, x, hy, x + badgeW, hy + badgeH, UiSurface.RADIUS_CHIP, 1,
                withAlpha(badgeHover ? 0xFFE38E : 0xD9A441, (badgeHover ? 1.0F : 0.85F) * enter));

        // 徽章扫光效果
        float sweepPhase = (this.sceneTime * 0.42F) % 2.4F;
        if (sweepPhase < 1.0F) {
            int sx = x + 2 + (int) (sweepPhase * Math.max(4, badgeW - 22));
            g.fillGradient(sx, hy + 1, Math.min(x + badgeW - 2, sx + 18), hy + 13,
                    withAlpha(0xFFE8A6, 0.0F), withAlpha(0xFFE8A6, 0.22F * enter));
        }
        g.drawString(this.font, badge, x + 7, hy + 3, withAlpha(badgeHover ? 0xFFF3C4 : 0xFFE39A, enter), false);

        // 大号主标题 STARRAIL EXPRESS
        float titleScale = this.lDockW >= 210 ? 1.40F : 1.20F;
        g.pose().pushPose();
        g.pose().translate(x, hy + 19, 0.0F);
        g.pose().scale(titleScale, titleScale, 1.0F);
        g.drawString(this.font, "STARRAIL EXPRESS", 1, 1, withAlpha(0x281906, 0.70F * enter), false);
        g.drawString(this.font, "STARRAIL EXPRESS", 0, 0, withAlpha(0xFFF4DA, enter), false);
        g.pose().popPose();

        // 黄铜分隔线 + 菱形端饰 + 副标题
        int lineY = hy + 36;
        int lineW = Math.min(lDockW - 10, (int) (lDockW * enter));
        if (lineW > 12) {
            drawDiamond(g, x + 3, lineY, 2, withAlpha(0xE8BD5A, enter));
            g.fillGradient(x + 8, lineY, x + lineW, lineY + 1,
                    withAlpha(0xD9A441, 0.85F * enter), withAlpha(0xD9A441, 0.08F));
        }

        String sub = this.cachedSubText;
        g.drawString(this.font, sub, x, hy + 41, withAlpha(0xB8A684, 0.92F * enter), false);
    }

    private void renderMenuEntry(GuiGraphics g, MenuEntry entry, int dockX, int vpTop, int vpBottom,
            int mouseX, int mouseY, float dt, boolean clipped) {
        float delay = 0.72F + entry.index * 0.055F;
        float appear = easeOutCubic(Mth.clamp((this.menuAnimTime - delay) / 0.45F, 0.0F, 1.0F));
        if (appear <= 0.01F) {
            entry.renderWidth = 0;
            entry.renderHeight = 0;
            return;
        }

        int drawX = dockX + entry.relX - Math.round((1.0F - appear) * 18.0F);
        int drawY = vpTop + entry.relY - Math.round(this.menuScrollOffset);
        int w = entry.width;
        int h = entry.height;

        boolean inViewport = !clipped || (drawY + h >= vpTop && drawY <= vpBottom);
        boolean hovered = entry.enabled && inViewport
                && mouseX >= drawX && mouseX <= drawX + w
                && mouseY >= drawY && mouseY <= drawY + h;

        float hoverDamp = 1.0F - (float) Math.exp(-dt * 15.0F);
        entry.hoverAnim += ((hovered ? 1.0F : 0.0F) - entry.hoverAnim) * hoverDamp;
        float hov = entry.hoverAnim;

        // 实时记录命中区
        entry.renderX = drawX;
        entry.renderY = drawY;
        entry.renderWidth = w;
        entry.renderHeight = h;

        switch (entry.kind) {
            case HERO -> renderHeroCard(g, entry, drawX, drawY, w, h, appear, hov);
            case SECONDARY -> renderSecondaryCard(g, entry, drawX, drawY, w, h, appear, hov);
            case NAV -> renderNavRow(g, entry, drawX, drawY, w, h, appear, hov);
            case PILL -> renderPillButton(g, entry, drawX, drawY, w, h, appear, hov);
        }
    }

    private void renderHeroCard(GuiGraphics g, MenuEntry entry, int x, int y, int w, int h,
            float appear, float hov) {
        int bg = lerpColorWithAlpha(hov, 0xC814110E, 0xE6261D12, appear);
        int border = lerpColorWithAlpha(hov, 0xB89A7432, 0xFFF0C662, appear);
        UiSurface.roundRect(g, x, y, x + w, y + h, UiSurface.RADIUS_CARD, bg);
        UiSurface.roundBorder(g, x, y, x + w, y + h, UiSurface.RADIUS_CARD, 1, border);

        // 左侧金色竖条（hover 时高亮扩张）
        int barH = (int) Mth.lerp(hov, h - 12, h - 6);
        int barY = y + (h - barH) / 2;
        g.fill(x + 2, barY, x + 4 + (int) hov, barY + barH,
                withAlpha(lerpRgb(hov, 0xD9A441, 0xFFE58F), appear));

        // 悬停顶部暖金高光细线 + 斜向流光扫过
        if (hov > 0.03F) {
            int hlW = Math.max(0, (int) ((w - 16) * hov));
            if (hlW > 0) {
                g.fill(x + 8, y + 1, x + 8 + hlW, y + 2, withAlpha(0xFFE9A8, 0.78F * hov * appear));
            }
            float cycle = (this.sceneTime * 1.15F) % 1.8F;
            int sweepX = x + (int) ((cycle - 0.3F) * w);
            int sx0 = Mth.clamp(sweepX, x + 2, x + w - 2);
            int sx1 = Mth.clamp(sweepX + 26, x + 2, x + w - 2);
            if (sx1 > sx0) {
                g.fillGradient(sx0, y + 2, sx1, y + h - 2,
                        withAlpha(0xFFE7A2, 0.0F), withAlpha(0xFFE7A2, 0.16F * hov * appear));
            }
        }

        // 角标微刻线
        int tickCol = withAlpha(0xFFE29A, (0.45F + 0.55F * hov) * appear);
        g.fill(x + w - 7, y + 3, x + w - 3, y + 4, tickCol);
        g.fill(x + w - 4, y + 3, x + w - 3, y + 7, tickCol);

        int textX = x + 12 + Math.round(hov * 4.0F);
        int textY = y + (h - 8) / 2;
        int textColor = withAlpha(lerpRgb(hov, 0xF5E6C4, 0xFFF9EA), appear);
        g.drawString(this.font, entry.text, textX, textY, textColor, true);

        // 右侧前进箭头（hover 时向右微移）
        String arrow = "▶";
        int arrowX = x + w - 16 + Math.round(hov * 3.0F);
        g.drawString(this.font, arrow, arrowX, textY,
                withAlpha(lerpRgb(hov, 0xC99E44, 0xFFE58F), appear), false);
    }

    private void renderSecondaryCard(GuiGraphics g, MenuEntry entry, int x, int y, int w, int h,
            float appear, float hov) {
        int bg = !entry.enabled
                ? withAlpha(0x141210, 0.60F * appear)
                : lerpColorWithAlpha(hov, 0xBA151210, 0xDC241C13, appear);
        int border = !entry.enabled
                ? withAlpha(0x3D3122, 0.65F * appear)
                : lerpColorWithAlpha(hov, 0x906D532A, 0xFFE2B454, appear);
        UiSurface.roundRect(g, x, y, x + w, y + h, UiSurface.RADIUS_ROW, bg);
        UiSurface.roundBorder(g, x, y, x + w, y + h, UiSurface.RADIUS_ROW, 1, border);

        if (hov > 0.03F && entry.enabled) {
            g.fill(x + 6, y + h - 2, x + 6 + (int) ((w - 12) * hov), y + h - 1,
                    withAlpha(0xFFE090, 0.85F * appear));
            int tickCol = withAlpha(0xFFE59E, 0.85F * hov * appear);
            g.fill(x + w - 6, y + 2, x + w - 3, y + 3, tickCol);
            g.fill(x + w - 4, y + 2, x + w - 3, y + 5, tickCol);
        }

        int textW = this.font.width(entry.text);
        int textX = x + Math.max(6, (w - textW) / 2);
        int textY = y + (h - 8) / 2;
        int textCol = !entry.enabled
                ? withAlpha(0x887B65, appear)
                : withAlpha(lerpRgb(hov, 0xE6D3AA, 0xFFF6DE), appear);
        g.drawString(this.font, entry.text, textX, textY, textCol, true);
    }

    private void renderNavRow(GuiGraphics g, MenuEntry entry, int x, int y, int w, int h,
            float appear, float hov) {
        int bg = !entry.enabled
                ? withAlpha(0x12100E, 0.50F * appear)
                : lerpColorWithAlpha(hov, 0x9813110F, 0xCC211A12, appear);
        int border = !entry.enabled
                ? withAlpha(0x33291E, 0.45F * appear)
                : lerpColorWithAlpha(hov, 0x70564226, 0xE8D9A441, appear);
        UiSurface.roundRect(g, x, y, x + w, y + h, UiSurface.RADIUS_ROW, bg);
        UiSurface.roundBorder(g, x, y, x + w, y + h, UiSurface.RADIUS_ROW, 1, border);

        // 左到右金色高亮扫条
        if (hov > 0.02F && entry.enabled) {
            int wipeW = Math.max(0, (int) ((w - 4) * hov));
            g.fillGradient(x + 2, y + 1, x + 2 + wipeW, y + h - 1,
                    withAlpha(0xD9A441, 0.18F * appear), withAlpha(0xD9A441, 0.02F * appear));
        }

        // 指示小菱形
        int diaCol = !entry.enabled
                ? withAlpha(0x665B4A, appear)
                : withAlpha(lerpRgb(hov, 0x9F7E3D, 0xFFE39A), appear);
        drawDiamond(g, x + 9, y + h / 2, hov > 0.35F ? 2 : 1, diaCol);

        int textX = x + 17 + Math.round(hov * 5.0F);
        int textY = y + (h - 8) / 2;
        int textCol = !entry.enabled
                ? withAlpha(0x7C705C, appear)
                : withAlpha(lerpRgb(hov, 0xDFCCA4, 0xFFF7E2), appear);
        g.drawString(this.font, entry.text, textX, textY, textCol, false);
    }

    private void renderPillButton(GuiGraphics g, MenuEntry entry, int x, int y, int w, int h,
            float appear, float hov) {
        int bgIdle = entry.danger ? 0x991B1010 : 0x99141210;
        int bgHov = entry.danger ? 0xCC331515 : 0xCC241C12;
        int bdIdle = entry.danger ? 0x806D3232 : 0x785B4527;
        int bdHov = entry.danger ? 0xFFE06666 : 0xFFE3B756;

        int bg = lerpColorWithAlpha(hov, bgIdle, bgHov, appear);
        int border = lerpColorWithAlpha(hov, bdIdle, bdHov, appear);
        UiSurface.roundRect(g, x, y, x + w, y + h, UiSurface.RADIUS_CHIP, bg);
        UiSurface.roundBorder(g, x, y, x + w, y + h, UiSurface.RADIUS_CHIP, 1, border);

        int textIdle = entry.danger ? 0xD8A8A8 : 0xCBB997;
        int textHov = entry.danger ? 0xFFD4D4 : 0xFFF4D4;
        int textW = this.font.width(entry.text);
        int textX = x + Math.max(4, (w - textW) / 2);
        int textY = y + (h - 8) / 2;
        g.drawString(this.font, entry.text, textX, textY,
                withAlpha(lerpRgb(hov, textIdle, textHov), appear), false);
    }

    private void renderMenuScrollbar(GuiGraphics g, int dockX, int vpTop, int vpBottom) {
        int viewportH = vpBottom - vpTop;
        int sbX = dockX + lDockW + 3;
        int sbTop = vpTop + 2;
        int sbBot = vpBottom - 2;
        int sbTrackH = Math.max(12, sbBot - sbTop);
        int thumbH = Math.max(16, (int) (sbTrackH * (viewportH / (float) Math.max(1, this.dockContentHeight))));
        float prog = this.menuMaxScroll > 0 ? this.menuScrollOffset / this.menuMaxScroll : 0.0F;
        int thumbY = sbTop + (int) (prog * (sbTrackH - thumbH));

        g.fill(sbX, sbTop, sbX + MENU_SB_W, sbBot, 0x30FFE8C0);
        int alpha = this.menuDragging ? 0xCC : 0x88;
        g.fill(sbX, thumbY, sbX + MENU_SB_W, thumbY + thumbH, (alpha << 24) | 0xD9A441);
    }

    // ─────────────────────────────────────────────────────────────────
    // 右侧悬浮玻璃日志卡片
    // ─────────────────────────────────────────────────────────────────

    private void renderChangelog(GuiGraphics g, int x, int y, int mouseX, int mouseY) {
        float enter = easeOutCubic(Mth.clamp((this.menuAnimTime - 0.85F) / 0.60F, 0.0F, 1.0F));
        if (enter <= 0.01F) {
            return;
        }
        int slideX = Math.round((1.0F - enter) * 18.0F);
        int cx = x + slideX;
        int cy = y;

        this.renderedChangelogX = cx;
        this.renderedChangelogY = cy;

        int maxBodyH = Math.max(40, cPanelMaxH - CHANGELOG_HEADER_H - 4);
        int currentBodyH = (int) (maxBodyH * this.changelogExpandAnim);
        this.renderedChangelogBodyH = currentBodyH;

        boolean headerHover = mouseX >= cx && mouseX <= cx + cPanelW
                && mouseY >= cy && mouseY <= cy + CHANGELOG_HEADER_H;

        int bodyY = cy + CHANGELOG_HEADER_H + 3;
        g.drawManaged(() -> {
            // 标题栏
            int hdrBg = withAlpha(headerHover ? 0x221B13 : 0x161310, 0.84F * enter);
            int hdrBorder = withAlpha(headerHover ? 0xE8BC58 : 0x8B692A, 0.85F * enter);
            UiSurface.roundRect(g, cx, cy, cx + cPanelW, cy + CHANGELOG_HEADER_H, UiSurface.RADIUS_CARD, hdrBg);
            UiSurface.roundBorder(g, cx, cy, cx + cPanelW, cy + CHANGELOG_HEADER_H, UiSurface.RADIUS_CARD, 1, hdrBorder);
            // 顶部黄铜细线
            g.fillGradient(cx + 8, cy + 1, cx + cPanelW - 8, cy + 2,
                    withAlpha(0xFFE296, 0.65F * enter), withAlpha(0xD9A441, 0.12F * enter));

            String chevron = this.changelogExpanded ? "▾" : "▸";
            g.drawString(this.font, this.cachedChangelogTitle, cx + 10, cy + 8, withAlpha(0xF5E8C8, enter), false);
            g.drawString(this.font, chevron, cx + cPanelW - 14, cy + 8, withAlpha(0xE2B657, enter), false);

            if (currentBodyH > 4) {
                // 内容区玻璃卡片背景
                UiSurface.roundRect(g, cx, bodyY, cx + cPanelW, bodyY + currentBodyH, UiSurface.RADIUS_CARD,
                        withAlpha(0x13110F, 0.78F * enter));
                UiSurface.roundBorder(g, cx, bodyY, cx + cPanelW, bodyY + currentBodyH, UiSurface.RADIUS_CARD, 1,
                        withAlpha(0x5E4725, 0.82F * enter));
            }
        });

        if (currentBodyH <= 4) {
            return;
        }

        int totalContentH = this.changelogTotalContentH;
        int visibleH = Math.max(8, currentBodyH - 14);
        this.changelogMaxScroll = Math.max(0, totalContentH - visibleH);
        this.changelogScrollTarget = Mth.clamp(this.changelogScrollTarget, 0, this.changelogMaxScroll);
        this.changelogScrollOffset = Mth.clamp(this.changelogScrollOffset, 0, this.changelogMaxScroll);

        g.enableScissor(cx + 2, bodyY + 2, cx + cPanelW - 2, bodyY + currentBodyH - 2);
        try {
            g.drawManaged(() -> {
                int baseTextY = bodyY + 7;
                int currentY = baseTextY - Math.round(this.changelogScrollOffset);
                int clipBottom = bodyY + currentBodyH;

                for (ChangelogEntry entry : this.parsedChangelogLines) {
                    if (currentY + entry.totalHeight >= baseTextY - 60 && currentY <= clipBottom + 60) {
                        int col = withAlpha(entry.color, enter);
                        int offsetY = 0;
                        for (FormattedCharSequence line : entry.wrappedLines) {
                            g.drawString(this.font, line,
                                    cx + entry.x, currentY + offsetY,
                                    col, entry.shadow);
                            offsetY += entry.lineHeight;
                        }
                    }
                    currentY += entry.totalHeight;
                }
            });
        } finally {
            g.disableScissor();
        }

        if (this.changelogMaxScroll > 0) {
            g.drawManaged(() -> {
                int sbW = 3;
                int sbX = cx + cPanelW - sbW - 4;
                int sbTop = bodyY + 6;
                int sbBot = bodyY + currentBodyH - 6;
                int sbTrackH = Math.max(12, sbBot - sbTop);
                int thumbH = Math.max(18, (int) (sbTrackH * (visibleH / (float) Math.max(1, totalContentH))));
                float prog = this.changelogScrollOffset / this.changelogMaxScroll;
                int thumbY = sbTop + (int) (prog * (sbTrackH - thumbH));

                g.fill(sbX, sbTop, sbX + sbW, sbBot, withAlpha(0xFFE8C0, 0.16F * enter));
                int thumbA = this.changelogDragging ? 0xE0 : 0x99;
                g.fill(sbX, thumbY, sbX + sbW, thumbY + thumbH, (thumbA << 24) | 0xD9A441);
            });
        }
    }

    private void renderFooter(GuiGraphics g, boolean waiting) {
        float a = waiting ? 0.55F : 0.85F;
        g.drawString(this.font, this.cachedCopyrightText, 10, this.height - 22,
                withAlpha(0x8D7B5E, a), false);
        g.drawString(this.font, this.cachedVersionText, 10, this.height - 12,
                withAlpha(0xBBA885, a), false);
    }

    // ─────────────────────────────────────────────────────────────────
    // 日志解析
    // ─────────────────────────────────────────────────────────────────

    private List<ChangelogEntry> parseChangelogLines(List<String> rawLines) {
        List<ChangelogEntry> entries = new ArrayList<>();
        int baseX = 10;
        int maxW = Math.max(70, cTextMaxW - baseX);

        for (String line : rawLines) {
            if (line.isEmpty()) {
                entries.add(new ChangelogEntry(List.of(), baseX, 7, 7, 0xC8B898, false));
                continue;
            }
            if (line.startsWith("###")) {
                Component cmp = Component.literal(line.substring(3).trim()).withStyle(s -> s.withBold(true));
                List<FormattedCharSequence> wrapped = this.font.split(cmp, maxW);
                entries.add(new ChangelogEntry(wrapped, baseX, 13, wrapped.size() * 13, 0xE8D8B0, false));
            } else if (line.startsWith("##")) {
                Component cmp = Component.literal(line.substring(2).trim()).withStyle(s -> s.withBold(true));
                List<FormattedCharSequence> wrapped = this.font.split(cmp, maxW);
                entries.add(new ChangelogEntry(wrapped, baseX, 13, wrapped.size() * 13, 0xF5E8C8, false));
            } else if (line.startsWith("#")) {
                Component cmp = Component.literal(line.substring(1).trim()).withStyle(s -> s.withBold(true));
                List<FormattedCharSequence> wrapped = this.font.split(cmp, maxW);
                entries.add(new ChangelogEntry(wrapped, baseX, 15, wrapped.size() * 15, 0xFFF4DC, false));
            } else {
                Component cmp = Component.literal(line);
                List<FormattedCharSequence> wrapped = this.font.split(cmp, maxW);
                entries.add(new ChangelogEntry(wrapped, baseX, 11, wrapped.size() * 11, 0xC8B898, false));
            }
        }
        return entries;
    }

    // ─────────────────────────────────────────────────────────────────
    // 鼠标 & 键盘事件
    // ─────────────────────────────────────────────────────────────────

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (waitingForContinue.get()) {
            startTransition();
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char codePoint, int modifiers) {
        if (waitingForContinue.get()) {
            startTransition();
            return true;
        }
        return super.charTyped(codePoint, modifiers);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (waitingForContinue.get()) {
            return false;
        }

        int dockX = lDockX + Math.round(-this.parallaxX * 7.5F);
        int vpTop = menuViewportTop + Math.round(-this.parallaxY * 4.5F);
        int vpBot = menuViewportBottom + Math.round(-this.parallaxY * 4.5F);
        if (this.menuMaxScroll > 0
                && mouseX >= dockX && mouseX <= dockX + lDockW + 10
                && mouseY >= vpTop && mouseY <= vpBot) {
            this.menuScrollTarget = Mth.clamp(
                    (float) (this.menuScrollTarget - verticalAmount * 16.0), 0.0F, this.menuMaxScroll);
            return true;
        }

        if (this.showChangelog && this.changelogExpanded && this.changelogMaxScroll > 0) {
            int bodyY = this.renderedChangelogY + CHANGELOG_HEADER_H + 3;
            if (mouseX >= this.renderedChangelogX && mouseX <= this.renderedChangelogX + cPanelW
                    && mouseY >= bodyY && mouseY <= bodyY + this.renderedChangelogBodyH) {
                this.changelogScrollTarget = Mth.clamp(
                        (float) (this.changelogScrollTarget - verticalAmount * 20.0),
                        0.0F, this.changelogMaxScroll);
                return true;
            }
        }

        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (button != 0) {
            return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
        }

        if (this.menuDragging && this.menuMaxScroll > 0) {
            int vpTop = menuViewportTop + Math.round(-this.parallaxY * 4.5F);
            int vpBot = menuViewportBottom + Math.round(-this.parallaxY * 4.5F);
            int viewportH = vpBot - vpTop;
            int sbTrackH = Math.max(12, (vpBot - 2) - (vpTop + 2));
            int thumbH = Math.max(16, (int) (sbTrackH * (viewportH / (float) Math.max(1, this.dockContentHeight))));
            float denom = Math.max(1.0F, sbTrackH - thumbH);
            float delta = (float) (dragY * (this.menuMaxScroll / denom));
            this.menuScrollTarget = Mth.clamp(this.menuScrollTarget + delta, 0.0F, this.menuMaxScroll);
            this.menuScrollOffset = this.menuScrollTarget;
            return true;
        }

        if (this.changelogDragging && this.changelogMaxScroll > 0) {
            int currentBodyH = this.renderedChangelogBodyH;
            int visibleH = Math.max(8, currentBodyH - 14);
            int totalContentH = this.changelogTotalContentH;
            int sbTrackH = Math.max(12, currentBodyH - 12);
            int thumbH = Math.max(18, (int) (sbTrackH * (visibleH / (float) Math.max(1, totalContentH))));
            float denom = Math.max(1.0F, sbTrackH - thumbH);
            float delta = (float) (dragY * (this.changelogMaxScroll / denom));
            this.changelogScrollTarget = Mth.clamp(this.changelogScrollTarget + delta, 0.0F, this.changelogMaxScroll);
            this.changelogScrollOffset = this.changelogScrollTarget;
            return true;
        }

        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (waitingForContinue.get()) {
            startTransition();
            return true;
        }

        // ── 点击左上角一周年徽章重放庆典动画与烟花 ─────────────────
        if (button == 0 && this.badgeRenderW > 0
                && mouseX >= this.badgeRenderX && mouseX <= this.badgeRenderX + this.badgeRenderW
                && mouseY >= this.badgeRenderY && mouseY <= this.badgeRenderY + this.badgeRenderH) {
            triggerAnniversaryCelebration();
            playUiSound(SoundEvents.AMETHYST_BLOCK_CHIME, 1.25F, 0.48F);
            return true;
        }

        // ── 右侧日志面板 ─────────────────────────────────────────────
        if (this.showChangelog) {
            int cx = this.renderedChangelogX;
            int cy = this.renderedChangelogY;

            if (mouseX >= cx && mouseX <= cx + cPanelW
                    && mouseY >= cy && mouseY <= cy + CHANGELOG_HEADER_H) {
                this.changelogExpanded = !this.changelogExpanded;
                playUiSound(SoundEvents.BOOK_PAGE_TURN, 1.1F, 0.42F);
                return true;
            }

            if (this.changelogExpanded && button == 0 && this.changelogMaxScroll > 0) {
                int bodyY = cy + CHANGELOG_HEADER_H + 3;
                int currentBodyH = this.renderedChangelogBodyH;
                int sbX = cx + cPanelW - 10;
                int sbTop = bodyY + 6;
                int sbBot = bodyY + currentBodyH - 6;

                if (mouseX >= sbX && mouseX <= cx + cPanelW
                        && mouseY >= sbTop && mouseY <= sbBot) {
                    int visibleH = Math.max(8, currentBodyH - 14);
                    int totalContentH = this.changelogTotalContentH;
                    int sbTrackH = Math.max(12, sbBot - sbTop);
                    int thumbH = Math.max(18, (int) (sbTrackH * (visibleH / (float) Math.max(1, totalContentH))));
                    float newProg = ((float) mouseY - sbTop - thumbH / 2.0F) / Math.max(1.0F, sbTrackH - thumbH);
                    this.changelogScrollTarget = Mth.clamp(newProg * this.changelogMaxScroll, 0.0F, this.changelogMaxScroll);
                    this.changelogScrollOffset = this.changelogScrollTarget;
                    this.changelogDragging = true;
                    return true;
                }
            }
        }

        // ── 左侧菜单滚动条 ───────────────────────────────────────────
        if (button == 0 && this.menuMaxScroll > 0) {
            int dockX = lDockX + Math.round(-this.parallaxX * 7.5F);
            int vpTop = menuViewportTop + Math.round(-this.parallaxY * 4.5F);
            int vpBot = menuViewportBottom + Math.round(-this.parallaxY * 4.5F);
            int sbX = dockX + lDockW + 1;
            int sbTop = vpTop + 2;
            int sbBot = vpBot - 2;
            if (mouseX >= sbX && mouseX <= sbX + MENU_SB_W + 6 && mouseY >= sbTop && mouseY <= sbBot) {
                int viewportH = vpBot - vpTop;
                int sbTrackH = Math.max(12, sbBot - sbTop);
                int thumbH = Math.max(16, (int) (sbTrackH * (viewportH / (float) Math.max(1, this.dockContentHeight))));
                float newProg = ((float) mouseY - sbTop - thumbH / 2.0F) / Math.max(1.0F, sbTrackH - thumbH);
                this.menuScrollTarget = Mth.clamp(newProg * this.menuMaxScroll, 0.0F, this.menuMaxScroll);
                this.menuScrollOffset = this.menuScrollTarget;
                this.menuDragging = true;
                return true;
            }
        }

        // ── 菜单项点击 ───────────────────────────────────────────────
        int vpTop = menuViewportTop + Math.round(-this.parallaxY * 4.5F);
        int vpBot = menuViewportBottom + Math.round(-this.parallaxY * 4.5F);
        boolean clipped = this.menuMaxScroll > 0;
        for (MenuEntry entry : this.menuEntries) {
            if (!entry.enabled || entry.renderWidth <= 0 || entry.renderHeight <= 0) {
                continue;
            }
            if (clipped && (mouseY < vpTop || mouseY > vpBot)) {
                continue;
            }
            if (mouseX >= entry.renderX && mouseX <= entry.renderX + entry.renderWidth
                    && mouseY >= entry.renderY && mouseY <= entry.renderY + entry.renderHeight) {
                playUiSound(SoundEvents.UI_BUTTON_CLICK.value(),
                        entry.kind == EntryKind.HERO ? 1.15F : 1.0F, 0.60F);
                entry.onPress.run();
                return true;
            }
        }

        if (super.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        return realmsNotificationsEnabled()
                && this.realmsNotificationsScreen.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == 0) {
            this.menuDragging = false;
            this.changelogDragging = false;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    // ─────────────────────────────────────────────────────────────────
    // Screen 回调
    // ─────────────────────────────────────────────────────────────────

    @Override
    public void removed() {
        SoundManager soundManager = Minecraft.getInstance().getSoundManager();
        soundManager.stop(ambient_sound);
        if (this.realmsNotificationsScreen != null) {
            this.realmsNotificationsScreen.removed();
        }
    }

    @Override
    public void added() {
        super.added();
        if (this.realmsNotificationsScreen != null) {
            this.realmsNotificationsScreen.added();
        }
    }

    private boolean realmsNotificationsEnabled() {
        return this.realmsNotificationsScreen != null;
    }

    // ─────────────────────────────────────────────────────────────────
    // 过渡与绘制工具方法
    // ─────────────────────────────────────────────────────────────────

    private void startTransition() {
        waitingForContinue.set(false);
        this.introProgress = 0.0F;
        this.menuAnimTime = 0.0F;
        this.transitionFlash = 0.55F;
        triggerAnniversaryCelebration();

        playClick();
        playUiSound(SoundEvents.AMETHYST_BLOCK_CHIME, 1.15F, 0.50F);
        playUiSound(TMMSounds.UI_RISER, 1.0F, 0.34F);
        playUiSound(TMMSounds.AMBIENT_TRAIN_HORN, 1.0F, 0.24F);
        playAmbientSoundWithFadeIn();
    }

    private void triggerAnniversaryCelebration() {
        this.celebrationTime = 0.0F;
        this.celebrationSoundStage = -1;
    }

    private void tickCelebrationSounds() {
        if (this.celebrationTime < 0.0F) {
            return;
        }
        if (this.celebrationSoundStage == -1 && this.celebrationTime >= 0.25F) {
            this.celebrationSoundStage = 0;
            playUiSound(SoundEvents.GLASS_BREAK, 1.15F, 0.22F);
        }
        if (this.celebrationSoundStage == 0 && this.celebrationTime >= 0.75F) {
            this.celebrationSoundStage = 1;
            playUiSound(SoundEvents.DEEPSLATE_BREAK, 0.82F, 0.26F);
        }
        if (this.celebrationSoundStage == 1 && this.celebrationTime >= 1.25F) {
            this.celebrationSoundStage = 2;
            playUiSound(SoundEvents.GLASS_BREAK, 0.90F, 0.20F);
            playUiSound(SoundEvents.DEEPSLATE_BREAK, 0.72F, 0.28F);
        }
        if (this.celebrationSoundStage == 2 && this.celebrationTime >= 1.85F) {
            this.celebrationSoundStage = 3;
            playUiSound(SoundEvents.AMETHYST_BLOCK_CHIME, 1.12F, 0.42F);
            playUiSound(TMMSounds.UI_PIANO_WIN, 1.0F, 0.36F);
        }
        if (this.celebrationSoundStage == 3 && this.celebrationTime >= 2.45F) {
            this.celebrationSoundStage = 4;
            playUiSound(SoundEvents.NOTE_BLOCK_CHIME.value(), 1.22F, 0.30F);
            playUiSound(SoundEvents.AMETHYST_BLOCK_CHIME, 1.28F, 0.36F);
        }
        if (this.celebrationSoundStage == 4 && this.celebrationTime >= 2.90F) {
            this.celebrationSoundStage = 5;
            playUiSound(SoundEvents.FIREWORK_ROCKET_LAUNCH, 1.15F, 0.24F);
        }
        if (this.celebrationSoundStage == 5 && this.celebrationTime >= 3.45F) {
            this.celebrationSoundStage = 6;
            playUiSound(SoundEvents.FIREWORK_ROCKET_TWINKLE, 1.10F, 0.26F);
            playUiSound(SoundEvents.AMETHYST_BLOCK_CHIME, 1.08F, 0.26F);
        }
        if (this.celebrationSoundStage == 6 && this.celebrationTime >= 3.55F) {
            this.celebrationSoundStage = 7;
            playUiSound(SoundEvents.FIREWORK_ROCKET_LAUNCH, 1.25F, 0.22F);
        }
        if (this.celebrationSoundStage == 7 && this.celebrationTime >= 4.10F) {
            this.celebrationSoundStage = 8;
            playUiSound(SoundEvents.FIREWORK_ROCKET_TWINKLE, 1.22F, 0.26F);
            playUiSound(SoundEvents.AMETHYST_BLOCK_CHIME, 1.24F, 0.26F);
        }
        if (this.celebrationSoundStage == 8 && this.celebrationTime >= 4.20F) {
            this.celebrationSoundStage = 9;
            playUiSound(SoundEvents.FIREWORK_ROCKET_LAUNCH, 1.32F, 0.22F);
        }
        if (this.celebrationSoundStage == 9 && this.celebrationTime >= 4.75F) {
            this.celebrationSoundStage = 10;
            playUiSound(SoundEvents.FIREWORK_ROCKET_TWINKLE, 1.34F, 0.28F);
            playUiSound(SoundEvents.AMETHYST_BLOCK_CHIME, 1.40F, 0.28F);
        }
    }

    private void renderAnniversaryCelebrationBanner(GuiGraphics g) {
        if (this.celebrationTime < 1.55F || this.celebrationTime > 5.80F) {
            return;
        }
        float alpha;
        float slideY;
        if (this.celebrationTime < 2.15F) {
            float p = easeOutCubic((this.celebrationTime - 1.55F) / 0.60F);
            alpha = p;
            slideY = (1.0F - p) * -18.0F;
        } else if (this.celebrationTime <= 4.95F) {
            alpha = 1.0F;
            slideY = 0.0F;
        } else {
            float p = easeOutCubic((this.celebrationTime - 4.95F) / 0.85F);
            alpha = 1.0F - p;
            slideY = -p * 14.0F;
        }
        if (alpha <= 0.02F) {
            return;
        }

        String title = this.cachedEventTitle;
        String sub = this.cachedEventSub;
        int boxW = Math.min(this.width - 28, Math.max(210, Math.max(this.font.width(title), this.font.width(sub)) + 34));
        int boxH = 34;
        int bx = Math.round(this.width / 2.0F - boxW / 2.0F - this.parallaxX * 3.0F);
        int by = Math.round(14.0F + slideY - this.parallaxY * 2.0F);

        UiSurface.roundRect(g, bx, by, bx + boxW, by + boxH, UiSurface.RADIUS_CARD,
                withAlpha(0x14110E, 0.86F * alpha));
        UiSurface.roundBorder(g, bx, by, bx + boxW, by + boxH, UiSurface.RADIUS_CARD, 1,
                withAlpha(0xD9A441, 0.92F * alpha));
        // 顶部暖金细线与像素角标
        g.fillGradient(bx + 12, by + 1, bx + boxW - 12, by + 2,
                withAlpha(0xFFE496, 0.80F * alpha), withAlpha(0xD9A441, 0.15F * alpha));
        int tickCol = withAlpha(0xFFE59E, 0.85F * alpha);
        g.fill(bx - 3, by + 2, bx - 1, by + 3, tickCol);
        g.fill(bx + boxW + 1, by + 2, bx + boxW + 3, by + 3, tickCol);

        // 两侧飘落的精致像素彩屑
        float cAge = this.celebrationTime - 1.55F;
        int[] confettiCols = { 0xFFE38F, 0xFFF2C8, 0x9CE0FF };
        for (int i = 0; i < 6; i++) {
            int side = (i % 2 == 0) ? -1 : 1;
            float ox = side * (boxW / 2.0F + 8.0F + ((i * 7) % 14));
            float oy = (cAge * (10.0F + (i % 3) * 5.0F) + i * 5.0F) % 28.0F;
            int px = Math.round(bx + boxW / 2.0F + ox + Mth.sin(cAge * 3.0F + i) * 3.0F);
            int py = by + Math.round(oy);
            g.fill(px, py, px + 2, py + 2, withAlpha(confettiCols[i % confettiCols.length], alpha * 0.82F));
        }

        g.drawString(this.font, title, bx + (boxW - this.font.width(title)) / 2, by + 6,
                withAlpha(0xFFE7A2, alpha), true);
        g.drawString(this.font, sub, bx + (boxW - this.font.width(sub)) / 2, by + 19,
                withAlpha(0xD8C6A2, 0.92F * alpha), false);
    }

    private void playAmbientSoundWithFadeIn() {
        if (this.minecraft != null && this.minecraft.getSoundManager() != null) {
            if (SREClientConfig.instance().disableTitleScreenSound
                    || SREClientConfig.instance().disableTitleScreenVideoBackground) {
                return;
            }
            try {
                SoundManager soundManager = this.minecraft.getSoundManager();
                soundManager.play(ambient_sound);
                voiceFadeInDuration = 40;
            } catch (Throwable ignored) {
            }
        }
    }

    private void playClick() {
        playUiSound(SoundEvents.UI_BUTTON_CLICK.value(), 1.0F, 0.60F);
    }

    private void playUiSound(SoundEvent sound, float pitch, float volume) {
        if (sound == null || this.minecraft == null || SREClientConfig.instance().disableTitleScreenSound) {
            return;
        }
        try {
            SoundManager sm = this.minecraft.getSoundManager();
            if (sm != null) {
                sm.play(SimpleSoundInstance.forUI(sound, pitch, volume));
            }
        } catch (Throwable ignored) {
        }
    }

    private void drawRotatingStarEmblem(GuiGraphics g, int cx, int cy, int radius, float time, float alpha) {
        int ringCol = withAlpha(0xC9983A, 0.72F * alpha);
        int coreCol = withAlpha(0xFFE7A2, alpha);

        // 精致 8 点像素黄铜星环
        for (int i = 0; i < 8; i++) {
            float ang = time * 0.52F + i * (float) (Math.PI / 4.0);
            int px = cx + Math.round(Mth.cos(ang) * radius);
            int py = cy + Math.round(Mth.sin(ang) * (radius * 0.65F));
            int dot = (i % 2 == 0) ? 2 : 1;
            g.fill(px, py, px + dot, py + dot, (i % 2 == 0) ? coreCol : ringCol);
        }

        // 简洁 1px 十字微刻度 + 2px 像素菱形核心
        g.fill(cx - 5, cy, cx - 2, cy + 1, ringCol);
        g.fill(cx + 3, cy, cx + 6, cy + 1, ringCol);
        g.fill(cx, cy - 4, cx + 1, cy - 2, ringCol);
        g.fill(cx, cy + 3, cx + 1, cy + 5, ringCol);
        drawDiamond(g, cx, cy, 2, coreCol);
    }

    private static void drawDiamond(GuiGraphics g, int cx, int cy, int r, int color) {
        for (int dy = -r; dy <= r; dy++) {
            int span = r - Math.abs(dy);
            g.fill(cx - span, cy + dy, cx + span + 1, cy + dy + 1, color);
        }
    }

    private static float easeOutCubic(float t) {
        float f = 1.0F - Mth.clamp(t, 0.0F, 1.0F);
        return 1.0F - f * f * f;
    }

    private static int withAlpha(int rgbOrArgb, float alpha) {
        int a = Mth.clamp((int) (Mth.clamp(alpha, 0.0F, 1.0F) * 255.0F), 0, 255);
        return (a << 24) | (rgbOrArgb & 0x00FFFFFF);
    }

    private static int lerpRgb(float t, int a, int b) {
        t = Mth.clamp(t, 0.0F, 1.0F);
        int ar = (a >> 16) & 0xFF, ag = (a >> 8) & 0xFF, ab = a & 0xFF;
        int br = (b >> 16) & 0xFF, bg = (b >> 8) & 0xFF, bb = b & 0xFF;
        return ((int) Mth.lerp(t, ar, br) << 16)
                | ((int) Mth.lerp(t, ag, bg) << 8)
                | (int) Mth.lerp(t, ab, bb);
    }

    private static int lerpColorWithAlpha(float t, int argbA, int argbB, float alphaMul) {
        t = Mth.clamp(t, 0.0F, 1.0F);
        int aa = (argbA >>> 24) & 0xFF, ba = (argbB >>> 24) & 0xFF;
        int a = Mth.clamp((int) (Mth.lerp(t, aa, ba) * Mth.clamp(alphaMul, 0.0F, 1.0F)), 0, 255);
        return (a << 24) | lerpRgb(t, argbA, argbB);
    }

    // ─────────────────────────────────────────────────────────────────
    // 内部数据类
    // ─────────────────────────────────────────────────────────────────

    private enum EntryKind {
        HERO,
        SECONDARY,
        NAV,
        PILL
    }

    private static class ChangelogEntry {
        final List<FormattedCharSequence> wrappedLines;
        final int x;
        final int lineHeight;
        final int totalHeight;
        final int color;
        final boolean shadow;

        ChangelogEntry(List<FormattedCharSequence> wrappedLines, int x, int lineHeight, int totalHeight,
                int color, boolean shadow) {
            this.wrappedLines = wrappedLines;
            this.x = x;
            this.lineHeight = lineHeight;
            this.totalHeight = totalHeight;
            this.color = color;
            this.shadow = shadow;
        }
    }

    private static class MenuEntry {
        final EntryKind kind;
        Component text;
        boolean enabled = true;
        final boolean danger;
        final Runnable onPress;
        final int relX;
        final int relY;
        final int width;
        final int height;
        final int index;
        float hoverAnim = 0.0F;
        int renderX, renderY, renderWidth, renderHeight;

        MenuEntry(EntryKind kind, Component text, int relX, int relY, int width, int height,
                int index, boolean danger, Runnable onPress) {
            this.kind = kind;
            this.text = text;
            this.relX = relX;
            this.relY = relY;
            this.width = width;
            this.height = height;
            this.index = index;
            this.danger = danger;
            this.onPress = onPress;
        }
    }
}
