package org.agmas.noellesroles.wheelchair;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.ModDataComponentTypes;
import org.agmas.noellesroles.Noellesroles;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Supplier;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;

import static org.agmas.noellesroles.wheelchair.ChairData.*;

/**
 * 与实体解耦的轮椅装配树状态，供实体车体与背包轮椅物品共用同一套拆装/承重/挂点变换规则。
 */
public final class ChairAssemblyState {
    /**
     * 创造模式装配树的保护上限。普通模式仍受底盘 slot_limit 约束，
     * 创造模式允许编程出近乎无限的挂点和模块组合，同时避免无界数据导致服务端失控。
     */
    public static final int CREATIVE_MAX_SLOTS = 1_000_000;

    public final Map<String, SlotSpec> slots;
    public final Map<String, ModuleInstance> modules;
    private final Supplier<ChairFrame> frameSupplier;
    private final @Nullable Consumer<String> onChanged;
    private final @Nullable Runnable onSeatCheck;
    private int slotLimit;
    private int revision;

    public ChairAssemblyState(Map<String, SlotSpec> slots, Map<String, ModuleInstance> modules,
                              Supplier<ChairFrame> frameSupplier,
                              @Nullable Consumer<String> onChanged,
                              @Nullable Runnable onSeatCheck) {
        this.slots = slots;
        this.modules = modules;
        this.frameSupplier = frameSupplier;
        this.onChanged = onChanged;
        this.onSeatCheck = onSeatCheck;
        this.slotLimit = WheelchairAssembly.DEFAULT_SLOT_LIMIT;
    }

    public static ChairAssemblyState fromStack(ItemStack stack) {
        var frame = stack.getItem() instanceof ModularChairItem item ? item.frame() : ChairFrame.STANDARD;
        var state = new ChairAssemblyState(new TreeMap<>(), new TreeMap<>(), () -> frame, null, null);
        WheelchairAssembly assembly = stack.getOrDefault(ModDataComponentTypes.CHAIR_ASSEMBLY,
                frame.template());
        if (assembly != null) {
            state.restore(assembly);
        }
        return state;
    }

    public void writeToStack(ItemStack stack) {
        stack.set(ModDataComponentTypes.CHAIR_ASSEMBLY, assembly());
    }

    public ChairFrame frame() {
        return frameSupplier.get();
    }

    public int slotLimit() {
        return slotLimit;
    }

    public void setSlotLimit(int limit) {
        if (limit < 1 || limit > CREATIVE_MAX_SLOTS || limit < slots.size()) {
            throw new IllegalArgumentException();
        }
        slotLimit = limit;
        revision++;
    }

    public int revision() {
        return revision;
    }

    public void bumpRevision() {
        revision++;
    }

    private void notifyChanged(String id) {
        revision++;
        if (onChanged != null) {
            onChanged.accept(id);
        }
    }

    public static String parent(String path) {
        int separator = path.lastIndexOf('/');
        return separator < 0 ? "" : path.substring(0, separator);
    }

    public static boolean below(String path, String root) {
        return path.startsWith(root + "/");
    }

    public static String behavior(ModuleInstance module) {
        var def = ChairCatalog.INSTANCE.definitions.get(module.type());
        return def == null ? "" : def.behavior();
    }

    public boolean hasChildren(String path) {
        return modules.keySet().stream().anyMatch(key -> below(key, path));
    }

    public boolean hasSeat() {
        return modules.values().stream().anyMatch(module -> behavior(module).equals("seat"));
    }

    public long weight(String path) {
        return modules.entrySet().stream()
                .filter(e -> e.getKey().equals(path) || below(e.getKey(), path))
                .map(e -> ChairCatalog.INSTANCE.definitions.get(e.getValue().type()))
                .mapToLong(def -> def == null ? 1001 : def.weight())
                .sum();
    }

    public static SlotSpec transform(SlotSpec child, SlotSpec before, SlotSpec after, boolean inherit) {
        float turn = after.yaw() - before.yaw();
        var point = child.position().subtract(before.position()).yRot((float) Math.toRadians(-turn)).add(after.position());
        return new SlotSpec(
                child.name(),
                point,
                Mth.wrapDegrees(child.yaw() + turn),
                child.size(),
                child.load(),
                inherit ? after.allow() : child.allow(),
                inherit ? after.deny() : child.deny(),
                child.install(),
                child.remove(),
                child.sizeRange());
    }

    public static SlotSpec atMount(SlotSpec child, SlotSpec mount, boolean inherit) {
        var origin = new SlotSpec("", Vec3.ZERO, 0, mount.size(), mount.load(),
                mount.allow(), mount.deny(), mount.install(), mount.remove());
        return transform(child, origin, mount, inherit);
    }

    public SlotSpec oriented(String id) {
        var s = slots.get(id);
        var m = modules.get(id);
        return new SlotSpec(
                s.name(),
                s.position(),
                Mth.wrapDegrees(s.yaw() + m.rotation()),
                s.size(),
                s.load(),
                s.allow(),
                s.deny(),
                s.install(),
                s.remove(),
                s.sizeRange());
    }

    public void rotate(String id, float angle) {
        var before = oriented(id);
        modules.put(id, modules.get(id).rotate(angle));
        var after = oriented(id);
        for (String key : slots.keySet()) {
            if (below(key, id)) {
                slots.put(key, transform(slots.get(key), before, after, false));
                notifyChanged(key);
            }
        }
        notifyChanged(id);
    }

    public void createChildren(String id, ModuleDefinition def) {
        var mount = oriented(id);
        modules.get(id).layout(def).attachSlots(slots, id + "/", child -> atMount(child, mount, def.inheritRules()));
    }

    public boolean canInstall(String id, ResourceLocation type) {
        return canInstall(id, new ModuleInstance(type, 0, false, List.of()), false);
    }

    public boolean canInstall(String id, ModuleInstance module) {
        return canInstall(id, module, false);
    }

    public boolean canInstall(String id, ModuleInstance module, boolean ignoreRules) {
        return canInstall(id, module, ignoreRules, false);
    }

    // 创造编辑的额度随装配保存，普通玩家扩建时仍受当前底盘模板约束。
    boolean canInstall(String id, ModuleInstance module, boolean ignoreRules, boolean creative) {
        var type = module.type();
        var mount = slots.get(id);
        var def = ChairCatalog.INSTANCE.definitions.get(type);
        if (mount == null || def == null || hasChildren(id)) {
            return false;
        }
        if (!ignoreRules && !mount.accepts(type, def)) {
            return false;
        }
        long oldSlots = slots.keySet().stream().filter(k -> below(k, id)).count();
        var children = module.layout(def).slots();
        if (children.keySet().stream().anyMatch(k -> !k.matches("[a-z0-9_-]+") || id.length() + 1 + k.length() > 48)) {
            return false;
        }
        long needed = slots.size() - oldSlots + children.size();
        int limit = ignoreRules ? CREATIVE_MAX_SLOTS : slotLimit;
        if (!creative && !ignoreRules) {
            var template = frame().template();
            limit = Math.min(limit, template == null ? WheelchairAssembly.DEFAULT_SLOT_LIMIT : template.slotLimit());
        }
        if (needed > limit) {
            return false;
        }
        if (!ignoreRules) {
            long delta = def.weight() - weight(id);
            for (String key = parent(id); !key.isEmpty(); key = parent(key)) {
                if (weight(key) + delta > slots.get(key).load()) {
                    return false;
                }
            }
        }
        return true;
    }

    public ModuleInstance detached(String id) {
        var module = modules.get(id);
        var mount = oriented(id);
        var origin = new SlotSpec("", Vec3.ZERO, 0, mount.size(), mount.load(),
                mount.allow(), mount.deny(), mount.install(), mount.remove());
        var local = new TreeMap<String, SlotSpec>();
        slots.forEach((key, spec) -> {
            if (parent(key).equals(id)) {
                local.put(key.substring(id.length() + 1), transform(spec, mount, origin, false));
            }
        });
        return module.withMounts(local);
    }

    public ItemStack copyTree(String id) {
        var stack = ChairModuleItem.stack(detached(id));
        var children = new TreeMap<String, ModuleInstance>();
        for (String key : modules.keySet()) {
            if (below(key, id)) {
                children.put(key.substring(id.length() + 1), detached(key));
            }
        }
        if (!children.isEmpty()) {
            stack.set(ModDataComponentTypes.CHAIR_ASSEMBLY, new WheelchairAssembly(Map.of(), children, 2));
        }
        return stack;
    }

    public ItemStack removeTree(String id) {
        var stack = ChairModuleItem.stack(detached(id));
        var children = new TreeMap<String, ModuleInstance>();
        for (String key : modules.keySet()) {
            if (below(key, id)) {
                children.put(key.substring(id.length() + 1), detached(key));
            }
        }
        if (!children.isEmpty()) {
            stack.set(ModDataComponentTypes.CHAIR_ASSEMBLY, new WheelchairAssembly(Map.of(), children, 2));
            modules.keySet().removeIf(key -> below(key, id));
        }
        replaceModule(id, null, false);
        return stack;
    }

    public void removeTreeSilent(String id) {
        if (!modules.containsKey(id)) {
            return;
        }
        List<String> descendants = new ArrayList<>();
        for (String key : modules.keySet()) {
            if (below(key, id)) {
                descendants.add(key);
            }
        }
        for (String key : descendants) {
            modules.remove(key);
            notifyChanged(key);
        }
        for (String key : List.copyOf(slots.keySet())) {
            if (below(key, id)) {
                slots.remove(key);
                notifyChanged(key);
            }
        }
        modules.remove(id);
        notifyChanged(id);
        if (onSeatCheck != null) {
            onSeatCheck.run();
        }
    }

    public boolean installTree(String id, ModuleInstance root, ItemStack stack, boolean ignoreRules) {
        return installTree(id, root, stack, ignoreRules, false);
    }

    boolean installTree(String id, ModuleInstance root, ItemStack stack, boolean ignoreRules, boolean creative) {
        var tree = stack.get(ModDataComponentTypes.CHAIR_ASSEMBLY);
        var pending = new TreeMap<String, ModuleInstance>();
        pending.put(id, root);
        if (tree != null) {
            if (!ignoreRules && tree.modules().size() >= slotLimit) {
                return false;
            }
            if (ignoreRules && slots.size() + tree.modules().size() > CREATIVE_MAX_SLOTS) {
                return false;
            }
            tree.modules().forEach((key, value) -> pending.put(id + "/" + key, value));
        }
        var previousSlots = new TreeMap<>(slots);
        var previousModules = new TreeMap<>(modules);
        for (var entry : pending.entrySet()) {
            String key = entry.getKey();
            var module = entry.getValue();
            if (modules.containsKey(key) || !canInstall(key, module, ignoreRules, creative)) {
                slots.clear();
                slots.putAll(previousSlots);
                modules.clear();
                modules.putAll(previousModules);
                return false;
            }
            modules.put(key, module);
            createChildren(key, ChairCatalog.INSTANCE.definitions.get(module.type()));
        }
        if (ignoreRules && slots.size() > slotLimit) {
            slotLimit = Math.min(CREATIVE_MAX_SLOTS, slots.size());
        }
        pending.keySet().forEach(this::notifyChanged);
        return true;
    }

    public void replaceModule(String id, @Nullable ModuleInstance next, boolean ignoreRules) {
        if (hasChildren(id) || (next != null && !canInstall(id, next, ignoreRules, true))) {
            throw new IllegalArgumentException();
        }
        for (String key : List.copyOf(slots.keySet())) {
            if (below(key, id)) {
                slots.remove(key);
                notifyChanged(key);
            }
        }
        if (next == null) {
            modules.remove(id);
        } else {
            modules.put(id, next);
            createChildren(id, ChairCatalog.INSTANCE.definitions.get(next.type()));
            if (ignoreRules && slots.size() > slotLimit) {
                slotLimit = Math.min(CREATIVE_MAX_SLOTS, slots.size());
            }
        }
        notifyChanged(id);
        if (onSeatCheck != null) {
            onSeatCheck.run();
        }
    }

    public void updateSlot(String id, SlotSpec spec, boolean ignoreRules) {
        String ownerId = parent(id);
        if (!ownerId.isEmpty()) {
            var owner = modules.get(ownerId);
            if (owner == null) {
                throw new IllegalArgumentException();
            }
            var definition = ChairCatalog.INSTANCE.definitions.get(owner.type());
            if (!ignoreRules && definition != null && definition.inheritRules()) {
                var mount = slots.get(ownerId);
                spec = new SlotSpec(spec.name(), spec.position(), spec.yaw(), spec.size(), spec.load(),
                        mount.allow(), mount.deny(), spec.install(), spec.remove(), spec.sizeRange());
            }
        }
        if (!ignoreRules && weight(id) > spec.load()) {
            throw new IllegalArgumentException();
        }
        var previous = slots.get(id);
        if (previous != null) {
            var replacements = new TreeMap<String, SlotSpec>();
            replacements.put(id, spec);
            for (String key : slots.keySet()) {
                if (below(key, id)) {
                    String owner = parent(key);
                    var def = ChairCatalog.INSTANCE.definitions.get(modules.get(owner).type());
                    var child = transform(slots.get(key), slots.get(owner), replacements.get(owner),
                            !ignoreRules && def != null && def.inheritRules());
                    var attached = modules.get(key);
                    if (!ignoreRules && attached != null
                            && !child.accepts(attached.type(), ChairCatalog.INSTANCE.definitions.get(attached.type()))) {
                        throw new IllegalArgumentException();
                    }
                    replacements.put(key, child);
                }
            }
            replacements.forEach((key, value) -> {
                slots.put(key, value);
                notifyChanged(key);
            });
        } else {
            slots.put(id, spec);
            notifyChanged(id);
        }
    }

    public void restore(WheelchairAssembly assembly) {
        revision++;
        slots.clear();
        assembly.attachSlots(slots, "", UnaryOperator.identity());
        modules.clear();
        modules.putAll(assembly.modules());
        if (assembly.layoutVersion() == 0) {
            if (assembly != ChairCatalog.INSTANCE.chassis && !slots.containsKey("body")
                    && ChairCatalog.INSTANCE.chassis != null
                    && ChairCatalog.INSTANCE.chassis.slots().containsKey("body")) {
                slots.put("body", ChairCatalog.INSTANCE.chassis.slots().get("body"));
                modules.put("body", new ModuleInstance(Noellesroles.id("seat"), 0, false, List.of()));
            }
            for (var entry : new TreeMap<>(modules).entrySet()) {
                var def = ChairCatalog.INSTANCE.definitions.get(entry.getValue().type());
                if (def != null && slots.containsKey(entry.getKey())) {
                    createChildren(entry.getKey(), def);
                }
            }
            if (modules.containsKey("body") && behavior(modules.get("body")).equals("seat")) {
                for (String side : List.of("left", "right")) {
                    if (slots.containsKey(side)) {
                        slots.put("body/" + side, slots.remove(side));
                        if (modules.containsKey(side)) {
                            modules.put("body/" + side, modules.remove(side));
                        }
                    }
                }
            }
        }
        if (assembly.layoutVersion() < 2 && slots.containsKey("rear")) {
            migrateRearMount(assembly.layoutVersion() == 0);
        }
        if (assembly.layoutVersion() < 3) {
            // 仅升级旧版原厂轴承槽，保留玩家自定义挂点。
            var template = frame().template();
            if (template != null) {
                for (String id : List.of("axle", "front_axle", "rear_axle")) {
                    var slot = slots.get(id);
                    var current = template.slots().get(id);
                    if (slot == null || current == null || !slot.allow().equals(List.of("#bearing"))
                            || !current.allow().equals(List.of("#bearing", "#wheel"))) continue;
                    var upgraded = new SlotSpec(slot.name(), slot.position(), slot.yaw(), slot.size(), slot.load(),
                        current.allow(), slot.deny(), slot.install(), slot.remove(), slot.sizeRange());
                    if (current.equals(upgraded)) slots.put(id, current);
                }
            }
        }
        if (assembly.layoutVersion() < 4) {
            modules.forEach((id, module) -> {
                var def = ChairCatalog.INSTANCE.definitions.get(module.type());
                if (def == null || def.slots().isEmpty() || !slots.containsKey(id)) return;
                var mount = oriented(id);
                def.slots().forEach((key, child) -> slots.computeIfPresent(id + "/" + key,
                    (path, slot) -> slot.upgradeRange(module.type(), atMount(child, mount, def.inheritRules()))));
            });
        }
        if (assembly.layoutVersion() < 6) {
            modules.forEach((id, module) -> {
                var def = ChairCatalog.INSTANCE.definitions.get(module.type());
                if (def == null || !slots.containsKey(id) || !def.behavior().equals("vehicle_body")) return;
                if (assembly.layoutVersion() < 5) {
                    var mount = oriented(id);
                    module.addBodyMounts(def, (key, child) ->
                        slots.putIfAbsent(id + "/" + key, atMount(child, mount, def.inheritRules())));
                }
                module.upgradeNose(def, slots, id + "/nose");
            });
        }
        slotLimit = Math.max(assembly.slotLimit(), slots.size());
        var body = slots.get("body");
        if (frame() == ChairFrame.STANDARD && body != null && body.allow().equals(List.of("#body"))) {
            slots.put("body", new SlotSpec("seat_mount", body.position(), body.yaw(), body.size(), body.load(),
                    List.of("#seat"), body.deny(), body.install(), body.remove(), body.sizeRange()));
        }
        // 只替换与原厂座位槽完全相同的旧挂点，保留自定义承重、尺寸和过滤规则。
        var template = frame().template();
        var standard = template == null ? null : template.slots().get("body");
        if (frame() == ChairFrame.STANDARD && standard != null && standard.allow().equals(List.of("#seat", "#vehicle_body"))) {
            var old = new SlotSpec(standard.name(), standard.position(), standard.yaw(), standard.size(), standard.load(),
                    List.of("#seat"), standard.deny(), standard.install(), standard.remove(), standard.sizeRange());
            if (old.equals(slots.get("body"))) slots.put("body", standard);
        }
    }

    private void migrateRearMount(boolean expandedTemplate) {
        var seat = modules.get("body");
        if (seat == null || !behavior(seat).equals("seat")) {
            if (!modules.containsKey("rear")) {
                slots.remove("rear");
            }
            return;
        }
        if ((!expandedTemplate && slots.containsKey("body/rear")) || modules.containsKey("body/rear")
                || hasChildren("body/rear") || weight("body") + weight("rear") > slots.get("body").load()) {
            return;
        }
        for (String old : List.copyOf(slots.keySet())) {
            if (!old.equals("rear") && !below(old, "rear")) {
                continue;
            }
            slots.put("body/" + old, slots.remove(old));
            if (modules.containsKey(old)) {
                modules.put("body/" + old, modules.remove(old));
            }
        }
    }

    public WheelchairAssembly assembly() {
        return new WheelchairAssembly(slots, modules, 6, slotLimit);
    }
}
