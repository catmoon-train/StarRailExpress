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

package io.wifi.starrailexpress.train;

import io.wifi.starrailexpress.SRE;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.ArrayList;
import java.util.List;

/**
 * 列车结构编辑器网络协议（train_structure / train_assembler / train_spawn_tool）。
 *
 * <p>约定：
 * <ul>
 *   <li>C2S 只上报「动作 + 界面参数 + 服务端下发的预览令牌」，永不携带方块数据；</li>
 *   <li>虚像（预览方块）只由 S2C 下发，服务端按表面抽样并分批发送，避免巨包；</li>
 *   <li>真实放置必须携带服务端签发的令牌与二次确认标记，服务端只认自己缓存的预览结果。</li>
 * </ul>
 */
public final class TrainEditorPayload {

    /** 结构名最大长度（字符）。 */
    public static final int MAX_NAME = 48;
    /** 单条摘要文本最大长度。 */
    public static final int MAX_SUMMARY = 512;
    /** 方块状态规范字符串最大长度（{@code namespace:id[prop=value,...]}）。 */
    public static final int MAX_SPEC = 1024;

    private TrainEditorPayload() {
    }

    public static void registerPayloadTypes() {
        PayloadTypeRegistry.playC2S().register(ActionC2S.ID, ActionC2S.CODEC);
        PayloadTypeRegistry.playS2C().register(OpenEditorS2C.ID, OpenEditorS2C.CODEC);
        PayloadTypeRegistry.playS2C().register(StructureListS2C.ID, StructureListS2C.CODEC);
        PayloadTypeRegistry.playS2C().register(RoomInfoS2C.ID, RoomInfoS2C.CODEC);
        PayloadTypeRegistry.playS2C().register(BoundsS2C.ID, BoundsS2C.CODEC);
        PayloadTypeRegistry.playS2C().register(GhostBatchS2C.ID, GhostBatchS2C.CODEC);
        PayloadTypeRegistry.playS2C().register(StatusS2C.ID, StatusS2C.CODEC);
    }

    /** 界面动作类型。 */
    public enum Action {
        /** 刷新已存结构列表与房间出生点信息。 */
        SYNC,
        /** 把 origin 起、固定南向的区间保存成结构（同名覆盖）。 */
        SAVE_STRUCTURE,
        /** 只计算并回传范围框，不读盘也不保留预览。 */
        PREVIEW_BOUNDS,
        /** 读取已存结构并生成虚像预览。 */
        PREVIEW_SAVED,
        /** 预组装列车并生成虚像预览。 */
        PREVIEW_ASSEMBLE,
        /** 按服务端缓存的预览结果真实放置（需二次确认）。 */
        PLACE,
        /** 丢弃服务端预览缓存与客户端虚像。 */
        CLEAR_PREVIEW,
        /** 清空本人用列车出生点工具记录的房门→出生点绑定。 */
        CLEAR_BINDINGS
    }

    private static Direction directionFromOrdinal(int ordinal) {
        Direction[] values = Direction.values();
        return ordinal >= 0 && ordinal < values.length ? values[ordinal] : Direction.SOUTH;
    }

    /** 客户端 → 服务端：一次界面动作。 */
    public record ActionC2S(Action action, BlockPos pos, int style, int kind, int length, int cars,
                            String name, Direction facing, long token, boolean confirmed)
            implements CustomPacketPayload {

        public static final Type<ActionC2S> ID = new Type<>(SRE.id("train_editor_action"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ActionC2S> CODEC =
                StreamCodec.of(ActionC2S::encode, ActionC2S::decode);

        public static ActionC2S of(Action action, BlockPos pos, int style, int kind, int length, int cars,
                                   String name, Direction facing, long token, boolean confirmed) {
            return new ActionC2S(action, pos, style, kind, length, cars,
                    name == null ? "" : name, facing == null ? Direction.SOUTH : facing, token, confirmed);
        }

        public static ActionC2S simple(Action action, BlockPos pos) {
            return of(action, pos, 0, 0, 0, 0, "", Direction.SOUTH, 0L, false);
        }

        private static void encode(RegistryFriendlyByteBuf buf, ActionC2S payload) {
            Action[] actions = Action.values();
            buf.writeVarInt(payload.action == null ? 0 : payload.action.ordinal());
            buf.writeBlockPos(payload.pos == null ? BlockPos.ZERO : payload.pos);
            buf.writeVarInt(payload.style);
            buf.writeVarInt(payload.kind);
            buf.writeVarInt(payload.length);
            buf.writeVarInt(payload.cars);
            buf.writeUtf(payload.name == null ? "" : payload.name, MAX_NAME);
            buf.writeVarInt(payload.facing == null ? Direction.SOUTH.ordinal() : payload.facing.ordinal());
            buf.writeVarLong(payload.token);
            buf.writeBoolean(payload.confirmed);
            if (actions.length == 0) {
                throw new IllegalStateException();
            }
        }

        private static ActionC2S decode(RegistryFriendlyByteBuf buf) {
            Action[] actions = Action.values();
            int ord = buf.readVarInt();
            Action action = ord >= 0 && ord < actions.length ? actions[ord] : Action.SYNC;
            return new ActionC2S(action, buf.readBlockPos(), buf.readVarInt(), buf.readVarInt(),
                    buf.readVarInt(), buf.readVarInt(), buf.readUtf(MAX_NAME),
                    directionFromOrdinal(buf.readVarInt()), buf.readVarLong(), buf.readBoolean());
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return ID;
        }
    }

    /** 服务端 → 客户端：右键编辑方块后打开界面。 */
    public record OpenEditorS2C(BlockPos pos, int mode, int style, int kind, int length, String name, int cars, Direction facing)
            implements CustomPacketPayload {

        public static final Type<OpenEditorS2C> ID = new Type<>(SRE.id("train_editor_open"));
        public static final StreamCodec<RegistryFriendlyByteBuf, OpenEditorS2C> CODEC =
                StreamCodec.of(OpenEditorS2C::encode, OpenEditorS2C::decode);

        private static void encode(RegistryFriendlyByteBuf buf, OpenEditorS2C payload) {
            buf.writeBlockPos(payload.pos == null ? BlockPos.ZERO : payload.pos);
            buf.writeVarInt(payload.mode);
            buf.writeVarInt(payload.style);
            buf.writeVarInt(payload.kind);
            buf.writeVarInt(payload.length);
            buf.writeUtf(payload.name == null ? "" : payload.name, MAX_NAME);
            buf.writeVarInt(payload.cars);
            buf.writeVarInt(payload.facing.ordinal());
        }

        private static OpenEditorS2C decode(RegistryFriendlyByteBuf buf) {
            return new OpenEditorS2C(buf.readBlockPos(), buf.readVarInt(), buf.readVarInt(),
                    buf.readVarInt(), buf.readVarInt(), buf.readUtf(MAX_NAME),buf.readVarInt(),directionFromOrdinal(buf.readVarInt()));
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return ID;
        }
    }

    /** 服务端 → 客户端：指定样式与类别下的已存结构清单（名称 + 摘要）。 */
    public record StructureListS2C(int style, int kind, List<String> names, List<String> summaries)
            implements CustomPacketPayload {

        public static final Type<StructureListS2C> ID = new Type<>(SRE.id("train_editor_list"));
        public static final StreamCodec<RegistryFriendlyByteBuf, StructureListS2C> CODEC =
                StreamCodec.of(StructureListS2C::encode, StructureListS2C::decode);

        private static void encode(RegistryFriendlyByteBuf buf, StructureListS2C payload) {
            buf.writeVarInt(payload.style);
            buf.writeVarInt(payload.kind);
            List<String> names = payload.names == null ? List.of() : payload.names;
            List<String> summaries = payload.summaries == null ? List.of() : payload.summaries;
            buf.writeVarInt(names.size());
            for (int i = 0; i < names.size(); i++) {
                buf.writeUtf(names.get(i) == null ? "" : names.get(i), MAX_NAME);
                String summary = i < summaries.size() && summaries.get(i) != null ? summaries.get(i) : "";
                buf.writeUtf(summary, MAX_SUMMARY);
            }
        }

        private static StructureListS2C decode(RegistryFriendlyByteBuf buf) {
            int style = buf.readVarInt();
            int kind = buf.readVarInt();
            int count = Math.max(0, Math.min(buf.readVarInt(), 4096));
            List<String> names = new ArrayList<>(count);
            List<String> summaries = new ArrayList<>(count);
            for (int i = 0; i < count; i++) {
                names.add(buf.readUtf(MAX_NAME));
                summaries.add(buf.readUtf(MAX_SUMMARY));
            }
            return new StructureListS2C(style, kind, names, summaries);
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return ID;
        }
    }

    /** 房间出生点绑定：一脚房门配一脚出生点（均为绝对坐标）。 */
    public record SpawnBinding(BlockPos door, BlockPos spawn, boolean doorValid) {
        private static void encode(RegistryFriendlyByteBuf buf, SpawnBinding binding) {
            buf.writeBlockPos(binding.door == null ? BlockPos.ZERO : binding.door);
            buf.writeBlockPos(binding.spawn == null ? BlockPos.ZERO : binding.spawn);
            buf.writeBoolean(binding.doorValid);
        }

        private static SpawnBinding decode(RegistryFriendlyByteBuf buf) {
            return new SpawnBinding(buf.readBlockPos(), buf.readBlockPos(), buf.readBoolean());
        }
    }

    /** 服务端 → 客户端：当前玩家用出生点工具记录的房门 / 出生点绑定。 */
    public record RoomInfoS2C(List<SpawnBinding> bindings) implements CustomPacketPayload {

        public static final Type<RoomInfoS2C> ID = new Type<>(SRE.id("train_editor_room_info"));
        public static final StreamCodec<RegistryFriendlyByteBuf, RoomInfoS2C> CODEC =
                StreamCodec.of(RoomInfoS2C::encode, RoomInfoS2C::decode);

        private static void encode(RegistryFriendlyByteBuf buf, RoomInfoS2C payload) {
            List<SpawnBinding> list = payload.bindings == null ? List.of() : payload.bindings;
            buf.writeVarInt(list.size());
            for (SpawnBinding binding : list) {
                SpawnBinding.encode(buf, binding);
            }
        }

        private static RoomInfoS2C decode(RegistryFriendlyByteBuf buf) {
            int count = Math.max(0, Math.min(buf.readVarInt(), 256));
            List<SpawnBinding> list = new ArrayList<>(count);
            for (int i = 0; i < count; i++) {
                list.add(SpawnBinding.decode(buf));
            }
            return new RoomInfoS2C(list);
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return ID;
        }
    }

    /**
     * 服务端 → 客户端：范围框 / 预览包围盒。
     *
     * <p>{@code token == 0} 表示纯范围框（结构方块「预览范围框」），否则对应一次可确认放置的预览。
     */
    public record BoundsS2C(long token, BlockPos min, BlockPos max, int width, int height, int length,
                            Component title, Component summary) implements CustomPacketPayload {

        public static final Type<BoundsS2C> ID = new Type<>(SRE.id("train_editor_bounds"));
        public static final StreamCodec<RegistryFriendlyByteBuf, BoundsS2C> CODEC =
                StreamCodec.of(BoundsS2C::encode, BoundsS2C::decode);

        private static void encode(RegistryFriendlyByteBuf buf, BoundsS2C payload) {
            buf.writeVarLong(payload.token);
            buf.writeBlockPos(payload.min == null ? BlockPos.ZERO : payload.min);
            buf.writeBlockPos(payload.max == null ? BlockPos.ZERO : payload.max);
            buf.writeVarInt(payload.width);
            buf.writeVarInt(payload.height);
            buf.writeVarInt(payload.length);
            Component title = payload.title == null ? Component.empty() : payload.title;
            Component summary = payload.summary == null ? Component.empty() : payload.summary;
            ComponentSerialization.TRUSTED_STREAM_CODEC.encode(buf, title);
            ComponentSerialization.TRUSTED_STREAM_CODEC.encode(buf, summary);
        }

        private static BoundsS2C decode(RegistryFriendlyByteBuf buf) {
            long token = buf.readVarLong();
            BlockPos min = buf.readBlockPos();
            BlockPos max = buf.readBlockPos();
            int width = buf.readVarInt();
            int height = buf.readVarInt();
            int length = buf.readVarInt();
            Component title = ComponentSerialization.TRUSTED_STREAM_CODEC.decode(buf);
            Component summary = ComponentSerialization.TRUSTED_STREAM_CODEC.decode(buf);
            return new BoundsS2C(token, min, max, width, height, length, title, summary);
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return ID;
        }
    }

    /**
     * 服务端 → 客户端：一批虚像方块（表面抽样，分批下发）。
     *
     * <p>坐标已是旋转后的绝对坐标，客户端只做渲染、不改动世界。
     */
    public record GhostBatchS2C(long token, List<String> palette, List<BlockPos> positions, int[] indices,
                                int total, boolean done) implements CustomPacketPayload {

        public static final Type<GhostBatchS2C> ID = new Type<>(SRE.id("train_editor_ghost_batch"));
        public static final StreamCodec<RegistryFriendlyByteBuf, GhostBatchS2C> CODEC =
                StreamCodec.of(GhostBatchS2C::encode, GhostBatchS2C::decode);

        private static void encode(RegistryFriendlyByteBuf buf, GhostBatchS2C payload) {
            buf.writeVarLong(payload.token);
            List<String> palette = payload.palette == null ? List.of() : payload.palette;
            buf.writeVarInt(palette.size());
            for (String spec : palette) {
                buf.writeUtf(spec == null ? "minecraft:air" : spec, MAX_SPEC);
            }
            List<BlockPos> positions = payload.positions == null ? List.of() : payload.positions;
            int[] indices = payload.indices == null ? new int[0] : payload.indices;
            int count = Math.min(positions.size(), indices.length);
            buf.writeVarInt(count);
            for (int i = 0; i < count; i++) {
                buf.writeBlockPos(positions.get(i));
                buf.writeVarInt(indices[i]);
            }
            buf.writeVarInt(payload.total);
            buf.writeBoolean(payload.done);
        }

        private static GhostBatchS2C decode(RegistryFriendlyByteBuf buf) {
            long token = buf.readVarLong();
            int paletteSize = Math.max(0, Math.min(buf.readVarInt(), 1024));
            List<String> palette = new ArrayList<>(paletteSize);
            for (int i = 0; i < paletteSize; i++) {
                palette.add(buf.readUtf(MAX_SPEC));
            }
            int count = Math.max(0, Math.min(buf.readVarInt(), 4096));
            List<BlockPos> positions = new ArrayList<>(count);
            int[] indices = new int[count];
            for (int i = 0; i < count; i++) {
                positions.add(buf.readBlockPos());
                indices[i] = buf.readVarInt();
            }
            int total = buf.readVarInt();
            boolean done = buf.readBoolean();
            return new GhostBatchS2C(token, palette, positions, indices, total, done);
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return ID;
        }
    }

    /** 服务端 → 客户端：操作结果提示；{@code clearPreview} 为真时同时清空虚像与预览令牌。 */
    public record StatusS2C(int level, Component message, boolean clearPreview) implements CustomPacketPayload {

        public static final Type<StatusS2C> ID = new Type<>(SRE.id("train_editor_status"));
        public static final StreamCodec<RegistryFriendlyByteBuf, StatusS2C> CODEC =
                StreamCodec.of(StatusS2C::encode, StatusS2C::decode);

        private static void encode(RegistryFriendlyByteBuf buf, StatusS2C payload) {
            buf.writeVarInt(payload.level);
            Component message = payload.message == null ? Component.empty() : payload.message;
            ComponentSerialization.TRUSTED_STREAM_CODEC.encode(buf, message);
            buf.writeBoolean(payload.clearPreview);
        }

        private static StatusS2C decode(RegistryFriendlyByteBuf buf) {
            int level = buf.readVarInt();
            Component message = ComponentSerialization.TRUSTED_STREAM_CODEC.decode(buf);
            boolean clearPreview = buf.readBoolean();
            return new StatusS2C(level, message, clearPreview);
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return ID;
        }
    }
}
