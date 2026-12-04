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
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.content.block_entity.scene.TrainDepartureBlockEntity;
import org.agmas.noellesroles.game.train.TrainModel;
import org.agmas.noellesroles.game.train.TrainModelStore;
import org.agmas.noellesroles.game.train.TrainRuntime;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

/** 列车系统全部网络包：发车 / 到站 / 模型数据 / 配置界面 / 框选同步。 */
public final class TrainPackets {
    private TrainPackets() {
    }

    /** 统一注册入口，由 {@link org.agmas.noellesroles.init.ModPackets#registerPackets()} 调用。 */
    public static void register() {
        PayloadTypeRegistry.playS2C().register(SpawnS2C.TYPE, SpawnS2C.CODEC);
        PayloadTypeRegistry.playS2C().register(DespawnS2C.TYPE, DespawnS2C.CODEC);
        PayloadTypeRegistry.playS2C().register(ModelDataS2C.TYPE, ModelDataS2C.CODEC);
        PayloadTypeRegistry.playS2C().register(SelectionS2C.TYPE, SelectionS2C.CODEC);
        PayloadTypeRegistry.playS2C().register(FileListS2C.TYPE, FileListS2C.CODEC);

        PayloadTypeRegistry.playC2S().register(ModelRequestC2S.TYPE, ModelRequestC2S.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(ModelRequestC2S.TYPE, ModelRequestC2S::handle);
        PayloadTypeRegistry.playC2S().register(FileListRequestC2S.TYPE, FileListRequestC2S.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(FileListRequestC2S.TYPE, FileListRequestC2S::handle);
        PayloadTypeRegistry.playC2S().register(ConfigC2S.TYPE, ConfigC2S.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(ConfigC2S.TYPE, ConfigC2S::handle);
        PayloadTypeRegistry.playC2S().register(PreviewC2S.TYPE, PreviewC2S.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(PreviewC2S.TYPE, PreviewC2S::handle);
    }

    private static void writeVec(FriendlyByteBuf buf, Vec3 vec) {
        buf.writeDouble(vec.x);
        buf.writeDouble(vec.y);
        buf.writeDouble(vec.z);
    }

    private static Vec3 readVec(FriendlyByteBuf buf) {
        return new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble());
    }

    /** 发车：客户端按 startTick + duration 自行插值，不需要每 tick 位置包。 */
    public record SpawnS2C(int id, String model, Vec3 start, Vec3 end, long startTick, long duration,
                           int yaw, boolean preview) implements CustomPacketPayload {
        public static final Type<SpawnS2C> TYPE = new Type<>(Noellesroles.id("train_spawn"));
        public static final StreamCodec<FriendlyByteBuf, SpawnS2C> CODEC =
                StreamCodec.ofMember(SpawnS2C::write, SpawnS2C::new);

        private SpawnS2C(FriendlyByteBuf buf) {
            this(buf.readVarInt(), buf.readUtf(), readVec(buf), readVec(buf), buf.readLong(), buf.readLong(),
                    buf.readVarInt(), buf.readBoolean());
        }

        private void write(FriendlyByteBuf buf) {
            buf.writeVarInt(id);
            buf.writeUtf(model);
            writeVec(buf, start);
            writeVec(buf, end);
            buf.writeLong(startTick);
            buf.writeLong(duration);
            buf.writeVarInt(yaw);
            buf.writeBoolean(preview);
        }

        @Override
        public @NotNull Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** 到站：客户端移除对应投影与音效。 */
    public record DespawnS2C(int id) implements CustomPacketPayload {
        public static final Type<DespawnS2C> TYPE = new Type<>(Noellesroles.id("train_despawn"));
        public static final StreamCodec<FriendlyByteBuf, DespawnS2C> CODEC =
                StreamCodec.ofMember(DespawnS2C::write, DespawnS2C::new);

        private DespawnS2C(FriendlyByteBuf buf) {
            this(buf.readVarInt());
        }

        private void write(FriendlyByteBuf buf) {
            buf.writeVarInt(id);
        }

        @Override
        public @NotNull Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** 客户端发现本地没有模型缓存时按需请求，服务端只发一次 gzip NBT。 */
    public record ModelRequestC2S(String model) implements CustomPacketPayload {
        public static final Type<ModelRequestC2S> TYPE = new Type<>(Noellesroles.id("train_model_request"));
        public static final StreamCodec<FriendlyByteBuf, ModelRequestC2S> CODEC =
                StreamCodec.ofMember(ModelRequestC2S::write, ModelRequestC2S::new);

        private ModelRequestC2S(FriendlyByteBuf buf) {
            this(buf.readUtf(128));
        }

        private void write(FriendlyByteBuf buf) {
            buf.writeUtf(model, 128);
        }

        @Override
        public @NotNull Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }

        public static void handle(ModelRequestC2S payload, ServerPlayNetworking.Context context) {
            ServerPlayer player = context.player();
            if (!(player.level() instanceof ServerLevel level)) {
                return;
            }
            String id = payload.model();
            if (!id.matches(TrainModelStore.ID_PATTERN)) {
                return;
            }
            TrainModel model = TrainModelStore.load(level, id);
            if (model == null) {
                return;
            }
            byte[] bytes = TrainModelStore.encode(level, model);
            if (bytes.length > 0) {
                ServerPlayNetworking.send(player, new ModelDataS2C(id, bytes));
            }
        }
    }

    /** 模型数据：gzip 压缩的 NBT，客户端按 ID 缓存。 */
    public record ModelDataS2C(String model, byte[] data) implements CustomPacketPayload {
        public static final Type<ModelDataS2C> TYPE = new Type<>(Noellesroles.id("train_model_data"));
        public static final StreamCodec<FriendlyByteBuf, ModelDataS2C> CODEC =
                StreamCodec.ofMember(ModelDataS2C::write, ModelDataS2C::new);

        private ModelDataS2C(FriendlyByteBuf buf) {
            this(buf.readUtf(128), buf.readByteArray());
        }

        private void write(FriendlyByteBuf buf) {
            buf.writeUtf(model, 128);
            buf.writeByteArray(data);
        }

        @Override
        public @NotNull Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** 框选器把两个角同步给客户端画边框；两个角都为 null 表示清除。 */
    public record SelectionS2C(BlockPos min, BlockPos max) implements CustomPacketPayload {
        public static final Type<SelectionS2C> TYPE = new Type<>(Noellesroles.id("train_selection"));
        public static final StreamCodec<FriendlyByteBuf, SelectionS2C> CODEC =
                StreamCodec.ofMember(SelectionS2C::write, SelectionS2C::new);

        private SelectionS2C(FriendlyByteBuf buf) {
            this(buf.readBoolean() ? buf.readBlockPos() : null, buf.readBoolean() ? buf.readBlockPos() : null);
        }

        private void write(FriendlyByteBuf buf) {
            buf.writeBoolean(min != null);
            if (min != null) {
                buf.writeBlockPos(min);
            }
            buf.writeBoolean(max != null);
            if (max != null) {
                buf.writeBlockPos(max);
            }
        }

        @Override
        public @NotNull Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** 请求服务端列出已保存的列车模型。 */
    public record FileListRequestC2S(BlockPos pos) implements CustomPacketPayload {
        public static final Type<FileListRequestC2S> TYPE = new Type<>(Noellesroles.id("train_file_list_request"));
        public static final StreamCodec<FriendlyByteBuf, FileListRequestC2S> CODEC =
                StreamCodec.ofMember(FileListRequestC2S::write, FileListRequestC2S::new);

        private FileListRequestC2S(FriendlyByteBuf buf) {
            this(buf.readBlockPos());
        }

        private void write(FriendlyByteBuf buf) {
            buf.writeBlockPos(pos);
        }

        @Override
        public @NotNull Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }

        public static void handle(FileListRequestC2S payload, ServerPlayNetworking.Context context) {
            ServerPlayer player = context.player();
            context.server().execute(() -> {
                if (!EditorGuard.canEditAt(player, payload.pos())) {
                    return;
                }
                if (player.level() instanceof ServerLevel level) {
                    ServerPlayNetworking.send(player,
                            new FileListS2C(payload.pos(), TrainModelStore.list(level)));
                }
            });
        }
    }

    /** 模型文件列表回包。 */
    public record FileListS2C(BlockPos pos, List<String> files) implements CustomPacketPayload {
        public static final Type<FileListS2C> TYPE = new Type<>(Noellesroles.id("train_file_list"));
        public static final StreamCodec<FriendlyByteBuf, FileListS2C> CODEC =
                StreamCodec.ofMember(FileListS2C::write, FileListS2C::new);

        private FileListS2C(FriendlyByteBuf buf) {
            this(buf.readBlockPos(), readFiles(buf));
        }

        private static List<String> readFiles(FriendlyByteBuf buf) {
            int count = buf.readVarInt();
            List<String> files = new ArrayList<>(Math.min(count, 256));
            for (int i = 0; i < count; i++) {
                files.add(buf.readUtf(128));
            }
            return List.copyOf(files);
        }

        private void write(FriendlyByteBuf buf) {
            buf.writeBlockPos(pos);
            buf.writeVarInt(files.size());
            for (String file : files) {
                buf.writeUtf(file, 128);
            }
        }

        @Override
        public @NotNull Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** 出发点配置保存：模型文件 + 发车间隔（秒）。 */
    public record ConfigC2S(BlockPos pos, String model, int intervalSeconds, boolean reversed,
                            float speedPerTick) implements CustomPacketPayload {
        public static final Type<ConfigC2S> TYPE = new Type<>(Noellesroles.id("train_config"));
        public static final StreamCodec<FriendlyByteBuf, ConfigC2S> CODEC =
                StreamCodec.ofMember(ConfigC2S::write, ConfigC2S::new);

        private ConfigC2S(FriendlyByteBuf buf) {
            this(buf.readBlockPos(), buf.readUtf(128), buf.readVarInt(), buf.readBoolean(), buf.readFloat());
        }

        private void write(FriendlyByteBuf buf) {
            buf.writeBlockPos(pos);
            buf.writeUtf(model, 128);
            buf.writeVarInt(intervalSeconds);
            buf.writeBoolean(reversed);
            buf.writeFloat(speedPerTick);
        }

        @Override
        public @NotNull Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }

        public static void handle(ConfigC2S payload, ServerPlayNetworking.Context context) {
            ServerPlayer player = context.player();
            context.server().execute(() -> {
                if (!EditorGuard.canEditAt(player, payload.pos())) {
                    return;
                }
                BlockEntity be = player.serverLevel().getBlockEntity(payload.pos());
                if (be instanceof TrainDepartureBlockEntity departure) {
                    departure.setConfig(payload.model(), payload.intervalSeconds(), payload.reversed(),
                            payload.speedPerTick());
                    TrainRuntime.forget(payload.pos());
                    player.serverLevel().sendBlockUpdated(payload.pos(),
                            player.serverLevel().getBlockState(payload.pos()),
                            player.serverLevel().getBlockState(payload.pos()),
                            net.minecraft.world.level.block.Block.UPDATE_ALL);
                }
            });
        }
    }

    /** 出发点界面的「预览」按钮。 */
    public record PreviewC2S(BlockPos pos) implements CustomPacketPayload {
        public static final Type<PreviewC2S> TYPE = new Type<>(Noellesroles.id("train_preview"));
        public static final StreamCodec<FriendlyByteBuf, PreviewC2S> CODEC =
                StreamCodec.ofMember(PreviewC2S::write, PreviewC2S::new);

        private PreviewC2S(FriendlyByteBuf buf) {
            this(buf.readBlockPos());
        }

        private void write(FriendlyByteBuf buf) {
            buf.writeBlockPos(pos);
        }

        @Override
        public @NotNull Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }

        public static void handle(PreviewC2S payload, ServerPlayNetworking.Context context) {
            ServerPlayer player = context.player();
            context.server().execute(() -> {
                if (EditorGuard.canEditAt(player, payload.pos())) {
                    TrainRuntime.preview(player, payload.pos());
                }
            });
        }
    }
}
