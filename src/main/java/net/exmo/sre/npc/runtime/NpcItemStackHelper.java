package net.exmo.sre.npc.runtime;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import io.wifi.starrailexpress.customitem.CustomItemData;
import io.wifi.starrailexpress.customitem.CustomItemLoader;
import net.exmo.sre.npc.data.NpcItemSpec;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * 在纯数据 {@link NpcItemSpec} 与 Minecraft {@link ItemStack} 之间互转并精确匹配物品。
 */
public final class NpcItemStackHelper {

    private NpcItemStackHelper() {
    }

    public static ItemStack toItemStack(NpcItemSpec spec, HolderLookup.Provider registries) {
        if (spec == null || spec.isEmpty()) {
            return ItemStack.EMPTY;
        }
        spec.normalize();
        if (!spec.stackJson.isEmpty() && registries != null) {
            try {
                JsonElement json = JsonParser.parseString(spec.stackJson);
                var ops = registries.createSerializationContext(JsonOps.INSTANCE);
                ItemStack decoded = ItemStack.CODEC.parse(ops, json).result().orElse(ItemStack.EMPTY);
                if (!decoded.isEmpty()) {
                    decoded.setCount(Math.max(1, Math.min(decoded.getMaxStackSize(), spec.count)));
                    return decoded;
                }
            } catch (Exception ignored) {
            }
        }
        if (!spec.customItemId.isEmpty()) {
            CustomItemData data = CustomItemLoader.get(spec.customItemId);
            if (data != null) {
                return CustomItemLoader.buildStack(data, spec.count);
            }
            return CustomItemLoader.buildPlaceholder(spec.customItemId, spec.count);
        }
        ResourceLocation rl = ResourceLocation.tryParse(spec.itemId);
        if (rl == null) {
            return ItemStack.EMPTY;
        }
        Item item = BuiltInRegistries.ITEM.get(rl);
        if (item == Items.AIR) {
            return ItemStack.EMPTY;
        }
        return new ItemStack(item, Math.max(1, Math.min(item.getDefaultMaxStackSize(), spec.count)));
    }

    public static NpcItemSpec fromItemStack(ItemStack stack, HolderLookup.Provider registries) {
        NpcItemSpec spec = new NpcItemSpec();
        if (stack == null || stack.isEmpty()) {
            return spec;
        }
        spec.count = Math.max(1, Math.min(64, stack.getCount()));
        String customId = CustomItemLoader.getCustomItemId(stack);
        if (!customId.isEmpty()) {
            spec.customItemId = customId;
            spec.itemId = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
            spec.normalize();
            return spec;
        }
        spec.itemId = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
        if (registries != null && !stack.getComponentsPatch().isEmpty()) {
            try {
                var ops = registries.createSerializationContext(JsonOps.INSTANCE);
                ItemStack single = stack.copyWithCount(1);
                spec.stackJson = ItemStack.CODEC.encodeStart(ops, single)
                        .result()
                        .map(JsonElement::toString)
                        .orElse("");
            } catch (Exception ignored) {
            }
        }
        spec.normalize();
        return spec;
    }

    public static boolean matches(ItemStack stack, NpcItemSpec spec, HolderLookup.Provider registries) {
        if (stack == null || stack.isEmpty() || spec == null || spec.isEmpty()) {
            return false;
        }
        spec.normalize();
        if (!spec.customItemId.isEmpty()) {
            return spec.customItemId.equalsIgnoreCase(CustomItemLoader.getCustomItemId(stack));
        }
        if (!spec.stackJson.isEmpty() && registries != null) {
            ItemStack template = toItemStack(spec, registries);
            if (!template.isEmpty()) {
                return ItemStack.isSameItemSameComponents(stack, template);
            }
        }
        ResourceLocation rl = ResourceLocation.tryParse(spec.itemId);
        if (rl == null) {
            return false;
        }
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).equals(rl);
    }

    public static String inventoryKey(ItemStack stack, HolderLookup.Provider registries) {
        if (stack == null || stack.isEmpty()) {
            return "";
        }
        String customId = CustomItemLoader.getCustomItemId(stack);
        if (!customId.isEmpty()) {
            return "custom:" + customId.toLowerCase(java.util.Locale.ROOT);
        }
        if (!stack.getComponentsPatch().isEmpty() && registries != null) {
            try {
                var ops = registries.createSerializationContext(JsonOps.INSTANCE);
                String encoded = ItemStack.CODEC.encodeStart(ops, stack.copyWithCount(1))
                        .result()
                        .map(JsonElement::toString)
                        .orElse("");
                if (!encoded.isEmpty()) {
                    return "json:" + encoded;
                }
            } catch (Exception ignored) {
            }
        }
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
    }

    public static String specKey(NpcItemSpec spec, HolderLookup.Provider registries) {
        if (spec == null || spec.isEmpty()) {
            return "";
        }
        spec.normalize();
        if (!spec.customItemId.isEmpty()) {
            return "custom:" + spec.customItemId;
        }
        if (!spec.stackJson.isEmpty() && registries != null) {
            ItemStack template = toItemStack(spec, registries);
            if (!template.isEmpty()) {
                return inventoryKey(template, registries);
            }
        }
        return spec.itemId;
    }
}
