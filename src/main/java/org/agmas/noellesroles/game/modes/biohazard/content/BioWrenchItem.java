package org.agmas.noellesroles.game.modes.biohazard.content;

import io.wifi.starrailexpress.content.block.LockableButtonBlock;
import io.wifi.starrailexpress.content.block.SmallDoorBlock;
import io.wifi.starrailexpress.content.block_entity.SmallDoorBlockEntity;
import io.wifi.starrailexpress.index.TMMSounds;
import io.wifi.starrailexpress.util.AdventureUsable;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import org.agmas.noellesroles.content.item.ReinforcementItem;
import org.agmas.noellesroles.content.item.ScrewdriverItem;
import org.agmas.noellesroles.game.modes.biohazard.roguelike.BiohazardCardId;
import org.agmas.noellesroles.game.modes.biohazard.session.BiohazardSessions;
import org.jetbrains.annotations.NotNull;

public class BioWrenchItem extends Item implements AdventureUsable {
    public BioWrenchItem(Properties properties) {
        super(properties);
    }

    @Override
    public @NotNull InteractionResult useOn(@NotNull UseOnContext context) {
        Player player = context.getPlayer();
        Level world = context.getLevel();
        if (player == null) {
            return InteractionResult.PASS;
        }
        BlockPos pos = context.getClickedPos();
        BlockState state = world.getBlockState(pos);
        BlockPos lowerPos = pos;
        boolean isDoor = false;
        if (state.getBlock() instanceof SmallDoorBlock) {
            lowerPos = state.getValue(SmallDoorBlock.HALF) == DoubleBlockHalf.LOWER ? pos : pos.below();
            isDoor = true;
        } else if (state.getBlock() instanceof LockableButtonBlock) {
            isDoor = true;
        }
        if (!isDoor || !(world.getBlockEntity(lowerPos) instanceof SmallDoorBlockEntity doorEntity)) {
            return InteractionResult.PASS;
        }
        if (!doorEntity.isBlasted()) {
            return InteractionResult.PASS;
        }
        if (world.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (world instanceof ServerLevel serverLevel && player instanceof ServerPlayer sp) {
            var session = BiohazardSessions.active(serverLevel);
            if (session != null) {
                long now = serverLevel.getGameTime();
                if (session.doors().isShortCircuit(now)) {
                    sp.displayClientMessage(Component.translatable("message.noellesroles.biohazard.door_short_circuit")
                            .withStyle(ChatFormatting.RED), true);
                    return InteractionResult.FAIL;
                }
                int fatigueSec = session.doors().remainingFatigueSeconds(lowerPos, now);
                if (fatigueSec > 0) {
                    sp.displayClientMessage(Component.translatable("message.noellesroles.biohazard.door_fatigue", fatigueSec)
                            .withStyle(ChatFormatting.GOLD), true);
                    return InteractionResult.FAIL;
                }
                doorEntity.setBlasted(false);
                doorEntity.setOpen(false);
                ScrewdriverItem.unBlastNearBy(context);
                doorEntity.setChanged();
                session.doors().markFatigue(lowerPos, now, session.doorFatigueTicks());
                if (session.hasCard(sp.getUUID(), BiohazardCardId.H_ENGINEER_PROTOCOL)) {
                    ReinforcementItem.setDoorReinforced(doorEntity, true);
                }
                serverLevel.playSound(null, lowerPos.getX() + 0.5, lowerPos.getY() + 1.0, lowerPos.getZ() + 0.5,
                        SoundEvents.ANVIL_USE, SoundSource.BLOCKS, 0.75F, 1.35F);
                serverLevel.playSound(null, lowerPos.getX() + 0.5, lowerPos.getY() + 1.0, lowerPos.getZ() + 0.5,
                        TMMSounds.BLOCK_DOOR_TOGGLE, SoundSource.BLOCKS, 0.8F, 1.4F);
                sp.displayClientMessage(Component.translatable("message.noellesroles.biohazard.door_repaired")
                        .withStyle(ChatFormatting.GREEN), true);
                if (!sp.isCreative()) {
                    context.getItemInHand().shrink(1);
                }
                return InteractionResult.SUCCESS;
            }
        }
        return InteractionResult.PASS;
    }

    @Override
    public void appendHoverText(@NotNull ItemStack stack, @NotNull TooltipContext context,
            @NotNull java.util.List<Component> tooltip, @NotNull TooltipFlag flag) {
        tooltip.add(Component.translatable("item.noellesroles.bio_wrench.desc").withStyle(ChatFormatting.GRAY));
        super.appendHoverText(stack, context, tooltip, flag);
    }
}
