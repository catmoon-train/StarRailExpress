package io.wifi.starrailexpress.client.gui;

/**
 * 动态物理准星纯状态机：管理冲刺淡化、交互/目标阻尼微张以及 85ms/140ms 命中与击杀确认衰减曲线。
 */
public final class DynamicCrosshairState {
    public enum TargetKind {
        NONE,
        INTERACTABLE,
        COMBAT
    }

    public static final float HIT_DURATION_MS = 85.0f;
    public static final float KILL_DURATION_MS = 140.0f;

    private static final float SPRING_OMEGA = 26.0f;

    private float expand;
    private float expandVel;
    private float targetWeight;
    private float sprintAlphaFactor = 1.0f;
    private float recoilKick;
    private float hitFlash;
    private float killFlash;
    private long hitStartNanos;
    private long killStartNanos;
    private TargetKind targetKind = TargetKind.NONE;

    public void triggerHit(boolean kill, long nowNanos) {
        this.hitStartNanos = nowNanos;
        this.hitFlash = 1.0f;
        if (kill) {
            this.killStartNanos = nowNanos;
            this.killFlash = 1.0f;
        }
        this.recoilKick = Math.min(1.0f, this.recoilKick + (kill ? 0.55f : 0.35f));
    }

    public void update(float dtSeconds, TargetKind kind, boolean sprinting, long nowNanos) {
        float dt = Math.max(0.0f, Math.min(0.05f, dtSeconds));
        this.targetKind = kind == null ? TargetKind.NONE : kind;

        float baseTargetExpand = switch (this.targetKind) {
            case INTERACTABLE -> 1.0f;
            case COMBAT -> 0.72f;
            case NONE -> 0.0f;
        };
        float desiredExpand = baseTargetExpand + this.recoilKick * 0.45f;
        if (dt > 0.0f) {
            // 临界阻尼弹簧，避免低帧率或突变时产生超调抖动
            float force = -SPRING_OMEGA * SPRING_OMEGA * (this.expand - desiredExpand)
                    - 2.0f * SPRING_OMEGA * this.expandVel;
            this.expandVel += force * dt;
            this.expand = Math.max(0.0f, Math.min(1.5f, this.expand + this.expandVel * dt));

            float targetDest = this.targetKind != TargetKind.NONE ? 1.0f : 0.0f;
            this.targetWeight += (targetDest - this.targetWeight) * (1.0f - (float) Math.exp(-18.0f * dt));

            float sprintDest = sprinting ? 0.48f : 1.0f;
            this.sprintAlphaFactor += (sprintDest - this.sprintAlphaFactor) * (1.0f - (float) Math.exp(-14.0f * dt));

            this.recoilKick *= (float) Math.exp(-16.0f * dt);
            if (this.recoilKick < 0.001f) {
                this.recoilKick = 0.0f;
            }
        }

        this.hitFlash = computeFlash(nowNanos, this.hitStartNanos, HIT_DURATION_MS);
        this.killFlash = computeFlash(nowNanos, this.killStartNanos, KILL_DURATION_MS);
    }

    private static float computeFlash(long nowNanos, long startNanos, float durationMs) {
        if (startNanos <= 0L) {
            return 0.0f;
        }
        float elapsedMs = (nowNanos - startNanos) / 1_000_000.0f;
        if (elapsedMs < 0.0f || elapsedMs >= durationMs) {
            return 0.0f;
        }
        float remain = 1.0f - elapsedMs / durationMs;
        return remain * remain;
    }

    public void reset() {
        this.expand = 0.0f;
        this.expandVel = 0.0f;
        this.targetWeight = 0.0f;
        this.sprintAlphaFactor = 1.0f;
        this.recoilKick = 0.0f;
        this.hitFlash = 0.0f;
        this.killFlash = 0.0f;
        this.hitStartNanos = 0L;
        this.killStartNanos = 0L;
        this.targetKind = TargetKind.NONE;
    }

    public float getExpand() {
        return this.expand;
    }

    public float getTargetWeight() {
        return this.targetWeight;
    }

    public float getSprintAlphaFactor() {
        return this.sprintAlphaFactor;
    }

    public float getRecoilKick() {
        return this.recoilKick;
    }

    public float getHitFlash() {
        return this.hitFlash;
    }

    public float getKillFlash() {
        return this.killFlash;
    }

    public TargetKind getTargetKind() {
        return this.targetKind;
    }

    public boolean isHitActive() {
        return this.hitFlash > 0.0f || this.killFlash > 0.0f;
    }
}
