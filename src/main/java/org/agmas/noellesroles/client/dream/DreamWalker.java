package org.agmas.noellesroles.client.dream;

import com.mojang.authlib.GameProfile;
import io.wifi.starrailexpress.content.block.MountableBlock;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.agmas.noellesroles.content.effects.TrueDreamPolicy;
import org.agmas.noellesroles.packet.TrueDreamActionC2SPacket;
import org.agmas.noellesroles.packet.TrueDreamChunkRepairC2SPacket;

import java.util.UUID;

/**
 * 纯客户端梦境行走化身：0ms 帧率级视角响应、原版惯性移动、台阶平滑与跨区块自动上报。
 */
@Environment(EnvType.CLIENT)
public final class DreamWalker extends RemotePlayer {
    private static final double GROUND_ACCEL = 0.098D;
    private static final double SPRINT_ACCEL = 0.128D;
    private static final double SNEAK_ACCEL = 0.044D;
    private static final double AIR_ACCEL = 0.022D;
    private static final double GROUND_FRICTION = 0.546D;
    private static final double AIR_FRICTION = 0.91D;
    private static final double GRAVITY = 0.08D;
    private static final double JUMP_VY = 0.42D;
    private static final int STAND_UP_TICKS = 16;

    private float dreamYaw;
    private float dreamPitch;
    private float prevDreamYaw;
    private float prevDreamPitch;

    private double velX;
    private double velY;
    private double velZ;

    private float standUpProgress;
    private float prevStandUpProgress;
    private int standUpAge;

    private float walkBobPhase;
    private final DreamSteps steps = new DreamSteps();
    private float prevWalkBobPhase;
    private float walkBobAmount;
    private float prevWalkBobAmount;

    private float eyeStepOffset;
    private float prevEyeStepOffset;

    private BlockPos seatPos;
    private BlockState seatState;
    private float seatedEyeDrop;

    private boolean abyssPlunging;
    private int abyssTicks;
    private final double minSafeY;
    private Vec3 lastSafePos;

    private int lastReportedChunkX = Integer.MIN_VALUE;
    private int lastReportedChunkZ = Integer.MIN_VALUE;
    private int lastCacheCheck, previousMissing;
    private int lastChunkReportTick;
    private static final int CHUNK_REPORT_INTERVAL = 5;
    private static final int MISSING_CHUNK_RETRY = 20;

    public DreamWalker(ClientLevel level, Vec3 startPos, float startYaw, float startPitch, boolean seamlessStart) {
        super(level, new GameProfile(UUID.randomUUID(), "dream_walker"));
        // RemotePlayer 默认将 noPhysics 设为 true，必须显式开启碰撞才能在车厢内正常行走与上下台阶。
        this.noPhysics = false;
        this.setNoGravity(false);
        this.setSilent(true);
        this.setPos(startPos.x, startPos.y, startPos.z);
        this.xo = this.xOld = startPos.x;
        this.yo = this.yOld = startPos.y;
        this.zo = this.zOld = startPos.z;
        this.dreamYaw = this.prevDreamYaw = startYaw;
        this.dreamPitch = this.prevDreamPitch = Mth.clamp(startPitch, -90.0F, 90.0F);
        this.setYRot(startYaw);
        this.yRotO = startYaw;
        this.setXRot(this.dreamPitch);
        this.xRotO = this.dreamPitch;
        this.minSafeY = level.getMinBuildHeight() - 8.0D;
        this.lastSafePos = startPos;

        if (seamlessStart) {
            this.standUpAge = STAND_UP_TICKS;
            this.standUpProgress = 1.0F;
            this.prevStandUpProgress = 1.0F;
            LocalPlayer self = Minecraft.getInstance().player;
            if (self != null && self.position().distanceToSqr(startPos) < 1.0D) {
                this.velX = self.getDeltaMovement().x;
                this.velZ = self.getDeltaMovement().z;
                setOnGround(self.onGround());
            }
        }
        ensureClear();
        reportChunkIfNeeded(true);
    }

    @Override
    public float maxUpStep() {
        return 0.6F;
    }

    public void turnDreamView(double deltaYaw, double deltaPitch) {
        float dy = (float) deltaYaw * 0.15F;
        float dp = (float) deltaPitch * 0.15F;
        float beforePitch = this.dreamPitch;
        this.dreamYaw += dy;
        this.dreamPitch = Mth.clamp(this.dreamPitch + dp, -90.0F, 90.0F);
        // 同步推进 prev 角，避免高频鼠标输入在 60/144Hz 渲染插值时产生一帧滞后感。
        this.prevDreamYaw += dy;
        this.prevDreamPitch = Mth.clamp(this.prevDreamPitch + (this.dreamPitch - beforePitch), -90.0F, 90.0F);
    }

    void replayStep(Vec3 pos, float yaw, float pitch, boolean first) {
        clearSeat();
        tickCount++;
        xo = xOld = getX();
        yo = yOld = getY();
        zo = zOld = getZ();
        prevDreamYaw = dreamYaw;
        prevDreamPitch = first ? pitch : dreamPitch;
        dreamYaw = yaw;
        dreamPitch = pitch;
        prevWalkBobPhase = walkBobPhase;
        prevWalkBobAmount = walkBobAmount;
        setPos(pos);
        double distance = Math.hypot(pos.x - xo, pos.z - zo);
        if (onGround()) walkBobPhase += (float) (distance / DreamSteps.STRIDE);
        walkBobAmount = Mth.lerp(0.28F, walkBobAmount, (float) Math.min(0.55D, distance * 2.7D));
        if (onGround()) steps.advance(this, distance, isShiftKeyDown(), isSprinting() ? 0.15F : 0.11F);
        syncLocalHandBob(walkBobAmount * 0.1F);
        if (onGround() && DreamGround.safeLanding(this, pos)) lastSafePos = pos;
        reportChunkIfNeeded(false);
    }

    void trySit(BlockPos pos, BlockState state, MountableBlock seat) {
        if (seatPos != null || abyssPlunging || TrueDreamClient.replaying() || !onGround()
                || !DreamGround.clear(this, position())) return;
        Vec3 center = pos.getCenter();
        if (position().distanceToSqr(center) > 1.4 * 1.4
                && position().add(0, 1, 0).distanceToSqr(center) > 1.4 * 1.4) return;

        // 真实坐标是载具锚点，有些沙发的锚点在地板下。脚始终留在椅面上，只降低视点。
        Vec3 anchor = seat.getSitPos(level(), state, pos);
        var shape = state.getCollisionShape(level(), pos, CollisionContext.of(this));
        if (shape.isEmpty()) return;
        double top = shape.max(Direction.Axis.Y);
        Vec3 feet = Vec3.atLowerCornerOf(pos).add(anchor.x, top, anchor.z);
        if (!DreamGround.safeLanding(this, feet)) return;

        // 先抬高再平移，下台阶反之。全程检查站立碰撞箱，不跨墙找替代落点。
        Vec3 delta = feet.subtract(position());
        if (Math.abs(delta.y) > 1.0D) return;
        var body = getBoundingBox().deflate(1.0E-6D);
        Vec3 first = delta.y > 0 ? new Vec3(0, delta.y, 0) : new Vec3(delta.x, 0, delta.z);
        if (!DreamGround.loaded(level(), getBoundingBox().expandTowards(delta))
                || !level().noBlockCollision(this, body.expandTowards(first))
                || !level().noBlockCollision(this, body.move(first).expandTowards(delta.subtract(first)))) return;

        seatPos = pos.immutable();
        seatState = state;
        double surface = anchor.y > 0 ? Math.min(top, anchor.y) : top;
        seatedEyeDrop = (float) (getEyeHeight() - 0.85 + top - surface);
        standUpAge = STAND_UP_TICKS;
        standUpProgress = prevStandUpProgress = 1.0F;
        resetMotionAt(feet);
    }

    private void resetMotionAt(Vec3 feet) {
        setPos(feet);
        xo = xOld = feet.x;
        yo = yOld = feet.y;
        zo = zOld = feet.z;
        velX = velY = velZ = 0;
        setDeltaMovement(Vec3.ZERO);
        eyeStepOffset = prevEyeStepOffset = 0;
        walkBobAmount = prevWalkBobAmount = 0;
        steps.reset();
        prevWalkBobPhase = walkBobPhase = 0;
        setOnGround(true);
    }

    boolean seated() {
        return seatPos != null;
    }

    private void clearSeat() {
        seatPos = null;
        seatState = null;
        seatedEyeDrop = 0;
    }

    private boolean inSwimmableWater() {
        double y = getY() + 0.08D;
        BlockPos pos = BlockPos.containing(getX(), y, getZ());
        var fluid = level().getFluidState(pos);
        return fluid.is(FluidTags.WATER) && y < pos.getY() + fluid.getHeight(level(), pos);
    }

    public void tickMove(boolean forward, boolean backward, boolean left, boolean right,
                         boolean jump, boolean sneak, boolean sprint) {
        this.tickCount++;
        this.xo = this.xOld = this.getX();
        this.yo = this.yOld = this.getY();
        this.zo = this.zOld = this.getZ();
        this.prevDreamYaw = this.dreamYaw;
        this.prevDreamPitch = this.dreamPitch;
        this.prevStandUpProgress = this.standUpProgress;
        this.prevWalkBobPhase = this.walkBobPhase;
        this.prevWalkBobAmount = this.walkBobAmount;
        this.prevEyeStepOffset = this.eyeStepOffset;

        if (this.standUpAge < STAND_UP_TICKS) {
            this.standUpAge++;
            float t = (float) this.standUpAge / STAND_UP_TICKS;
            this.standUpProgress = 1.0F - (1.0F - t) * (1.0F - t);
        } else {
            this.standUpProgress = 1.0F;
        }

        this.eyeStepOffset *= 0.60F;
        if (Math.abs(this.eyeStepOffset) < 1.0E-3F) {
            this.eyeStepOffset = 0.0F;
        }

        if (this.abyssPlunging) {
            this.abyssTicks++;
            this.noPhysics = true;
            double vy = TrueDreamPolicy.abyssFallVelocity(this.abyssTicks);
            double horizX = Math.sin(this.abyssTicks * 0.11D) * 0.04D;
            double horizZ = Math.cos(this.abyssTicks * 0.11D) * 0.04D;
            this.velX = horizX;
            this.velY = vy;
            this.velZ = horizZ;
            this.setDeltaMovement(horizX, vy, horizZ);
            this.setPos(this.getX() + horizX, this.getY() + vy, this.getZ() + horizZ);
            if (this.abyssTicks > 8) {
                this.dreamPitch = Mth.lerp(0.06F, this.dreamPitch, -68.0F);
            }
            this.walkBobAmount *= 0.85F;
            syncLocalHandBob(0.0F);
            return;
        }

        if (seatPos != null) {
            boolean valid = DreamGround.safeLanding(this, position()) && level().getBlockState(seatPos) == seatState;
            if (valid && !jump && !sneak) {
                syncLocalHandBob(0);
                reportChunkIfNeeded(false);
                return;
            }
            // 在已检查过的椅面原地起身；空格在同一帧继续走正常跳跃和碰撞。
            prevEyeStepOffset = -seatedEyeDrop;
            clearSeat();
            setOnGround(valid);
            if (!valid && !DreamGround.clear(this, position())) {
                ensureClear();
                reportChunkIfNeeded(false);
                return;
            }
        }
        // 刚入梦或回放交还控制时接地标记可能尚未刷新，不吞掉贴地的第一次跳跃。
        if (jump && !onGround() && velY <= 0 && DreamGround.supported(level(), position(), 0.001D)) {
            setOnGround(true);
        }

        float moveFwd = (forward ? 1.0F : 0.0F) - (backward ? 1.0F : 0.0F);
        float moveStrafe = (left ? 1.0F : 0.0F) - (right ? 1.0F : 0.0F);
        boolean climbing = level().getBlockState(blockPosition()).is(BlockTags.CLIMBABLE);
        boolean swimming = !climbing && inSwimmableWater();
        boolean fastSwim = swimming && sprint && moveFwd > 0 && !sneak;
        double accel = swimming ? (fastSwim ? 0.043D : 0.026D) : this.onGround()
                ? (sneak ? SNEAK_ACCEL : (sprint && moveFwd > 0.0F ? SPRINT_ACCEL : GROUND_ACCEL))
                : AIR_ACCEL;

        double inputLen = Math.hypot(moveFwd, moveStrafe);
        if (!swimming && onGround() && inputLen == 0) {
            velX *= 0.28D;
            velZ *= 0.28D;
        }
        if (inputLen > 1.0E-4D) {
            double nf = moveFwd / Math.max(1.0D, inputLen);
            double ns = moveStrafe / Math.max(1.0D, inputLen);
            if (fastSwim && !jump) nf *= Math.cos(Math.toRadians(dreamPitch));
            double yawRad = Math.toRadians(this.dreamYaw);
            double sin = Math.sin(yawRad);
            double cos = Math.cos(yawRad);
            this.velX += (ns * cos - nf * sin) * accel;
            this.velZ += (ns * sin + nf * cos) * accel;
        }

        if (climbing) {
            velX = Mth.clamp(velX, -0.15D, 0.15D);
            velZ = Mth.clamp(velZ, -0.15D, 0.15D);
            velY = sneak ? 0 : jump || (horizontalCollision && inputLen > 0) ? 0.2D : Math.max(-0.15D, velY);
        } else if (swimming) {
            double lift = jump ? 0.19D : sneak ? -0.16D : fastSwim
                    ? -0.21D * Math.sin(Math.toRadians(dreamPitch)) : -0.025D;
            velY = Mth.clamp(Mth.lerp(0.25D, velY, lift), -0.24D, 0.24D);
            if (horizontalCollision && jump && inputLen > 0) velY = 0.30D;
        } else if (this.onGround() && jump) {
            this.velY = JUMP_VY;
            if (sprint && inputLen > 1.0E-4D) {
                double yawRad = Math.toRadians(this.dreamYaw);
                this.velX -= Math.sin(yawRad) * 0.16D;
                this.velZ += Math.cos(yawRad) * 0.16D;
            }
        }

        double preY = this.getY();
        boolean wasGrounded = this.onGround();
        // 原版每帧向下探地；竖直速度为零会让接地和空中阻力交替生效。
        if (!climbing && !swimming && wasGrounded && velY == 0) velY = -GRAVITY * 0.98D;
        // 跨区块前检查整个扫过的碰撞箱。地形未到时停在原地，不能把空缓存当成悬崖。
        if (!DreamGround.loaded(level(), getBoundingBox().expandTowards(velX, velY, velZ))) {
            velX = velY = velZ = 0;
            setDeltaMovement(Vec3.ZERO);
            walkBobAmount *= 0.8F;
            syncLocalHandBob(0);
            reportChunkIfNeeded(false);
            return;
        }
        this.move(MoverType.SELF, new Vec3(this.velX, this.velY, this.velZ));

        if (this.horizontalCollision) {
            Vec3 moved = new Vec3(this.getX() - this.xo, 0.0D, this.getZ() - this.zo);
            this.velX = moved.x;
            this.velZ = moved.z;
        }
        double stepDelta = this.getY() - preY;
        if (!swimming && !climbing && onGround() && Math.abs(stepDelta) > 0.05D && Math.abs(stepDelta) <= 0.65D) {
            this.eyeStepOffset = Mth.clamp(eyeStepOffset - (float) stepDelta * 0.8F, -0.48F, 0.32F);
        }

        if (verticalCollision) velY = 0;
        if (!swimming) velY = (velY - GRAVITY) * 0.98D;
        if (!DreamGround.clear(this, position())) {
            ensureClear();
            return;
        }
        if (onGround() && DreamGround.supported(level(), position(), 0.08D)) lastSafePos = position();

        double drag = swimming ? 0.8D : this.onGround() ? GROUND_FRICTION : AIR_FRICTION;
        this.velX *= drag;
        this.velZ *= drag;
        if (Math.abs(this.velX) < 1.0E-4D) {
            this.velX = 0.0D;
        }
        if (Math.abs(this.velZ) < 1.0E-4D) {
            this.velZ = 0.0D;
        }
        this.setDeltaMovement(this.velX, this.velY, this.velZ);

        double horizDist = Math.hypot(this.getX() - this.xo, this.getZ() - this.zo);
        boolean walking = onGround() && !swimming && !climbing;
        float targetBob = walking ? (float) Math.min(0.1D, horizDist * 0.6F) : 0.0F;
        if (walking && horizDist > 0.008D) {
            this.walkBobPhase += (float) (horizDist / DreamSteps.STRIDE);
            steps.advance(this, horizDist, sneak, sprint ? 0.20F : 0.15F);
            this.walkBobAmount = Mth.lerp(0.28F, this.walkBobAmount, (float) Math.min(1.0D, horizDist * 4.2D));
        } else {
            this.walkBobAmount = Mth.lerp(0.22F, this.walkBobAmount, 0.0F);
        }
        syncLocalHandBob(targetBob);
        reportChunkIfNeeded(false);

        if (this.getY() < this.minSafeY) {
            teleportDreamPos(lastSafePos, 0.0F);
        }
    }

    void applyHandSway(com.mojang.blaze3d.vertex.PoseStack pose, float partial) {
        float phase = Mth.lerp(partial, prevWalkBobPhase, walkBobPhase) * Mth.PI;
        float amount = Mth.lerp(partial, prevWalkBobAmount, walkBobAmount);
        pose.translate(Mth.sin(phase) * 0.025F * amount, -Math.abs(Mth.cos(phase)) * 0.022F * amount, 0);
    }

    private void syncLocalHandBob(float targetBob) {
        LocalPlayer self = Minecraft.getInstance().player;
        if (self != null) {
            self.oBob = self.bob;
            self.bob += (targetBob - self.bob) * 0.4F;
        }
    }

    private int missingChunks(ChunkPos center) {
        var cache = ((ClientLevel) level()).getChunkSource();
        int missing = 0;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (!cache.hasChunk(center.x + dx, center.z + dz))
                    missing |= TrueDreamChunkRepairC2SPacket.bit(dx, dz);
            }
        }
        return missing;
    }

    private void reportChunkIfNeeded(boolean force) {
        ChunkPos current = this.chunkPosition();
        if (Minecraft.getInstance().getConnection() == null) return;
        int retry = 0;
        if (force || current.x != lastReportedChunkX || current.z != lastReportedChunkZ) {
            if (!force && tickCount - lastChunkReportTick < CHUNK_REPORT_INTERVAL) return;
            previousMissing = missingChunks(current);
            lastCacheCheck = tickCount;
        } else {
            if (tickCount - lastCacheCheck < MISSING_CHUNK_RETRY) return;
            lastCacheCheck = tickCount;
            int missing = missingChunks(current);
            retry = missing & previousMissing;
            previousMissing = missing;
            if (retry == 0) return;
        }
        this.lastReportedChunkX = current.x;
        this.lastReportedChunkZ = current.z;
        lastChunkReportTick = tickCount;
        ClientPlayNetworking.send(new TrueDreamActionC2SPacket(
                TrueDreamActionC2SPacket.ACTION_REPORT_CHUNK, current.x, current.z));
        if (retry != 0 && ClientPlayNetworking.canSend(TrueDreamChunkRepairC2SPacket.ID)) {
            ClientPlayNetworking.send(new TrueDreamChunkRepairC2SPacket(current.x, current.z, retry));
        }
    }

    void ensureClear() {
        if (!abyssPlunging && DreamGround.loaded(level(), getBoundingBox()) && !DreamGround.clear(this, position())) {
            teleportDreamPos(lastSafePos, 0.0F);
        }
    }

    public boolean teleportDreamPos(Vec3 newPos, float yawDelta) {
        Vec3 landing = DreamGround.nearbyLanding(this, newPos);
        if (landing == null) landing = DreamGround.nearbyLanding(this, lastSafePos);
        if (landing == null) return false;
        clearSeat();
        lastSafePos = landing;
        resetMotionAt(landing);
        this.dreamYaw += yawDelta;
        this.prevDreamYaw = this.dreamYaw;
        reportChunkIfNeeded(true);
        return true;
    }

    public void startAbyssPlunge() {
        if (!this.abyssPlunging) {
            clearSeat();
            this.abyssPlunging = true;
            this.abyssTicks = 0;
            this.noPhysics = true;
            this.velY = -0.14D;
            this.setDeltaMovement(0.0D, -0.14D, 0.0D);
        }
    }

    public void recoverFromAbyss(Vec3 safePos) {
        if (!this.abyssPlunging) {
            return;
        }
        this.abyssPlunging = false;
        this.abyssTicks = 0;
        this.noPhysics = false;
        this.dreamPitch = Mth.clamp(this.dreamPitch * 0.25F, -25.0F, 25.0F);
        this.prevDreamPitch = this.dreamPitch;
        teleportDreamPos(safePos, 0.0F);
    }

    public boolean isAbyssPlunging() {
        return this.abyssPlunging;
    }

    public int getAbyssTicks() {
        return this.abyssTicks;
    }

    public Vec3 getInterpolatedEyePos(float partialTick) {
        double ix = Mth.lerp(partialTick, this.xo, this.getX());
        double iy = Mth.lerp(partialTick, this.yo, this.getY());
        double iz = Mth.lerp(partialTick, this.zo, this.getZ());
        float stand = Mth.lerp(partialTick, this.prevStandUpProgress, this.standUpProgress);
        double standDrop = seatPos != null ? -seatedEyeDrop : -(1.0F - stand) * 1.10D;
        float stepSmooth = Mth.lerp(partialTick, this.prevEyeStepOffset, this.eyeStepOffset);

        float phase = Mth.lerp(partialTick, this.prevWalkBobPhase, this.walkBobPhase);
        float bob = Mth.lerp(partialTick, this.prevWalkBobAmount, this.walkBobAmount);
        if (!Minecraft.getInstance().options.bobView().get()) bob = 0;
        double bobY = -Math.cos(phase * 2.0D * Math.PI) * 0.014D * bob;
        double lateral = Math.sin(phase * Math.PI) * 0.013D * bob;
        double yawRad = Math.toRadians(getInterpolatedYaw(partialTick));
        double rightX = Math.cos(yawRad) * lateral;
        double rightZ = Math.sin(yawRad) * lateral;

        return new Vec3(ix + rightX, iy + this.getEyeHeight() + standDrop + stepSmooth + bobY, iz + rightZ);
    }

    public float getInterpolatedYaw(float partialTick) {
        return Mth.rotLerp(partialTick, this.prevDreamYaw, this.dreamYaw);
    }

    public float getInterpolatedPitch(float partialTick) {
        return Mth.lerp(partialTick, this.prevDreamPitch, this.dreamPitch);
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
