package org.agmas.noellesroles.wheelchair;

import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import org.agmas.noellesroles.ModDataComponentTypes;
import org.agmas.noellesroles.init.ModEntities;

public final class ModularChairItem extends Item {
    public ModularChairItem() { super(new Properties().stacksTo(1)); }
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
        var chair = ModEntities.MODULAR_CHAIR.create(level);
        if (chair == null) return InteractionResult.FAIL;
        BlockPos pos = ctx.getClickedPos().relative(ctx.getClickedFace());
        chair.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, player.getYRot(), 0);
        chair.yBodyRot = chair.yBodyRotO = chair.yHeadRot = chair.yHeadRotO = chair.getYRot();
        if (!level.noCollision(chair)) return InteractionResult.FAIL;
        chair.restore(ctx.getItemInHand().getOrDefault(ModDataComponentTypes.CHAIR_ASSEMBLY, ChairCatalog.INSTANCE.chassis));
        if (!level.addFreshEntity(chair)) return InteractionResult.FAIL;
        ctx.getItemInHand().consume(1, player);
        return InteractionResult.CONSUME;
    }
}
