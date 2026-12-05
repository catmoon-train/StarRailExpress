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
    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(GROUNDED_TRACKS, 0); builder.define(LEFT, 0f); builder.define(RIGHT, 0f);
    }
    @Override public float maxUpStep() {
        return super.maxUpStep() + (onGround() ? entityData.get(GROUNDED_TRACKS) * .5f : 0);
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
    void restore(WheelchairAssembly assembly) {
        clearAttachments();
        revision++;
        slots.clear(); slots.putAll(assembly.slots());
        modules.clear(); modules.putAll(assembly.modules());
        durability = assembly.durability(); initialized = true;
    }
    WheelchairAssembly assembly() { return new WheelchairAssembly(slots, modules, Math.max(0, durability)); }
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
        if (level().isClientSide || isRemoved()) return;
        if (!initialized) restore(ChairCatalog.INSTANCE.chassis);
        float left = 0, right = 0;
        int grounded = 0;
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
            if (def != null && (def.behavior().equals("wheel") || def.behavior().equals("track"))) {
                if (entry.getValue().position().x > 0) left = Math.max(left, def.speed());
                if (entry.getValue().position().x < 0) right = Math.max(right, def.speed());
            }
            if (module != null && behavior(module).equals("track")) {
                var box = part.getBoundingBox();
                var contact = new AABB(box.minX,box.minY-.065,box.minZ,box.maxX,box.minY+.01,box.maxZ);
                if (level().getBlockCollisions(this,contact).iterator().hasNext()) grounded++;
            }
        }
        entityData.set(LEFT,left); entityData.set(RIGHT,right);
        entityData.set(GROUNDED_TRACKS, grounded);
        for (var job : List.copyOf(work.values())) advance(job, null);
        if (tickCount % 20 == 0) {
            for (String id : modules.keySet()) {
                var module = modules.get(id);
                if (module.enabled() && behavior(module).equals("lamp")) {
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
    private String battery() {
        for (var e : modules.entrySet())
            if (behavior(e.getValue()).equals("battery") && e.getValue().charge() > 0) return e.getKey();
        return null;
    }
    static void tell(Player p, String key, Object... args) { p.displayClientMessage(Component.translatable("chair." + key, args), true); }
    private static void give(Player p, ItemStack stack) {
        p.getInventory().placeItemBackInInventory(stack);
    }

    @Override public InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (player.isSpectator() || hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        if (level().isClientSide) return InteractionResult.SUCCESS;
        if (player.isShiftKeyDown() && getPassengers().isEmpty()) {
            var stack = new ItemStack(ModItems.MODULAR_CHAIR);
            stack.set(ModDataComponentTypes.CHAIR_ASSEMBLY, assembly());
            give(player, stack); discard();
        } else if (!player.isShiftKeyDown() && getPassengers().isEmpty()) player.startRiding(this);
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
        if (!installing && !p.isShiftKeyDown()) { useModule(p, id, installed, held); return; }
        if (installing) {
            var module = held.get(ModDataComponentTypes.CHAIR_MODULE);
            if (module == null || !spec.accepts(module.type(), ChairCatalog.INSTANCE.definitions.get(module.type()))) {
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
            if (module == null || modules.containsKey(id) || !slots.get(id).accepts(module.type(), ChairCatalog.INSTANCE.definitions.get(module.type()))) return;
            modules.put(id, module); held.consume(1, ctx.player());
        } else {
            var module = modules.remove(id);
            if (module != null) give(ctx.player(), ChairModuleItem.stack(module));
        }
        revision++;
        tell(ctx.player(), "done");
    }
    private void useModule(ServerPlayer p, String id, ModuleInstance module, ItemStack held) {
        switch (behavior(module)) {
            case "lamp" -> {
                if (!module.enabled() && battery() == null) { tell(p, "no_power"); return; }
                modules.put(id, module.enabled(!module.enabled()));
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
        if (!level().isClientSide && !isRemoved()) modules.values().forEach(module -> spawnAtLocation(ChairModuleItem.stack(module)));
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
