package org.agmas.noellesroles.vehicle.pump;

import static org.agmas.noellesroles.vehicle.pump.PumpSettings.number;

import java.util.Locale;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.utils.MoneyUtils;
import org.agmas.noellesroles.vehicle.VehicleEntity;
import org.agmas.noellesroles.vehicle.pump.PumpSettings.Edit;
import org.jetbrains.annotations.Nullable;

/** 仅下半部存储参数；编辑许可不存档、不随价牌同步，拆除或重开即失效。 */
public final class PumpBlockEntity extends BlockEntity {
    private record Session(UUID player, UUID token, BlockHitResult hit, long expires) {}

    private PumpSettings settings = PumpSettings.DEFAULT;
    private @Nullable Session session;

    PumpBlockEntity(BlockPos pos, BlockState state) {
        super(FuelPump.BLOCK_ENTITY, pos, state);
    }

    public PumpSettings settings() {
        return settings;
    }

    void interact(ServerPlayer player, BlockHitResult hit) {
        if (!player.isShiftKeyDown()) {
            refuel(player);
        } else if (player.isCreative()) {
            session = new Session(player.getUUID(), UUID.randomUUID(), hit, player.serverLevel().getGameTime() + 20 * 120);
            ServerPlayNetworking.send(player, new Edit(worldPosition, session.token, settings));
        } else {
            message(player, "quote", settings.price(), number(settings.litres()), number(settings.radius()));
        }
    }

    static void saveEdit(ServerPlayer player, Edit edit) {
        ServerLevel level = player.serverLevel();
        BlockPos pos = edit.pos();
        if (!player.isCreative() || !player.isAlive() || player.isSpectator() || player.isRemoved()
                || player.distanceToSqr(Vec3.atCenterOf(pos)) > 64 || !level.hasChunkAt(pos)
                || !(level.getBlockEntity(pos) instanceof PumpBlockEntity pump)) return;
        Session session = pump.session;
        if (session == null || !session.player.equals(player.getUUID()) || !session.token.equals(edit.token())) {
            message(player, "expired");
            return;
        }
        pump.session = null;
        if (session.expires < level.getGameTime() || !edit.settings().valid()
                || PumpBlock.reachablePump(player, session.hit) != pump) {
            message(player, "expired");
            return;
        }
        pump.settings = edit.settings();
        pump.setChanged();
        BlockState state = pump.getBlockState();
        level.sendBlockUpdated(pos, state, state, Block.UPDATE_CLIENTS);
        message(player, "saved", pump.settings.price(), number(pump.settings.litres()), number(pump.settings.radius()));
    }

    private static boolean eligible(VehicleEntity vehicle) {
        return vehicle.isAlive() && vehicle.usesFuel() && vehicle.canRefuel() && vehicle.fuel() >= 0F
                && Float.isFinite(vehicle.capacity()) && vehicle.capacity() > vehicle.fuel();
    }

    private @Nullable VehicleEntity findVehicle(ServerPlayer player) {
        Vec3 center = Vec3.atBottomCenterOf(worldPosition);
        double radius = settings.radius();
        double closest = radius * radius;
        // 在车上只为本车付款；即便满油或没停稳，也不把钱花在隔壁车上。
        if (player.getRootVehicle() instanceof VehicleEntity own) {
            return own.level() == level && own.distanceToSqr(center) <= closest && eligible(own) ? own : null;
        }
        VehicleEntity target = null;
        AABB area = new AABB(worldPosition).inflate(radius);
        for (VehicleEntity vehicle : player.serverLevel().getEntitiesOfClass(VehicleEntity.class, area)) {
            double distance = vehicle.distanceToSqr(center);
            if (distance <= closest && eligible(vehicle)) {
                target = vehicle;
                closest = distance;
            }
        }
        return target;
    }

    private void refuel(ServerPlayer player) {
        VehicleEntity vehicle = findVehicle(player);
        if (vehicle == null) {
            message(player, player.getRootVehicle() instanceof VehicleEntity ? "own_unavailable" : "none",
                    number(settings.radius()));
            return;
        }
        float amount = Math.min(settings.litres(), vehicle.capacity() - vehicle.fuel());
        if (!(vehicle.fuel() + amount > vehicle.fuel())) {
            message(player, "unchanged");
            return;
        }
        // 服务端主线程一次完成校验、付款和加油。失败恢复原余额，不走会被当作收入扣税的加钱路径。
        int price = settings.price();
        int balance = MoneyUtils.getBalance(player);
        if (price > 0 && !MoneyUtils.cost(player, price)) {
            message(player, "funds", price, balance);
            return;
        }
        float added = 0F;
        try {
            added = vehicle.refuel(amount);
        } finally {
            if (price > 0 && !(Float.isFinite(added) && added > 0F)) MoneyUtils.setBalance(player, balance);
        }
        if (!(Float.isFinite(added) && added > 0F)) {
            message(player, "unchanged");
            return;
        }
        message(player, "filled", vehicle.getDisplayName(), String.format(Locale.ROOT, "%.2f", added), price,
                String.format(Locale.ROOT, "%.2f", vehicle.fuel()), number(vehicle.capacity()));
    }

    static void message(ServerPlayer player, String key, Object... args) {
        player.displayClientMessage(Component.translatable("message.noellesroles.fuel_pump." + key, args), true);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider provider) {
        super.saveAdditional(tag, provider);
        tag.putInt("Price", settings.price());
        tag.putFloat("Litres", settings.litres());
        tag.putFloat("Radius", settings.radius());
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider provider) {
        super.loadAdditional(tag, provider);
        PumpSettings loaded = new PumpSettings(tag.getInt("Price"), tag.getFloat("Litres"), tag.getFloat("Radius"));
        settings = tag.contains("Price", Tag.TAG_INT) && loaded.valid() ? loaded : PumpSettings.DEFAULT;
        session = null;
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider provider) {
        return saveWithoutMetadata(provider);
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
