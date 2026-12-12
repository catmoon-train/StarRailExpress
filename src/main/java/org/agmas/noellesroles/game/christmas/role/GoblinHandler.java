package org.agmas.noellesroles.game.christmas.role;

import io.wifi.starrailexpress.api.data.RoleData;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.game.christmas.ChristmasItems;
import org.agmas.noellesroles.game.christmas.ChristmasRuntime;

import java.util.ArrayList;
import java.util.List;

public final class GoblinHandler {
    private static boolean registered;
    private static final int STEAL_COOLDOWN = 400;
    private GoblinHandler() {}

    public static void register() {
        if (registered) return;
        registered = true;
        GoblinRole.register();
        io.wifi.starrailexpress.event.ItemGameplayEvents.BEFORE_KNIFE_COOLDOWN.register((player, target) -> {
            if (!ChristmasRoleRules.allowed(player, GoblinRole.ID)) return;
            GoblinData d = data(player);
            if (d != null) d.extendKnifeCooldown = true;
        });
        UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            if (hand != InteractionHand.MAIN_HAND || !(entity instanceof Player) || !player.isShiftKeyDown()
                    || !player.getMainHandItem().isEmpty() || !ChristmasRuntime.isEnabled(level)
                    || !ChristmasRoleRules.isRole(player, GoblinRole.ID)) return InteractionResult.PASS;
            if (level.isClientSide) return InteractionResult.SUCCESS;
            return player instanceof ServerPlayer goblin && entity instanceof ServerPlayer target && steal(goblin, target)
                    ? InteractionResult.CONSUME : InteractionResult.FAIL;
        });
    }

    private static GoblinData data(ServerPlayer player) {
        if (!ChristmasRoleRules.allowed(player, GoblinRole.ID)) return null;
        GoblinData data = RoleData.getNullable(GoblinData.class, player);
        if (data != null && data.session != ChristmasRuntime.session(player.serverLevel())) {
            data.session = ChristmasRuntime.session(player.serverLevel());
            data.cooldown = data.swapCooldown = data.bombCooldown = data.boughtBombs = 0;
            data.swapping = null;
        }
        return data;
    }

    public static void tick(ServerLevel level) {
        for (ServerPlayer player : level.players()) {
            GoblinData data = data(player);
            if (data == null) continue;
            if (data.extendKnifeCooldown) {
                data.extendKnifeCooldown = false;
                var knife = io.wifi.starrailexpress.index.TMMItems.KNIFE;
                int base = io.wifi.starrailexpress.game.GameConstants.ITEM_COOLDOWNS.getOrDefault(knife, 600);
                if (player.getCooldowns().isOnCooldown(knife)) player.getCooldowns().addCooldown(knife, (int)Math.ceil(base * 1.2));
            }
            if (data.cooldown > 0) data.cooldown--;
            if (data.swapCooldown > 0) data.swapCooldown--;
            if (data.bombCooldown > 0) data.bombCooldown--;
            if (data.swapping != null) {
                if (!data.session.gifts.isTrue(data.swapping) || player.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(data.swapping)) > 36) data.swapping = null;
                else if (--data.swapTicks <= 0) {
                    if (data.session.gifts.swap(player, data.swapping)) {
                        data.swapCooldown = data.session.tier.goblinSwapCooldownTicks;
                        io.wifi.starrailexpress.cca.SREPlayerShopComponent.KEY.get(player).addToBalance(20);
                    }
                    data.swapping = null;
                }
            }
        }
    }

    /** 礼盒管理器在开启之前调用；只有成功替换才消耗道具。 */
    public static boolean swap(ServerPlayer goblin, BlockPos pos) {
        GoblinData data = data(goblin);
        if (data == null || data.swapCooldown > 0 || data.swapping != null || !data.session.gifts.isTrue(pos)) return false;
        data.swapping = pos;
        data.swapTicks = 16;
        return true;
    }

    public static boolean steal(ServerPlayer goblin, ServerPlayer target) {
        GoblinData data = data(goblin);
        if (data == null || data.cooldown > 0 || !goblin.getMainHandItem().isEmpty() || !goblin.isShiftKeyDown()
                || !ChristmasRoleRules.reachable(goblin, target) || goblin.distanceToSqr(target) > 6.25 || io.wifi.starrailexpress.api.RoleTeam.isKiller(io.wifi.starrailexpress.cca.SREGameWorldComponent.KEY.get(target.level()).getRole(target))) return false;
        List<ItemStack> choices = new ArrayList<>();
        for (ItemStack stack : target.getInventory().items) {
            if (StealRules.eligible(ChristmasItems.isEventItem(stack.getItem()), false,
                    stack.is(ChristmasItems.COAL_BOMB_GIFT_BOX) || stack.is(ChristmasItems.PRANK_GIFT_BOX), stack.getCount())) choices.add(stack);
        }
        if (!StealRules.canTransfer(!choices.isEmpty(), goblin.getInventory().getFreeSlot() >= 0, data.cooldown)) return false;
        ItemStack source = choices.get(goblin.getRandom().nextInt(choices.size()));
        ItemStack moved = source.is(ChristmasItems.WISH_GIFT_BOX) || source.is(ChristmasItems.SURPRISE_GIFT_BOX) || source.is(ChristmasItems.PUBLIC_GIFT_BOX) ? new ItemStack(ChristmasItems.PRANK_GIFT_BOX) : source.copyWithCount(1);
        if (!goblin.getInventory().add(moved) || !moved.isEmpty()) return false;
        SantaHandler.giftStolen(target, source);
        source.shrink(1);
        target.getInventory().setChanged();
        goblin.getInventory().setChanged();
        target.inventoryMenu.broadcastChanges();
        goblin.inventoryMenu.broadcastChanges();
        data.cooldown = data.session.tier.goblinStealCooldownTicks;
        data.sync();
        return true;
    }
    public static boolean buyBomb(ServerPlayer player) {
        GoblinData d = data(player);
        if (d == null || d.bombCooldown > 0 || d.boughtBombs >= d.session.tier.goblinCoalBombMaxPerRound || player.getInventory().getFreeSlot() < 0) return false;
        ItemStack stack = new ItemStack(ChristmasItems.COAL_BOMB_GIFT_BOX);
        net.minecraft.nbt.CompoundTag tag = new net.minecraft.nbt.CompoundTag();
        tag.putUUID("GoblinUuid", player.getUUID());
        stack.set(net.minecraft.core.component.DataComponents.CUSTOM_DATA, net.minecraft.world.item.component.CustomData.of(tag));
        if (!player.getInventory().add(stack)) return false;
        d.boughtBombs++; d.bombCooldown = d.session.tier.goblinCoalBombCooldownTicks;
        return true;
    }
}
