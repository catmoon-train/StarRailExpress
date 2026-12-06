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
            Codec.intRange(0, Integer.MAX_VALUE).fieldOf("weight").forGetter(ModuleDefinition::weight),
            Codec.intRange(0, 65535).optionalFieldOf("capacity", 0).forGetter(ModuleDefinition::capacity),
            Codec.floatRange(0, 4).optionalFieldOf("speed", 1f).forGetter(ModuleDefinition::speed),
            Codec.unboundedMap(Codec.STRING, SlotSpec.CODEC).optionalFieldOf("slots", Map.of()).forGetter(ModuleDefinition::slots),
            Codec.BOOL.optionalFieldOf("inherit_rules", false).forGetter(ModuleDefinition::inheritRules)
        ).apply(i, ModuleDefinition::new));
    }

    public record ModuleInstance(ResourceLocation type, int charge, boolean enabled, List<ItemStack> cargo, Optional<Integer> cargoLimit,
                                 Optional<Map<String, SlotSpec>> mounts, int mountsVersion, Optional<ItemStack> ammunition, float rotation, Optional<Float> driveOverride) {
        public ModuleInstance(ResourceLocation type,int charge,boolean enabled,List<ItemStack> cargo,Optional<Integer> cargoLimit,
                              Optional<Map<String,SlotSpec>> mounts,int mountsVersion,Optional<ItemStack> ammunition) {
            this(type,charge,enabled,cargo,cargoLimit,mounts,mountsVersion,ammunition,0,Optional.empty());
        }
        public float drive(ModuleDefinition def) {
            return driveOverride.orElse(def.behavior().equals("motor") ? .25f : def.speed());
        }
        public Map<String,Float> properties(ModuleDefinition def) {
            var values = new java.util.LinkedHashMap<String,Float>();
            switch (def.behavior()) {
                case "wheel","track" -> values.put("speed",drive(def));
                case "motor" -> values.put("boost",drive(def));
                case "cargo" -> values.put("capacity",(float)capacity(def));
                case "battery" -> values.put("charge",(float)charge);
            }
            if (def.behavior().equals("motor") || def.behavior().equals("lamp")) values.put("enabled",enabled ? 1f : 0f);
            values.put("rotation",rotation);
            return values;
        }
        public ModuleInstance editProperties(ModuleDefinition def, Map<String,Float> values) {
            if (!values.keySet().equals(properties(def).keySet())) throw new IllegalArgumentException();
            float angle = rotation;
            int power = charge;
            boolean on = enabled;
            var limit = cargoLimit;
            var drive = driveOverride;
            for (var entry : values.entrySet()) {
                float v = entry.getValue();
                if (!Float.isFinite(v)) throw new IllegalArgumentException();
                switch (entry.getKey()) {
                    case "speed","boost" -> {
                        if (v<0 || v>4) throw new IllegalArgumentException();
                        drive = Optional.of(v);
                    }
                    case "charge" -> {
                        if (v<0 || v>def.capacity() || v!=(int)v) throw new IllegalArgumentException();
                        power=(int)v;
                    }
                    case "capacity" -> {
                        if (v<cargo.size() || v>54 || v!=(int)v) throw new IllegalArgumentException();
                        limit=Optional.of((int)v);
                    }
                    case "enabled" -> {
                        if (v!=0 && v!=1) throw new IllegalArgumentException();
                        on=v==1;
                    }
                    case "rotation" -> {
                        if (v < -180 || v > 180) throw new IllegalArgumentException();
                        angle=v;
                    }
                }
            }
            return new ModuleInstance(type,power,on,cargo,limit,mounts,mountsVersion,ammunition,angle,drive);
        }
        public ModuleInstance rotate(float angle) {
            return new ModuleInstance(type,charge,enabled,cargo,cargoLimit,mounts,mountsVersion,ammunition,angle,driveOverride);
        }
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
            return new ModuleInstance(type,charge,enabled,cargo,cargoLimit,Optional.of(Map.copyOf(slots)),1,ammunition,rotation,driveOverride);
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
            ItemStack.CODEC.optionalFieldOf("ammunition").forGetter(ModuleInstance::ammunition),
            Codec.floatRange(-180,180).optionalFieldOf("rotation",0f).forGetter(ModuleInstance::rotation),
            Codec.floatRange(0,4).optionalFieldOf("drive_override").forGetter(ModuleInstance::driveOverride)
        ).apply(i, ModuleInstance::new));
        public ModuleInstance withAmmunition(ItemStack stack) {
            var round = stack.isEmpty() ? Optional.<ItemStack>empty() : Optional.of(stack.copyWithCount(1));
            return new ModuleInstance(type, charge, enabled, cargo, cargoLimit, mounts, mountsVersion, round, rotation, driveOverride);
        }
        public ModuleInstance charge(int value) { return new ModuleInstance(type, value, enabled, cargo, cargoLimit, mounts, mountsVersion, ammunition, rotation, driveOverride); }
        public ModuleInstance enabled(boolean value) { return new ModuleInstance(type, charge, value, cargo, cargoLimit, mounts, mountsVersion, ammunition, rotation, driveOverride); }
        public ModuleInstance cargo(List<ItemStack> value) { return new ModuleInstance(type, charge, enabled, value, cargoLimit, mounts, mountsVersion, ammunition, rotation, driveOverride); }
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
            Codec.intRange(0, Integer.MAX_VALUE).fieldOf("load").forGetter(SlotSpec::load),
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

    public record WheelchairAssembly(Map<String, SlotSpec> slots, Map<String, ModuleInstance> modules, int layoutVersion, int slotLimit) implements SocketModule {
        public static final int DEFAULT_SLOT_LIMIT = 32;
        public WheelchairAssembly(Map<String, SlotSpec> slots, Map<String, ModuleInstance> modules, int layoutVersion) {
            this(slots,modules,layoutVersion,DEFAULT_SLOT_LIMIT);
        }
        public WheelchairAssembly { slots = Map.copyOf(slots); modules = Map.copyOf(modules); }
        public static final Codec<WheelchairAssembly> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.unboundedMap(Codec.STRING, SlotSpec.CODEC).fieldOf("slots").forGetter(WheelchairAssembly::slots),
            Codec.unboundedMap(Codec.STRING, ModuleInstance.CODEC).optionalFieldOf("modules", Map.of()).forGetter(WheelchairAssembly::modules),
            Codec.intRange(0, 2).optionalFieldOf("layout_version", 0).forGetter(WheelchairAssembly::layoutVersion),
            Codec.intRange(1,Integer.MAX_VALUE).optionalFieldOf("slot_limit",DEFAULT_SLOT_LIMIT).forGetter(WheelchairAssembly::slotLimit)
        ).apply(i, WheelchairAssembly::new));
    }
}
