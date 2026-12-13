package org.agmas.noellesroles.client.fx;
import io.wifi.utils.SreI18n;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.particle.CustomParticleHandlers;
import io.wifi.starrailexpress.client.ui.SRETheme;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import io.wifi.utils.client.betterrender.FakeGuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.client.event.RoleHudRenderCallback;
import org.agmas.noellesroles.client.gunfx.WeaponTrailImmediateDraw;
import org.agmas.noellesroles.packet.OdmScoutInputC2SPacket;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role.vigilante.OdmScoutPhysics;
import org.agmas.noellesroles.role.vigilante.OdmScoutRole;
import org.agmas.noellesroles.role_data.vigilante.OdmScoutRoleData;
import org.joml.Vector3f;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** 微型调查兵客户端特效：3D 发光刀光与钢索渲染、高速气流尾迹、SRE 黄铜 HUD 与操控同步。 */
@Environment(EnvType.CLIENT)
public final class OdmScoutClientFx {
    private static final Vector3f SWITCH_CYAN_COLOR = new Vector3f(0.48F, 0.96F, 0.92F);
    private static final double SLASH_ARC_LIFE_TICKS = 6.5D;
    private static final double RING_LIFE_TICKS = 8.5D;
    private static final int MAX_SLIPSTREAM_POINTS = 10;

    private static final List<SlashArcFx> SLASH_ARCS = new ArrayList<>();
    private static final List<RingFx> RING_EFFECTS = new ArrayList<>();
    private static final Map<UUID, SlipstreamTrail> SLIPSTREAMS = new HashMap<>();
    private static final Map<UUID, SwingParityState> SWING_PARITIES = new HashMap<>();

    private record SlashArcFx(
            Vec3 origin,
            Vec3 forward,
            Vec3 right,
            Vec3 up,
            double radius,
            double sweepRad,
            double tiltA,
            double tiltB,
            boolean doubleCross,
            double bornGameTime,
            double lifeTicks,
            float outerR,
            float outerG,
            float outerB,
            float coreR,
            float coreG,
            float coreB) {
    }

    private record RingFx(
            Vec3 origin,
            double startRadius,
            double endRadius,
            double tilt,
            double spinSpeed,
            boolean doubleRing,
            double bornGameTime,
            double lifeTicks,
            float outerR,
            float outerG,
            float outerB,
            float coreR,
            float coreG,
            float coreB) {
    }

    private record SlipstreamSample(Vec3 left, Vec3 right, long tick, boolean psycho) {
    }

    private static final class SlipstreamTrail {
        final Deque<SlipstreamSample> samples = new ArrayDeque<>(MAX_SLIPSTREAM_POINTS + 1);
        long lastTick;
    }

    private static final class SwingParityState {
        int lastSwingTime;
        int parity;
    }

    private record StatusBadge(String text, int textColor) {
    }

    private static boolean registered;
    private static boolean prevDetach;
    private static boolean prevBoostHold;
    private static boolean prevJumpDown;
    private static int clientAirHopCooldown;
    private static int inputKeepalive;
    private static float displayedGas = OdmScoutPhysics.MAX_GAS;

    private OdmScoutClientFx() {
    }

    public static void register() {
        if (registered) {
            return;
        }
        registered = true;

        CustomParticleHandlers.register(OdmScoutRole.SLASH_FX, OdmScoutClientFx::paintDualSlash);
        CustomParticleHandlers.register(OdmScoutRole.SWITCH_FX, OdmScoutClientFx::paintSwitchBurst);
        CustomParticleHandlers.register(OdmScoutRole.BLADE_DANCE_FX, OdmScoutClientFx::paintBladeDance);

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.level == null || client.isPaused()) {
                if (client.level == null) {
                    clearClientVisualState();
                }
                return;
            }
            tickWorldSmoke(client.level);
            tickLocalControls(client);
        });

        RoleHudRenderCallback.EVENT.register(ModRoles.ODM_SCOUT_ID, OdmScoutClientFx::renderOdmHud);
    }

    /** 记录并返回玩家当前第一人称左键挥斩的奇偶方向（+1 / -1）。 */
    public static int resolveClientSlashSign(Player player) {
        if (!player.swinging) {
            return 1;
        }
        SwingParityState state = SWING_PARITIES.computeIfAbsent(player.getUUID(), id -> new SwingParityState());
        if (player.swingTime < state.lastSwingTime || (player.swingTime == 0 && state.lastSwingTime != 0)) {
            state.parity ^= 1;
        }
        state.lastSwingTime = player.swingTime;
        return state.parity == 0 ? 1 : -1;
    }

    private static void renderOdmHud(FakeGuiGraphics graphics, net.minecraft.client.DeltaTracker deltaTracker) {
        Minecraft client = Minecraft.getInstance();
        Player player = client.player;
        if (player == null || !SREClient.isPlayerAliveAndInSurvival()) {
            return;
        }
        OdmScoutRoleData data = RoleData.getNullable(OdmScoutRoleData.class, player);
        if (data == null) {
            return;
        }

        Font font = client.font;
        int screenWidth = client.getWindow().getGuiScaledWidth();
        int screenHeight = client.getWindow().getGuiScaledHeight();
        int baseY = screenHeight - 80;

        if (data.transformTicks > 0) {
            float progress = 1.0F - Mth.clamp(data.transformTicks / (float) OdmScoutPhysics.TRANSFORM_TICKS, 0.0F, 1.0F);
            int cardW = 136;
            int cardH = 24;
            int x0 = screenWidth / 2 - cardW / 2;
            int y0 = baseY - cardH;

            Component title = Component.translatable(data.transformToMini
                    ? "message.noellesroles.odm_scout.hud_transform_mini"
                    : "message.noellesroles.odm_scout.hud_transform_normal");
            graphics.drawString(font, title, screenWidth / 2 - font.width(title) / 2, y0 + 4, 0xFF99FFE8, true);

            int barW = cardW - 14;
            int barX = x0 + 7;
            int barY = y0 + 15;
            graphics.fill(barX, barY, barX + barW, barY + 4, 0xFF120E0B);
            int fillW = Math.round(barW * progress);
            if (fillW > 0) {
                graphics.fill(barX, barY, barX + fillW, barY + 4, 0xFF56F0D8);
                graphics.fill(barX, barY, barX + fillW, barY + 1, 0xFFAEFFF0);
            }
            return;
        }

        boolean psycho = data.psychoActive || OdmScoutRole.isPsychoActive(player);
        if (!data.miniMode && !psycho) {
            displayedGas = OdmScoutPhysics.MAX_GAS;
            Component label = Component.translatable("message.noellesroles.odm_scout.hud_normal");
            int textW = font.width(label);
            int cardH = 16;
            int y0 = baseY - cardH;
            graphics.drawString(font, label, screenWidth / 2 - textW / 2, y0 + 4, SRETheme.BRASS, true);
            return;
        }

        displayedGas = Mth.lerp(0.25F, displayedGas, Mth.clamp(data.gas, 0.0F, OdmScoutPhysics.MAX_GAS));
        float ratio = Mth.clamp(displayedGas / OdmScoutPhysics.MAX_GAS, 0.0F, 1.0F);
        int pct = Math.round(Mth.clamp(data.gas / OdmScoutPhysics.MAX_GAS, 0.0F, 1.0F) * 100.0F);

        int cardW = 142;
        int cardH = 26;
        int x0 = screenWidth / 2 - cardW / 2;
        int y0 = baseY - cardH;

        String modeText = psycho ? SreI18n.tr("sre.auto.8876b1620223") : (data.grappling ? SreI18n.tr("sre.auto.8e6c3e825831") : SreI18n.tr("sre.auto.26848dc5e13b"));
        int modeColor = psycho ? 0xFFFF8C96 : (data.grappling ? 0xFF9DF2FF : SRETheme.TITLE);
        graphics.drawString(font, modeText, x0 + 6, y0 + 4, modeColor, true);
        if (!psycho && data.miniModeTicks > 0) {
            int seconds = Math.ceilDiv(data.miniModeTicks, 20);
            Component remaining = Component.translatable("message.noellesroles.odm_scout.hud_mini_remaining", seconds);
            graphics.drawString(font, remaining, screenWidth / 2 - font.width(remaining) / 2, y0 + 4,
                    seconds <= 5 ? SRETheme.RED : SRETheme.BRASS_BRIGHT, true);
        }

        if (psycho) {
            int pipStartX = x0 + 6 + font.width(modeText) + 5;
            int pipY = y0 + 6;
            int activeStep = Math.floorMod(data.psychoComboStep, 3);
            for (int i = 0; i < 3; i++) {
                int px = pipStartX + i * 7;
                boolean filledPip = i <= activeStep;
                graphics.fill(px, pipY, px + 5, pipY + 5, 0xFF140B0C);
                graphics.fill(px + 1, pipY + 1, px + 4, pipY + 4,
                        filledPip ? (i == 2 ? 0xFFFFD166 : 0xFFFF5E78) : 0xFF3E2226);
            }
        }

        String pctText = pct + "%";
        int pctColor = ratio < 0.25F ? SRETheme.RED : (data.infiniteGasTicks > 0 ? 0xFF7DF9FF : SRETheme.BODY);
        graphics.drawString(font, pctText, x0 + cardW - 6 - font.width(pctText), y0 + 4, pctColor, true);

        int barW = cardW - 12;
        int barX = x0 + 6;
        int barY = y0 + 16;
        int barH = 5;
        graphics.fill(barX - 1, barY - 1, barX + barW + 1, barY + barH + 1, 0xFF110D0A);
        int fillW = Math.round(barW * ratio);
        int fillColor = psycho ? 0xFFE6536C
                : (data.infiniteGasTicks > 0 ? 0xFF5CEBFF : (ratio < 0.25F ? SRETheme.RED : 0xFF7AD7F0));
        int highlightColor = psycho ? 0xFFFFA8B8
                : (data.infiniteGasTicks > 0 ? 0xFFC9FBFF : (ratio < 0.25F ? 0xFFFFAAAA : 0xFFD9F7FF));
        if (fillW > 0) {
            graphics.fill(barX, barY, barX + fillW, barY + barH, fillColor);
            graphics.fill(barX, barY, barX + fillW, barY + 1, highlightColor);
        }
        for (int q = 1; q <= 3; q++) {
            int tickX = barX + (barW * q) / 4;
            graphics.fill(tickX, barY, tickX + 1, barY + barH, 0x55120E0B);
        }

        List<StatusBadge> badges = new ArrayList<>(4);
        if (data.bladeCooldownTicks > 20) {
            int secs = Math.max(1, Mth.ceil(data.bladeCooldownTicks / 20.0F));
            badges.add(new StatusBadge(
                    Component.translatable("message.noellesroles.odm_scout.hud_kill_cd", String.format("%d", secs)).getString(),
                    0xFFFFA6A2));
        }
        if (data.bladeDanceCooldownTicks > 0) {
            int secs = Math.max(1, Mth.ceil(data.bladeDanceCooldownTicks / 20.0F));
            badges.add(new StatusBadge(
                    Component.translatable("message.noellesroles.odm_scout.hud_dance_cd", String.format("%d", secs)).getString(),
                    0xFFAEDFFF));
        }
        if (data.surgeBuffTicks > 0) {
            int secs = Math.max(1, Math.round(data.surgeBuffTicks / 20.0F));
            badges.add(new StatusBadge(
                    Component.translatable("message.noellesroles.odm_scout.hud_surge_buff", String.format("%d", secs)).getString(),
                    SRETheme.BRASS_BRIGHT));
        }
        if (data.sharpBladeTicks > 0) {
            int secs = Math.max(1, Math.round(data.sharpBladeTicks / 20.0F));
            badges.add(new StatusBadge(
                    Component.translatable("message.noellesroles.odm_scout.hud_sharp_buff", String.format("%d", secs)).getString(),
                    0xFFFFE599));
        }
        if (!badges.isEmpty()) {
            drawStatusRow(graphics, font, screenWidth / 2, y0 - 16, badges);
        }
    }

    private static void drawStatusRow(FakeGuiGraphics graphics, Font font, int centerX, int y, List<StatusBadge> badges) {
        int totalW = 0;
        int gap = 4;
        for (int i = 0; i < badges.size(); i++) {
            totalW += font.width(badges.get(i).text()) + 10;
            if (i + 1 < badges.size()) {
                totalW += gap;
            }
        }
        int curX = centerX - totalW / 2;
        for (StatusBadge badge : badges) {
            int w = font.width(badge.text()) + 10;
            graphics.drawString(font, badge.text(), curX + 5, y + 3, badge.textColor(), true);
            curX += w + gap;
        }
    }

    private static void tickLocalControls(Minecraft client) {
        if (clientAirHopCooldown > 0) {
            clientAirHopCooldown--;
        }
        Player player = client.player;
        if (player == null || !OdmScoutRole.canUseOdmGear(player)) {
            resetControls();
            return;
        }
        OdmScoutRoleData data = RoleData.getNullable(OdmScoutRoleData.class, player);
        if (data == null) {
            resetControls();
            return;
        }
        if (!ClientPlayNetworking.canSend(OdmScoutInputC2SPacket.ID)) {
            return;
        }

        boolean detach = false;
        boolean jumpDown = false;
        if (client.screen == null) {
            detach = client.options.keyShift.isDown();
            jumpDown = client.options.keyJump.isDown();
        }
        boolean boostHold = data.grappling && jumpDown;
        boolean airHop = !data.grappling && !player.onGround() && !player.isInWater()
                && jumpDown && !prevJumpDown && clientAirHopCooldown <= 0
                && !data.justTookOff(player)
                && (data.infiniteGasTicks > 0 || data.gas >= OdmScoutPhysics.AIR_HOP_GAS_COST);
        prevJumpDown = jumpDown;

        if (airHop) {
            clientAirHopCooldown = 10;
            Vec3 look = player.getViewVector(1.0F);
            double flatLen = Math.hypot(look.x, look.z);
            Vec3 flat = flatLen > 1.0E-4D
                    ? new Vec3(look.x / flatLen, 0.0D, look.z / flatLen)
                    : Vec3.ZERO;
            Vec3 cur = player.getDeltaMovement();
            player.setDeltaMovement(cur.x + flat.x * 0.22D, Math.max(cur.y + 0.36D, 0.42D), cur.z + flat.z * 0.22D);
            player.resetFallDistance();
        }

        boolean shouldSend = airHop
                || (data.grappling && (detach != prevDetach || boostHold != prevBoostHold || (++inputKeepalive % 4 == 0)));
        if (shouldSend) {
            prevDetach = detach;
            prevBoostHold = boostHold;
            ClientPlayNetworking.send(new OdmScoutInputC2SPacket(detach, boostHold, airHop));
        }
    }

    private static void resetControls() {
        prevDetach = false;
        prevBoostHold = false;
        prevJumpDown = false;
        clientAirHopCooldown = 0;
        inputKeepalive = 0;
    }

    private static void clearClientVisualState() {
        SLASH_ARCS.clear();
        RING_EFFECTS.clear();
        SLIPSTREAMS.clear();
        SWING_PARITIES.clear();
    }

    private static void tickWorldSmoke(ClientLevel level) {
        long now = level.getGameTime();
        for (Player player : level.players()) {
            if (!OdmScoutRole.isOdmScout(player)) {
                continue;
            }
            OdmScoutRoleData data = RoleData.getNullable(OdmScoutRoleData.class, player);
            if (data == null) {
                continue;
            }
            if (data.transformTicks > 0) {
                double angle = (player.tickCount * 0.7D) % (Math.PI * 2.0D);
                double r = 0.42D;
                Vec3 center = player.position().add(0.0D, player.getBbHeight() * 0.5D, 0.0D);
                level.addParticle(ParticleTypes.CLOUD,
                        center.x + Math.cos(angle) * r, center.y, center.z + Math.sin(angle) * r,
                        0.0D, 0.03D, 0.0D);
                level.addParticle(new DustParticleOptions(SWITCH_CYAN_COLOR, 0.75F),
                        center.x - Math.cos(angle) * r, center.y + 0.08D, center.z - Math.sin(angle) * r,
                        0.0D, 0.02D, 0.0D);
                continue;
            }
            boolean psycho = data.psychoActive || OdmScoutRole.isPsychoActive(player);
            boolean activeMode = data.miniMode || psycho;
            if (!activeMode) {
                continue;
            }
            boolean boostActive = data.boostSmokeTicks > 0 || (data.grappling && data.boostHolding);
            double speedSq = player.getDeltaMovement().lengthSqr();
            if (data.grappling || boostActive || data.bladeDanceTicks > 0 || speedSq > 0.20D) {
                Vec3 hipCenter = player.position().add(0.0D, Math.max(0.18D, player.getBbHeight() * 0.48D), 0.0D);
                double yawRad = Math.toRadians(player.yBodyRot);
                Vec3 right = new Vec3(-Math.cos(yawRad), 0.0D, -Math.sin(yawRad));
                double hipHalf = Math.max(0.14D, player.getBbWidth() * 0.65D);
                SlipstreamTrail trail = SLIPSTREAMS.computeIfAbsent(player.getUUID(), id -> new SlipstreamTrail());
                trail.lastTick = now;
                trail.samples.addLast(new SlipstreamSample(
                        hipCenter.subtract(right.scale(hipHalf)),
                        hipCenter.add(right.scale(hipHalf)),
                        now, psycho));
                while (trail.samples.size() > MAX_SLIPSTREAM_POINTS) {
                    trail.samples.removeFirst();
                }
            }
            if (!data.grappling && !boostActive) {
                continue;
            }
            if (!boostActive && (player.tickCount % 2 != 0)) {
                continue;
            }
            Vec3 back = player.getViewVector(1.0F).scale(-0.25D);
            Vec3 waist = player.position().add(0.0D, player.getBbHeight() * 0.48D, 0.0D).add(back);
            int count = boostActive ? 2 : 1;
            for (int i = 0; i < count; i++) {
                double ox = (level.random.nextDouble() - 0.5D) * 0.14D;
                double oy = (level.random.nextDouble() - 0.5D) * 0.10D;
                double oz = (level.random.nextDouble() - 0.5D) * 0.14D;
                level.addParticle(boostActive ? ParticleTypes.POOF : ParticleTypes.CLOUD,
                        waist.x + ox, waist.y + oy, waist.z + oz,
                        back.x * 0.25D, -0.01D, back.z * 0.25D);
            }
        }

        Iterator<Map.Entry<UUID, SlipstreamTrail>> it = SLIPSTREAMS.entrySet().iterator();
        while (it.hasNext()) {
            SlipstreamTrail trail = it.next().getValue();
            while (!trail.samples.isEmpty() && now - trail.samples.peekFirst().tick() > 10L) {
                trail.samples.removeFirst();
            }
            if (trail.samples.isEmpty() && now - trail.lastTick > 10L) {
                it.remove();
            }
        }
    }

    private static void paintDualSlash(ClientLevel level, Vec3 origin, int durationTicks, float[] params) {
        Vec3 forward = params.length >= 3
                ? new Vec3(params[0], params[1], params[2])
                : new Vec3(0.0D, 0.0D, 1.0D);
        if (forward.lengthSqr() < 1.0E-4D) {
            forward = new Vec3(0.0D, 0.0D, 1.0D);
        } else {
            forward = forward.normalize();
        }
        Vec3 upRef = Math.abs(forward.y) > 0.92D ? new Vec3(1.0D, 0.0D, 0.0D) : new Vec3(0.0D, 1.0D, 0.0D);
        Vec3 right = forward.cross(upRef).normalize();
        Vec3 localUp = right.cross(forward).normalize();
        int style = params.length >= 4 ? Math.round(params[3]) : 0;

        level.addParticle(ParticleTypes.SWEEP_ATTACK, origin.x, origin.y, origin.z, 0.0D, 0.0D, 0.0D);
        for (int i = 0; i < 4; i++) {
            double ang = level.random.nextDouble() * Math.PI * 2.0D;
            level.addParticle(style == 2 ? ParticleTypes.ENCHANTED_HIT : ParticleTypes.CRIT,
                    origin.x + (right.x * Math.cos(ang) + localUp.x * Math.sin(ang)) * 0.45D,
                    origin.y + (right.y * Math.cos(ang) + localUp.y * Math.sin(ang)) * 0.45D,
                    origin.z + (right.z * Math.cos(ang) + localUp.z * Math.sin(ang)) * 0.45D,
                    forward.x * 0.14D, forward.y * 0.14D, forward.z * 0.14D);
        }

        double born = level.getGameTime();
        switch (style) {
            case 2 -> SLASH_ARCS.add(new SlashArcFx(
                    origin, forward, right, localUp, 2.25D, Math.PI * 1.08D,
                    0.56D, -0.56D, true, born, SLASH_ARC_LIFE_TICKS,
                    0.48F, 0.95F, 1.00F, 1.00F, 1.00F, 1.00F));
            case 3 -> SLASH_ARCS.add(new SlashArcFx(
                    origin, forward, right, localUp, 2.15D, Math.PI * 1.15D,
                    0.32D, -0.40D, false, born, SLASH_ARC_LIFE_TICKS,
                    1.00F, 0.16F, 0.24F, 1.00F, 0.90F, 0.72F));
            case 4 -> SLASH_ARCS.add(new SlashArcFx(
                    origin, forward, right, localUp, 2.35D, Math.PI * 1.18D,
                    0.62D, -0.62D, true, born, SLASH_ARC_LIFE_TICKS,
                    1.00F, 0.20F, 0.14F, 1.00F, 0.94F, 0.76F));
            default -> {
                double tilt = style == 1 ? -0.48D : 0.48D;
                SLASH_ARCS.add(new SlashArcFx(
                        origin, forward, right, localUp, 1.75D, Math.PI * 0.98D,
                        tilt, -tilt * 0.75D, true, born, SLASH_ARC_LIFE_TICKS,
                        0.58F, 0.88F, 1.00F, 1.00F, 1.00F, 1.00F));
            }
        }
    }

    private static void paintSwitchBurst(ClientLevel level, Vec3 origin, int durationTicks, float[] params) {
        boolean toMini = params.length == 0 || params[0] > 0.5F;
        double born = level.getGameTime();
        RING_EFFECTS.add(new RingFx(
                origin,
                toMini ? 1.15D : 0.35D,
                toMini ? 0.28D : 1.35D,
                0.15D,
                0.45D,
                false,
                born,
                8.0D,
                0.35F, 0.92F, 0.90F,
                0.95F, 1.00F, 1.00F));

        int cloudCount = 12;
        double radius = toMini ? 0.55D : 0.85D;
        for (int i = 0; i < cloudCount; i++) {
            double angle = (Math.PI * 2.0D) * i / cloudCount;
            level.addParticle(ParticleTypes.CLOUD,
                    origin.x + Math.cos(angle) * radius * 0.35D,
                    origin.y,
                    origin.z + Math.sin(angle) * radius * 0.35D,
                    Math.cos(angle) * 0.12D, 0.035D, Math.sin(angle) * 0.12D);
        }
    }

    private static void paintBladeDance(ClientLevel level, Vec3 origin, int durationTicks, float[] params) {
        boolean psycho = params.length >= 4 && params[3] > 0.5F;
        level.addParticle(ParticleTypes.SWEEP_ATTACK, origin.x, origin.y, origin.z, 0.0D, 0.0D, 0.0D);
        for (int i = 0; i < 6; i++) {
            double ang = (Math.PI * 2.0D) * i / 6.0D;
            level.addParticle(ParticleTypes.ENCHANTED_HIT,
                    origin.x + Math.cos(ang) * 1.4D, origin.y + 0.15D, origin.z + Math.sin(ang) * 1.4D,
                    Math.cos(ang) * 0.18D, 0.04D, Math.sin(ang) * 0.18D);
        }
        RING_EFFECTS.add(new RingFx(
                origin,
                1.65D,
                psycho ? 3.95D : 3.45D,
                0.24D,
                0.85D,
                true,
                level.getGameTime(),
                RING_LIFE_TICKS,
                psycho ? 1.00F : 0.55F, psycho ? 0.18F : 0.90F, psycho ? 0.24F : 1.00F,
                1.00F, psycho ? 0.92F : 1.00F, psycho ? 0.72F : 1.00F));
    }

    public static void renderWorld(WorldRenderContext context) {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null) {
            clearClientVisualState();
            return;
        }
        float partial = client.getTimer().getGameTimeDeltaPartialTick(false);
        double now = client.level.getGameTime() + partial;

        SLASH_ARCS.removeIf(arc -> now - arc.bornGameTime() >= arc.lifeTicks());
        RING_EFFECTS.removeIf(ring -> now - ring.bornGameTime() >= ring.lifeTicks());

        List<Player> grapplingPlayers = new ArrayList<>();
        for (Player player : client.level.players()) {
            if (!OdmScoutRole.isOdmScout(player)) {
                continue;
            }
            OdmScoutRoleData data = RoleData.getNullable(OdmScoutRoleData.class, player);
            if (data != null && (data.miniMode || data.psychoActive || OdmScoutRole.isPsychoActive(player))
                    && data.grappling) {
                grapplingPlayers.add(player);
            }
        }

        if (grapplingPlayers.isEmpty() && SLASH_ARCS.isEmpty() && RING_EFFECTS.isEmpty() && SLIPSTREAMS.isEmpty()) {
            return;
        }

        Vec3 cameraPos = context.camera().getPosition();
        PoseStack matrices = context.matrixStack();

        WeaponTrailImmediateDraw.drawLines(3.6F, consumer ->
                drawAllEffects(client, matrices, cameraPos, partial, now, grapplingPlayers, consumer, true));
        WeaponTrailImmediateDraw.drawLines(1.25F, consumer ->
                drawAllEffects(client, matrices, cameraPos, partial, now, grapplingPlayers, consumer, false));
    }

    private static void drawAllEffects(Minecraft client, PoseStack matrices, Vec3 cameraPos, float partial,
            double now, List<Player> grapplingPlayers, VertexConsumer consumer, boolean outerGlow) {
        matrices.pushPose();
        matrices.translate(-cameraPos.x, -cameraPos.y, -cameraPos.z);
        PoseStack.Pose pose = matrices.last();

        drawAllCables(client, pose, partial, grapplingPlayers, consumer, outerGlow);
        drawSlipstreams(pose, consumer, outerGlow);
        drawSlashArcs(pose, now, consumer, outerGlow);
        drawRingEffects(pose, now, consumer, outerGlow);

        matrices.popPose();
    }

    private static void drawAllCables(Minecraft client, PoseStack.Pose pose, float partial,
            List<Player> grapplingPlayers, VertexConsumer consumer, boolean outerGlow) {
        for (Player player : grapplingPlayers) {
            OdmScoutRoleData data = RoleData.getNullable(OdmScoutRoleData.class, player);
            if (data == null) {
                continue;
            }
            boolean psycho = data.psychoActive || OdmScoutRole.isPsychoActive(player);
            var camera = client.gameRenderer.getMainCamera();
            boolean localFirstPerson = camera.getEntity() == player && !camera.isDetached();
            Vec3 waistCenter;
            Vec3 right;
            if (localFirstPerson) {
                // 在镜头前方出索，俯仰和快速转身时不让线段起点穿过近裁剪面。
                waistCenter = camera.getPosition().add(new Vec3(camera.getLookVector()).scale(0.32D))
                        .subtract(new Vec3(camera.getUpVector()).scale(0.18D));
                right = new Vec3(camera.getLeftVector()).scale(-1.0D);
            } else {
                double yaw = Math.toRadians(Mth.rotLerp(partial, player.yBodyRotO, player.yBodyRot));
                right = new Vec3(-Math.cos(yaw), 0.0D, -Math.sin(yaw));
                waistCenter = player.getPosition(partial).add(0.0D, player.getBbHeight() * 0.52D, 0.0D);
            }
            double hipOffset = localFirstPerson ? 0.24D : player.getBbWidth() * 0.65D;
            Vec3 leftStart = waistCenter.subtract(right.scale(hipOffset));
            Vec3 rightStart = waistCenter.add(right.scale(hipOffset));

            Vec3 leftEnd = new Vec3(data.leftAnchorX, data.leftAnchorY, data.leftAnchorZ);
            Vec3 rightEnd = new Vec3(data.rightAnchorX, data.rightAnchorY, data.rightAnchorZ);
            double maxLength = OdmScoutPhysics.GRAPPLE_RANGE + 16.0D;
            if (!(waistCenter.distanceToSqr(leftEnd) <= maxLength * maxLength
                    && waistCenter.distanceToSqr(rightEnd) <= maxLength * maxLength)) {
                continue;
            }
            // 转过锚点后选用较短的配对，避免左右钢索交叉。
            if (rightEnd.subtract(leftEnd).dot(right) < 0.0D) {
                Vec3 swap = leftEnd;
                leftEnd = rightEnd;
                rightEnd = swap;
            }
            if (localFirstPerson && data.getAnchorCenter().subtract(waistCenter)
                    .dot(new Vec3(camera.getLookVector())) <= 0.0D) {
                continue;
            }

            float r = outerGlow ? (psycho ? 0.90F : 0.52F) : (psycho ? 1.00F : 0.95F);
            float g = outerGlow ? (psycho ? 0.22F : 0.78F) : (psycho ? 0.86F : 0.98F);
            float b = outerGlow ? (psycho ? 0.28F : 0.94F) : (psycho ? 0.88F : 1.00F);
            float alpha = outerGlow ? 0.34F : 0.94F;

            drawSegmentedCable(pose, consumer, leftStart, leftEnd, r, g, b, alpha);
            drawSegmentedCable(pose, consumer, rightStart, rightEnd, r, g, b, alpha);
            drawAnchorSpark(pose, consumer, leftEnd, outerGlow, psycho);
            drawAnchorSpark(pose, consumer, rightEnd, outerGlow, psycho);
        }
    }

    private static void drawSegmentedCable(PoseStack.Pose pose, VertexConsumer consumer, Vec3 start, Vec3 end,
            float r, float g, float b, float alpha) {
        Vec3 delta = end.subtract(start);
        double dist = delta.length();
        if (dist < 1.0E-4D) {
            return;
        }
        int segs = Mth.clamp(Mth.ceil(dist * 0.75D), 6, 32);
        double sag = Math.min(0.32D, dist * 0.012D);
        Vec3 prev = start;
        for (int i = 1; i <= segs; i++) {
            double t = i / (double) segs;
            double sagY = -Math.sin(t * Math.PI) * sag;
            Vec3 next = start.add(delta.scale(t)).add(0.0D, sagY, 0.0D);
            addLine(pose, consumer, prev, next, r, g, b, alpha, r, g, b, alpha);
            prev = next;
        }
    }

    private static void drawAnchorSpark(PoseStack.Pose pose, VertexConsumer consumer, Vec3 anchor,
            boolean outerGlow, boolean psycho) {
        double size = outerGlow ? 0.16D : 0.09D;
        float r = psycho ? 1.00F : (outerGlow ? 0.58F : 1.00F);
        float g = psycho ? (outerGlow ? 0.35F : 0.92F) : (outerGlow ? 0.92F : 1.00F);
        float b = psycho ? (outerGlow ? 0.30F : 0.80F) : 1.00F;
        float a = outerGlow ? 0.42F : 0.95F;
        addLine(pose, consumer, anchor.add(-size, 0.0D, 0.0D), anchor.add(size, 0.0D, 0.0D), r, g, b, a, r, g, b, a);
        addLine(pose, consumer, anchor.add(0.0D, -size, 0.0D), anchor.add(0.0D, size, 0.0D), r, g, b, a, r, g, b, a);
        addLine(pose, consumer, anchor.add(0.0D, 0.0D, -size), anchor.add(0.0D, 0.0D, size), r, g, b, a, r, g, b, a);
    }

    private static void drawSlipstreams(PoseStack.Pose pose, VertexConsumer consumer, boolean outerGlow) {
        if (SLIPSTREAMS.isEmpty()) {
            return;
        }
        for (SlipstreamTrail trail : SLIPSTREAMS.values()) {
            if (trail.samples.size() < 2) {
                continue;
            }
            SlipstreamSample[] pts = trail.samples.toArray(SlipstreamSample[]::new);
            int n = pts.length;
            for (int i = 0; i < n - 1; i++) {
                float f0 = i / (float) (n - 1);
                float f1 = (i + 1) / (float) (n - 1);
                boolean psycho = pts[i + 1].psycho();
                float r = outerGlow ? (psycho ? 0.98F : 0.65F) : 1.00F;
                float g = outerGlow ? (psycho ? 0.25F : 0.90F) : (psycho ? 0.88F : 1.00F);
                float b = outerGlow ? (psycho ? 0.30F : 1.00F) : (psycho ? 0.82F : 1.00F);
                float baseA = outerGlow ? 0.26F : 0.62F;
                addLine(pose, consumer, pts[i].left(), pts[i + 1].left(), r, g, b, f0 * baseA, r, g, b, f1 * baseA);
                addLine(pose, consumer, pts[i].right(), pts[i + 1].right(), r, g, b, f0 * baseA, r, g, b, f1 * baseA);
            }
        }
    }

    private static void drawSlashArcs(PoseStack.Pose pose, double now, VertexConsumer consumer, boolean outerGlow) {
        for (SlashArcFx arc : SLASH_ARCS) {
            double age = now - arc.bornGameTime();
            double linear = Mth.clamp(age / 1.8D, 0.0D, 1.0D);
            double head = 1.0D - Math.pow(1.0D - linear, 2.0D);
            double tail = Math.max(0.0D, head - 0.62D);
            if (age > 1.8D) {
                tail += (head - tail) * Mth.clamp((age - 1.8D) / (arc.lifeTicks() - 1.8D), 0.0D, 1.0D);
            }
            float fade = (float) Math.pow(1.0D - Mth.clamp(age / arc.lifeTicks(), 0.0D, 1.0D), 0.6D);
            float r = outerGlow ? arc.outerR() : arc.coreR();
            float g = outerGlow ? arc.outerG() : arc.coreG();
            float b = outerGlow ? arc.outerB() : arc.coreB();
            float baseA = fade * (outerGlow ? 0.42F : 0.96F);

            drawSingleArcRibbon(pose, consumer, arc, arc.tiltA(), tail, head, r, g, b, baseA, outerGlow ? 1.0D : 0.94D);
            if (arc.doubleCross()) {
                drawSingleArcRibbon(pose, consumer, arc, arc.tiltB(), tail, head, r, g, b, baseA * 0.88F,
                        outerGlow ? 0.94D : 0.88D);
            }
        }
    }

    private static void drawSingleArcRibbon(PoseStack.Pose pose, VertexConsumer consumer, SlashArcFx arc, double tilt,
            double tail, double head, float r, float g, float b, float baseA, double radiusMul) {
        if (head - tail < 1.0E-3D) {
            return;
        }
        Vec3 planeSide = arc.right().scale(Math.cos(tilt)).add(arc.up().scale(Math.sin(tilt))).normalize();
        int segs = 14;
        double rad = arc.radius() * radiusMul;
        for (int i = 0; i < segs; i++) {
            double u0 = i / (double) segs;
            double u1 = (i + 1) / (double) segs;
            double t0 = tail + (head - tail) * u0;
            double t1 = tail + (head - tail) * u1;
            Vec3 p0 = arcPoint(arc.origin(), arc.forward(), planeSide, arc.sweepRad(), rad, t0);
            Vec3 p1 = arcPoint(arc.origin(), arc.forward(), planeSide, arc.sweepRad(), rad, t1);
            float a0 = baseA * (0.10F + 0.90F * (float) u0);
            float a1 = baseA * (0.10F + 0.90F * (float) u1);
            addLine(pose, consumer, p0, p1, r, g, b, a0, r, g, b, a1);
        }
    }

    private static Vec3 arcPoint(Vec3 origin, Vec3 forward, Vec3 side, double sweepRad, double rad, double t) {
        double angle = -sweepRad * 0.5D + sweepRad * t;
        return origin.add(forward.scale(Math.cos(angle) * rad * 0.88D)).add(side.scale(Math.sin(angle) * rad));
    }

    private static void drawRingEffects(PoseStack.Pose pose, double now, VertexConsumer consumer, boolean outerGlow) {
        for (RingFx ring : RING_EFFECTS) {
            double age = now - ring.bornGameTime();
            double progress = Mth.clamp(age / ring.lifeTicks(), 0.0D, 1.0D);
            double eased = 1.0D - Math.pow(1.0D - progress, 2.0D);
            double rad = Mth.lerp(eased, ring.startRadius(), ring.endRadius());
            float fade = (float) Math.pow(1.0D - progress, 0.55D);
            float r = outerGlow ? ring.outerR() : ring.coreR();
            float g = outerGlow ? ring.outerG() : ring.coreG();
            float b = outerGlow ? ring.outerB() : ring.coreB();
            float alpha = fade * (outerGlow ? 0.38F : 0.94F);
            double spinOffset = age * ring.spinSpeed();

            drawTiltedRing(pose, consumer, ring.origin(), rad, ring.tilt(), spinOffset, r, g, b, alpha);
            if (ring.doubleRing()) {
                drawTiltedRing(pose, consumer, ring.origin(), rad * 0.84D, -ring.tilt(), -spinOffset * 1.15D,
                        r, g, b, alpha * 0.85F);
            }
        }
    }

    private static void drawTiltedRing(PoseStack.Pose pose, VertexConsumer consumer, Vec3 origin, double rad,
            double tilt, double spinOffset, float r, float g, float b, float alpha) {
        int segs = 28;
        Vec3 prev = null;
        for (int i = 0; i <= segs; i++) {
            double a = (Math.PI * 2.0D) * i / segs + spinOffset;
            Vec3 cur = new Vec3(
                    origin.x + Math.cos(a) * rad,
                    origin.y + Math.sin(a) * rad * tilt,
                    origin.z + Math.sin(a) * rad);
            if (prev != null) {
                addLine(pose, consumer, prev, cur, r, g, b, alpha, r, g, b, alpha);
            }
            prev = cur;
        }
    }

    private static void addLine(PoseStack.Pose pose, VertexConsumer consumer, Vec3 from, Vec3 to,
            float r0, float g0, float b0, float a0, float r1, float g1, float b1, float a1) {
        Vec3 delta = to.subtract(from);
        if (delta.lengthSqr() < 1.0E-7D) {
            return;
        }
        Vec3 normal = delta.normalize();
        consumer.addVertex(pose, (float) from.x, (float) from.y, (float) from.z)
                .setColor(r0, g0, b0, a0)
                .setNormal(pose, (float) normal.x, (float) normal.y, (float) normal.z);
        consumer.addVertex(pose, (float) to.x, (float) to.y, (float) to.z)
                .setColor(r1, g1, b1, a1)
                .setNormal(pose, (float) normal.x, (float) normal.y, (float) normal.z);
    }
}
