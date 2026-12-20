package org.agmas.noellesroles.vehicle.pump;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.agmas.noellesroles.Noellesroles;

/** 金币按次计价；升数与半径精确到小数点后两位。存档和网络输入使用同一套校验。 */
public record PumpSettings(int price, float litres, float radius) {
    static final PumpSettings DEFAULT = new PumpSettings(10, 20F, 6F);

    public boolean valid() {
        return price >= 0 && price <= 999999 && validAmount(litres, 0.01F, 9999.99F)
                && validAmount(radius, 1F, 32F);
    }

    private static boolean validAmount(float value, float min, float max) {
        return Float.isFinite(value) && value >= min && value <= max && Math.round(value * 100F) / 100F == value;
    }

    public static String number(float value) {
        return value == (int) value ? Integer.toString((int) value) : Float.toString(value);
    }

    /** 仅用于服务端开启和创造玩家提交编辑，不接受客户端指定车辆或请求扣款。 */
    public record Edit(BlockPos pos, UUID token, PumpSettings settings) implements CustomPacketPayload {
        public static final Type<Edit> ID = new Type<>(Noellesroles.id("fuel_pump_edit"));
        static final StreamCodec<RegistryFriendlyByteBuf, Edit> CODEC = StreamCodec.ofMember((edit, buf) -> {
            buf.writeBlockPos(edit.pos);
            buf.writeUUID(edit.token);
            buf.writeInt(edit.settings.price);
            buf.writeFloat(edit.settings.litres);
            buf.writeFloat(edit.settings.radius);
        }, buf -> new Edit(buf.readBlockPos(), buf.readUUID(),
                new PumpSettings(buf.readInt(), buf.readFloat(), buf.readFloat())));

        @Override
        public Type<Edit> type() {
            return ID;
        }
    }
}
