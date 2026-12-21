package org.agmas.noellesroles.game.instinct;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.Noellesroles;

import java.util.List;
import java.util.UUID;

/** 每次完整替换。半径为零表示撤销；UUID 仅用于匹配已有的玩家信息与直觉规则。 */
public record InstinctPositions(double radius, List<Entry> entries) implements CustomPacketPayload {
    public static final Type<InstinctPositions> ID = new Type<>(Noellesroles.id("instinct_positions"));
    public static final StreamCodec<FriendlyByteBuf, InstinctPositions> CODEC = StreamCodec.ofMember(
            (packet, buf) -> {
                buf.writeDouble(packet.radius);
                buf.writeCollection(packet.entries, (out, e) -> {
                    out.writeUUID(e.id);
                    out.writeVec3(e.position);
                });
            },
            buf -> new InstinctPositions(buf.readDouble(), buf.readList(in -> new Entry(in.readUUID(), in.readVec3()))));

    public record Entry(UUID id, Vec3 position) {}

    @Override
    public Type<InstinctPositions> type() { return ID; }

    /** 普通视距使用独立通道，不能将直觉快照中的遮挡目标当成可见玩家。 */
    public record Visible(InstinctPositions positions) implements CustomPacketPayload {
        public static final Type<Visible> ID = new Type<>(Noellesroles.id("visible_player_positions"));
        public static final StreamCodec<FriendlyByteBuf, Visible> CODEC =
                InstinctPositions.CODEC.map(Visible::new, Visible::positions);

        @Override
        public Type<Visible> type() { return ID; }
    }

    /** 仅表达需求，开关不授予任何权限。 */
    public record Toggle(boolean enabled) implements CustomPacketPayload {
        public static final Type<Toggle> ID = new Type<>(Noellesroles.id("instinct_tracking"));
        public static final StreamCodec<FriendlyByteBuf, Toggle> CODEC = StreamCodec.ofMember(
                (packet, buf) -> buf.writeBoolean(packet.enabled), buf -> new Toggle(buf.readBoolean()));

        @Override
        public Type<Toggle> type() { return ID; }
    }
}
