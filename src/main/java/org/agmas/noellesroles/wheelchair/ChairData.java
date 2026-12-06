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

    public interface SocketModule {
        Map<String, SlotSpec> slots();

        default void attachSlots(Map<String, SlotSpec> target, String prefix,
                                 java.util.function.UnaryOperator<SlotSpec> transform) {
            slots().forEach((key, spec) -> target.put(prefix + key, transform.apply(spec)));
        }
    }

    public record ModuleDefinition(String behavior, ResourceLocation icon, List<String> tags, int weight, int capacity, float speed, Map<String, SlotSpec> slots, boolean inheritRules) implements SocketModule {
        public ModuleDefinition(String behavior, ResourceLocation icon, List<String> tags, int weight, int capacity) {
            this(behavior, icon, tags, weight, capacity, 1f, Map.of(), false);
        }
        public ModuleDefinition(String behavior, ResourceLocation icon, List<String> tags, int weight, int capacity, float speed) {
            this(behavior,icon,tags,weight,capacity,speed,Map.of(),false);
        }
        public static final Codec<ModuleDefinition> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("behavior").forGetter(ModuleDefinition::behavior),
            ResourceLocation.CODEC.fieldOf("icon").forGetter(ModuleDefinition::icon),
            Codec.STRING.listOf().fieldOf("tags").forGetter(ModuleDefinition::tags),
            Codec.intRange(0, 1000).fieldOf("weight").forGetter(ModuleDefinition::weight),
            Codec.intRange(0, 65535).optionalFieldOf("capacity", 0).forGetter(ModuleDefinition::capacity),
            Codec.floatRange(0, 4).optionalFieldOf("speed", 1f).forGetter(ModuleDefinition::speed),
            Codec.unboundedMap(Codec.STRING, SlotSpec.CODEC).optionalFieldOf("slots", Map.of()).forGetter(ModuleDefinition::slots),
            Codec.BOOL.optionalFieldOf("inherit_rules", false).forGetter(ModuleDefinition::inheritRules)
        ).apply(i, ModuleDefinition::new));
    }

    public record ModuleInstance(ResourceLocation type, int charge, boolean enabled, List<ItemStack> cargo, Optional<Integer> cargoLimit,
                                 Optional<Map<String, SlotSpec>> mounts, int mountsVersion, Optional<ItemStack> ammunition) {
        public ModuleInstance(ResourceLocation type, int charge, boolean enabled, List<ItemStack> cargo,
                              Optional<Integer> cargoLimit, Optional<Map<String,SlotSpec>> mounts) {
            this(type,charge,enabled,cargo,cargoLimit,mounts,1,Optional.empty());
        }
        public ModuleInstance(ResourceLocation type, int charge, boolean enabled, List<ItemStack> cargo, Optional<Integer> cargoLimit) {
            this(type,charge,enabled,cargo,cargoLimit,Optional.empty());
        }
        SocketModule layout(ModuleDefinition definition) {
            if (mountsVersion == 0 && type.equals(org.agmas.noellesroles.Noellesroles.id("seat"))
                && mounts.isPresent() && !mounts.get().containsKey("rear") && definition.slots().containsKey("rear")) {
                var upgraded = new java.util.TreeMap<>(mounts.get());
                upgraded.put("rear", definition.slots().get("rear"));
                return () -> upgraded;
            }
            return mounts.<SocketModule>map(slots -> () -> slots).orElse(definition);
        }
        ModuleInstance withMounts(Map<String,SlotSpec> slots) {
            return new ModuleInstance(type,charge,enabled,cargo,cargoLimit,Optional.of(Map.copyOf(slots)),1,ammunition);
        }
        public ModuleInstance(ResourceLocation type, int charge, boolean enabled, List<ItemStack> cargo) {
            this(type, charge, enabled, cargo, Optional.empty());
        }
        public int capacity(ModuleDefinition definition) { return cargoLimit.orElse(Math.min(54, definition.capacity())); }
        public ModuleInstance { cargo = List.copyOf(cargo); mounts = mounts.map(Map::copyOf); }
        public static final Codec<ModuleInstance> CODEC = RecordCodecBuilder.create(i -> i.group(
            ResourceLocation.CODEC.fieldOf("type").forGetter(ModuleInstance::type),
            Codec.intRange(0, 65535).optionalFieldOf("charge", 0).forGetter(ModuleInstance::charge),
            Codec.BOOL.optionalFieldOf("enabled", false).forGetter(ModuleInstance::enabled),
            ItemStack.CODEC.listOf(0, 54).optionalFieldOf("cargo", List.of()).forGetter(ModuleInstance::cargo),
            Codec.intRange(0, 54).optionalFieldOf("cargo_limit").forGetter(ModuleInstance::cargoLimit),
            Codec.unboundedMap(Codec.STRING,SlotSpec.CODEC).optionalFieldOf("mounts").forGetter(ModuleInstance::mounts),
            Codec.intRange(0,1).optionalFieldOf("mounts_version",0).forGetter(ModuleInstance::mountsVersion),
            ItemStack.CODEC.optionalFieldOf("ammunition").forGetter(ModuleInstance::ammunition)
        ).apply(i, ModuleInstance::new));
        public ModuleInstance withAmmunition(ItemStack stack) {
            var round = stack.isEmpty() ? Optional.<ItemStack>empty() : Optional.of(stack.copyWithCount(1));
            return new ModuleInstance(type, charge, enabled, cargo, cargoLimit, mounts, mountsVersion, round);
        }
        public ModuleInstance charge(int value) { return new ModuleInstance(type, value, enabled, cargo, cargoLimit, mounts, mountsVersion, ammunition); }
        public ModuleInstance enabled(boolean value) { return new ModuleInstance(type, charge, value, cargo, cargoLimit, mounts, mountsVersion, ammunition); }
        public ModuleInstance cargo(List<ItemStack> value) { return new ModuleInstance(type, charge, enabled, value, cargoLimit, mounts, mountsVersion, ammunition); }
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

    public record WheelchairAssembly(Map<String, SlotSpec> slots, Map<String, ModuleInstance> modules, int layoutVersion) implements SocketModule {
        public WheelchairAssembly { slots = Map.copyOf(slots); modules = Map.copyOf(modules); }
        public static final Codec<WheelchairAssembly> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.unboundedMap(Codec.STRING, SlotSpec.CODEC).fieldOf("slots").forGetter(WheelchairAssembly::slots),
            Codec.unboundedMap(Codec.STRING, ModuleInstance.CODEC).optionalFieldOf("modules", Map.of()).forGetter(WheelchairAssembly::modules),
            Codec.intRange(0, 2).optionalFieldOf("layout_version", 0).forGetter(WheelchairAssembly::layoutVersion)
        ).apply(i, WheelchairAssembly::new));
    }
}
