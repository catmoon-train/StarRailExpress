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

package io.wifi.starrailexpress.customitem;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREWorldBlackoutComponent;
import io.wifi.starrailexpress.customgui.CustomGuiManager;
import io.wifi.starrailexpress.customrole.CustomRoleModules;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.Set;

/** 主动使用扩展。预检无副作用；只有结算入口能打开界面、扣费。 */
final class ActiveItemUse {
    private ActiveItemUse() {
    }

    /** 固定注册表可在加载时校验；函数和自定义材料则要等到实际使用时再查。 */
    static String registrationError(CustomItemData data) {
        String error = data.activeUseError();
        if (!error.isEmpty()) return error;
        if (!data.requireBlockBelow.isEmpty()
                && !BuiltInRegistries.BLOCK.containsKey(ResourceLocation.parse(data.requireBlockBelow))) {
            return "未知脚下方块：" + data.requireBlockBelow;
        }
        if (invalidMaterial(data.costItem)) return "未知或不可消耗的材料：" + data.costItem;
        if (invalidMaterial(data.returnItem)) return "未知或不可返还的物品：" + data.returnItem;
        for (String id : List.of(data.requireEffect, data.removeEffect)) {
            if (!id.isEmpty() && CustomItemRuntime.resolveEffect(id) == null) return "未知药水效果：" + id;
        }
        for (var effects : List.of(data.useEffects, data.targetEffects)) {
            for (var entry : effects) {
                if (CustomItemRuntime.resolveEffect(entry.effectId) == null) return "未知药水效果：" + entry.effectId;
            }
        }
        return "";
    }

    private static boolean invalidMaterial(String value) {
        if (value.isEmpty() || value.startsWith(CustomItemData.NAMESPACE + ":")) return false;
        return value.equals("minecraft:air") || !BuiltInRegistries.ITEM.containsKey(ResourceLocation.parse(value));
    }

    static boolean hasTargetGate(CustomItemData data) {
        return !data.requireTargetTag.isEmpty() || !data.forbidTargetTag.isEmpty();
    }

    static boolean matchesTargetTags(CustomItemData data, Set<String> tags) {
        return (data.requireTargetTag.isEmpty() || tags.contains(data.requireTargetTag))
                && (data.forbidTargetTag.isEmpty() || !tags.contains(data.forbidTargetTag));
    }

    static boolean deny(ServerPlayer player, CustomItemData data, Component fallback) {
        player.displayClientMessage(data.denyMessage.isEmpty() ? fallback : text(player, data, data.denyMessage), true);
        return false;
    }

    static boolean denied(ServerPlayer player, CustomItemData data) {
        return deny(player, data, Component.translatable("sre.custom_item.use_denied"));
    }

    static boolean check(ServerPlayer player, ItemStack stack, CustomItemData data) {
        if (!CustomItemRuntime.ensureCanUse(player, data) || CustomItemRuntime.isOnCooldown(player, stack)) {
            return false;
        }
        var level = player.serverLevel();
        if (data.requireGameRunning && !SREGameWorldComponent.KEY.get(level).isRunning()
                || data.requireBlackout && !SREWorldBlackoutComponent.KEY.get(level).isBlackoutActive()
                || data.requireOnGround && !player.onGround()
                || data.requireInWater && !player.isInWater()
                || data.requireSneaking && !player.isShiftKeyDown()
                || data.requireEmptyOffhand && !player.getOffhandItem().isEmpty()
                || data.requireOpenSky && !level.canSeeSky(player.blockPosition().above())
                || data.requireInjured && player.getHealth() >= player.getMaxHealth()
                || !data.requireTag.isEmpty() && !player.getTags().contains(data.requireTag)
                || !data.forbidTag.isEmpty() && player.getTags().contains(data.forbidTag)
                || !data.requireDimension.isEmpty() && !data.requireDimension.equals(level.dimension().location().toString())
                || !data.requireBlockBelow.isEmpty() && !data.requireBlockBelow.equals(
                        BuiltInRegistries.BLOCK.getKey(level.getBlockState(player.blockPosition().below()).getBlock()).toString())) {
            return denied(player, data);
        }
        if (!data.requireEffect.isEmpty()) {
            var effect = CustomItemRuntime.resolveEffect(data.requireEffect);
            if (effect == null || !player.hasEffect(effect)) return denied(player, data);
        }
        int radius = data.requireNearbyPlayer;
        if (radius > 0 && level.players().stream().noneMatch(other -> other != player && other.isAlive()
                && !other.isSpectator() && player.distanceToSqr(other) <= radius * radius)) {
            return denied(player, data);
        }
        if (!available(player, data.useFunction)
                || (data.enableEntityInteract || data.kind() == CustomItemData.Kind.CHARGE && data.affectOthers)
                        && !available(player, data.targetFunction)
                || data.kind() == CustomItemData.Kind.CHARGE && data.affectOthers && !hasTargetGate(data)
                        && !available(player, data.emptyFireFunction)
                || data.returnItem.startsWith(CustomItemData.NAMESPACE + ":")
                        && CustomItemLoader.get(ResourceLocation.parse(data.returnItem).getPath()) == null
                || !canPay(player, stack, data)) {
            return denied(player, data);
        }
        return true;
    }

    private static boolean available(ServerPlayer player, String id) {
        return id.isEmpty() || SREConfig.instance().customRolePermission >= 2
                && player.serverLevel().getServer().getFunctions().get(ResourceLocation.parse(id)).isPresent();
    }

    private static boolean canPay(ServerPlayer player, ItemStack stack, CustomItemData data) {
        return player.experienceLevel >= data.costLevels && player.getFoodData().getFoodLevel() >= data.costFood
                && materials(player, stack, data, false);
    }

    /** 只遍历普通背包和副手。预检与扣除共用匹配器，绝不把道具本体当成材料。 */
    private static boolean materials(ServerPlayer player, ItemStack used, CustomItemData data, boolean consume) {
        if (data.costItem.isEmpty()) return true;
        ResourceLocation id = ResourceLocation.parse(data.costItem);
        boolean custom = CustomItemData.NAMESPACE.equals(id.getNamespace());
        if (custom && CustomItemLoader.get(id.getPath()) == null) return false;
        int remaining = data.costItemCount;
        var items = player.getInventory().items;
        for (int i = 0; i <= items.size(); i++) {
            ItemStack candidate = i < items.size() ? items.get(i) : player.getOffhandItem();
            if (candidate == used || candidate.isEmpty()) continue;
            String customId = CustomItemLoader.getCustomItemId(candidate);
            if (custom ? !id.getPath().equals(customId)
                    : !customId.isEmpty() || !id.equals(BuiltInRegistries.ITEM.getKey(candidate.getItem()))) continue;
            int taken = Math.min(candidate.getCount(), remaining);
            if (consume) candidate.shrink(taken);
            remaining -= taken;
            if (remaining == 0) return true;
        }
        return false;
    }

    /** 在冷却、重复回调、目标合法性等判定后调用一次，且必须早于指令和原版食用。 */
    static boolean begin(ServerPlayer player, ItemStack stack, CustomItemData data) {
        if (!check(player, stack, data)) return false;
        if (!data.openGui.isEmpty()) {
            try {
                if (!CustomGuiManager.open(player, data.openGui)) return denied(player, data);
            } catch (RuntimeException e) {
                SRE.LOGGER.warn("[CustomItem] Failed to open GUI {} for {}", data.openGui, data.id, e);
                return denied(player, data);
            }
            // 打开菜单可能触发旧容器的关闭回调，不能沿用回调前的背包快照。
            if (!canPay(player, stack, data)) {
                player.closeContainer();
                return denied(player, data);
            }
        }
        if (!data.costItem.isEmpty()) {
            if (!materials(player, stack, data, true)) return denied(player, data);
            player.getInventory().setChanged();
            player.containerMenu.broadcastChanges();
        }
        if (data.costLevels > 0) player.giveExperienceLevels(-data.costLevels);
        if (data.costFood > 0) {
            var food = player.getFoodData();
            food.setFoodLevel(food.getFoodLevel() - data.costFood);
            food.setSaturation(Math.min(food.getSaturationLevel(), food.getFoodLevel()));
        }
        return true;
    }

    static void finish(ServerPlayer player, CustomItemData data) {
        if (data.extinguish) player.clearFire();
        if (data.refillAir) player.setAirSupply(player.getMaxAirSupply());
        if (data.resetFallDistance) player.resetFallDistance();
        if (data.healHealth > 0) player.heal(data.healHealth);
        if (!data.removeTag.isEmpty()) player.removeTag(data.removeTag);
        if (!data.addTag.isEmpty()) player.addTag(data.addTag);
        if (!data.removeEffect.isEmpty()) {
            var effect = CustomItemRuntime.resolveEffect(data.removeEffect);
            if (effect != null) player.removeEffect(effect);
        }
        CustomItemRuntime.applyEffects(player, data.useEffects);
        function(player, data.useFunction);
        if (!data.useMessage.isEmpty()) player.displayClientMessage(text(player, data, data.useMessage), true);
        if (!data.useTitle.isEmpty()) player.connection.send(new ClientboundSetTitleTextPacket(text(player, data, data.useTitle)));
        if (!data.returnItem.isEmpty()) giveReturnItem(player, data);
        CustomRoleModules.onItemUse(player, data.id);
    }

    private static void giveReturnItem(ServerPlayer player, CustomItemData data) {
        ResourceLocation id = ResourceLocation.parse(data.returnItem);
        ItemStack stack;
        if (CustomItemData.NAMESPACE.equals(id.getNamespace())) {
            var item = CustomItemLoader.get(id.getPath());
            if (item == null) return;
            stack = CustomItemLoader.buildStack(item, data.returnItemCount);
        } else {
            stack = new ItemStack(BuiltInRegistries.ITEM.get(id), data.returnItemCount);
        }
        // 原版背包放不下时会掉落剩余栈，先分栈以免掉落超出堆叠上限的物品。
        while (!stack.isEmpty()) {
            player.getInventory().placeItemBackInInventory(stack.split(stack.getMaxStackSize()));
        }
    }

    static void target(ServerPlayer target, CustomItemData data) {
        if (target.isSpectator() || !target.isAlive()) return;
        if (!data.removeTargetTag.isEmpty()) target.removeTag(data.removeTargetTag);
        if (!data.addTargetTag.isEmpty()) target.addTag(data.addTargetTag);
        CustomItemRuntime.applyEffects(target, data.targetEffects);
        function(target, data.targetFunction);
    }

    static void function(ServerPlayer player, String id) {
        if (!id.isEmpty()) CustomItemLoader.executeCommand("function " + ResourceLocation.parse(id), player);
    }

    private static Component text(ServerPlayer player, CustomItemData data, String template) {
        return Component.literal(template.replace("<player>", player.getGameProfile().getName())
                .replace("<item>", data.displayName.isBlank() ? data.id : data.displayName));
    }
}
