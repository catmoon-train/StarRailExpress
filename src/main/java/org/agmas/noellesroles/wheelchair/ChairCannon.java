package org.agmas.noellesroles.wheelchair;

import io.wifi.starrailexpress.content.entity.GrenadeEntity;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.init.ModEntities;
import org.agmas.noellesroles.init.ModItems;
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
    public static final int LOAD_TICKS = 40;
    public record Aim(int part, long loadStart, ItemStack round) implements CustomPacketPayload {
        public static final Type<Aim> ID = new Type<>(Noellesroles.id("chair_aim"));
        static final StreamCodec<RegistryFriendlyByteBuf,Aim> CODEC = StreamCodec.of(
            (buf,msg) -> {
                buf.writeVarInt(msg.part());
                buf.writeLong(msg.loadStart());
                ItemStack.OPTIONAL_STREAM_CODEC.encode(buf,msg.round());
            }, buf -> new Aim(buf.readVarInt(), buf.readLong(), ItemStack.OPTIONAL_STREAM_CODEC.decode(buf)));
        public Type<Aim> type() { return ID; }
    }

    private static final Aim CLOSED = new Aim(-1,-1,ItemStack.EMPTY);
    private static final class Session {
        final WheelchairModuleEntity part;
        long loadStart = -1;
        InteractionHand loadingHand;
        ItemStack selectedRound = ItemStack.EMPTY;

        void tickLoading(ServerPlayer player) {
            if (loadStart < 0) return;
            var held = player.getItemInHand(loadingHand);
            if (!ItemStack.isSameItemSameComponents(held, selectedRound)) {
                ModularWheelchairEntity.tell(player,"cannon_load_interrupted");
            } else if (player.level().getGameTime() - loadStart < LOAD_TICKS) {
                return;
            } else if (round(part).isEmpty()) {
                setRound(part,held);
                held.shrink(1);
            }
            loadStart = -1;
            loadingHand = null;
            selectedRound = ItemStack.EMPTY;
            sync(player);
        }
        Session(WheelchairModuleEntity part) { this.part = part; }

        void sync(ServerPlayer player) {
            ServerPlayNetworking.send(player,new Aim(part.getId(),loadStart,round(part)));
        }
    }
    private static final Map<ServerPlayer, Session> sessions = new HashMap<>();

    public static void register() {
        PayloadTypeRegistry.playS2C().register(Aim.ID,Aim.CODEC);
        ServerPlayConnectionEvents.DISCONNECT.register((handler,server) -> sessions.remove(handler.player));
        ServerTickEvents.END_SERVER_TICK.register(server -> sessions.entrySet().removeIf(entry -> {
            var player = entry.getKey();
            var session = entry.getValue();
            if (valid(player,session.part)) {
                session.part.aimAt(player);
                session.tickLoading(player);
                return false;
            }
            ServerPlayNetworking.send(entry.getKey(),CLOSED);
            return true;
        }));
    }

    static void begin(ServerPlayer player, WheelchairModuleEntity part) {
        if (!valid(player,part) || sessions.values().stream().anyMatch(session -> session.part == part)) return;
        ChairGrapple.endAim(player);
        ChairShockGun.endAim(player);
        var session = new Session(part);
        sessions.put(player,session);
        session.sync(player);
        ModularWheelchairEntity.tell(player,"aim");
    }

    private static boolean valid(ServerPlayer player, WheelchairModuleEntity part) {
        return part != null && !part.isRemoved() && part.level() == player.level() && player.isAlive()
            && !player.isSpectator() && player.canInteractWithEntity(part,0) && player.hasLineOfSight(part) && part.chair() != null
            && part.chair().isCannon(part) && part.chair().hasLockAccess(player);
    }

    static void endAim(ServerPlayer player) {
        if (sessions.remove(player) != null) ServerPlayNetworking.send(player,CLOSED);
    }

    private static InteractionHand ammunitionHand(ServerPlayer player) {
        for (var hand : InteractionHand.values()) {
            var held = player.getItemInHand(hand);
            if (held.is(ModItems.CHAIR_LEAD_SHOT) || held.is(ModItems.CHAIR_CANNON_SHELL) || held.is(Items.POTATO)) return hand;
        }
        return null;
    }

    private static ItemStack round(WheelchairModuleEntity part) {
        return part.chair().modules.get(part.slot()).ammunition().orElse(ItemStack.EMPTY);
    }

    private static void setRound(WheelchairModuleEntity part, ItemStack round) {
        var chair = part.chair();
        chair.modules.put(part.slot(),chair.modules.get(part.slot()).withAmmunition(round));
        chair.revision++;
    }

    static boolean unload(ServerPlayer player, WheelchairModuleEntity part) {
        if (sessions.containsKey(player) || !player.isPassenger() || !valid(player,part)
                || player.getRootVehicle() != part.chair().getRootVehicle()) return false;
        var round = round(part);
        if (!round.isEmpty()) {
            setRound(part,ItemStack.EMPTY);
            player.getInventory().placeItemBackInInventory(round.copyWithCount(1));
            sessions.forEach((operator,session) -> {
                if (session.part == part) session.sync(operator);
            });
        } else ModularWheelchairEntity.tell(player,"cannon_empty");
        return true;
    }

    static void input(ServerPlayer player, int id, boolean fire) {
        var session = sessions.get(player);
        if (session == null || session.part.getId() != id) return;
        var part = session.part;
        if (!fire || !valid(player,part)) {
            endAim(player);
            return;
        }
        if (session.loadStart >= 0) return;
        if (round(part).isEmpty()) {
            var hand = ammunitionHand(player);
            if (hand == null) ModularWheelchairEntity.tell(player,"cannon_no_shell");
            else {
                session.loadingHand = hand;
                session.selectedRound = player.getItemInHand(hand).copyWithCount(1);
                session.loadStart = player.level().getGameTime();
                session.sync(player);
            }
            return;
        }
        if (!part.chair().hasPoweredMotor()) {
            ModularWheelchairEntity.tell(player,"motor_required");
            return;
        }
        Projectile projectile;
        var ammo = round(part);
        if (ammo.is(Items.POTATO)) {
            var potato = new CannonPotatoEntity(ModEntities.CANNON_POTATO,player.level());
            potato.setLaunchChair(part.chair());
            projectile = potato;
        } else if (ammo.is(ModItems.CHAIR_LEAD_SHOT)) {
            var leadShot = new CannonLeadShotEntity(ModEntities.CANNON_LEAD_SHOT, player.level());
            leadShot.setLaunchChair(part.chair());
            projectile = leadShot;
        } else if (ammo.is(ModItems.CHAIR_CANNON_SHELL)) {
            var grenade = new GrenadeEntity(TMMEntities.GRENADE,player.level());
            grenade.setLaunchChair(part.chair());
            projectile = grenade;
        } else return;
        projectile.setOwner(player);
        var muzzle = part.getBoundingBox().getCenter().add(player.getLookAngle().scale(.4));
        projectile.setPos(muzzle.x,muzzle.y,muzzle.z);
        projectile.shootFromRotation(player,player.getXRot(),player.getYRot(),0,1.15f,1f);
        if (player.level().addFreshEntity(projectile)) {
            var sound = net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.getOptional(
                net.minecraft.resources.ResourceLocation.parse("createbigcannons:fire_big_cannon"))
                .orElse(net.minecraft.sounds.SoundEvents.GENERIC_EXPLODE.value());
            player.level().playSound(null,part.blockPosition(),sound,net.minecraft.sounds.SoundSource.BLOCKS,1f,.85f);
            setRound(part,ItemStack.EMPTY);
            session.sync(player);
        }
    }
}
