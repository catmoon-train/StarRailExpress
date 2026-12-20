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
    static final float COMBAT_EXPAND = 0.72f;

    private static final float SPRING_OMEGA = 22.0f;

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
        float dt = Float.isFinite(dtSeconds) ? Math.max(0.0f, Math.min(0.05f, dtSeconds)) : 0.0f;
        this.targetKind = kind == null ? TargetKind.NONE : kind;

        float baseTargetExpand = switch (this.targetKind) {
            case INTERACTABLE -> 1.0f;
            case COMBAT -> COMBAT_EXPAND;
            case NONE -> 0.0f;
        };
        float desiredExpand = baseTargetExpand + this.recoilKick * 0.45f;
        if (!Float.isFinite(this.expand) || !Float.isFinite(this.expandVel)) {
            this.expand = Math.max(0.0f, Math.min(1.5f, desiredExpand));
            this.expandVel = 0.0f;
        }
        if (dt > 0.0f) {
            // 闭式临界阻尼解析解：在任意帧率及掉帧 dt 下保持单调无超调稳定，避免欧拉积分发散成 NaN
            float err = this.expand - desiredExpand;
            float decay = (float) Math.exp(-SPRING_OMEGA * dt);
            float c1 = this.expandVel + SPRING_OMEGA * err;
            float nextExpand = desiredExpand + (err + c1 * dt) * decay;
            float nextVel = (this.expandVel - c1 * SPRING_OMEGA * dt) * decay;
            if (!Float.isFinite(nextExpand) || !Float.isFinite(nextVel)) {
                this.expand = Math.max(0.0f, Math.min(1.5f, desiredExpand));
                this.expandVel = 0.0f;
            } else if (nextExpand <= 0.0f) {
                this.expand = 0.0f;
                this.expandVel = Math.max(0.0f, nextVel);
            } else if (nextExpand >= 1.5f) {
                this.expand = 1.5f;
                this.expandVel = Math.min(0.0f, nextVel);
            } else if (Math.abs(nextExpand - desiredExpand) < 0.0015f && Math.abs(nextVel) < 0.01f) {
                this.expand = desiredExpand;
                this.expandVel = 0.0f;
            } else {
                this.expand = nextExpand;
                this.expandVel = nextVel;
            }

            float targetDest = this.targetKind != TargetKind.NONE ? 1.0f : 0.0f;
            if (!Float.isFinite(this.targetWeight)) {
                this.targetWeight = targetDest;
            } else {
                this.targetWeight += (targetDest - this.targetWeight) * (1.0f - (float) Math.exp(-18.0f * dt));
                if (Math.abs(targetDest - this.targetWeight) < 0.0015f) {
                    this.targetWeight = targetDest;
                }
            }

            float sprintDest = sprinting ? 0.48f : 1.0f;
            if (!Float.isFinite(this.sprintAlphaFactor)) {
                this.sprintAlphaFactor = sprintDest;
            } else {
                this.sprintAlphaFactor += (sprintDest - this.sprintAlphaFactor) * (1.0f - (float) Math.exp(-14.0f * dt));
                if (Math.abs(sprintDest - this.sprintAlphaFactor) < 0.0015f) {
                    this.sprintAlphaFactor = sprintDest;
                }
            }

            this.recoilKick *= (float) Math.exp(-16.0f * dt);
            if (!Float.isFinite(this.recoilKick) || this.recoilKick < 0.001f) {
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
