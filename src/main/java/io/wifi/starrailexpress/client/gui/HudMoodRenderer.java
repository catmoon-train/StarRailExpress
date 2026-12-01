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

package io.wifi.starrailexpress.client.gui;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.RoleTeam;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.*;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.utils.client.betterrender.FakeGuiGraphics;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.client.FlowStateShader;
import org.jetbrains.annotations.NotNull;

import java.util.*;

public class HudMoodRenderer {
    public static final ResourceLocation ARROW_UP = SRE.watheId("hud/arrow_up");
    public static final ResourceLocation ARROW_DOWN = SRE.watheId("hud/arrow_down");
    public static final ResourceLocation MOOD_HAPPY = SRE.watheId("hud/mood_happy");
    public static final ResourceLocation MOOD_MID = SRE.watheId("hud/mood_mid");
    public static final ResourceLocation MOOD_DEPRESSIVE = SRE.watheId("hud/mood_depressive");
    public static final ResourceLocation MOOD_KILLER = SRE.watheId("hud/mood_killer");
    public static final ResourceLocation MOOD_PSYCHO = SRE.watheId("hud/mood_psycho");
    public static final ResourceLocation MOOD_PSYCHO_HIT = SRE.watheId("hud/mood_psycho_hit");
    public static final ResourceLocation MOOD_PSYCHO_EYES = SRE.watheId("hud/mood_psycho_eyes");
    // 中立和 Vigilante 图标 (来自 noellesroles 资源包)
    public static final ResourceLocation MOOD_NEU = Noellesroles.id("hud/mood_neu");
    public static final ResourceLocation MOOD_NEU_EVENT = Noellesroles.id("hud/mood_neu_event");
    public static final ResourceLocation MOOD_NEU_SPECIAL = Noellesroles.id("hud/mood_neu_special");
    public static final ResourceLocation MOOD_VIG = Noellesroles.id("hud/mood_vig");
    // 小丑图标 (来自 noellesroles 资源包)
    public static final ResourceLocation MOOD_JESTER = Noellesroles.id("hud/mood_jester");
    // 好人方中立职业使用的心情图标 (来自 noellesroles 资源包)
    public static final ResourceLocation MOOD_GOOD_NEU = Noellesroles.id("hud/mood_good_neu");
    /**
     * 拥有专属心情旗帜的职业 id（独立胜利中立，与 U 键「独立胜利中立」分类一致）。
     * 末尾两个是强制绑定的恋人职业，共用一面从中间撕开的旗帜（各持其半）。
     * 未收录的独立中立职业会回退到通用的 {@link #MOOD_NEU} 中立阵营旗帜。
     */
    private static final Set<String> ROLE_MOOD_FLAG_IDS = Set.of(
            "loose_end", "super_loose_end", "ghost_loose_end", "dirt_id", "rabbit_wansui",
            "gambler", "thief", "candlebearer", "daywalker", "arsonist", "recorder",
            "licensed_villain", "wayfarer", "nianshou", "saigyouji_yuyuko", "furandoru",
            "anatman", "asatya", "cuckoo", "pelican", "godfather", "mafioso", "janitor",
            "nutritionist", "parasol", "raven", "doomed_sinner", "lin_family", "amon",
            "reasoner", "dummy_bird", "pumpkin_spirit", "roulette_devil", "leader",
            "bee_queen", "bee_wasp", "bee_worker",
            "huziwara_no_mokou", "houraisan_kaguya");
    public static final Map<SREPlayerTaskComponent.Task, TaskRenderer> renderers = new HashMap<>();
    // 预分配的列表，避免每帧创建新对象
    private static final List<SREPlayerTaskComponent.Task> toRemoveList = new ArrayList<>();
    // 预计算的颜色常量
    private static final int KILLER_BAR_COLOR = Mth.hsvToRgb(0F, 1.0F, 0.6F);
    private static final int PSYCHO_COLOR = Mth.hsvToRgb(0F, 1.0F, 0.5F);
    /**
     * 心情条的固定长度（像素）。
     * <p>
     * 心情条长度曾绑定任务文本宽度（{@code moodTextWidth - 8}），导致任务名短时心情条很短、
     * 任务名长时心情条很长。现改为固定长度，心情值只决定填充比例。
     */
    public static final float MOOD_BAR_WIDTH = 120f;
    public static Random random = new Random();
    public static float arrowProgress = 1f;
    public static float moodRender = 0f;
    /** 心情条填充比例（= mood / 心情上限，夹取到 0~1），默认上限 1.0 时与 moodRender 等价。 */
    public static float moodRatio = 0f;
    public static float moodOffset = 0f;
    public static float moodAlpha = 0f;
    private static int hudBottom = 6;

    /** 本次心情/任务 HUD 的局部下边界，不含用户配置的整体偏移。 */
    public static int getHudBottom() {
        return hudBottom;
    }

    @Environment(EnvType.CLIENT)
    public static void renderHud(@NotNull Player player, Font textRenderer, FakeGuiGraphics context,
            DeltaTracker tickCounter) {
        hudBottom = 6;
        SREGameWorldComponent gameWorldComponent = SREClient.gameComponent;
        if (gameWorldComponent == null || !gameWorldComponent.isRunning() || !SREClient.isPlayerAliveAndInSurvival()
                || !gameWorldComponent.getGameMode().hasMood())
            return;
        
        // 因为renderHud只在每tick执行一次，使用固定delta值（1.0f）代替partialTick
        // partialTick在逐帧渲染时是0-1的连续值，但每tick调用时会不连续
        float delta = 1.0f;
        
        SREPlayerMoodComponent component = SREPlayerMoodComponent.KEY.get(player);
        float oldMood = moodRender;
        moodRender = Mth.lerp(delta / 4, moodRender, component.getMood());
        float moodMax = Math.max(1f, component.getMoodMax());
        moodRatio = Mth.clamp(moodRender / moodMax, 0f, 1f);
        moodAlpha = Mth.lerp(delta / 8, moodAlpha, renderers.isEmpty() ? 0f : 1f);
        
        SREPlayerPsychoComponent psycho = SREPlayerPsychoComponent.KEY.get(player);
        if (psycho.getPsychoTicks() > 0) {
            renderPsycho(player, textRenderer, context, psycho);
            hudBottom = 23;
            return;
        }
        
        // 处理任务渲染器
        Map<SREPlayerTaskComponent.Task, SREPlayerTaskComponent.TrainTask> tasks = component.getTasks();
        for (var task : tasks.keySet()) {
            if (!renderers.containsKey(task)) {
                for (TaskRenderer renderer : renderers.values())
                    renderer.index++;
                renderers.put(task, new TaskRenderer());
            }
        }
        
        // 使用预分配的列表
        toRemoveList.clear();
        for (var taskType : SREPlayerTaskComponent.Task.values()) {
            TaskRenderer task = renderers.get(taskType);
            if (task != null) {
                task.present = false;
                if (task.tick(tasks.get(taskType), delta))
                    toRemoveList.add(taskType);
            }
        }
        for (int i = 0; i < toRemoveList.size(); i++) {
            renderers.remove(toRemoveList.get(i));
        }
        
        // 预计算白色常量
        int whiteColor = Mth.color(1f, 1f, 1f);
        boolean flowHighlight = FlowStateShader.INSTANCE.getFlowIntensity() > 0.05f;
        TaskRenderer maxRenderer = null;
        for (Map.Entry<SREPlayerTaskComponent.Task, TaskRenderer> entry : renderers.entrySet()) {
            TaskRenderer renderer = entry.getValue();
            context.pose().pushPose();
            context.pose().translate(0, 10 * renderer.offset, 0);
            int alpha = (int) (renderer.alpha * 255);
            if (flowHighlight) {
                context.drawString(textRenderer, renderer.text, 22, 6,
                        0xFFFFFF | (alpha << 24), true);
            } else {
                context.drawString(textRenderer, renderer.text, 22, 6,
                        whiteColor | (alpha << 24), false);
            }
            context.pose().popPose();
            hudBottom = Math.max(hudBottom, Mth.ceil(6 + 10 * renderer.offset + textRenderer.lineHeight));
            if (maxRenderer == null || renderer.offset > maxRenderer.offset)
                maxRenderer = renderer;
        }
        
        if (maxRenderer != null) {
            moodOffset = Mth.lerp(delta / 8, moodOffset, maxRenderer.offset);
        }

        SRERole role = gameWorldComponent.getRole(player);
        if (role != null) {
            if (role.getMoodType() == SRERole.MoodType.FAKE) {
                renderKiller(textRenderer, context, role.getMoodColor(), role);
            } else if (role.getMoodType() == SRERole.MoodType.REAL) {
                renderCivilian(textRenderer, context, oldMood, role.getMoodColor(), role);
            }
            if (role.getMoodType() == SRERole.MoodType.FAKE || role.getMoodType() == SRERole.MoodType.REAL) {
                hudBottom = Math.max(hudBottom, Mth.ceil(Math.max(23 + 3 * moodOffset,
                        9 + textRenderer.lineHeight + 10 * moodOffset)));
            }
        }
        arrowProgress = Mth.lerp(delta / 8, arrowProgress, 0f);
    }

    /**
     * 解析职业通过 {@link SRERole#setCustomMoodFlag(String)} 指定的旗帜路径。
     * 既接受图集 sprite id，也接受完整 PNG 纹理路径；解析失败时返回 {@code null} 回退阵营旗帜。
     */
    private static ResourceLocation getCustomMoodFlag(SRERole role, boolean fullTexture) {
        if (role == null)
            return null;
        String flag = role.getCustomMoodFlag();
        if (flag == null || flag.isBlank())
            return null;
        ResourceLocation id = ResourceLocation.tryParse(flag.trim());
        if (id == null)
            return null;
        String path = id.getPath();
        String spritePrefix = "textures/gui/sprites/";
        if (fullTexture) {
            if (!path.endsWith(".png"))
                path = path + ".png";
            if (!path.startsWith(spritePrefix))
                path = spritePrefix + path;
        } else {
            if (path.endsWith(".png"))
                path = path.substring(0, path.length() - 4);
            if (path.startsWith(spritePrefix))
                path = path.substring(spritePrefix.length());
        }
        return path.isEmpty() ? null : ResourceLocation.fromNamespaceAndPath(id.getNamespace(), path);
    }

    /**
     * 若该职业拥有专属心情旗帜，返回对应的 sprite 图集 id；否则返回 {@code null} 表示回退阵营图标。
     * 自定义心情旗帜优先于内置职业白名单；未收录的独立中立职业继续走 {@link #MOOD_NEU}。
     */
    private static ResourceLocation getRoleMoodIcon(SRERole role) {
        ResourceLocation custom = getCustomMoodFlag(role, false);
        if (custom != null)
            return custom;
        if (role == null || role.identifier() == null)
            return null;
        String path = role.identifier().getPath();
        if (!ROLE_MOOD_FLAG_IDS.contains(path))
            return null;
        return Noellesroles.id("hud/mood_" + path);
    }

    /**
     * 若该职业拥有专属心情旗帜，返回可直接用于 {@code GuiGraphics#blit} 的完整纹理路径；否则返回 {@code null}。
     */
    private static ResourceLocation getRoleMoodTexture(SRERole role) {
        ResourceLocation custom = getCustomMoodFlag(role, true);
        if (custom != null)
            return custom;
        if (role == null || role.identifier() == null)
            return null;
        String path = role.identifier().getPath();
        if (!ROLE_MOOD_FLAG_IDS.contains(path))
            return null;
        return Noellesroles.id("textures/gui/sprites/hud/mood_" + path + ".png");
    }

    /**
     * 严格按照权威阵营枚举 {@link RoleTeam} 选择心情图标，与职业是假心情还是真心情无关。
     * 拥有专属心情旗帜的独立胜利中立职业优先使用自己的旗帜。
     * 注意判定顺序：必须先判断各「中立子类型」，再判断 {@link RoleTeam#CIVILIAN}，
     * 因为好人方中立（NEUTRAL_INNOCENT）同样满足 isInnocent()，会被 CIVILIAN 误命中。
     */
    public static ResourceLocation getMoodIconByTeam(SRERole role) {
        ResourceLocation roleIcon = getRoleMoodIcon(role);
        if (roleIcon != null)
            return roleIcon;
        if (RoleTeam.SHERIFF.matches(role)) {
            return MOOD_VIG;
        }
        if (RoleTeam.KILLER.matches(role)) {
            return MOOD_KILLER;
        }
        if (RoleTeam.NEUTRAL_INNOCENT.matches(role)) {
            // 好人方中立职业
            return MOOD_GOOD_NEU;
        }
        if (RoleTeam.NEUTRAL_KILLER.matches(role)) {
            return MOOD_JESTER;
        }
        if (RoleTeam.NEUTRAL_SPECIAL.matches(role)) {
            // 特殊中立
            return MOOD_NEU_SPECIAL;
        }
        if (RoleTeam.NEUTRAL_EVENT.matches(role)) {
            // 事件中立
            return MOOD_NEU_EVENT;
        }
        if (RoleTeam.CIVILIAN.matches(role)) {
            return MOOD_HAPPY;
        }
        if (RoleTeam.NEUTRAL.matches(role)) {
            return MOOD_NEU;
        }
        // 不属于任何已知阵营时的兜底
        return MOOD_HAPPY;
    }

    /**
     * 与 {@link #getMoodIconByTeam} 判定逻辑完全一致（严格按 {@link RoleTeam} 阵营），
     * 但返回可直接用于 {@code GuiGraphics#blit} 的「完整纹理路径」（而非图集精灵位置）。
     * 供 U 键介绍等使用 blit 直接贴图的界面调用。
     */
    public static ResourceLocation getMoodTextureByTeam(SRERole role) {
        ResourceLocation roleTexture = getRoleMoodTexture(role);
        if (roleTexture != null)
            return roleTexture;
        if (RoleTeam.SHERIFF.matches(role)) {
            return Noellesroles.id("textures/gui/sprites/hud/mood_vig.png");
        }
        if (RoleTeam.KILLER.matches(role)) {
            return SRE.watheId("textures/gui/sprites/hud/mood_killer.png");
        }
        if (RoleTeam.NEUTRAL_INNOCENT.matches(role)) {
            // 好人方中立职业
            return Noellesroles.id("textures/gui/sprites/hud/mood_good_neu.png");
        }
        if (RoleTeam.NEUTRAL_KILLER.matches(role)) {
            return Noellesroles.id("textures/gui/sprites/hud/mood_jester.png");
        }
        if (RoleTeam.NEUTRAL_SPECIAL.matches(role)) {
            // 特殊中立
            return Noellesroles.id("textures/gui/sprites/hud/mood_neu_special.png");
        }
        if (RoleTeam.NEUTRAL_EVENT.matches(role)) {
            // 事件中立
            return Noellesroles.id("textures/gui/sprites/hud/mood_neu_event.png");
        }
        if (RoleTeam.CIVILIAN.matches(role)) {
            return SRE.watheId("textures/gui/sprites/hud/mood_happy.png");
        }
        if (RoleTeam.NEUTRAL.matches(role)) {
            return Noellesroles.id("textures/gui/sprites/hud/mood_neu.png");
        }
        // 不属于任何已知阵营时的兜底
        return SRE.watheId("textures/gui/sprites/hud/mood_happy.png");
    }

    private static void renderCivilian(@NotNull Font textRenderer, @NotNull FakeGuiGraphics context, float prevMood, int color, SRERole role) {
        context.pose().pushPose();
        context.pose().translate(0, 3 * moodOffset, 0);
        
        // 根据阵营选择心情图标（严格按照 RoleTeam，与真假心情无关）
        ResourceLocation mood = getMoodIconByTeam(role);
        
        if (moodRender < GameConstants.DEPRESSIVE_MOOD_THRESHOLD) {
            mood = MOOD_DEPRESSIVE;
        } else if (moodRender < GameConstants.MID_MOOD_THRESHOLD) {
            mood = MOOD_MID;
        }
        if (arrowProgress < 0.1f) {
            if (prevMood >= GameConstants.DEPRESSIVE_MOOD_THRESHOLD
                    && moodRender < GameConstants.DEPRESSIVE_MOOD_THRESHOLD) {
                arrowProgress = -1f;
            } else if (prevMood >= GameConstants.MID_MOOD_THRESHOLD && moodRender < GameConstants.MID_MOOD_THRESHOLD) {
                arrowProgress = -1f;
            }
        }
        if (moodRender < 0)
            moodRender = 0;
        
        context.blitSprite(mood, 5, 6, 14, 17);
        if (Math.abs(arrowProgress) > 0.01f) {
            boolean up = arrowProgress > 0;
            ResourceLocation arrow = up ? ARROW_UP : ARROW_DOWN;
            context.pose().pushPose();
            if (!up)
                context.pose().translate(0, 4, 0);
            context.pose().translate(0, arrowProgress * 4, 0);
            context.blit(7, 6, 0, 10, 13, context.getDefaultGuiGraphics().sprites.getSprite(arrow), 1f, 1f, 1f,
                    (float) Math.sin(Math.abs(arrowProgress) * Math.PI));
            context.pose().popPose();
        }
        context.pose().popPose();
        int barX = 26;
        int barY = Math.round(8 + textRenderer.lineHeight + 10 * moodOffset);
        int trackAlpha = (int) (moodAlpha * 170);
        int borderAlpha = (int) (moodAlpha * 200);
        if (trackAlpha > 3) {
            int fullW = Math.round(MOOD_BAR_WIDTH);
            context.fill(barX - 1, barY - 1, barX + fullW + 1, barY + 3,
                    (borderAlpha << 24) | (io.wifi.starrailexpress.client.ui.SRETheme.BORDER & 0x00FFFFFF));
            context.fill(barX, barY, barX + fullW, barY + 2, (trackAlpha << 24) | 0x101012);
        }
        int fillW = Math.round(MOOD_BAR_WIDTH * Mth.clamp(moodRender, 0f, 1f));
        if (fillW > 0) {
            int finalColor = (color & 0x00FFFFFF) | ((int) (moodAlpha * 255) << 24);
            context.fill(barX, barY, barX + fillW, barY + 2, finalColor);
        }
    }

    private static void renderKiller(@NotNull Font textRenderer, @NotNull FakeGuiGraphics context, int color, SRERole role) {
        if (io.wifi.starrailexpress.event.client.ClientGameplayEvents.KILLER_MOOD_RENDER.invoker()
                .render(textRenderer, context, color, role)) {
            return;
        }
        if (moodRender < 0)
            moodRender = 0;
        
        // 根据阵营选择心情图标（严格按照 RoleTeam，与真假心情无关）
        ResourceLocation moodIcon = getMoodIconByTeam(role);
        
        context.pose().pushPose();
        context.pose().translate(0, 3 * moodOffset, 0);
        context.blitSprite(moodIcon, 5, 6, 14, 17);
        context.pose().popPose();
        int barX = 26;
        int barY = Math.round(8 + textRenderer.lineHeight + 10 * moodOffset);
        int trackAlpha = (int) (moodAlpha * 170);
        int borderAlpha = (int) (moodAlpha * 200);
        if (trackAlpha > 3) {
            int fullW = Math.round(MOOD_BAR_WIDTH);
            context.fill(barX - 1, barY - 1, barX + fullW + 1, barY + 3,
                    (borderAlpha << 24) | (io.wifi.starrailexpress.client.ui.SRETheme.BORDER & 0x00FFFFFF));
            context.fill(barX, barY, barX + fullW, barY + 2, (trackAlpha << 24) | 0x101012);
        }
        int fillW = Math.round(MOOD_BAR_WIDTH * Mth.clamp(moodRender, 0f, 1f));
        if (fillW > 0) {
            int baseColor = color != 0 ? color : KILLER_BAR_COLOR;
            int finalColor = (baseColor & 0x00FFFFFF) | ((int) (moodAlpha * 255) << 24);
            context.fill(barX, barY, barX + fillW, barY + 2, finalColor);
        }
    }

    private static void renderPsycho(@NotNull Player player, @NotNull Font renderer, @NotNull FakeGuiGraphics context,
            SREPlayerPsychoComponent component) {
        MutableComponent text = Component.translatable("game.psycho_mode.text").withColor(PSYCHO_COLOR);
        int width = renderer.width(text);
        
        // 使用 player.tickCount 作为种子，保持随机性但避免 System.currentTimeMillis()
        long seed = player.tickCount * 31L;
        random.setSeed(seed);

        context.pose().pushPose();
        context.pose().translate(random.nextGaussian() / 3, random.nextGaussian() / 3, 0);
        context.enableScissor(22, 6, 180, 23);
        
        // 每tick执行，直接使用tickCount，不需要加delta插值
        float value = 1 - (player.tickCount / 64f) % 1;
        int colorWithAlpha = PSYCHO_COLOR | (255 << 24);
        for (int i = -1; i <= 3; i++) {
            context.pose().pushPose();
            context.pose().translate(value * (width + 4), 6, 0);
            context.drawString(renderer, text, i * (width + 4), 0, colorWithAlpha, false);
            context.pose().popPose();
        }
        context.disableScissor();
        context.pose().popPose();

        context.pose().pushPose();
        context.pose().translate(random.nextGaussian() / 3, random.nextGaussian() / 3, 0);
        context.pose().pushPose();
        context.pose().translate(26, 8 + renderer.lineHeight, 0);
        // 每tick执行，直接使用psychoTicks，不需要减delta插值
        float duration = Math.max(1f, component.getPsychoTicks()) / GameConstants.getPsychoTimer();
        context.pose().scale(150 * duration, 1, 1);
        context.fill(0, 0, 1, 1, PSYCHO_COLOR | ((int) (0.9f * 255) << 24));
        context.pose().popPose();
        context.pose().popPose();

        context.pose().pushPose();
        context.pose().translate(random.nextGaussian() / 3, random.nextGaussian() / 3, 0);
        
        // 预获取常量，减少循环内方法调用
        int psychoArmour = GameConstants.getPsychoModeArmour();
        ResourceLocation moodSprite = component.armour == psychoArmour ? MOOD_PSYCHO : MOOD_PSYCHO_HIT;
        
        for (int i = 1; i <= 12; i++) {
            if ((player.tickCount - i) % 2 != 0)
                continue;
            
            int tick = (player.tickCount - i) * 40;
            random.setSeed(tick);
            
            float alpha = (12 - i) / 12f;
            context.pose().pushPose();
            float moodScale = 0.2f + (psychoArmour - component.armour) * 0.8f;
            float eyeScale = 0.8f;
            context.pose().translate(
                    (random.nextFloat() - random.nextFloat()) * moodScale * i,
                    (random.nextFloat() - random.nextFloat()) * moodScale * i, -i * 3);
            context.blit(5, 6, 0, 14, 17, context.getDefaultGuiGraphics().sprites.getSprite(moodSprite), 1f, 1f, 1f, alpha);
            context.pose().translate(
                    (random.nextFloat() - random.nextFloat()) * eyeScale * i,
                    (random.nextFloat() - random.nextFloat()) * eyeScale * i, 1);
            context.blit(5, 6, 0, 14, 17, context.getDefaultGuiGraphics().sprites.getSprite(MOOD_PSYCHO_EYES), 1f, 1f, 1f, alpha);
            context.pose().popPose();
        }
        context.pose().popPose();
    }

    public static class TaskRenderer {
        public int index = 0;
        public float offset = -1f;
        public float alpha = 0.075f;
        public boolean present = false;
        public Component text = Component.empty();

        public boolean tick(SREPlayerTaskComponent.TrainTask present, float delta) {
            if (present != null) {
                Component taskNameComponent;
                if (present.getType() == SREPlayerTaskComponent.Task.CUSTOM) {
                    taskNameComponent = Component.literal(present.getName());
                } else {
                    taskNameComponent = Component.translatable("task." + present.getName());
                }
                this.text = Component.translatable("task." + (SREClient.isKiller() ? "fake" : "feel"))
                        .append(taskNameComponent);
            }
            this.present = present != null;
            this.alpha = Mth.lerp(delta / 4, this.alpha, present != null ? 1f : 0f);
            this.offset = Mth.lerp(delta / 8, this.offset, this.index);
            return this.alpha < 0.075f || (((int) (this.alpha * 255.0f) << 24) & -67108864) == 0;
        }
    }
}
