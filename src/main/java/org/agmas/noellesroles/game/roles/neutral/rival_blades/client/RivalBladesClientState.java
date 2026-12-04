package org.agmas.noellesroles.game.roles.neutral.rival_blades.client;

import org.agmas.noellesroles.packet.RivalBladeClashStateS2CPacket;
import org.agmas.noellesroles.packet.RivalBladesSyncS2CPacket;
import org.agmas.noellesroles.role_data.neutral.RivalBladesRoleData;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 「对立双刀」客户端缓存状态：同步双方披风、发光、格挡、拼刀 QTE 与本地挥刀动画/震屏计时。
 */
public final class RivalBladesClientState {
    private RivalBladesClientState() {
    }

    public static final int MOVE_SWEEP = 0;
    public static final int MOVE_UP_SLASH = 1;
    public static final int MOVE_THRUST = 2;
    public static final int MOVE_CLEAVE = 3;
    public static final int MOVE_HEAVY = 4;

    private static final Map<UUID, RivalBladesSyncS2CPacket.Entry> ENTRIES = new HashMap<>();
    private static final Map<UUID, SwingAnim> SWINGS = new HashMap<>();
    private static int localOptimisticStep = 0;

    private static @Nullable RivalBladeClashStateS2CPacket clashState = null;
    private static long shakeEndMillis = 0L;
    private static float shakeIntensity = 0.0F;
    /** 震屏总时长：让衰减按各自事件的长度归一化，短促打击与长震场不会互相「稀释」。 */
    private static long shakeDurationMillis = 220L;
    /** 剩余需要降下的黑幕强度（0~1），由入场 / 决胜演出推入，逐帧回落。 */
    private static float fadeBlack = 0.0F;

    public static int lastCivCount = 0;
    public static int lastKillerCount = 0;
    public static int lastNeutralCount = 0;
    /** 当前的震屏来源：拼刀类震动额外附带水平扭转，打击类只有抖动。 */
    private static boolean shakeRotational = false;

    private record SwingAnim(int moveType, long startMillis, long durationMillis) {
    }

    public static void clear() {
        ENTRIES.clear();
        SWINGS.clear();
        clashState = null;
        shakeEndMillis = 0L;
        shakeIntensity = 0.0F;
        shakeDurationMillis = 220L;
        shakeRotational = false;
        fadeBlack = 0.0F;
        localOptimisticStep = 0;
    }

    public static void applySync(RivalBladesSyncS2CPacket packet) {
        ENTRIES.clear();
        for (RivalBladesSyncS2CPacket.Entry entry : packet.entries()) {
            ENTRIES.put(entry.playerId(), entry);
        }
    }

    public static @Nullable RivalBladesSyncS2CPacket.Entry getEntry(UUID uuid) {
        return ENTRIES.get(uuid);
    }

    public static boolean isDueling(UUID uuid) {
        RivalBladesSyncS2CPacket.Entry e = ENTRIES.get(uuid);
        return e != null && e.phaseOrdinal() == RivalBladesRoleData.Phase.DUELING.ordinal();
    }

    public static boolean isWearingCloak(UUID uuid) {
        RivalBladesSyncS2CPacket.Entry e = ENTRIES.get(uuid);
        return e != null && e.wearingCloak();
    }

    /**
     * 该玩家是否应当渲染自带的「战袍披风」。
     *
     * <p>同一次判断同时用于两处：</p>
     * <ul>
     * <li>本模组自绘的 3D 战袍披风层（{@code RivalBladeCloakFeatureRenderer}）；</li>
     * <li>原版皮肤披风层（{@code CapeFeatureRenderer}）。</li>
     * </ul>
     * 两者永远互斥：成为对立双刃后只会出现战袍，原版皮肤披风被隐藏，
     * 避免一件外观叠成两层披风。
     */
    public static boolean shouldRenderRivalCloak(UUID uuid) {
        return isWearingCloak(uuid);
    }

    public static boolean isInClash(UUID uuid) {
        RivalBladesSyncS2CPacket.Entry e = ENTRIES.get(uuid);
        return e != null && e.inClash();
    }

    public static boolean isLocalInClash() {
        return clashState != null && clashState.active();
    }

    public static @Nullable RivalBladeClashStateS2CPacket getClashState() {
        return clashState;
    }

    public static void applyClashState(RivalBladeClashStateS2CPacket packet) {
        clashState = packet.active() ? packet : null;
    }

    public static void triggerOptimisticLocalSwing(UUID selfId) {
        startSwing(selfId, localOptimisticStep % 4, 240L);
        localOptimisticStep = (localOptimisticStep + 1) % 4;
    }

    public static void startSwing(UUID actorId, int moveType, long durationMillis) {
        SWINGS.put(actorId, new SwingAnim(moveType, System.currentTimeMillis(), durationMillis));
    }

    public static float swingProgress(UUID actorId) {
        SwingAnim anim = SWINGS.get(actorId);
        if (anim == null) {
            return -1.0F;
        }
        long elapsed = System.currentTimeMillis() - anim.startMillis();
        if (elapsed >= anim.durationMillis()) {
            SWINGS.remove(actorId);
            return -1.0F;
        }
        return Math.max(0.0F, Math.min(1.0F, (float) elapsed / (float) anim.durationMillis()));
    }

    public static int swingMove(UUID actorId) {
        SwingAnim anim = SWINGS.get(actorId);
        return anim != null ? anim.moveType() : MOVE_SWEEP;
    }

    /**
     * 触发一次震屏。
     *
     * @param intensity        强度 0~1.5
     * @param durationMillis   本次震屏总时长（毫秒），越短越急促
     * @param includeRotation  拼刀类震动额外带一层水平扭转；普通打击只有抖动
     */
    public static void triggerShake(float intensity, long durationMillis, boolean includeRotation) {
        if (intensity <= 0.01F) {
            return;
        }
        long now = System.currentTimeMillis();
        shakeIntensity = Math.max(currentShakeAmplitudeAt(now), Math.min(intensity, 1.5F));
        shakeDurationMillis = Math.max(60L, durationMillis);
        shakeEndMillis = Math.max(shakeEndMillis, now + shakeDurationMillis);
        shakeRotational = shakeRotational || includeRotation;
    }

    /** 兼容旧调用：默认 220ms、无扭转。 */
    public static void triggerShake(float intensity, long durationMillis) {
        triggerShake(intensity, durationMillis, false);
    }

    public static float currentShakeAmplitude() {
        return currentShakeAmplitudeAt(System.currentTimeMillis());
    }

    /** 当前震屏是否带水平扭转（拼刀 / 振刀）。 */
    public static boolean isShakeRotational() {
        return shakeRotational && currentShakeAmplitude() > 0.001F;
    }

    private static float currentShakeAmplitudeAt(long now) {
        if (now >= shakeEndMillis || shakeIntensity <= 0.001F) {
            shakeIntensity = 0.0F;
            shakeRotational = false;
            return 0.0F;
        }
        float remain = (float) (shakeEndMillis - now) / (float) Math.max(1L, shakeDurationMillis);
        return shakeIntensity * Math.min(1.0F, remain);
    }

    /** 立刻压黑屏幕（后续由 {@link #fadeBlack} 的逐帧回落自然淡出）。 */
    public static void fadeToBlack(float strength) {
        fadeBlack = Math.max(fadeBlack, Math.max(0.0F, Math.min(1.0F, strength)));
    }

    /** 推进黑幕淡出；{@code speed} 为每 tick 回落的强度。 */
    public static void tickFadeBlack(float speed) {
        if (fadeBlack > 0.0F) {
            fadeBlack = Math.max(0.0F, fadeBlack - Math.max(0.0F, speed));
        }
    }

    public static float fadeBlack() {
        return fadeBlack;
    }
}
