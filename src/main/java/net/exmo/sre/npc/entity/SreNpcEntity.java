package net.exmo.sre.npc.entity;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.hit.HitPriority;
import io.wifi.starrailexpress.api.hit.HitType;
import io.wifi.starrailexpress.api.hit.IsTargetObject;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.index.TMMEntities;
import io.wifi.starrailexpress.traindummy.TrainDummyCorpses;
import net.exmo.sre.npc.data.NpcConfigData;
import net.exmo.sre.npc.data.NpcDropEntry;
import net.exmo.sre.npc.data.NpcItemSpec;
import net.exmo.sre.npc.data.NpcWaypoint;
import net.exmo.sre.npc.item.NpcEditorToolItem;
import net.exmo.sre.npc.network.NpcPayloads;
import net.exmo.sre.npc.patch.FleePatch;
import net.exmo.sre.npc.patch.NpcModuleRegistry;
import net.exmo.sre.npc.patch.WitnessPatch;
import net.exmo.sre.npc.runtime.NpcCommandExecutor;
import net.exmo.sre.npc.runtime.NpcDialogueSessionManager;
import net.exmo.sre.npc.runtime.NpcItemStackHelper;
import net.exmo.sre.npc.runtime.NpcRuntimeManager;
import net.exmo.sre.npc.runtime.NpcSkinService;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.init.XiaoNaoHandler;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * 统一 SRE NPC 实体：支持地图刷新 NPC、大厅常驻 NPC、多模型切换、装备交易、巡逻路径与拓展补丁。
 */
public class SreNpcEntity extends PathfinderMob implements IsTargetObject {

    private static final EntityDataAccessor<String> NPC_NAME = SynchedEntityData.defineId(SreNpcEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<String> SUBTITLE = SynchedEntityData.defineId(SreNpcEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Integer> NAME_COLOR = SynchedEntityData.defineId(SreNpcEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> SHOW_NAME = SynchedEntityData.defineId(SreNpcEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<String> MODEL_TYPE = SynchedEntityData.defineId(SreNpcEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<String> ARM_STYLE = SynchedEntityData.defineId(SreNpcEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<String> SKIN_SOURCE = SynchedEntityData.defineId(SreNpcEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<String> RESOLVED_SKIN_URL = SynchedEntityData.defineId(SreNpcEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Optional<UUID>> RESOLVED_SKIN_UUID = SynchedEntityData.defineId(SreNpcEntity.class, EntityDataSerializers.OPTIONAL_UUID);
    private static final EntityDataAccessor<Boolean> RESOLVED_SLIM = SynchedEntityData.defineId(SreNpcEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Float> NPC_SCALE = SynchedEntityData.defineId(SreNpcEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<String> NPC_POSE = SynchedEntityData.defineId(SreNpcEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Boolean> KILLABLE = SynchedEntityData.defineId(SreNpcEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> HIDDEN_RESPAWN = SynchedEntityData.defineId(SreNpcEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> PERSISTENT_LOBBY = SynchedEntityData.defineId(SreNpcEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Component> BUBBLE_TEXT = SynchedEntityData.defineId(SreNpcEntity.class, EntityDataSerializers.COMPONENT);
    private static final EntityDataAccessor<Boolean> WITNESS_ALERT = SynchedEntityData.defineId(SreNpcEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> LOOK_AT_PLAYER = SynchedEntityData.defineId(SreNpcEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<String> OVERLAY_META_JSON = SynchedEntityData.defineId(SreNpcEntity.class, EntityDataSerializers.STRING);

    // 禁止存档持久化，所有生命周期由 NpcRuntimeManager / PersistentNpcManager 权威接管，避免区块重载重复刷出
    public static final EntityType<SreNpcEntity> TYPE = Registry.register(
            BuiltInRegistries.ENTITY_TYPE,
            SRE.id("sre_npc"),
            EntityType.Builder.of(SreNpcEntity::new, MobCategory.MISC)
                    .noSave()
                    .sized(0.6F, 1.8F)
                    .eyeHeight(1.62F)
                    .clientTrackingRange(64)
                    .updateInterval(2)
                    .build("sre_npc"));

    private static boolean initialized = false;

    private NpcConfigData config = new NpcConfigData();
    private Vec3 spawnAnchor = Vec3.ZERO;
    private float spawnYaw = 0.0f;
    private boolean spawnAnchorSet = false;
    private boolean spawnedEventFired = false;
    private boolean trackedInRuntime = false;

    // 巡逻与游荡状态
    private int waypointIndex = 0;
    private int patrolDir = 1;
    private int pauseTicksRemaining = 0;
    private int wanderCooldownTicks = 40;
    private String lastTriggeredWaypointKey = "";

    // 复活与补丁状态
    private int respawnTicksRemaining = 0;
    private int bubbleTicksRemaining = 0;
    private int fleeTicksRemaining = 0;
    private @Nullable Vec3 fleeThreatPos = null;
    private final Deque<WitnessPatch.WitnessMemory> witnessMemories = new ArrayDeque<>();
    private final Set<Integer> seenCorpseIds = new HashSet<>();
    private @Nullable UUID guardTargetUuid = null;
    private int guardPursueTicks = 0;
    private int guardStrikeCooldown = 0;
    private final Map<UUID, Long> guardWarnCooldowns = new HashMap<>();
    private final Map<String, Long> moduleCooldownUntil = new HashMap<>();
    private final Map<String, Long> npcGlobalCooldownUntil = new HashMap<>();
    private final Map<String, Integer> modulePlayerCounts = new HashMap<>();
    private @Nullable UUID escortOwnerUuid = null;
    private int escortTicksRemaining = 0;
    private int blackoutRepairTicks = 0;
    private boolean wasBlackoutRepairing = false;
    private final Map<UUID, Integer> gamblerPlayCounts = new HashMap<>();
    private int plantedFalseIntelCharges = 0;
    private long technicianSabotagedUntilTick = 0L;
    private final Set<Integer> tamperedCorpseIds = new HashSet<>();
    private @Nullable UUID barSpikerUuid = null;
    private final Map<UUID, Long> lastDrinkTickByPlayer = new HashMap<>();
    private final Map<UUID, BountyContract> activeBounties = new HashMap<>();
    private final Deque<PassageLogEntry> passageLogs = new ArrayDeque<>();
    private long surveillanceHackedUntilTick = 0L;
    private String cachedOverlayJson = "";

    public static final class BountyContract {
        public final String type;
        public final long acceptedAtTick;
        public final int baselineStreak;
        public final int baselineTaskCount;
        public double maxDistSqReached = 0.0;
        public boolean corpseObserved = false;

        public BountyContract(String type, long acceptedAtTick, int baselineStreak, int baselineTaskCount) {
            this.type = type;
            this.acceptedAtTick = acceptedAtTick;
            this.baselineStreak = baselineStreak;
            this.baselineTaskCount = baselineTaskCount;
        }
    }

    public record PassageLogEntry(String apparentName, long gameTick, boolean metalAlert) {
    }
    private NpcConfigData.OverlayMeta cachedOverlayMeta = new NpcConfigData.OverlayMeta();
    private boolean weaponDeathHandled = false;

    public SreNpcEntity(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
        this.setPersistenceRequired();
        this.setCanPickUpLoot(false);
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            this.setDropChance(slot, 0.0f);
        }
        this.config.normalize();
    }

    public static void init() {
        if (initialized) return;
        initialized = true;
        net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry.register(TYPE, createAttributes());
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 20.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.25D)
                .add(Attributes.FOLLOW_RANGE, 32.0D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.8D);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(NPC_NAME, "NPC");
        builder.define(SUBTITLE, "");
        builder.define(NAME_COLOR, 0xFFFFFF);
        builder.define(SHOW_NAME, true);
        builder.define(MODEL_TYPE, "minecraft:player");
        builder.define(ARM_STYLE, "AUTO");
        builder.define(SKIN_SOURCE, "");
        builder.define(RESOLVED_SKIN_URL, "");
        builder.define(RESOLVED_SKIN_UUID, Optional.empty());
        builder.define(RESOLVED_SLIM, false);
        builder.define(NPC_SCALE, 1.0f);
        builder.define(NPC_POSE, "STANDING");
        builder.define(KILLABLE, false);
        builder.define(HIDDEN_RESPAWN, false);
        builder.define(PERSISTENT_LOBBY, false);
        builder.define(BUBBLE_TEXT, Component.empty());
        builder.define(WITNESS_ALERT, false);
        builder.define(LOOK_AT_PLAYER, true);
        builder.define(OVERLAY_META_JSON, "");
    }

    @Override
    protected void registerGoals() {
        // 巡逻、逃跑与注视均由 customServerAiStep 精确驱动，避免原版随机漫步覆盖路径点
    }

    public void setSpawnAnchor(Vec3 pos, float yaw) {
        this.spawnAnchor = pos;
        this.spawnYaw = yaw;
        this.spawnAnchorSet = true;
    }

    public Vec3 getSpawnAnchor() {
        return spawnAnchorSet ? spawnAnchor : position();
    }

    public float getSpawnYaw() {
        return spawnYaw;
    }

    public void applyConfig(NpcConfigData newConfig) {
        if (newConfig == null) return;
        this.config = newConfig.copy();
        this.config.normalize();

        this.entityData.set(NPC_NAME, this.config.name);
        this.entityData.set(SUBTITLE, this.config.subtitle);
        this.entityData.set(NAME_COLOR, this.config.parseNameColorRgb());
        this.entityData.set(SHOW_NAME, this.config.showName);
        refreshAppearance();
        this.entityData.set(NPC_POSE, this.config.pose);
        this.entityData.set(KILLABLE, this.config.killable);
        this.entityData.set(PERSISTENT_LOBBY, this.config.persistentLobby);
        this.entityData.set(LOOK_AT_PLAYER, this.config.lookAtNearestPlayer);
        this.entityData.set(OVERLAY_META_JSON, this.config.toOverlayMetaJson());

        this.setNoGravity(this.config.noGravity);
        this.setSilent(this.config.silent);
        this.setCustomName(Component.literal(this.config.name));
        this.setCustomNameVisible(false); // 由 SreNpcRenderer 统一渲染名称/副标题/气泡，避免重影

        AttributeInstance maxHp = this.getAttribute(Attributes.MAX_HEALTH);
        if (maxHp != null) {
            maxHp.setBaseValue(this.config.maxHealth);
            this.setHealth((float) this.config.maxHealth);
        }
        AttributeInstance moveSpeed = this.getAttribute(Attributes.MOVEMENT_SPEED);
        if (moveSpeed != null) {
            moveSpeed.setBaseValue(0.28D * this.config.moveSpeed);
        }
        if (!level().isClientSide()) {
            applyEquipmentSlots();
        }
        applyPoseFromConfig();
        resetMovementState();
        moduleCooldownUntil.clear();
        npcGlobalCooldownUntil.clear();
        modulePlayerCounts.clear();
        NpcModuleRegistry.resetAll(this);
    }

    /** 预览和实体都交给原版骨架按 SCALE 缩放；仅皮肤来源改变时重查贴图。 */
    public void refreshAppearance() {
        boolean reload = !config.skinSource.equals(getSkinSource()) || !config.modelType.equals(getModelType())
                || !config.armStyle.equals(getArmStyle());
        entityData.set(MODEL_TYPE, config.modelType);
        entityData.set(ARM_STYLE, config.armStyle);
        entityData.set(SKIN_SOURCE, config.skinSource);
        entityData.set(NPC_SCALE, config.scale);
        AttributeInstance scale = getAttribute(Attributes.SCALE);
        if (scale != null) scale.setBaseValue(config.scale);
        if (reload && !level().isClientSide()) resolveSkinIfNeeded();
    }

    /** 客户端预览界面专用配置同步（跳过异步皮肤请求，保留装备与姿态展示）。 */
    public void applyClientPreviewConfig(NpcConfigData previewConfig) {
        if (previewConfig == null) return;
        this.config = previewConfig.copy();
        this.config.normalize();
        this.entityData.set(NPC_NAME, this.config.name);
        this.entityData.set(SUBTITLE, this.config.subtitle);
        this.entityData.set(NAME_COLOR, this.config.parseNameColorRgb());
        this.entityData.set(SHOW_NAME, this.config.showName);
        refreshAppearance();
        this.entityData.set(NPC_POSE, this.config.pose);
        applyEquipmentSlots();
        applyPoseFromConfig();
    }

    public NpcConfigData.OverlayMeta getClientOverlayMeta() {
        String raw = this.entityData.get(OVERLAY_META_JSON);
        if (!raw.equals(cachedOverlayJson)) {
            cachedOverlayJson = raw;
            cachedOverlayMeta = NpcConfigData.parseOverlayMeta(raw);
        }
        return cachedOverlayMeta;
    }

    private void applyEquipmentSlots() {
        var reg = level().registryAccess();
        setSlotSafe(EquipmentSlot.MAINHAND, config.equipment.get("mainhand"), reg);
        setSlotSafe(EquipmentSlot.OFFHAND, config.equipment.get("offhand"), reg);
        setSlotSafe(EquipmentSlot.HEAD, config.equipment.get("head"), reg);
        setSlotSafe(EquipmentSlot.CHEST, config.equipment.get("chest"), reg);
        setSlotSafe(EquipmentSlot.LEGS, config.equipment.get("legs"), reg);
        setSlotSafe(EquipmentSlot.FEET, config.equipment.get("feet"), reg);
    }

    private void setSlotSafe(EquipmentSlot slot, @Nullable NpcItemSpec spec, net.minecraft.core.HolderLookup.Provider reg) {
        ItemStack stack = spec == null ? ItemStack.EMPTY : NpcItemStackHelper.toItemStack(spec, reg);
        this.setItemSlot(slot, stack);
        this.setDropChance(slot, 0.0f);
    }

    private void resolveSkinIfNeeded() {
        this.entityData.set(RESOLVED_SKIN_URL, "");
        this.entityData.set(RESOLVED_SKIN_UUID, Optional.empty());
        this.entityData.set(RESOLVED_SLIM, "SLIM".equals(config.armStyle));

        if (!config.isPlayerModel() || config.skinSource.isBlank() || level().getServer() == null) {
            return;
        }
        String requestedSource = config.skinSource;
        NpcSkinService.resolveAsync(level().getServer(), requestedSource, resolved -> {
            if (this.isRemoved() || !requestedSource.equals(this.config.skinSource)) return;
            this.entityData.set(RESOLVED_SKIN_URL, resolved.skinUrl == null ? "" : resolved.skinUrl);
            try {
                this.entityData.set(RESOLVED_SKIN_UUID,
                        resolved.uuid == null || resolved.uuid.isEmpty() ? Optional.empty() : Optional.of(UUID.fromString(resolved.uuid)));
            } catch (Exception ignored) {
                this.entityData.set(RESOLVED_SKIN_UUID, Optional.empty());
            }
            boolean slim = switch (this.config.armStyle) {
                case "SLIM" -> true;
                case "WIDE" -> false;
                default -> resolved.slim;
            };
            this.entityData.set(RESOLVED_SLIM, slim);
        });
    }

    private void applyPoseFromConfig() {
        Pose target = switch (config.pose) {
            case "CROUCHING" -> Pose.CROUCHING;
            case "SLEEPING" -> Pose.SLEEPING;
            case "SITTING" -> Pose.SITTING;
            default -> Pose.STANDING;
        };
        this.setPose(target);
        this.setShiftKeyDown("CROUCHING".equals(config.pose));
    }

    private void resetMovementState() {
        this.waypointIndex = 0;
        this.patrolDir = 1;
        this.pauseTicksRemaining = 0;
        this.lastTriggeredWaypointKey = "";
        this.getNavigation().stop();
    }

    public NpcConfigData getConfig() {
        return config;
    }

    public String getNpcName() {
        return entityData.get(NPC_NAME);
    }

    public String getSubtitle() {
        return entityData.get(SUBTITLE);
    }

    public int getNameColorRgb() {
        return entityData.get(NAME_COLOR);
    }

    public boolean shouldShowNpcName() {
        return entityData.get(SHOW_NAME);
    }

    public String getModelType() {
        return entityData.get(MODEL_TYPE);
    }

    public String getArmStyle() {
        return entityData.get(ARM_STYLE);
    }

    public String getSkinSource() {
        return entityData.get(SKIN_SOURCE);
    }

    public String getResolvedSkinUrl() {
        return entityData.get(RESOLVED_SKIN_URL);
    }

    public Optional<UUID> getResolvedSkinUuid() {
        return entityData.get(RESOLVED_SKIN_UUID);
    }

    public boolean isResolvedSlim() {
        return "SLIM".equals(getArmStyle()) || (!"WIDE".equals(getArmStyle()) && entityData.get(RESOLVED_SLIM));
    }

    public float getNpcScale() {
        return entityData.get(NPC_SCALE);
    }

    public String getNpcPoseString() {
        return entityData.get(NPC_POSE);
    }

    public boolean isKillable() {
        return entityData.get(KILLABLE);
    }

    public boolean isHiddenByRespawn() {
        return entityData.get(HIDDEN_RESPAWN);
    }

    public boolean isPersistentLobby() {
        return entityData.get(PERSISTENT_LOBBY);
    }

    public Component getChatterBubble() {
        return entityData.get(BUBBLE_TEXT);
    }

    public boolean hasWitnessAlert() {
        return entityData.get(WITNESS_ALERT);
    }

    public void setChatterBubble(Component text, int durationTicks) {
        this.entityData.set(BUBBLE_TEXT, text == null ? Component.empty() : text);
        this.bubbleTicksRemaining = Math.max(1, durationTicks);
    }

    public void tickChatterBubble() {
        if (bubbleTicksRemaining > 0) {
            bubbleTicksRemaining--;
            if (bubbleTicksRemaining == 0) {
                this.entityData.set(BUBBLE_TEXT, Component.empty());
            }
        }
    }

    public void addWitnessMemory(@Nullable WitnessPatch.WitnessMemory memory) {
        if (memory == null) return;
        while (witnessMemories.size() >= 3) {
            witnessMemories.pollFirst();
        }
        witnessMemories.addLast(memory);
        refreshWitnessAlertState();
    }

    public void pruneExpiredWitnessMemories() {
        if (witnessMemories.isEmpty()) return;
        long ttlTicks = (long) config.witness.memorySeconds * 20L;
        long now = level().getGameTime();
        boolean changed = witnessMemories.removeIf(m -> m == null || (now - m.witnessedAtTick > ttlTicks));
        if (changed) {
            refreshWitnessAlertState();
        }
    }

    public List<WitnessPatch.WitnessMemory> getWitnessMemoriesSnapshot() {
        return new ArrayList<>(witnessMemories);
    }

    public void refreshWitnessAlertState() {
        boolean hasUnbribed = false;
        for (WitnessPatch.WitnessMemory m : witnessMemories) {
            if (m != null && !m.bribed) {
                hasUnbribed = true;
                break;
            }
        }
        this.entityData.set(WITNESS_ALERT, hasUnbribed);
    }

    public boolean hasSeenCorpse(int entityId) {
        return seenCorpseIds.contains(entityId);
    }

    public void markCorpseSeen(int entityId) {
        seenCorpseIds.add(entityId);
    }

    public void setGuardTarget(UUID playerUuid, int ticks) {
        this.guardTargetUuid = playerUuid;
        this.guardPursueTicks = Math.max(20, ticks);
    }

    public void clearGuardTarget() {
        this.guardTargetUuid = null;
        this.guardPursueTicks = 0;
    }

    public void clearGuardState() {
        clearGuardTarget();
        this.guardStrikeCooldown = 0;
    }

    public @Nullable UUID getGuardTargetUuid() {
        return guardTargetUuid;
    }

    public boolean isGuardPursuing() {
        return guardTargetUuid != null && guardPursueTicks > 0;
    }

    public boolean canGuardStrike() {
        return guardStrikeCooldown <= 0;
    }

    public void resetGuardStrikeCooldown(int ticks) {
        this.guardStrikeCooldown = Math.max(1, ticks);
    }

    public void decrementGuardCooldowns() {
        if (guardStrikeCooldown > 0) guardStrikeCooldown--;
        if (guardPursueTicks > 0) {
            guardPursueTicks--;
            if (guardPursueTicks == 0) guardTargetUuid = null;
        }
    }

    public boolean canWarnPlayer(UUID playerUuid, long now, long cooldownTicks) {
        Long last = guardWarnCooldowns.get(playerUuid);
        return last == null || (now - last >= cooldownTicks);
    }

    public void markPlayerWarned(UUID playerUuid, long now) {
        guardWarnCooldowns.put(playerUuid, now);
    }

    public long getModuleCooldownRemainingTicks(String moduleKey, UUID playerUuid, long now) {
        Long until = moduleCooldownUntil.get(moduleKey + ":" + playerUuid);
        return until == null || until <= now ? 0L : (until - now);
    }

    public void setModuleCooldown(String moduleKey, UUID playerUuid, long untilTick) {
        moduleCooldownUntil.put(moduleKey + ":" + playerUuid, untilTick);
    }

    public long getGlobalCooldownRemainingTicks(String key, long now) {
        Long until = npcGlobalCooldownUntil.get(key);
        return until == null || until <= now ? 0L : (until - now);
    }

    public void setGlobalCooldown(String key, long untilTick) {
        npcGlobalCooldownUntil.put(key, untilTick);
    }

    public int getModulePlayerCount(String moduleKey, UUID playerUuid) {
        return modulePlayerCounts.getOrDefault(moduleKey + ":" + playerUuid, 0);
    }

    public void incrementModulePlayerCount(String moduleKey, UUID playerUuid) {
        modulePlayerCounts.merge(moduleKey + ":" + playerUuid, 1, Integer::sum);
    }

    public int getPlantedFalseIntelCharges() {
        return plantedFalseIntelCharges;
    }

    public void addPlantedFalseIntelCharge() {
        this.plantedFalseIntelCharges = Math.min(5, this.plantedFalseIntelCharges + 1);
    }

    public boolean consumePlantedFalseIntelCharge() {
        if (plantedFalseIntelCharges > 0) {
            plantedFalseIntelCharges--;
            return true;
        }
        return false;
    }

    public void clearFalseIntelCharges() {
        this.plantedFalseIntelCharges = 0;
    }

    public boolean isTechnicianSabotaged(long now) {
        return technicianSabotagedUntilTick > now;
    }

    public long getTechnicianSabotageRemainingTicks(long now) {
        return technicianSabotagedUntilTick <= now ? 0L : (technicianSabotagedUntilTick - now);
    }

    public void setTechnicianSabotagedUntil(long tick) {
        this.technicianSabotagedUntilTick = tick;
    }

    public boolean isCorpseTampered(int entityId) {
        return tamperedCorpseIds.contains(entityId);
    }

    public void markCorpseTampered(int entityId) {
        tamperedCorpseIds.add(entityId);
    }

    public void clearTamperedCorpses() {
        tamperedCorpseIds.clear();
    }

    public @Nullable UUID getBarSpikerUuid() {
        return barSpikerUuid;
    }

    public void setBarSpikerUuid(@Nullable UUID uuid) {
        this.barSpikerUuid = uuid;
    }

    public long getLastDrinkTick(UUID playerUuid) {
        return lastDrinkTickByPlayer.getOrDefault(playerUuid, -100000L);
    }

    public void setLastDrinkTick(UUID playerUuid, long gameTick) {
        lastDrinkTickByPlayer.put(playerUuid, gameTick);
    }

    public void clearDrinkState() {
        this.barSpikerUuid = null;
        this.lastDrinkTickByPlayer.clear();
    }

    public @Nullable BountyContract getActiveBounty(UUID playerUuid) {
        return activeBounties.get(playerUuid);
    }

    public void setActiveBounty(UUID playerUuid, @Nullable BountyContract contract) {
        if (contract == null) activeBounties.remove(playerUuid);
        else activeBounties.put(playerUuid, contract);
    }

    public Map<UUID, BountyContract> getActiveBountiesView() {
        return activeBounties;
    }

    public void clearBounties() {
        activeBounties.clear();
    }

    public void addPassageLog(PassageLogEntry entry, int maxEntries) {
        while (passageLogs.size() >= Math.max(1, maxEntries)) {
            passageLogs.pollFirst();
        }
        passageLogs.addLast(entry);
    }

    public List<PassageLogEntry> getPassageLogsSnapshot() {
        return new ArrayList<>(passageLogs);
    }

    public void clearPassageLogs() {
        passageLogs.clear();
    }

    public boolean isSurveillanceHacked(long now) {
        return surveillanceHackedUntilTick > now;
    }

    public long getSurveillanceHackRemainingTicks(long now) {
        return surveillanceHackedUntilTick <= now ? 0L : (surveillanceHackedUntilTick - now);
    }

    public void setSurveillanceHackedUntil(long tick) {
        this.surveillanceHackedUntilTick = tick;
    }

    public @Nullable UUID getEscortOwnerUuid() {
        return escortOwnerUuid;
    }

    public int getEscortTicksRemaining() {
        return escortTicksRemaining;
    }

    public boolean isEscorting() {
        return escortOwnerUuid != null && escortTicksRemaining > 0;
    }

    public void setEscortContract(@Nullable UUID owner, int ticks) {
        this.escortOwnerUuid = owner;
        this.escortTicksRemaining = Math.max(0, ticks);
    }

    public void clearEscortState() {
        this.escortOwnerUuid = null;
        this.escortTicksRemaining = 0;
    }

    public void decrementEscortTicks() {
        if (escortTicksRemaining > 0) {
            escortTicksRemaining--;
            if (escortTicksRemaining == 0) {
                escortOwnerUuid = null;
            }
        }
    }

    public int getBlackoutRepairTicks() {
        return blackoutRepairTicks;
    }

    public void setBlackoutRepairTicks(int ticks) {
        this.blackoutRepairTicks = Math.max(0, ticks);
    }

    public boolean wasBlackoutRepairing() {
        return wasBlackoutRepairing;
    }

    public void setWasBlackoutRepairing(boolean repairing) {
        this.wasBlackoutRepairing = repairing;
    }

    public int getGamblerPlays(UUID playerUuid) {
        return gamblerPlayCounts.getOrDefault(playerUuid, 0);
    }

    public void incrementGamblerPlays(UUID playerUuid) {
        gamblerPlayCounts.merge(playerUuid, 1, Integer::sum);
    }

    public void clearGamblerPlays() {
        gamblerPlayCounts.clear();
    }

    public void startFleeing(Vec3 threatPos, int ticks) {
        this.fleeThreatPos = threatPos;
        this.fleeTicksRemaining = Math.max(20, ticks);
    }

    public void clearFleeState() {
        this.fleeTicksRemaining = 0;
        this.fleeThreatPos = null;
    }

    public boolean isFleeing() {
        return fleeTicksRemaining > 0;
    }

    public void decrementFleeTicks() {
        if (fleeTicksRemaining > 0) {
            fleeTicksRemaining--;
            if (fleeTicksRemaining == 0) {
                fleeThreatPos = null;
            }
        }
    }

    public @Nullable Vec3 getFleeThreatPos() {
        return fleeThreatPos;
    }

    public void fireSpawnTriggerIfNeeded() {
        if (spawnedEventFired || level().isClientSide() || level().getServer() == null) return;
        spawnedEventFired = true;
        if (!config.onSpawnFunction.isEmpty() || !config.onSpawnCommand.isEmpty()) {
            NpcCommandExecutor.executeAction(level().getServer(), this, null, config.name,
                    config.onSpawnFunction, config.onSpawnCommand, "");
        }
    }

    @Override
    public void remove(RemovalReason reason) {
        if (!level().isClientSide() && level() instanceof ServerLevel serverLevel) {
            NpcRuntimeManager.untrackNpc(serverLevel, this);
        }
        trackedInRuntime = false;
        super.remove(reason);
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide()) {
            return;
        }
        if (!trackedInRuntime && level() instanceof ServerLevel serverLevel) {
            if (!spawnAnchorSet) {
                setSpawnAnchor(position(), getYRot());
            }
            NpcRuntimeManager.trackNpc(serverLevel, this);
            trackedInRuntime = true;
        }
        fireSpawnTriggerIfNeeded();

        if (isHiddenByRespawn()) {
            setDeltaMovement(Vec3.ZERO);
            if (respawnTicksRemaining > 0) {
                respawnTicksRemaining--;
            } else {
                respawnNow();
            }
            return;
        }

        NpcModuleRegistry.tickAll(this);
        if (!isFleeing() && !isGuardPursuing() && !isEscorting()) {
            tickMovementAndLook();
        }
    }

    private void tickMovementAndLook() {
        if ("STATIONARY".equals(config.movementMode)) {
            if (config.lookAtNearestPlayer) {
                Player nearest = level().getNearestPlayer(this, 7.0);
                if (nearest != null && !nearest.isSpectator()) {
                    this.getLookControl().setLookAt(nearest, 30.0F, 30.0F);
                }
            } else {
                this.setYRot(spawnYaw);
                this.setYHeadRot(spawnYaw);
            }
            return;
        }

        if ("WANDER".equals(config.movementMode)) {
            if (wanderCooldownTicks > 0) {
                wanderCooldownTicks--;
                return;
            }
            if (getNavigation().isDone()) {
                Vec3 center = getSpawnAnchor();
                double angle = getRandom().nextDouble() * Math.PI * 2.0;
                double radius = 1.5 + getRandom().nextDouble() * Math.max(1.5, config.wanderRadius - 1.5);
                double tx = center.x + Math.cos(angle) * radius;
                double tz = center.z + Math.sin(angle) * radius;
                getNavigation().moveTo(tx, center.y, tz, config.moveSpeed);
                wanderCooldownTicks = 50 + getRandom().nextInt(60);
            }
            return;
        }

        List<NpcWaypoint> wps = config.waypoints;
        if (wps == null || wps.isEmpty()) return;

        if (pauseTicksRemaining > 0) {
            pauseTicksRemaining--;
            if (waypointIndex >= 0 && waypointIndex < wps.size()) {
                NpcWaypoint wp = wps.get(waypointIndex);
                if (pauseTicksRemaining == 0) {
                    advanceWaypointIndex(wps.size());
                } else {
                    this.setYHeadRot(wp.yaw);
                }
            }
            return;
        }

        if (waypointIndex < 0 || waypointIndex >= wps.size()) {
            waypointIndex = 0;
        }
        NpcWaypoint target = wps.get(waypointIndex);
        double distSq = this.distanceToSqr(target.x, target.y, target.z);
        if (distSq <= 1.25 * 1.25) {
            getNavigation().stop();
            String wpKey = waypointIndex + "@" + target.x + "," + target.z;
            if (!wpKey.equals(lastTriggeredWaypointKey)) {
                lastTriggeredWaypointKey = wpKey;
                handleWaypointAction(target);
            }
            pauseTicksRemaining = Math.max(1, target.pauseTicks);
            return;
        }

        if (getNavigation().isDone() || tickCount % 15 == 0) {
            getNavigation().moveTo(target.x, target.y, target.z, config.moveSpeed * target.speed);
        }
    }

    private void handleWaypointAction(NpcWaypoint wp) {
        if (wp.action == null || wp.action.isEmpty()) return;
        for (String rawPart : wp.action.split(";")) {
            String part = rawPart.trim();
            if (part.isEmpty()) continue;
            if (part.startsWith("SAY:")) {
                setChatterBubble(Component.literal(part.substring("SAY:".length()).trim()), 60);
            } else if (part.startsWith("POSE:")) {
                String poseName = part.substring("POSE:".length()).trim().toUpperCase(java.util.Locale.ROOT);
                Pose target = switch (poseName) {
                    case "CROUCHING" -> Pose.CROUCHING;
                    case "SLEEPING" -> Pose.SLEEPING;
                    case "SITTING" -> Pose.SITTING;
                    default -> Pose.STANDING;
                };
                this.setPose(target);
                this.setShiftKeyDown("CROUCHING".equals(poseName));
                this.entityData.set(NPC_POSE, poseName);
            } else if (part.startsWith("FN:") && level().getServer() != null) {
                NpcCommandExecutor.executeAction(level().getServer(), this, null, config.name,
                        part.substring("FN:".length()).trim(), "", "");
            } else if (part.startsWith("CMD:") && level().getServer() != null) {
                NpcCommandExecutor.executeAction(level().getServer(), this, null, config.name,
                        "", part.substring("CMD:".length()).trim(), "");
            } else if ("SWING".equalsIgnoreCase(part)) {
                this.swing(InteractionHand.MAIN_HAND, true);
            }
        }
    }

    private void advanceWaypointIndex(int size) {
        applyPoseFromConfig();
        this.entityData.set(NPC_POSE, config.pose);
        if (size <= 1) return;
        lastTriggeredWaypointKey = "";
        switch (config.movementMode) {
            case "PATROL_LOOP" -> waypointIndex = (waypointIndex + 1) % size;
            case "PATROL_PINGPONG" -> {
                if (waypointIndex + patrolDir >= size || waypointIndex + patrolDir < 0) {
                    patrolDir = -patrolDir;
                }
                waypointIndex = Math.max(0, Math.min(size - 1, waypointIndex + patrolDir));
            }
            case "PATROL_ONCE" -> {
                if (waypointIndex < size - 1) waypointIndex++;
            }
            default -> {
            }
        }
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        if (player.isSpectator() || isHiddenByRespawn()) return InteractionResult.PASS;

        ItemStack held = player.getItemInHand(hand);
        if (player.isCreative() && held.getItem() instanceof NpcEditorToolItem) {
            return InteractionResult.PASS;
        }
        if (level().isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResult.PASS;
        }

        if (serverPlayer.isCreative() && serverPlayer.hasPermissions(2) && serverPlayer.isShiftKeyDown() && held.isEmpty()) {
            NpcPayloads.sendOpenEntityEditor(serverPlayer, this);
            return InteractionResult.SUCCESS;
        }

        if (!config.onInteractFunction.isEmpty() || !config.onInteractCommand.isEmpty()) {
            String clue = WitnessPatch.buildClueText(this, WitnessPatch.getValidMemory(this));
            NpcCommandExecutor.executeAction(level().getServer(), this, serverPlayer,
                    config.name, config.onInteractFunction, config.onInteractCommand, clue);
        }

        switch (config.interactMode) {
            case "NONE" -> {
                return InteractionResult.PASS;
            }
            case "MODULE_SERVICE" -> {
                NpcModuleRegistry.openServiceHub(serverPlayer, this);
                return InteractionResult.SUCCESS;
            }
            case "WITNESS" -> {
                WitnessPatch.openWitnessOrDefault(serverPlayer, this);
                return InteractionResult.SUCCESS;
            }
            case "TRADE" -> {
                NpcPayloads.sendOpenTrade(serverPlayer, this);
                return InteractionResult.SUCCESS;
            }
            case "DIALOGUE_AND_TRADE" -> {
                if (config.witness.enabled && WitnessPatch.getValidMemory(this) != null) {
                    WitnessPatch.openWitnessOrDefault(serverPlayer, this);
                } else if (!config.dialogueId.isEmpty() && !serverPlayer.isShiftKeyDown()) {
                    if (!NpcDialogueSessionManager.openDialogue(serverPlayer, config.dialogueId, this)) {
                        NpcPayloads.sendOpenTrade(serverPlayer, this);
                    }
                } else {
                    NpcPayloads.sendOpenTrade(serverPlayer, this);
                }
                return InteractionResult.SUCCESS;
            }
            default -> { // DIALOGUE
                if (config.witness.enabled && WitnessPatch.getValidMemory(this) != null
                        && (config.dialogueId.isEmpty() || serverPlayer.isShiftKeyDown())) {
                    WitnessPatch.openWitnessOrDefault(serverPlayer, this);
                    return InteractionResult.SUCCESS;
                }
                if (!config.dialogueId.isEmpty()) {
                    NpcDialogueSessionManager.openDialogue(serverPlayer, config.dialogueId, this);
                    return InteractionResult.SUCCESS;
                }
                if (NpcModuleRegistry.hasInteractiveService(this)) {
                    NpcModuleRegistry.openServiceHub(serverPlayer, this);
                    return InteractionResult.SUCCESS;
                }
                if (!config.trades.isEmpty()) {
                    NpcPayloads.sendOpenTrade(serverPlayer, this);
                    return InteractionResult.SUCCESS;
                }
                return InteractionResult.PASS;
            }
        }
    }

    public boolean canReceiveHits() {
        return isAlive() && isKillable() && !isHiddenByRespawn();
    }

    @Override
    public boolean isValidTarget(Player attacker, HitType type) {
        return canReceiveHits();
    }

    @Override
    public HitPriority getTargetPriority(HitType type) {
        return HitPriority.PRIMARY;
    }

    @Override
    public boolean onWeaponHit(Player attacker, HitType type) {
        if (!canReceiveHits()) return false;
        killByWeapon(attacker, null);
        return true;
    }

    public void killByWeapon(@Nullable Player attacker, @Nullable ResourceLocation deathReason) {
        if (level().isClientSide() || !canReceiveHits() || weaponDeathHandled) {
            return;
        }
        weaponDeathHandled = true;
        io.wifi.starrailexpress.game.MeleeHitFeedback.confirm(attacker, this);
        handleNpcDeath(attacker, deathReason);
    }

    @Override
    public boolean isPushable() {
        return !"STATIONARY".equals(config.movementMode) && !isHiddenByRespawn();
    }

    @Override
    public boolean isPickable() {
        return !isHiddenByRespawn();
    }

    @Override
    public boolean canBeHitByProjectile() {
        return canReceiveHits();
    }

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        if (isHiddenByRespawn()) return true;
        if (!isKillable() && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return true;
        }
        return super.isInvulnerableTo(source);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (level().isClientSide()) return false;
        if (source.getEntity() instanceof Player attacker
                && attacker.isCreative()
                && attacker.getMainHandItem().getItem() instanceof NpcEditorToolItem) {
            return false;
        }
        if (!isKillable() && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return false;
        }
        boolean hit = super.hurt(source, amount);
        if (hit) {
            ServerPlayer attackerSp = source.getEntity() instanceof ServerPlayer sp ? sp : null;
            if (!config.onHurtFunction.isEmpty() || !config.onHurtCommand.isEmpty()) {
                NpcCommandExecutor.executeAction(level().getServer(), this, attackerSp,
                        config.name, config.onHurtFunction, config.onHurtCommand, "");
            }
            if (config.flee.enabled && this.isAlive()) {
                Vec3 from = source.getEntity() != null ? source.getEntity().position() : position();
                FleePatch.triggerFlee(this, from, config);
            }
        }
        return hit;
    }

    @Override
    public void die(DamageSource source) {
        if (!level().isClientSide() && !weaponDeathHandled) {
            weaponDeathHandled = true;
            Player attacker = source.getEntity() instanceof Player p ? p : null;
            handleNpcDeath(attacker, null);
            return;
        }
        super.die(source);
    }

    private void handleNpcDeath(@Nullable Player attacker, @Nullable ResourceLocation deathReason) {
        if (!(level() instanceof ServerLevel serverLevel)) return;
        ServerPlayer attackerSp = attacker instanceof ServerPlayer sp ? sp : null;

        if (!config.onDeathFunction.isEmpty() || !config.onDeathCommand.isEmpty()) {
            NpcCommandExecutor.executeAction(serverLevel.getServer(), this, attackerSp,
                    config.name, config.onDeathFunction, config.onDeathCommand, "");
        }
        if (attackerSp != null && config.rewardCoinsOnKill > 0) {
            SREPlayerShopComponent.KEY.get(attackerSp).addToBalance(config.rewardCoinsOnKill);
        }

        // 掉落自定义掉落物
        for (NpcDropEntry entry : config.drops) {
            if (entry.item.isEmpty()) continue;
            if (getRandom().nextDouble() <= entry.chance) {
                int count = entry.minCount >= entry.maxCount
                        ? entry.minCount
                        : entry.minCount + getRandom().nextInt(entry.maxCount - entry.minCount + 1);
                ItemStack dropStack = NpcItemStackHelper.toItemStack(entry.item, serverLevel.registryAccess());
                if (!dropStack.isEmpty()) {
                    dropStack.setCount(Math.min(dropStack.getMaxStackSize(), count));
                    spawnAtLocation(dropStack);
                }
            }
        }
        if (config.dropEquipmentOnDeath) {
            for (EquipmentSlot slot : EquipmentSlot.values()) {
                ItemStack eq = getItemBySlot(slot);
                if (!eq.isEmpty()) {
                    spawnAtLocation(eq.copy());
                    setItemSlot(slot, ItemStack.EMPTY);
                }
            }
        }

        if (config.spawnCorpseOnDeath) {
            spawnTempCorpse(serverLevel, attacker, deathReason);
        }

        if (config.respawnDelayTicks >= 0) {
            this.entityData.set(HIDDEN_RESPAWN, true);
            this.respawnTicksRemaining = config.respawnDelayTicks;
            this.setInvisible(true);
            this.setHealth(this.getMaxHealth());
            this.getNavigation().stop();
        } else {
            this.discard();
        }

        if (attackerSp != null && config.killable && !config.persistentLobby
                && config.faction == NpcConfigData.Faction.CIVILIAN) {
            XiaoNaoHandler.onCivilianNpcKilled(serverLevel, attackerSp, deathReason);
        }
    }

    private void respawnNow() {
        this.weaponDeathHandled = false;
        this.entityData.set(HIDDEN_RESPAWN, false);
        this.setInvisible(false);
        this.setHealth(this.getMaxHealth());
        this.witnessMemories.clear();
        this.seenCorpseIds.clear();
        this.entityData.set(WITNESS_ALERT, false);
        this.clearFleeState();
        this.clearGuardState();
        this.moduleCooldownUntil.clear();
        this.npcGlobalCooldownUntil.clear();
        this.modulePlayerCounts.clear();
        NpcModuleRegistry.resetAll(this);
        Vec3 anchor = getSpawnAnchor();
        this.moveTo(anchor.x, anchor.y, anchor.z, spawnYaw, 0.0f);
        this.applyEquipmentSlots();
        this.resetMovementState();
        this.spawnedEventFired = false;
    }

    private void spawnTempCorpse(ServerLevel level, @Nullable Player attacker, @Nullable ResourceLocation deathReason) {
        var body = TMMEntities.PLAYER_BODY.create(level);
        if (body == null) return;
        body.setCustomName(Component.literal(config.name));
        body.setCustomNameVisible(true);
        getResolvedSkinUuid().ifPresent(body::setPlayerUuid);
        var comp = body.getComponent();
        comp.setDeathReason(deathReason != null ? deathReason.toString() : "starrailexpress:generic", false);
        if (attacker != null) {
            comp.setKillerUuid(attacker.getUUID(), false);
        }
        comp.setOwnerName(config.name, false);
        body.setNonInteractable(true);
        if (body.getAttribute(Attributes.SCALE) != null) {
            body.getAttribute(Attributes.SCALE).setBaseValue(config.scale);
        }
        body.moveTo(getX(), getY(), getZ(), getYRot(), 0.0F);
        level.addFreshEntity(body);
        comp.sync();
        TrainDummyCorpses.track(body, 600);
    }

    @Override
    protected EntityDimensions getDefaultDimensions(Pose pose) {
        return EntityDimensions.scalable(0.6F, 1.8F);
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    public @Nullable BlockPos getBoundSpawnBlockPos() {
        return BlockPos.containing(getSpawnAnchor());
    }
}
