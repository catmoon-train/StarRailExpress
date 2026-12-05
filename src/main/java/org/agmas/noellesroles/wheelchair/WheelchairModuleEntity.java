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
    public boolean occupied() { return entityData.get(OCCUPIED); }
    public Vec3 anchor() { return new Vec3(entityData.get(ANCHOR)); }
    public float heading() { return entityData.get(HEADING); }
    public WheelchairModuleEntity(EntityType<? extends Entity> type, Level level) { super(type, level); noPhysics = true; }
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        b.define(INFO, ""); b.define(LABEL, ""); b.define(TYPE, "");
        b.define(PARENT, -1); b.define(SLOT, ""); b.define(ICON, ItemStack.EMPTY); b.define(SIZE, .3f); b.define(LIT, false);
        b.define(OCCUPIED, false); b.define(ANCHOR, new org.joml.Vector3f()); b.define(HEADING, 0f);
    }
    public ModularWheelchairEntity chair() {
        return level().getEntity(entityData.get(PARENT)) instanceof ModularWheelchairEntity chair ? chair : null;
    }
    public String slot() { return entityData.get(SLOT); }
    void update(ModularWheelchairEntity chair, String id, SlotSpec spec, ModuleInstance module) {
        entityData.set(PARENT, chair.getId()); entityData.set(SLOT, id); entityData.set(SIZE, spec.size());
        var def = module == null ? null : ChairCatalog.INSTANCE.definitions.get(module.type());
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
        entityData.set(HEADING, spec.yaw());
        Item item = def == null ? org.agmas.noellesroles.init.ModItems.CHAIR_MODULE_ITEM : BuiltInRegistries.ITEM.get(def.icon());
        if (!getItem().is(item)) entityData.set(ICON, new ItemStack(item));
        entityData.set(LIT, module != null && module.enabled() && def != null && def.behavior().equals("lamp"));
        Vec3 pos = spec.position().yRot((float)Math.toRadians(-chair.getYRot())).add(chair.position());
        setPos(pos); setYRot(chair.getYRot() + spec.yaw());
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
    public boolean isPickable() { return true; }
    protected void readAdditionalSaveData(CompoundTag tag) {}
    protected void addAdditionalSaveData(CompoundTag tag) {}
    @Override public void tick() {
        super.tick();
        if (level().isClientSide && entityData.get(LIT) && tickCount % 3 == 0) {
            Vec3 forward = Vec3.directionFromRotation(0, getYRot());
            for (int i = 1; i <= 6; i++) {
                Vec3 point = position().add(forward.scale(i * .45));
                level().addParticle(ParticleTypes.END_ROD, point.x, point.y + .16, point.z, 0, 0, 0);
            }
        }
        if (!level().isClientSide && (chair() == null || chair().isRemoved())) discard();
    }
    @Override public InteractionResult interact(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND || player.isSpectator()) return InteractionResult.PASS;
        if (player instanceof ServerPlayer sp && chair() != null) chair().interactSlot(sp, this, hand);
        return InteractionResult.sidedSuccess(level().isClientSide);
    }
}
