/*
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package org.agmas.noellesroles.role_data.killer;

import io.wifi.starrailexpress.api.data.RoleDataContext;
import io.wifi.starrailexpress.api.RoleTeam;
import io.wifi.starrailexpress.api.impl.SimpleRoleData;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.core.component.DataComponents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import org.agmas.noellesroles.content.entity.SilenceTotemEntity;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role.ModRoles;
import org.jetbrains.annotations.NotNull;
import java.util.UUID;

public class SpellbreakerRoleData extends SimpleRoleData {


    public static final int ABILITY_COOLDOWN = 130 * 20;
    public static final int ABILITY_DURATION = 30 * 20;
    public static final double ABILITY_RADIUS = 50.0D;
    public static final int POTION_DURATION = 15 * 20;
    public static final int HIT_SKILL_BAN_DURATION = 20 * 20;


    private UUID activeTotemUuid = null;
    private static final String ISSUED_TOTEM = "sre_spellbreaker_totem";
    private UUID issuedTotem;

    public SpellbreakerRoleData(RoleDataContext context) {
        super(context);
    }


    public static void registerEvents() {
        UseItemCallback.EVENT.register((player, world, hand) -> {
            ItemStack stack = player.getItemInHand(hand);
            return blocksRoleItem(player, stack) ? InteractionResultHolder.fail(stack) : InteractionResultHolder.pass(stack);
        });
        UseBlockCallback.EVENT.register((player, world, hand, hit) ->
                blocksRoleItem(player, player.getItemInHand(hand)) ? InteractionResult.FAIL : InteractionResult.PASS);
        UseEntityCallback.EVENT.register((player, world, hand, entity, hit) ->
                blocksRoleItem(player, player.getItemInHand(hand)) ? InteractionResult.FAIL : InteractionResult.PASS);
        AttackEntityCallback.EVENT.register((player, world, hand, entity, hit) ->
                blocksRoleItem(player, player.getItemInHand(hand)) ? InteractionResult.FAIL : InteractionResult.PASS);
    }


    private boolean canCast() {
        var gameWorld = SREGameWorldComponent.KEY.get(player.level());
        return gameWorld.isRunning() && gameWorld.isRole(player, ModRoles.SPELLBREAKER)
                && GameUtils.isPlayerAliveAndSurvival(player);
    }

    public boolean useAbility() {
        if (!(player instanceof ServerPlayer serverPlayer) || !(player.level() instanceof ServerLevel serverLevel)
                || !canCast()) {
            return false;
        }

        int affected = 0;
        AABB area = player.getBoundingBox().inflate(ABILITY_RADIUS);
        for (ServerPlayer target : serverLevel.getEntitiesOfClass(ServerPlayer.class, area,
                p -> p != serverPlayer && GameUtils.isPlayerAliveAndSurvival(p))) {
            if (target.distanceToSqr(player) > ABILITY_RADIUS * ABILITY_RADIUS
                    || RoleTeam.ofPlayer(target) == RoleTeam.KILLER) {
                continue;
            }

            target.addEffect(new MobEffectInstance(ModEffects.SKILL_BANED, ABILITY_DURATION, 0, false, false, true));
            target.addEffect(new MobEffectInstance(ModEffects.INVENTORY_BANED, ABILITY_DURATION, 0, false, false, true));
            target.addEffect(new MobEffectInstance(ModEffects.ROLE_ITEM_BANED, ABILITY_DURATION, 0, false, false, false));
            if (blocksRoleItem(target, target.getUseItem())) {
                target.stopUsingItem();
            }
            target.addEffect(new MobEffectInstance(ModEffects.DREAMCORE_FILTER, ABILITY_DURATION, 0, false, false, false));
            target.displayClientMessage(
                    Component.translatable("message.noellesroles.spellbreaker.area_silenced")
                            .withStyle(ChatFormatting.LIGHT_PURPLE),
                    true);
            affected++;
        }
        serverLevel.playSound(null, player.blockPosition(), SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.PLAYERS,
                1.0F, 0.7F);
        serverPlayer.displayClientMessage(
                Component.translatable("message.noellesroles.spellbreaker.ability_used", affected)
                        .withStyle(ChatFormatting.DARK_PURPLE),
                true);
        return true;
    }

    public static boolean blocksRoleItem(Player player, ItemStack stack) {
        return player.hasEffect(ModEffects.ROLE_ITEM_BANED) && ModItems.isRoleItem(stack)
                && RoleTeam.ofPlayer(player) != RoleTeam.KILLER;
    }

    public boolean giveTotem() {
        if (!(player instanceof ServerPlayer serverPlayer) || !canCast()) return false;
        if (hasActiveTotem() || serverPlayer.getInventory().contains(this::isUsableTotem)
                || isUsableTotem(serverPlayer.containerMenu.getCarried())) {
            player.displayClientMessage(Component.translatable("message.noellesroles.spellbreaker.totem_exists"), true);
            return false;
        }

        UUID token = UUID.randomUUID();
        ItemStack totem = ModItems.SILENCE_TOTEM.getDefaultInstance();
        CustomData.update(DataComponents.CUSTOM_DATA, totem, tag -> tag.putUUID(ISSUED_TOTEM, token));
        if (!serverPlayer.getInventory().add(totem)) {
            player.displayClientMessage(Component.translatable("message.noellesroles.spellbreaker.totem_full"), true);
            return false;
        }
        issuedTotem = token;
        player.displayClientMessage(Component.translatable("message.noellesroles.spellbreaker.totem_received"), true);
        return true;
    }

    private boolean isUsableTotem(ItemStack stack) {
        return stack.is(ModItems.SILENCE_TOTEM) && canThrowTotem(stack, this);
    }

    private boolean hasActiveTotem() {
        return activeTotemUuid != null;
    }

    public static boolean canThrowTotem(ItemStack stack, SpellbreakerRoleData data) {
        var tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        if (tag.hasUUID(ISSUED_TOTEM)) {
            return data != null && !data.hasActiveTotem() && tag.getUUID(ISSUED_TOTEM).equals(data.issuedTotem);
        }
        return data == null || !data.hasActiveTotem();
    }

    public void onTotemThrown(SilenceTotemEntity totem, ItemStack stack) {
        if (stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).contains(ISSUED_TOTEM)) {
            issuedTotem = null;
        }
        setActiveTotem(totem);
    }



    public static boolean consumePendingSkillFail(ServerPlayer serverPlayer) {
        if(!serverPlayer.hasEffect(ModEffects.NEXT_SKILL_BANED))return false;

        serverPlayer.removeEffect(ModEffects.NEXT_SKILL_BANED);
        serverPlayer.addEffect(new MobEffectInstance(ModEffects.SKILL_BANED, HIT_SKILL_BAN_DURATION, 0, false, false, true));
        serverPlayer.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, HIT_SKILL_BAN_DURATION, 0, false, false, true));
        serverPlayer.displayClientMessage(
                Component.translatable("message.noellesroles.spellbreaker.skill_failed",HIT_SKILL_BAN_DURATION/20)
                        .withStyle(ChatFormatting.RED),
                true);
        serverPlayer.playNotifySound(SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 1.0F, 0.7F);

        return true;
    }

    public void setActiveTotem(SilenceTotemEntity totem) {
        this.activeTotemUuid = totem.getUUID();
        sync();
    }

    public boolean isActiveTotem(UUID uuid) {
        return uuid != null && uuid.equals(activeTotemUuid);
    }

    public void clearActiveTotem(UUID uuid) {
        if (isActiveTotem(uuid)) {
            activeTotemUuid = null;
            sync();
        }
    }

    public void discardActiveTotem(ServerLevel level) {
        if (activeTotemUuid == null) {
            return;
        }
        Entity entity = level.getEntity(activeTotemUuid);
        if (entity != null) {
            entity.discard();
        }
        activeTotemUuid = null;
        sync();
    }

    public static boolean isNonKiller(Player target, SREGameWorldComponent gameWorld) {
        return gameWorld.getRole(target) != null && !gameWorld.canUseKillerFeatures(target);
    }

    @Override
    public void init() {
        issuedTotem = null;
        activeTotemUuid = null;
        sync();
    }

    @Override
    public void clear() {
        if (player.level() instanceof ServerLevel level) discardActiveTotem(level);
        init();
    }

    @Override
    public void serverTick() {

    }

    @Override
    public void clientTick() {

    }

    @Override
    public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {

        if (issuedTotem != null) tag.putUUID("IssuedTotem", issuedTotem);
        if (activeTotemUuid != null) {
            tag.putUUID("ActiveTotemUuid", activeTotemUuid);
        }
    }

    @Override
    public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {

        issuedTotem = tag.hasUUID("IssuedTotem") ? tag.getUUID("IssuedTotem") : null;
        activeTotemUuid = tag.hasUUID("ActiveTotemUuid") ? tag.getUUID("ActiveTotemUuid") : null;
    }


}
