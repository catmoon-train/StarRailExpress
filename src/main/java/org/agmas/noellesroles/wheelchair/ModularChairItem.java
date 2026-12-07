package org.agmas.noellesroles.wheelchair;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import org.agmas.noellesroles.ModDataComponentTypes;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.content.entity.WheelchairEntity;
import org.agmas.noellesroles.init.ModEntities;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class ModularChairItem extends Item {
    public ModularChairItem() { super(new Properties().stacksTo(1)); }

    public static boolean convert(WheelchairEntity original) {
        if (!(original.level() instanceof ServerLevel level) || !original.isAlive()
                || original instanceof ModularWheelchairEntity || !original.getPassengers().isEmpty()) return false;
        var catalog = ChairCatalog.INSTANCE;
        var chassis = catalog.chassis;
        if (chassis == null) return false;
        var modules = new HashMap<>(chassis.modules());
        for (var part : Map.of("body", "seat", "track_left", "wheel", "track_right", "wheel").entrySet()) {
            var slot = chassis.slots().get(part.getKey());
            var type = Noellesroles.id(part.getValue());
            if (slot == null || !slot.accepts(type, catalog.definitions.get(type))) return false;
            modules.put(part.getKey(), new ChairData.ModuleInstance(type, 0, false, List.of()));
        }
        var chair = ModEntities.MODULAR_CHAIR.create(level);
        if (chair == null) return false;
        chair.moveTo(original.getX(), original.getY(), original.getZ(), original.getYRot(), 0);
        chair.yBodyRot = chair.yBodyRotO = chair.yHeadRot = chair.yHeadRotO = chair.getYRot();
        if (level.getBlockCollisions(chair, chair.getBoundingBox()).iterator().hasNext()) return false;
        // 由装配恢复逻辑展开座椅的挂点。
        chair.restore(new ChairData.WheelchairAssembly(chassis.slots(), modules, 0, chassis.slotLimit()));
        chair.setVehicleLock(original.getVehicleLock());
        if (!level.addFreshEntity(chair)) return false;
        original.discard();
        return true;
    }

    @Override public void appendHoverText(net.minecraft.world.item.ItemStack stack, TooltipContext ctx,
            java.util.List<net.minecraft.network.chat.Component> tips, net.minecraft.world.item.TooltipFlag flag) {
        var assembly = stack.get(ModDataComponentTypes.CHAIR_ASSEMBLY);
        var slots = assembly == null ? ChairGuide.client.slots() : assembly.slots();
        tips.add(net.minecraft.network.chat.Component.translatable("chair.tip.chassis",
            assembly == null ? ChairGuide.client.installed() : assembly.modules().size(), slots.size()));
        slots.values().stream().sorted(java.util.Comparator.comparing(ChairData.SlotSpec::name)).forEach(slot ->
            tips.add(net.minecraft.network.chat.Component.translatable("chair.tip.slot", ChairGuide.name(slot.name()), slot.load())));
    }
    @Override public InteractionResult useOn(UseOnContext ctx) {
        var player = ctx.getPlayer();
        var level = ctx.getLevel();
        if (player == null || player.isSpectator()) return InteractionResult.PASS;
        if (level.isClientSide) return InteractionResult.SUCCESS;
        var lockId = ctx.getItemInHand().get(ModDataComponentTypes.WHEELCHAIR_LOCK);
        if (!WheelchairLockItem.requireAccess(player, lockId)) return InteractionResult.FAIL;
        var chair = ModEntities.MODULAR_CHAIR.create(level);
        if (chair == null) return InteractionResult.FAIL;
        BlockPos pos = ctx.getClickedPos().relative(ctx.getClickedFace());
        chair.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, player.getYRot(), 0);
        chair.yBodyRot = chair.yBodyRotO = chair.yHeadRot = chair.yHeadRotO = chair.getYRot();
        if (!level.noCollision(chair)) return InteractionResult.FAIL;
        chair.restore(ctx.getItemInHand().getOrDefault(ModDataComponentTypes.CHAIR_ASSEMBLY, ChairCatalog.INSTANCE.chassis));
        chair.setVehicleLock(lockId);
        if (!level.addFreshEntity(chair)) return InteractionResult.FAIL;
        ctx.getItemInHand().consume(1, player);
        return InteractionResult.CONSUME;
    }
}
