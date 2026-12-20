package org.agmas.noellesroles.vehicle.pump;

import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.vehicle.pump.PumpSettings.Edit;

/** 加油柱公共入口；创造分页由场景方块注册处统一添加。 */
public final class FuelPump {
    private static final ResourceLocation ID = Noellesroles.id("fuel_pump");
    public static final Block BLOCK = new PumpBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_RED)
            .sound(SoundType.METAL).strength(3.5F, 8F).noOcclusion().noLootTable().pushReaction(PushReaction.BLOCK));
    public static final BlockItem ITEM = new BlockItem(BLOCK, new Item.Properties());
    public static final BlockEntityType<PumpBlockEntity> BLOCK_ENTITY =
            BlockEntityType.Builder.of(PumpBlockEntity::new, BLOCK).build(null);

    private FuelPump() {
    }

    public static void register() {
        Registry.register(BuiltInRegistries.BLOCK, ID, BLOCK);
        Registry.register(BuiltInRegistries.ITEM, ID, ITEM);
        ITEM.registerBlocks(Item.BY_BLOCK, ITEM);
        Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, ID, BLOCK_ENTITY);
        PayloadTypeRegistry.playS2C().register(Edit.ID, Edit.CODEC);
        PayloadTypeRegistry.playC2S().register(Edit.ID, Edit.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Edit.ID, (edit, context) ->
                context.server().execute(() -> PumpBlockEntity.saveEdit(context.player(), edit)));
        UseBlockCallback.EVENT.register(PumpBlock::onUse);
    }
}
