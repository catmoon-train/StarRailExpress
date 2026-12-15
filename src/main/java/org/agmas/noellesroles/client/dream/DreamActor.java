package org.agmas.noellesroles.client.dream;

import com.mojang.authlib.GameProfile;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.content.effects.DreamHallucinationAudio;
import org.agmas.noellesroles.content.effects.TrueDreamPolicy;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * 纯客户端梦境演员：支持游走、传话、凶案演出以及供玩家识破的 4 类「梦中破绽」。
 */
@Environment(EnvType.CLIENT)
public final class DreamActor extends RemotePlayer {

    public enum RoleBehavior {
        WANDER,
        MESSENGER,
        MURDER_VICTIM,
        MURDER_KILLER,
        PHANTOM_APPARITION,
        PURSUER,
        AFTERIMAGE
    }

    public enum FlawKind {
        NONE,
        DOPPELGANGER,
        TWISTED_NECK,
        STARING,
        TIME_GLITCH
    }

    /** 前三种为持续路线，其余动作演完一次后回到普通游走。 */
    public enum WanderAction {
        WALK(0), HEADLESS(0), RUN_THROUGH(0),
        WAIT(78), LOOK_BACK(38), CHECK_WRIST(44), STRETCH(57), SHIVER(48), RUB_EYES(46),
        INSPECT_FLOOR(54), WAVE(42), BOW(36), BECKON(46), SHAKE_HEAD(34), POINT(45),
        YIELD(36), SMOKE_TOSS(56);

        final int duration;

        WanderAction(int duration) {
            this.duration = duration;
        }
    }

    private static final WanderAction[] IDLE_ACTIONS = {
            WanderAction.WAIT, WanderAction.LOOK_BACK, WanderAction.CHECK_WRIST, WanderAction.STRETCH,
            WanderAction.SHIVER, WanderAction.RUB_EYES, WanderAction.INSPECT_FLOOR, WanderAction.POINT
    };
    private static final WanderAction[] GREETINGS = {
            WanderAction.WAVE, WanderAction.BOW, WanderAction.BECKON, WanderAction.SHAKE_HEAD
    };

    private WanderAction wanderAction = WanderAction.WALK;
    private @Nullable DreamActor interactionPartner;
    private int actionTicks;
    private float actionYaw;
    private int side;
    private @Nullable Vec3 glimmer;
    private int mistTicks;

    private final @Nullable UUID skinSourceUuid;
    private final PlayerSkin fallbackSkin;
    private final Component disguisedName;
    private final RoleBehavior behavior;
    private final FlawKind flawKind;

    private float targetYaw;
    private float moveSpeed;
    private final DreamSteps steps = new DreamSteps();
    private float strideSpeed;
    private int glanceTicks;
    private int pauseTicks;
    private int routeTicks;
    private int ageTicks;
    private int replayRemaining;
    private int maxLifeTicks;
    private boolean pendingRemoval;

    private @Nullable Component speechBubble;
    private int speechTicks;

    private boolean corpseState;
    private int corpseTicks;
    private float corpseYaw;

    private int directGazeTicks;
    private boolean dissolving;
    private boolean justStartedDissolving;
    private int dissolveTicks;

    private @Nullable DreamActor pairedTarget;
    private boolean murderExecuted;
    private boolean useRevolver;
    private boolean lungeAtPlayer;
    private int murderWindupTicks;

    public DreamActor(
            ClientLevel level,
            GameProfile profile,
            @Nullable UUID skinSourceUuid,
            PlayerSkin fallbackSkin,
            Component disguisedName,
            RoleBehavior behavior,
            FlawKind flawKind,
            Vec3 spawnPos,
            float initialYaw,
            ItemStack heldItem,
            int maxLifeTicks
    ) {
        super(level, profile);
        this.skinSourceUuid = skinSourceUuid;
        this.fallbackSkin = fallbackSkin;
        this.disguisedName = disguisedName;
        this.behavior = behavior;
        this.flawKind = flawKind;
        this.maxLifeTicks = maxLifeTicks;
        this.targetYaw = initialYaw;
        this.moveSpeed = behavior == RoleBehavior.MURDER_VICTIM ? 0.105F
                : (behavior == RoleBehavior.MURDER_KILLER ? 0.145F : 0.07F);
        double startY = spawnPos.y;
        this.noPhysics = false;
        this.setNoGravity(false);
        this.setSilent(true);
        this.setPos(spawnPos.x, startY, spawnPos.z);
        this.xo = this.xOld = spawnPos.x;
        this.yo = this.yOld = startY;
        this.zo = this.zOld = spawnPos.z;
        this.setYRot(initialYaw);
        this.yRotO = initialYaw;
        this.yBodyRot = this.yBodyRotO = initialYaw;
        float headYaw = flawKind == FlawKind.TWISTED_NECK ? initialYaw + 180.0F : initialYaw;
        this.yHeadRot = this.yHeadRotO = headYaw;
        this.setXRot(0.0F);
        this.xRotO = 0.0F;
        this.setCustomName(disguisedName);
        this.setCustomNameVisible(false);
        if (!heldItem.isEmpty()) {
            this.setItemSlot(EquipmentSlot.MAINHAND, heldItem.copy());
        }
    }

    @Override
    public float maxUpStep() {
        return 0.6F;
    }

    public RoleBehavior getBehavior() {
        return this.behavior;
    }

    public FlawKind getFlawKind() {
        return this.flawKind;
    }

    public boolean isDreamFlaw() {
        return this.flawKind != FlawKind.NONE;
    }

    public boolean isPhantomApparition() {
        return this.behavior == RoleBehavior.PHANTOM_APPARITION;
    }

    public boolean isDissolving() {
        return this.dissolving;
    }

    public boolean consumeJustStartedDissolving() {
        if (!this.justStartedDissolving) {
            return false;
        }
        this.justStartedDissolving = false;
        return true;
    }

    public float getDissolveProgress(float partialTick) {
        if (!this.dissolving) {
            return 0.0F;
        }
        return Mth.clamp((this.dissolveTicks + partialTick) / 8.0F, 0.0F, 1.0F);
    }

    public float opacity(float partialTick) {
        float age = ageTicks + partialTick;
        if (behavior == RoleBehavior.AFTERIMAGE) {
            float f = Mth.clamp(Math.min(age / 3F, (maxLifeTicks - age) / 7F), 0F, 1F);
            return 0.82F * f * f * (3F - 2F * f);
        }
        float fade = age / (maxLifeTicks == 0 ? 5F : 16F);
        if (maxLifeTicks == 0) fade = Math.min(fade, (replayRemaining - partialTick) / 8F);
        if (corpseState) fade = Math.min(fade, (95 - corpseTicks - partialTick) / 16F);
        else if (maxLifeTicks > 0) fade = Math.min(fade, (maxLifeTicks - age) / 16F);
        if (dissolving) fade = Math.min(fade, 1F - getDissolveProgress(partialTick));
        fade = Mth.clamp(fade, 0F, 1F);
        return fade * fade * (3F - 2F * fade);
    }

    void fadeAway() {
        maxLifeTicks = Math.min(maxLifeTicks, ageTicks + 16);
    }

    public int getAgeTicks() {
        return this.ageTicks;
    }

    public Component getDisguisedName() {
        return this.disguisedName;
    }

    public boolean isPendingRemoval() {
        return this.pendingRemoval;
    }

    public void markRemovedFromDream() {
        this.pendingRemoval = true;
    }

    public boolean isCorpseState() {
        return this.corpseState;
    }

    public boolean hasExecutedMurder() {
        return this.murderExecuted;
    }

    public void setMoveSpeed(float speed) {
        this.moveSpeed = speed;
    }

    public void setTargetYaw(float yaw) {
        this.targetYaw = yaw;
    }

    public void setPauseTicks(int ticks) {
        this.pauseTicks = Math.max(0, ticks);
    }

    private boolean ordinaryPassenger() {
        return behavior == RoleBehavior.WANDER && flawKind == FlawKind.NONE && maxLifeTicks > 0
                && !corpseState && !pendingRemoval;
    }

    public WanderAction getWanderAction() {
        return ordinaryPassenger() ? wanderAction : WanderAction.WALK;
    }

    public void setWanderAction(WanderAction action) {
        setWanderAction(action, null);
    }

    /** 互动默认看梦境镜头；传入同场乘客可编排对话。不会驱动对方，也不修改其状态。 */
    public void setWanderAction(WanderAction action, @Nullable DreamActor partner) {
        if (!ordinaryPassenger()) return;
        wanderAction = action;
        interactionPartner = partner;
        actionTicks = 0;
        actionYaw = getYRot();
        side = (getId() & 1) == 0 ? 1 : -1;
        glimmer = null;
        mistTicks = 0;
        glanceTicks = routeTicks = pauseTicks = 0;
        targetYaw = actionYaw;
        setSprinting(action == WanderAction.RUN_THROUGH);
    }

    float actionTime(float partialTick) {
        return Math.max(0F, actionTicks - 1 + partialTick);
    }

    public void configureMurderPair(DreamActor target, boolean useRevolver) {
        this.pairedTarget = target;
        this.useRevolver = useRevolver;
    }

    public void triggerPlayerLunge() {
        this.lungeAtPlayer = true;
    }

    public void say(Component line, int durationTicks) {
        this.speechBubble = line;
        this.speechTicks = Math.max(1, durationTicks);
    }

    public @Nullable Component getSpeechBubble() {
        return this.speechTicks > 0 ? this.speechBubble : null;
    }

    public void becomeCorpse() {
        this.corpseState = true;
        this.corpseTicks = 0;
        this.corpseYaw = this.getYRot();
        this.hurtTime = 10;
        this.hurtDuration = 10;
        this.setPose(Pose.SLEEPING);
        this.setDeltaMovement(Vec3.ZERO);
        this.yBodyRot = this.yBodyRotO = this.corpseYaw;
        this.yHeadRot = this.yHeadRotO = this.corpseYaw;
        this.speechTicks = 0;
        this.speechBubble = null;
    }

    void replayStep(Vec3 pos, float yaw, float bodyYaw, float pitch, boolean sneaking, int remaining) {
        replayRemaining = remaining;
        ageTicks++;
        tickCount++;
        xo = xOld = getX();
        yo = yOld = getY();
        zo = zOld = getZ();
        yRotO = getYRot();
        yBodyRotO = yBodyRot;
        yHeadRotO = yHeadRot;
        xRotO = getXRot();
        double distance = Math.hypot(pos.x - getX(), pos.z - getZ());
        walkAnimation.update((float) Math.min(1, distance * 4), 0.35F);
        setShiftKeyDown(sneaking);
        setPose(sneaking ? Pose.CROUCHING : Pose.STANDING);
        setPos(pos);
        if (onGround()) steps.advance(this, distance, sneaking, 0.065F);
        setYRot(yaw);
        yBodyRot = bodyYaw;
        yHeadRot = yaw;
        setXRot(pitch);
    }

    public void tickActor(Vec3 dreamCameraPos, RandomSource rng) {
        tickActor(dreamCameraPos, Vec3.ZERO, rng);
    }

    public void tickActor(Vec3 dreamCameraPos, Vec3 cameraLookDir, RandomSource rng) {
        this.tickCount++;
        this.ageTicks++;
        // 未加入 ClientLevel 实体表时必须手动推进旧位置与挥臂动画，否则渲染插值会撕裂或抖动。
        this.xo = this.xOld = this.getX();
        this.yo = this.yOld = this.getY();
        this.zo = this.zOld = this.getZ();
        this.yRotO = this.getYRot();
        this.xRotO = this.getXRot();
        this.yBodyRotO = this.yBodyRot;
        this.yHeadRotO = this.yHeadRot;
        this.oAttackAnim = this.attackAnim;
        this.updateSwingTime();

        if (this.hurtTime > 0) {
            this.hurtTime--;
        }
        if (this.speechTicks > 0) {
            this.speechTicks--;
        }

        if (this.corpseState) {
            this.corpseTicks++;
            this.setPose(Pose.SLEEPING);
            this.yBodyRot = this.yBodyRotO = this.corpseYaw;
            this.yHeadRot = this.yHeadRotO = this.corpseYaw;
            this.walkAnimation.update(0.0F, 0.35F);
            this.walkAnimation.setSpeed(0.0F);
            if (this.corpseTicks >= 95) {
                this.pendingRemoval = true;
            }
            return;
        }

        if (this.maxLifeTicks > 0 && this.ageTicks >= this.maxLifeTicks) {
            this.pendingRemoval = true;
            return;
        }

        if (!DreamGround.supported(level(), position(), 0.65D)
                || level().getBlockCollisions(this, getBoundingBox().deflate(0.001D)).iterator().hasNext()) {
            this.pendingRemoval = true;
            return;
        }
        if (this.flawKind == FlawKind.TIME_GLITCH && this.ageTicks % 68 < 14) {
            // 时间停顿而不是瞬移回出生点，避免穿过已经关闭的门。
            applyPhysicsStep(0.0F);
            return;
        }

        switch (this.behavior) {
            case WANDER -> {
                if (ordinaryPassenger() && tickPassenger(dreamCameraPos)) return;
                tickWander(dreamCameraPos, rng);
                if (flawKind != FlawKind.TWISTED_NECK && flawKind != FlawKind.STARING) {
                    glanceAround(dreamCameraPos, rng);
                }
            }
            case PURSUER -> {
                Vec3 to = dreamCameraPos.subtract(getEyePosition());
                targetYaw = (float) Math.toDegrees(Math.atan2(to.z, to.x)) - 90F;
                stepYawTowardTarget(16F);
                applyPhysicsStep(to.horizontalDistanceSqr() > 0.94 ? Math.min(0.29F, ageTicks * 0.005F) : 0);
                if (ageTicks == TrueDreamPolicy.HUNT_TICKS - 15) swing(InteractionHand.MAIN_HAND);
            }
            case AFTERIMAGE -> applyPhysicsStep(0.115F);
            case MESSENGER -> tickMessenger(dreamCameraPos);
            case MURDER_VICTIM -> tickVictim(rng);
            case MURDER_KILLER -> tickKiller(dreamCameraPos);
            case PHANTOM_APPARITION -> tickApparition(dreamCameraPos, cameraLookDir);
        }
    }

    private void tickApparition(Vec3 dreamCameraPos, Vec3 cameraLookDir) {
        Vec3 eye = this.getEyePosition();
        double dx = dreamCameraPos.x - this.getX();
        double dy = dreamCameraPos.y - eye.y;
        double dz = dreamCameraPos.z - this.getZ();
        double horiz = Math.hypot(dx, dz);
        if (horiz > 1.0E-4D) {
            float faceYaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0D);
            this.targetYaw = faceYaw;
            stepYawTowardTarget(16.0F);
            float facePitch = (float) Mth.clamp(-Math.toDegrees(Math.atan2(dy, horiz)), -45.0D, 45.0D);
            this.setXRot(facePitch);
        }

        if (this.dissolving) {
            this.dissolveTicks++;
            applyPhysicsStep(0.0F);
            if (this.dissolveTicks >= 8) {
                this.pendingRemoval = true;
            }
            return;
        }

        applyPhysicsStep(this.ageTicks <= 10 ? 0.025F : 0.0F);

        Vec3 targetCenter = this.position().add(0.0D, 1.35D, 0.0D);
        Vec3 toActor = targetCenter.subtract(dreamCameraPos);
        double distSqr = toActor.lengthSqr();
        double lookDot = 0.0D;
        boolean visible = false;
        if (distSqr > 1.0E-4D && cameraLookDir.lengthSqr() > 1.0E-4D) {
            Vec3 normToActor = toActor.normalize();
            lookDot = cameraLookDir.normalize().dot(normToActor);
            if (lookDot > 0.72D) {
                HitResult hit = this.level().clip(new ClipContext(
                        dreamCameraPos,
                        targetCenter,
                        ClipContext.Block.COLLIDER,
                        ClipContext.Fluid.NONE,
                        this));
                visible = hit.getType() == HitResult.Type.MISS;
            }
        }
        if (visible && lookDot > 0.90D) {
            this.directGazeTicks++;
        } else {
            this.directGazeTicks = Math.max(0, this.directGazeTicks - 1);
        }

        boolean dissolve = DreamHallucinationAudio.shouldDissolveApparition(
                distSqr, visible ? lookDot : 0.0D, this.directGazeTicks, this.ageTicks, this.maxLifeTicks);
        if (dissolve) {
            this.dissolving = true;
            this.justStartedDissolving = true;
            this.dissolveTicks = 0;
        }
    }

    private void glanceAround(Vec3 camera, RandomSource rng) {
        Vec3 toward = camera.subtract(getEyePosition());
        if (glanceTicks == 0 && toward.lengthSqr() < 36 && rng.nextInt(95) == 0
                && level().clip(new ClipContext(getEyePosition(), camera, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, this)).getType() == HitResult.Type.MISS) {
            glanceTicks = 14 + rng.nextInt(14);
        }
        float offset = Mth.clamp(Mth.wrapDegrees(targetYaw - getYRot()), -28F, 28F);
        float pitch = 1.5F * Mth.sin((ageTicks + getId()) * 0.065F);
        if (glanceTicks > 0) {
            glanceTicks--;
            float yaw = (float) Math.toDegrees(Math.atan2(toward.z, toward.x)) - 90F;
            offset = Mth.clamp(Mth.wrapDegrees(yaw - getYRot()), -52F, 52F);
            pitch = (float) Mth.clamp(-Math.toDegrees(Math.atan2(toward.y, toward.horizontalDistance())), -24D, 24D);
        } else if (pauseTicks > 0) {
            offset += 17F * Mth.sin((ageTicks + getId()) * 0.072F);
        }
        yHeadRot = Mth.rotLerp(0.22F, yHeadRotO, getYRot() + offset);
        setXRot(Mth.lerp(0.18F, getXRot(), pitch));
    }

    /** 返回 false 时由原游走路线和视线接管。 */
    private boolean tickPassenger(Vec3 camera) {
        if (wanderAction.duration > 0 && actionTicks >= wanderAction.duration) {
            setWanderAction(WanderAction.WALK);
        }
        if (wanderAction == WanderAction.WALK || wanderAction == WanderAction.HEADLESS) return false;
        if (pauseTicks > 0) {
            pauseTicks--;
            applyPhysicsStep(0F);
            return true;
        }
        actionTicks++;
        float speed = 0F;
        float offset = 0F;
        float pitch = 0F;
        float travelYaw = getYRot();
        float blend = Mth.clamp(Math.min(actionTicks, wanderAction.duration - actionTicks) / 7F, 0F, 1F);
        switch (wanderAction) {
            case RUN_THROUGH -> {
                // 沿导演给的朝向跑过，前路受阻就收步淡出，不掉头追人。
                stepYawTowardTarget(12F);
                travelYaw = getYRot();
                if (horizontalCollision || !passable(travelYaw, 0.52D)) {
                    fadeAway();
                    strideSpeed = 0;
                } else if (maxLifeTicks - ageTicks > 16) {
                    speed = Mth.clamp(moveSpeed * 3.5F, 0.19F, 0.29F);
                }
                pitch = 7F;
            }
            case WAIT -> {
                offset = 48F * Mth.sin(actionTicks * 0.092F) * blend;
                pitch = -8F * blend;
            }
            case LOOK_BACK -> {
                targetYaw = actionYaw + side * 42F * blend;
                stepYawTowardTarget(8F);
                offset = side * 66F * blend;
                speed = moveSpeed * 0.55F;
            }
            case CHECK_WRIST -> { offset = 16F * blend; pitch = 36F * blend; }
            case STRETCH -> pitch = -27F * blend;
            case SHIVER -> pitch = (18F + 3F * Mth.sin(actionTicks * 1.5F)) * blend;
            case RUB_EYES -> pitch = 12F * blend;
            case INSPECT_FLOOR -> {
                pitch = 63F * blend;
                offset = 16F * Mth.sin(actionTicks * 0.15F) * blend;
            }
            case POINT -> offset = 32F * blend;
            case WAVE, BOW, BECKON, SHAKE_HEAD, YIELD -> {
                DreamActor partner = interactionPartner;
                Vec3 eye = partner == null ? camera : partner.getEyePosition();
                if ((partner != null && (partner == this || partner.level() != level()
                        || partner.isPendingRemoval() || partner.isCorpseState())) || !canGreet(eye)) {
                    setWanderAction(WanderAction.WALK);
                    return false;
                }
                Vec3 to = eye.subtract(getEyePosition());
                targetYaw = (float) Math.toDegrees(Math.atan2(to.z, to.x)) - 90F;
                stepYawTowardTarget(13F);
                offset = Mth.clamp(Mth.wrapDegrees(targetYaw - getYRot()), -55F, 55F);
                pitch = (float) Mth.clamp(-Math.toDegrees(Math.atan2(to.y, to.horizontalDistance())), -22, 22);
                if (wanderAction == WanderAction.BOW) pitch += 39F * Mth.sin(actionTicks * Mth.PI / wanderAction.duration);
                if (wanderAction == WanderAction.SHAKE_HEAD) offset += 26F * Mth.sin(actionTicks * 0.48F) * blend;
                if (wanderAction == WanderAction.YIELD) {
                    if (actionTicks == 1 && !passable(actionYaw + side * 90F, 0.85D)) side = -side;
                    travelYaw = actionYaw + side * 90F;
                    if (actionTicks <= 13 && passable(travelYaw, 0.45D)) speed = 0.08F;
                }
            }
            case SMOKE_TOSS -> {
                tickMist();
                pitch = actionTicks < 17 ? -10F : 22F * blend;
            }
        }
        yHeadRot = Mth.rotLerp(0.32F, yHeadRotO, getYRot() + offset);
        setXRot(Mth.lerp(0.3F, getXRot(), pitch));
        applyPhysicsStep(speed, travelYaw);
        return true;
    }

    private boolean canGreet(Vec3 eye) {
        double distance = eye.distanceToSqr(getEyePosition());
        return distance > 0.16D && distance < 49D && level().clip(new ClipContext(getEyePosition(), eye,
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this)).getType() == HitResult.Type.MISS;
    }

    private boolean passable(float yaw, double distance) {
        Vec3 ahead = Vec3.directionFromRotation(0F, yaw).scale(distance);
        return DreamGround.clear(this, position().add(ahead)) && hasFloorAhead(ahead)
                && level().noCollision(this, getBoundingBox().expandTowards(ahead));
    }

    // 只画一条逐段裁剪的幻光曲线；没有实体、物品使用、命中或世界写入。
    private void tickMist() {
        int frame = actionTicks - 16;
        if (frame < 0) return;
        ClientLevel world = (ClientLevel) level();
        if (frame == 0) glimmer = getEyePosition().add(0, -0.24D, 0);
        if (glimmer == null) return;
        if (mistTicks == 0) {
            double t = frame / 16D;
            Vec3 forward = Vec3.directionFromRotation(0F, actionYaw);
            Vec3 next = position().add(forward.scale(0.45D + 2.5D * t))
                    .add(-forward.z * 0.28D, 1.38D + 2.8D * t * (1D - t) - 1.25D * t, forward.x * 0.28D);
            if (!world.hasChunkAt(BlockPos.containing(next))) {
                glimmer = null;
                return;
            }
            HitResult hit = world.clip(new ClipContext(glimmer, next, ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE, this));
            if (hit.getType() == HitResult.Type.MISS) {
                glimmer = next;
                DreamParticles.add(world, ParticleTypes.END_ROD, next.x, next.y, next.z, 0, 0, 0);
                if (frame < 16) return;
            }
        }
        for (int i = 0; i < 3; i++) {
            double a = mistTicks * 0.8D + i * 2.094D;
            DreamParticles.add(world, ParticleTypes.CLOUD, glimmer.x, glimmer.y, glimmer.z,
                    Math.cos(a) * 0.045D, 0.035D, Math.sin(a) * 0.045D);
        }
        if (++mistTicks >= 9) glimmer = null;
    }

    private void tickWander(Vec3 camera, RandomSource rng) {
        if (this.flawKind == FlawKind.STARING) {
            this.targetYaw = (float) Math.toDegrees(Math.atan2(camera.z - getZ(), camera.x - getX())) - 90.0F;
            stepYawTowardTarget(5.0F);
            applyPhysicsStep(0.0F);
            return;
        }
        if (this.pauseTicks > 0) {
            this.pauseTicks--;
            applyPhysicsStep(0.0F);
            return;
        }
        if (this.routeTicks <= 0 || this.horizontalCollision) {
            chooseRoute(rng);
        }
        stepYawTowardTarget(7.0F);
        boolean aligned = Math.abs(Mth.wrapDegrees(this.targetYaw - this.getYRot())) < 12.0F;
        if (!aligned || this.routeTicks <= 0) {
            applyPhysicsStep(0.0F);
            return;
        }
        applyPhysicsStep(this.moveSpeed);
        if (--this.routeTicks == 0 && wanderAction != WanderAction.HEADLESS && rng.nextFloat() < 0.45F) {
            if (!ordinaryPassenger()) {
                this.pauseTicks = 18 + rng.nextInt(33);
            } else if (canGreet(camera) && rng.nextBoolean()) {
                setWanderAction(camera.distanceToSqr(getEyePosition()) < 4D ? WanderAction.YIELD
                        : GREETINGS[rng.nextInt(GREETINGS.length)]);
            } else {
                setWanderAction(IDLE_ACTIONS[rng.nextInt(IDLE_ACTIONS.length)]);
            }
        }
    }

    private void chooseRoute(RandomSource rng) {
        // 先尝试沿走廊直行，碰壁时试两侧，最后才回头。选定之后走完一段再决策。
        float side = rng.nextBoolean() ? 90.0F : -90.0F;
        float facing = Math.round(this.getYRot() / 90.0F) * 90.0F;
        for (float turn : new float[]{0.0F, side, -side, 180.0F}) {
            float yaw = facing + turn;
            if (turn == 0.0F && this.horizontalCollision) {
                continue;
            }
            Vec3 ahead = Vec3.directionFromRotation(0.0F, yaw).scale(0.9D);
            if (this.level().noCollision(this, getBoundingBox().expandTowards(ahead)) && hasFloorAhead(ahead)) {
                this.targetYaw = yaw;
                this.routeTicks = 45 + rng.nextInt(46);
                return;
            }
        }
        this.routeTicks = 0;
        this.pauseTicks = 20;
    }

    private boolean hasFloorAhead(Vec3 offset) {
        return DreamGround.supported(level(), position().add(offset), 0.6D);
    }

    private void tickMessenger(Vec3 dreamCameraPos) {
        double dx = dreamCameraPos.x - this.getX();
        double dz = dreamCameraPos.z - this.getZ();
        float faceCameraYaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0D);
        if (this.ageTicks < 112) {
            this.targetYaw = faceCameraYaw;
            stepYawTowardTarget(8.0F);
            applyPhysicsStep(this.ageTicks < 40 && dx * dx + dz * dz > 4.0D ? 0.06F : 0.0F);
        } else {
            if (this.ageTicks == 112) {
                this.targetYaw = faceCameraYaw + 180.0F;
            }
            stepYawTowardTarget(9.0F);
            applyPhysicsStep(this.ageTicks < 130 ? 0.0F : 0.075F);
        }
    }


    private void tickVictim(RandomSource rng) {
        if (this.pairedTarget != null) {
            double dx = this.getX() - this.pairedTarget.getX();
            double dz = this.getZ() - this.pairedTarget.getZ();
            if (dx * dx + dz * dz > 0.02D) {
                this.targetYaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0D);
            }
        } else if (rng.nextInt(20) == 0) {
            this.targetYaw += (rng.nextFloat() - 0.5F) * 70.0F;
        }
        stepYawTowardTarget(14.0F);
        applyPhysicsStep(this.moveSpeed);
    }

    private void tickKiller(Vec3 dreamCameraPos) {
        if (this.murderExecuted) {
            if (this.lungeAtPlayer) {
                double dx = dreamCameraPos.x - this.getX();
                double dz = dreamCameraPos.z - this.getZ();
                double distSq = dx * dx + dz * dz;
                this.targetYaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0D);
                stepYawTowardTarget(24.0F);
                applyPhysicsStep(0.22F);
                if (distSq < 2.2D || this.ageTicks > this.murderWindupTicks + 26) {
                    this.swing(InteractionHand.MAIN_HAND);
                    this.pendingRemoval = true;
                }
                return;
            }
            if (this.ageTicks < this.murderWindupTicks + 24) {
                applyPhysicsStep(0.0F);
            } else {
                stepYawTowardTarget(12.0F);
                applyPhysicsStep(0.14F);
            }
            return;
        }
        if (this.pairedTarget == null || this.pairedTarget.isPendingRemoval()) {
            this.pendingRemoval = true;
            return;
        }
        double dx = this.pairedTarget.getX() - this.getX();
        double dz = this.pairedTarget.getZ() - this.getZ();
        double dist = Math.hypot(dx, dz);
        this.targetYaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0D);
        stepYawTowardTarget(18.0F);

        if (this.useRevolver) {
            this.setPose(Pose.STANDING);
            applyPhysicsStep(dist > 4.6D ? 0.13F : 0.0F);
            return;
        }
        applyPhysicsStep(dist > 1.2D ? this.moveSpeed : 0.04F);
    }

    public boolean tryExecuteMurderStep() {
        if (this.pendingRemoval || this.murderExecuted || this.pairedTarget == null || this.pairedTarget.isPendingRemoval()) {
            return false;
        }
        double distSqr = this.distanceToSqr(this.pairedTarget);
        if (this.ageTicks < 35 || distSqr > (this.useRevolver ? 121.0D : 2.4D)
                || !hasLineOfSight(this.pairedTarget)) {
            return false;
        }
        this.swing(InteractionHand.MAIN_HAND);
        this.pairedTarget.becomeCorpse();
        this.murderExecuted = true;
        this.murderWindupTicks = this.ageTicks;
        this.targetYaw += 150.0F;
        return true;
    }

    private void stepYawTowardTarget(float maxStep) {
        float turn = Mth.wrapDegrees(targetYaw - getYRot());
        float nextYaw = getYRot() + Mth.clamp(turn * 0.3F, -maxStep, maxStep);
        this.setYRot(nextYaw);
        this.yBodyRot = Mth.rotLerp(0.48F, yBodyRot, nextYaw);
        this.yHeadRot = this.flawKind == FlawKind.TWISTED_NECK ? nextYaw + 180.0F : nextYaw;
    }

    private void applyPhysicsStep(float speed) {
        applyPhysicsStep(speed, getYRot());
    }

    private void applyPhysicsStep(float speed, float travelYaw) {
        if (behavior == RoleBehavior.WANDER || behavior == RoleBehavior.MESSENGER) {
            float pace = 1F + 0.045F * Mth.sin((getId() + ageTicks) * 0.19F);
            speed = Mth.lerp(speed > strideSpeed ? 0.25F : 0.42F, strideSpeed, speed * pace);
            if (speed < 0.002F) speed = 0F;
        }
        Vec3 direction = Vec3.directionFromRotation(0.0F, travelYaw);
        if (speed > 0.0F && (!hasFloorAhead(direction.scale(speed)) || !hasFloorAhead(direction.scale(0.45D))
                || (ordinaryPassenger() && !DreamGround.clear(this, position().add(direction.scale(speed)))))) {
            speed = 0.0F;
            this.routeTicks = 0;
            if (ordinaryPassenger() && wanderAction == WanderAction.RUN_THROUGH) fadeAway();
        }
        double vy = (this.getDeltaMovement().y - 0.08D) * 0.98D;
        this.move(MoverType.SELF, new Vec3(direction.x * speed, vy, direction.z * speed));
        this.setDeltaMovement(0.0D, this.verticalCollision ? 0.0D : vy, 0.0D);
        float moved = (float) Math.hypot(this.getX() - this.xo, this.getZ() - this.zo);
        strideSpeed = moved;
        this.walkAnimation.update(Math.min(1F, moved * 4.6F), 0.35F);
        if (onGround() && behavior != RoleBehavior.AFTERIMAGE && !isPhantomApparition()) {
            steps.advance(this, moved, false, 0.075F);
        }
    }

    // 只借用皮肤，不能把死者的旁观模式交给玩家渲染器，否则只显示头部。
    private @Nullable PlayerInfo skinSource() {
        if (this.skinSourceUuid == null) {
            return null;
        }
        ClientPacketListener connection = Minecraft.getInstance().getConnection();
        return connection == null ? null : connection.getPlayerInfo(this.skinSourceUuid);
    }

    @Override
    public PlayerSkin getSkin() {
        PlayerInfo info = skinSource();
        return info != null && info.getSkin() != null ? info.getSkin() : this.fallbackSkin;
    }

    @Override
    public boolean isSpectator() {
        return false;
    }

    @Override
    public boolean isModelPartShown(PlayerModelPart part) {
        return true;
    }

    @Override
    public Component getDisplayName() {
        return this.disguisedName;
    }

    @Override
    public boolean shouldShowName() {
        return false;
    }

    @Override
    public void tick() {
    }

    @Override
    public void aiStep() {
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return false;
    }

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        return true;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean isAttackable() {
        return false;
    }

    @Override
    public boolean skipAttackInteraction(Entity entity) {
        return true;
    }
}
