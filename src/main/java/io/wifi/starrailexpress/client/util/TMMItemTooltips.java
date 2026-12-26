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

package io.wifi.starrailexpress.client.util;

import dev.doctor4t.ratatouille.util.TextUtils;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.game.KillerKnifeDurability;
import io.wifi.starrailexpress.index.DevItems;
import io.wifi.starrailexpress.index.SREBlocks;
import io.wifi.starrailexpress.index.TMMItems;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemCooldowns;
import net.minecraft.world.item.ItemStack;

import io.wifi.starrailexpress.index.TMMDescItems;
import org.agmas.noellesroles.client.intro.IntroMarkup;
import org.agmas.noellesroles.init.FunnyItems;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role_data.killer.ScattererRoleData;
import org.agmas.noellesroles.utils.RoleUtils;
import org.agmas.noellesroles.wheelchair.ChairModuleItem;
import org.agmas.noellesroles.wheelchair.ModularChairItem;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

public class TMMItemTooltips {
    public static final int COOLDOWN_COLOR = 0xC90000;
    public static final int LETTER_COLOR = 0xC5AE8B;
    public static final int REGULAR_TOOLTIP_COLOR = 0x808080;

    public static void addTooltips() {
        ItemTooltipCallback.EVENT.register((itemStack, tooltipContext, tooltipType, tooltipList) -> {
            addCooldownText(TMMItems.KNIFE, tooltipList, itemStack);
            addCooldownText(TMMItems.REVOLVER, tooltipList, itemStack);
            addCooldownText(TMMItems.DERRINGER, tooltipList, itemStack);
            addCooldownText(TMMItems.GRENADE, tooltipList, itemStack);
            addCooldownText(TMMItems.LOCKPICK, tooltipList, itemStack);
            addCooldownText(TMMItems.CROWBAR, tooltipList, itemStack);
            addCooldownText(TMMItems.BODY_BAG, tooltipList, itemStack);
            addCooldownText(TMMItems.PSYCHO_MODE, tooltipList, itemStack);
            addCooldownText(TMMItems.BLACKOUT, tooltipList, itemStack);
            addCooldownText(TMMItems.PHASE_PEARL, tooltipList, itemStack);

            addTooltipForItem(TMMItems.KNIFE, itemStack, tooltipList);
            addKnifeDurabilityHint(itemStack, tooltipList);
            addTooltipForItem(TMMItems.REVOLVER, itemStack, tooltipList);
            addTooltipForItem(TMMItems.DERRINGER, itemStack, tooltipList);
            addTooltipForItem(ModItems.DESPERADO_KNIFE, itemStack, tooltipList);
            addTooltipForItem(ModItems.DESPERADO_GUN, itemStack, tooltipList);
            addTooltipForItem(TMMItems.GRENADE, itemStack, tooltipList);
            addTooltipForItem(TMMItems.PSYCHO_MODE, itemStack, tooltipList);
            addTooltipForItem(TMMItems.POISON_VIAL, itemStack, tooltipList);
            addTooltipForItem(TMMItems.SCORPION, itemStack, tooltipList);
            addTooltipForItem(TMMItems.FIRECRACKER, itemStack, tooltipList);
            addTooltipForItem(TMMItems.LOCKPICK, itemStack, tooltipList);
            addTooltipForItem(TMMItems.CROWBAR, itemStack, tooltipList);
            addTooltipForItem(TMMItems.BODY_BAG, itemStack, tooltipList);
            addTooltipForItem(TMMItems.BLACKOUT, itemStack, tooltipList);
            addTooltipForItem(TMMItems.DISGUISE_1, itemStack, tooltipList);
            addTooltipForItem(TMMItems.DISGUISE_2, itemStack, tooltipList);
            addTooltipForItem(TMMItems.DISGUISE_3, itemStack, tooltipList);
            addTooltipForItem(TMMItems.NOTE, itemStack, tooltipList);
            addTooltipForItem(TMMItems.MONITOR_BROKEN, itemStack, tooltipList);
            addTooltipForItem(TMMItems.SNIPER_RIFLE, itemStack, tooltipList);
            addTooltipForItem(TMMItems.MAGNUM_BULLET, itemStack, tooltipList);
            addTooltipForItem(TMMItems.SCOPE, itemStack, tooltipList);

            addTooltipForItem(SREBlocks.TRAIN_LIGHT.asItem(), itemStack, tooltipList);
            addTooltipForItem(SREBlocks.REMOTE_REDSTONE.asItem(), itemStack, tooltipList);
            addTooltipForItem(DevItems.BINDING_TOOL, itemStack, tooltipList);
            addTooltipForItem(ModItems.WREATH, itemStack, tooltipList);
            addTooltipForItem(ModItems.CALMING_TEA, itemStack, tooltipList);
            addTooltipForItem(ModItems.CHOCOLATE, itemStack, tooltipList);
            addTooltipForItem(ModItems.TALISMAN, itemStack, tooltipList);
            addTooltipForItem(ModItems.ENERGIZING_COFFEE, itemStack, tooltipList);
            addTooltipForItem(ModItems.MINT_CANDIES, itemStack, tooltipList);
            addTooltipForItem(ModItems.DOGSKIN_PLASTER, itemStack, tooltipList);
            addTooltipForItem(ModItems.REIMU_GOHEI, itemStack, tooltipList);
            addTooltipForItem(ModItems.MINI_BAGUALU, itemStack, tooltipList);
            addTooltipForItem(FunnyItems.SUIKA_GOURD, itemStack, tooltipList);
            addTooltipForItem(FunnyItems.SUIKA_PILL, itemStack, tooltipList);
            addTooltipForItem(FunnyItems.DOREMY_GHOST, itemStack, tooltipList);
            addTooltipForItem(FunnyItems.ICE_RED_TEA, itemStack, tooltipList);
            addTooltipForItem(FunnyItems.COOKED_HAIMAN, itemStack, tooltipList);
            addTooltipForItem(ModItems.TOMATO, itemStack, tooltipList);
            addTooltipForItem(ModItems.CATALYST, itemStack, tooltipList);

            addShopRoleTooltip(itemStack, tooltipList);
        });
    }

    /** 为漏接悬停介绍的物品补全 .tooltip / .desc 文本，并为补形针追加当前对局限额与冷却。 */
    public static void appendFallbackTooltip(@NotNull ItemStack itemStack, List<Component> tooltipList) {
        if (itemStack.isEmpty() || tooltipList.isEmpty()) return;
        Item item = itemStack.getItem();
        // 部分物品直接追加翻译组件，未经过介绍页的标记解析。
        for (int i = 1; i < tooltipList.size(); i++) {
            Component line = tooltipList.get(i);
            if (line.getContents() instanceof TranslatableContents translation
                    && translation.getKey().startsWith("item.")
                    && (translation.getKey().endsWith(".desc") || translation.getKey().endsWith(".tooltip"))) {
                tooltipList.set(i, IntroMarkup.readable(line, item));
            }
        }
        int insertAt = findFooterInsertIndex(tooltipList);

        if (itemStack.is(ModItems.SCATTER_CORE) && Minecraft.getInstance().player != null) {
            ScattererRoleData data = ScattererRoleData.get(Minecraft.getInstance().player);
            if (data != null) {
                int limit = ScattererRoleData.coreLimit(ScattererRoleData.matchSize(Minecraft.getInstance().player));
                int cd = (data.clientCoreCooldownTicks() + 19) / 20;
                Component status = cd > 0
                        ? Component.translatable("item.noellesroles.scatter_core.status_cd",
                                data.corePurchasedCount, limit, cd).withStyle(ChatFormatting.AQUA)
                        : Component.translatable("item.noellesroles.scatter_core.status",
                                data.corePurchasedCount, limit).withStyle(ChatFormatting.AQUA);
                tooltipList.add(insertAt, status);
                insertAt++;
            }
        }

        if (!TMMDescItems.introItems.contains(item)) return;
        Language lang = Language.getInstance();
        String tooltipKey = item.getDescriptionId() + ".tooltip";
        if (lang.has(tooltipKey)) {
            String raw = lang.getOrDefault(tooltipKey);
            if (!raw.contains("%")) {
                List<Component> lines = TextUtils.getTooltipForItem(item,
                        Style.EMPTY.withItalic(false).withColor(REGULAR_TOOLTIP_COLOR)).stream()
                        .map(line -> IntroMarkup.readable(line, item)).toList();
                if (!lines.isEmpty() && !containsTooltipText(tooltipList, lines.getFirst().getString())) {
                    tooltipList.addAll(insertAt, lines);
                }
            }
            return;
        }

        String descKey = item.getDescriptionId() + ".desc";
        if (lang.has(descKey) && (item instanceof ChairModuleItem || item instanceof ModularChairItem
                || item == ModItems.WHEELCHAIR_WARRANTY
                || !hasCustomDescriptionLine(tooltipList))) {
            Minecraft mc = Minecraft.getInstance();
            String raw = lang.getOrDefault(descKey);
            if (!raw.isBlank() && mc.font != null) {
                List<Component> extra = new ArrayList<>();
                Component readable = IntroMarkup.readable(Component.literal(raw), item);
                Style base = Style.EMPTY.withItalic(false).withColor(REGULAR_TOOLTIP_COLOR);
                for (var line : mc.font.getSplitter().splitLines(readable, 190, base)) {
                    var wrapped = Component.empty().setStyle(base);
                    line.visit((style, part) -> {
                        wrapped.append(Component.literal(part).setStyle(style));
                        return java.util.Optional.empty();
                    }, base);
                    if (!wrapped.getString().isBlank()) extra.add(wrapped);
                }
                if (!extra.isEmpty()) tooltipList.addAll(insertAt, extra);
            }
        }
    }

    private static int findFooterInsertIndex(List<Component> tooltipList) {
        for (int i = 1; i < tooltipList.size(); i++) {
            if (tooltipList.get(i).getContents() instanceof TranslatableContents tc) {
                String k = tc.getKey();
                if (k.startsWith("tooltip.starrailexpress.item.") || k.startsWith("item.modifiers.")) {
                    return i;
                }
            }
        }
        return tooltipList.size();
    }

    private static boolean containsTooltipText(List<Component> tooltipList, String needle) {
        String trimmed = needle == null ? "" : needle.trim();
        if (trimmed.isEmpty()) return false;
        for (int i = 1; i < tooltipList.size(); i++) {
            if (tooltipList.get(i).getString().trim().equals(trimmed)) return true;
        }
        return false;
    }

    private static boolean hasCustomDescriptionLine(List<Component> tooltipList) {
        for (int i = 1; i < tooltipList.size(); i++) {
            Component line = tooltipList.get(i);
            if (line.getString().isBlank()) continue;
            if (line.getContents() instanceof TranslatableContents tc) {
                String k = tc.getKey();
                if (k.equals("starrailexpress.tip.can_thrown")
                        || k.equals("tip.cooldown")
                        || k.equals("item.starrailexpress.limited_inventory.cooldown")
                        || k.startsWith("tooltip.starrailexpress.item.")
                        || k.startsWith("item.modifiers.")
                        || k.equals("item.durability")
                        || k.startsWith("attribute.")
                        || k.equals("item.noellesroles.scatter_core.status")
                        || k.equals("item.noellesroles.scatter_core.status_cd")) {
                    continue;
                }
            }
            return true;
        }
        return false;
    }

    private static final int MAX_ROLES_IN_TOOLTIP = 10;

    private static void addShopRoleTooltip(@NotNull ItemStack itemStack, List<Component> tooltipList) {
        if (itemStack.isEmpty()) {
            return;
        }
        // 按物品栈查询：所有自定义列车物品共用同一个注册物品，只能靠栈上的自定义 id 区分来源
        List<SRERole> shopRoles = ShopItemTooltipIndex.rolesFor(itemStack);
        List<SRERole> startRoles = ShopItemTooltipIndex.startingRolesFor(itemStack);
        if (shopRoles.isEmpty() && startRoles.isEmpty()) {
            return;
        }
        if (!Screen.hasShiftDown()) {
            tooltipList.add(Component.translatable("tooltip.starrailexpress.item.shift_more",
                    Component.literal("Shift").withStyle(ChatFormatting.YELLOW))
                    .withStyle(Style.EMPTY.withColor(REGULAR_TOOLTIP_COLOR)));
            return;
        }
        appendRoleSection(tooltipList, "tooltip.starrailexpress.item.start_header", startRoles);
        appendRoleSection(tooltipList, "tooltip.starrailexpress.item.shop_header", shopRoles);
    }

    private static void appendRoleSection(List<Component> tooltipList, String headerKey, List<SRERole> roles) {
        if (roles.isEmpty()) {
            return;
        }
        tooltipList.add(Component.translatable(headerKey).withStyle(Style.EMPTY.withColor(LETTER_COLOR)));
        int shown = Math.min(roles.size(), MAX_ROLES_IN_TOOLTIP);
        for (int i = 0; i < shown; i++) {
            tooltipList.add(Component.literal("  ").append(RoleUtils.getRoleNameWithColor(roles.get(i))));
        }
        if (roles.size() > shown) {
            tooltipList.add(Component.translatable("tooltip.starrailexpress.item.shop_more", roles.size() - shown)
                    .withStyle(Style.EMPTY.withColor(REGULAR_TOOLTIP_COLOR)));
        }
    }

    /**
     * 当「有限耐久」模式开启时，为刀追加耐久提醒说明；若该刀已被标记耐久，则同时显示剩余耐久。
     * When limited-durability mode is on, append a durability reminder to the
     * knife; if the stack is a
     * durability-stamped knife, also show the remaining points.
     */
    private static void addKnifeDurabilityHint(@NotNull ItemStack itemStack, List<Component> tooltipList) {
        if (!itemStack.is(TMMItems.KNIFE) || !SREConfig.instance().knifeDurabilityMode) {
            return;
        }
        tooltipList.add(Component.translatable("item.starrailexpress.knife.durability_hint",
                KillerKnifeDurability.MAX_DURABILITY).withStyle(Style.EMPTY.withColor(REGULAR_TOOLTIP_COLOR)));
        if (KillerKnifeDurability.isMarkedKnife(itemStack)) {
            int remaining = Math.max(0, itemStack.getMaxDamage() - itemStack.getDamageValue());
            tooltipList.add(Component.translatable("item.starrailexpress.knife.durability_remaining",
                    remaining, itemStack.getMaxDamage())
                    .withStyle(Style.EMPTY.withColor(remaining > 0 ? REGULAR_TOOLTIP_COLOR : COOLDOWN_COLOR)));
        }
    }

    /**
     * 追加物品的 .tooltip 悬停说明。
     * <p>本类注册的回调晚于 noellesroles 的通用兜底（{@link #appendFallbackTooltip}），
     * 非参数化的 .tooltip 文本可能已经被兜底逻辑追加过，这里按行去重，避免同名说明出现两遍。</p>
     */
    private static void addTooltipForItem(Item item, @NotNull ItemStack itemStack, List<Component> tooltipList) {
        if (!itemStack.is(item)) {
            return;
        }
        for (Component line : TextUtils.getTooltipForItem(item, Style.EMPTY.withColor(REGULAR_TOOLTIP_COLOR))) {
            Component readable = IntroMarkup.readable(line, item);
            if (!containsTooltipText(tooltipList, readable.getString())) {
                tooltipList.add(readable);
            }
        }
    }

    private static void addCooldownText(Item item, List<Component> tooltipList, @NotNull ItemStack itemStack) {
        if (!itemStack.is(item))
            return;
        if (Minecraft.getInstance().player == null)
            return;
        ItemCooldowns itemCooldownManager = Minecraft.getInstance().player.getCooldowns();
        if (itemCooldownManager.isOnCooldown(item)) {
            ItemCooldowns.CooldownInstance knifeEntry = itemCooldownManager.cooldowns.get(item);
            int timeLeft = knifeEntry.endTime - itemCooldownManager.tickCount;
            if (timeLeft > 0) {
                int minutes = (int) Math.floor((double) timeLeft / 1200);
                int seconds = (timeLeft - (minutes * 1200)) / 20;
                String countdown = (minutes > 0 ? minutes + "m" : "") + (seconds > 0 ? seconds + "s" : "");
                tooltipList.add(Component.translatable("tip.cooldown", countdown).withColor(COOLDOWN_COLOR));
            }
        }
    }
}
