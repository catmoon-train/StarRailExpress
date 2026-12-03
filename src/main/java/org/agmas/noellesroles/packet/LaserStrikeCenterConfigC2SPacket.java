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

package org.agmas.noellesroles.packet;

import io.wifi.starrailexpress.util.EditorGuard;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.content.block_entity.scene.LaserStrikeCenterBlockEntity;
import org.jetbrains.annotations.NotNull;

/** 激光轰击中心的配置保存包（创造模式右键界面 → 服务端）。 */
public record LaserStrikeCenterConfigC2SPacket(BlockPos pos, int intervalSeconds, int radius,
                                               int strikeCount, boolean breakBlocks, int sequence)
        implements CustomPacketPayload {
    public static final Type<LaserStrikeCenterConfigC2SPacket> TYPE =
            new Type<>(Noellesroles.id("laser_strike_center_config"));
    public static final StreamCodec<FriendlyByteBuf, LaserStrikeCenterConfigC2SPacket> STREAM_CODEC =
            StreamCodec.ofMember(LaserStrikeCenterConfigC2SPacket::write, LaserStrikeCenterConfigC2SPacket::new);

    private LaserStrikeCenterConfigC2SPacket(FriendlyByteBuf buf) {
        this(buf.readBlockPos(), buf.readInt(), buf.readInt(), buf.readInt(), buf.readBoolean(), buf.readInt());
    }

    private void write(FriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeInt(intervalSeconds);
        buf.writeInt(radius);
        buf.writeInt(strikeCount);
        buf.writeBoolean(breakBlocks);
        buf.writeInt(sequence);
    }

    @Override
    public @NotNull Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(LaserStrikeCenterConfigC2SPacket payload, ServerPlayNetworking.Context context) {
        ServerPlayer player = context.player();
        // 权限 + 距离校验；并切回服务端线程再改方块
        context.server().execute(() -> {
            if (!EditorGuard.canEditAt(player, payload.pos())) {
                return;
            }
            BlockEntity be = player.serverLevel().getBlockEntity(payload.pos());
            if (be instanceof LaserStrikeCenterBlockEntity center) {
                center.setConfig(payload.intervalSeconds(), payload.radius(), payload.strikeCount(),
                        payload.breakBlocks(), payload.sequence());
                BlockPos pos = payload.pos();
                BlockState state = player.serverLevel().getBlockState(pos);
                player.serverLevel().sendBlockUpdated(pos, state, state, Block.UPDATE_ALL);
            }
        });
    }
}
