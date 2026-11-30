package org.agmas.noellesroles.game.minigame.roulette;

import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import org.agmas.noellesroles.init.ModItems;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** 玩家背包是唯一物品来源；每局补给带对局标记，离局即失效。 */
public final class RouletteItems {
    public static final int CAPACITY = 8;
    /** 写入 ItemStack CUSTOM_DATA 的对局标记键；只有同局道具才能被使用。 */
    private static final String SESSION_KEY = "sre_roulette_session";
    private RouletteItems() {}
    public static ItemStack stack(RouletteItem kind) { return stack(kind, null); }
    public static ItemStack stack(RouletteItem kind, UUID session) {
        ItemStack stack = new ItemStack(ModItems.ROULETTE_TOOLS.get(kind));
        if (session != null) {
            CompoundTag tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
            tag.putUUID(SESSION_KEY, session);
            stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        }
        return stack;
    }
    public static RouletteItem kind(ItemStack stack) {
        if (stack.isEmpty()) return null;
        if (stack.getItem() instanceof RouletteToolItem tool) return tool.kind();
        if (stack.is(ModItems.MAGNIFYING_GLASS)) return RouletteItem.MAGNIFYING_GLASS;
        if (stack.is(ModItems.CHEWING)) return RouletteItem.CIGARETTE;
        if (stack.is(ModItems.CLIP)) return RouletteItem.BEER;
        if (stack.is(ModItems.STEEL_BALL)) return RouletteItem.HANDSAW;
        if (stack.is(ModItems.REVERSING_CARD)) return RouletteItem.INVERTER;
        if (stack.is(ModItems.TELEPHONE)) return RouletteItem.TELEPHONE;
        return null;
    }
    /** 道具所属对局；无标记的历史道具一律返回 null。 */
    public static UUID session(ItemStack stack) {
        if (stack.isEmpty()) return null;
        CompoundTag tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        return tag.hasUUID(SESSION_KEY) ? tag.getUUID(SESSION_KEY) : null;
    }
    /** 只有带当前对局标记的道具才能在本局使用。 */
    public static boolean usable(ItemStack stack, UUID session) {
        UUID marked = session(stack);
        return session != null && marked != null && marked.equals(session);
    }
    /** 回收指定对局发放的全部道具。 */
    public static int removeSession(Player player, UUID session) {
        if (player == null || session == null) return 0;
        return removeIf(player, stack -> session.equals(session(stack)));
    }
    /** 清除玩家身上所有带标记的旧局道具，开新局前调用。 */
    public static int removeAllTagged(Player player) {
        return removeIf(player, stack -> session(stack) != null);
    }
    /** 玩家正在别的对局中时，只保留当前对局道具，立即清掉遗留旧道具。 */
    public static int removeForeign(Player player, UUID keepSession) {
        return removeIf(player, stack -> {
            UUID marked = session(stack);
            return marked != null && !marked.equals(keepSession);
        });
    }
    private static int removeIf(Player player, java.util.function.Predicate<ItemStack> filter) {
        if (player == null || filter == null) return 0;
        int removed = 0;
        var inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (!stack.isEmpty() && filter.test(stack)) {
                removed += stack.getCount();
                inventory.setItem(i, ItemStack.EMPTY);
            }
        }
        if (removed > 0) player.getInventory().setChanged();
        return removed;
    }
    public static int count(Player player) {
        int count = 0;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack s = player.getInventory().getItem(i);
            if (kind(s) != null) count += s.getCount();
        }
        return count;
    }
    public static List<Integer> visible(Player player) {
        if (player == null) return List.of();
        List<Integer> result = new ArrayList<>(CAPACITY);
        for (int i = 0; i < player.getInventory().getContainerSize() && result.size() < CAPACITY; i++) {
            ItemStack s = player.getInventory().getItem(i);
            RouletteItem kind = kind(s);
            if (kind != null) {
                int amount = Math.min(s.getCount(), CAPACITY - result.size());
                for (int n = 0; n < amount; n++) result.add(kind.ordinal());
            }
        }
        return result;
    }
    public static int grantCount(int carried, int pending, int requested) {
        return Math.max(0, Math.min(requested, CAPACITY - carried - pending));
    }
}
