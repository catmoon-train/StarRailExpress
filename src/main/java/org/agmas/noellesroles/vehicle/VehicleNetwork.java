package org.agmas.noellesroles.vehicle;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.noellesroles.Noellesroles;

public final class VehicleNetwork {
    /** 非负数为目标座位；负数为不依赖驾驶输入的乘员操作。 */
    public record Crew(int vehicle, int request) implements CustomPacketPayload {
        public static final int LEAVE = -1, FIRE = -2;
        public static final Type<Crew> ID = new Type<>(Noellesroles.id("vehicle_crew"));
        static final StreamCodec<RegistryFriendlyByteBuf, Crew> CODEC = StreamCodec.of(
                (b, p) -> b.writeVarInt(p.vehicle).writeByte(p.request), b -> new Crew(b.readVarInt(), b.readByte()));
        @Override public Type<Crew> type() { return ID; }
    }

    public record Drive(int keys, int action) implements CustomPacketPayload {
        public static final Type<Drive> ID = new Type<>(Noellesroles.id("drive_vehicle"));
        static final StreamCodec<RegistryFriendlyByteBuf, Drive> CODEC = StreamCodec.of(
                (b, p) -> b.writeByte(p.keys).writeShort(p.action), b -> new Drive(b.readByte(), b.readShort()));
        @Override public Type<Drive> type() { return ID; }
    }

    public record Open(int target, CompoundTag spec) implements CustomPacketPayload {
        public static final Type<Open> ID = new Type<>(Noellesroles.id("open_vehicle"));
        static final StreamCodec<RegistryFriendlyByteBuf, Open> CODEC = StreamCodec.of(
                (b, p) -> { b.writeInt(p.target); b.writeNbt(p.spec); }, b -> new Open(b.readInt(), b.readNbt()));
        @Override public Type<Open> type() { return ID; }
    }

    public record Edit(int target, CompoundTag spec) implements CustomPacketPayload {
        public static final Type<Edit> ID = new Type<>(Noellesroles.id("edit_vehicle"));
        static final StreamCodec<RegistryFriendlyByteBuf, Edit> CODEC = StreamCodec.of(
                (b, p) -> { b.writeInt(p.target); b.writeNbt(p.spec); }, b -> new Edit(b.readInt(), b.readNbt()));
        @Override public Type<Edit> type() { return ID; }
    }

    public record Prompt(int vehicle, int ticket, String name, int count, int ticks) implements CustomPacketPayload {
        public static final Type<Prompt> ID = new Type<>(Noellesroles.id("vehicle_prompt"));
        static final StreamCodec<RegistryFriendlyByteBuf, Prompt> CODEC = StreamCodec.of(
                (b, p) -> b.writeVarInt(p.vehicle).writeVarInt(p.ticket).writeUtf(p.name, 64).writeVarInt(p.count).writeVarInt(p.ticks),
                b -> new Prompt(b.readVarInt(), b.readVarInt(), b.readUtf(64), b.readVarInt(), b.readVarInt()));
        @Override public Type<Prompt> type() { return ID; }
    }

    public record Answer(int vehicle, int ticket, boolean allow) implements CustomPacketPayload {
        public static final Type<Answer> ID = new Type<>(Noellesroles.id("vehicle_answer"));
        static final StreamCodec<RegistryFriendlyByteBuf, Answer> CODEC = StreamCodec.of(
                (b, p) -> b.writeVarInt(p.vehicle).writeVarInt(p.ticket).writeBoolean(p.allow),
                b -> new Answer(b.readVarInt(), b.readVarInt(), b.readBoolean()));
        @Override public Type<Answer> type() { return ID; }
    }

    public record Exterior(int vehicle) implements CustomPacketPayload {
        public static final Type<Exterior> ID = new Type<>(Noellesroles.id("vehicle_exterior"));
        static final StreamCodec<RegistryFriendlyByteBuf, Exterior> CODEC = StreamCodec.of(
                (b, p) -> b.writeVarInt(p.vehicle), b -> new Exterior(b.readVarInt()));
        @Override public Type<Exterior> type() { return ID; }
    }

    static void open(ServerPlayer player, VehicleEntity car) {
        ServerPlayNetworking.send(player, new Open(car == null ? -1 : car.getId(), car == null ? new CompoundTag() : car.spec().save()));
    }

    static void register() {
        PayloadTypeRegistry.playC2S().register(Drive.ID, Drive.CODEC);
        PayloadTypeRegistry.playS2C().register(Prompt.ID, Prompt.CODEC);
        PayloadTypeRegistry.playC2S().register(Answer.ID, Answer.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Answer.ID, (p, ctx) -> {
            if (ctx.player().getVehicle() instanceof VehicleEntity car && car.getId() == p.vehicle)
                car.lock.answer(ctx.player(), p.ticket, p.allow);
        });
        PayloadTypeRegistry.playC2S().register(Exterior.ID, Exterior.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Exterior.ID, (p, ctx) -> {
            if (ctx.player().level().getEntity(p.vehicle) instanceof VehicleEntity car)
                car.interactExterior(ctx.player(), null);
        });
        PayloadTypeRegistry.playC2S().register(Crew.ID, Crew.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Crew.ID, (packet, ctx) -> {
            ServerPlayer player = ctx.player();
            if (!(player.getVehicle() instanceof VehicleEntity car) || car.getId() != packet.vehicle) return;
            if (packet.request == Crew.LEAVE) {
                player.stopRiding();
                player.setShiftKeyDown(false);
            } else if (car.isAlive() && car.mayRide(player) && car.fuse() == 0) {
                if (packet.request < Crew.FIRE && car.model().mech()) car.mech().action(player, packet.request);
                else if (packet.request < Crew.FIRE && car.gunship() != null) car.gunship().action(car, player, packet.request);
                else if (packet.request == Crew.FIRE) car.fire(player);
                else if (!car.changeSeat(player, packet.request)) {
                    player.displayClientMessage(Component.translatable("vehicle.seat_taken"), true);
                }
            }
        });
        PayloadTypeRegistry.playC2S().register(Edit.ID, Edit.CODEC);
        PayloadTypeRegistry.playS2C().register(Open.ID, Open.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Drive.ID, (p, ctx) -> {
            if (ctx.player().getVehicle() instanceof VehicleEntity car) car.input(ctx.player(), p.keys, p.action);
        });
        ServerPlayNetworking.registerGlobalReceiver(Edit.ID, (p, ctx) -> {
            ServerPlayer player = ctx.player();
            if (p.spec == null || !player.isCreative() && !player.hasPermissions(2)) return;
            VehicleSpec spec = VehicleSpec.read(p.spec);
            if (p.target == -1) {
                var stack = Vehicles.card(spec);
                if (!player.getInventory().add(stack)) player.drop(stack, false);
            } else if (player.isCreative() && player.getMainHandItem().is(Vehicles.EDITOR)
                    && player.level().getEntity(p.target) instanceof VehicleEntity car
                    && (player.distanceToSqr(car) <= 64 || car.train != null && car.nearBody(player))
                    && !car.isVehicle() && car.grounded() && Math.abs(car.speed()) < .02 && car.fuse() == 0) {
                if (car.isCarriage() || spec.model().aquatic() && !Double.isFinite(BoatWater.target(car))
                        || !VehicleCollision.fits(car, spec.model()) || !TrainConsist.fits(car, spec)) {
                    player.displayClientMessage(Component.translatable("vehicle.space"), true);
                    return;
                }
                car.configure(spec);
                player.displayClientMessage(Component.translatable("vehicle.saved"), true);
            } else player.displayClientMessage(Component.translatable("vehicle.busy"), true);
        });
    }
}
