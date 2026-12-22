package org.agmas.noellesroles.game.modes.biohazard;

import io.wifi.starrailexpress.api.SREGameModes;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.content.block.SmallDoorBlock;
import io.wifi.starrailexpress.content.block_entity.SmallDoorBlockEntity;
import io.wifi.starrailexpress.event.AllowShootRevolverDrop;
import io.wifi.starrailexpress.event.GameplayExtensionEvents;
import io.wifi.starrailexpress.event.ItemGameplayEvents;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.index.TMMSounds;
import io.wifi.starrailexpress.util.TrueFalseResult;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import org.agmas.noellesroles.content.entity.LockEntityManager;
import org.agmas.noellesroles.content.item.ReinforcementItem;
import org.agmas.noellesroles.game.modes.biohazard.combat.BiohazardCombatService;
import org.agmas.noellesroles.game.modes.biohazard.content.BioGunItem;
import org.agmas.noellesroles.game.modes.biohazard.content.BiohazardItems;
import org.agmas.noellesroles.game.modes.biohazard.network.BiohazardPayloads;
import org.agmas.noellesroles.game.modes.biohazard.roguelike.BiohazardCardId;
import org.agmas.noellesroles.game.modes.biohazard.role.BiohazardRoles;
import org.agmas.noellesroles.game.modes.biohazard.session.BiohazardSession;
import org.agmas.noellesroles.game.modes.biohazard.session.BiohazardSessions;

public final class BiohazardBootstrap {
    private static boolean initialized = false;

    private BiohazardBootstrap() {}

    public static void initialize() {
        if (initialized) {
            return;
        }
        initialized = true;

        BiohazardItems.register();
        BiohazardRoles.register();
        BiohazardPayloads.register();
        SREGameModes.registerGameMode(new BiohazardGameMode());
        BiohazardCommand.register();

        registerEvents();
    }

    private static boolean allowGunTransfer(Player player, net.minecraft.world.item.ItemStack stack) {
        return !(stack.getItem() instanceof BioGunItem gun) || !(player instanceof ServerPlayer sp)
                || BiohazardSessions.active(sp.serverLevel()) == null || !gun.alreadyOwned(sp);
    }

    private static void registerEvents() {
        ItemGameplayEvents.ALLOW_WORLD_PICKUP.register(BiohazardBootstrap::allowGunTransfer);
        io.wifi.starrailexpress.event.ItemTransferEvents.ALLOW_HOTBAR_INSERT.register(BiohazardBootstrap::allowGunTransfer);

        GameplayExtensionEvents.ALLOW_DEFAULT_INTRO.register(player -> {
            if (player.level() instanceof ServerLevel sl) {
                return BiohazardSessions.active(sl) == null;
            }
            return !(SREGameWorldComponent.KEY.get(player.level()).getGameMode() instanceof BiohazardGameMode);
        });

        AllowShootRevolverDrop.EVENT.register((player, target) -> {
            if (player.level() instanceof ServerLevel sl && BiohazardSessions.active(sl) != null) {
                return TrueFalseResult.FALSE;
            }
            return TrueFalseResult.PASS;
        });

        GameplayExtensionEvents.ALLOW_BASE_KILL_COINS.register((victim, killer, reason) ->
                !(victim.level() instanceof ServerLevel sl && BiohazardSessions.active(sl) != null));
        GameplayExtensionEvents.ALLOW_EXTRA_KILL_COINS.register((victim, killer, reason) ->
                !(victim.level() instanceof ServerLevel sl && BiohazardSessions.active(sl) != null));

        GameplayExtensionEvents.ALLOW_KILL_ENTRY.register((victim, body, killer, reason, forced) -> {
            if (forced || !(victim.level() instanceof ServerLevel sl)) {
                return true;
            }
            BiohazardSession session = BiohazardSessions.active(sl);
            if (session == null) {
                return true;
            }
            if (killer instanceof ServerPlayer sp && victim instanceof ServerPlayer vp
                    && GameConstants.DeathReasons.BAT.equals(reason)) {
                BiohazardCombatService.handleBatHit(sp, vp);
                return false;
            }
            // 生化局内所有常规伤害均须走虚拟血量与护盾管线，拦截未经授权的直接秒杀
            return false;
        });

        ItemGameplayEvents.ALLOW_KNIFE_ATTACK.register((player, targetId) -> {
            BiohazardSession session = BiohazardSessions.active(player.serverLevel());
            if (session == null) {
                return true;
            }
            BiohazardCombatService.handleMeleeStab(player, targetId);
            return false;
        });

        ItemGameplayEvents.ALLOW_GUN_FIRE.register((player, targetId) -> {
            BiohazardSession session = BiohazardSessions.active(player.serverLevel());
            if (session == null) {
                return true;
            }
            var held = player.getMainHandItem();
            if (held.getItem() instanceof org.agmas.noellesroles.game.modes.biohazard.content.BioGunItem) {
                return false;
            }
            return true;
        });

        GameplayExtensionEvents.MINIGAME_COMPLETED.register((player, pos, reward, id) -> {
            BiohazardSession session = BiohazardSessions.active(player.serverLevel());
            if (session != null) {
                session.onMinigameCompleted(player);
            }
        });

        GameplayExtensionEvents.CROWBAR_USE.register(context -> {
            Player player = context.getPlayer();
            if (player == null || !(context.getLevel() instanceof ServerLevel sl)) {
                return null;
            }
            BiohazardSession session = BiohazardSessions.active(sl);
            if (session == null) {
                return null;
            }
            if (session.isTransforming(player.getUUID())) return InteractionResult.FAIL;
            BlockPos pos = context.getClickedPos();
            BlockState state = sl.getBlockState(pos);
            BlockPos lowerPos = pos;
            if (state.getBlock() instanceof SmallDoorBlock) {
                lowerPos = state.getValue(SmallDoorBlock.HALF) == DoubleBlockHalf.LOWER ? pos : pos.below();
            }
            if (!(sl.getBlockEntity(lowerPos) instanceof SmallDoorBlockEntity door) || door.isBlasted()) {
                return null;
            }
            if (!session.factionOf(player.getUUID()).isInfected()) {
                return null;
            }
            boolean breaker = session.hasCard(player.getUUID(), BiohazardCardId.Z_BREAKER_BEAST);
            if (ReinforcementItem.isDoorReinforced(door)) {
                if (breaker) {
                    ReinforcementItem.consumeReinforcement(door);
                } else {
                    ReinforcementItem.consumeReinforcement(door);
                    player.getCooldowns().addCooldown(TMMItems.CROWBAR, session.crowbarCooldownTicks());
                    sl.playSound(null, lowerPos, SoundEvents.SHIELD_BREAK, SoundSource.BLOCKS, 1.0F, 0.9F);
                    player.displayClientMessage(Component.translatable("message.noellesroles.biohazard.door_reinforcement_broken")
                            .withStyle(ChatFormatting.GOLD), true);
                    return InteractionResult.SUCCESS;
                }
            }
            if (state.getBlock() instanceof SmallDoorBlock sb) {
                LockEntityManager.getInstance().breakPlayerLock(sl, door);
                BlockState lowerState = sl.getBlockState(lowerPos);
                if (!sb.isOpen(lowerState)) {
                    sb.open(lowerState, sl, door, lowerPos);
                }
            }
            door.blast();
            if (session.hasCard(player.getUUID(), BiohazardCardId.Z_SCAVENGE)) {
                io.wifi.starrailexpress.cca.SREPlayerShopComponent.KEY.get(player).addToBalance(18);
            }
            if (player instanceof ServerPlayer sp && session.hasCard(sp.getUUID(), BiohazardCardId.Z_BREACH_FEAST)) {
                session.healInfectedHp(sp, 30);
            }
            door.setChanged();
            session.doors().markFatigue(lowerPos, sl.getGameTime(), session.doorFatigueTicks());
            player.swing(InteractionHand.MAIN_HAND, true);
            player.getCooldowns().addCooldown(TMMItems.CROWBAR, session.crowbarCooldownTicks());
            sl.playSound(null, pos, TMMSounds.ITEM_CROWBAR_PRY, SoundSource.BLOCKS, 2.0F, 1.0F);
            if (breaker) {
                for (ServerPlayer human : sl.players()) {
                    if (session.factionOf(human.getUUID()).isHumanAligned()
                            && human.position().distanceToSqr(lowerPos.getCenter()) <= 3.0D * 3.0D) {
                        var dir = human.position().subtract(lowerPos.getCenter());
                        if (dir.lengthSqr() > 1e-4) {
                            var n = dir.normalize();
                            org.agmas.noellesroles.content.item.SpecialWeaponHitFeedback.knockback(human, 0.75D, -n.x, -n.z);
                        }
                    }
                }
            }
            return InteractionResult.SUCCESS;
        });

        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            ServerPlayer player = handler.player;
            ServerLevel level = player.serverLevel();
            BiohazardSession session = BiohazardSessions.active(level);
            if (session != null) {
                session.onDisconnect(level, SREGameWorldComponent.KEY.get(level), player);
            }
        });
    }
}
