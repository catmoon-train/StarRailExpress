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

package org.agmas.noellesroles.role_data.innocence;

import io.wifi.starrailexpress.api.data.RoleDataContext;
import io.wifi.starrailexpress.api.impl.SimpleRoleData;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.ConfigWorldComponent;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.utils.GravityFlipAnchor;
import org.jetbrains.annotations.NotNull;

public class RecallerRoleData extends SimpleRoleData {

    public boolean placed = false;
    public double x = 0;
    public double y = 0;
    public double z = 0;
    /** 标点时是否处于反重力方块带来的反重力；y 此时记的是碰撞箱顶端（脚底接触点）。 */
    public boolean anchorFlipped = false;
    @Override
    public void init() {
        this.placed = false;
        this.x = 0;
        this.y = 0;
        this.z = 0;
        this.anchorFlipped = false;
        this.sync();
    }

    @Override
    public void clear() {
        this.init();
    }

    public RecallerRoleData(RoleDataContext context) {
        super(context);
    }


    public void clientTick() {
    }

    public void serverTick() {

    }

    /** @return 是否成功标点（药水反重力时拒绝并返回 false） */
    public boolean setPosition() {
        GravityFlipAnchor.SkillAnchor anchor = GravityFlipAnchor.capture((ServerPlayer) player);
        if (anchor == null) {
            return false;
        }
        x = anchor.x();
        y = anchor.y();
        z = anchor.z();
        anchorFlipped = anchor.flipped();
        placed = true;
        this.sync();
        return true;
    }


    public void teleport() {
        double fromX = player.getX();
        double fromY = player.getY();
        double fromZ = player.getZ();

        if (player.level() instanceof ServerLevel serverLevel) {
            ConfigWorldComponent.onPlayerUsedSkill( (ServerPlayer) player);
            playTeleportEffects(serverLevel, fromX, fromY, fromZ);
        }

        player.teleportTo(x, GravityFlipAnchor.entityY(player, y, anchorFlipped), z);

        if (player.level() instanceof ServerLevel serverLevel) {
            playTeleportEffects(serverLevel, x, y, z);
        }

        placed = false;
        this.sync();
    }

    private void playTeleportEffects(ServerLevel serverLevel, double centerX, double centerY, double centerZ) {
        double particleY = centerY + 0.9D;

        for (int i = 0; i < 16; i++) {
            double angle = Math.PI * 2D * i / 16D;
            double offsetX = Math.cos(angle) * 0.8D;
            double offsetZ = Math.sin(angle) * 0.8D;
            serverLevel.sendParticles(ParticleTypes.PORTAL,
                    centerX + offsetX, particleY, centerZ + offsetZ,
                    1, 0.0D, 0.0D, 0.0D, 0.0D);
        }

        serverLevel.sendParticles(ParticleTypes.PORTAL,
                centerX, particleY, centerZ,
                10, 0.25D, 0.35D, 0.25D, 0.05D);

        serverLevel.playSound(null, centerX, centerY, centerZ,
                SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1.0F, 1.0F);
    }


    public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        tag.putDouble("x", this.x);
        tag.putDouble("y", this.y);
        tag.putDouble("z", this.z);
        tag.putBoolean("placed", this.placed);
        tag.putBoolean("anchorFlipped", this.anchorFlipped);
    }

    public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        this.x = tag.contains("x") ? tag.getDouble("x") : 0;
        this.y = tag.contains("y") ? tag.getDouble("y") : 0;
        this.z = tag.contains("z") ? tag.getDouble("z") : 0;
        this.placed = tag.contains("placed") && tag.getBoolean("placed");
        this.anchorFlipped = tag.contains("anchorFlipped") && tag.getBoolean("anchorFlipped");
    }

    

}
