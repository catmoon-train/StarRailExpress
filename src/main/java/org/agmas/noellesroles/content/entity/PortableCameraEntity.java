/*
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package org.agmas.noellesroles.content.entity;

import io.wifi.starrailexpress.content.block.SecurityMonitorBlock;
import io.wifi.starrailexpress.game.SecurityCameraChunkTickets;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;
import java.util.UUID;

public class PortableCameraEntity extends Entity {
    private static final EntityDataAccessor<Optional<UUID>> OWNER_UUID = SynchedEntityData.defineId(
            PortableCameraEntity.class, EntityDataSerializers.OPTIONAL_UUID);
    private static final EntityDataAccessor<Float> CAMERA_YAW = SynchedEntityData.defineId(
            PortableCameraEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> CAMERA_PITCH = SynchedEntityData.defineId(
            PortableCameraEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Byte> ATTACHED_FACE = SynchedEntityData.defineId(
            PortableCameraEntity.class, EntityDataSerializers.BYTE);

    @Nullable
    private ChunkPos pinnedChunk;

    public PortableCameraEntity(EntityType<?> type, Level level) {
        super(type, level);
        this.setNoGravity(true);
        this.noPhysics = true;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(OWNER_UUID, Optional.empty());
        builder.define(CAMERA_YAW, 0.0F);
        builder.define(CAMERA_PITCH, 0.0F);
        builder.define(ATTACHED_FACE, (byte) Direction.SOUTH.get3DDataValue());
    }

    public void setup(@Nullable UUID ownerUuid, float yaw, float pitch, Direction attachedFace) {
        this.entityData.set(OWNER_UUID, Optional.ofNullable(ownerUuid));
        this.entityData.set(CAMERA_YAW, yaw);
        this.entityData.set(CAMERA_PITCH, pitch);
        this.entityData.set(ATTACHED_FACE, (byte) attachedFace.get3DDataValue());
        this.setYRot(yaw);
        this.setXRot(pitch);
    }

    public Optional<UUID> getOwnerUuid() {
        return this.entityData.get(OWNER_UUID);
    }

    public float getCameraYaw() {
        return this.entityData.get(CAMERA_YAW);
    }

    public float getCameraPitch() {
        return this.entityData.get(CAMERA_PITCH);
    }

    public Direction getAttachedFace() {
        return Direction.from3DDataValue(this.entityData.get(ATTACHED_FACE));
    }

    public Vec3 getCameraEyePos() {
        return this.position()
                .add(0.0D, 0.225D, 0.0D)
                .add(Vec3.directionFromRotation(getCameraPitch(), getCameraYaw()).scale(0.25D));
    }

    public void pinChunkIfNeeded() {
        if (!this.level().isClientSide && this.level() instanceof ServerLevel serverLevel && this.pinnedChunk == null) {
            this.pinnedChunk = this.chunkPosition();
            SecurityCameraChunkTickets.pinPortableCamera(serverLevel, this.pinnedChunk);
        }
    }

    @Override
    public void remove(RemovalReason reason) {
        super.remove(reason);
        if (!this.level().isClientSide && this.level() instanceof ServerLevel serverLevel) {
            if (this.pinnedChunk != null) {
                SecurityCameraChunkTickets.unpinPortableCamera(serverLevel, this.pinnedChunk);
                this.pinnedChunk = null;
            }
            SecurityMonitorBlock.exitViewersOfPortableCamera(serverLevel, this.getUUID());
        }
    }

    @Override
    public boolean isPickable() {
        return true;
    }

    @Override
    public boolean isAttackable() {
        return true;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean canBeCollidedWith() {
        return false;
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
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        if (tag.contains("OwnerUUID")) {
            try {
                this.entityData.set(OWNER_UUID, Optional.of(UUID.fromString(tag.getString("OwnerUUID"))));
            } catch (IllegalArgumentException ignored) {
            }
        }
        if (tag.contains("CameraYaw")) {
            this.entityData.set(CAMERA_YAW, tag.getFloat("CameraYaw"));
        }
        if (tag.contains("CameraPitch")) {
            this.entityData.set(CAMERA_PITCH, tag.getFloat("CameraPitch"));
        }
        if (tag.contains("AttachedFace")) {
            this.entityData.set(ATTACHED_FACE, tag.getByte("AttachedFace"));
        }
        this.setYRot(getCameraYaw());
        this.setXRot(getCameraPitch());
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        getOwnerUuid().ifPresent(uuid -> tag.putString("OwnerUUID", uuid.toString()));
        tag.putFloat("CameraYaw", getCameraYaw());
        tag.putFloat("CameraPitch", getCameraPitch());
        tag.putByte("AttachedFace", this.entityData.get(ATTACHED_FACE));
    }
}
