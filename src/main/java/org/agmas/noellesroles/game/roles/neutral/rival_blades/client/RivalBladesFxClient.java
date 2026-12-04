package org.agmas.noellesroles.game.roles.neutral.rival_blades.client;

import io.wifi.starrailexpress.api.data.RoleData;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.agmas.noellesroles.game.roles.neutral.rival_blades.RivalBladeFx;
import org.agmas.noellesroles.packet.RivalBladeFxS2CPacket;
import org.agmas.noellesroles.role_data.neutral.RivalBladesRoleData;

import java.util.UUID;

/**
 * 「对立双刀」对决演出与战斗反馈的客户端表现层。
 *
 * <ul>
 *   <li>开场演出：配合服务端的连续运镜，在视野拉高时逐字弹出「战 / 斗 / 开 / 始」四个红字，
 *       末段震屏并压黑画面，镜头回到本人视角后画面再逐渐亮起；</li>
 *   <li>战斗反馈：命中 / 受击 / 振刀 / 破盾各自给出不同的震屏、屏幕边缘染色与十字准星冲击；</li>
 *   <li>决胜演出：死者方向爆散粒子、胜者方向金色光柱，中央打出生死判词并以缓慢黑场收束。</li>
 * </ul>
 *
 * <p>所有表现都由 {@link RivalBladeFxS2CPacket} 的一次事件驱动，形状与时长在本地按 tick 推进，
 * 因此与本地摄像机严格同步，也不会给网络增加逐颗粒子的负担。</p>
 */
public final class RivalBladesFxClient {
    private RivalBladesFxClient() {
    }

    /** 入场演出状态：{@code ticks} 从服务端同步信号开始累加。 */
    private static boolean introActive = false;
    private static int introTicks = 0;
    private static int introDuration = RivalBladeFx.INTRO_DURATION_TICKS;
    /** 「战斗开始」全部字弹出后，压黑画面的进度 0~1。 */
    private static float introBlack = 0.0F;
    /** 震屏脉冲：入场震屏与战斗震屏共用累加器。 */
    private static int introShakeTicks = 0;

    // 受击 / 振刀的画面反馈颜色统一走 RedScreenRenderer（与护盾破损同一套屏幕边缘渐变）

    /** 决胜演出：剩余 tick 与胜者颜色。 */
    private static int victoryTicks = 0;
    private static int victoryColor = 0xFFFFFFFF;
    private static @Nullable UUID victoryWinner = null;
    private static Vec3 victoryWinnerPos = Vec3.ZERO;

    /** 上次清理时所在的游戏 id，用于开局/换局自动复位。 */
    private static boolean registered = false;

    public static void register() {
        registered = true;
    }

    public static void reset() {
        introActive = false;
        introTicks = 0;
        introBlack = 0.0F;
        introShakeTicks = 0;
        victoryTicks = 0;
        victoryWinner = null;
        victoryWinnerPos = Vec3.ZERO;
    }

    // ==================== 事件入口 ====================

    public static void apply(RivalBladeFxS2CPacket packet) {
        if (!registered) {
            register();
        }
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer self = mc.player;
        if (self == null || mc.level == null) {
            return;
        }
        int type = packet.eventType();
        float strength = Mth.clamp(packet.strength(), 0.0F, 1.5F);
        // 屏幕抖动只属于对决双方：非当事人的观众只保留世界内的刀光 / 粒子与播报，
        // 否则一次拼刀会把整车厢所有人的镜头一起晃。
        boolean duelist = isLocalDuelist(self);
        switch (type) {
            case RivalBladeFxS2CPacket.EVENT_INTRO_CUE -> beginIntro((int) packet.strength(), packet.arg());
            case RivalBladeFxS2CPacket.EVENT_HIT -> {
                if (self.getUUID().equals(packet.actorId())) {
                    hitFeedback(strength);
                }
            }
            case RivalBladeFxS2CPacket.EVENT_HURT -> hurtFeedback(strength, false, duelist);
            case RivalBladeFxS2CPacket.EVENT_SHIELD_BREAK -> hurtFeedback(strength, true, duelist);
            case RivalBladeFxS2CPacket.EVENT_PARRY -> parryFeedback(packet, strength, duelist);
            case RivalBladeFxS2CPacket.EVENT_VICTORY -> beginVictory(packet, duelist);
            case RivalBladeFxS2CPacket.EVENT_WINNER_FIREWORK -> winnerFirework(packet);
            default -> {
            }
        }
    }

    /** 本地玩家是否为本局的双刀当事人（只有他们会进入对决阶段）。 */
    private static boolean isLocalDuelist(LocalPlayer self) {
        RivalBladesRoleData data = RoleData.getNullable(RivalBladesRoleData.class, self);
        return data != null && data.phase == RivalBladesRoleData.Phase.DUELING;
    }

    // ==================== 开场演出 ====================

    private static void beginIntro(int startTick, int duration) {
        introActive = true;
        introTicks = Math.max(0, startTick);
        introDuration = duration > 0 ? duration : RivalBladeFx.INTRO_DURATION_TICKS;
        introBlack = 0.0F;
        introShakeTicks = 0;
        victoryTicks = 0;
    }

    // ==================== 战斗反馈 ====================

    /** 打出去：轻微顿帧 + 短促准星冲击，反馈克制，避免影响连招手感。 */
    private static void hitFeedback(float strength) {
        RivalBladesClientState.triggerShake(0.14F + 0.22F * strength, 140L, false);
        RivalBladesHud.punchCrosshair(0.35F + 0.45F * strength);
    }

    /** 挨打：护盾破损同款屏幕边缘红晕 + 更强的震屏，破盾时颜色偏橙且更久。 */
    private static void hurtFeedback(float strength, boolean shieldBroken, boolean duelist) {
        if (duelist) {
            float base = shieldBroken ? 0.62F : 0.34F;
            RivalBladesClientState.triggerShake(base + 0.30F * strength, shieldBroken ? 300L : 220L, false);
            RivalBladesHud.punchCrosshair(shieldBroken ? 1.25F : 0.85F);
        }
        ScreenEdgeFeedback.flash(
                shieldBroken ? 0xFFB347 : 0xFF4D4D,
                shieldBroken ? 620L : 360L,
                shieldBroken ? 0.95F : 0.62F);
    }

    /** 振刀：最强的一档震屏（带水平扭转）+ 火花定格 + 屏幕边缘白晕。 */
    private static void parryFeedback(RivalBladeFxS2CPacket packet, float strength, boolean duelist) {
        if (duelist) {
            RivalBladesClientState.triggerShake(0.45F + 0.55F * strength, 320L, true);
            RivalBladesHud.punchCrosshair(1.4F);
        }
        ScreenEdgeFeedback.flash(0xFFF3B0, 420L, 0.85F);
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        Vec3 origin = new Vec3(packet.ox(), packet.oy(), packet.oz());
        if (mc.player == null || mc.player.position().distanceToSqr(origin) > 40.0D * 40.0D) {
            return;
        }
        // 本地摆一圈火花环，不额外发粒子包
        for (int i = 0; i < 16; i++) {
            double angle = Math.PI * 2.0D * i / 16.0D;
            double dx = Math.cos(angle) * 0.55D;
            double dy = Math.sin(angle) * 0.55D;
            mc.level.addParticle(ParticleTypes.ELECTRIC_SPARK,
                    origin.x + dx, origin.y + dy, origin.z, 0.0D, 0.0D, 0.0D);
            if (i % 2 == 0) {
                mc.level.addParticle(ParticleTypes.END_ROD,
                        origin.x + dx * 0.6D, origin.y + dy * 0.6D, origin.z, 0.0D, 0.02D, 0.0D);
            }
        }
    }


    // ==================== 决胜演出 ====================

    /** 决胜：只有当事人震屏与压黑，观众只看到“谁赢了”的判词与金色边缘光。 */
    private static void beginVictory(RivalBladeFxS2CPacket packet, boolean duelist) {
        victoryTicks = 110;
        victoryColor = packet.arg();
        victoryWinner = packet.actorId();
        victoryWinnerPos = new Vec3(packet.dx(), packet.dy(), packet.dz());
        introActive = false;
        introBlack = 0.0F;
        if (duelist) {
            RivalBladesClientState.triggerShake(0.9F, 520L, true);
            RivalBladesClientState.fadeToBlack(0.55F);
            RivalBladesHud.punchCrosshair(1.6F);
        }
        ScreenEdgeFeedback.flash(0xFFD166, 900L, 0.9F);
    }

    /** 胜者身边的礼花：在胜者位置摆一圈彩色火花 + 光柱。 */
    private static void winnerFirework(RivalBladeFxS2CPacket packet) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        Vec3 center = new Vec3(packet.ox(), packet.oy(), packet.oz());
        for (int i = 0; i < 28; i++) {
            double angle = Math.PI * 2.0D * i / 28.0D;
            double radius = 0.9D + (i % 4) * 0.25D;
            double x = center.x + Math.cos(angle) * radius;
            double z = center.z + Math.sin(angle) * radius;
            mc.level.addParticle(ParticleTypes.FIREWORK, x, center.y + 0.4D, z,
                    Math.cos(angle) * 0.05D, 0.16D, Math.sin(angle) * 0.05D);
            mc.level.addParticle(ParticleTypes.END_ROD, x, center.y + 1.2D + (i % 3) * 0.3D, z,
                    0.0D, 0.10D, 0.0D);
        }
        for (int i = 0; i < 12; i++) {
            mc.level.addParticle(ParticleTypes.TOTEM_OF_UNDYING,
                    center.x, center.y + 0.4D + i * 0.22D, center.z, 0.0D, 0.05D, 0.0D);
        }
    }

    // ==================== 逐 tick 推进 ====================

    public static void tick(Minecraft mc) {
        if (victoryTicks > 0) {
            victoryTicks--;
        }
        if (!introActive) {
            RivalBladesClientState.tickFadeBlack(0.05F);
            return;
        }
        introTicks++;
        int shakeTick = RivalBladeFx.INTRO_SHAKE_TICK;
        if (introTicks == shakeTick) {
            // 震屏一下：入场演出的高潮
            RivalBladesClientState.triggerShake(1.15F, 460L, true);
            introShakeTicks = 20;
            if (mc.player != null) {
                mc.player.playSound(net.minecraft.sounds.SoundEvents.WITHER_BREAK_BLOCK, 1.4F, 0.72F);
                mc.player.playSound(net.minecraft.sounds.SoundEvents.ANVIL_LAND, 1.2F, 0.9F);
            }
        }
        if (introShakeTicks > 0) {
            introShakeTicks--;
        }
        // 震屏后画面转黑，镜头回到本人视角前后保持黑场，再慢慢亮起
        int blackStart = shakeTick + 2;
        if (introTicks >= blackStart && introTicks < blackStart + 22) {
            introBlack = Math.min(1.0F, introBlack + 0.18F);
        } else if (introTicks >= introDuration - 26) {
            introBlack = Math.max(0.0F, introBlack - 0.055F);
        }
        if (mc.player != null) {
            RivalBladesClientState.fadeToBlack(introBlack);
        }
        if (introTicks >= introDuration + 26) {
            introActive = false;
            introBlack = 0.0F;
        }
        RivalBladesClientState.tickFadeBlack(0.05F);
    }

    // ==================== 渲染 ====================

    /** 由 HUD 回调调用：黑幕、打字红字、屏幕边缘染色与胜负判词。 */
    public static void render(GuiGraphics graphics, float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        int width = graphics.guiWidth();
        int height = graphics.guiHeight();

        // 屏幕边缘反馈（受击 / 振刀 / 破盾 / 决胜）统一走护盾破损同款的 RedScreenRenderer，
        // 不再自己画矩形渐变蒙版。

        // 开场：四字逐字弹出
        if (introActive) {
            renderIntroText(graphics, mc.font, width, height, partialTick);
        }

        // 决胜判词
        if (victoryTicks > 0) {
            renderVictoryText(graphics, mc.font, width, height);
        }

        // 黑幕统一在这里绘制，保证压在所有演出之上
        float black = Math.max(RivalBladesClientState.fadeBlack(), introBlack * 0.98F);
        if (black > 0.002F) {
            int alpha = (int) (Mth.clamp(black, 0.0F, 1.0F) * 255.0F);
            graphics.fill(0, 0, width, height, alpha << 24);
        }
    }

    private static void renderIntroText(GuiGraphics graphics, Font font, int width, int height, float partialTick) {
        String[] glyphs = {
                Component.translatable("hud.noellesroles.rival_blades.intro_char_1").getString(),
                Component.translatable("hud.noellesroles.rival_blades.intro_char_2").getString(),
                Component.translatable("hud.noellesroles.rival_blades.intro_char_3").getString(),
                Component.translatable("hud.noellesroles.rival_blades.intro_char_4").getString()};
        int[] appearTicks = {
                RivalBladeFx.INTRO_TEXT_FIRST_TICK,
                RivalBladeFx.INTRO_TEXT_SECOND_TICK,
                RivalBladeFx.INTRO_TEXT_THIRD_TICK,
                RivalBladeFx.INTRO_TEXT_FOURTH_TICK};

        float time = introTicks + Mth.clamp(partialTick, 0.0F, 1.0F);
        // 四字等距排开，越靠后的字弹出时整体略微放大并向上收束
        float totalScale = 3.2F;
        int spacing = (int) (width * 0.135F);
        int centerX = width / 2;
        int baseY = height / 2 - 26;
        for (int i = 0; i < glyphs.length; i++) {
            float appear = appearTicks[i];
            if (time < appear) {
                continue;
            }
            float p = Mth.clamp((time - appear) / 12.0F, 0.0F, 1.0F);
            // overshoot 弹入：0 → 1.25 → 1
            float pop = p < 0.6F ? (p / 0.6F) * 1.28F : 1.28F - (p - 0.6F) / 0.4F * 0.28F;
            float alpha = Mth.clamp((time - appear) / 6.0F, 0.0F, 1.0F);
            // 冲击：每个字出现瞬间抖一下
            float jitter = p < 0.35F ? (float) Math.sin((time - appear) * 2.4F) * 3.0F : 0.0F;
            float scale = totalScale * Math.max(0.2F, pop);
            int cx = centerX + (i - glyphs.length / 2) * spacing + (int) jitter;
            int cy = baseY;

            graphics.pose().pushPose();
            graphics.pose().translate(cx, cy, 0.0F);
            graphics.pose().scale(scale, scale, 1.0F);
            int color = ((int) (alpha * 255.0F) << 24) | 0xD8001A;
            graphics.drawString(font, glyphs[i], -font.width(glyphs[i]) / 2, -font.lineHeight / 2, color, true);
            graphics.pose().popPose();
        }

        // 底部副标题：一声低吼般的提示
        if (time >= appearTicks[3]) {
            float alpha = Mth.clamp((time - appearTicks[3]) / 10.0F, 0.0F, 1.0F);
            Component subtitle = Component.translatable("hud.noellesroles.rival_blades.battle_start")
                    .withStyle(ChatFormatting.RED, ChatFormatting.BOLD);
            int color = ((int) (alpha * 220.0F) << 24) | 0xFF5544;
            graphics.drawCenteredString(font, subtitle, centerX, baseY + 44, color);
        }
    }

    private static void renderVictoryText(GuiGraphics graphics, Font font, int width, int height) {
        float progress = 1.0F - (float) victoryTicks / 110.0F;
        float alpha = progress < 0.15F ? progress / 0.15F : Mth.clamp((1.0F - progress) / 0.35F, 0.0F, 1.0F);
        int centerX = width / 2;
        int centerY = height / 2 - 30;
        String name = "";
        Minecraft mc = Minecraft.getInstance();
        if (victoryWinner != null && mc.level != null) {
            var player = mc.level.getPlayerByUUID(victoryWinner);
            if (player != null) {
                name = player.getName().getString();
            }
        }
        Component title = name.isEmpty()
                ? Component.translatable("hud.noellesroles.rival_blades.victory_title_generic")
                : Component.translatable("hud.noellesroles.rival_blades.victory_title", name);
        graphics.pose().pushPose();
        float scale = 2.0F;
        graphics.pose().translate(centerX, centerY, 0.0F);
        graphics.pose().scale(scale, scale, 1.0F);
        int titleColor = ((int) (alpha * 255.0F) << 24) | (victoryColor & 0xFFFFFF);
        graphics.drawString(font, title, -font.width(title) / 2, 0, titleColor, true);
        graphics.pose().popPose();

        Component sub = Component.translatable("hud.noellesroles.rival_blades.victory_subtitle")
                .withStyle(ChatFormatting.WHITE);
        int subColor = ((int) (alpha * 200.0F) << 24) | 0xFFE8B0;
        graphics.drawCenteredString(font, sub, centerX, centerY + 30, subColor);

        if (victoryWinnerPos.lengthSqr() > 0.0D) {
            // 胜者方向提示：屏幕下方箭头般的文字
            graphics.drawCenteredString(font,
                    Component.translatable("hud.noellesroles.rival_blades.victory_fireworks")
                            .withStyle(ChatFormatting.GOLD),
                    centerX, height - 70, ((int) (alpha * 200.0F) << 24) | 0xFFD166);
        }
    }
}
