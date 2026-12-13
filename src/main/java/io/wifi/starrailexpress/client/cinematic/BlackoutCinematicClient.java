package io.wifi.starrailexpress.client.cinematic;

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREWorldBlackoutComponent;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.index.TMMProperties;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.joml.Vector3f;
import pro.fazeclan.river.stupid_express.client.modifier.split_personality.SplitPersonalityControlClient;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * 【停电】闪烁跳闸演出 + 应急红灯呼吸系统：
 * <ul>
 *   <li>跳闸瞬间：820ms 双段过载闪断 + 电网电弧/断路器巨响 + 灯具电火花 + 短促耳膜闷音；</li>
 *   <li>停电稳态：附近熄灭灯具下方亮起慢速双闪呼吸的暗红应急灯（微光点光源 + 暗红微粒）；</li>
 *   <li>来电恢复：360ms 镇流器渐亮与通电吸合音。</li>
 * </ul>
 */
@Environment(EnvType.CLIENT)
public final class BlackoutCinematicClient {
    private static final DustParticleOptions EMERGENCY_RED_GLOW =
            new DustParticleOptions(new Vector3f(0.95f, 0.08f, 0.08f), 1.30f);

    private static final long RECOVER_DURATION_MS = 360L;
    private static final long AUDIO_MUFFLE_MS = 650L;

    private static boolean blackoutActive = false;
    private static int previewTicks = 0;
    private static long tripStartMs = 0L;
    private static long recoverStartMs = 0L;
    private static boolean breakerSoundPlayed = false;
    private static int scanCooldown = 0;
    private static int particleTick = 0;
    private static List<BlockPos> emergencyAnchors = List.of();

    private BlackoutCinematicClient() {
    }

    public static void triggerPreview(int ticks) {
        previewTicks = Math.max(previewTicks, ticks);
    }

    public static void clear() {
        blackoutActive = false;
        previewTicks = 0;
        tripStartMs = 0L;
        recoverStartMs = 0L;
        breakerSoundPlayed = false;
        scanCooldown = 0;
        particleTick = 0;
        emergencyAnchors = List.of();
        CinematicDynamicLights.setEmergencyLights(List.of(), 0);
    }

    public static boolean isBlackoutVisualActive() {
        return blackoutActive;
    }

    public static boolean shouldExemptVisionDarkening(boolean actualKillerTeam, boolean canIgnoreBlackout,
            boolean creativeOrSpectator, int currentPreviewTicks) {
        return CinematicSprings.shouldExemptBlackoutVisionDarkening(
                actualKillerTeam, canIgnoreBlackout, creativeOrSpectator, currentPreviewTicks);
    }

    public static boolean isLocalPlayerExemptFromDarkening(Minecraft mc) {
        if (mc == null || mc.player == null || mc.level == null) {
            return true;
        }
        Player body = SplitPersonalityControlClient.resolveBodyPlayer(mc.player);
        if (body == null) {
            body = mc.player;
        }
        SREGameWorldComponent gameComponent = SREClient.gameComponent != null
                ? SREClient.gameComponent
                : SREGameWorldComponent.KEY.get(mc.level);
        SRERole role = gameComponent != null ? gameComponent.getRole(body) : null;
        boolean actualKillerTeam = role != null && role.isActualKillerTeam();
        boolean canIgnoreBlackout = role != null && role.canIgnoreBlackout(body);
        boolean creativeOrSpectator = body.isCreative() || body.isSpectator();
        return shouldExemptVisionDarkening(actualKillerTeam, canIgnoreBlackout, creativeOrSpectator, previewTicks);
    }

    public static boolean hasLightModulation() {
        if (isLocalPlayerExemptFromDarkening(Minecraft.getInstance())) {
            return false;
        }
        if (blackoutActive) {
            return true;
        }
        return recoverStartMs > 0L && (System.currentTimeMillis() - recoverStartMs) < RECOVER_DURATION_MS;
    }

    public static void tick(Minecraft mc) {
        ClientLevel level = mc.level;
        LocalPlayer player = mc.player;
        if (level == null || player == null || !CinematicFeelClient.isEnabled()) {
            if (blackoutActive || !emergencyAnchors.isEmpty()) {
                clear();
            }
            return;
        }
        if (previewTicks > 0 && !mc.isPaused()) {
            previewTicks--;
        }

        boolean worldBlackout = false;
        try {
            worldBlackout = SREWorldBlackoutComponent.KEY.get(level).isBlackoutActive();
        } catch (Throwable ignored) {
        }
        boolean nextActive = worldBlackout || previewTicks > 0;
        long now = System.currentTimeMillis();

        if (nextActive && !blackoutActive) {
            onTripStarted(level, player, now);
        } else if (!nextActive && blackoutActive) {
            onPowerRestored(level, player, now);
        }
        blackoutActive = nextActive;

        if (!blackoutActive) {
            CinematicDynamicLights.setEmergencyLights(List.of(), 0);
            return;
        }

        // 380ms 时段播放重型断路器拉闸闷响
        if (!breakerSoundPlayed && (now - tripStartMs) >= 380L) {
            breakerSoundPlayed = true;
            level.playLocalSound(player.getX(), player.getY(), player.getZ(),
                    SoundEvents.IRON_TRAPDOOR_CLOSE, SoundSource.AMBIENT, 0.65f, 0.52f, false);
            level.playLocalSound(player.getX(), player.getY(), player.getZ(),
                    SoundEvents.WARDEN_HEARTBEAT, SoundSource.AMBIENT, 0.45f, 0.65f, false);
        }

        if (--scanCooldown <= 0) {
            scanCooldown = 20;
            emergencyAnchors = findNearbyLampAnchors(level, player, 4);
        }

        // 跳闸闪烁结束后点亮暗红应急灯（量化为 0 / 3 / 5 级，避免每 tick 触发区块网格重建）
        if ((now - tripStartMs) >= 420L && !emergencyAnchors.isEmpty()) {
            float pulse = CinematicSprings.emergencyBeaconPulse(now, 0);
            int qLevel = pulse > 0.72f ? 5 : pulse > 0.36f ? 3 : 0;
            CinematicDynamicLights.setEmergencyLights(emergencyAnchors, qLevel);

            if (!mc.isPaused() && (++particleTick % 4) == 0) {
                for (int i = 0; i < emergencyAnchors.size(); i++) {
                    float localPulse = CinematicSprings.emergencyBeaconPulse(now, i);
                    if (localPulse < 0.25f) {
                        continue;
                    }
                    BlockPos anchor = emergencyAnchors.get(i);
                    double px = anchor.getX() + 0.5 + (level.random.nextDouble() - 0.5) * 0.22;
                    double py = anchor.getY() - 0.18;
                    double pz = anchor.getZ() + 0.5 + (level.random.nextDouble() - 0.5) * 0.22;
                    level.addParticle(EMERGENCY_RED_GLOW, px, py, pz, 0.0, -0.005, 0.0);
                    if (localPulse > 0.72f) {
                        level.addParticle(EMERGENCY_RED_GLOW, px, py - 0.12, pz, 0.0, 0.004, 0.0);
                    }
                }
            }
        } else {
            CinematicDynamicLights.setEmergencyLights(List.of(), 0);
        }
    }

    private static void onTripStarted(ClientLevel level, LocalPlayer player, long now) {
        tripStartMs = now;
        recoverStartMs = 0L;
        breakerSoundPlayed = false;
        scanCooldown = 0;
        emergencyAnchors = findNearbyLampAnchors(level, player, 4);

        level.playLocalSound(player.getX(), player.getY(), player.getZ(),
                SoundEvents.REDSTONE_TORCH_BURNOUT, SoundSource.AMBIENT, 0.45f, 0.72f, false);

        // 最近 3 盏灯下方迸出过载电火花与轻烟
        int sparkLamps = Math.min(3, emergencyAnchors.size());
        for (int i = 0; i < sparkLamps; i++) {
            BlockPos lamp = emergencyAnchors.get(i);
            double lx = lamp.getX() + 0.5;
            double ly = lamp.getY() - 0.15;
            double lz = lamp.getZ() + 0.5;
            for (int s = 0; s < 8; s++) {
                double vx = (level.random.nextDouble() - 0.5) * 0.18;
                double vy = -0.04 - level.random.nextDouble() * 0.12;
                double vz = (level.random.nextDouble() - 0.5) * 0.18;
                level.addParticle(ParticleTypes.ELECTRIC_SPARK, lx, ly, lz, vx, vy, vz);
            }
            level.addParticle(ParticleTypes.SMOKE, lx, ly, lz, 0.0, -0.01, 0.0);
            level.addParticle(ParticleTypes.SMOKE, lx, ly - 0.1, lz, 0.0, 0.01, 0.0);
        }
    }

    private static void onPowerRestored(ClientLevel level, LocalPlayer player, long now) {
        recoverStartMs = now;
        emergencyAnchors = List.of();
        CinematicDynamicLights.setEmergencyLights(List.of(), 0);
        level.playLocalSound(player.getX(), player.getY(), player.getZ(),
                SoundEvents.IRON_TRAPDOOR_OPEN, SoundSource.AMBIENT, 0.35f, 1.35f, false);
    }

    private static List<BlockPos> findNearbyLampAnchors(ClientLevel level, LocalPlayer player, int maxCount) {
        BlockPos origin = player.blockPosition();
        List<BlockPos> found = new ArrayList<>();
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int dx = -12; dx <= 12; dx++) {
            for (int dz = -12; dz <= 12; dz++) {
                if (dx * dx + dz * dz > 144) {
                    continue;
                }
                for (int dy = 1; dy <= 7; dy++) {
                    cursor.set(origin.getX() + dx, origin.getY() + dy, origin.getZ() + dz);
                    if (!level.hasChunkAt(cursor)) {
                        continue;
                    }
                    BlockState state = level.getBlockState(cursor);
                    if (isLampBlock(state)) {
                        found.add(cursor.immutable());
                    }
                }
            }
        }
        if (found.isEmpty()) {
            // 预览场景如果周围没有模组灯具，回退选取头顶最近的走廊空气点作为应急灯锚点
            for (int offset : new int[]{3, -3}) {
                BlockPos fallback = origin.offset(offset, 2, 0);
                if (level.hasChunkAt(fallback) && level.getBlockState(fallback).isAir()) {
                    found.add(fallback);
                }
            }
            if (found.isEmpty() && level.getBlockState(origin.above(2)).isAir()) {
                found.add(origin.above(2));
            }
        }
        found.sort(Comparator.comparingDouble(p -> p.distSqr(origin)));
        return found.size() > maxCount ? List.copyOf(found.subList(0, maxCount)) : List.copyOf(found);
    }

    private static boolean isLampBlock(BlockState state) {
        if (state.isAir()) {
            return false;
        }
        if (state.hasProperty(TMMProperties.ACTIVE) && state.hasProperty(BlockStateProperties.LIT)) {
            return true;
        }
        String path = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
        return path.contains("lamp") || path.contains("light") || path.contains("lantern") || path.contains("fluorescent");
    }

    public static float getFovOffset() {
        if (!blackoutActive || isLocalPlayerExemptFromDarkening(Minecraft.getInstance())) {
            return 0f;
        }
        long elapsed = System.currentTimeMillis() - tripStartMs;
        return CinematicSprings.fovPunch(elapsed, 420L, -2.1f);
    }

    public static float currentAudioMuffle() {
        if (!blackoutActive || isLocalPlayerExemptFromDarkening(Minecraft.getInstance())) {
            return 0f;
        }
        long elapsed = System.currentTimeMillis() - tripStartMs;
        if (elapsed < 0L || elapsed >= AUDIO_MUFFLE_MS) {
            return 0f;
        }
        float t = elapsed / (float) AUDIO_MUFFLE_MS;
        return 0.72f * (1.0f - t) * (1.0f - t);
    }

    /**
     * 光照贴图里 HUD 文字/物品图标统一采样的「全亮」像素（方块光 15 + 天空光 15）。
     *
     * <p>原版文本与物品着色器为 {@code vertexColor = Color * texelFetch(Sampler2, UV2 / 16, 0)}，
     * UI 使用 {@code LightTexture.pack(15,15)} 即命中该像素；若停电压暗一并作用到它，
     * 关灯时 HUD 与字体会被压成近黑，因此压暗时必须跳过该像素。
     */
    private static final int GUI_FULLBRIGHT_TEXEL = 15;

    private static boolean darkenActive = false;
    private static float darkenFactor = 1f;
    private static float darkenTintR = 0f;
    private static float darkenTintG = 0f;
    private static float darkenTintB = 0f;

    /**
     * 每次光照贴图刷新前调用一次，计算本轮的停电压暗参数（避免逐像素重复计算豁免判定）。
     *
     * <p>没有停电演出时直接返回：连豁免角色判定都不做，静止状态零额外开销。
     */
    public static void beginLightmapUpdate() {
        darkenActive = false;
        darkenFactor = 1f;
        darkenTintR = 0f;
        darkenTintG = 0f;
        darkenTintB = 0f;
        long now = System.currentTimeMillis();
        boolean recovering = recoverStartMs > 0L && (now - recoverStartMs) < RECOVER_DURATION_MS;
        if (!blackoutActive && !recovering) {
            return;
        }
        if (!CinematicFeelClient.isEnabled() || isLocalPlayerExemptFromDarkening(Minecraft.getInstance())) {
            return;
        }
        if (blackoutActive) {
            long elapsed = now - tripStartMs;
            float flicker = CinematicSprings.blackoutTripFlicker(elapsed);
            if (elapsed < CinematicSprings.BLACKOUT_TRIP_DURATION_MS) {
                darkenFactor = Mth.lerp(flicker, 0.34f, 1.05f);
                if (flicker > 0.9f) {
                    // 跳闸冷弧：偏蓝的冷色闪
                    darkenTintR = -0.02f;
                    darkenTintG = 0.01f;
                    darkenTintB = 0.06f;
                }
            } else {
                darkenFactor = 0.36f;
                float pulse = CinematicSprings.emergencyBeaconPulse(now, 0);
                // 停电稳态：应急红灯呼吸带来的暖色偏移
                darkenTintR = 0.055f * pulse;
                darkenTintG = 0.004f * pulse;
                darkenTintB = 0.008f * pulse;
            }
            darkenActive = true;
        } else {
            float t = (now - recoverStartMs) / (float) RECOVER_DURATION_MS;
            darkenFactor = Mth.lerp(t * t, 0.42f, 1.0f);
            darkenActive = true;
        }
    }

    /**
     * 把停电压暗应用到单个光照贴图像素。
     *
     * <p>GUI 全亮像素 (15,15) 原样返回：HUD 文字、物品图标等 UI 元素采样该像素，
     * 跳过它即可做到「世界变黑、UI 不变黑」。
     */
    public static int applyDarkenToLightPixel(int x, int y, int argb) {
        if (!darkenActive) {
            return argb;
        }
        if (x == GUI_FULLBRIGHT_TEXEL && y == GUI_FULLBRIGHT_TEXEL) {
            return argb;
        }
        int r = argb & 0xFF;
        int g = (argb >> 8) & 0xFF;
        int b = (argb >> 16) & 0xFF;
        r = scaleLightChannel(r, darkenTintR);
        g = scaleLightChannel(g, darkenTintG);
        b = scaleLightChannel(b, darkenTintB);
        return (argb & 0xFF000000) | (b << 16) | (g << 8) | r;
    }

    private static int scaleLightChannel(int base, float tint) {
        float value = base * darkenFactor + tint * 255f;
        return Mth.clamp((int) value, 0, 255);
    }

    /** 跳闸瞬间的微弱电弧闪与停电期间极淡（<= 5.5%）的应急红环境边缘呼吸。 */
    public static void renderOverlay(GuiGraphics g, int w, int h) {
        if (!blackoutActive || !CinematicFeelClient.isEnabled()
                || isLocalPlayerExemptFromDarkening(Minecraft.getInstance())) {
            return;
        }
        long now = System.currentTimeMillis();
        long elapsed = now - tripStartMs;
        if (elapsed < 385L) {
            float flicker = CinematicSprings.blackoutTripFlicker(elapsed);
            if (flicker > 0.72f) {
                int alpha = Mth.clamp(Math.round((flicker - 0.72f) * 0.24f * 255.0f), 0, 28);
                if (alpha > 2) {
                    g.fill(0, 0, w, h, (alpha << 24) | 0x9BC6FF);
                }
            }
            return;
        }
        float pulse = CinematicSprings.emergencyBeaconPulse(now, 0);
        float alpha = (0.015f + 0.040f * pulse);
        int a = Mth.clamp(Math.round(alpha * 255.0f), 0, 18);
        if (a <= 1) {
            return;
        }
        int band = Math.max(12, Math.round(h * 0.14f));
        int edgeCol = (a << 24) | 0x8F080C;
        g.fillGradient(0, 0, w, band, edgeCol, 0x008F080C);
        g.fillGradient(0, h - band, w, h, 0x008F080C, edgeCol);
    }
}
