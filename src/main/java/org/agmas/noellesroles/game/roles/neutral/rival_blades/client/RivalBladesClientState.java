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

    public static int lastCivCount = 0;
    public static int lastKillerCount = 0;
    public static int lastNeutralCount = 0;

    private record SwingAnim(int moveType, long startMillis, long durationMillis) {
    }

    public static void clear() {
        ENTRIES.clear();
        SWINGS.clear();
        clashState = null;
        shakeEndMillis = 0L;
        shakeIntensity = 0.0F;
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

    public static void triggerShake(float intensity, long durationMillis) {
        if (intensity <= 0.01F) {
            return;
        }
        shakeIntensity = Math.max(shakeIntensity, Math.min(intensity, 1.5F));
        shakeEndMillis = Math.max(shakeEndMillis, System.currentTimeMillis() + durationMillis);
    }

    public static float currentShakeAmplitude() {
        long now = System.currentTimeMillis();
        if (now >= shakeEndMillis || shakeIntensity <= 0.001F) {
            shakeIntensity = 0.0F;
            return 0.0F;
        }
        float remain = (float) (shakeEndMillis - now) / 220.0F;
        return shakeIntensity * Math.min(1.0F, remain);
    }
}
