package io.wifi.starrailexpress.game.modes.doors.map;

import com.mojang.math.Transformation;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerMoodComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.content.block.FacingLightBlock;
import io.wifi.starrailexpress.content.block.SmallDoorBlock;
import io.wifi.starrailexpress.content.block.ToggleableFacingLightBlock;
import io.wifi.starrailexpress.content.block_entity.BeveragePlateBlockEntity;
import io.wifi.starrailexpress.content.block_entity.SmallDoorBlockEntity;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.modes.doors.DoorBlindnessController;
import io.wifi.starrailexpress.game.modes.doors.DoorCombatManager;
import io.wifi.starrailexpress.game.modes.doors.DoorScalingProfile;
import io.wifi.starrailexpress.game.modes.doors.SREDoorGameMode;
import io.wifi.starrailexpress.game.modes.doors.item.DoorItems;
import io.wifi.starrailexpress.game.modes.doors.killer.DoorKillerRoles;
import io.wifi.starrailexpress.index.TMMBlocks;
import io.wifi.starrailexpress.index.TMMSounds;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.Clearable;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.*;

/**
 * 100 关滑动窗口程序化酒店管理器 + 动态规模 Void 惩罚 + 集结门 + 圣光休整区 + 餐盘续供 + 群体电梯撤离。
 */
public final class DoorMapManager {
    private static final int RALLY_COUNTDOWN_TICKS = 240; // 集结门最长等待 12 秒自动解锁
    private static final int ELEVATOR_EMERGENCY_TICKS = 300; // 第 100 关电梯最长等待 15 秒紧急升空
    private static final int ELEVATOR_FAST_HOLD_TICKS = 60; // 过半数集齐保持 3 秒立即撤离
    /** 停电默认时长（20 秒）：到期自动复电，避免房间永久黑暗导致玩家一直黑屏。 */
    public static final int DEFAULT_BLACKOUT_TICKS = 400;

    private final BlockPos baseOrigin;
    private final long seed;
    private DoorScalingProfile scalingProfile;
    private final List<DoorRoomPlanner.PlannedRoom> plannedRooms;
    private final Map<Integer, DoorRoomInstance> activeRooms = new LinkedHashMap<>();

    private final Deque<DoorRoomTemplates.CompiledRoom> buildQueue = new ArrayDeque<>();
    private DoorRoomTemplates.CompiledRoom currentBuildTask;
    private int currentBuildCursor = 0;

    private final Deque<DoorRoomInstance> cullQueue = new ArrayDeque<>();
    private DoorRoomInstance currentCullRoom;
    private int cullX, cullY, cullZ;

    private int highestScheduledRoom = -1;
    private int highestOpenedDoor = 0;
    private boolean elevatorUnlocked = false;
    private int elevatorGroupStayTicks = 0;
    private long elevatorEmergencyDeadlineTick = -1L;

    private final Map<UUID, Long> voidWarningTicks = new HashMap<>();
    private final Map<Integer, Long> flickerEndTicks = new HashMap<>();
    private final Map<Integer, Long> darkDoubledUntil = new HashMap<>();
    private final Map<Integer, Long> blackoutUntilTicks = new HashMap<>();
    private final List<SeekHazard> seekHazards = new ArrayList<>();
    private final List<SnareTrap> snareTraps = new ArrayList<>();

    public record SeekHazard(BlockPos center, long expireTick) {
    }

    public record SnareTrap(BlockPos pos, UUID ownerKiller, long expireTick) {
    }

    public DoorMapManager(BlockPos baseOrigin, long seed) {
        this(baseOrigin, seed, DoorScalingProfile.forPlayerCount(12));
    }

    public DoorMapManager(BlockPos baseOrigin, long seed, DoorScalingProfile scalingProfile) {
        this.baseOrigin = baseOrigin;
        this.seed = seed;
        this.scalingProfile = scalingProfile != null ? scalingProfile : DoorScalingProfile.forPlayerCount(12);
        this.plannedRooms = DoorRoomPlanner.planSequence(seed, this.scalingProfile);
    }

    public DoorScalingProfile getScalingProfile() {
        return scalingProfile;
    }

    public void setScalingProfile(DoorScalingProfile scalingProfile) {
        if (scalingProfile != null) {
            this.scalingProfile = scalingProfile;
        }
    }

    public BlockPos getBaseOrigin() {
        return baseOrigin;
    }

    public long getSeed() {
        return seed;
    }

    public int getHighestOpenedDoor() {
        return highestOpenedDoor;
    }

    public boolean isElevatorUnlocked() {
        return elevatorUnlocked;
    }

    public DoorRoomInstance getRoom(int num) {
        return activeRooms.get(num);
    }

    public Collection<DoorRoomInstance> getActiveRooms() {
        return activeRooms.values();
    }

    /**
     * Door 模式统一出生点：0 号接待大厅入口；首个房间尚未建成时退回程序化原点的兜底站位。
     * 开局传送、复生、回房间都必须落在这里。
     */
    public BlockPos resolveSpawnPoint() {
        DoorRoomInstance lobby = activeRooms.get(0);
        return lobby != null ? lobby.entrySpawnPos : baseOrigin.offset(0, 1, 3);
    }

    public DoorRoomTemplates.CompiledRoom compileRoom(int num) {
        if (num < 0 || num >= plannedRooms.size()) {
            return null;
        }
        highestScheduledRoom = Math.max(highestScheduledRoom, num);
        return DoorRoomTemplates.compile(baseOrigin, plannedRooms.get(num), seed, scalingProfile);
    }

    public void registerBuiltRoom(DoorRoomInstance room) {
        activeRooms.put(room.roomNumber, room);
    }

    public AABB computeActivePlayArea() {
        if (activeRooms.isEmpty()) {
            return new AABB(baseOrigin.getX() - 24, baseOrigin.getY(), baseOrigin.getZ() - 4,
                    baseOrigin.getX() + 24, baseOrigin.getY() + 14, baseOrigin.getZ() + 150);
        }
        double minX = Double.POSITIVE_INFINITY, minY = Double.POSITIVE_INFINITY, minZ = Double.POSITIVE_INFINITY;
        double maxX = Double.NEGATIVE_INFINITY, maxY = Double.NEGATIVE_INFINITY, maxZ = Double.NEGATIVE_INFINITY;
        for (DoorRoomInstance r : activeRooms.values()) {
            minX = Math.min(minX, r.worldBounds.minX);
            minY = Math.min(minY, r.worldBounds.minY);
            minZ = Math.min(minZ, r.worldBounds.minZ);
            maxX = Math.max(maxX, r.worldBounds.maxX);
            maxY = Math.max(maxY, r.worldBounds.maxY);
            maxZ = Math.max(maxZ, r.worldBounds.maxZ);
        }
        return new AABB(minX, minY, minZ, maxX, maxY, maxZ).inflate(4.0, 2.0, 4.0);
    }

    public DoorRoomInstance findRoomAt(BlockPos pos) {
        return findRoomAt(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
    }

    public DoorRoomInstance findRoomAt(double x, double y, double z) {
        for (DoorRoomInstance room : activeRooms.values()) {
            if (room.contains(x, y, z)) {
                return room;
            }
        }
        return null;
    }

    public int resolvePlayerRoomNumber(ServerPlayer player) {
        DoorRoomInstance room = findRoomAt(player.getX(), player.getY(), player.getZ());
        if (room != null) {
            return room.roomNumber;
        }
        return Math.max(0, highestOpenedDoor - 1);
    }

    public boolean isPlayerInDarkRoom(ServerPlayer player) {
        DoorRoomInstance room = findRoomAt(player.getX(), player.getY(), player.getZ());
        return room != null && room.darkRoom;
    }

    public boolean isDarkDrainDoubled(ServerPlayer player) {
        DoorRoomInstance room = findRoomAt(player.getX(), player.getY(), player.getZ());
        if (room == null) return false;
        Long until = darkDoubledUntil.get(room.roomNumber);
        return until != null && player.level().getGameTime() < until;
    }

    public boolean isInSafeMilestoneShop(ServerPlayer player) {
        DoorRoomInstance room = findRoomAt(player.getX(), player.getY(), player.getZ());
        if (room == null) return false;
        return room.plan.type() == DoorRoomPlanner.RoomType.RECEPTION_LOBBY
                || room.plan.type() == DoorRoomPlanner.RoomType.INFIRMARY_OUTPOST
                || room.plan.type() == DoorRoomPlanner.RoomType.JEFF_SHOP
                || room.plan.type() == DoorRoomPlanner.RoomType.GUIDING_CHAPEL;
    }

    public void enqueueAheadIfNeeded(int targetHighest) {
        int maxTarget = Math.min(DoorRoomPlanner.TOTAL_DOORS, targetHighest + scalingProfile.preBuildAhead());
        for (int n = highestScheduledRoom + 1; n <= maxTarget; n++) {
            DoorRoomTemplates.CompiledRoom compiled = compileRoom(n);
            if (compiled != null) {
                buildQueue.addLast(compiled);
            }
        }
        int cullLimit = targetHighest - scalingProfile.cullBehind();
        for (DoorRoomInstance room : new ArrayList<>(activeRooms.values())) {
            if (!room.culled && room.roomNumber <= cullLimit) {
                room.culled = true;
                cullQueue.addLast(room);
            }
        }
    }

    public void tick(ServerLevel level, SREDoorGameMode mode, SREGameWorldComponent game) {
        processStreamingBuild(level);
        processStreamingCull(level);
        tickFlickerLights(level);
        tickRoomBlackouts(level);
        tickHazardsAndTraps(level, mode, game);
        long now = level.getGameTime();
        if (now % 8L == 0L) {
            tickSanctuaryBeaconAnimations(level, now);
        }
        if (now % 10L == 0L) {
            tickVoidLagCheck(level, mode, game);
        }
        if (now % 20L == 0L) {
            tickSanctuaryHealing(level, game);
        }
        if (now % 120L == 0L) {
            tickPlatterAutoRefill(level);
        }
        if (elevatorUnlocked) {
            tickElevatorExtraction(level, mode, game);
        }
    }

    private void processStreamingBuild(ServerLevel level) {
        int budget = scalingProfile.streamBlocksPerTick();
        while (budget > 0) {
            if (currentBuildTask == null) {
                currentBuildTask = buildQueue.pollFirst();
                currentBuildCursor = 0;
                if (currentBuildTask == null) {
                    return;
                }
            }
            var placements = currentBuildTask.placements();
            while (currentBuildCursor < placements.size() && budget > 0) {
                var bp = placements.get(currentBuildCursor++);
                BlockEntity be = level.getBlockEntity(bp.pos());
                if (be != null) {
                    Clearable.tryClear(be);
                    level.removeBlockEntity(bp.pos());
                }
                level.setBlock(bp.pos(), bp.state(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                budget--;
            }
            if (currentBuildCursor >= placements.size()) {
                for (var post : currentBuildTask.postTasks()) {
                    post.accept(level);
                }
                registerBuiltRoom(currentBuildTask.instance());
                currentBuildTask = null;
                currentBuildCursor = 0;
            }
        }
    }

    private void processStreamingCull(ServerLevel level) {
        int budget = scalingProfile.streamBlocksPerTick();
        BlockPos.MutableBlockPos mpos = new BlockPos.MutableBlockPos();
        while (budget > 0) {
            if (currentCullRoom == null) {
                currentCullRoom = cullQueue.pollFirst();
                if (currentCullRoom == null) {
                    return;
                }
                for (UUID id : currentCullRoom.spawnedEntityIds) {
                    Entity e = level.getEntity(id);
                    if (e != null) e.discard();
                }
                currentCullRoom.spawnedEntityIds.clear();
                activeRooms.remove(currentCullRoom.roomNumber);
                var p = currentCullRoom.plan;
                cullX = baseOrigin.getX() + p.minX();
                cullY = baseOrigin.getY() + p.minY();
                cullZ = baseOrigin.getZ() + p.minZ();
            }
            var p = currentCullRoom.plan;
            int maxX = baseOrigin.getX() + p.maxX();
            int maxY = baseOrigin.getY() + p.maxY();
            int maxZ = baseOrigin.getZ() + p.maxZ();
            while (cullY <= maxY && budget > 0) {
                mpos.set(cullX, cullY, cullZ);
                BlockEntity be = level.getBlockEntity(mpos);
                if (be != null) {
                    Clearable.tryClear(be);
                    level.removeBlockEntity(mpos);
                }
                if (!level.getBlockState(mpos).isAir()) {
                    level.setBlock(mpos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                }
                budget--;
                cullX++;
                if (cullX > maxX) {
                    cullX = baseOrigin.getX() + p.minX();
                    cullZ++;
                    if (cullZ > maxZ) {
                        cullZ = baseOrigin.getZ() + p.minZ();
                        cullY++;
                    }
                }
            }
            if (cullY > maxY) {
                currentCullRoom = null;
            }
        }
    }

    private void tickSanctuaryBeaconAnimations(ServerLevel level, long now) {
        float angle = (now % 200L) * (Mth.TWO_PI / 200.0f);
        float bob = Mth.sin(angle * 2.0f) * 0.10f;
        for (int num : new int[]{25, 75}) {
            DoorRoomInstance room = activeRooms.get(num);
            if (room == null) continue;
            if (room.sanctuaryCrystalId != null && level.getEntity(room.sanctuaryCrystalId) instanceof Display.BlockDisplay core) {
                core.setTransformationInterpolationDelay(0);
                core.setTransformationInterpolationDuration(8);
                Quaternionf rot = new Quaternionf().rotateY(angle * 1.4f).rotateX(0.62f).rotateZ(0.62f);
                Vector3f half = new Vector3f(-0.26f, -0.26f, -0.26f);
                rot.transform(half);
                core.setTransformation(new Transformation(
                        new Vector3f(half.x, half.y + bob, half.z), rot, new Vector3f(0.52f, 0.52f, 0.52f), new Quaternionf()));
            }
            if (room.sanctuaryRingId != null && level.getEntity(room.sanctuaryRingId) instanceof Display.BlockDisplay ring) {
                ring.setTransformationInterpolationDelay(0);
                ring.setTransformationInterpolationDuration(8);
                Quaternionf rot = new Quaternionf().rotateY(-angle).rotateX(0.35f * Mth.cos(angle));
                Vector3f half = new Vector3f(-0.46f, -0.06f, -0.46f);
                rot.transform(half);
                ring.setTransformation(new Transformation(
                        new Vector3f(half.x, half.y + bob * 0.5f, half.z), rot, new Vector3f(0.92f, 0.12f, 0.92f), new Quaternionf()));
            }
        }
    }

    private void tickSanctuaryHealing(ServerLevel level, SREGameWorldComponent game) {
        for (int num : new int[]{25, 75}) {
            DoorRoomInstance room = activeRooms.get(num);
            if (room == null || room.healingSanctuaryPositions.isEmpty()) continue;
            BlockPos sumCenter = room.entrySpawnPos;
            for (BlockPos p : room.healingSanctuaryPositions) {
                level.sendParticles(ParticleTypes.END_ROD, p.getX() + 0.5, p.getY() + 0.35, p.getZ() + 0.5,
                        1, 0.25, 0.2, 0.25, 0.01);
                sumCenter = p;
            }
            AABB zone = AABB.encapsulatingFullBlocks(
                    new BlockPos(sumCenter.getX() - 2, sumCenter.getY(), sumCenter.getZ() - 2),
                    new BlockPos(sumCenter.getX() + 2, sumCenter.getY() + 3, sumCenter.getZ() + 2));
            for (ServerPlayer sp : level.players()) {
                if (!GameUtils.isPlayerAliveAndSurvival(sp) || DoorKillerRoles.isDoorKiller(game.getRole(sp))) {
                    continue;
                }
                DoorRoomInstance pr = findRoomAt(sp.getX(), sp.getY(), sp.getZ());
                if (pr == room && inAnySanctuaryPad(sp, room.healingSanctuaryPositions)) {
                    if (sp.getHealth() < sp.getMaxHealth()) {
                        sp.heal(1.0f);
                    }
                    SREPlayerMoodComponent mood = SREPlayerMoodComponent.KEY.get(sp);
                    if (mood.getMood() < 1.0f) {
                        mood.addMood(0.04f);
                        mood.sync();
                    }
                } else if (zone.contains(sp.position())) {
                    sp.heal(1.0f);
                }
            }
        }
    }

    private static boolean inAnySanctuaryPad(ServerPlayer sp, Set<BlockPos> pads) {
        for (BlockPos p : pads) {
            if (sp.distanceToSqr(p.getX() + 0.5, p.getY(), p.getZ() + 0.5) <= 2.2 * 2.2) {
                return true;
            }
        }
        return false;
    }

    private void tickPlatterAutoRefill(ServerLevel level) {
        int maxRefills = Math.max(1, scalingProfile.platterRefillCharges());
        for (DoorRoomInstance room : activeRooms.values()) {
            if (room.platterRefillsUsed >= maxRefills) continue;
            boolean refilledAny = false;
            for (BlockPos fp : room.foodPlatterPositions) {
                if (level.hasChunkAt(fp) && level.getBlockEntity(fp) instanceof BeveragePlateBlockEntity plate
                        && plate.getStoredItems().isEmpty()) {
                    DoorRoomTemplates.refillFoodPlate(plate);
                    refilledAny = true;
                }
            }
            for (BlockPos dp : room.drinkTrayPositions) {
                if (level.hasChunkAt(dp) && level.getBlockEntity(dp) instanceof BeveragePlateBlockEntity plate
                        && plate.getStoredItems().isEmpty()) {
                    DoorRoomTemplates.refillDrinkPlate(plate);
                    refilledAny = true;
                }
            }
            if (refilledAny) {
                room.platterRefillsUsed++;
            }
        }
    }

    private void tickFlickerLights(ServerLevel level) {
        long now = level.getGameTime();
        Iterator<Map.Entry<Integer, Long>> it = flickerEndTicks.entrySet().iterator();
        while (it.hasNext()) {
            var entry = it.next();
            DoorRoomInstance room = activeRooms.get(entry.getKey());
            if (room == null || now >= entry.getValue()) {
                if (room != null) {
                    setRoomLights(level, room, !room.darkRoom);
                }
                it.remove();
                continue;
            }
            if (now % 4L == 0L) {
                boolean lit = ((now / 4L) % 2L) == 0L;
                setRoomLights(level, room, lit);
            }
        }
    }

    public void triggerRoomFlicker(ServerLevel level, int roomNum, int durationTicks) {
        long until = level.getGameTime() + durationTicks;
        flickerEndTicks.merge(roomNum, until, Math::max);
    }

    public void setRoomBlackout(ServerLevel level, int roomNum, boolean darkDrainDoubled, int doubledTicks) {
        setRoomBlackout(level, roomNum, darkDrainDoubled, doubledTicks, DEFAULT_BLACKOUT_TICKS);
    }

    /**
     * 房间停电：熄灯并把房间标记为暗房。
     * 停电必须在 blackoutTicks 后自动复电，否则房间会永久停留在黑暗里（玩家几乎全黑 + SAN 持续流失）。
     */
    public void setRoomBlackout(ServerLevel level, int roomNum, boolean darkDrainDoubled, int doubledTicks,
                                int blackoutTicks) {
        DoorRoomInstance room = activeRooms.get(roomNum);
        if (room == null) return;
        room.darkRoom = true;
        setRoomLights(level, room, false);
        if (darkDrainDoubled) {
            darkDoubledUntil.put(roomNum, level.getGameTime() + doubledTicks);
        }
        if (blackoutTicks > 0) {
            blackoutUntilTicks.merge(roomNum, level.getGameTime() + blackoutTicks, Math::max);
        }
    }

    /**
     * 停电到期复电：恢复房间原本的明暗状态（温室等天生暗房继续保持黑暗）。
     */
    private void tickRoomBlackouts(ServerLevel level) {
        if (blackoutUntilTicks.isEmpty()) {
            return;
        }
        long now = level.getGameTime();
        Iterator<Map.Entry<Integer, Long>> it = blackoutUntilTicks.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Integer, Long> entry = it.next();
            if (now < entry.getValue()) {
                continue;
            }
            it.remove();
            DoorRoomInstance room = activeRooms.get(entry.getKey());
            if (room == null) {
                continue;
            }
            room.darkRoom = room.initialDark;
            setRoomLights(level, room, !room.darkRoom);
        }
    }

    public void setRoomLights(ServerLevel level, DoorRoomInstance room, boolean lit) {
        for (BlockPos pos : room.lampPositions) {
            if (!level.hasChunkAt(pos)) continue;
            BlockState state = level.getBlockState(pos);
            if (state.hasProperty(ToggleableFacingLightBlock.LIT) && state.hasProperty(FacingLightBlock.ACTIVE)) {
                level.setBlock(pos, state.setValue(ToggleableFacingLightBlock.LIT, lit)
                        .setValue(FacingLightBlock.ACTIVE, lit), Block.UPDATE_CLIENTS);
            }
        }
    }

    public void addSeekHazard(BlockPos center, long expireTick) {
        seekHazards.add(new SeekHazard(center, expireTick));
    }

    public void addSnareTrap(BlockPos pos, UUID ownerKiller, long expireTick) {
        int cap = Math.max(6, scalingProfile.maxSnareTraps());
        while (snareTraps.size() >= cap) {
            snareTraps.removeFirst();
        }
        snareTraps.add(new SnareTrap(pos, ownerKiller, expireTick));
    }

    private void tickHazardsAndTraps(ServerLevel level, SREDoorGameMode mode, SREGameWorldComponent game) {
        long now = level.getGameTime();
        seekHazards.removeIf(h -> now >= h.expireTick());
        snareTraps.removeIf(t -> now >= t.expireTick());

        if (now % 5L == 0L) {
            for (SnareTrap trap : snareTraps) {
                level.sendParticles(ParticleTypes.SMOKE,
                        trap.pos().getX() + 0.5, trap.pos().getY() + 0.15, trap.pos().getZ() + 0.5,
                        2, 0.25, 0.05, 0.25, 0.0);
            }
        }
        if (now % 10L == 0L) {
            for (SeekHazard hz : seekHazards) {
                level.sendParticles(ParticleTypes.SQUID_INK,
                        hz.center().getX() + 0.5, hz.center().getY() + 0.4, hz.center().getZ() + 0.5,
                        6, 1.5, 0.2, 1.5, 0.01);
            }
        }

        if (now % 10L != 0L) {
            return;
        }
        for (ServerPlayer player : level.players()) {
            if (!GameUtils.isPlayerAliveAndSurvival(player) || DoorKillerRoles.isDoorKiller(game.getRole(player))) {
                continue;
            }
            for (SeekHazard hz : seekHazards) {
                if (player.distanceToSqr(Vec3.atCenterOf(hz.center())) <= 2.4 * 2.4) {
                    player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 25, 1, false, true, false));
                    SREPlayerMoodComponent.KEY.get(player).addMood(-0.02f);
                }
            }
            Iterator<SnareTrap> trapIt = snareTraps.iterator();
            while (trapIt.hasNext()) {
                SnareTrap trap = trapIt.next();
                if (player.distanceToSqr(Vec3.atCenterOf(trap.pos())) <= 1.25 * 1.25) {
                    trapIt.remove();
                    player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 50, 9, false, true, true));
                    ServerPlayer owner = level.getServer().getPlayerList().getPlayer(trap.ownerKiller());
                    DoorCombatManager.damageSurvivor(mode, player, 4.0f, owner,
                            ResourceLocation.fromNamespaceAndPath("starrailexpress", "door_snare"));
                    level.playSound(null, player.blockPosition(), SoundEvents.IRON_TRAPDOOR_CLOSE, SoundSource.HOSTILE, 1.0F, 0.8F);
                    player.displayClientMessage(Component.translatable("message.sre.door_mode.snare_hit")
                            .withStyle(ChatFormatting.RED), true);
                    if (owner != null) {
                        owner.displayClientMessage(Component.translatable("message.sre.door_mode.snare_notify",
                                player.getName()).withStyle(ChatFormatting.GOLD), true);
                    }
                    break;
                }
            }
        }
    }

    private void tickVoidLagCheck(ServerLevel level, SREDoorGameMode mode, SREGameWorldComponent game) {
        long now = level.getGameTime();
        int threshold = scalingProfile.voidLagThreshold();
        int graceTicks = scalingProfile.voidGraceTicks();
        float dmg = scalingProfile.voidDamage();

        for (ServerPlayer player : level.players()) {
            UUID uuid = player.getUUID();
            if (!GameUtils.isPlayerAliveAndSurvival(player) || DoorKillerRoles.isDoorKiller(game.getRole(player))) {
                voidWarningTicks.remove(uuid);
                DoorBlindnessController.removeBlindEffects(player);
                continue;
            }
            int pDoor = resolvePlayerRoomNumber(player);
            if (highestOpenedDoor - pDoor >= threshold) {
                Long startedAt = voidWarningTicks.get(uuid);
                if (startedAt == null) {
                    voidWarningTicks.put(uuid, now);
                    // 落后警告：黑暗效果必须可见（粒子 + HUD 图标），否则玩家只看到黑屏却不知原因
                    DoorBlindnessController.applyBlindness(player, graceTicks + 15, false);
                    player.playNotifySound(SoundEvents.WARDEN_SONIC_BOOM, SoundSource.HOSTILE, 0.7F, 0.65F);
                    mode.sendVoidAlert(player);
                } else if (now - startedAt >= graceTicks) {
                    voidWarningTicks.remove(uuid);
                    // 惩罚已结算：立刻解除黑暗，禁止残留黑屏
                    DoorBlindnessController.removeBlindEffects(player);
                    int targetRoomNum = Math.max(0, highestOpenedDoor - 1);
                    DoorRoomInstance targetRoom = activeRooms.get(targetRoomNum);
                    if (targetRoom != null) {
                        if (mode.getClosetManager().isHiding(uuid)) {
                            mode.getClosetManager().exitWardrobe(level, player, true);
                        }
                        BlockPos tp = targetRoom.entrySpawnPos;
                        player.teleportTo(level, tp.getX() + 0.5, tp.getY() + 0.1, tp.getZ() + 0.5,
                                Set.of(), 0f, 0f);
                    }
                    DoorCombatManager.damageSurvivor(mode, player, dmg, null,
                            ResourceLocation.fromNamespaceAndPath("starrailexpress", "door_void"));
                    player.displayClientMessage(Component.translatable("message.sre.door_mode.void_hit", Math.round(dmg))
                            .withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.BOLD), true);
                }
            } else {
                // 追平进度：立刻解除黑暗，禁止残留黑屏
                voidWarningTicks.remove(uuid);
                DoorBlindnessController.removeBlindEffects(player);
            }
        }
    }

    private void tickElevatorExtraction(ServerLevel level, SREDoorGameMode mode, SREGameWorldComponent game) {
        DoorRoomInstance room100 = activeRooms.get(DoorRoomPlanner.TOTAL_DOORS);
        if (room100 == null || room100.elevatorZonePositions.isEmpty()) return;

        long now = level.getGameTime();
        int livingGood = 0;
        List<ServerPlayer> onPadPlayers = new ArrayList<>();
        for (ServerPlayer player : level.players()) {
            if (!GameUtils.isPlayerAliveAndSurvival(player) || DoorKillerRoles.isDoorKiller(game.getRole(player))) {
                continue;
            }
            livingGood++;
            for (BlockPos pad : room100.elevatorZonePositions) {
                if (player.distanceToSqr(Vec3.atCenterOf(pad)) <= 2.3 * 2.3) {
                    onPadPlayers.add(player);
                    break;
                }
            }
        }

        if (onPadPlayers.isEmpty()) {
            elevatorGroupStayTicks = 0;
            elevatorEmergencyDeadlineTick = -1L;
            return;
        }

        if (elevatorEmergencyDeadlineTick < 0L) {
            elevatorEmergencyDeadlineTick = now + ELEVATOR_EMERGENCY_TICKS;
            broadcast(level, Component.translatable("message.sre.door_mode.elevator_boarding",
                    ELEVATOR_EMERGENCY_TICKS / 20).withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD));
        }

        int requiredFast = scalingProfile.requiredElevatorSurvivors(livingGood);
        if (onPadPlayers.size() >= requiredFast) {
            elevatorGroupStayTicks++;
            if (elevatorGroupStayTicks % 20 == 1) {
                int sec = Math.max(1, (ELEVATOR_FAST_HOLD_TICKS - elevatorGroupStayTicks + 19) / 20);
                Component fastMsg = Component.translatable("message.sre.door_mode.elevator_fast_depart",
                        onPadPlayers.size(), requiredFast, sec).withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD);
                for (ServerPlayer sp : onPadPlayers) {
                    sp.displayClientMessage(fastMsg, true);
                }
            }
            if (elevatorGroupStayTicks >= ELEVATOR_FAST_HOLD_TICKS) {
                mode.triggerSurvivorsEscapedWin(level, onPadPlayers.getFirst());
                return;
            }
        } else {
            elevatorGroupStayTicks = 0;
            if (now % 20L == 0L) {
                int remain = (int) Math.max(1L, (elevatorEmergencyDeadlineTick - now + 19L) / 20L);
                Component waitMsg = Component.translatable("message.sre.door_mode.elevator_countdown_group",
                        remain, onPadPlayers.size(), requiredFast).withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD);
                for (ServerPlayer sp : level.players()) {
                    if (GameUtils.isPlayerAliveAndSurvival(sp) && !DoorKillerRoles.isDoorKiller(game.getRole(sp))) {
                        sp.displayClientMessage(waitMsg, true);
                    }
                }
            }
        }

        if (now >= elevatorEmergencyDeadlineTick) {
            mode.triggerSurvivorsEscapedWin(level, onPadPlayers.getFirst());
        }
    }

    /**
     * 处理 Door 模式内的方格交互（关卡木门、集结门检查、伪门、谜题拉杆开关）。
     */
    public InteractionResult handleBlockUse(ServerLevel level, ServerPlayer player, BlockPos pos,
                                            SREDoorGameMode mode, SREGameWorldComponent game) {
        DoorRoomInstance room = findRoomAt(pos);
        if (room == null) {
            return InteractionResult.PASS;
        }
        boolean isKiller = DoorKillerRoles.isDoorKiller(game.getRole(player));

        // 1. 谜题拉杆开关（第 50 关图书馆 / 第 100 关配电室 / Figure 死寂封锁）
        if (room.puzzleSwitchPositions.contains(pos)) {
            if (isKiller) {
                return InteractionResult.FAIL;
            }
            if (!room.activatedPuzzleSwitches.add(pos)) {
                return InteractionResult.PASS;
            }
            BlockState s = level.getBlockState(pos);
            if (s.hasProperty(LeverBlock.POWERED)) {
                level.setBlock(pos, s.setValue(LeverBlock.POWERED, true), 3);
            }
            level.playSound(null, pos, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 1.0F, 1.2F);
            int left = room.remainingPuzzleSwitches();
            if (left == 0) {
                room.locked = false;
                if (level.getBlockEntity(room.exitDoorLowerPos) instanceof SmallDoorBlockEntity sbe) {
                    sbe.setKeyName("");
                }
                if (room.roomNumber == DoorRoomPlanner.TOTAL_DOORS) {
                    elevatorUnlocked = true;
                    forceOpenDoor(level, room.exitDoorLowerPos);
                    broadcast(level, Component.translatable("message.sre.door_mode.elevator_ready")
                            .withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD));
                } else {
                    broadcast(level, Component.translatable("message.sre.door_mode.puzzle_unlocked",
                            room.roomNumber + 1).withStyle(ChatFormatting.AQUA));
                }
            } else {
                player.displayClientMessage(Component.translatable("message.sre.door_mode.puzzle_progress", left)
                        .withStyle(ChatFormatting.GOLD), true);
            }
            return InteractionResult.CONSUME;
        }

        // 2. Dupe 伪门判定
        BlockPos lowerClicked = resolveDoorLowerPos(level, pos);
        if (room.fakeDoorNumbers.containsKey(lowerClicked)) {
            if (isKiller) return InteractionResult.FAIL;
            room.fakeDoorNumbers.remove(lowerClicked);
            level.setBlock(lowerClicked, Blocks.DARK_OAK_PLANKS.defaultBlockState(), 3);
            level.setBlock(lowerClicked.above(), Blocks.DARK_OAK_PLANKS.defaultBlockState(), 3);
            level.playSound(null, lowerClicked, SoundEvents.ENDER_DRAGON_GROWL, SoundSource.HOSTILE, 0.9F, 0.65F);
            DoorCombatManager.damageSurvivor(mode, player, 8.0f, null,
                    ResourceLocation.fromNamespaceAndPath("starrailexpress", "door_dupe"));
            SREPlayerMoodComponent.KEY.get(player).addMood(-0.20f);
            player.displayClientMessage(Component.translatable("message.sre.door_mode.dupe_ambush")
                    .withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD), true);
            return InteractionResult.CONSUME;
        }

        // 3. 出口主门推门逻辑（含上锁检验 + 多人集结门校验）
        if (lowerClicked.equals(room.exitDoorLowerPos)) {
            if (isKiller) {
                return InteractionResult.FAIL;
            }
            if (room.locked) {
                if (room.remainingPuzzleSwitches() > 0) {
                    level.playSound(null, lowerClicked, TMMSounds.BLOCK_DOOR_LOCKED, SoundSource.BLOCKS, 1.0F, 1.0F);
                    player.displayClientMessage(Component.translatable("message.sre.door_mode.door_puzzle_locked",
                            room.remainingPuzzleSwitches()).withStyle(ChatFormatting.RED), true);
                    return InteractionResult.FAIL;
                }
                int doorNum = room.roomNumber + 1;
                ItemStack held = player.getMainHandItem();
                boolean unlockedByKey = false;
                if (held.is(DoorItems.DOOR_ROOM_KEY) && DoorItems.getRoomKeyDoorNumber(held) == doorNum) {
                    if (!player.isCreative()) held.shrink(1);
                    unlockedByKey = true;
                } else if (held.is(DoorItems.DOOR_SKELETON_KEY)) {
                    if (!player.isCreative()) {
                        held.hurtAndBreak(1, player, player.getEquipmentSlotForItem(held));
                    }
                    unlockedByKey = true;
                }
                if (!unlockedByKey) {
                    level.playSound(null, lowerClicked, TMMSounds.BLOCK_DOOR_LOCKED, SoundSource.BLOCKS, 1.0F, 1.0F);
                    player.displayClientMessage(Component.translatable("message.sre.door_mode.door_locked",
                            String.format("%04d", doorNum)).withStyle(ChatFormatting.RED), true);
                    return InteractionResult.FAIL;
                }
                room.locked = false;
                if (level.getBlockEntity(lowerClicked) instanceof SmallDoorBlockEntity sbe) {
                    sbe.setKeyName("");
                }
                level.playSound(null, lowerClicked, TMMSounds.ITEM_KEY_DOOR, SoundSource.BLOCKS, 1.0F, 1.0F);
            }

            int nextDoorNum = room.roomNumber + 1;
            if (!room.doorOpened && scalingProfile.rallyCheckpointsEnabled()
                    && DoorScalingProfile.isRallyCheckpointDoor(nextDoorNum)) {
                InteractionResult rallyCheck = checkRallyGate(level, game, player, room, nextDoorNum);
                if (rallyCheck != InteractionResult.PASS) {
                    return rallyCheck;
                }
            }

            if (!room.doorOpened) {
                room.doorOpened = true;
                animateDoorPlaqueOpened(level, room);
                onDoorFirstOpened(level, mode, game, player, nextDoorNum);
            }
            forceOpenDoor(level, lowerClicked);
            return InteractionResult.CONSUME;
        }

        return InteractionResult.PASS;
    }

    private InteractionResult checkRallyGate(ServerLevel level, SREGameWorldComponent game,
                                             ServerPlayer opener, DoorRoomInstance room, int nextDoorNum) {
        int livingGood = 0;
        int nearbyGood = 0;
        for (ServerPlayer sp : level.players()) {
            if (!GameUtils.isPlayerAliveAndSurvival(sp) || DoorKillerRoles.isDoorKiller(game.getRole(sp))) {
                continue;
            }
            livingGood++;
            int pDoor = resolvePlayerRoomNumber(sp);
            if (pDoor >= room.roomNumber - 1 && pDoor <= room.roomNumber + 1) {
                nearbyGood++;
            }
        }
        int required = scalingProfile.requiredRallySurvivors(livingGood);
        if (nearbyGood >= required) {
            return InteractionResult.PASS;
        }
        long now = level.getGameTime();
        if (room.rallyCountdownStartTick < 0L) {
            room.rallyCountdownStartTick = now;
            broadcast(level, Component.translatable("message.sre.door_mode.rally_started",
                    String.format("%04d", nextDoorNum), required, livingGood, RALLY_COUNTDOWN_TICKS / 20)
                    .withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD));
        }
        long elapsed = now - room.rallyCountdownStartTick;
        if (elapsed >= RALLY_COUNTDOWN_TICKS) {
            return InteractionResult.PASS;
        }
        int remainSec = (int) Math.max(1L, (RALLY_COUNTDOWN_TICKS - elapsed + 19L) / 20L);
        level.playSound(null, room.exitDoorLowerPos, SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.BLOCKS, 0.8F, 1.1F);
        opener.displayClientMessage(Component.translatable("message.sre.door_mode.rally_waiting",
                nearbyGood, required, remainSec).withStyle(ChatFormatting.GOLD), true);
        return InteractionResult.CONSUME;
    }

    private static void animateDoorPlaqueOpened(ServerLevel level, DoorRoomInstance room) {
        if (room.doorLabelEntityId != null && level.getEntity(room.doorLabelEntityId) instanceof Display.TextDisplay td) {
            int displayNum = Math.min(DoorRoomPlanner.TOTAL_DOORS, room.roomNumber + 1);
            td.setText(Component.literal(String.format("§a§l✔ %04d", displayNum)));
            td.setTransformationInterpolationDelay(0);
            td.setTransformationInterpolationDuration(6);
            td.setTransformation(new Transformation(
                    new Vector3f(0f, 0.06f, 0f),
                    new Quaternionf().rotationY((float) Math.PI),
                    new Vector3f(1.18f, 1.18f, 1.18f),
                    new Quaternionf()));
        }
    }

    public static void forceOpenDoor(ServerLevel level, BlockPos lowerPos) {
        if (level.getBlockEntity(lowerPos) instanceof SmallDoorBlockEntity sbe && !sbe.isOpen()) {
            BlockState state = level.getBlockState(lowerPos);
            if (state.getBlock() instanceof SmallDoorBlock sb) {
                sb.toggleDoor(state, level, sbe, lowerPos, 600);
            }
        }
    }

    private static BlockPos resolveDoorLowerPos(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof SmallDoorBlock && state.hasProperty(SmallDoorBlock.HALF)) {
            return state.getValue(SmallDoorBlock.HALF) == DoubleBlockHalf.UPPER ? pos.below() : pos;
        }
        return pos;
    }

    private void onDoorFirstOpened(ServerLevel level, SREDoorGameMode mode, SREGameWorldComponent game,
                                   ServerPlayer opener, int nextRoomNum) {
        if (nextRoomNum > highestOpenedDoor) {
            highestOpenedDoor = nextRoomNum;
            enqueueAheadIfNeeded(highestOpenedDoor);
        }
        int killerGold = scalingProfile.killerDoorOpenGold();
        SREPlayerShopComponent.KEY.get(opener).addToBalance(15);
        for (ServerPlayer p : level.players()) {
            if (!GameUtils.isPlayerAliveAndSurvival(p)) continue;
            if (DoorKillerRoles.isDoorKiller(game.getRole(p))) {
                SREPlayerShopComponent.KEY.get(p).addToBalance(killerGold);
            } else if (p != opener) {
                SREPlayerShopComponent.KEY.get(p).addToBalance(8);
            }
        }
        if (nextRoomNum == 25) {
            broadcast(level, Component.translatable("message.sre.door_mode.milestone.outpost")
                    .withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD));
        } else if (nextRoomNum == 50) {
            broadcast(level, Component.translatable("message.sre.door_mode.milestone.library")
                    .withStyle(ChatFormatting.GOLD));
        } else if (nextRoomNum == 52) {
            broadcast(level, Component.translatable("message.sre.door_mode.milestone.jeff_shop")
                    .withStyle(ChatFormatting.GREEN));
        } else if (nextRoomNum == 75) {
            broadcast(level, Component.translatable("message.sre.door_mode.milestone.chapel")
                    .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
        } else if (nextRoomNum == 90) {
            broadcast(level, Component.translatable("message.sre.door_mode.milestone.greenhouse")
                    .withStyle(ChatFormatting.DARK_GREEN));
        } else if (nextRoomNum == 100) {
            broadcast(level, Component.translatable("message.sre.door_mode.milestone.electrical")
                    .withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD));
        }
    }

    /**
     * Dupe 伪门事件：抹除相邻门牌号并在侧墙生成带假编号的伪门。
     */
    public boolean spawnDupeTrap(ServerLevel level, int roomNum) {
        DoorRoomInstance room = activeRooms.get(roomNum);
        if (room == null) return false;
        if (room.doorLabelEntityId != null && level.getEntity(room.doorLabelEntityId) instanceof Display.TextDisplay td) {
            td.setText(Component.literal("§c§k????"));
        }
        if (!room.fakeDoorNumbers.isEmpty()) {
            return true;
        }
        int midZ = (room.plan.minZ() + room.plan.maxZ()) / 2 + baseOrigin.getZ();
        int wallX = baseOrigin.getX() + room.plan.maxX();
        int y = baseOrigin.getY() + room.plan.minY() + 1;
        BlockPos fakeLower = new BlockPos(wallX, y, midZ);
        BlockState doorBase = TMMBlocks.SMALL_WOOD_DOOR.defaultBlockState()
                .setValue(SmallDoorBlock.FACING, Direction.WEST)
                .setValue(SmallDoorBlock.OPEN, false)
                .setValue(SmallDoorBlock.POWERED, false);
        level.setBlock(fakeLower, doorBase.setValue(SmallDoorBlock.HALF, DoubleBlockHalf.LOWER), 3);
        level.setBlock(fakeLower.above(), doorBase.setValue(SmallDoorBlock.HALF, DoubleBlockHalf.UPPER), 3);
        int fakeNum = Math.max(1, room.roomNumber + 2);
        room.fakeDoorNumbers.put(fakeLower, fakeNum);

        Display.TextDisplay display = EntityType.TEXT_DISPLAY.create(level);
        if (display != null) {
            display.setPos(fakeLower.getX() - 0.52, fakeLower.getY() + 2.42, fakeLower.getZ() + 0.5);
            display.setText(Component.literal(String.format("§e§l%04d", fakeNum)));
            display.setBillboardConstraints(Display.BillboardConstraints.CENTER);
            level.addFreshEntity(display);
            room.spawnedEntityIds.add(display.getUUID());
        }
        return true;
    }

    /**
     * Figure 死寂封锁事件：给出口加上 2 道电闸锁并在房内刷出 2 个开关。
     */
    public boolean triggerFigureLockdown(ServerLevel level, int roomNum) {
        DoorRoomInstance room = activeRooms.get(roomNum);
        if (room == null || room.roomNumber >= DoorRoomPlanner.TOTAL_DOORS) return false;
        room.locked = true;
        if (level.getBlockEntity(room.exitDoorLowerPos) instanceof SmallDoorBlockEntity sbe) {
            sbe.setKeyName("door_figure_lock");
        }
        int y = baseOrigin.getY() + room.plan.minY() + 2;
        BlockPos s1 = new BlockPos(baseOrigin.getX() + room.plan.minX() + 1, y, baseOrigin.getZ() + room.plan.minZ() + 4);
        BlockPos s2 = new BlockPos(baseOrigin.getX() + room.plan.maxX() - 1, y, baseOrigin.getZ() + room.plan.maxZ() - 4);
        for (int i = 0; i < 2; i++) {
            BlockPos p = (i == 0) ? s1 : s2;
            Direction dir = (i == 0) ? Direction.EAST : Direction.WEST;
            level.setBlock(p, Blocks.LEVER.defaultBlockState()
                    .setValue(LeverBlock.FACE, net.minecraft.world.level.block.state.properties.AttachFace.WALL)
                    .setValue(LeverBlock.FACING, dir)
                    .setValue(LeverBlock.POWERED, false), 3);
            room.puzzleSwitchPositions.add(p);
        }
        return true;
    }

    public void cleanupAll(ServerLevel level) {
        buildQueue.clear();
        cullQueue.clear();
        currentBuildTask = null;
        currentCullRoom = null;
        flickerEndTicks.clear();
        darkDoubledUntil.clear();
        blackoutUntilTicks.clear();
        voidWarningTicks.clear();
        // 回合结束清除残留黑暗，避免下一局开局仍然黑屏
        for (ServerPlayer player : level.players()) {
            DoorBlindnessController.removeBlindEffects(player);
        }
        elevatorUnlocked = false;
        elevatorGroupStayTicks = 0;
        elevatorEmergencyDeadlineTick = -1L;
        seekHazards.clear();
        snareTraps.clear();

        for (DoorRoomInstance room : new ArrayList<>(activeRooms.values())) {
            for (UUID id : room.spawnedEntityIds) {
                Entity e = level.getEntity(id);
                if (e != null) e.discard();
            }
            var p = room.plan;
            int minX = baseOrigin.getX() + p.minX();
            int maxX = baseOrigin.getX() + p.maxX();
            int minY = baseOrigin.getY() + p.minY();
            int maxY = baseOrigin.getY() + p.maxY();
            int minZ = baseOrigin.getZ() + p.minZ();
            int maxZ = baseOrigin.getZ() + p.maxZ();
            BlockPos.MutableBlockPos mpos = new BlockPos.MutableBlockPos();
            for (int y = minY; y <= maxY; y++) {
                for (int z = minZ; z <= maxZ; z++) {
                    for (int x = minX; x <= maxX; x++) {
                        mpos.set(x, y, z);
                        BlockEntity be = level.getBlockEntity(mpos);
                        if (be != null) {
                            Clearable.tryClear(be);
                            level.removeBlockEntity(mpos);
                        }
                        if (!level.getBlockState(mpos).isAir()) {
                            level.setBlock(mpos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                        }
                    }
                }
            }
        }
        activeRooms.clear();
    }

    private static void broadcast(ServerLevel level, Component msg) {
        for (ServerPlayer p : level.players()) {
            p.sendSystemMessage(msg);
            p.displayClientMessage(msg, true);
        }
    }
}
