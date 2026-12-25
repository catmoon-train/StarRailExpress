package org.agmas.noellesroles.wheelchair;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.init.ModItems;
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

    public record ModuleDefinition(String behavior, ResourceLocation icon, List<String> tags, int weight, int capacity, float grip,
                                   Map<String, SlotSpec> slots, boolean inheritRules, float mountSize,
                                   float rollingResistance, float power, float radius) implements SocketModule {
        public boolean steeringHub() {
            return behavior.equals("hub_bearing") || behavior.equals("handlebar_bearing");
        }

        public static float turnLimit(String behavior) {
            return behavior.equals("handlebar_bearing") ? 45f : 180f;
        }

        public float displaySize(float slotSize) {
            return (behavior.equals("wheel") || behavior.equals("bumper")) ? Math.min(slotSize, mountSize) : slotSize;
        }

        public ModuleDefinition(String behavior, ResourceLocation icon, List<String> tags, int weight, int capacity) {
            this(behavior, icon, tags, weight, capacity, 1f, Map.of(), false, .34f, .018f, .65f, .20f);
        }
        public static final Codec<ModuleDefinition> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("behavior").forGetter(ModuleDefinition::behavior),
            ResourceLocation.CODEC.fieldOf("icon").forGetter(ModuleDefinition::icon),
            Codec.STRING.listOf().fieldOf("tags").forGetter(ModuleDefinition::tags),
            Codec.intRange(0, Integer.MAX_VALUE).fieldOf("weight").forGetter(ModuleDefinition::weight),
            Codec.intRange(0, 65535).optionalFieldOf("capacity", 0).forGetter(ModuleDefinition::capacity),
            Codec.floatRange(0, 4).optionalFieldOf("grip", 1f).forGetter(ModuleDefinition::grip),
            Codec.unboundedMap(Codec.STRING, SlotSpec.CODEC).optionalFieldOf("slots", Map.of()).forGetter(ModuleDefinition::slots),
            Codec.BOOL.optionalFieldOf("inherit_rules", false).forGetter(ModuleDefinition::inheritRules),
            Codec.floatRange(Float.MIN_NORMAL,Float.MAX_VALUE).optionalFieldOf("mount_size",.34f).forGetter(ModuleDefinition::mountSize),
            Codec.floatRange(0, 1).optionalFieldOf("rolling_resistance", .018f).forGetter(ModuleDefinition::rollingResistance),
            Codec.floatRange(0, 4).optionalFieldOf("power", .65f).forGetter(ModuleDefinition::power),
            Codec.floatRange(.05f, .8f).optionalFieldOf("radius", .20f).forGetter(ModuleDefinition::radius)
        ).apply(i, ModuleDefinition::new));
    }

    public record ModuleInstance(ResourceLocation type, int charge, boolean enabled, List<ItemStack> cargo, Optional<Integer> cargoLimit,
                                 Optional<Map<String, SlotSpec>> mounts, int mountsVersion, Optional<ItemStack> ammunition, float rotation, Optional<Float> driveOverride, float steeringLimit, float steeringRate, Optional<ItemStack> transmission) {
        public ModuleInstance {
            cargo = List.copyOf(cargo);
            mounts = mounts.map(Map::copyOf);
            if (transmission.isEmpty() && driveOverride.orElse(1f) == 0f && factoryConnected(type)) {
                transmission = Optional.of(ItemStack.EMPTY);
                driveOverride = Optional.empty();
            }
        }
        public ModuleInstance(ResourceLocation type,int charge,boolean enabled,List<ItemStack> cargo,Optional<Integer> cargoLimit,
                              Optional<Map<String,SlotSpec>> mounts,int mountsVersion,Optional<ItemStack> ammunition) {
            this(type,charge,enabled,cargo,cargoLimit,mounts,mountsVersion,ammunition,0,Optional.empty(),35,defaultRate(type),Optional.empty());
        }
        public static float defaultRate(ResourceLocation type) {
            return type.getNamespace().equals("noellesroles") && (type.getPath().equals("4wd_hub_bearing")
                    || type.getPath().equals("4wd_single_hub_bearing")) ? 7f : 4f;
        }
        // 缺省沿用出厂配置，空列表表示已拆下，一件物品表示手动装入。
        // 老车的零速轮由构造器迁移为从动轮。
        public boolean connected() {
            if (transmission.isPresent()) {
                var stack = transmission.get();
                return !stack.isEmpty() && stack.getCount() == 1 && stack.is(ModItems.CHAIR_TRANSMISSION);
            }
            return factoryConnected(type);
        }
        public static boolean factoryConnected(ResourceLocation type) {
            return type.getNamespace().equals("noellesroles") && switch (type.getPath()) {
                case "wheel", "4wd_wheel", "advanced_wheel", "budget_wheel" -> true;
                default -> false;
            };
        }
        public ItemStack connector() {
            if (!connected()) return ItemStack.EMPTY;
            return transmission.map(ItemStack::copy).orElseGet(() -> new ItemStack(ModItems.CHAIR_TRANSMISSION));
        }
        public ModuleInstance withConnector(ItemStack stack) {
            return new ModuleInstance(type,charge,enabled,cargo,cargoLimit,mounts,mountsVersion,ammunition,
                rotation,driveOverride,steeringLimit,steeringRate,Optional.of(stack.copyWithCount(1)));
        }
        public float grip(ModuleDefinition def) { return driveOverride.orElse(def.grip()); }
        public float power(ModuleDefinition def) { return driveOverride.orElse(def.power()); }
        public Map<String,Float> properties(ModuleDefinition def) {
            var values = new java.util.LinkedHashMap<String,Float>();
            switch (def.behavior()) {
                case "wheel","track" -> values.put("grip",grip(def));
                case "motor" -> values.put("power",power(def));
                case "cargo" -> values.put("capacity",(float)capacity(def));
                case "battery", "shock_gun" -> values.put("charge",(float)charge);
            }
            if (def.behavior().equals("motor") || def.behavior().equals("lamp")) values.put("enabled",enabled ? 1f : 0f);
            if (def.steeringHub()) values.put("steering_limit",steeringLimit);
            if ((def.steeringHub() || def.behavior().equals("slew_bearing"))) values.put("steering_rate",steeringRate);
            values.put("rotation",rotation);
            return values;
        }
        public ModuleInstance editProperties(ModuleDefinition def, Map<String,Float> values) {
            if (!values.keySet().equals(properties(def).keySet())) throw new IllegalArgumentException();
            float angle = rotation, limitAngle = steeringLimit, rate = steeringRate;
            int power = charge;
            boolean on = enabled;
            var limit = cargoLimit;
            var drive = driveOverride;
            for (var entry : values.entrySet()) {
                float v = entry.getValue();
                if (!Float.isFinite(v)) throw new IllegalArgumentException();
                switch (entry.getKey()) {
                    case "grip","power" -> {
                        if (v<0 || v>4) throw new IllegalArgumentException();
                        drive = Optional.of(v);
                    }
                    case "charge" -> {
                        float chargeLimit = def.behavior().equals("shock_gun") ? 100 : def.capacity();
                        if (v<0 || v>chargeLimit || v!=(int)v) throw new IllegalArgumentException();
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
                    case "steering_limit" -> {
                        if (v<0 || v>ModuleDefinition.turnLimit(def.behavior())) throw new IllegalArgumentException();
                        limitAngle=v;
                    }
                    case "steering_rate" -> {
                        if (v<0 || v>180) throw new IllegalArgumentException();
                        rate=v;
                    }
                    case "rotation" -> {
                        if (v < -180 || v > 180) throw new IllegalArgumentException();
                        angle=v;
                    }
                }
            }
            var connection = def.behavior().equals("wheel") && drive.orElse(1f) == 0
                ? Optional.of(connector()) : transmission;
            return new ModuleInstance(type,power,on,cargo,limit,mounts,mountsVersion,ammunition,angle,drive,limitAngle,rate,connection);
        }
        public ModuleInstance rotate(float angle) {
            return new ModuleInstance(type,charge,enabled,cargo,cargoLimit,mounts,mountsVersion,ammunition,angle,driveOverride,steeringLimit,steeringRate,transmission);
        }
        public ModuleInstance(ResourceLocation type, int charge, boolean enabled, List<ItemStack> cargo,
                              Optional<Integer> cargoLimit, Optional<Map<String,SlotSpec>> mounts) {
            this(type,charge,enabled,cargo,cargoLimit,mounts,1,Optional.empty());
        }
        public ModuleInstance(ResourceLocation type, int charge, boolean enabled, List<ItemStack> cargo, Optional<Integer> cargoLimit) {
            this(type,charge,enabled,cargo,cargoLimit,Optional.empty());
        }
        public SocketModule layout(ModuleDefinition definition) {
            if (mountsVersion == 0 && type.equals(org.agmas.noellesroles.Noellesroles.id("seat"))
                && mounts.isPresent() && !mounts.get().containsKey("rear") && definition.slots().containsKey("rear")) {
                var upgraded = new java.util.TreeMap<>(mounts.get());
                upgraded.put("rear", definition.slots().get("rear"));
                return () -> upgraded;
            }
            if (mountsVersion < 4 && mounts.isPresent()) {
                var upgraded = new java.util.TreeMap<>(mounts.get());
                if (mountsVersion < 2) upgraded.replaceAll((key, slot) -> slot.upgradeRange(type, definition.slots().get(key)));
                if (mountsVersion < 3) addBodyMounts(definition, upgraded::putIfAbsent);
                upgradeNose(definition, upgraded, "nose");
                return () -> upgraded;
            }
            return mounts.<SocketModule>map(slots -> () -> slots).orElse(definition);
        }
        // 只补原厂新增的门位和车头，保留同名自定义挂点。
        void addBodyMounts(ModuleDefinition def, java.util.function.BiConsumer<String, SlotSpec> add) {
            if (!type.equals(org.agmas.noellesroles.Noellesroles.id("four_seat_body"))) return;
            def.slots().forEach((key, slot) -> {
                if (key.endsWith("_door") || key.equals("nose")) add.accept(key, slot);
            });
        }
        // 仅扩展原厂车头的白名单，保留玩家调整的位置、承重和禁用规则。
        void upgradeNose(ModuleDefinition def, Map<String, SlotSpec> slots, String path) {
            if (!type.equals(org.agmas.noellesroles.Noellesroles.id("four_seat_body"))) return;
            var current = def.slots().get("nose");
            var old = slots.get(path);
            if (current == null || old == null || !old.name().equals(current.name())
                    || !old.allow().equals(List.of("#body_frame"))) return;
            slots.put(path, new SlotSpec(old.name(), old.position(), old.yaw(), old.size(), old.load(),
                current.allow(), old.deny(), old.install(), old.remove(), old.sizeRange()));
        }
        public ModuleInstance withMounts(Map<String,SlotSpec> slots) {
            return new ModuleInstance(type,charge,enabled,cargo,cargoLimit,Optional.of(Map.copyOf(slots)),4,ammunition,rotation,driveOverride,steeringLimit,steeringRate,transmission);
        }
        public ModuleInstance(ResourceLocation type, int charge, boolean enabled, List<ItemStack> cargo) {
            this(type, charge, enabled, cargo, Optional.empty());
        }
        public int capacity(ModuleDefinition definition) { return cargoLimit.orElse(Math.min(54, definition.capacity())); }
        public static final Codec<ModuleInstance> CODEC = RecordCodecBuilder.create(i -> i.group(
            ResourceLocation.CODEC.fieldOf("type").forGetter(ModuleInstance::type),
            Codec.intRange(0, 65535).optionalFieldOf("charge", 0).forGetter(ModuleInstance::charge),
            Codec.BOOL.optionalFieldOf("enabled", false).forGetter(ModuleInstance::enabled),
            ItemStack.CODEC.listOf(0, 54).optionalFieldOf("cargo", List.of()).forGetter(ModuleInstance::cargo),
            Codec.intRange(0, 54).optionalFieldOf("cargo_limit").forGetter(ModuleInstance::cargoLimit),
            Codec.unboundedMap(Codec.STRING,SlotSpec.CODEC).optionalFieldOf("mounts").forGetter(ModuleInstance::mounts),
            Codec.intRange(0,4).optionalFieldOf("mounts_version",0).forGetter(ModuleInstance::mountsVersion),
            ItemStack.CODEC.optionalFieldOf("ammunition").forGetter(ModuleInstance::ammunition),
            Codec.floatRange(-180,180).optionalFieldOf("rotation",0f).forGetter(ModuleInstance::rotation),
            Codec.floatRange(0,4).optionalFieldOf("drive_override").forGetter(ModuleInstance::driveOverride),
            Codec.floatRange(0,180).optionalFieldOf("steering_limit",35f).forGetter(ModuleInstance::steeringLimit),
            Codec.floatRange(0,180).optionalFieldOf("steering_rate",4f).forGetter(ModuleInstance::steeringRate),
            ItemStack.CODEC.listOf(0, 1).xmap(
                stacks -> stacks.isEmpty() ? ItemStack.EMPTY : stacks.getFirst(),
                stack -> stack.isEmpty() ? List.<ItemStack>of() : List.of(stack)
            ).optionalFieldOf("transmission").forGetter(ModuleInstance::transmission)
        ).apply(i, ModuleInstance::new));
        public ModuleInstance withAmmunition(ItemStack stack) {
            var round = stack.isEmpty() ? Optional.<ItemStack>empty() : Optional.of(stack.copyWithCount(1));
            return new ModuleInstance(type, charge, enabled, cargo, cargoLimit, mounts, mountsVersion, round, rotation, driveOverride, steeringLimit, steeringRate, transmission);
        }
        public ModuleInstance charge(int value) { return new ModuleInstance(type, value, enabled, cargo, cargoLimit, mounts, mountsVersion, ammunition, rotation, driveOverride, steeringLimit, steeringRate, transmission); }
        public ModuleInstance enabled(boolean value) { return new ModuleInstance(type, charge, value, cargo, cargoLimit, mounts, mountsVersion, ammunition, rotation, driveOverride, steeringLimit, steeringRate, transmission); }
        public ModuleInstance cargo(List<ItemStack> value) { return new ModuleInstance(type, charge, enabled, value, cargoLimit, mounts, mountsVersion, ammunition, rotation, driveOverride, steeringLimit, steeringRate, transmission); }
    }

    public record Gate(int ticks, Optional<ResourceLocation> tool, String condition) {
        public static final Codec<Gate> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.intRange(0, 12000).fieldOf("ticks").forGetter(Gate::ticks),
            ResourceLocation.CODEC.optionalFieldOf("tool").forGetter(Gate::tool),
            Codec.STRING.optionalFieldOf("condition", "timed").forGetter(Gate::condition)
        ).apply(i, Gate::new));
    }

    public record SizeRange(float min,float max) {
        public static final SizeRange ANY=new SizeRange(0,Float.MAX_VALUE);
        private static final Codec<Float> BOUND=Codec.floatRange(0,Float.MAX_VALUE);
        public static final Codec<SizeRange> CODEC=RecordCodecBuilder.<SizeRange>create(i -> i.group(
            BOUND.optionalFieldOf("min",0f).forGetter(SizeRange::min),
            BOUND.optionalFieldOf("max",Float.MAX_VALUE).forGetter(SizeRange::max)
        ).apply(i,SizeRange::new)).validate(range -> range.min<=range.max
            ? com.mojang.serialization.DataResult.success(range)
            : com.mojang.serialization.DataResult.error(() -> "size_range.min exceeds max"));
        boolean contains(float size) { return min<=size && size<=max; }
    }

    public record SlotSpec(String name, Vec3 position, float yaw, float size, int load,
                           List<String> allow, List<String> deny, Gate install, Gate remove, SizeRange sizeRange) {
        public SlotSpec(String name, Vec3 position, float yaw, float size, int load,
                        List<String> allow, List<String> deny, Gate install, Gate remove) {
            this(name,position,yaw,size,load,allow,deny,install,remove,SizeRange.ANY);
        }
        public static final Codec<SlotSpec> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("name").forGetter(SlotSpec::name),
            Vec3.CODEC.fieldOf("position").forGetter(SlotSpec::position),
            Codec.floatRange(-360, 360).fieldOf("yaw").forGetter(SlotSpec::yaw),
            Codec.floatRange(0.12f, 1f).fieldOf("size").forGetter(SlotSpec::size),
            Codec.intRange(0, Integer.MAX_VALUE).fieldOf("load").forGetter(SlotSpec::load),
            Codec.STRING.listOf(0, 128).fieldOf("allow").forGetter(SlotSpec::allow),
            Codec.STRING.listOf(0, 128).optionalFieldOf("deny", List.of()).forGetter(SlotSpec::deny),
            Gate.CODEC.fieldOf("install").forGetter(SlotSpec::install),
            Gate.CODEC.fieldOf("remove").forGetter(SlotSpec::remove),
            SizeRange.CODEC.optionalFieldOf("size_range",SizeRange.ANY).forGetter(SlotSpec::sizeRange)
        ).apply(i, SlotSpec::new));
        // 整车保存的是展开后的挂点，拆下的模块保存局部挂点。两者都仅升级旧版原厂配置。
        SlotSpec upgradeRange(ResourceLocation owner, SlotSpec current) {
            if (current == null || !owner.getNamespace().equals("noellesroles")
                    || !current.sizeRange.equals(new SizeRange(.25f, .55f))) return this;
            SizeRange old = switch (owner.getPath()) {
                case "4wd_rigid_bearing", "4wd_differential_bearing", "4wd_hub_bearing" -> new SizeRange(.46f, .55f);
                case "four_seat_body" -> name.equals("trunk") ? new SizeRange(.44f, .55f) : new SizeRange(.36f, .43f);
                default -> null;
            };
            // 拆装时坐标会来回旋转，允许浮点舍入误差，升级时保留原坐标。
            if (!sizeRange.equals(old) || position.distanceToSqr(current.position) > 1e-12
                    || Math.abs(yaw - current.yaw) > 1e-4f) return this;
            var original = new SlotSpec(name, current.position, current.yaw, size, load, allow, deny, install, remove, current.sizeRange);
            return original.equals(current)
                ? new SlotSpec(name, position, yaw, size, load, allow, deny, install, remove, current.sizeRange) : this;
        }

        public boolean accepts(ResourceLocation id, ModuleDefinition def) {
            return def != null && sizeRange.contains(def.mountSize) && def.weight <= load && allow.stream().anyMatch(s -> matches(s, id, def))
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
            Codec.intRange(0, 6).optionalFieldOf("layout_version", 0).forGetter(WheelchairAssembly::layoutVersion),
            Codec.intRange(1,Integer.MAX_VALUE).optionalFieldOf("slot_limit",DEFAULT_SLOT_LIMIT).forGetter(WheelchairAssembly::slotLimit)
        ).apply(i, WheelchairAssembly::new));
    }
}
