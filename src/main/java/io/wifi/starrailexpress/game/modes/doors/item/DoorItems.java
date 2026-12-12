package io.wifi.starrailexpress.game.modes.doors.item;

import io.wifi.starrailexpress.index.TMMItems;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;

import java.util.List;

/**
 * Door 模式专属物品注册中心（通过 TMMItems.sreRegistrar 统一注册同步）。
 */
public final class DoorItems {
    private static final String TAG_DOOR_NUMBER = "DoorNumber";

    public static final Item DOOR_CRUCIFIX = TMMItems.sreRegistrar.create(
            "door_crucifix",
            new SimpleTooltipItem("tooltip.sre.door_crucifix", new Item.Properties().stacksTo(1)),
            TMMItems.TOOLS_GROUP, TMMItems.SRE_ALL_GROUP);

    public static final Item DOOR_EXORCIST_REVOLVER = TMMItems.sreRegistrar.create(
            "door_exorcist_revolver",
            new DoorExorcistRevolverItem(new Item.Properties().stacksTo(1).durability(6)),
            TMMItems.WEAPONS_GROUP, TMMItems.SRE_ALL_GROUP);

    public static final Item DOOR_SANITY_PILL = TMMItems.sreRegistrar.create(
            "door_sanity_pill",
            new DoorConsumableItem(DoorConsumableItem.Kind.SANITY_PILL, new Item.Properties().stacksTo(4)),
            TMMItems.CONSUMABLES_GROUP, TMMItems.SRE_ALL_GROUP);

    public static final Item DOOR_VITAMINS = TMMItems.sreRegistrar.create(
            "door_vitamins",
            new DoorConsumableItem(DoorConsumableItem.Kind.VITAMINS, new Item.Properties().stacksTo(3)),
            TMMItems.CONSUMABLES_GROUP, TMMItems.SRE_ALL_GROUP);

    public static final Item DOOR_BANDAGE = TMMItems.sreRegistrar.create(
            "door_bandage",
            new DoorConsumableItem(DoorConsumableItem.Kind.BANDAGE, new Item.Properties().stacksTo(4)),
            TMMItems.CONSUMABLES_GROUP, TMMItems.SRE_ALL_GROUP);

    public static final Item DOOR_FLASHLIGHT = TMMItems.sreRegistrar.create(
            "door_flashlight",
            new DoorFlashlightItem(new Item.Properties().stacksTo(1)),
            TMMItems.TOOLS_GROUP, TMMItems.SRE_ALL_GROUP);

    public static final Item DOOR_SKELETON_KEY = TMMItems.sreRegistrar.create(
            "door_skeleton_key",
            new SimpleTooltipItem("tooltip.sre.door_skeleton_key", new Item.Properties().stacksTo(1).durability(2)),
            TMMItems.TOOLS_GROUP, TMMItems.SRE_ALL_GROUP);

    public static final Item DOOR_ROOM_KEY = TMMItems.sreRegistrar.create(
            "door_room_key",
            new SimpleTooltipItem("tooltip.sre.door_room_key", new Item.Properties().stacksTo(1)),
            TMMItems.TOOLS_GROUP, TMMItems.SRE_ALL_GROUP);

    public static final Item DOOR_DIRECTOR_BLACKOUT = TMMItems.sreRegistrar.create(
            "door_director_blackout",
            new DoorDirectorToolItem(DoorDirectorToolItem.Action.BLACKOUT, new Item.Properties().stacksTo(1)),
            TMMItems.ROLE_ITEMS_GROUP, TMMItems.SRE_ALL_GROUP);

    public static final Item DOOR_DIRECTOR_LOCK = TMMItems.sreRegistrar.create(
            "door_director_lock",
            new DoorDirectorToolItem(DoorDirectorToolItem.Action.LOCK_DOOR, new Item.Properties().stacksTo(1)),
            TMMItems.ROLE_ITEMS_GROUP, TMMItems.SRE_ALL_GROUP);

    public static final Item DOOR_DIRECTOR_EVENT = TMMItems.sreRegistrar.create(
            "door_director_event",
            new DoorDirectorToolItem(DoorDirectorToolItem.Action.SPECIAL_EVENT, new Item.Properties().stacksTo(1)),
            TMMItems.ROLE_ITEMS_GROUP, TMMItems.SRE_ALL_GROUP);

    public static final Item DOOR_DIRECTOR_MANIFEST = TMMItems.sreRegistrar.create(
            "door_director_manifest",
            new DoorDirectorToolItem(DoorDirectorToolItem.Action.MANIFEST, new Item.Properties().stacksTo(1)),
            TMMItems.ROLE_ITEMS_GROUP, TMMItems.SRE_ALL_GROUP);

    private DoorItems() {
    }

    public static void init() {
        // 触发静态字段加载，由 TMMItems.sreRegistrar.registerEntries() 统一注册
    }

    public static ItemStack createRoomKey(int doorNumber) {
        ItemStack stack = new ItemStack(DOOR_ROOM_KEY);
        CompoundTag tag = new CompoundTag();
        tag.putInt(TAG_DOOR_NUMBER, doorNumber);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        stack.set(DataComponents.CUSTOM_NAME,
                Component.translatable("item.starrailexpress.door_room_key.numbered",
                        String.format("%04d", doorNumber)).withStyle(ChatFormatting.GOLD));
        return stack;
    }

    public static int getRoomKeyDoorNumber(ItemStack stack) {
        if (!stack.is(DOOR_ROOM_KEY)) return -1;
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) return -1;
        CompoundTag tag = data.copyTag();
        return tag.contains(TAG_DOOR_NUMBER) ? tag.getInt(TAG_DOOR_NUMBER) : -1;
    }

    public static boolean isDirectorTool(ItemStack stack) {
        return stack.is(DOOR_DIRECTOR_BLACKOUT)
                || stack.is(DOOR_DIRECTOR_LOCK)
                || stack.is(DOOR_DIRECTOR_EVENT)
                || stack.is(DOOR_DIRECTOR_MANIFEST);
    }

    private static final class SimpleTooltipItem extends Item {
        private final String tooltipKey;

        SimpleTooltipItem(String tooltipKey, Properties properties) {
            super(properties);
            this.tooltipKey = tooltipKey;
        }

        @Override
        public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
            tooltip.add(Component.translatable(tooltipKey).withStyle(ChatFormatting.GRAY));
        }
    }
}
