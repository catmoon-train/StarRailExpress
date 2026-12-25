package org.agmas.noellesroles.vehicle;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.Util;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

import java.util.UUID;

/** 锁芯随实体存档，不写入生成卡。乘车许可只包住一次服务端登车，离座后不留白名单。 */
final class VehicleLock {
    private static final String LOCK = "VehicleLock";
    private final VehicleEntity car;
    private UUID id;
    private ServerPlayer permitted;
    private final BoardingRequests requests = new BoardingRequests();
    private UUID reviewer;
    private int shown, count;

    VehicleLock(VehicleEntity car) { this.car = car; }
    void save(CompoundTag tag) { if (id != null) tag.putUUID(LOCK, id); }
    void load(CompoundTag tag) { id = tag.hasUUID(LOCK) ? tag.getUUID(LOCK) : null; }

    private boolean matches(ItemStack stack) {
        if (id == null || !stack.is(Vehicles.LOCK_KEY)) return false;
        var data = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        return data.hasUUID(LOCK) && id.equals(data.getUUID(LOCK)) && data.hasUUID("Vehicle")
                && car.getUUID().equals(data.getUUID("Vehicle"));
    }

    boolean admits(ServerPlayer player) {
        if (id == null || player == permitted) return true;
        var inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) if (matches(inventory.getItem(i))) return true;
        return false;
    }

    void use(ServerPlayer player) {
        boolean install = player.getMainHandItem().is(Vehicles.LOCK);
        if (car.isVehicle() || !car.isAlive() || car.fuse() != 0 || Math.abs(car.speed()) >= .02
                || Math.abs(car.climb()) >= .02 || !car.nearBody(player)) {
            message(player, "busy");
        } else if (install && id == null) {
            id = UUID.randomUUID();
            CompoundTag tag = new CompoundTag();
            tag.putUUID(LOCK, id);
            tag.putUUID("Vehicle", car.getUUID());
            var key = new ItemStack(Vehicles.LOCK_KEY);
            key.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
            player.setItemInHand(InteractionHand.MAIN_HAND, key);
            syncFlags();
            message(player, "installed");
        } else if (!install && matches(player.getMainHandItem())) {
            id = null;
            requests.clear();
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Vehicles.LOCK));
            syncFlags();
            message(player, "removed");
        } else message(player, "locked");
    }

    boolean hasHolder() { return holder() != null; }

    void syncFlags() { car.syncLockFlags(id != null, holder() != null); }

    private ServerPlayer holder() {
        if (id != null && car.isAlive() && car.fuse() == 0) {
            for (var rider : car.getPassengers()) if (rider instanceof ServerPlayer p && p.getVehicle() == car
                    && car.mayRide(p) && admits(p)) return p;
        }
        return null;
    }

    private ServerPlayer eligible(UUID uuid) {
        if (!(car.level().getPlayerByUUID(uuid) instanceof ServerPlayer p) || p.isPassenger() || !car.mayRide(p)
                || !car.nearBody(p)) return null;
        return p;
    }

    // 用单调时钟折算 50ms 时间片，即使服务端降速也不会延长 15 秒时限。
    private static long now() { return Util.getMillis() / 50; }

    void request(ServerPlayer passenger, int preferred) {
        if (holder() == null || !car.nearBody(passenger)) {
            message(passenger, "locked");
            return;
        }
        tick();
        if (requests.offer(passenger.getUUID(), preferred, now())) {
            message(passenger, "sent");
            tick();
        }
    }

    void tick() {
        syncFlags();
        if (requests.size() == 0 && reviewer == null) return;
        var owner = holder();
        if (reviewer != null && (owner == null || !reviewer.equals(owner.getUUID()))) {
            if (car.level().getPlayerByUUID(reviewer) instanceof ServerPlayer old) {
                ServerPlayNetworking.send(old, new VehicleNetwork.Prompt(car.getId(), 0, "", 0, 0));
            }
            requests.clear();
            reviewer = null;
        }
        long now = now();
        requests.expire(now, uuid -> eligible(uuid) != null);
        var first = requests.head();
        if (owner == null) { requests.clear(); return; }
        int ticket = first == null ? 0 : first.ticket();
        if (ticket == shown && count == requests.size()) return;
        shown = ticket;
        count = requests.size();
        reviewer = first == null ? null : owner.getUUID();
        String name = first == null ? "" : car.level().getPlayerByUUID(first.player()).getGameProfile().getName();
        ServerPlayNetworking.send(owner, new VehicleNetwork.Prompt(car.getId(), ticket, name, count,
                first == null ? 0 : (int)(first.until() - now)));
    }

    void answer(ServerPlayer sender, int ticket, boolean allow) {
        tick();
        if (!sender.getUUID().equals(reviewer) || holder() != sender) return;
        var first = requests.answer(ticket);
        if (first == null) return;
        var target = eligible(first.player());
        if (target != null && first.until() > now()) {
            if (!allow) message(target, "denied");
            else {
                permitted = target;
                try {
                    if (Math.abs(car.speed()) >= .1 || !car.board(target, first.seat())) message(target, "failed");
                } finally { permitted = null; }
            }
        }
        tick();
    }

    private static void message(ServerPlayer player, String key) {
        player.displayClientMessage(Component.translatable("vehicle.lock." + key), true);
    }
}
