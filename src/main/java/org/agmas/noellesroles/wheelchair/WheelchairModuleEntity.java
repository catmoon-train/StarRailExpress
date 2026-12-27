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
    private static final EntityDataAccessor<Boolean> UNSUPPORTED =
        SynchedEntityData.defineId(WheelchairModuleEntity.class, EntityDataSerializers.BOOLEAN);
    public net.minecraft.network.chat.Component description() {
        var id=entityData.get(TYPE);
        var module=id.isEmpty() ? net.minecraft.network.chat.Component.translatable("chair.empty")
            : net.minecraft.network.chat.Component.translatableWithFallback("chair.module."+id.replace(':','.'),id);
        var text = ChairGuide.name(entityData.get(LABEL)).copy().append(" / ").append(module).append(info());
        if (entityData.get(UNSUPPORTED)) text.append(net.minecraft.network.chat.Component.translatable("chair.unsupported"));
        return text;
    }
    public String info() { return entityData.get(INFO); }
    private static final EntityDataAccessor<Boolean> COVERED =
        SynchedEntityData.defineId(WheelchairModuleEntity.class, EntityDataSerializers.BOOLEAN);
    public float displaySize() { return entityData.get(SIZE); }
    public boolean lampLit() { return entityData.get(LIT); }
    public boolean occupied() { return entityData.get(OCCUPIED); }
    public Vec3 anchor() { return new Vec3(entityData.get(ANCHOR)); }
    public static Vec3 worldAnchor(Vec3 chairPosition, float chairYaw, Vec3 anchor) {
        return chairPosition.add(anchor.yRot((float) Math.toRadians(-chairYaw)));
    }
    private static final EntityDataAccessor<Float> AIM_PITCH = SynchedEntityData.defineId(WheelchairModuleEntity.class, EntityDataSerializers.FLOAT);
    public float aimPitch() { return entityData.get(AIM_PITCH); }
    void aimAt(Player player) {
        var base = chair();
        if (base == null) return;
        // 瞄准方向由世界坐标逆变换至车体，使炮管不随坡度偏离准星。
        var aim = player.getLookAngle().yRot((float)Math.toRadians(base.getYRot())).toVector3f()
            .rotate(base.bodyPose(1).rotation().conjugate());
        entityData.set(HEADING, (float)Math.toDegrees(Math.atan2(-aim.x, aim.z)));
        entityData.set(AIM_PITCH, (float)Math.toDegrees(Math.atan2(-aim.y, Math.hypot(aim.x, aim.z))));
    }
    public float heading() { return entityData.get(HEADING); }
    public WheelchairModuleEntity(EntityType<? extends Entity> type, Level level) { super(type, level); noPhysics = true; }
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        b.define(AIM_PITCH,0f);
        b.define(UNSUPPORTED, false);
        b.define(COVERED, false);
        b.define(INFO, ""); b.define(LABEL, ""); b.define(TYPE, "");
        b.define(PARENT, -1); b.define(SLOT, ""); b.define(ICON, ItemStack.EMPTY); b.define(SIZE, .3f); b.define(LIT, false);
        b.define(OCCUPIED, false); b.define(ANCHOR, new org.joml.Vector3f()); b.define(HEADING, 0f);
    }
    public ModularWheelchairEntity chair() {
        return level().getEntity(entityData.get(PARENT)) instanceof ModularWheelchairEntity chair ? chair : null;
    }
    public String slot() { return entityData.get(SLOT); }
    void update(ModularWheelchairEntity chair, String id, SlotSpec spec, ModuleInstance module, ChairGroundSupport support) {
        entityData.set(COVERED, chair.coveredByHood(id));
        entityData.set(PARENT, chair.getId()); entityData.set(SLOT, id);
        var def = module == null ? null : ChairCatalog.INSTANCE.definitions.get(module.type());
        entityData.set(UNSUPPORTED, ChairGroundSupport.runningGear(def) && !support.grounded(id));
        float size = def == null ? spec.size() : def.displaySize(spec.size());
        entityData.set(SIZE, size);
        Vec3 local = spec.position().add(0, ChairGroundSupport.centerOffset(def, size) + support.travel(id), 0);
        String details = def == null ? "" : switch (def.behavior()) {
            case "battery" -> "  " + module.charge() + "/" + def.capacity();
            case "cargo" -> "  " + module.cargo().size() + "/" + module.capacity(def);
            default -> "";
        };
        entityData.set(INFO, details);
        entityData.set(LABEL, spec.name());
        entityData.set(TYPE, module == null ? "" : module.type().toString());
        entityData.set(OCCUPIED, module != null);
        entityData.set(ANCHOR, local.toVector3f());
        entityData.set(HEADING, spec.yaw() + (module == null ? 0 : module.rotation()));
        entityData.set(AIM_PITCH,0f);
        Item item = def == null ? org.agmas.noellesroles.init.ModItems.CHAIR_MODULE_ITEM : BuiltInRegistries.ITEM.get(def.icon());
        var icon = new ItemStack(item);
        if (module != null) icon.set(org.agmas.noellesroles.ModDataComponentTypes.CHAIR_MODULE,
            def != null && def.behavior().equals("wheel") ? module
                : new ModuleInstance(module.type(), 0, def != null && module.enabled()
                    && (def.behavior().equals("engine_bay") || def.behavior().equals("propeller")), java.util.List.of()).rotate(module.rotation()));
        if (!ItemStack.matches(getItem(),icon)) entityData.set(ICON,icon);
        entityData.set(LIT, module != null && module.enabled() && def != null && def.behavior().equals("lamp"));
        // 碰撞盒保持竖直，让其中心与倾斜后的渲染中心重合。
        // 框架的点击区留在边柱上，发动机仓只让盖板参与点击，避免挡住内部挂点。
        var offset = switch (def == null ? "" : def.behavior()) {
            case "engine_bay" -> module.enabled() ? new Vec3(0, .89, .04) : new Vec3(0, .44, .46);
            case "body_frame" -> new Vec3(-.38, .38, 0);
            case "vehicle_door" -> new Vec3(0, .34, 0);
            default -> new Vec3(0, size * .5, 0);
        };
        var point = local.add(offset.yRot((float)Math.toRadians(-heading())));
        Vec3 center = chair.bodyPose(1).world(chair.position(), chair.getYRot(), point);
        setPos(center.add(0, -getBbHeight() * .5, 0));
        setYRot(chair.getYRot() + spec.yaw());
    }
    @Override public EntityDimensions getDimensions(Pose pose) {
        var item = getItem();
        if (item.is(org.agmas.noellesroles.init.ModItems.CHAIR_ENGINE_BAY)) {
            var bay = item.get(org.agmas.noellesroles.ModDataComponentTypes.CHAIR_MODULE);
            return bay != null && bay.enabled() ? EntityDimensions.scalable(.24f, .92f)
                : EntityDimensions.scalable(.94f, .1f);
        }
        if (item.is(org.agmas.noellesroles.init.ModItems.CHAIR_BODY_FRAME)) return EntityDimensions.scalable(.16f, .74f);
        if (item.is(org.agmas.noellesroles.init.ModItems.CHAIR_VEHICLE_DOOR)) return EntityDimensions.scalable(.36f, .68f);
        float size = entityData.get(SIZE);
        return EntityDimensions.scalable(size, size);
    }
    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (SIZE.equals(key) || ICON.equals(key)) refreshDimensions();
    }
    public ItemStack getItem() { return entityData.get(ICON); }
    @Override public boolean skipAttackInteraction(Entity attacker) {
        if (attacker instanceof ServerPlayer player && ChairCannon.unload(player,this)) return true;
        return super.skipAttackInteraction(attacker);
    }

    public boolean isPickable() { return !entityData.get(COVERED); }

    /**
     * 挂点模块不参与投射物命中判定：它们只是轮椅的交互与渲染替身，
     * 若算作可被投射物命中的实体，玩家躲在轮椅上或乘车时会被这些小块挡住飞刀、飞斧、手榴弹等投掷物。
     * 交互仍走 {@link #isPickable()}，不受影响。
     */
    @Override public boolean canBeHitByProjectile() { return false; }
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
