package org.agmas.noellesroles.wheelchair;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;
import net.minecraft.world.entity.SlotAccess;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import org.agmas.noellesroles.ModDataComponentTypes;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.init.ModItems;
import java.util.List;
import java.util.Optional;
import net.minecraft.world.inventory.tooltip.BundleTooltip;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.component.BundleContents;
import static org.agmas.noellesroles.wheelchair.ChairData.*;

public final class ChairModuleItem extends Item {
    public ChairModuleItem() { super(new Properties().stacksTo(1)); }
    public ChairModuleItem(String type, int charge) {
        super(new Properties().stacksTo(1).component(ModDataComponentTypes.CHAIR_MODULE,
            new ModuleInstance(Noellesroles.id(type), charge, false, List.of())));
    }
    public static ItemStack stack(ModuleInstance instance) {
        var itemId = instance.type().withPrefix("chair_");
        var registered = net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(itemId);
        Item item = registered.filter(ChairModuleItem.class::isInstance).orElse(ModItems.CHAIR_MODULE_ITEM);
        var stack = new ItemStack(item);
        stack.set(ModDataComponentTypes.CHAIR_MODULE, instance);
        return stack;
    }
    private static ModuleInstance wheel(ItemStack stack, Player player) {
        var module = stack.get(ModDataComponentTypes.CHAIR_MODULE);
        if (module == null || stack.getCount() != 1) return null;
        var definitions = player.level().isClientSide ? ChairGuide.client.modules() : ChairCatalog.INSTANCE.definitions;
        var def = definitions.get(module.type());
        return def != null && def.behavior().equals("wheel") ? module : null;
    }

    // 拿起车轮右键连接件或空格。先确认目标槽确实接收或交出了物品。
    @Override public boolean overrideStackedOnOther(ItemStack stack, Slot slot, ClickAction action, Player player) {
        if (action != ClickAction.SECONDARY) return false;
        var module = wheel(stack, player);
        if (module == null) return false;
        if (slot.getItem().isEmpty() && module.connected()) {
            if (slot.safeInsert(module.connector()).isEmpty())
                stack.set(ModDataComponentTypes.CHAIR_MODULE, module.withConnector(ItemStack.EMPTY));
            return true;
        }
        if (!slot.getItem().is(ModItems.CHAIR_TRANSMISSION)) return false;
        if (!module.connected() && slot.allowModification(player)) {
            var part = slot.safeTake(1, 1, player);
            if (!part.isEmpty()) stack.set(ModDataComponentTypes.CHAIR_MODULE, module.withConnector(part));
        }
        return true;
    }

    // 车轮留在槽内，右键从光标装入一枚或取到空光标。
    @Override public boolean overrideOtherStackedOnMe(ItemStack stack, ItemStack other, Slot slot,
            ClickAction action, Player player, SlotAccess cursor) {
        if (action != ClickAction.SECONDARY || !slot.allowModification(player)) return false;
        var module = wheel(stack, player);
        if (module == null) return false;
        if (other.isEmpty() && module.connected()) {
            if (cursor.set(module.connector()))
                stack.set(ModDataComponentTypes.CHAIR_MODULE, module.withConnector(ItemStack.EMPTY));
            return true;
        }
        if (!other.is(ModItems.CHAIR_TRANSMISSION)) return false;
        if (!module.connected()) {
            stack.set(ModDataComponentTypes.CHAIR_MODULE, module.withConnector(other));
            other.shrink(1);
        }
        return true;
    }

    @Override public Optional<TooltipComponent> getTooltipImage(ItemStack stack) {
        var module = stack.get(ModDataComponentTypes.CHAIR_MODULE);
        if (module == null || !module.connected()) return Optional.empty();
        return Optional.of(new BundleTooltip(new BundleContents(List.of(module.connector()))));
    }

    @Override public boolean isBarVisible(ItemStack stack) {
        var module = stack.get(ModDataComponentTypes.CHAIR_MODULE);
        return module != null && module.connected();
    }
    @Override public int getBarWidth(ItemStack stack) { return 13; }
    @Override public int getBarColor(ItemStack stack) { return 0x42d6bd; }

    @Override public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> tips, TooltipFlag flag) {
        var module = stack.get(ModDataComponentTypes.CHAIR_MODULE);
        if (module == null) {
            tips.add(Component.translatable("chair.tip.blank"));
            return;
        }
        var guide = ChairGuide.client;
        var def = guide.modules().get(module.type());
        tips.add(Component.literal(module.type().toString()));
        if (def == null) return;
        tips.add(Component.translatable("chair.tip.mount_size",def.mountSize()));
        tips.add(Component.translatable("chair.tip.weight", def.weight(), String.join(", ", def.tags())));
        var compatible = java.util.stream.Stream.concat(java.util.stream.Stream.of(
                guide.slots(), guide.fourWheelSlots(), guide.bicycleSlots()).flatMap(map -> map.values().stream()),
                guide.modules().values().stream().filter(parent -> !parent.inheritRules())
                    .flatMap(parent -> parent.slots().values().stream())).filter(slot -> slot.accepts(module.type(), def))
            .map(slot -> ChairGuide.name(slot.name()).getString()).distinct().sorted().toList();
        tips.add(Component.translatable("chair.tip.mounts", String.join(" / ", compatible)));
        for (var child : module.layout(def).slots().values())
            tips.add(Component.translatable("chair.tip.slot",ChairGuide.name(child.name()),child.load()));
        if (def.behavior().equals("wheel") || def.behavior().equals("track"))
            tips.add(Component.translatable("chair.tip.tire", module.grip(def), def.rollingResistance()));
        if (def.behavior().equals("wheel")) {
            tips.add(Component.translatable("chair.tip.wheel_radius", def.radius()));
            tips.add(module.connected() ? Component.translatable("chair.tip.connected", module.connector().getHoverName())
                : Component.translatable("chair.tip.passive"));
            tips.add(Component.translatable("chair.tip.transmission"));
        }
        switch (def.behavior()) {
            case "battery" -> {
                if (module.type().equals(Noellesroles.id("creative_battery"))) tips.add(Component.translatable("chair.tip.creative_battery"));
                else tips.add(Component.translatable("chair.tip.power", module.charge(), def.capacity()));
            }
            case "shock_gun" -> tips.add(Component.translatable("chair.tip.shock_gun", module.charge()));
            case "cargo" -> tips.add(Component.translatable("chair.tip.storage", module.cargo().size(), module.capacity(def)));
            case "seat" -> { if (!def.slots().isEmpty()) tips.add(Component.translatable("chair.tip.seat")); }
            case "motor" -> tips.add(Component.translatable("chair.tip.motor", module.power(def)));
            case "slew_bearing" -> tips.add(Component.translatable("chair.tip.slew_follow",
                    Component.keybind("key.noellesroles.chair_follow")).withStyle(net.minecraft.ChatFormatting.YELLOW));
            case "lamp", "track", "dock", "cannon", "grapple" -> tips.add(Component.translatable("chair.tip." + def.behavior()));
        }
    }
}
