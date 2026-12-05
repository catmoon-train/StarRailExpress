package org.agmas.noellesroles.wheelchair;

import io.wifi.starrailexpress.content.entity.GrenadeEntity;
import io.wifi.starrailexpress.content.item.GrenadeItem;
import io.wifi.starrailexpress.index.TMMEntities;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.*;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.noellesroles.Noellesroles;
import java.util.HashMap;
import java.util.Map;

public final class ChairCannon {
    public record Aim(int part) implements CustomPacketPayload {
        public static final Type<Aim> ID = new Type<>(Noellesroles.id("chair_aim"));
        static final StreamCodec<RegistryFriendlyByteBuf,Aim> CODEC = StreamCodec.of(
            (buf,msg) -> buf.writeVarInt(msg.part()), buf -> new Aim(buf.readVarInt()));
        public Type<Aim> type() { return ID; }
    }

    private static final Map<ServerPlayer, WheelchairModuleEntity> sessions = new HashMap<>();

    public static void register() {
        PayloadTypeRegistry.playS2C().register(Aim.ID,Aim.CODEC);
        ServerPlayConnectionEvents.DISCONNECT.register((handler,server) -> sessions.remove(handler.player));
        ServerTickEvents.END_SERVER_TICK.register(server -> sessions.entrySet().removeIf(entry -> {
            if (valid(entry.getKey(),entry.getValue())) {
                entry.getValue().aimAt(entry.getKey());
                return false;
            }
            ServerPlayNetworking.send(entry.getKey(),new Aim(-1));
            return true;
        }));
    }

    static void begin(ServerPlayer player, WheelchairModuleEntity part) {
        if (!valid(player,part) || sessions.containsValue(part)) return;
        sessions.put(player,part);
        ServerPlayNetworking.send(player,new Aim(part.getId()));
        ModularWheelchairEntity.tell(player,"aim");
    }

    private static boolean valid(ServerPlayer player, WheelchairModuleEntity part) {
        return part != null && !part.isRemoved() && part.level() == player.level() && player.isAlive()
            && !player.isSpectator() && player.canInteractWithEntity(part,0) && player.hasLineOfSight(part) && part.chair() != null
            && part.chair().isCannon(part);
    }

    static void endAim(ServerPlayer player) {
        if (sessions.remove(player) != null) ServerPlayNetworking.send(player,new Aim(-1));
    }

    static void input(ServerPlayer player, int id, boolean fire) {
        var part = sessions.get(player);
        if (part == null || part.getId() != id) return;
        if (!fire || !valid(player,part)) {
            endAim(player);
            return;
        }
        if (GrenadeItem.isAnyGrenadeOnCooldown(player)) {
            ModularWheelchairEntity.tell(player,"cannon_cooldown");
            return;
        }
        var grenade = new GrenadeEntity(TMMEntities.GRENADE,player.level());
        grenade.setOwner(player);
        grenade.setLaunchChair(part.chair());
        var muzzle = part.getBoundingBox().getCenter().add(player.getLookAngle().scale(.4));
        grenade.setPos(muzzle.x,muzzle.y,muzzle.z);
        grenade.shootFromRotation(player,player.getXRot(),player.getYRot(),0,1.15f,1f);
        if (player.level().addFreshEntity(grenade)) GrenadeItem.addGrenadeCooldown(player);
    }
}
