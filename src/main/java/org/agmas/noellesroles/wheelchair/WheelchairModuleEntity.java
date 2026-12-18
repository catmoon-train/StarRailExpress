package org.agmas.noellesroles.wheelchair;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ItemSupplier;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.phys.Vec3;
import net.minecraft.core.particles.ParticleTypes;
import static org.agmas.noellesroles.wheelchair.ChairData.*;

public final class WheelchairModuleEntity extends Entity implements ItemSupplier {
    private static final EntityDataAccessor<Integer> PARENT = SynchedEntityData.defineId(WheelchairModuleEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<String> SLOT = SynchedEntityData.defineId(WheelchairModuleEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<ItemStack> ICON = SynchedEntityData.defineId(WheelchairModuleEntity.class, EntityDataSerializers.ITEM_STACK);
    private static final EntityDataAccessor<Float> SIZE = SynchedEntityData.defineId(WheelchairModuleEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Boolean> OCCUPIED = SynchedEntityData.defineId(WheelchairModuleEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<org.joml.Vector3f> ANCHOR = SynchedEntityData.defineId(WheelchairModuleEntity.class, EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<Float> HEADING = SynchedEntityData.defineId(WheelchairModuleEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Boolean> LIT = SynchedEntityData.defineId(WheelchairModuleEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<String> INFO = SynchedEntityData.defineId(WheelchairModuleEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<String> LABEL = SynchedEntityData.defineId(WheelchairModuleEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<String> TYPE = SynchedEntityData.defineId(WheelchairModuleEntity.class, EntityDataSerializers.STRING);
    public net.minecraft.network.chat.Component description() {
        var id=entityData.get(TYPE);
        var module=id.isEmpty() ? net.minecraft.network.chat.Component.translatable("chair.empty")
            : net.minecraft.network.chat.Component.translatableWithFallback("chair.module."+id.replace(':','.'),id);
        return ChairGuide.name(entityData.get(LABEL)).copy().append(" / ").append(module).append(info());
    }
    public String info() { return entityData.get(INFO); }
    public boolean lampLit() { return entityData.get(LIT); }
    public boolean occupied() { return entityData.get(OCCUPIED); }
    public Vec3 anchor() { return new Vec3(entityData.get(ANCHOR)); }
    public static Vec3 worldAnchor(Vec3 chairPosition, float chairYaw, Vec3 anchor) {
        return chairPosition.add(anchor.yRot((float) Math.toRadians(-chairYaw)));
    }
    private static final EntityDataAccessor<Float> AIM_PITCH = SynchedEntityData.defineId(WheelchairModuleEntity.class, EntityDataSerializers.FLOAT);
    public float aimPitch() { return entityData.get(AIM_PITCH); }
    void aimAt(Player player) {
        entityData.set(HEADING, player.getYRot() - chair().getYRot());
        entityData.set(AIM_PITCH, player.getXRot());
    }
    public float heading() { return entityData.get(HEADING); }
    public WheelchairModuleEntity(EntityType<? extends Entity> type, Level level) { super(type, level); noPhysics = true; }
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        b.define(AIM_PITCH,0f);
        b.define(INFO, ""); b.define(LABEL, ""); b.define(TYPE, "");
        b.define(PARENT, -1); b.define(SLOT, ""); b.define(ICON, ItemStack.EMPTY); b.define(SIZE, .3f); b.define(LIT, false);
        b.define(OCCUPIED, false); b.define(ANCHOR, new org.joml.Vector3f()); b.define(HEADING, 0f);
    }
    public ModularWheelchairEntity chair() {
        return level().getEntity(entityData.get(PARENT)) instanceof ModularWheelchairEntity chair ? chair : null;
    }
    public String slot() { return entityData.get(SLOT); }
    void update(ModularWheelchairEntity chair, String id, SlotSpec spec, ModuleInstance module) {
        entityData.set(PARENT, chair.getId()); entityData.set(SLOT, id);
        var def = module == null ? null : ChairCatalog.INSTANCE.definitions.get(module.type());
        entityData.set(SIZE, def == null ? spec.size() : def.displaySize(spec.size()));
        String details = def == null ? "" : switch (def.behavior()) {
            case "battery" -> "  " + module.charge() + "/" + def.capacity();
            case "cargo" -> "  " + module.cargo().size() + "/" + module.capacity(def);
            default -> "";
        };
        entityData.set(INFO, details);
        entityData.set(LABEL, spec.name());
        entityData.set(TYPE, module == null ? "" : module.type().toString());
        entityData.set(OCCUPIED, module != null);
        entityData.set(ANCHOR, spec.position().toVector3f());
        entityData.set(HEADING, spec.yaw() + (module == null ? 0 : module.rotation()));
        entityData.set(AIM_PITCH,0f);
        Item item = def == null ? org.agmas.noellesroles.init.ModItems.CHAIR_MODULE_ITEM : BuiltInRegistries.ITEM.get(def.icon());
        var icon = new ItemStack(item);
        if (module != null) icon.set(org.agmas.noellesroles.ModDataComponentTypes.CHAIR_MODULE,
            def != null && def.behavior().equals("wheel") ? module
                : new ModuleInstance(module.type(),0,false,java.util.List.of()).rotate(module.rotation()));
        if (!ItemStack.matches(getItem(),icon)) entityData.set(ICON,icon);
        entityData.set(LIT, module != null && module.enabled() && def != null && def.behavior().equals("lamp"));
        setPos(worldAnchor(chair.position(), chair.getYRot(), spec.position()));
        setYRot(chair.getYRot() + spec.yaw());
    }
    @Override public EntityDimensions getDimensions(Pose pose) {
        float size = entityData.get(SIZE);
        return EntityDimensions.scalable(size, size);
    }
    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (SIZE.equals(key)) refreshDimensions();
    }
    public ItemStack getItem() { return entityData.get(ICON); }
    @Override public boolean skipAttackInteraction(Entity attacker) {
        if (attacker instanceof ServerPlayer player && ChairCannon.unload(player,this)) return true;
        return super.skipAttackInteraction(attacker);
    }

    public boolean isPickable() { return true; }
    protected void readAdditionalSaveData(CompoundTag tag) {}
    protected void addAdditionalSaveData(CompoundTag tag) {}
    @Override public void tick() {
        super.tick();
        if (!level().isClientSide && (chair() == null || chair().isRemoved())) discard();
    }
    @Override public InteractionResult interact(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND || player.isSpectator()) return InteractionResult.PASS;
        if (player instanceof ServerPlayer sp && chair() != null) chair().interactSlot(sp, this, hand);
        return InteractionResult.sidedSuccess(level().isClientSide);
    }
}
