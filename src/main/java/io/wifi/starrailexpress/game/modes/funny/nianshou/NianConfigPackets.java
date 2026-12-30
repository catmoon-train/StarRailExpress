package io.wifi.starrailexpress.game.modes.funny.nianshou;

import io.wifi.StarRailExpressID;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.UUID;

/** 管理消息只发给操作员。人数段数量先检查再分配，非法数值不能部分写入。 */
public final class NianConfigPackets {
    private NianConfigPackets() {}

    public enum Result { OPEN, APPLIED, STALE, BUSY, SAFETY, INVALID, DENIED }

    public record Panel(UUID window, UUID revision, Result result, int safeSeconds, int overrideMinutes,
                        NianSettings settings) implements CustomPacketPayload {
        public static final Type<Panel> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(
                StarRailExpressID.MOD_ID, "nian_config_panel"));
        static final StreamCodec<FriendlyByteBuf, Panel> CODEC = StreamCodec.of((buf, p) -> {
            buf.writeUUID(p.window);
            buf.writeUUID(p.revision);
            buf.writeEnum(p.result);
            buf.writeVarInt(p.safeSeconds);
            buf.writeVarInt(p.overrideMinutes);
            write(buf, p.settings);
        }, buf -> new Panel(buf.readUUID(), buf.readUUID(), buf.readEnum(Result.class),
                buf.readVarInt(), buf.readVarInt(), read(buf)));

        @Override public Type<Panel> type() { return TYPE; }
    }

    public record Save(UUID window, UUID revision, NianSettings settings) implements CustomPacketPayload {
        public static final Type<Save> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(
                StarRailExpressID.MOD_ID, "nian_config_save"));
        static final StreamCodec<FriendlyByteBuf, Save> CODEC = StreamCodec.of((buf, p) -> {
            buf.writeUUID(p.window);
            buf.writeUUID(p.revision);
            write(buf, p.settings);
        }, buf -> new Save(buf.readUUID(), buf.readUUID(), read(buf)));

        @Override public Type<Save> type() { return TYPE; }
    }

    private static void write(FriendlyByteBuf buf, NianSettings s) {
        buf.writeVarInt(s.fixedBeastHealth());
        buf.writeVarInt(s.hunterHealth());
        buf.writeVarInt(s.damage().base());
        buf.writeVarInt(s.damage().first());
        buf.writeVarInt(s.damage().second());
        buf.writeVarInt(s.minutes());
        buf.writeVarInt(s.bands().size());
        for (var b : s.bands()) {
            buf.writeVarInt(b.min());
            buf.writeVarInt(b.max());
            buf.writeVarInt(b.beasts());
            buf.writeVarInt(b.beastHealth());
            buf.writeVarInt(b.hunterHealth());
        }
    }

    private static NianSettings read(FriendlyByteBuf buf) {
        int beast = buf.readVarInt(), hunter = buf.readVarInt();
        int base = buf.readVarInt(), first = buf.readVarInt(), second = buf.readVarInt();
        int minutes = buf.readVarInt(), size = buf.readVarInt();
        if (size < 0 || size > NianSettings.MAX_BANDS) throw new IllegalArgumentException("围猎人数段数量越界");
        var bands = new ArrayList<NianSettings.Band>(size);
        for (int i = 0; i < size; i++) bands.add(new NianSettings.Band(buf.readVarInt(), buf.readVarInt(),
                buf.readVarInt(), buf.readVarInt(), buf.readVarInt()));
        try {
            return new NianSettings(beast, hunter, new NianGunDamage(base, first, second), minutes, bands);
        } catch (IllegalArgumentException invalid) {
            return null;
        }
    }
}
