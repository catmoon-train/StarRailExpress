package org.agmas.noellesroles.packet;

import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role_data.killer.ScattererRoleData;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/** 客户端仅提交外形编号，以及玩家外形所需的身份。 */
public record ScattererFormC2SPayload(int form, @Nullable UUID target) implements CustomPacketPayload {
    public static final Type<ScattererFormC2SPayload> ID = new Type<>(Noellesroles.id("scatterer_form"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ScattererFormC2SPayload> CODEC = StreamCodec.ofMember(
            (payload, buf) -> {
                buf.writeVarInt(payload.form());
                buf.writeBoolean(payload.target() != null);
                if (payload.target() != null) buf.writeUUID(payload.target());
            },
            buf -> new ScattererFormC2SPayload(buf.readVarInt(), buf.readBoolean() ? buf.readUUID() : null));

    public static void register() {
        PayloadTypeRegistry.playC2S().register(ID, CODEC);
        ServerPlayNetworking.registerGlobalReceiver(ID, ScattererFormC2SPayload::receive);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }

    private static void receive(ScattererFormC2SPayload payload, ServerPlayNetworking.Context context) {
        if (payload.form() < ScattererRoleData.FORM_SELF || payload.form() > ScattererRoleData.FORM_PLAYER
                || (payload.form() == ScattererRoleData.FORM_PLAYER) != (payload.target() != null)) return;
        context.server().execute(() -> {
            var player = context.player();
            var game = SREGameWorldComponent.KEY.get(player.level());
            if (!game.isRunning() || !game.isRole(player, ModRoles.SCATTERER)
                    || !GameUtils.isPlayerAliveAndSurvival(player)) return;
            ScattererRoleData data = RoleData.getNullable(ScattererRoleData.class, player);
            if (data != null && (payload.target() == null || data.getUnlocked().containsKey(payload.target()))) {
                data.requestForm(payload.form(), payload.target());
            }
        });
    }
}
