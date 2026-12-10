package org.agmas.noellesroles.wheelchair;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;
import org.agmas.noellesroles.ModDataComponentTypes;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.init.ModItems;
import java.util.List;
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
        var compatible = java.util.stream.Stream.concat(java.util.stream.Stream.concat(guide.slots().values().stream(),guide.fourWheelSlots().values().stream()),
                guide.modules().values().stream().filter(parent -> !parent.inheritRules())
                    .flatMap(parent -> parent.slots().values().stream())).filter(slot -> slot.accepts(module.type(), def))
            .map(slot -> ChairGuide.name(slot.name()).getString()).distinct().sorted().toList();
        tips.add(Component.translatable("chair.tip.mounts", String.join(" / ", compatible)));
        for (var child : module.layout(def).slots().values())
            tips.add(Component.translatable("chair.tip.slot",ChairGuide.name(child.name()),child.load()));
        if (def.behavior().equals("wheel") || def.behavior().equals("track")) tips.add(Component.translatable("chair.tip.speed",module.drive(def)));
        switch (def.behavior()) {
            case "battery" -> {
                if (module.type().equals(Noellesroles.id("creative_battery"))) tips.add(Component.translatable("chair.tip.creative_battery"));
                else tips.add(Component.translatable("chair.tip.power", module.charge(), def.capacity()));
            }
            case "shock_gun" -> tips.add(Component.translatable("chair.tip.shock_gun", module.charge()));
            case "cargo" -> tips.add(Component.translatable("chair.tip.storage", module.cargo().size(), module.capacity(def)));
            case "seat" -> { if (!def.slots().isEmpty()) tips.add(Component.translatable("chair.tip.seat")); }
            case "lamp", "track", "motor", "dock", "cannon", "grapple" -> tips.add(Component.translatable("chair.tip." + def.behavior()));
        }
    }
}
