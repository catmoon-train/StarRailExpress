package org.agmas.noellesroles.wheelchair;

import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import org.agmas.noellesroles.ModDataComponentTypes;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.content.entity.WheelchairEntity;
import org.agmas.noellesroles.init.ModEntities;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class ModularChairItem extends Item {
    private final ChairFrame frame;
    public ModularChairItem() { this(ChairFrame.STANDARD); }
    public ModularChairItem(boolean fourWheel) { this(fourWheel ? ChairFrame.FOUR_WHEEL : ChairFrame.STANDARD); }
    public ModularChairItem(ChairFrame frame) { super(new Properties().stacksTo(1)); this.frame = frame; }
    public ChairFrame frame() { return frame; }
    public boolean isFourWheel() { return frame == ChairFrame.FOUR_WHEEL; }

    public static boolean convert(WheelchairEntity original) {
        if (!(original.level() instanceof ServerLevel level) || !original.isAlive()
                || original instanceof ModularWheelchairEntity || !original.getPassengers().isEmpty()) return false;
        var catalog = ChairCatalog.INSTANCE;
        var chassis = catalog.chassis;
        if (chassis == null) return false;
        var modules = new HashMap<>(chassis.modules());
        for (var part : Map.of("body", "seat", "axle", "differential_bearing").entrySet()) {
            var slot = chassis.slots().get(part.getKey());
            var type = Noellesroles.id(part.getValue());
            if (slot == null || !slot.accepts(type, catalog.definitions.get(type))) return false;
            modules.put(part.getKey(), new ChairData.ModuleInstance(type, 0, false, List.of()));
        }
        var axle=catalog.definitions.get(Noellesroles.id("differential_bearing"));
        var wheel=Noellesroles.id("wheel");
        if (axle==null) return false;
        for (String side : List.of("left","right")) {
            var port=axle.slots().get(side);
            if (port==null || !port.accepts(wheel,catalog.definitions.get(wheel))) return false;
            modules.put("axle/"+side,new ChairData.ModuleInstance(wheel,0,false,List.of()));
        }
        var chair = ModEntities.MODULAR_CHAIR.create(level);
        if (chair == null) return false;
        chair.moveTo(original.getX(), original.getY(), original.getZ(), original.getYRot(), 0);
        chair.yBodyRot = chair.yBodyRotO = chair.yHeadRot = chair.yHeadRotO = chair.getYRot();
        // 由装配恢复逻辑展开座椅的挂点。
        chair.restore(new ChairData.WheelchairAssembly(chassis.slots(), modules, 0, chassis.slotLimit()));
        chair.prepareCollision();
        if (level.getBlockCollisions(chair, chair.getBoundingBox()).iterator().hasNext()) return false;
        chair.setVehicleLock(original.getVehicleLock());
        if (!level.addFreshEntity(chair)) return false;
        original.discard();
        return true;
    }

    @Override public void appendHoverText(net.minecraft.world.item.ItemStack stack, TooltipContext ctx,
            java.util.List<net.minecraft.network.chat.Component> tips, net.minecraft.world.item.TooltipFlag flag) {
        var assembly = stack.get(ModDataComponentTypes.CHAIR_ASSEMBLY);
        var slots = assembly != null ? assembly.slots() : switch (frame) {
            case BICYCLE -> ChairGuide.client.bicycleSlots();
            case FOUR_WHEEL -> ChairGuide.client.fourWheelSlots();
            case STANDARD -> ChairGuide.client.slots();
        };
        tips.add(net.minecraft.network.chat.Component.translatable("chair.tip.chassis",
            assembly != null ? assembly.modules().size() : frame == ChairFrame.STANDARD ? ChairGuide.client.installed() : 0, slots.size()));
        tips.add(net.minecraft.network.chat.Component.translatable("chair.tip.open_gunsmith").withStyle(net.minecraft.ChatFormatting.GOLD));
        tips.add(net.minecraft.network.chat.Component.translatable("chair.tip.gunsmith_key",
            net.minecraft.network.chat.Component.keybind("key.noellesroles.chair")).withStyle(net.minecraft.ChatFormatting.YELLOW));
        tips.add(net.minecraft.network.chat.Component.translatable("chair.tip.view_lock",
            net.minecraft.network.chat.Component.keybind("key.noellesroles.chair_follow")).withStyle(net.minecraft.ChatFormatting.YELLOW));
        // 大装配只预览底盘直接挂点，完整层级在改装台查看。
        slots.entrySet().stream().filter(entry -> slots.size() <= 16 || !entry.getKey().contains("/"))
            .limit(16).map(Map.Entry::getValue).sorted(java.util.Comparator.comparing(ChairData.SlotSpec::name))
            .forEach(slot -> tips.add(net.minecraft.network.chat.Component.translatable(
                "chair.tip.slot", ChairGuide.name(slot.name()), slot.load())));
    }
    @Override public InteractionResult useOn(UseOnContext ctx) {
        var player = ctx.getPlayer();
        var level = ctx.getLevel();
        if (player == null || player.isSpectator()) return InteractionResult.PASS;
        // 禁止右键交互（交互封印）：不允许放置轮椅。
        if (player.hasEffect(org.agmas.noellesroles.init.ModEffects.INTERACT_BANED)) return InteractionResult.CONSUME;
        if (level.isClientSide) return InteractionResult.SUCCESS;
        var lockId = ctx.getItemInHand().get(ModDataComponentTypes.WHEELCHAIR_LOCK);
        if (!WheelchairLockItem.requireAccess(player, lockId)) return InteractionResult.FAIL;
        var chair = ModEntities.MODULAR_CHAIR.create(level);
        if (chair == null) return InteractionResult.FAIL;
        boolean adventure = player instanceof ServerPlayer serverPlayer
                && serverPlayer.gameMode.getGameModeForPlayer() == GameType.ADVENTURE
                && GameUtils.isGameRunning(serverPlayer);
        if (adventure) {
            chair.moveTo(player.getX(), player.getY(), player.getZ(), player.getYRot(), 0);
        } else {
            BlockPos pos = ctx.getClickedPos().relative(ctx.getClickedFace());
            chair.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, player.getYRot(), 0);
        }
        chair.yBodyRot = chair.yBodyRotO = chair.yHeadRot = chair.yHeadRotO = chair.getYRot();
        chair.setFrame(frame);
        chair.restore(ctx.getItemInHand().getOrDefault(ModDataComponentTypes.CHAIR_ASSEMBLY,
            frame.template()));
        chair.restoreBearingAngles(ctx.getItemInHand());
        chair.prepareCollision();
        if (adventure ? level.getBlockCollisions(chair, chair.getBoundingBox()).iterator().hasNext()
                : !level.noCollision(chair)) return InteractionResult.FAIL;
        chair.setVehicleLock(lockId);
        if (!level.addFreshEntity(chair)) return InteractionResult.FAIL;
        ctx.getItemInHand().consume(1, player);
        return InteractionResult.CONSUME;
    }
}
