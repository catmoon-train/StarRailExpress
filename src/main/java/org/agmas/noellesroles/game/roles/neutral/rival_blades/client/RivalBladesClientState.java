package org.agmas.noellesroles.game.roles.neutral.rival_blades.client;

import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import io.wifi.starrailexpress.client.SREClient;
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

    private static @Nullable RivalBladeClashStateS2CPacket clashState = null;
    /** 「角争」本地发光截止的客户端世界刻；仅本地施法者客户端生效。 */
    private static long jiaoZhengGlowUntilGameTime = -1L;
    private static boolean jiaoZhengGlowWasActive = false;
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

    /**
     * 本地格挡预判：右键按下瞬间就开始播抬手动作，等服务器确认的 {@code isUsingItem} 接管。
     *
     * <p>服务端确认至少要往返回一个 tick，这段时间里若不预判，玩家会觉得「按了没反应」。
     * 预判只影响第一/第三人称的姿势表现，不参与任何命中与伤害判定。</p>
     */
    private static long localParryUntilMillis = 0L;

    /** 本机玩家按下格挡：立刻开始抬手动作，持续时长覆盖一个服务端往返。 */
    public static void triggerLocalParry() {
        localParryUntilMillis = System.currentTimeMillis() + 500L;
    }

    /** 本机是否处于格挡预判中（0~1 的抬起进度，返回 -1 表示未预判）。 */
    public static float localParryProgress() {
        long now = System.currentTimeMillis();
        if (now >= localParryUntilMillis) {
            return -1.0F;
        }
        // 抬手 120ms 到位，其余时间保持举起，保证动作不会在服务端确认前回弹。
        long remaining = localParryUntilMillis - now;
        return remaining > 380L ? Math.min(1.0F, (500L - remaining) / 120.0F) : 1.0F;
    }

    // ---------------------------------------------------------------------
    // 翻滚动作（与「回声站」翻滚表现一致：整周前滚 + 起落收身 + 第一人称收手）
    // ---------------------------------------------------------------------

    /** 翻滚动作总时长（毫秒）：对应服务端 8 tick 的位移，略长一点让收势更自然。 */
    public static final long ROLL_DURATION_MILLIS = 400L;

    private record RollAnim(long startMillis, float dirX, float dirZ) {
    }

    private static final Map<UUID, RollAnim> ROLLS = new HashMap<>();
    /** 本机按下的翻滚方向（预测用），服务端 FX 到达后即被覆盖。 */
    private static RollAnim localRoll = null;

    /** 记录一次翻滚动作；{@code dirX/dirZ} 是世界坐标下的水平方向。 */
    public static void startRoll(UUID actorId, float dirX, float dirZ) {
        ROLLS.put(actorId, new RollAnim(System.currentTimeMillis(), dirX, dirZ));
    }

    /** 记录本机预测的翻滚（在手感上省掉一个服务端往返），方向由客户端输入算出。 */
    public static void startLocalRollPredicted(float dirX, float dirZ) {
        long now = System.currentTimeMillis();
        localRoll = new RollAnim(now, dirX, dirZ);
        Minecraft client = Minecraft.getInstance();
        if (client.player != null) {
            ROLLS.put(client.player.getUUID(), localRoll);
        }
    }

    /**
     * 查询某玩家的翻滚进度。
     *
     * @return 0~1 的进度；返回 {@code -1} 表示当前没有翻滚动作
     */
    public static float rollProgress(UUID actorId) {
        RollAnim anim = ROLLS.get(actorId);
        if (anim == null) {
            return -1.0F;
        }
        long elapsed = System.currentTimeMillis() - anim.startMillis();
        if (elapsed >= ROLL_DURATION_MILLIS) {
            ROLLS.remove(actorId);
            return -1.0F;
        }
        return Math.max(0.0F, Math.min(1.0F, (float) elapsed / (float) ROLL_DURATION_MILLIS));
    }

    /** 翻滚的世界方向（用于让翻滚沿移动方向绕体旋转），没有动作时返回 {@code null}。 */
    public static @Nullable Vec3 rollDirection(UUID actorId) {
        RollAnim anim = ROLLS.get(actorId);
        if (anim == null) {
            return null;
        }
        if (System.currentTimeMillis() - anim.startMillis() >= ROLL_DURATION_MILLIS) {
            return null;
        }
        return new Vec3(anim.dirX(), 0.0, anim.dirZ());
    }

    /** 本机是否正在翻滚（用于锁住移动输入与镜头表现）。 */
    public static boolean localRolling() {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null) {
            return false;
        }
        float progress = rollProgress(client.player.getUUID());
        return progress >= 0.0F && progress < 1.0F;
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
        localParryUntilMillis = 0L;
        ROLLS.clear();
        localRoll = null;
        jiaoZhengGlowUntilGameTime = -1L;
        jiaoZhengGlowWasActive = false;
    }

    /** 收到「角争」仅自己可见的发光通知：以客户端世界刻计算持续时长。 */
    public static void applyJiaoZhengGlow(int durationTicks) {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null || durationTicks <= 0) {
            jiaoZhengGlowUntilGameTime = -1L;
        } else {
            jiaoZhengGlowUntilGameTime = client.level.getGameTime() + durationTicks;
        }
        jiaoZhengGlowWasActive = isJiaoZhengGlowActive();
        SREClient.cachedHighLightMap.clear();
    }

    public static boolean isJiaoZhengGlowActive() {
        Minecraft client = Minecraft.getInstance();
        return client.level != null && client.player != null
                && client.level.getGameTime() <= jiaoZhengGlowUntilGameTime;
    }

    /** 发光状态切换时清一次轮廓缓存，避免残留或延迟显示。 */
    public static void tickJiaoZhengGlow() {
        boolean active = isJiaoZhengGlowActive();
        if (active != jiaoZhengGlowWasActive) {
            jiaoZhengGlowWasActive = active;
            SREClient.cachedHighLightMap.clear();
        }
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

    public static void triggerOptimisticLocalSwing(UUID selfId,
            org.agmas.noellesroles.content.item.RivalDuelWeaponItem.Move move) {
        startSwing(selfId, switch (move) {
            case SWEEP -> MOVE_SWEEP;
            case UPPERCUT -> MOVE_UP_SLASH;
            case THRUST -> MOVE_THRUST;
            case CLEAVE -> MOVE_CLEAVE;
        }, 240L);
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
