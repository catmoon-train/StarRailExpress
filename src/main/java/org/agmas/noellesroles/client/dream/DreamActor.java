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
        PHANTOM_APPARITION
    }

    public enum FlawKind {
        NONE,
        DOPPELGANGER,
        TWISTED_NECK,
        FLOATING,
        TIME_GLITCH
    }

    private final @Nullable UUID skinSourceUuid;
    private final PlayerSkin fallbackSkin;
    private final Component disguisedName;
    private final RoleBehavior behavior;
    private final FlawKind flawKind;
    private final Vec3 glitchOrigin;

    private float targetYaw;
    private float moveSpeed;
    private int pauseTicks;
    private int ageTicks;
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
        this.moveSpeed = behavior == RoleBehavior.MURDER_VICTIM ? 0.165F
                : (behavior == RoleBehavior.MURDER_KILLER ? 0.18F : 0.085F);

        double startY = flawKind == FlawKind.FLOATING ? spawnPos.y + 0.42D : spawnPos.y;
        this.glitchOrigin = new Vec3(spawnPos.x, startY, spawnPos.z);

        this.noPhysics = flawKind == FlawKind.FLOATING;
        this.setNoGravity(flawKind == FlawKind.FLOATING);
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

        if (this.flawKind == FlawKind.TIME_GLITCH && this.ageTicks % 28 == 0) {
            this.setPos(this.glitchOrigin.x, this.glitchOrigin.y, this.glitchOrigin.z);
            this.xo = this.xOld = this.glitchOrigin.x;
            this.yo = this.yOld = this.glitchOrigin.y;
            this.zo = this.zOld = this.glitchOrigin.z;
        }

        switch (this.behavior) {
            case WANDER -> tickWander(rng);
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
            applyPhysicsStep(0.0F, false);
            if (this.dissolveTicks >= 8) {
                this.pendingRemoval = true;
            }
            return;
        }

        applyPhysicsStep(this.ageTicks <= 10 ? 0.025F : 0.0F, false);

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

    private void tickWander(RandomSource rng) {
        if (this.flawKind == FlawKind.FLOATING) {
            stepYawTowardTarget(6.0F);
            double yawRad = Math.toRadians(this.getYRot());
            double hoverY = this.glitchOrigin.y + Math.sin(this.ageTicks * 0.14D) * 0.12D;
            this.setPos(
                    this.getX() - Math.sin(yawRad) * 0.055D,
                    hoverY,
                    this.getZ() + Math.cos(yawRad) * 0.055D
            );
            this.walkAnimation.setSpeed(0.0F);
            if (this.ageTicks % 45 == 0) {
                this.targetYaw += 110.0F;
            }
            return;
        }
        if (this.pauseTicks > 0) {
            this.pauseTicks--;
            applyPhysicsStep(0.0F, false);
            return;
        }
        if (rng.nextInt(55) == 0) {
            this.pauseTicks = 12 + rng.nextInt(25);
        } else if (rng.nextInt(32) == 0) {
            this.targetYaw += (rng.nextFloat() - 0.5F) * 95.0F;
        }
        stepYawTowardTarget(10.0F);
        applyPhysicsStep(this.moveSpeed, false);
        if (this.horizontalCollision) {
            this.targetYaw += rng.nextBoolean() ? 105.0F : -105.0F;
        }
    }

    private void tickMessenger(Vec3 dreamCameraPos) {
        double dx = dreamCameraPos.x - this.getX();
        double dz = dreamCameraPos.z - this.getZ();
        float faceCameraYaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0D);
        if (this.ageTicks < 24) {
            this.targetYaw = faceCameraYaw;
            stepYawTowardTarget(12.0F);
            applyPhysicsStep(0.075F, false);
        } else if (this.ageTicks < 92) {
            this.targetYaw = faceCameraYaw;
            stepYawTowardTarget(8.0F);
            applyPhysicsStep(0.0F, false);
        } else {
            if (this.ageTicks == 92) {
                this.targetYaw = faceCameraYaw + 145.0F;
            }
            stepYawTowardTarget(12.0F);
            applyPhysicsStep(0.11F, false);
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
        applyPhysicsStep(this.moveSpeed, false);
        if (this.horizontalCollision) {
            this.targetYaw += rng.nextBoolean() ? 85.0F : -85.0F;
        }
    }

    private void tickKiller(Vec3 dreamCameraPos) {
        if (this.murderExecuted) {
            if (this.lungeAtPlayer) {
                double dx = dreamCameraPos.x - this.getX();
                double dz = dreamCameraPos.z - this.getZ();
                double distSq = dx * dx + dz * dz;
                this.targetYaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0D);
                stepYawTowardTarget(24.0F);
                applyPhysicsStep(0.22F, false);
                if (distSq < 2.2D || this.ageTicks > this.murderWindupTicks + 26) {
                    this.swing(InteractionHand.MAIN_HAND);
                    this.pendingRemoval = true;
                }
                return;
            }
            if (this.ageTicks < this.murderWindupTicks + 24) {
                applyPhysicsStep(0.0F, false);
            } else {
                stepYawTowardTarget(12.0F);
                applyPhysicsStep(0.14F, false);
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
            applyPhysicsStep(dist > 4.6D ? 0.13F : 0.0F, false);
            return;
        }
        applyPhysicsStep(dist > 1.2D ? this.moveSpeed : 0.04F, false);
    }

    public boolean tryExecuteMurderStep() {
        if (this.murderExecuted || this.pairedTarget == null) {
            return false;
        }
        double distSqr = this.distanceToSqr(this.pairedTarget);
        if (this.useRevolver) {
            if (this.ageTicks >= 26 && distSqr <= 121.0D) {
                this.swing(InteractionHand.MAIN_HAND);
                this.pairedTarget.becomeCorpse();
                this.murderExecuted = true;
                this.murderWindupTicks = this.ageTicks;
                this.targetYaw += 160.0F;
                return true;
            }
            return false;
        }
        if (distSqr <= 2.4D || this.ageTicks >= 75) {
            if (distSqr > 2.4D) {
                Vec3 dir = this.pairedTarget.position().subtract(this.position());
                if (dir.lengthSqr() > 0.01D) {
                    Vec3 snap = this.pairedTarget.position().subtract(dir.normalize().scale(1.1D));
                    this.setPos(snap.x, snap.y, snap.z);
                }
            }
            this.swing(InteractionHand.MAIN_HAND);
            this.pairedTarget.becomeCorpse();
            this.murderExecuted = true;
            this.murderWindupTicks = this.ageTicks;
            this.targetYaw += 150.0F;
            return true;
        }
        return false;
    }

    private void stepYawTowardTarget(float maxStep) {
        float nextYaw = this.getYRot() + Mth.clamp(Mth.wrapDegrees(this.targetYaw - this.getYRot()), -maxStep, maxStep);
        this.setYRot(nextYaw);
        this.yBodyRot = nextYaw;
        this.yHeadRot = this.flawKind == FlawKind.TWISTED_NECK ? nextYaw + 180.0F : nextYaw;
    }

    private void applyPhysicsStep(float speed, boolean tryJump) {
        double yawRad = Math.toRadians(this.getYRot());
        double vx = -Math.sin(yawRad) * speed;
        double vz = Math.cos(yawRad) * speed;
        double vy = this.getDeltaMovement().y;
        if (this.onGround() && (tryJump || (this.horizontalCollision && speed > 0.01F))) {
            vy = 0.38D;
        } else {
            vy = (vy - 0.08D) * 0.98D;
        }
        this.move(MoverType.SELF, new Vec3(vx, vy, vz));
        if (this.verticalCollision) {
            this.setDeltaMovement(this.getDeltaMovement().x, 0.0D, this.getDeltaMovement().z);
        }
        float moved = (float) Math.hypot(this.getX() - this.xo, this.getZ() - this.zo);
        this.walkAnimation.update(moved * 4.0F, 0.4F);
        this.walkAnimation.setSpeed(Math.min(1.0F, moved * 6.5F));
    }

    @Override
    public @Nullable PlayerInfo getPlayerInfo() {
        if (this.skinSourceUuid == null) {
            return null;
        }
        ClientPacketListener connection = Minecraft.getInstance().getConnection();
        return connection == null ? null : connection.getPlayerInfo(this.skinSourceUuid);
    }

    @Override
    public PlayerSkin getSkin() {
        PlayerInfo info = getPlayerInfo();
        return info != null && info.getSkin() != null ? info.getSkin() : this.fallbackSkin;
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
