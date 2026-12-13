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

package io.wifi.starrailexpress.client.hud;

import io.wifi.starrailexpress.SREClientConfig;
import io.wifi.starrailexpress.cca.SREPlayerMinigameTaskComponent;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.gui.OpeningPresentationCoordinator;
import io.wifi.starrailexpress.client.gui.ScopeOverlayRenderer;
import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.client.ui.UiText;
import io.wifi.starrailexpress.content.block.BarrierPanelBlock;
import io.wifi.starrailexpress.content.block.DoorPartBlock;
import io.wifi.starrailexpress.content.block.EntityInteractionBlock;
import io.wifi.starrailexpress.content.block.EntityInteractionPanelBlock;
import io.wifi.starrailexpress.content.block.HornBlock;
import io.wifi.starrailexpress.content.block.MinigameQuestBlock;
import io.wifi.starrailexpress.content.block.MinigameQuestPanelBlock;
import io.wifi.starrailexpress.content.block_entity.MinigameQuestBlockEntity;
import io.wifi.starrailexpress.content.block.MountableBlock;
import io.wifi.starrailexpress.content.block.NeonPillarBlock;
import io.wifi.starrailexpress.content.block.NeonTubeBlock;
import io.wifi.starrailexpress.content.block.PlatterBlock;
import io.wifi.starrailexpress.content.block.PrivacyBlock;
import io.wifi.starrailexpress.content.block.SecurityMonitorBlock;
import io.wifi.starrailexpress.content.block.TicketGateBlock;
import io.wifi.starrailexpress.content.block.TicketOfficeBlock;
import io.wifi.starrailexpress.content.block.ToggleableFacingLightBlock;
import io.wifi.starrailexpress.content.block.TrimmedBedBlock;
import io.wifi.starrailexpress.content.block.VentHatchBlock;
import io.wifi.starrailexpress.content.block.ZiplineBlock;
import io.wifi.starrailexpress.customblock.CustomBlock;
import io.wifi.starrailexpress.customblock.CustomBlockData;
import io.wifi.starrailexpress.customblock.CustomBlockLoader;
import io.wifi.utils.client.betterrender.FakeGuiGraphics;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AbstractSkullBlock;
import net.minecraft.world.level.block.BarrierBlock;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BrushableBlock;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.CakeBlock;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.CandleCakeBlock;
import net.minecraft.world.level.block.ComparatorBlock;
import net.minecraft.world.level.block.ComposterBlock;
import net.minecraft.world.level.block.DaylightDetectorBlock;
import net.minecraft.world.level.block.DiodeBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.DragonEggBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.FlowerPotBlock;
import net.minecraft.world.level.block.CeilingHangingSignBlock;
import net.minecraft.world.level.block.WallHangingSignBlock;
import net.minecraft.world.level.block.JukeboxBlock;
import net.minecraft.world.level.block.LecternBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.NoteBlock;
import net.minecraft.world.level.block.RepeaterBlock;
import net.minecraft.world.level.block.RespawnAnchorBlock;
import net.minecraft.world.level.block.SignBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.TurtleEggBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.content.block.ChefTrayBlock;
import org.agmas.noellesroles.content.block.IdentityScannerBlock;
import org.agmas.noellesroles.content.block.LotteryMachineBlock;
import org.agmas.noellesroles.content.block.SREPlushBlock;
import org.agmas.noellesroles.content.block.SupplyCrateBlock;
import org.agmas.noellesroles.content.block.VendingMachinesBlock;
import org.agmas.noellesroles.content.block.scene.CellarBlock;
import org.agmas.noellesroles.content.block.scene.StoveBlock;
import org.agmas.noellesroles.content.block.scene.TrashCanBlock;
import org.agmas.noellesroles.content.block.scene.WaterValveBlock;

import java.lang.reflect.Method;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * <b>准心右侧的方块交互提示</b>：鼠标指向可以右键互动的方块时，
 * 在准心右侧显示「按键 + 动作」（例如「右键 开门」「右键 翻阅」），下面一行是方块名。
 *
 * <h2>为什么要有它</h2>
 * 本模组有大量「看起来只是装饰、其实右键有功能」的方块（餐盘、马桶、沙发、检票门、
 * 售货机、私密玻璃……）。原版与其它模组的方块同理：讲台、音符盒、唱片机、营火、
 * 蛋糕右键都有反应，但外观上看不出。这里把交互意图直接贴在准心上，玩家不用逐个试错。
 *
 * <h2>画法（{@code docs/ui_style.md}）</h2>
 * <ul>
 * <li><b>背景透明</b>：不画卡片底，只有「按键胶囊的 1px 描边 + 黄铜字 + 硬阴影」，
 * 叠在场景上也不挡视线（同 {@code SkillCastAnnounceHud} 的克制做法）。</li>
 * <li><b>键位取真实按键</b>：胶囊里画的是「使用 / 放置方块」键的译文
 * （{@code options.keyUse}），玩家改键后提示跟着变，不写死「右键」。</li>
 * <li><b>判定分三层</b>：本模组方块（{@link #OWN_NAMESPACES} 白名单 +
 * {@code instanceof} 精确归类）→ 原版 / 其它模组方块按「右键是否真的会触发交互」
 * （门、按钮、拉杆、讲台、音符盒、唱片机、床、蛋糕、营火……）→ 方块实体兜底
 * （带容器 / 界面的方块实体）。纯装饰方块不会被误认。</li>
 * <li><b>只提示点得到的</b>：命中点超出「方块交互距离」时不显示，避免玩家以为右键有效。</li>
 * </ul>
 *
 * <h2>动画</h2>
 * 可见度用「指数趋近时间常数」而不是一次性插值：出现、消失、以及扫视时反复进出
 * 都是同一条曲线上的点，因此不会在边界上跳变或重播入场动画。入场额外有 6px 的滑入，
 * 换目标只让文字淡一档再回来；胶囊描边用 360ms 正弦呼吸（全屏唯一一处脉冲）。
 *
 * <p>
 * 必须走 {@link io.wifi.utils.client.betterrender.FakeHudRenderCallback}
 * （见 {@code SREClient} 的注册处），否则文字会掉出 {@code OptimizedTextRenderer}
 * 的帧生命周期外，表现为文字偶尔消失。
 * 同理，任何会改动世界状态的操作都不能在客户端偷偷试跑。
 */
@Environment(EnvType.CLIENT)
public final class BlockInteractionHintHud {

    /** 本模组命名空间：这些方块走 {@link #resolveAction} 的精确归类。 */
    private static final Set<String> OWN_NAMESPACES = Set.of(
            "starrailexpress", "trainmurdermystery", "noellesroles", "customblock");

    /** 准心中心到提示左边缘的距离。 */
    private static final int CROSSHAIR_GAP = 14;
    /** 按键胶囊左右内边距。 */
    private static final int BADGE_PAD_X = 4;
    /** 按键胶囊最小高度（字体变大时按行高撑开）。 */
    private static final int BADGE_H = 13;
    /** 胶囊与动作文字之间的间距。 */
    private static final int KEY_GAP = 5;
    /** 第一行与第二行（方块名）之间的间距。 */
    private static final int LINE_GAP = 2;
    /** 出现时的水平位移量。 */
    private static final int SLIDE_PX = 6;
    /** 可见度趋近的时间常数（毫秒）：约 270ms 到达 95%，符合 ui_style §6 的 ≤0.4s。 */
    private static final float EASE_MS = 90.0F;
    /** 换目标时文字重新变亮的时长（毫秒）。 */
    private static final long SWAP_MS = 130L;
    /** 呼吸周期（毫秒，见 ui_style §6 的约 360ms）。 */
    private static final long BREATH_MS = 360L;
    /** 没读到 {@code block_interaction_range} 属性时的兜底距离（原版默认值）。 */
    private static final double DEFAULT_REACH = 4.5;
    /** 判定「点到」时允许多出来的余量：瞄准方块边缘 / 斜角时有一点点容差。 */
    private static final double REACH_SLACK = 0.5;

    // ── 动画状态 ───────────────────────────────────────────────────────────
    /** 当前指向的方块 id（null 表示还没有过目标）。 */
    private static ResourceLocation targetId;
    private static String targetAction = "";
    /** 是否有目标（决定可见度的趋近方向）。 */
    private static boolean targeted;
    private static boolean crosshairInteractable;

    public static boolean hasInteractableTarget() {
        return targeted;
    }

    /** 供准心渲染直查当前是否指向可交互方块，带小量距离迟滞以防边缘抖动闪烁。 */
    public static boolean isLookingAtInteractableBlock(Minecraft client) {
        if (client == null || client.player == null || client.level == null || client.options.hideGui
                || client.screen != null
                || !client.options.getCameraType().isFirstPerson()
                || client.player.isSpectator()
                || ScopeOverlayRenderer.shouldHideCrosshair()
                || OpeningPresentationCoordinator.shouldSuppressGameplayHud()) {
            crosshairInteractable = false;
            return false;
        }
        HitResult hit = client.hitResult;
        if (hit instanceof BlockHitResult blockHit && hit.getType() == HitResult.Type.BLOCK) {
            BlockPos hitPos = blockHit.getBlockPos();
            Level level = client.level;
            if (level.isLoaded(hitPos) && canReachWithHysteresis(client, hitPos, crosshairInteractable)) {
                BlockState state = level.getBlockState(hitPos);
                if (actionKey(state.getBlock(), state, level, hitPos, client) != null) {
                    crosshairInteractable = true;
                    return true;
                }
            }
        }
        crosshairInteractable = false;
        return false;
    }
    /** 当前可见度 0~1。 */
    private static float visibility;
    /** 上一次推进可见度的时间，用于按真实毫秒算趋近比例。 */
    private static long lastAnimMs;
    /** 动作文字变化的时间（轻度重亮用）。 */
    private static long swapAt;

    // ── 归类缓存（instanceof 链没必要每帧走一遍）────────────────────────────
    private static Block cachedBlock;
    private static String cachedAction;
    // ── 文案缓存（按键名 / 方块名每帧重建会白白造对象）──────────────────────
    private static Object cachedKeyMapping;
    private static Component cachedKeyText;
    private static Block cachedNameBlock;
    private static Component cachedNameText;
    /** 自定义方块的名字按坐标取配置，和方块本身不是一对一，单独缓存。 */
    private static String cachedCustomName;
    private static Component cachedCustomNameText;

    private BlockInteractionHintHud() {
    }

    /** 是否开启（客户端设置，默认开）。 */
    private static boolean configEnabled() {
        SREClientConfig config = SREClientConfig.instance();
        return config == null || config.blockInteractionHint;
    }

    /** 每帧绘制（由 {@code SREClient} 的 FakeHudRenderCallback 调用）。 */
    public static void render(FakeGuiGraphics graphics) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.level == null || client.options.hideGui) {
            reset();
            return;
        }
        Block block = null;
        String action = null;
        BlockPos pos = null;
        Level level = client.level;
        if (!(client.screen != null
                || !client.options.getCameraType().isFirstPerson()
                || client.player.isSpectator()
                || ScopeOverlayRenderer.shouldHideCrosshair()
                || OpeningPresentationCoordinator.shouldSuppressGameplayHud())
                && configEnabled()) {
            HitResult hit = client.hitResult;
            if (hit instanceof BlockHitResult blockHit && hit.getType() == HitResult.Type.BLOCK) {
                BlockPos hitPos = blockHit.getBlockPos();
                if (level.isLoaded(hitPos)) {
                    BlockState state = level.getBlockState(hitPos);
                    // 挑方块是一回事，能不能点到是另一回事：超出互动距离时方块照样被选中，
                    // 提示却不该出现（否则玩家会以为右键有效）
                    String resolved = canReach(client, hitPos)
                            ? actionKey(state.getBlock(), state, level, hitPos, client)
                            : null;
                    // 命中则有目标；归类为 null 时仍要把状态机推到「没有目标」
                    if (resolved != null) {
                        block = state.getBlock();
                        action = resolved;
                        pos = hitPos;
                    }
                }
            }
        }

        long now = Util.getMillis();
        applyTarget(block, action, now);
        // 无论有没有目标都要推进，否则隐藏期间的透明度会冻住、下次出现时跳变
        float vis = advanceVisibility(now);
        if (block == null || action == null || vis <= 0.01F) {
            return;
        }
        draw(graphics, client, block, action, pos, now, vis);
    }

    // ══════════════════════════════════════════════════════════════════
    // 1. 目标与动画状态
    // ══════════════════════════════════════════════════════════════════

    /**
     * 记录当前目标；换了方块 / 换了动作时只做轻度重亮，不重播入场。
     *
     * @param block  当前指向的方块（null = 没有可提示目标）
     * @param action 动作键（null = 没有可提示目标）
     */
    private static void applyTarget(Block block, String action, long now) {
        if (block == null || action == null) {
            targeted = false;
            return;
        }
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(block);
        if (targeted && (!id.equals(targetId) || !action.equals(targetAction))) {
            swapAt = now;
        }
        if (!targeted) {
            // 从隐藏重新出现：此时可见度按同一条曲线自己涨回去，无需重置时间戳
            swapAt = now;
        }
        targeted = true;
        targetId = id;
        targetAction = action;
    }

    private static void reset() {
        targeted = false;
        crosshairInteractable = false;
        visibility = 0.0F;
        lastAnimMs = 0L;
        targetId = null;
        targetAction = "";
        swapAt = 0L;
    }

    /**
     * 按真实毫秒把可见度推向 0 / 1（指数趋近）。
     *
     * <p>
     * 用「按时间算比例」而不是「每次乘固定系数」：帧率变化时观感一致；
     * 反复进出同一个方块时也自然从当前透明度接回去，不会闪。
     */
    private static float advanceVisibility(long now) {
        if (lastAnimMs == 0L) {
            lastAnimMs = now;
        }
        long deltaMs = Math.max(0L, Math.min(now - lastAnimMs, 200L));
        lastAnimMs = now;
        float target = targeted ? 1.0F : 0.0F;
        if (deltaMs > 0L) {
            float factor = 1.0F - (float) Math.exp(-deltaMs / EASE_MS);
            visibility += (target - visibility) * factor;
            if (Math.abs(target - visibility) <= 0.002F) {
                visibility = target;
            }
        }
        return Mth.clamp(visibility, 0.0F, 1.0F);
    }

    /** 换目标时的短暂重亮：文字从 45% 亮度回到满亮，避免整块重播的闪烁。 */
    private static int textAlpha(long now, float vis) {
        float swap = 0.45F + 0.55F * easeOutCubic((now - swapAt) / (float) SWAP_MS);
        return Mth.clamp((int) (vis * swap * 255.0F), 0, 255);
    }

    // ══════════════════════════════════════════════════════════════════
    // 2. 绘制
    // ══════════════════════════════════════════════════════════════════

    private static void draw(FakeGuiGraphics graphics, Minecraft client, Block block, String action,
            BlockPos pos, long now, float vis) {
        int alpha = textAlpha(now, vis);
        if (alpha <= 0) {
            return;
        }
        Font font = client.font;
        int width = graphics.guiWidth();
        int centerX = width / 2;
        int centerY = graphics.guiHeight() / 2;

        Component keyText = keyText(client);
        Component actionText = UiText.of("hud.sre.interaction_hint." + action);
        Component nameText = nameText(client.level, block, pos);

        int badgeW = font.width(keyText) + BADGE_PAD_X * 2;
        int badgeH = Math.max(BADGE_H, font.lineHeight + 4);
        // 右边界：提示整体不许出屏（留 4px 呼吸）
        int rightLimit = width - 4;
        // 文字可用宽度：扣掉胶囊、间距与准心左侧的避让
        int textLimit = Math.max(24, rightLimit - (centerX + CROSSHAIR_GAP) - badgeW - KEY_GAP);

        Component shownName = nameText;
        if (font.width(nameText) > textLimit) {
            shownName = Component.literal(clip(font, nameText.getString(), textLimit - font.width("…")) + "…");
        }
        Component shownAction = actionText;
        if (font.width(actionText) > textLimit) {
            shownAction = Component.literal(clip(font, actionText.getString(), textLimit));
        }

        int textW = Math.max(font.width(shownAction), font.width(shownName));
        int totalW = badgeW + KEY_GAP + textW;

        // 入场：从准心侧滑出一点
        int slide = Math.round(-SLIDE_PX * (1.0F - vis));
        int x = centerX + CROSSHAIR_GAP + slide;
        int overflow = (x + totalW) - rightLimit;
        if (overflow > 0) {
            x -= overflow;
        }
        x = Math.max(x, centerX + 8);

        // 第一行（按键 + 动作）垂直居中压在准心线上，方块名挂在它下面一行
        int rowTop = centerY - badgeH / 2;
        int textX = x + badgeW + KEY_GAP;
        int actionY = rowTop + (badgeH - font.lineHeight) / 2;
        int nameY = rowTop + badgeH + LINE_GAP;

        // 准心 → 胶囊的细引线（半透明黄铜），把提示「挂」在准心上
        int lineAlpha = Mth.clamp((int) (alpha * 0.45F * breath(now)), 0, 255);
        if (lineAlpha > 0 && x - 4 > centerX + 6) {
            graphics.fill(centerX + 6, centerY, x - 4, centerY + 1,
                    SRETheme.withAlpha(SRETheme.BRASS, lineAlpha));
        }

        // 按键胶囊：1px 描边、内部透明
        int borderAlpha = Mth.clamp((int) (alpha * breath(now)), 0, 255);
        badgeOutline(graphics, x, rowTop, badgeW, badgeH,
                SRETheme.withAlpha(SRETheme.BRASS, borderAlpha));
        graphics.drawString(font, keyText, x + BADGE_PAD_X, actionY,
                SRETheme.withAlpha(SRETheme.BRASS_BRIGHT, alpha), true);

        // 动作（主视觉，最亮）与方块名（次要）
        graphics.drawString(font, shownAction, textX, actionY,
                SRETheme.withAlpha(SRETheme.TITLE, alpha), true);
        graphics.drawString(font, shownName, textX, nameY,
                SRETheme.withAlpha(SRETheme.MUTED, alpha), true);
    }

    /** 1px 描边（微圆角胶囊）：只描边、不填底，保证背景透明。 */
    private static void badgeOutline(FakeGuiGraphics graphics, int x, int y, int w, int h, int color) {
        if (w <= 2 || h <= 2) {
            return;
        }
        int x2 = x + w;
        int y2 = y + h;
        graphics.fill(x + 1, y, x2 - 1, y + 1, color);
        graphics.fill(x + 1, y2 - 1, x2 - 1, y2, color);
        graphics.fill(x, y + 1, x + 1, y2 - 1, color);
        graphics.fill(x2 - 1, y + 1, x2, y2 - 1, color);
    }

    /** 360ms 正弦呼吸（0.65~1.0）。 */
    private static float breath(long now) {
        double phase = (now % BREATH_MS) / (double) BREATH_MS * Math.PI * 2.0;
        return 0.65F + 0.35F * (float) ((Math.sin(phase) + 1.0) * 0.5);
    }

    /** 按宽度裁字（优先在空格处断开，中文逐字裁）。 */
    private static String clip(Font font, String text, int maxWidth) {
        if (maxWidth <= 0 || text.isEmpty()) {
            return "";
        }
        int width = 0;
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            int advance = font.width(String.valueOf(c));
            if (width + advance > maxWidth) {
                return out.toString().stripTrailing();
            }
            out.append(c);
            width += advance;
        }
        return out.toString();
    }

    private static float easeOutCubic(float t) {
        float f = 1.0F - Mth.clamp(t, 0.0F, 1.0F);
        return 1.0F - f * f * f;
    }

    // ══════════════════════════════════════════════════════════════════
    // 3. 文案缓存（避免每帧构造 Component）
    // ══════════════════════════════════════════════════════════════════

    /** 按键名：只在「使用键」真的改了之后重建。 */
    private static Component keyText(Minecraft client) {
        var mapping = client.options.keyUse;
        if (mapping != cachedKeyMapping || cachedKeyText == null) {
            cachedKeyMapping = mapping;
            cachedKeyText = mapping.getTranslatedKeyMessage();
        }
        return cachedKeyText;
    }

    /**
     * 方块名：同一个方块只取一次（{@code getName()} 每次都新建组件）。
     *
     * <p>
     * 自定义方块在世界里统一叫「自定义方块」（{@code block.getName()} 读的是通用翻译键），
     * 所以这里按坐标取配置里的显示名，玩家看到的才是自己起的名字。
     */
    private static Component nameText(Level level, Block block, BlockPos pos) {
        if (block instanceof CustomBlock) {
            CustomBlockData data = pos == null || level == null ? null : CustomBlockLoader.getDataAt(level, pos);
            if (data != null && data.displayName != null && !data.displayName.isBlank()) {
                if (!data.displayName.equals(cachedCustomName)) {
                    cachedCustomName = data.displayName;
                    cachedCustomNameText = Component.literal(data.displayName);
                }
                return cachedCustomNameText;
            }
        }
        if (block != cachedNameBlock || cachedNameText == null) {
            cachedNameBlock = block;
            cachedNameText = block.getName();
        }
        return cachedNameText;
    }

    // ══════════════════════════════════════════════════════════════════
    // 4. 能不能点到（方块交互距离）
    // ══════════════════════════════════════════════════════════════════

    /**
     * 命中点是否在「方块交互距离」内。
     *
     * <p>
     * 距离取玩家的 {@code block_interaction_range} 属性（原版 4.5，创造模式 5），
     * 命中点用射线实际打到的那一点而不是方块中心：站得远但瞄到近角确实点得到。
     * 世界刚加载 / 属性缺失时按原版默认值兜底。
     */
    private static boolean canReach(Minecraft client, BlockPos pos) {
        return canReachWithHysteresis(client, pos, false);
    }

    private static boolean canReachWithHysteresis(Minecraft client, BlockPos pos, boolean currentlyActive) {
        if (client.player == null) {
            return false;
        }
        double range = DEFAULT_REACH;
        var attribute = client.player.getAttribute(Attributes.BLOCK_INTERACTION_RANGE);
        if (attribute != null) {
            range = attribute.getValue();
        }
        double slack = REACH_SLACK + (currentlyActive ? 0.15 : 0.0);
        Vec3 eye = client.player.getEyePosition();
        Vec3 hit = client.hitResult instanceof BlockHitResult blockHit
                ? blockHit.getLocation()
                : Vec3.atCenterOf(pos);
        return eye.distanceToSqr(hit) <= (range + slack) * (range + slack);
    }

    // ══════════════════════════════════════════════════════════════════
    // 5. 归类：这个方块右键能做什么
    // ══════════════════════════════════════════════════════════════════

    /**
     * 归类方块并返回动作键（{@code hud.sre.interaction_hint.*} 的子键）。
     *
     * <p>
     * 三层判定，先精确后兜底：
     * <ol>
     * <li>自定义方块看具体配置：没有右键事件时点它什么也不会发生，提示「交互」是假的；</li>
     * <li>本模组方块按 {@code instanceof} 精确归类（见 {@link #resolveAction}）；</li>
     * <li>其余（原版 / 其它模组）按「右键是否真的会触发交互」判断，
     * 结果按方块缓存，命中链只在第一次遇到某方块时走一遍。</li>
     * </ol>
     * 名字由 {@link #nameText} 按方块注册名取，所以任何模组的方块都能显示自己的名字。
     *
     * @return 动作键；{@code null} 表示这个方块不需要提示
     */
    private static String actionKey(Block block, BlockState state, Level level, BlockPos pos,
            Minecraft client) {
        if (block instanceof CustomBlock) {
            CustomBlockData data = CustomBlockLoader.getDataAt(level, pos);
            if (data == null || data.eventsOf(CustomBlockData.BlockEventType.RIGHT_CLICK).isEmpty()) {
                return null;
            }
            return "interact";
        }
        if (block instanceof MinigameQuestBlock || block instanceof MinigameQuestPanelBlock) {
            if (client.player != null && client.player.isCreative()) {
                return "interact";
            }
            if (!(level.getBlockEntity(pos) instanceof MinigameQuestBlockEntity questBe)) {
                return null;
            }
            if (SREClient.gameComponent != null && SREClient.gameComponent.isRunning()) {
                return client.player != null
                        && SREPlayerMinigameTaskComponent.shouldShowMinigameBlock(level, pos, client.player, questBe)
                        ? "interact"
                        : null;
            }
            String minigameId = questBe.getMinigameId();
            return (minigameId != null && !minigameId.isEmpty()) ? "interact" : null;
        }
        if (block == cachedBlock) {
            return cachedAction;
        }
        String resolved = resolveAction(block);
        if (resolved == null) {
            resolved = resolveForeignAction(block, state, level, pos, client);
        }
        cachedBlock = block;
        cachedAction = resolved;
        return resolved;
    }

    /** 本模组方块的精确归类（命名空间白名单 + {@code instanceof}）。 */
    private static String resolveAction(Block block) {
        // 只认本模组的方块：原版按钮 / 拉杆同样是 ButtonBlock / LeverBlock，必须先过命名空间
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(block);
        if (id == null || !OWN_NAMESPACES.contains(id.getNamespace())) {
            return null;
        }
        // 门类（含检票门）：开关
        if (block instanceof DoorPartBlock || block instanceof TicketGateBlock) {
            return "open_door";
        }
        // 可坐 / 可躺
        if (block instanceof MountableBlock) {
            return "sit";
        }
        if (block instanceof TrimmedBedBlock) {
            return "lie";
        }
        // 餐盘 / 饮料盘 / 厨师托盘：拿取
        if (block instanceof PlatterBlock || block instanceof ChefTrayBlock) {
            return "take";
        }
        // 私密玻璃 / 通风口 / 开关式灯具 / 霓虹灯管与灯柱：切换（霓虹灯任何玩家都能开关）
        if (block instanceof PrivacyBlock || block instanceof VentHatchBlock
                || block instanceof ToggleableFacingLightBlock
                || block instanceof NeonTubeBlock || block instanceof NeonPillarBlock) {
            return "toggle";
        }
        // 按钮 / 拉杆
        if (block instanceof ButtonBlock) {
            return "press";
        }
        if (block instanceof LeverBlock) {
            return "pull";
        }
        if (block instanceof HornBlock) {
            return "horn";
        }
        if (block instanceof ZiplineBlock) {
            return "ride";
        }
        if (block instanceof SREPlushBlock) {
            return "squeeze";
        }
        // 场景方块：炉子点火、垃圾桶销毁物品、水阀点一下就用，都没有界面；地窖舱门是开合，按门算
        if (block instanceof CellarBlock) {
            return "open_door";
        }
        if (block instanceof StoveBlock || block instanceof TrashCanBlock || block instanceof WaterValveBlock
                || block instanceof org.agmas.noellesroles.game.christmas.ChristmasTreeLogBlock) {
            return "interact";
        }
        // 实体交互面板、任务方块：点得到，但具体做什么取决于配置 / 身份，
        // 所以写「交互」而不写「打开」（写「打开」会让人以为一定有界面）。
        // 自定义方块前面已按配置单独判定，这里不再列。
        if (block instanceof EntityInteractionBlock || block instanceof EntityInteractionPanelBlock) {
            return "interact";
        }
        // 打开界面的机器：普通玩家点得到、点开就是界面
        // 轮盘赌桌不在此列：没坐到正确座位上时右键只会弹错误提示，写「右键 打开」是骗人的
        if (block instanceof VendingMachinesBlock || block instanceof LotteryMachineBlock
                || block instanceof SupplyCrateBlock || block instanceof IdentityScannerBlock
                || block instanceof TicketOfficeBlock || block instanceof SecurityMonitorBlock) {
            return "open";
        }
        // 展示方块 / 特效生成器之类只对「创造 + 权限」开放编辑，给普通玩家提示「打开」是骗人的
        return null;
    }

    /**
     * 原版 / 其它模组方块的归类：只给「右键确实有交互」的方块提示。
     *
     * <p>
     * 判定依据是右键能否产生效果，不是「有没有方块实体」——带方块实体但点不动的方块
     * 不能只凭方块实体就断言「打开」。所以先走类型 / 标签白名单，再用两层兜底：
     * <ol>
     * <li>方块实体（箱子、熔炉、漏斗、其它模组的机器）→「打开」；</li>
     * <li>方块类自己覆写了 {@code useItemOn} / {@code useWithoutItem}（其它模组的自定义交互）→「使用」。</li>
     * </ol>
     * 按钮、音符盒、营火这类没界面的交互一律写「使用」，不假装一定有界面。
     */
    private static String resolveForeignAction(Block block, BlockState state, Level level, BlockPos pos,
            Minecraft client) {
        // 屏障类方块（原版屏障 / 光照方块，以及本模组继承屏障的光屏障、屏障镶板）只是看不见的挡路方块，
        // 右键没有任何交互。它们往往覆写了 onUse 来做「创造模式提示」，会被下面的兜底误判成可交互，
        // 所以必须在这里先排掉，否则会冒出一个「使用」提示。
        if (isPureBarrier(block)) {
            return null;
        }
        if (block instanceof DoorBlock || block instanceof FenceGateBlock || block instanceof TrapDoorBlock) {
            // 铁门 / 铜门只能靠红石，点了没反应，不提示
            return canOpenByHand(state) ? "open_door" : null;
        }
        if (block instanceof ButtonBlock) {
            return "press";
        }
        if (block instanceof LeverBlock) {
            return "pull";
        }
        if (block instanceof BedBlock) {
            // 床上有人、或不在可睡觉的夜晚，原版照样会回一句提示，因此始终算可交互
            return "lie";
        }
        // ── 容器 / 界面类：右键出界面 ─────────────────────────────────────
        if (block instanceof LecternBlock) {
            // 空讲台也能放书；有书时是翻阅（空手直接翻页，手持书才替换）
            return state.hasProperty(LecternBlock.HAS_BOOK) && state.getValue(LecternBlock.HAS_BOOK)
                    ? "read"
                    : "put";
        }
        if (block instanceof FlowerPotBlock) {
            return "put";
        }
        if (block instanceof CakeBlock || block instanceof CandleCakeBlock) {
            return "take";
        }
        if (block instanceof ComposterBlock && state.getValue(ComposterBlock.LEVEL) < ComposterBlock.READY) {
            // 满的堆肥桶右键只会漏提示，没意义；没满就能投料
            return "put";
        }
        if (block instanceof RespawnAnchorBlock) {
            return "interact";
        }
        // ── 没有界面的交互 ───────────────────────────────────────────────
        if (block instanceof NoteBlock) {
            return "noteblock";
        }
        if (block instanceof JukeboxBlock) {
            return "interact";
        }
        if (block instanceof CampfireBlock) {
            return "interact";
        }
        if (block instanceof SignBlock || block instanceof CeilingHangingSignBlock
                || block instanceof WallHangingSignBlock || block instanceof AbstractSkullBlock
                || block instanceof BrushableBlock || block instanceof DragonEggBlock
                || block instanceof TurtleEggBlock) {
            return "activate";
        }
        // 红石元件（中继器 / 比较器 / 探测铁轨 / 阳光探测器）：空手右键只是给个状态提示，
        // 手持相关物品才会真的改设置，所以归到「使用」
        if (block instanceof RepeaterBlock || block instanceof ComparatorBlock
                || block instanceof DaylightDetectorBlock || block instanceof DiodeBlock) {
            return "activate";
        }
        if (state.is(BlockTags.BEDS)) {
            return "lie";
        }
        if (state.is(BlockTags.CANDLES) || state.is(BlockTags.CANDLE_CAKES)) {
            return "toggle";
        }
        if (state.is(BlockTags.SHULKER_BOXES) || state.is(BlockTags.ANVIL)) {
            return "open";
        }
        // ── 兜底 1：带方块实体（其它模组的容器 / 界面，如箱子、熔炉、机器）→「打开」。
        // 纯装饰方块没有方块实体，黑色混凝土这类普通方块不会走到这里。
        if (level.getBlockEntity(pos) != null) {
            return "open";
        }
        // ── 兜底 2：方块类自己覆写了 useItemOn / useWithoutItem（其它模组的自定义交互）。
        // 探测不到覆写（含映射名对不上）时返回 false，绝不把普通方块当成可交互。
        return overridesUse(block) ? "activate" : null;
    }

    /**
     * 是否「纯屏障」——只挡路、点它什么都不会发生的方块。
     *
     * <p>
     * 覆盖：{@link BarrierBlock} 及其子类（原版屏障、本模组直接继承它的光屏障）、
     * 本模组的屏障镶板（{@code BarrierPanelBlock}，不可见面板、没有右键逻辑）、
     * 原版光照方块（{@code minecraft:light}）。
     *
     * <p>
     * 这些方块原版就覆写了 {@code useWithoutItem}（创造模式下手持时会弹提示），
     * 会被「类覆写了交互」那条兜底当成可交互，因此必须在兜底之前显式排掉。
     */
    private static boolean isPureBarrier(Block block) {
        // BarrierBlock 已经涵盖本模组的 LightBarrierBlock（它直接继承屏障）
        if (block instanceof BarrierBlock || block instanceof BarrierPanelBlock) {
            return true;
        }
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(block);
        return id != null && "minecraft".equals(id.getNamespace()) && "light".equals(id.getPath());
    }

    /**
     * 门 / 栅栏门 / 活板门能不能用手开。
     *
     * <p>
     * 原版规则很简单：只有木制门才允许手开，铁门只能靠红石。所以看材质，
     * 不看「有没有 POWERED」——被红石打开的自动门，玩家用手照样能关。
     */
    private static boolean canOpenByHand(BlockState state) {
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        if (id == null) {
            return false;
        }
        String path = id.getPath();
        return !(path.startsWith("iron") || path.startsWith("copper"));
    }

    // 6. 反射探测：这个方法有没有被方块类覆写（只在遇到新方块时走一次，结果按方块缓存）

    /**
     * 「手持物品右键」/「空手右键」的模板方法。
     *
     * <p>
     * 这两个方法的默认实现声明在 {@link BlockBehaviour}（不是 {@link Block}）上，
     * 所以必须从 {@code BlockBehaviour} 取模板；拿不到就当作“无法探测”，
     * 由 {@link #overrides} 走保守分支（不提示）。
     */
    private static final Method TEMPLATE_USE = findMethod(BlockBehaviour.class, "useItemOn", "onUseWithItem");
    private static final Method TEMPLATE_USE_WITHOUT_ITEM = findMethod(BlockBehaviour.class, "useWithoutItem");
    private static final Map<Class<?>, Boolean> USE_OVERRIDE_CACHE = new ConcurrentHashMap<>();
    private static final Map<Class<?>, Boolean> USE_WITHOUT_ITEM_OVERRIDE_CACHE = new ConcurrentHashMap<>();

    /** 方块类自己覆写了「手持物品右键」。 */
    private static boolean overridesUse(Block block) {
        return overrides(block.getClass(), TEMPLATE_USE, USE_OVERRIDE_CACHE);
    }

    /** 方块类自己覆写了「空手右键」。 */
    private static boolean overridesUseWithoutItem(Block block) {
        return overrides(block.getClass(), TEMPLATE_USE_WITHOUT_ITEM, USE_WITHOUT_ITEM_OVERRIDE_CACHE);
    }

    /**
     * 这个类是否覆写了模板方法。
     *
     * <p>
     * 这两个方法的默认实现声明在 {@link BlockBehaviour} 上（不是 {@link Block}），
     * 所以「原方法声明所在类仍是 {@code BlockBehaviour}」就等于没有覆写。
     *
     * <p>
     * <b>探测失败一律当作「没有覆写」</b>：运行时方法名取决于映射表，名字对不上就会抛
     * {@link NoSuchMethodException}。此时若返回 {@code true}，所有普通方块（黑色混凝土这类
     * 纯装饰方块）都会被判成可交互并冒出「使用」提示，因此失败时返回 {@code false}。
     */
    private static boolean overrides(Class<?> type, Method template, Map<Class<?>, Boolean> cache) {
        if (template == null) {
            // 反射没找到模板方法时宁可不提示，也不要把每个方块都当成可交互
            return false;
        }
        return cache.computeIfAbsent(type, t -> {
            try {
                Method impl = t.getMethod(template.getName(), template.getParameterTypes());
                return impl.getDeclaringClass() != BlockBehaviour.class;
            } catch (NoSuchMethodException | SecurityException e) {
                return false;
            }
        });
    }

    /**
     * 按名字找方法，优先用 Mojang 名（本仓库的映射表能直接对上），
     * 找不到时退回 Yarn 名（兼容用其它映射表编译的环境）。都找不到返回 null。
     *
     * <p>不能直接用 {@code getMethod(name)}：{@code useItemOn}/{@code useWithoutItem}
     * 都带参数，无参查找会抛 {@link NoSuchMethodException}，导致模板为 null，
     * 进而把每个方块都误判成「覆写了右键交互」。
     */
    private static Method findMethod(Class<?> owner, String... candidates) {
        for (String name : candidates) {
            for (Method method : owner.getMethods()) {
                if (method.getName().equals(name)) {
                    return method;
                }
            }
        }
        return null;
    }
}
