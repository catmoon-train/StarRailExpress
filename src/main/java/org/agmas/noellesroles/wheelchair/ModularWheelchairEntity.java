package org.agmas.noellesroles.wheelchair;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.network.syncher.*;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.level.Level;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import org.agmas.noellesroles.ModDataComponentTypes;
import org.agmas.noellesroles.content.entity.WheelchairEntity;
import org.agmas.noellesroles.init.*;
import java.util.*;
import static org.agmas.noellesroles.wheelchair.ChairData.*;
import static org.agmas.noellesroles.wheelchair.ModuleInteractionCondition.*;

public final class ModularWheelchairEntity extends WheelchairEntity {
    final Map<String, SlotSpec> slots = new TreeMap<>();
    final Map<String, ModuleInstance> modules = new TreeMap<>();
    private final Map<String, WheelchairModuleEntity> parts = new HashMap<>();
    private final Map<String, Work> work = new HashMap<>();
    int revision;
    private static final EntityDataAccessor<Integer> GROUNDED_TRACKS = SynchedEntityData.defineId(ModularWheelchairEntity.class, EntityDataSerializers.INT);
    /** 不可跳跃地图下的步高上限：低于一格，履带可以提供提升但不能直接越过一格高。 */
    private static final float NO_JUMP_MAX_UP_STEP = 0.9F;
    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(RIDER_ANCHOR,new org.joml.Vector3f(0,.3f,0));
        builder.define(GROUNDED_TRACKS, 0); builder.define(LEFT, 0f); builder.define(RIGHT, 0f);
    }
    @Override public float maxUpStep() {
        float step = super.maxUpStep() + (onGround() ? entityData.get(GROUNDED_TRACKS) * .5f : 0);
        var game = SREGameWorldComponent.KEY.maybeGet(level()).orElse(null);
        if (game == null || !game.isJumpAvailable()) {
            step = Math.min(step, NO_JUMP_MAX_UP_STEP);
        }
        return step;
    }
    private static final EntityDataAccessor<Float> LEFT = SynchedEntityData.defineId(ModularWheelchairEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> RIGHT = SynchedEntityData.defineId(ModularWheelchairEntity.class, EntityDataSerializers.FLOAT);
    @Override protected float getRiddenSpeed(Player player) {
        return super.getRiddenSpeed(player) * (entityData.get(LEFT) + entityData.get(RIGHT)) * .5f;
    }
    @Override protected void tickRidden(Player player, net.minecraft.world.phys.Vec3 input) {
        super.tickRidden(player,input);
        float turn = (entityData.get(LEFT) - entityData.get(RIGHT)) * player.zza * 4f;
        setYRot(getYRot() + turn);
        yBodyRot = yHeadRot = getYRot();
    }
    private boolean initialized;
    private record Work(Context ctx, ModuleInteractionCondition condition, ItemStack held, boolean installing, int start) {}

    public ModularWheelchairEntity(EntityType<? extends Mob> type, Level level) { super(type, level); }
    @Override public boolean usesDurability() { return false; }

    @Override protected boolean canAddPassenger(Entity passenger) {
        return (level().isClientSide || hasSeat()) && super.canAddPassenger(passenger);
    }

    private static final EntityDataAccessor<org.joml.Vector3f> RIDER_ANCHOR =
        SynchedEntityData.defineId(ModularWheelchairEntity.class, EntityDataSerializers.VECTOR3);
    @Override protected void positionRider(Entity passenger, MoveFunction move) {
        if (!hasPassenger(passenger)) return;
        var anchor = new net.minecraft.world.phys.Vec3(entityData.get(RIDER_ANCHOR));
        var pos = WheelchairModuleEntity.worldAnchor(position(),getYRot(),anchor);
        move.accept(passenger,pos.x,pos.y - .5,pos.z);
    }

    private boolean hasSeat() {
        return modules.values().stream().anyMatch(module -> behavior(module).equals("seat"));
    }

    private static String parent(String path) {
        int separator = path.lastIndexOf('/');
        return separator < 0 ? "" : path.substring(0, separator);
    }

    private static boolean below(String path, String root) { return path.startsWith(root + "/"); }

    boolean hasChildren(String path) {
        return modules.keySet().stream().anyMatch(key -> below(key, path));
    }

    int weight(String path) {
        return modules.entrySet().stream().filter(e -> e.getKey().equals(path) || below(e.getKey(), path))
            .map(e -> ChairCatalog.INSTANCE.definitions.get(e.getValue().type()))
            .mapToInt(def -> def == null ? 1001 : def.weight()).sum();
    }

    private static SlotSpec transform(SlotSpec child, SlotSpec before, SlotSpec after, boolean inherit) {
        float turn = after.yaw() - before.yaw();
        var point = child.position().subtract(before.position()).yRot((float)Math.toRadians(-turn)).add(after.position());
        return new SlotSpec(child.name(), point, net.minecraft.util.Mth.wrapDegrees(child.yaw() + turn),
            child.size(), child.load(), inherit ? after.allow() : child.allow(), inherit ? after.deny() : child.deny(),
            child.install(), child.remove());
    }

    static SlotSpec atMount(SlotSpec child, SlotSpec mount, boolean inherit) {
        var origin = new SlotSpec("", net.minecraft.world.phys.Vec3.ZERO, 0, mount.size(), mount.load(),
            mount.allow(), mount.deny(), mount.install(), mount.remove());
        return transform(child,origin,mount,inherit);
    }

    private void createChildren(String id, ModuleDefinition def) {
        var mount = slots.get(id);
        modules.get(id).layout(def).attachSlots(slots,id + "/",child -> atMount(child,mount,def.inheritRules()));
    }

    boolean canInstall(String id, net.minecraft.resources.ResourceLocation type) {
        return canInstall(id,new ModuleInstance(type,0,false,List.of()));
    }

    private boolean canInstall(String id, ModuleInstance module) {
        var type = module.type();
        var mount = slots.get(id);
        var def = ChairCatalog.INSTANCE.definitions.get(type);
        if (mount == null || !mount.accepts(type, def) || hasChildren(id)) return false;
        long oldSlots = slots.keySet().stream().filter(k -> below(k,id)).count();
        var children = module.layout(def).slots();
        if (slots.size() - oldSlots + children.size() > 32 ||
            children.keySet().stream().anyMatch(k -> !k.matches("[a-z0-9_-]+") || id.length()+1+k.length()>48)) return false;
        int delta = def.weight() - weight(id);
        for (String key = parent(id); !key.isEmpty(); key = parent(key))
            if (weight(key) + delta > slots.get(key).load()) return false;
        return true;
    }

    ModuleInstance detached(String id) {
        var module = modules.get(id);
        var mount = slots.get(id);
        var origin = new SlotSpec("", net.minecraft.world.phys.Vec3.ZERO, 0, mount.size(), mount.load(),
            mount.allow(), mount.deny(), mount.install(), mount.remove());
        var local = new TreeMap<String,SlotSpec>();
        slots.forEach((key,spec) -> {
            if (parent(key).equals(id)) local.put(key.substring(id.length()+1),transform(spec,mount,origin,false));
        });
        return module.withMounts(local);
    }

    void replaceModule(String id, ModuleInstance next) {
        if (hasChildren(id) || next != null && !canInstall(id,next)) throw new IllegalArgumentException();
        for (String key : List.copyOf(slots.keySet())) if (below(key,id)) {
            slots.remove(key);
            changed(key);
        }
        if (next == null) modules.remove(id);
        else {
            modules.put(id,next);
            createChildren(id, ChairCatalog.INSTANCE.definitions.get(next.type()));
        }
        changed(id);
        if (!hasSeat()) ejectPassengers();
    }

    void updateSlot(String id, SlotSpec spec) {
        String ownerId = parent(id);
        if (!ownerId.isEmpty()) {
            var owner = modules.get(ownerId);
            if (owner == null) throw new IllegalArgumentException();
            var definition = ChairCatalog.INSTANCE.definitions.get(owner.type());
            if (definition != null && definition.inheritRules()) {
                var mount = slots.get(ownerId);
                spec = new SlotSpec(spec.name(),spec.position(),spec.yaw(),spec.size(),spec.load(),
                    mount.allow(),mount.deny(),spec.install(),spec.remove());
            }
        }
        if (weight(id) > spec.load()) throw new IllegalArgumentException();
        var previous = slots.get(id);
        if (previous != null) {
            var replacements = new TreeMap<String, SlotSpec>();
            replacements.put(id,spec);
            for (String key : slots.keySet()) if (below(key,id)) {
                String owner = parent(key);
                var def = ChairCatalog.INSTANCE.definitions.get(modules.get(owner).type());
                var child = transform(slots.get(key), slots.get(owner), replacements.get(owner), def != null && def.inheritRules());
                var attached = modules.get(key);
                if (attached != null && !child.accepts(attached.type(), ChairCatalog.INSTANCE.definitions.get(attached.type())))
                    throw new IllegalArgumentException();
                replacements.put(key, child);
            }
            replacements.forEach((key,value) -> { slots.put(key,value); changed(key); });
        } else slots.put(id,spec);
    }

    void restore(WheelchairAssembly assembly) {
        clearAttachments();
        revision++;
        slots.clear();
        assembly.attachSlots(slots,"",java.util.function.UnaryOperator.identity());
        modules.clear(); modules.putAll(assembly.modules());
        if (assembly.layoutVersion() == 0) {
            // Legacy chairs had an integral seat. Preserve their wheels and custom attachments.
            if (assembly != ChairCatalog.INSTANCE.chassis && !slots.containsKey("body") && ChairCatalog.INSTANCE.chassis.slots().containsKey("body")) {
                slots.put("body", ChairCatalog.INSTANCE.chassis.slots().get("body"));
                modules.put("body", new ModuleInstance(org.agmas.noellesroles.Noellesroles.id("seat"),0,false,List.of()));
            }
            for (var entry : new TreeMap<>(modules).entrySet()) {
                var def = ChairCatalog.INSTANCE.definitions.get(entry.getValue().type());
                if (def != null && slots.containsKey(entry.getKey())) createChildren(entry.getKey(), def);
            }
            if (modules.containsKey("body") && behavior(modules.get("body")).equals("seat")) {
                for (String side : List.of("left","right")) if (slots.containsKey(side)) {
                    slots.put("body/"+side,slots.remove(side));
                    if (modules.containsKey(side)) modules.put("body/"+side,modules.remove(side));
                }
            }
        }
        if (assembly.layoutVersion() < 2 && slots.containsKey("rear")) migrateRearMount(assembly.layoutVersion() == 0);
        initialized = true;
    }
    private void migrateRearMount(boolean expandedTemplate) {
        var seat = modules.get("body");
        if (seat == null || !behavior(seat).equals("seat")) {
            // Keep occupied legacy racks accessible until the owner removes their contents.
            if (!modules.containsKey("rear")) slots.remove("rear");
            return;
        }
        if ((!expandedTemplate && slots.containsKey("body/rear")) || modules.containsKey("body/rear") || hasChildren("body/rear")
            || weight("body") + weight("rear") > slots.get("body").load()) return;
        // Stored mount coordinates are chassis-relative, including those of nested docks.
        for (String old : List.copyOf(slots.keySet())) {
            if (!old.equals("rear") && !below(old,"rear")) continue;
            slots.put("body/" + old, slots.remove(old));
            if (modules.containsKey(old)) modules.put("body/" + old, modules.remove(old));
        }
    }

    WheelchairAssembly assembly() { return new WheelchairAssembly(slots, modules, 2); }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (initialized) tag.put("Assembly", WheelchairAssembly.CODEC.encodeStart(registryAccess().createSerializationContext(NbtOps.INSTANCE), assembly()).getOrThrow());
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("Assembly")) restore(WheelchairAssembly.CODEC.parse(registryAccess().createSerializationContext(NbtOps.INSTANCE), tag.get("Assembly")).getOrThrow());
    }
    @Override public void tick() {
        super.tick();
        yBodyRotO = yRotO;
        yBodyRot = getYRot();
        if (level().isClientSide || isRemoved()) return;
        if (!initialized) restore(ChairCatalog.INSTANCE.chassis);
        float left = 0, right = 0;
        int grounded = 0;
        int motors = 0;
        boolean powered = battery() != null;
        for (var entry : slots.entrySet()) {
            String id = entry.getKey();
            var part = parts.get(id);
            if (part == null || part.isRemoved()) {
                part = ModEntities.CHAIR_MODULE.create(level());
                if (part == null) continue;
                part.update(this, id, entry.getValue(), modules.get(id));
                if (level().addFreshEntity(part)) parts.put(id, part);
            } else part.update(this, id, entry.getValue(), modules.get(id));
            var module = modules.get(id);
            var def = module == null ? null : ChairCatalog.INSTANCE.definitions.get(module.type());
            if (def == null) continue;
            if (powered && module.enabled() && def.behavior().equals("motor")) motors++;
            if (!(def.behavior().equals("track") || def.behavior().equals("wheel"))) continue;
            var box = part.getBoundingBox();
            var contact = new AABB(box.minX, box.minY-.065, box.minZ, box.maxX, box.minY+.01, box.maxZ);
            if (!level().getBlockCollisions(this,contact).iterator().hasNext()) continue;
            if (entry.getValue().position().x > 0) left = Math.max(left, def.speed());
            if (entry.getValue().position().x < 0) right = Math.max(right, def.speed());
            if (def.behavior().equals("track")) grounded++;
        }
        if (motors > 0 && tickCount % 20 == 0)
            level().playSound(null, blockPosition(), net.minecraft.sounds.SoundEvents.BEACON_AMBIENT,
                net.minecraft.sounds.SoundSource.BLOCKS, .15f, 1.5f);
        float multiplier = 1 + motors * .25f;
        entityData.set(LEFT,left * multiplier); entityData.set(RIGHT,right * multiplier);
        entityData.set(GROUNDED_TRACKS, grounded);
        for (var job : List.copyOf(work.values())) advance(job, null);
        if (tickCount % 20 == 0) {
            for (String id : modules.keySet()) {
                var module = modules.get(id);
                if (module.enabled() && (behavior(module).equals("lamp") || behavior(module).equals("motor"))) {
                    var power = battery();
                    if (power == null) modules.put(id, module.enabled(false));
                    else modules.put(power, modules.get(power).charge(modules.get(power).charge() - 1));
                }
            }
        }
    }
    private static String behavior(ModuleInstance module) {
        var def = ChairCatalog.INSTANCE.definitions.get(module.type());
        return def == null ? "" : def.behavior();
    }
    boolean hasPoweredMotor() {
        return battery() != null && modules.values().stream().anyMatch(m -> m.enabled() && behavior(m).equals("motor"));
    }
    private String battery() {
        for (var e : modules.entrySet())
            if (behavior(e.getValue()).equals("battery") && e.getValue().charge() > 0) return e.getKey();
        return null;
    }
    static void tell(Player p, String key, Object... args) { p.displayClientMessage(Component.translatable("chair." + key, args), true); }
    private static void give(Player p, ItemStack stack) {
        p.getInventory().placeItemBackInInventory(stack);
    }

    @Override public void addPassenger(Entity passenger) {
        super.addPassenger(passenger);
        if (passenger instanceof ServerPlayer player) ChairCannon.endAim(player);
    }

    @Override public void removePassenger(Entity passenger) {
        super.removePassenger(passenger);
        if (passenger instanceof ServerPlayer player) ChairCannon.endAim(player);
    }

    @Override public InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (player.isSpectator() || hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        if (level().isClientSide) return InteractionResult.SUCCESS;
        var eye = player.getEyePosition();
        var end = eye.add(player.getLookAngle().scale(player.entityInteractionRange()));
        var targeted = parts.values().stream().filter(part -> part.getBoundingBox().clip(eye,end).isPresent())
            .min(Comparator.comparingDouble(part -> eye.distanceToSqr(part.getBoundingBox().clip(eye,end).orElseThrow())));
        if (targeted.isPresent() && player instanceof ServerPlayer serverPlayer) {
            interactSlot(serverPlayer,targeted.get(),hand);
            return InteractionResult.CONSUME;
        }
        if (player.isShiftKeyDown() && getPassengers().isEmpty()) {
            var stack = new ItemStack(ModItems.MODULAR_CHAIR);
            stack.set(ModDataComponentTypes.CHAIR_ASSEMBLY, assembly());
            give(player, stack); discard();
        }
        return InteractionResult.CONSUME;
    }

    void interactSlot(ServerPlayer p, WheelchairModuleEntity part, InteractionHand hand) {
        String id = part.slot();
        var spec = slots.get(id);
        if (parts.get(id) != part || spec == null || !canOperate(p, part)) return;
        if (work.containsKey(id)) { tell(p, "busy"); return; }
        var held = p.getItemInHand(hand);
        var installed = modules.get(id);
        boolean installing = installed == null;
        if (!installing && p.isShiftKeyDown() && hasChildren(id)) { tell(p,"children"); return; }
        if (!installing && !p.isShiftKeyDown()) { useModule(p, id, installed, held); return; }
        if (installing) {
            var module = held.get(ModDataComponentTypes.CHAIR_MODULE);
            if (module == null || !canInstall(id,module)) {
                var definition = module == null ? null : ChairCatalog.INSTANCE.definitions.get(module.type());
                if (definition != null && definition.weight() > spec.load()) tell(p, "overweight", definition.weight(), spec.load());
                else tell(p, "incompatible", spec.name());
                return;
            }
        }
        var gate = installing ? spec.install() : spec.remove();
        if (!p.isCreative() && !toolMatches(p, gate, installing)) { tell(p, "tool", gate.tool().map(Object::toString).orElse("")); return; }
        if (!installing && gate.tool().isEmpty() && !held.isEmpty()) { tell(p, "empty_hand"); return; }
        var condition = ModuleInteractionCondition.Registry.find(gate.condition());
        if (condition == null) { tell(p, "invalid"); return; }
        var ctx = new Context(p, this, id, hand, gate);
        var job = new Work(ctx, condition, held.copy(), installing, tickCount);
        work.put(id, job);
        advance(job, p.isCreative() ? Result.COMPLETE : condition.begin(ctx));
    }
    private boolean canOperate(ServerPlayer p, Entity part) {
        return p.isAlive() && !p.hasDisconnected() && p.level() == level() && !p.isSpectator()
            && p.canInteractWithEntity(part, 0) && p.hasLineOfSight(part);
    }
    private boolean toolMatches(ServerPlayer p, Gate gate, boolean install) {
        return gate.tool().map(id -> BuiltInRegistries.ITEM.getKey(p.getItemInHand(install ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND).getItem()).equals(id)).orElse(true);
    }
    public void conditionInput(ServerPlayer player, String slot, String input) {
        var job = work.get(slot);
        if (job != null && job.ctx.player() == player) advance(job, job.condition.input(job.ctx, input));
    }
    private void advance(Work job, Result result) {
        var ctx = job.ctx;
        String id = ctx.slot();
        var held = ctx.player().getItemInHand(ctx.hand());
        var part = parts.get(id);
        if (part == null || !canOperate(ctx.player(), part) || !ItemStack.matches(held, job.held)
            || (!ctx.player().isCreative() && !toolMatches(ctx.player(), ctx.gate(), job.installing))) result = Result.CANCEL;
        int elapsed = tickCount - job.start;
        if (result == null) result = job.condition.tick(ctx, elapsed);
        if (result == Result.WAIT) {
            if (elapsed % 5 == 0) {
                int percent = Math.min(100, 100 * elapsed / Math.max(1, ctx.gate().ticks()));
                int filled = percent / 10;
                tell(ctx.player(), "progress", "▰".repeat(filled) + "▱".repeat(10 - filled), percent);
            }
            return;
        }
        work.remove(id);
        if (result == Result.CANCEL) { job.condition.cancel(ctx); return; }
        if (job.installing) {
            var module = held.get(ModDataComponentTypes.CHAIR_MODULE);
            if (module == null || modules.containsKey(id) || !canInstall(id,module)) return;
            replaceModule(id, module); held.consume(1, ctx.player());
        } else {
            if (hasChildren(id)) { tell(ctx.player(),"children"); return; }
            var module = detached(id);
            replaceModule(id,null);
            if (module != null) give(ctx.player(), ChairModuleItem.stack(module));
        }
        revision++;
        tell(ctx.player(), "done");
    }
    boolean isCannon(WheelchairModuleEntity part) {
        var module = modules.get(part.slot());
        return parts.get(part.slot()) == part && module != null && behavior(module).equals("cannon");
    }

    private void useModule(ServerPlayer p, String id, ModuleInstance module, ItemStack held) {
        switch (behavior(module)) {
            case "cannon" -> { ChairCannon.begin(p,parts.get(id)); return; }
            case "seat" -> { if (getPassengers().isEmpty()) {
                    entityData.set(RIDER_ANCHOR,slots.get(id).position().toVector3f());
                    p.startRiding(this);
                } return; }
            case "dock" -> { tell(p,"tip."+behavior(module)); return; }
            case "motor", "lamp" -> {
                if (!module.enabled() && battery() == null) { tell(p, "no_power"); return; }
                modules.put(id, module.enabled(!module.enabled()));
                if (behavior(module).equals("motor")) tell(p,module.enabled() ? "motor_off" : "motor_on");
            }
            case "wheel" -> { tell(p, "tip.speed", ChairCatalog.INSTANCE.definitions.get(module.type()).speed()); return; }
            case "track" -> { tell(p, "tip.track"); return; }
            case "battery" -> { tell(p, "charge", module.charge()); return; }
            case "cargo" -> {
                var cargo = new ArrayList<>(module.cargo());
                if (held.isEmpty()) {
                    if (cargo.isEmpty()) { tell(p, "empty"); return; }
                    give(p, cargo.removeLast().copy());
                } else {
                    if (cargo.size() >= module.capacity(ChairCatalog.INSTANCE.definitions.get(module.type()))) { tell(p, "full"); return; }
                    if (held.has(ModDataComponentTypes.CHAIR_MODULE) || held.has(ModDataComponentTypes.CHAIR_ASSEMBLY) || !held.getItem().canFitInsideContainerItems()) {
                        tell(p, "invalid"); return;
                    }
                    cargo.add(held.copy()); held.shrink(held.getCount());
                }
                modules.put(id, module.cargo(cargo));
            }
            default -> { tell(p, "invalid"); return; }
        }
        revision++;
    }
    void changed(String id) {
        Work job = work.remove(id);
        if (job != null) job.condition.cancel(job.ctx);
        var part = parts.remove(id);
        if (part != null) part.discard();
        revision++;
    }
    @Override public boolean removeWhenFarAway(double distance) { return false; }
    @Override public boolean hurt(net.minecraft.world.damagesource.DamageSource source, float damage) {
        if (source.isCreativePlayer() || source.is(net.minecraft.world.damagesource.DamageTypes.GENERIC_KILL)) {
            if (!level().isClientSide) kill();
            return true;
        }
        return super.hurt(source, damage);
    }
    @Override public void kill() {
        if (!level().isClientSide && !isRemoved()) modules.keySet().forEach(id -> spawnAtLocation(ChairModuleItem.stack(detached(id))));
        super.kill();
    }
    @Override public void remove(RemovalReason reason) {
        super.remove(reason);
        clearAttachments();
    }
    private void clearAttachments() {
        parts.values().forEach(Entity::discard);
        parts.clear();
        work.values().forEach(job -> job.condition.cancel(job.ctx));
        work.clear();
    }
}
