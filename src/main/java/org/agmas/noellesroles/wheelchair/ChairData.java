package org.agmas.noellesroles.wheelchair;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Map;
import java.util.Optional;

public final class ChairData {
    private ChairData() {}

    public record ModuleDefinition(String behavior, ResourceLocation icon, List<String> tags, int weight, int capacity, float speed) {
        public ModuleDefinition(String behavior, ResourceLocation icon, List<String> tags, int weight, int capacity) {
            this(behavior, icon, tags, weight, capacity, 1f);
        }
        public static final Codec<ModuleDefinition> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("behavior").forGetter(ModuleDefinition::behavior),
            ResourceLocation.CODEC.fieldOf("icon").forGetter(ModuleDefinition::icon),
            Codec.STRING.listOf().fieldOf("tags").forGetter(ModuleDefinition::tags),
            Codec.intRange(0, 1000).fieldOf("weight").forGetter(ModuleDefinition::weight),
            Codec.intRange(0, 65535).optionalFieldOf("capacity", 0).forGetter(ModuleDefinition::capacity),
            Codec.floatRange(0, 4).optionalFieldOf("speed", 1f).forGetter(ModuleDefinition::speed)
        ).apply(i, ModuleDefinition::new));
    }

    public record ModuleInstance(ResourceLocation type, int charge, boolean enabled, List<ItemStack> cargo, Optional<Integer> cargoLimit) {
        public ModuleInstance(ResourceLocation type, int charge, boolean enabled, List<ItemStack> cargo) {
            this(type, charge, enabled, cargo, Optional.empty());
        }
        public int capacity(ModuleDefinition definition) { return cargoLimit.orElse(Math.min(54, definition.capacity())); }
        public ModuleInstance { cargo = List.copyOf(cargo); }
        public static final Codec<ModuleInstance> CODEC = RecordCodecBuilder.create(i -> i.group(
            ResourceLocation.CODEC.fieldOf("type").forGetter(ModuleInstance::type),
            Codec.intRange(0, 65535).optionalFieldOf("charge", 0).forGetter(ModuleInstance::charge),
            Codec.BOOL.optionalFieldOf("enabled", false).forGetter(ModuleInstance::enabled),
            ItemStack.CODEC.listOf(0, 54).optionalFieldOf("cargo", List.of()).forGetter(ModuleInstance::cargo),
            Codec.intRange(0, 54).optionalFieldOf("cargo_limit").forGetter(ModuleInstance::cargoLimit)
        ).apply(i, ModuleInstance::new));
        public ModuleInstance charge(int value) { return new ModuleInstance(type, value, enabled, cargo, cargoLimit); }
        public ModuleInstance enabled(boolean value) { return new ModuleInstance(type, charge, value, cargo, cargoLimit); }
        public ModuleInstance cargo(List<ItemStack> value) { return new ModuleInstance(type, charge, enabled, value, cargoLimit); }
    }

    public record Gate(int ticks, Optional<ResourceLocation> tool, String condition) {
        public static final Codec<Gate> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.intRange(0, 12000).fieldOf("ticks").forGetter(Gate::ticks),
            ResourceLocation.CODEC.optionalFieldOf("tool").forGetter(Gate::tool),
            Codec.STRING.optionalFieldOf("condition", "timed").forGetter(Gate::condition)
        ).apply(i, Gate::new));
    }

    public record SlotSpec(String name, Vec3 position, float yaw, float size, int load,
                           List<String> allow, List<String> deny, Gate install, Gate remove) {
        public static final Codec<SlotSpec> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("name").forGetter(SlotSpec::name),
            Vec3.CODEC.fieldOf("position").forGetter(SlotSpec::position),
            Codec.floatRange(-360, 360).fieldOf("yaw").forGetter(SlotSpec::yaw),
            Codec.floatRange(0.12f, 1f).fieldOf("size").forGetter(SlotSpec::size),
            Codec.intRange(0, 1000).fieldOf("load").forGetter(SlotSpec::load),
            Codec.STRING.listOf(0, 128).fieldOf("allow").forGetter(SlotSpec::allow),
            Codec.STRING.listOf(0, 128).optionalFieldOf("deny", List.of()).forGetter(SlotSpec::deny),
            Gate.CODEC.fieldOf("install").forGetter(SlotSpec::install),
            Gate.CODEC.fieldOf("remove").forGetter(SlotSpec::remove)
        ).apply(i, SlotSpec::new));
        public boolean accepts(ResourceLocation id, ModuleDefinition def) {
            return def != null && def.weight <= load && allow.stream().anyMatch(s -> matches(s, id, def))
                && deny.stream().noneMatch(s -> matches(s, id, def));
        }
        private boolean matches(String rule, ResourceLocation id, ModuleDefinition def) {
            return rule.equals("*") || rule.equals(id.toString()) || (rule.startsWith("#") && def.tags.contains(rule.substring(1)));
        }
    }

    public record WheelchairAssembly(Map<String, SlotSpec> slots, Map<String, ModuleInstance> modules, int durability) {
        public WheelchairAssembly { slots = Map.copyOf(slots); modules = Map.copyOf(modules); }
        public static final Codec<WheelchairAssembly> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.unboundedMap(Codec.STRING, SlotSpec.CODEC).fieldOf("slots").forGetter(WheelchairAssembly::slots),
            Codec.unboundedMap(Codec.STRING, ModuleInstance.CODEC).optionalFieldOf("modules", Map.of()).forGetter(WheelchairAssembly::modules),
            Codec.intRange(0, Integer.MAX_VALUE).optionalFieldOf("durability", 1800).forGetter(WheelchairAssembly::durability)
        ).apply(i, WheelchairAssembly::new));
    }
}
