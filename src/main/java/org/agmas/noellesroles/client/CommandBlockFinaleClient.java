package org.agmas.noellesroles.client;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.command_block.CommandBlockFinaleManager;
import org.agmas.noellesroles.init.NRSounds;
import org.agmas.noellesroles.packet.CommandBlockFinaleS2CPacket;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;

/**
 * 命令方块模式结局演出的客户端总导演（清晰大制作影院版：破碎 18s / 获胜 21s）。
 *
 * <p>核心设计原则：
 * <ul>
 *   <li><b>地图始终清晰可见</b>：搭配明亮环境光、克制不糊屏的 Shader 曲线、高位稳健的广角运镜，
 *       且在 6×6 地面错乱板块中逐列实心采样真实地表方块，避免杂乱挡镜头。</li>
 *   <li><b>节奏宏大有层次</b>：6 尊 17 格高的传说实体（HIM、恐惧魔王狂暴形态、铁傀儡、Null、Error404、方块石头人）
 *       以每 12 tick（0.6 秒）间隔逐一砸地，每尊都有清晰冲击波、短促剧震与专属重低音。</li>
 *   <li><b>地面切分错乱偏移</b>：先清晰展示发光网格切割地图，再将 28 块实心 6×6 地图板块随机向上隆起或向下沉陷，
 *       最后随高潮爆发坠入漆黑深渊或失重升空湮灭。</li>
 * </ul></p>
 */
@Environment(EnvType.CLIENT)
public final class CommandBlockFinaleClient {
    public static final CommandBlockFinaleClient INSTANCE = new CommandBlockFinaleClient();

    /** 地面错乱切分的网格单元尺寸（6×6 实心地表板块，无空洞且流畅高帧率）。 */
    static final int SLAB_CELL_SIZE = 6;
    private static final int MAX_DISPLACED_CELLS = 28;
    private static final int MAX_BLOCKS_PER_CELL = 56;
    private static final int MAX_WORLD_SHARDS = 220;
    private static final int MAX_CORE_SHARDS = 160;
    private static final int MAX_GLITCH_CUBES = 20;
    private static final int SCAN_BUDGET_PER_TICK = 28000;
    private static final int CULL_Y_DOWN = 48;
    private static final int CULL_Y_UP = 64;

    /** 6 尊巨型传说实体的依次降落时刻（间隔 12 tick = 0.6s，第 +5 tick 重锤砸地）。 */
    static final int[] TITAN_DROP_TICKS = {76, 88, 100, 112, 124, 136};
    static final int TITAN_FALL_TICKS = 5;

    private static volatile boolean hideAllowed;
    private static volatile CullVolume cullVolume = CullVolume.NONE;

    private boolean registered;
    private boolean active;
    private int kind = CommandBlockFinaleS2CPacket.KIND_STOP;
    private boolean holdsRound;
    private boolean pendingSnap;
    private int tick;
    private int duration = CommandBlockFinaleManager.DURATION_DESTROYED;
    private float shaderClock;

    private Vec3 anchor = Vec3.ZERO;
    private Vec3 ground = Vec3.ZERO;
    private float arenaRadius = 40.0F;
    private ClientLevel boundLevel;
    private CameraType previousCameraType;

    private final LongOpenHashSet seenBlocks = new LongOpenHashSet();
    private final LongArrayList sampledBlocks = new LongArrayList();
    private final Long2ObjectOpenHashMap<GroundCell> cellMap = new Long2ObjectOpenHashMap<>();
    final List<GroundCell> groundCells = new ArrayList<>();
    private final LongOpenHashSet activeDisplacedKeys = new LongOpenHashSet();
    private final LongOpenHashSet dirtySections = new LongOpenHashSet();
    private final LongOpenHashSet affectedSections = new LongOpenHashSet();
    private boolean scanDone;
    private boolean cellsFinalized;
    private int scanDx;
    private int scanDz;
    private int scanRadius;
    private float lastWaveProgress = -1.0F;

    final List<WorldShard> worldShards = new ArrayList<>();
    final List<CoreShard> coreShards = new ArrayList<>();
    final List<GlitchCube> glitchCubes = new ArrayList<>();
    final List<ShockRing> shockRings = new ArrayList<>();
    private final Random random = new Random(0x52E10CBL);

    private CommandBlockFinaleClient() {
    }

    public static void register() {
        INSTANCE.init();
    }

    private void init() {
        if (registered) {
            return;
        }
        registered = true;
        CommandBlockFinaleManager.clientBridge = new CommandBlockFinaleManager.ClientHoldBridge() {
            @Override
            public boolean shouldHoldFade() {
                return INSTANCE.shouldHoldRoundFade();
            }

            @Override
            public boolean consumeSnapFinalize() {
                return INSTANCE.consumeSnap();
            }
        };
        ClientPlayNetworking.registerGlobalReceiver(CommandBlockFinaleS2CPacket.ID,
                (packet, context) -> context.client().execute(() -> onPacket(packet)));
        ClientTickEvents.END_CLIENT_TICK.register(this::tickClient);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> clear(false));
        WorldRenderEvents.AFTER_ENTITIES.register(CommandBlockFinaleWorldRenderer::renderAfterEntities);
        WorldRenderEvents.AFTER_TRANSLUCENT.register(CommandBlockFinaleWorldRenderer::renderAfterTranslucent);
        HudRenderCallback.EVENT.register((graphics, delta) ->
                CommandBlockFinaleHudRenderer.render(graphics, delta.getGameTimeDeltaPartialTick(false)));
    }

    // ==================== 状态查询 ====================

    public static boolean isActive() {
        return INSTANCE.active && Minecraft.getInstance().level != null
                && Minecraft.getInstance().level == INSTANCE.boundLevel;
    }

    public static int kind() {
        return isActive() ? INSTANCE.kind : CommandBlockFinaleS2CPacket.KIND_STOP;
    }

    public static boolean isDestroyed() {
        return isActive() && INSTANCE.kind == CommandBlockFinaleS2CPacket.KIND_DESTROYED;
    }

    public static boolean isVictory() {
        return isActive() && INSTANCE.kind == CommandBlockFinaleS2CPacket.KIND_VICTORY;
    }

    public static float elapsed(float partialTick) {
        return isActive() ? Mth.clamp(INSTANCE.tick + Mth.clamp(partialTick, 0.0F, 1.0F), 0.0F, INSTANCE.duration) : 0.0F;
    }

    public static int durationTicks() {
        return Math.max(1, INSTANCE.duration);
    }

    public static Vec3 anchorPos() {
        return INSTANCE.anchor;
    }

    public static Vec3 groundPos() {
        return INSTANCE.ground;
    }

    public static float arenaRadius() {
        return INSTANCE.arenaRadius;
    }

    public static float titanRingRadius() {
        return Mth.clamp(INSTANCE.arenaRadius * 0.72F, 24.0F, 40.0F);
    }

    public static boolean blocksPlayerControl() {
        return isActive();
    }

    public static boolean shouldHideBlock(int x, int y, int z) {
        return hideAllowed && cullVolume.hides(x, y, z);
    }

    public static boolean shouldHideEntity(Entity entity) {
        if (!isActive() || entity == null) {
            return false;
        }
        Minecraft mc = Minecraft.getInstance();
        if (entity == mc.player || entity == mc.getCameraEntity()) {
            return false;
        }
        if (INSTANCE.kind == CommandBlockFinaleS2CPacket.KIND_DESTROYED) {
            return INSTANCE.tick >= 120;
        }
        return INSTANCE.tick >= 206;
    }

    public static boolean shouldHideBlockEntity(BlockPos pos) {
        if (!hideAllowed || pos == null) {
            return false;
        }
        return cullVolume.hides(pos.getX(), pos.getY(), pos.getZ());
    }

    public static void clearFromGameFinish() {
        INSTANCE.clear(false);
    }

    private boolean shouldHoldRoundFade() {
        return active && holdsRound && tick < duration;
    }

    private boolean consumeSnap() {
        boolean snap = pendingSnap;
        pendingSnap = false;
        return snap;
    }

    // ==================== 网络与生命周期 ====================

    private void onPacket(CommandBlockFinaleS2CPacket packet) {
        if (packet.kind() == CommandBlockFinaleS2CPacket.KIND_STOP || packet.durationTicks() <= 0) {
            clear(false);
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            return;
        }
        clear(false);

        this.boundLevel = mc.level;
        this.kind = packet.kind();
        this.anchor = new Vec3(packet.anchorX(), packet.anchorY(), packet.anchorZ());
        this.ground = new Vec3(packet.groundX(), packet.groundY(), packet.groundZ());
        this.arenaRadius = Mth.clamp(packet.arenaRadius(), 22.0F, 96.0F);
        this.duration = Math.max(120, packet.durationTicks());
        this.holdsRound = packet.holdsRound();
        this.pendingSnap = false;
        this.tick = 0;
        this.shaderClock = 0.0F;
        this.active = true;
        this.lastWaveProgress = -1.0F;

        this.previousCameraType = mc.options.getCameraType();
        if (this.previousCameraType == CameraType.FIRST_PERSON) {
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        }

        if (mc.screen != null && !mc.screen.isPauseScreen()) {
            mc.setScreen(null);
        }

        // 逐列精细扫描场地中心半径 20..28 格内的真实地表，让每个 6x6 板块 100% 实心可辨！
        this.scanRadius = Mth.clamp(Math.round(this.arenaRadius * 0.68F), 20, 28);
        this.scanDx = -scanRadius;
        this.scanDz = -scanRadius;
        this.scanDone = false;
        this.cellsFinalized = false;
        this.seenBlocks.clear();
        this.sampledBlocks.clear();
        this.cellMap.clear();
        this.groundCells.clear();
        this.activeDisplacedKeys.clear();
        this.dirtySections.clear();
        this.affectedSections.clear();
        this.worldShards.clear();
        this.coreShards.clear();
        this.glitchCubes.clear();
        this.shockRings.clear();
        this.random.setSeed(packet.kind() * 9973L ^ Double.doubleToLongBits(anchor.x + anchor.z));

        hideAllowed = true;
        cullVolume = CullVolume.NONE;

        playStartSounds(mc);
    }

    public void clear(boolean naturalFinish) {
        boolean wasActive = active || hideAllowed || !affectedSections.isEmpty();
        boolean wasHolding = holdsRound;

        hideAllowed = false;
        cullVolume = CullVolume.NONE;
        active = false;
        kind = CommandBlockFinaleS2CPacket.KIND_STOP;
        holdsRound = false;
        tick = 0;
        lastWaveProgress = -1.0F;
        if (naturalFinish && wasHolding) {
            pendingSnap = true;
        } else if (!naturalFinish) {
            pendingSnap = false;
        }

        worldShards.clear();
        coreShards.clear();
        glitchCubes.clear();
        shockRings.clear();
        seenBlocks.clear();
        sampledBlocks.clear();
        cellMap.clear();
        groundCells.clear();
        activeDisplacedKeys.clear();

        Minecraft mc = Minecraft.getInstance();
        if (previousCameraType != null) {
            mc.options.setCameraType(previousCameraType);
            previousCameraType = null;
        }

        if (wasActive && mc.levelRenderer != null) {
            dirtySections.forEach((long packed) -> mc.levelRenderer.setSectionDirtyWithNeighbors(
                    SectionPos.x(packed), SectionPos.y(packed), SectionPos.z(packed)));
            affectedSections.forEach((long packed) -> mc.levelRenderer.setSectionDirtyWithNeighbors(
                    SectionPos.x(packed), SectionPos.y(packed), SectionPos.z(packed)));
        }
        dirtySections.clear();
        affectedSections.clear();
        boundLevel = null;
    }

    // ==================== 逐 Tick 推进与清晰宏大音效编排 ====================

    private void tickClient(Minecraft mc) {
        if (!active) {
            return;
        }
        if (mc.level == null || mc.player == null || mc.level != boundLevel) {
            clear(false);
            return;
        }
        tick++;
        shaderClock += 0.05F;
        if (tick >= duration) {
            clear(true);
            return;
        }

        scanArenaBlocks(mc.level);

        if (kind == CommandBlockFinaleS2CPacket.KIND_DESTROYED) {
            tickDestroyed(mc);
        } else if (kind == CommandBlockFinaleS2CPacket.KIND_VICTORY) {
            tickVictory(mc);
        }

        tickDisplacedCells(mc);
        tickParticles();
        flushDirtySections(mc);
    }

    /** 命令方块破碎演出（360 tick / 18.0 秒）。 */
    private void tickDestroyed(Minecraft mc) {
        // Shot 1-2 (0..90): 沉稳心跳递进 + 核心过载警报
        if (tick < 84) {
            int hbInterval = tick < 36 ? 14 : (tick < 64 ? 9 : 6);
            if (tick % hbInterval == 0) {
                float rise = 0.68F + (tick / 84.0F) * 0.62F;
                playUi(mc, SoundEvents.WARDEN_HEARTBEAT, 1.0F, rise);
                playUi(mc, SoundEvents.END_PORTAL_FRAME_FILL, 0.72F, rise + 0.1F);
            }
        }
        if (tick == 12 || tick == 42 || tick == 70) {
            playUi(mc, NRSounds.BROKEN_ALARM, 0.80F, 0.88F + (tick / 80.0F) * 0.25F);
            playUi(mc, SoundEvents.RESPAWN_ANCHOR_CHARGE, 0.90F, 0.72F + (tick / 80.0F) * 0.42F);
        }
        if (tick == 28 || tick == 56 || tick == 78) {
            playUi(mc, NRSounds.SHORT_CIRCUIT, 0.85F, 0.82F + (tick / 80.0F) * 0.48F);
            playUi(mc, SoundEvents.GLASS_BREAK, 0.82F, 0.68F);
        }
        if (tick == 80) {
            playUi(mc, SoundEvents.LIGHTNING_BOLT_IMPACT, 0.95F, 0.78F);
            playUi(mc, SoundEvents.ENDER_DRAGON_FLAP, 0.92F, 0.55F);
        }
        if (tick == 85) {
            playUi(mc, NRSounds.TIME_STOP, 1.0F, 1.02F);
            playUi(mc, SoundEvents.BEACON_DEACTIVATE, 1.0F, 0.50F);
        }

        // 第 90 tick：命令方块爆碎！
        if (tick == 90) {
            explodeCommandBlockCore();
            shockRings.add(new ShockRing(anchor, 2.5F, 6.2F, 42, 0xFFDC55FF));
            shockRings.add(new ShockRing(anchor, 1.4F, 4.6F, 48, 0xFFFFFFFF));
            shockRings.add(new ShockRing(ground.add(0.0D, 1.5D, 0.0D), 3.0F, 5.4F, 44, 0xFFB833FF));
            playUi(mc, SoundEvents.WARDEN_SONIC_BOOM, 1.0F, 0.56F);
            playUi(mc, SoundEvents.ENDER_DRAGON_DEATH, 0.82F, 0.70F);
            playUi(mc, SoundEvents.GENERIC_EXPLODE.value(), 1.0F, 0.46F);
            playUi(mc, SoundEvents.TOTEM_USE, 0.85F, 0.60F);
            playUi(mc, SoundEvents.TRIDENT_THUNDER.value(), 1.0F, 0.64F);
            playUi(mc, SoundEvents.GLASS_BREAK, 1.0F, 0.48F);
            playUi(mc, SoundEvents.AMETHYST_CLUSTER_BREAK, 1.0F, 0.52F);
        }
        if (tick == 96 || tick == 104) {
            playUi(mc, SoundEvents.GLASS_BREAK, 0.88F, 0.58F + (tick - 96) * 0.04F);
            playUi(mc, SoundEvents.LIGHTNING_BOLT_THUNDER, 0.88F, 0.58F);
        }

        // Shot 3 (124..216): 地面网格切分 + 实心 6×6 地图板块逐片上下错乱浮起！
        if (tick == 124) {
            playUi(mc, SoundEvents.BEACON_ACTIVATE, 0.95F, 0.72F);
            playUi(mc, NRSounds.SHORT_CIRCUIT, 0.88F, 0.95F);
            shockRings.add(new ShockRing(ground.add(0.0D, 1.5D, 0.0D), 3.0F, 5.2F, 36, 0xFF42E8FF));
        }
        if (tick >= 136 && tick < 200 && tick % 7 == 0) {
            float p = (tick - 136.0F) / 64.0F;
            playUi(mc, SoundEvents.PISTON_EXTEND, 0.82F, 0.50F + p * 0.35F);
            playUi(mc, SoundEvents.DEEPSLATE_BREAK, 0.85F, 0.48F + p * 0.25F);
            if (tick % 14 == 0) {
                playUi(mc, SoundEvents.AMETHYST_CLUSTER_BREAK, 0.85F, 0.60F + p * 0.35F);
                playUi(mc, SoundEvents.SHULKER_TELEPORT, 0.72F, 0.65F + p * 0.30F);
            }
        }
        if (tick == 208) {
            playUi(mc, NRSounds.TIME_STOP, 0.95F, 0.92F);
            playUi(mc, SoundEvents.WARDEN_ROAR, 0.82F, 0.64F);
        }

        // Shot 4 (216..304): 苍穹裂开 + 时空失真 + 全图失重碎裂升空！
        if (tick == 216) {
            shockRings.add(new ShockRing(anchor, 2.5F, 7.2F, 44, 0xFFDD44FF));
            shockRings.add(new ShockRing(ground.add(0.0D, 2.0D, 0.0D), 3.0F, 5.8F, 40, 0xFFFFFFFF));
            playUi(mc, SoundEvents.WARDEN_SONIC_BOOM, 1.0F, 0.52F);
            playUi(mc, SoundEvents.TRIDENT_THUNDER.value(), 1.0F, 0.58F);
            playUi(mc, SoundEvents.ENDER_DRAGON_GROWL, 0.92F, 0.56F);
            playUi(mc, SoundEvents.GENERIC_EXPLODE.value(), 0.92F, 0.46F);
            playUi(mc, SoundEvents.ELDER_GUARDIAN_CURSE, 0.80F, 0.54F);
        }
        if (tick == 260) {
            playUi(mc, SoundEvents.LIGHTNING_BOLT_THUNDER, 0.95F, 0.55F);
            playUi(mc, SoundEvents.RESPAWN_ANCHOR_DEPLETE.value(), 0.92F, 0.55F);
            playUi(mc, NRSounds.SHORT_CIRCUIT, 0.85F, 0.82F);
        }

        if (tick >= 216 && tick <= 300) {
            float progress = smooth((tick - 216.0F) / 84.0F);
            float maxR = Math.max(arenaRadius * 1.85F, 92.0F);
            float innerR = progress * maxR;
            cullVolume = CullVolume.radialOutward(ground.x, ground.y, ground.z, innerR,
                    progress >= 0.985F, snapshotDisplacedKeys());
            markRingDirty(mc.level, lastWaveProgress < 0 ? 0.0F : lastWaveProgress * maxR, innerR);
            spawnWorldShatterWave(mc.level, lastWaveProgress < 0 ? 0.0F : lastWaveProgress * maxR, innerR, true);
            lastWaveProgress = progress;

            if (tick % 10 == 0) {
                spawnGlitchCubeNear(ground.add(0.0D, 9.0D, 0.0D), Math.min(innerR + 6.0D, 42.0D), 0.28D);
            }
            if (tick % 6 == 0) {
                int phase = (tick / 6) % 4;
                switch (phase) {
                    case 0 -> playUi(mc, SoundEvents.GLASS_BREAK, 0.78F, 0.55F + random.nextFloat() * 0.40F);
                    case 1 -> playUi(mc, SoundEvents.WITHER_BREAK_BLOCK, 0.74F, 0.46F + random.nextFloat() * 0.25F);
                    case 2 -> playUi(mc, SoundEvents.AMETHYST_CLUSTER_BREAK, 0.82F, 0.52F + random.nextFloat() * 0.40F);
                    default -> playUi(mc, SoundEvents.DEEPSLATE_BREAK, 0.84F, 0.48F + random.nextFloat() * 0.22F);
                }
            }
        }

        // Shot 5 (304..360): 终末收束落版
        if (tick == 304) {
            playUi(mc, SoundEvents.END_PORTAL_SPAWN, 1.0F, 0.48F);
            playUi(mc, SoundEvents.CONDUIT_DEACTIVATE, 1.0F, 0.52F);
            playUi(mc, SoundEvents.WARDEN_SONIC_BOOM, 0.80F, 0.48F);
        }
        if (tick == 324) {
            playUi(mc, SoundEvents.TOTEM_USE, 0.72F, 0.50F);
            playUi(mc, SoundEvents.AMETHYST_BLOCK_CHIME, 0.95F, 0.66F);
        }
        if (tick == 342) {
            playUi(mc, SoundEvents.BEACON_DEACTIVATE, 0.90F, 0.46F);
        }
    }

    /** 命令方块获胜演出（420 tick / 21.0 秒）：高空清澈锁定 -> 六神逐一砸地 -> 巨块仰视 -> 地面板块错乱 -> 深渊崩塌。 */
    private void tickVictory(Minecraft mc) {
        // Shot 1 (0..70): 高空全景锁定 + 节奏扫描音效
        if (tick < 66 && tick % 4 == 0) {
            float p = tick / 66.0F;
            playUi(mc, SoundEvents.UI_BUTTON_CLICK.value(), 0.62F, 1.02F + p * 0.82F);
            if (tick % 8 == 0) {
                playUi(mc, NRSounds.BEEP, 0.60F, 0.88F + p * 0.55F);
            }
            if (tick % 16 == 0) {
                playUi(mc, SoundEvents.WARDEN_HEARTBEAT, 0.90F, 0.82F + p * 0.40F);
            }
        }
        if (tick == 24 || tick == 46) {
            playUi(mc, NRSounds.C4_BEEP, 0.82F, tick == 24 ? 0.95F : 1.24F);
            playUi(mc, SoundEvents.END_PORTAL_FRAME_FILL, 0.90F, tick == 24 ? 0.82F : 1.08F);
        }
        if (tick == 56) {
            playUi(mc, NRSounds.BROKEN_ALARM, 0.85F, 0.98F);
            playUi(mc, SoundEvents.RESPAWN_ANCHOR_CHARGE, 0.95F, 0.82F);
            playUi(mc, SoundEvents.ELDER_GUARDIAN_CURSE, 0.80F, 0.70F);
        }

        // Shot 2 (70..164): 6 尊 17 格高传说巨神每 12 tick 逐一降临砸地（清晰可辨、威慑拉满！）
        if (tick == 70) {
            playUi(mc, SoundEvents.BEACON_ACTIVATE, 1.0F, 0.58F);
            shockRings.add(new ShockRing(ground.add(0.0D, 1.0D, 0.0D), 3.0F, 4.4F, 30, 0xFFFF2244));
        }
        float titanR = titanRingRadius();
        for (int i = 0; i < TITAN_DROP_TICKS.length; i++) {
            int dropTick = TITAN_DROP_TICKS[i];
            int landTick = dropTick + TITAN_FALL_TICKS;
            if (tick == dropTick) {
                playUi(mc, SoundEvents.ENDER_DRAGON_FLAP, 0.85F, 0.52F + i * 0.04F);
            }
            if (tick == landTick) {
                double ang = (i / 6.0D) * Math.PI * 2.0D + 0.35D;
                Vec3 footPos = new Vec3(ground.x + Math.cos(ang) * titanR, ground.y + 0.8D, ground.z + Math.sin(ang) * titanR);
                int ringColor = switch (i) {
                    case 0 -> 0xFFFFFFFF; // HIM 圣白
                    case 1 -> 0xFF9C22FF; // 恐惧魔王 暗紫
                    case 2 -> 0xFFDCE6F2; // 铁傀儡 钢白
                    case 3 -> 0xFF552288; // Null 虚空紫
                    case 4 -> 0xFFFF142A; // Error404 错误猩红
                    default -> 0xFFFFAA33; // 石头人 熔岩金
                };
                shockRings.add(new ShockRing(footPos, 2.2F, 3.6F, 24, ringColor));
                playTitanLandingSound(mc, i);
            }
        }

        // Shot 3 (164..210): 仰视天穹巨型命令方块蓄能
        if (tick == 164) {
            playUi(mc, SoundEvents.WITHER_SPAWN, 0.95F, 0.62F);
            playUi(mc, SoundEvents.TRIDENT_THUNDER.value(), 0.92F, 0.64F);
        }
        if (tick == 176 || tick == 190) {
            playUi(mc, NRSounds.SHORT_CIRCUIT, 0.85F, 0.86F + (tick - 176) * 0.015F);
            playUi(mc, SoundEvents.WARDEN_HEARTBEAT, 1.0F, 1.12F);
        }
        if (tick == 202) {
            playUi(mc, NRSounds.TIME_STOP, 0.95F, 0.90F);
        }

        // Shot 4 (210..292): 高空清澈俯瞰地面网格切分 + 28 块实心 6×6 地图板块随机上下错乱浮动！
        if (tick == 210) {
            playUi(mc, NRSounds.BROKEN_ALARM, 0.84F, 0.88F);
            playUi(mc, SoundEvents.BEACON_ACTIVATE, 1.0F, 0.84F);
            playUi(mc, SoundEvents.ENDER_DRAGON_FLAP, 0.90F, 0.56F);
            shockRings.add(new ShockRing(ground.add(0.0D, 1.5D, 0.0D), 3.0F, 5.4F, 36, 0xFF28F0FF));
        }
        if (tick >= 224 && tick < 282 && tick % 6 == 0) {
            float p = (tick - 224.0F) / 58.0F;
            playUi(mc, SoundEvents.PISTON_EXTEND, 0.85F, 0.50F + p * 0.36F);
            playUi(mc, NRSounds.BEEP, 0.62F, 1.05F + p * 0.55F);
            if (tick % 12 == 0) {
                playUi(mc, SoundEvents.DEEPSLATE_BREAK, 0.90F, 0.46F);
                playUi(mc, SoundEvents.SHULKER_TELEPORT, 0.72F, 0.65F + p * 0.35F);
            }
        }
        if (tick == 284) {
            playUi(mc, NRSounds.TIME_STOP, 1.0F, 0.86F);
            playUi(mc, SoundEvents.WARDEN_ROAR, 0.88F, 0.64F);
        }

        // Shot 5 (292..372): 猩红苍穹大爆发 + 全图错乱板块与地块崩落深渊！
        if (tick == 292) {
            shockRings.add(new ShockRing(anchor, 2.5F, 8.0F, 44, 0xFFFF1830));
            shockRings.add(new ShockRing(ground.add(0.0D, 1.5D, 0.0D), 3.5F, 6.4F, 46, 0xFFFFFFFF));
            playUi(mc, SoundEvents.ENDER_DRAGON_DEATH, 0.88F, 0.58F);
            playUi(mc, SoundEvents.WARDEN_SONIC_BOOM, 1.0F, 0.48F);
            playUi(mc, SoundEvents.END_PORTAL_SPAWN, 0.95F, 0.58F);
            playUi(mc, SoundEvents.GENERIC_EXPLODE.value(), 1.0F, 0.42F);
            playUi(mc, SoundEvents.GLASS_BREAK, 1.0F, 0.46F);
            playUi(mc, SoundEvents.TRIDENT_THUNDER.value(), 1.0F, 0.54F);
            playUi(mc, SoundEvents.TOTEM_USE, 0.82F, 0.56F);
        }
        if (tick >= 292 && tick <= 368) {
            float progress = smooth((tick - 292.0F) / 74.0F);
            float maxR = Math.max(arenaRadius * 1.85F, 92.0F);
            cullVolume = CullVolume.chunkCollapse(ground.x, ground.y, ground.z, progress, maxR, snapshotDisplacedKeys());
            markChunkGridDirty(mc.level, lastWaveProgress, progress, maxR);
            spawnChunkCollapseWave(mc.level, lastWaveProgress < 0 ? 0.0F : lastWaveProgress, progress, maxR);
            lastWaveProgress = progress;

            if (tick % 10 == 0) {
                spawnGlitchCubeNear(ground.add(0.0D, 8.0D, 0.0D), arenaRadius * 0.85D, 0.25D);
            }
            if (tick % 5 == 0) {
                int phase = (tick / 5) % 4;
                switch (phase) {
                    case 0 -> playUi(mc, SoundEvents.WITHER_BREAK_BLOCK, 0.84F, 0.42F + random.nextFloat() * 0.22F);
                    case 1 -> playUi(mc, SoundEvents.DEEPSLATE_BREAK, 0.90F, 0.46F + random.nextFloat() * 0.24F);
                    case 2 -> playUi(mc, SoundEvents.GLASS_BREAK, 0.82F, 0.52F + random.nextFloat() * 0.32F);
                    default -> playUi(mc, SoundEvents.BASALT_BREAK, 0.86F, 0.44F + random.nextFloat() * 0.22F);
                }
            }
            if (tick == 314 || tick == 336 || tick == 356) {
                playUi(mc, SoundEvents.LIGHTNING_BOLT_THUNDER, 0.92F, 0.52F);
                playUi(mc, SoundEvents.GENERIC_EXPLODE.value(), 0.78F, 0.48F);
            }
        }

        // Shot 6 (372..420): 终末收束落版
        if (tick == 372) {
            playUi(mc, SoundEvents.CONDUIT_DEACTIVATE, 1.0F, 0.48F);
            playUi(mc, SoundEvents.WARDEN_SONIC_BOOM, 0.85F, 0.45F);
            playUi(mc, NRSounds.SHORT_CIRCUIT, 0.88F, 0.64F);
        }
        if (tick == 392) {
            playUi(mc, SoundEvents.END_PORTAL_SPAWN, 0.90F, 0.44F);
            playUi(mc, SoundEvents.BEACON_DEACTIVATE, 0.95F, 0.45F);
        }
        if (tick == 408) {
            playUi(mc, SoundEvents.ELDER_GUARDIAN_CURSE, 0.68F, 0.48F);
        }
    }

    /** 每尊传说巨人砸地时的专属多轨威慑重击音效。 */
    private void playTitanLandingSound(Minecraft mc, int titanIndex) {
        playUi(mc, SoundEvents.ANVIL_LAND, 1.0F, 0.44F + titanIndex * 0.03F);
        playUi(mc, SoundEvents.GENERIC_EXPLODE.value(), 0.95F, 0.46F + titanIndex * 0.03F);
        playUi(mc, SoundEvents.LIGHTNING_BOLT_IMPACT, 0.90F, 0.68F + titanIndex * 0.04F);
        switch (titanIndex) {
            case 0 -> { // HIM
                playUi(mc, SoundEvents.WARDEN_SONIC_BOOM, 0.95F, 0.64F);
                playUi(mc, SoundEvents.TRIDENT_THUNDER.value(), 1.0F, 0.65F);
            }
            case 1 -> { // 恐惧魔王
                playUi(mc, SoundEvents.WARDEN_ROAR, 0.95F, 0.62F);
                playUi(mc, SoundEvents.WITHER_SPAWN, 0.82F, 0.58F);
            }
            case 2 -> { // 铁傀儡
                playUi(mc, SoundEvents.IRON_GOLEM_REPAIR, 1.0F, 0.45F);
                playUi(mc, SoundEvents.IRON_GOLEM_HURT, 0.95F, 0.52F);
            }
            case 3 -> { // Null
                playUi(mc, SoundEvents.ELDER_GUARDIAN_CURSE, 0.92F, 0.55F);
                playUi(mc, SoundEvents.ENDERMAN_TELEPORT, 0.95F, 0.45F);
            }
            case 4 -> { // Error404
                playUi(mc, NRSounds.SHORT_CIRCUIT, 1.0F, 0.88F);
                playUi(mc, NRSounds.BROKEN_ALARM, 0.85F, 1.08F);
            }
            default -> { // 方块石头人
                playUi(mc, SoundEvents.WITHER_BREAK_BLOCK, 1.0F, 0.42F);
                playUi(mc, SoundEvents.DEEPSLATE_BREAK, 1.0F, 0.44F);
                playUi(mc, SoundEvents.LIGHTNING_BOLT_THUNDER, 1.0F, 0.55F);
            }
        }
    }

    private void playStartSounds(Minecraft mc) {
        if (kind == CommandBlockFinaleS2CPacket.KIND_DESTROYED) {
            playUi(mc, SoundEvents.BEACON_DEACTIVATE, 1.0F, 0.68F);
            playUi(mc, SoundEvents.PORTAL_TRIGGER, 0.85F, 0.54F);
            playUi(mc, SoundEvents.WARDEN_HEARTBEAT, 1.0F, 0.75F);
        } else {
            playUi(mc, SoundEvents.BEACON_ACTIVATE, 1.0F, 1.10F);
            playUi(mc, SoundEvents.PORTAL_TRIGGER, 0.80F, 0.75F);
            playUi(mc, SoundEvents.WARDEN_HEARTBEAT, 0.92F, 0.82F);
            playUi(mc, NRSounds.BEEP, 0.75F, 1.0F);
        }
    }

    private static void playUi(Minecraft mc, SoundEvent sound, float volume, float pitch) {
        LocalPlayer player = mc.player;
        if (player != null && sound != null) {
            player.playNotifySound(sound, SoundSource.MASTER, volume, pitch);
        }
    }

    // ==================== 地面 6×6 实心随机上下错乱偏移板块系统 ====================

    private void finalizeGroundCells() {
        if (cellsFinalized) {
            return;
        }
        cellsFinalized = true;
        List<GroundCell> all = new ArrayList<>(cellMap.values());
        all.sort(Comparator.comparingDouble(c -> c.distSqFromCenter));
        int limit = Math.min(MAX_DISPLACED_CELLS, all.size());
        groundCells.clear();
        for (int i = 0; i < limit; i++) {
            GroundCell cell = all.get(i);
            int hash = cell.cellX * 73856093 ^ cell.cellZ * 19349663;
            hash = (hash ^ (hash >>> 13)) * 1274126177;
            // 错乱上下交替隆起/下陷（+3.6..+11.4 格 或 -3.0..-9.2 格），轮廓分明、层次震撼！
            boolean liftUp = ((cell.cellX + cell.cellZ + (hash & 1)) & 1) == 0;
            float mag = 3.6F + ((Math.abs(hash >>> 4) % 100) / 100.0F) * 7.8F;
            cell.targetOffsetY = liftUp ? mag : -mag * 0.80F;
            cell.tiltX = (((hash >>> 12) & 0xFF) / 255.0F - 0.5F) * 6.5F;
            cell.tiltZ = (((hash >>> 20) & 0xFF) / 255.0F - 0.5F) * 6.5F;
            cell.phaseSeed = ((hash >>> 8) & 0xFF) * 0.08F;

            if (kind == CommandBlockFinaleS2CPacket.KIND_VICTORY) {
                // Shot 4 (224..274) 逐片清晰错乱浮起/沉陷；Shot 5 (294..352) 整片掉入漆黑深渊！
                cell.displaceStartTick = 224 + (i * 48) / Math.max(1, limit);
                cell.collapseStartTick = 294 + (i * 56) / Math.max(1, limit);
            } else {
                // Shot 3 (136..196) 逐片清晰错乱浮起/沉陷；Shot 4 (218..286) 失重撕裂升空！
                cell.displaceStartTick = 136 + (i * 58) / Math.max(1, limit);
                cell.collapseStartTick = 218 + (i * 68) / Math.max(1, limit);
            }
            groundCells.add(cell);
        }
    }

    private void tickDisplacedCells(Minecraft mc) {
        if (!cellsFinalized && (scanDone || tick >= 24)) {
            finalizeGroundCells();
        }
        if (groundCells.isEmpty() || mc.level == null) {
            return;
        }
        boolean addedNew = false;
        for (GroundCell cell : groundCells) {
            if (!cell.displaced && tick >= cell.displaceStartTick) {
                cell.displaced = true;
                activeDisplacedKeys.add(packCell(cell.cellX, cell.cellZ));
                markCellSectionsDirty(mc.level, cell.cellX, cell.cellZ);
                addedNew = true;
            }
            if (cell.displaced) {
                cell.prevOffsetY = cell.offsetY;
                if (tick < cell.collapseStartTick) {
                    float age = (tick - cell.displaceStartTick) / 12.0F;
                    float spring = Mth.clamp(age, 0.0F, 1.0F);
                    float overshoot = 1.0F + 0.14F * Mth.sin(spring * Mth.PI) * (1.0F - spring * 0.5F);
                    float floatWave = Mth.sin(tick * 0.11F + cell.phaseSeed) * 0.48F;
                    cell.offsetY = cell.targetOffsetY * smooth(spring) * overshoot + floatWave;
                } else {
                    if (kind == CommandBlockFinaleS2CPacket.KIND_VICTORY) {
                        cell.velY -= 0.13F;
                    } else {
                        cell.velY += 0.10F;
                    }
                    cell.offsetY += cell.velY;
                }
            }
        }
        if (addedNew) {
            cullVolume = cullVolume.withDisplaced(snapshotDisplacedKeys());
        }
    }

    private void markCellSectionsDirty(ClientLevel level, int cellX, int cellZ) {
        int bx0 = cellX * SLAB_CELL_SIZE;
        int bz0 = cellZ * SLAB_CELL_SIZE;
        int sx0 = SectionPos.blockToSectionCoord(bx0);
        int sz0 = SectionPos.blockToSectionCoord(bz0);
        int sx1 = SectionPos.blockToSectionCoord(bx0 + SLAB_CELL_SIZE - 1);
        int sz1 = SectionPos.blockToSectionCoord(bz0 + SLAB_CELL_SIZE - 1);
        int minSecY = Math.max(level.getMinSection(), SectionPos.blockToSectionCoord(Mth.floor(ground.y) - 18));
        int maxSecY = Math.min(level.getMaxSection() - 1, SectionPos.blockToSectionCoord(Mth.floor(ground.y) + 26));
        for (int sx = sx0; sx <= sx1; sx++) {
            for (int sz = sz0; sz <= sz1; sz++) {
                for (int sy = minSecY; sy <= maxSecY; sy++) {
                    long key = SectionPos.asLong(sx, sy, sz);
                    dirtySections.add(key);
                    affectedSections.add(key);
                }
            }
        }
    }

    private LongOpenHashSet snapshotDisplacedKeys() {
        return activeDisplacedKeys.isEmpty() ? null : activeDisplacedKeys.clone();
    }

    static long packCell(int cx, int cz) {
        return ((long) cx << 32) ^ (cz & 0xFFFFFFFFL);
    }

    // ==================== 高位清澈、稳健宏大的多机位电影运镜 ====================

    public static CameraPose computeCamera(float partialTick) {
        if (!isActive()) {
            return CameraPose.NONE;
        }
        float t = elapsed(partialTick);
        return INSTANCE.kind == CommandBlockFinaleS2CPacket.KIND_VICTORY
                ? INSTANCE.computeVictoryCamera(t)
                : INSTANCE.computeDestroyedCamera(t);
    }

    private CameraPose computeDestroyedCamera(float t) {
        double r = Mth.clamp(arenaRadius * 0.90F, 34.0F, 52.0F);
        Vec3 camPos;
        Vec3 lookTarget;
        float fov;
        float roll;
        float shake;

        if (t < 80.0F) {
            // Shot 1 (0..80): 高空宽广俯瞰全景——清晰呈现整张地图 + 天空过载震颤的巨型命令方块
            float p = smooth(t / 80.0F);
            Vec3 from = new Vec3(ground.x + r * 1.12D, ground.y + 28.0D, ground.z + r * 0.65D);
            Vec3 to = new Vec3(ground.x + r * 0.88D, ground.y + 23.0D, ground.z + r * 0.42D);
            camPos = from.lerp(to, p);
            lookTarget = ground.lerp(anchor, 0.48D);
            fov = Mth.lerp(p, 74.0F, 64.0F);
            roll = 0.0F;
            shake = 0.04F + p * 0.14F;
        } else if (t < 124.0F) {
            // Shot 2 (80..124): 核心爆碎冲击——90 tick 瞬间爆碎并震撼后撤拉出全图
            if (t < 90.0F) {
                float p = smooth((t - 80.0F) / 10.0F);
                Vec3 from = anchor.add(-29.0D, -4.0D, 17.0D);
                Vec3 to = anchor.add(-25.5D, -2.5D, 15.0D);
                camPos = from.lerp(to, p);
                lookTarget = anchor;
                fov = Mth.lerp(p, 58.0F, 48.0F);
                roll = 0.0F;
                shake = 0.22F + p * 0.35F;
            } else {
                float p = smooth((t - 90.0F) / 34.0F);
                float kick = (float) Math.sin(Math.min(1.0F, (t - 90.0F) / 12.0F) * Math.PI * 0.5D);
                Vec3 base = anchor.add(-25.5D, -2.5D, 15.0D);
                Vec3 back = new Vec3(ground.x - r * 1.05D, ground.y + 24.0D, ground.z + r * 0.65D);
                camPos = base.lerp(back, kick);
                lookTarget = anchor.lerp(ground.add(0.0D, 4.0D, 0.0D), p * 0.62D);
                fov = Mth.lerp(kick, 48.0F, 82.0F) - p * 6.0F;
                roll = (1.0F - p) * 5.0F * Mth.sin((t - 90.0F) * 0.45F);
                shake = t < 102.0F ? 2.1F * (1.0F - (t - 90.0F) / 12.0F) : 0.12F;
            }
        } else if (t < 216.0F) {
            // Shot 3 (124..216): 高空稳定对角宏大横飞——100% 清晰观赏整张地图切分为 6×6 板块随机上下错乱浮动！
            float p = smooth((t - 124.0F) / 92.0F);
            Vec3 from = new Vec3(ground.x + r * 1.08D, ground.y + 30.0D, ground.z - r * 0.96D);
            Vec3 to = new Vec3(ground.x - r * 0.38D, ground.y + 28.0D, ground.z - r * 1.08D);
            camPos = from.lerp(to, p);
            lookTarget = ground.add(0.0D, 3.0D, 0.0D);
            fov = 76.0F;
            roll = 0.0F;
            shake = t < 132.0F ? 0.85F * (1.0F - (t - 124.0F) / 8.0F) : 0.08F;
        } else if (t < 304.0F) {
            // Shot 4 (216..304): 宽幅远景缓缓拉升，俯瞰裂开的苍穹与全图方块失重撕裂升空
            float p = smooth((t - 216.0F) / 88.0F);
            Vec3 from = new Vec3(ground.x - r * 0.88D, ground.y + 24.0D, ground.z + r * 0.82D);
            Vec3 to = new Vec3(ground.x - r * 0.42D, anchor.y + 24.0D, ground.z + r * 1.18D);
            camPos = from.lerp(to, p);
            lookTarget = ground.add(0.0D, Mth.lerp(p, 4.0D, 14.0D), 0.0D);
            fov = Mth.lerp(p, 78.0F, 88.0F);
            roll = Mth.lerp(p, -2.5F, 3.0F);
            shake = t < 228.0F ? 1.85F * (1.0F - (t - 216.0F) / 12.0F) : 0.20F;
        } else {
            // Shot 5 (304..360): 终末拉远收束进虚空
            float p = smooth((t - 304.0F) / Math.max(1.0F, duration - 304.0F));
            Vec3 from = new Vec3(ground.x - r * 0.42D, anchor.y + 24.0D, ground.z + r * 1.18D);
            Vec3 to = new Vec3(ground.x, anchor.y + 36.0D, ground.z + r * 1.75D);
            camPos = from.lerp(to, p);
            lookTarget = anchor.lerp(ground, 0.35D);
            fov = Mth.lerp(p, 88.0F, 98.0F);
            roll = 0.0F;
            shake = 0.14F * (1.0F - p);
        }

        return buildPose(camPos, lookTarget, fov, roll, shake, t);
    }

    private CameraPose computeVictoryCamera(float t) {
        double r = Mth.clamp(arenaRadius * 0.90F, 34.0F, 52.0F);
        double titanR = titanRingRadius();
        Vec3 camPos;
        Vec3 lookTarget;
        float fov;
        float roll;
        float shake;

        if (t < 70.0F) {
            // Shot 1 (0..70): 高空明亮卫星俯拍全景，完整呈现整张地图格局
            float p = smooth(t / 70.0F);
            Vec3 from = new Vec3(ground.x + 24.0D, ground.y + 42.0D, ground.z + 30.0D);
            Vec3 to = new Vec3(ground.x + 18.0D, ground.y + 30.0D, ground.z + 24.0D);
            camPos = from.lerp(to, p);
            lookTarget = ground.add(0.0D, 2.0D, 0.0D);
            fov = Mth.lerp(p, 74.0F, 66.0F);
            roll = 0.0F;
            shake = 0.02F;
        } else if (t < 164.0F) {
            // Shot 2 (70..164): 高位宽广英雄全景（位于巨人环外侧 titanR + 28，高度 ground + 18..21），
            // 同时清楚看到明亮地图地面 + 6 尊 17 格高的传说巨人逐一重锤砸地！
            float p = smooth((t - 70.0F) / 94.0F);
            double camDist = titanR + 28.0D;
            Vec3 from = new Vec3(ground.x - 14.0D, ground.y + 18.0D, ground.z + camDist);
            Vec3 to = new Vec3(ground.x + 14.0D, ground.y + 21.5D, ground.z + camDist - 4.0D);
            camPos = from.lerp(to, p);
            lookTarget = ground.add(0.0D, 9.0D, 0.0D);
            fov = 76.0F;
            roll = 0.0F;

            // 平时稳如磐石，仅在每尊巨人砸地瞬间（dropTick + 5）爆发 5 tick 剧烈震撼抖动！
            float titanShake = 0.04F;
            for (int drop : TITAN_DROP_TICKS) {
                float sinceLand = t - (drop + TITAN_FALL_TICKS);
                if (sinceLand >= 0.0F && sinceLand < 5.5F) {
                    float s = 2.20F * (1.0F - sinceLand / 5.5F);
                    if (s > titanShake) {
                        titanShake = s;
                    }
                }
            }
            shake = titanShake;
        } else if (t < 210.0F) {
            // Shot 3 (164..210): 宏大侧仰角——清晰同框天空巨型命令方块 + 下方部分地图与外围巨神
            float p = smooth((t - 164.0F) / 46.0F);
            Vec3 from = anchor.add(32.0D, -10.5D, -18.0D);
            Vec3 to = anchor.add(28.0D, -8.5D, -15.5D);
            camPos = from.lerp(to, p);
            lookTarget = anchor.lerp(ground, 0.18D);
            fov = Mth.lerp(p, 64.0F, 54.0F);
            roll = 0.0F;
            shake = t < 172.0F ? 0.90F * (1.0F - (t - 164.0F) / 8.0F) : 0.06F;
        } else if (t < 292.0F) {
            // Shot 4 (210..292): 高空清澈无人机横飞——完整俯瞰地图网格切分 + 28 块实心 6×6 地图板块上下错乱浮动！
            float p = smooth((t - 210.0F) / 82.0F);
            Vec3 from = new Vec3(ground.x + r * 1.15D, ground.y + 30.0D, ground.z - r * 1.02D);
            Vec3 to = new Vec3(ground.x - r * 0.45D, ground.y + 29.0D, ground.z - r * 1.08D);
            camPos = from.lerp(to, p);
            lookTarget = ground.add(0.0D, 3.0D, 0.0D);
            fov = 76.0F;
            roll = 0.0F;
            shake = t < 218.0F ? 0.75F * (1.0F - (t - 210.0F) / 8.0F) : 0.06F;
        } else if (t < 372.0F) {
            // Shot 5 (292..372): 高空俯冲全景，清晰呈现猩红天穹爆裂 + 错乱地图板块整片坠入深渊！
            float p = smooth((t - 292.0F) / 80.0F);
            double farDist = Math.max(r * 1.18D, titanR + 18.0D);
            Vec3 from = new Vec3(ground.x - farDist * 0.85D, ground.y + 36.0D, ground.z + farDist * 0.72D);
            Vec3 to = new Vec3(ground.x - farDist * 0.42D, ground.y + 24.0D, ground.z + farDist * 0.46D);
            camPos = from.lerp(to, p);
            lookTarget = ground.add(0.0D, Mth.lerp(p, 2.0D, -18.0D), 0.0D);
            fov = Mth.lerp(p, 80.0F, 90.0F);
            roll = Mth.lerp(p, 2.0F, -3.5F);
            shake = t < 306.0F ? 2.25F * (1.0F - (t - 292.0F) / 14.0F) : 0.22F;
        } else {
            // Shot 6 (372..420): 终末深渊红柱收束推进
            float p = smooth((t - 372.0F) / Math.max(1.0F, duration - 372.0F));
            Vec3 from = new Vec3(ground.x + 22.0D, ground.y + 18.0D, ground.z + 22.0D);
            Vec3 to = new Vec3(ground.x + 12.0D, ground.y + 12.0D, ground.z + 12.0D);
            camPos = from.lerp(to, p);
            lookTarget = ground.add(0.0D, -12.0D, 0.0D);
            fov = Mth.lerp(p, 72.0F, 52.0F);
            roll = 0.0F;
            shake = 0.14F * (1.0F - p);
        }

        return buildPose(camPos, lookTarget, fov, roll, shake, t);
    }

    private static CameraPose buildPose(Vec3 pos, Vec3 lookAt, float fov, float roll, float shake, float t) {
        boolean muteShake = io.wifi.starrailexpress.SREClientConfig.preventMotionSicknessEnabled();
        boolean dampShake = muteShake || io.wifi.starrailexpress.SREClientConfig.instance().disableScreenShake;
        float s = muteShake ? 0.0F : (dampShake ? shake * 0.15F : shake);
        float shakeYaw = (Mth.sin(t * 3.2F) * 1.10F + Mth.cos(t * 6.8F) * 0.48F) * s;
        float shakePitch = (Mth.cos(t * 2.8F) * 0.90F + Mth.sin(t * 6.0F) * 0.40F) * s;
        double sx = Mth.sin(t * 4.3F) * 0.14D * s;
        double sy = Mth.cos(t * 3.9F) * 0.12D * s;
        double sz = Mth.sin(t * 4.9F + 1.2F) * 0.14D * s;

        Vec3 finalPos = pos.add(sx, sy, sz);
        Vec3 delta = lookAt.subtract(finalPos);
        double horiz = Math.sqrt(delta.x * delta.x + delta.z * delta.z);
        float yaw = (float) (Math.atan2(delta.z, delta.x) * (180.0D / Math.PI)) - 90.0F + shakeYaw;
        float pitch = Mth.clamp((float) (-(Math.atan2(delta.y, Math.max(0.0001D, horiz)) * (180.0D / Math.PI))) + shakePitch,
                -89.5F, 89.5F);
        // 「防止晕 3D」：演出镜头倾斜直接归零；仅「禁用屏幕抖动」时按原来的 25% 减弱。
        float finalRoll = muteShake ? 0.0F : (dampShake ? roll * 0.25F : roll);
        return new CameraPose(true, finalPos, yaw, pitch, finalRoll, Mth.clamp(fov, 38.0F, 112.0F));
    }

    public static void applyRoll(Quaternionf cameraRotation, float partialTick) {
        if (!isActive() || cameraRotation == null) {
            return;
        }
        CameraPose pose = computeCamera(partialTick);
        if (pose.active() && Math.abs(pose.roll()) > 0.01F) {
            cameraRotation.rotateZ(pose.roll() * Mth.DEG_TO_RAD);
        }
    }

    public static float getFovOverride(float partialTick) {
        if (!isActive()) {
            return 0.0F;
        }
        CameraPose pose = computeCamera(partialTick);
        return pose.active() ? pose.fov() : 0.0F;
    }

    // ==================== 清晰不糊屏 + 卡点炸裂的 Shader 曲线 ====================

    public static ShaderState computeShaderState(float partialTick) {
        if (!isActive()) {
            return ShaderState.OFF;
        }
        float t = elapsed(partialTick);
        float clock = INSTANCE.shaderClock + partialTick * 0.05F;
        if (INSTANCE.kind == CommandBlockFinaleS2CPacket.KIND_DESTROYED) {
            float strength;
            float shatter;
            float glitch;
            float impact = 0.0F;
            float rays;
            float zoomBlur;
            float blackout = 0.0F;

            float cutPulse = pulse(t, 80.0F, 5.0F) + pulse(t, 124.0F, 5.0F) + pulse(t, 216.0F, 6.0F);
            float shock = shockWave(t, 90.0F, 18.0F);
            if (shock <= 0.0F) shock = shockWave(t, 124.0F, 12.0F);
            if (shock <= 0.0F) shock = shockWave(t, 216.0F, 18.0F);
            if (shock <= 0.0F) shock = shockWave(t, 260.0F, 14.0F);

            if (t < 90.0F) {
                // Shot 1-2 蓄能：画面高度清澈，仅轻微氛围感
                float p = t / 90.0F;
                strength = 0.08F + p * 0.24F;
                shatter = 0.0F;
                glitch = p * 0.14F + cutPulse * 0.35F;
                rays = p * 0.18F;
                zoomBlur = (t > 80.0F ? (t - 80.0F) / 10.0F * 0.26F : 0.0F);
            } else if (t < 124.0F) {
                // 90 tick 核心爆碎瞬间卡点爆发，随后迅速恢复清晰以展示地图！
                float p = (t - 90.0F) / 34.0F;
                strength = Mth.lerp(p, 0.85F, 0.28F);
                shatter = Mth.lerp(p, 0.56F, 0.14F);
                glitch = Mth.lerp(p, 0.72F, 0.10F);
                rays = Mth.lerp(p, 0.65F, 0.12F);
                zoomBlur = t < 104.0F ? 0.72F * (1.0F - (t - 90.0F) / 14.0F) : 0.0F;
                if (t < 92.6F) {
                    impact = 1.0F;
                }
            } else if (t < 216.0F) {
                // Shot 3 地面 6×6 错乱浮动展示：零模糊、零遮挡，100% 清晰看清地图板块错位！
                float p = (t - 124.0F) / 92.0F;
                strength = 0.20F + p * 0.14F;
                shatter = 0.08F + p * 0.10F;
                glitch = 0.04F + cutPulse * 0.32F;
                rays = 0.08F;
                zoomBlur = cutPulse * 0.25F;
            } else if (t < 304.0F) {
                // Shot 4 全图时空失真与失重升空高潮：明显空间扭曲 + 边缘冷峻玻璃裂纹，中央仍可读！
                float p = (t - 216.0F) / 88.0F;
                strength = 0.45F + p * 0.34F;
                shatter = 0.28F + p * 0.38F;
                glitch = 0.18F + p * 0.20F + cutPulse * 0.40F;
                rays = 0.26F + 0.10F * Mth.sin(t * 0.18F);
                zoomBlur = t < 230.0F ? 0.65F * (1.0F - (t - 216.0F) / 14.0F) : (p * 0.16F);
                if (t < 218.2F) {
                    impact = 0.90F;
                }
            } else {
                float p = Mth.clamp((t - 304.0F) / Math.max(1.0F, INSTANCE.duration - 304.0F), 0.0F, 1.0F);
                strength = 0.78F;
                shatter = 0.68F;
                glitch = 0.36F * (1.0F - p * 0.7F);
                rays = 0.38F * (1.0F - p);
                zoomBlur = 0.20F + p * 0.55F;
                blackout = p;
            }
            return new ShaderState(true, 1.0F,
                    Mth.clamp(strength, 0, 1), Mth.clamp(shatter, 0, 1),
                    Mth.clamp(glitch, 0, 1), impact, Mth.clamp(rays, 0, 1),
                    Mth.clamp(zoomBlur, 0, 1), shock, blackout, clock);
        } else {
            float strength;
            float shatter;
            float glitch;
            float impact = 0.0F;
            float rays;
            float zoomBlur;
            float blackout = 0.0F;

            float cutPulse = pulse(t, 70.0F, 5.0F) + pulse(t, 164.0F, 5.0F)
                    + pulse(t, 210.0F, 5.0F) + pulse(t, 292.0F, 8.0F);

            // 每尊传说巨人砸地瞬间（dropTick + 5）触发干脆利落的物理冲击波环！
            float titanLandPulse = 0.0F;
            float shock = 0.0F;
            for (int drop : TITAN_DROP_TICKS) {
                float landAt = drop + TITAN_FALL_TICKS;
                titanLandPulse = Math.max(titanLandPulse, pulse(t, landAt, 5.0F));
                float sw = shockWave(t, landAt, 8.0F);
                if (sw > 0.0F) {
                    shock = sw;
                }
            }
            if (shock <= 0.0F) shock = shockWave(t, 210.0F, 12.0F);
            if (shock <= 0.0F) shock = shockWave(t, 292.0F, 20.0F);

            if (t < 70.0F) {
                // Shot 1 卫星全景锁定：100% 锐利看清全图！
                float p = t / 70.0F;
                strength = 0.08F + p * 0.12F;
                shatter = 0.0F;
                glitch = p * 0.10F;
                rays = 0.0F;
                zoomBlur = 0.0F;
            } else if (t < 164.0F) {
                // Shot 2 六尊巨人依次砸地：平时画面绝对清晰，每尊砸地瞬间才脉冲一次冲击波+微弱径向冲力！
                strength = 0.18F + titanLandPulse * 0.34F;
                shatter = titanLandPulse * 0.12F;
                glitch = 0.04F + titanLandPulse * 0.24F + cutPulse * 0.28F;
                rays = 0.06F + titanLandPulse * 0.22F;
                zoomBlur = titanLandPulse * 0.36F + cutPulse * 0.22F;
                if (t < 71.8F) {
                    impact = 0.80F;
                }
            } else if (t < 210.0F) {
                // Shot 3 仰视天穹命令方块
                float p = (t - 164.0F) / 46.0F;
                strength = 0.24F + p * 0.16F;
                shatter = 0.0F;
                glitch = 0.06F + cutPulse * 0.30F;
                rays = 0.16F + p * 0.18F;
                zoomBlur = cutPulse * 0.22F;
            } else if (t < 292.0F) {
                // Shot 4 地面 6×6 板块切分与上下错乱浮动：零模糊、零遮挡，全图清晰通透！
                strength = 0.20F;
                shatter = 0.06F;
                glitch = 0.04F + cutPulse * 0.28F;
                rays = 0.08F;
                zoomBlur = cutPulse * 0.24F;
            } else if (t < 372.0F) {
                // Shot 5 猩红爆发 + 全图坠入深渊高潮！
                float p = (t - 292.0F) / 80.0F;
                strength = 0.48F + p * 0.28F;
                shatter = 0.26F + p * 0.34F;
                glitch = 0.18F + p * 0.18F + cutPulse * 0.42F;
                rays = Mth.lerp(p, 0.62F, 0.28F);
                zoomBlur = t < 308.0F ? 0.72F * (1.0F - (t - 292.0F) / 16.0F) : (p * 0.18F);
                if (t < 294.6F) {
                    impact = 1.0F;
                }
            } else {
                float p = Mth.clamp((t - 372.0F) / Math.max(1.0F, INSTANCE.duration - 372.0F), 0.0F, 1.0F);
                strength = 0.72F;
                shatter = 0.56F;
                glitch = 0.32F * (1.0F - p * 0.7F);
                rays = 0.32F * (1.0F - p);
                zoomBlur = 0.20F + p * 0.55F;
                blackout = p;
            }
            return new ShaderState(true, 2.0F,
                    Mth.clamp(strength, 0, 1), Mth.clamp(shatter, 0, 1),
                    Mth.clamp(glitch, 0, 1), impact, Mth.clamp(rays, 0, 1),
                    Mth.clamp(zoomBlur, 0, 1), shock, blackout, clock);
        }
    }

    private static float pulse(float t, float at, float width) {
        if (t < at || t >= at + width) {
            return 0.0F;
        }
        return 1.0F - (t - at) / width;
    }

    private static float shockWave(float t, float at, float duration) {
        if (t < at || t >= at + duration) {
            return 0.0F;
        }
        return Mth.clamp((t - at) / duration, 0.01F, 0.99F);
    }

    /** 明亮通透的戏剧化天空色调（不再压成漆黑雾气，保证远景地图清晰！）。 */
    public static boolean overrideSky(float[] rgbOut) {
        if (!isActive()) {
            return false;
        }
        float t = INSTANCE.tick;
        if (INSTANCE.kind == CommandBlockFinaleS2CPacket.KIND_VICTORY) {
            if (t < 292.0F) {
                rgbOut[0] = 0.24F;
                rgbOut[1] = 0.11F;
                rgbOut[2] = 0.32F;
            } else {
                float flash = Mth.clamp(1.0F - (t - 292.0F) / 34.0F, 0.0F, 1.0F);
                rgbOut[0] = Mth.lerp(flash, 0.34F, 0.68F);
                rgbOut[1] = Mth.lerp(flash, 0.06F, 0.14F);
                rgbOut[2] = Mth.lerp(flash, 0.12F, 0.20F);
            }
            return true;
        }
        float burst = (t >= 90.0F && t < 116.0F) ? 1.0F - (t - 90.0F) / 26.0F : 0.0F;
        rgbOut[0] = Mth.lerp(burst, 0.20F, 0.56F);
        rgbOut[1] = Mth.lerp(burst, 0.11F, 0.34F);
        rgbOut[2] = Mth.lerp(burst, 0.34F, 0.74F);
        return true;
    }

    /** 柔和提亮的天光染色（绝不压黑地面建筑）。 */
    public static void tintSkyVector(Vector3f sky) {
        if (!isActive() || sky == null) {
            return;
        }
        if (INSTANCE.kind == CommandBlockFinaleS2CPacket.KIND_VICTORY) {
            sky.lerp(new Vector3f(0.95F, 0.78F, 0.84F), 0.38F);
        } else {
            sky.lerp(new Vector3f(0.86F, 0.80F, 0.98F), 0.38F);
        }
    }

    // ==================== 逐列精细地表扫描（构建 100% 实心 6×6 地图板块） ====================

    private void scanArenaBlocks(ClientLevel level) {
        if (scanDone) {
            return;
        }
        int cx = Mth.floor(ground.x);
        int cy = Mth.floor(ground.y);
        int cz = Mth.floor(ground.z);
        int r = scanRadius;
        int rSq = r * r;
        int minY = Math.max(level.getMinBuildHeight(), cy - 10);
        int maxY = Math.min(level.getMaxBuildHeight() - 1, cy + 14);
        int budget = SCAN_BUDGET_PER_TICK;
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        BlockPos.MutableBlockPos above = new BlockPos.MutableBlockPos();

        while (budget > 0 && !scanDone) {
            int distSq = scanDx * scanDx + scanDz * scanDz;
            if (distSq <= rSq) {
                int wx = cx + scanDx;
                int wz = cz + scanDz;
                int gx = Math.floorDiv(wx, SLAB_CELL_SIZE);
                int gz = Math.floorDiv(wz, SLAB_CELL_SIZE);
                long cellKey = packCell(gx, gz);
                int foundInCol = 0;

                // 从上往下扫描每一列，精准抓取肉眼最先看到的真实地表与屋顶方块（最多 2 层），100% 实心无空洞！
                for (int wy = maxY; wy >= minY && foundInCol < 2; wy--) {
                    budget--;
                    cursor.set(wx, wy, wz);
                    if (!level.isLoaded(cursor)) {
                        break;
                    }
                    BlockState state = level.getBlockState(cursor);
                    if (state.isAir() || state.getRenderShape() == RenderShape.INVISIBLE) {
                        continue;
                    }
                    above.set(wx, wy + 1, wz);
                    boolean exposed = !level.getBlockState(above).isSolidRender(level, above);
                    if (!exposed) {
                        continue;
                    }
                    long packed = cursor.asLong();
                    if (seenBlocks.add(packed)) {
                        sampledBlocks.add(packed);
                        GroundCell cell = cellMap.get(cellKey);
                        if (cell == null) {
                            double cdx = (gx * SLAB_CELL_SIZE + SLAB_CELL_SIZE * 0.5D) - ground.x;
                            double cdz = (gz * SLAB_CELL_SIZE + SLAB_CELL_SIZE * 0.5D) - ground.z;
                            cell = new GroundCell(gx, gz, cdx * cdx + cdz * cdz);
                            cellMap.put(cellKey, cell);
                        }
                        if (cell.blocks.size() < MAX_BLOCKS_PER_CELL) {
                            int light = Math.max(LevelRenderer.getLightColor(level, cursor), 0x00D800D8);
                            cell.blocks.add(new CellBlock(wx, wy, wz, state, light));
                        }
                        foundInCol++;
                    }
                }
            } else {
                budget--;
            }

            scanDz += 1;
            if (scanDz > r) {
                scanDz = -r;
                scanDx += 1;
                if (scanDx > r) {
                    scanDone = true;
                    finalizeGroundCells();
                }
            }
        }
    }

    private void explodeCommandBlockCore() {
        BlockState[] coreStates = {
                Blocks.COMMAND_BLOCK.defaultBlockState(),
                Blocks.REPEATING_COMMAND_BLOCK.defaultBlockState(),
                Blocks.CHAIN_COMMAND_BLOCK.defaultBlockState(),
                Blocks.CRACKED_DEEPSLATE_BRICKS.defaultBlockState(),
                Blocks.CRYING_OBSIDIAN.defaultBlockState(),
                Blocks.AMETHYST_BLOCK.defaultBlockState()
        };
        for (int i = 0; i < MAX_CORE_SHARDS; i++) {
            double theta = random.nextDouble() * Math.PI * 2.0D;
            double phi = Math.acos(2.0D * random.nextDouble() - 1.0D);
            double dirX = Math.sin(phi) * Math.cos(theta);
            double dirY = Math.cos(phi);
            double dirZ = Math.sin(phi) * Math.sin(theta);
            double speed = 0.45D + random.nextDouble() * 1.45D;
            CoreShard shard = new CoreShard();
            shard.x = shard.prevX = anchor.x + dirX * (random.nextDouble() * 4.0D);
            shard.y = shard.prevY = anchor.y + dirY * (random.nextDouble() * 4.0D);
            shard.z = shard.prevZ = anchor.z + dirZ * (random.nextDouble() * 4.0D);
            shard.vx = dirX * speed;
            shard.vy = dirY * speed + 0.12D;
            shard.vz = dirZ * speed;
            shard.rotX = shard.prevRotX = random.nextFloat() * 360.0F;
            shard.rotY = shard.prevRotY = random.nextFloat() * 360.0F;
            shard.rotZ = shard.prevRotZ = random.nextFloat() * 360.0F;
            shard.rotVelX = (random.nextFloat() - 0.5F) * 24.0F;
            shard.rotVelY = (random.nextFloat() - 0.5F) * 24.0F;
            shard.rotVelZ = (random.nextFloat() - 0.5F) * 24.0F;
            shard.scale = 0.70F + random.nextFloat() * 1.65F;
            shard.missingTexture = (i % 10 == 0);
            shard.state = coreStates[i % coreStates.length];
            shard.maxAge = 80 + random.nextInt(60);
            coreShards.add(shard);
        }
    }

    private void spawnWorldShatterWave(ClientLevel level, float prevR, float newR, boolean flyUpward) {
        if (sampledBlocks.isEmpty() || worldShards.size() >= MAX_WORLD_SHARDS) {
            return;
        }
        float minSq = Math.max(0.0F, prevR - 2.0F) * Math.max(0.0F, prevR - 2.0F);
        float maxSq = (newR + 2.5F) * (newR + 2.5F);
        int spawned = 0;
        int n = sampledBlocks.size();
        int step = Math.max(1, n / 120);
        int offset = random.nextInt(step);
        for (int i = offset; i < n && spawned < 16 && worldShards.size() < MAX_WORLD_SHARDS; i += step) {
            long packed = sampledBlocks.getLong(i);
            BlockPos pos = BlockPos.of(packed);
            double dx = pos.getX() + 0.5D - ground.x;
            double dz = pos.getZ() + 0.5D - ground.z;
            double dSq = dx * dx + dz * dz;
            if (dSq < minSq || dSq > maxSq) {
                continue;
            }
            if (!level.isLoaded(pos)) {
                continue;
            }
            BlockState state = level.getBlockState(pos);
            if (state.isAir() || state.getRenderShape() == RenderShape.INVISIBLE) {
                continue;
            }
            WorldShard shard = new WorldShard();
            shard.state = state;
            shard.light = Math.max(LevelRenderer.getLightColor(level, pos), 0x00D800D8);
            shard.x = shard.prevX = pos.getX();
            shard.y = shard.prevY = pos.getY();
            shard.z = shard.prevZ = pos.getZ();
            double dist = Math.sqrt(dSq) + 0.01D;
            if (flyUpward) {
                shard.vx = (dx / dist) * (0.20D + random.nextDouble() * 0.30D);
                shard.vy = 0.24D + random.nextDouble() * 0.54D;
                shard.vz = (dz / dist) * (0.20D + random.nextDouble() * 0.30D);
                shard.gravity = -0.010F;
                shard.scale = 0.90F + random.nextFloat() * 0.75F;
                shard.maxAge = 44 + random.nextInt(24);
            } else {
                shard.vx = (random.nextDouble() - 0.5D) * 0.14D;
                shard.vy = -0.18D - random.nextDouble() * 0.32D;
                shard.vz = (random.nextDouble() - 0.5D) * 0.14D;
                shard.gravity = 0.080F;
                shard.scale = 1.05F + random.nextFloat() * 1.15F;
                shard.maxAge = 40 + random.nextInt(20);
            }
            shard.rotVelX = (random.nextFloat() - 0.5F) * 14.0F;
            shard.rotVelZ = (random.nextFloat() - 0.5F) * 14.0F;
            shard.missingTexture = random.nextFloat() < 0.06F;
            worldShards.add(shard);
            spawned++;
        }
    }

    private void spawnChunkCollapseWave(ClientLevel level, float prevProgress, float progress, float maxR) {
        if (sampledBlocks.isEmpty() || worldShards.size() >= MAX_WORLD_SHARDS) {
            return;
        }
        int spawned = 0;
        int n = sampledBlocks.size();
        int step = Math.max(1, n / 150);
        int offset = random.nextInt(step);
        for (int i = offset; i < n && spawned < 16 && worldShards.size() < MAX_WORLD_SHARDS; i += step) {
            long packed = sampledBlocks.getLong(i);
            BlockPos pos = BlockPos.of(packed);
            float threshold = CullVolume.chunkThreshold(pos.getX(), pos.getZ(), ground.x, ground.z, maxR);
            if (threshold < prevProgress || threshold > progress) {
                continue;
            }
            if (!level.isLoaded(pos)) {
                continue;
            }
            BlockState state = level.getBlockState(pos);
            if (state.isAir() || state.getRenderShape() == RenderShape.INVISIBLE) {
                continue;
            }
            WorldShard shard = new WorldShard();
            shard.state = state;
            shard.light = Math.max(LevelRenderer.getLightColor(level, pos), 0x00D800D8);
            shard.x = shard.prevX = pos.getX();
            shard.y = shard.prevY = pos.getY();
            shard.z = shard.prevZ = pos.getZ();
            shard.vx = (random.nextDouble() - 0.5D) * 0.12D;
            shard.vy = -0.22D - random.nextDouble() * 0.36D;
            shard.vz = (random.nextDouble() - 0.5D) * 0.12D;
            shard.gravity = 0.088F;
            shard.rotVelX = (random.nextFloat() - 0.5F) * 10.0F;
            shard.rotVelZ = (random.nextFloat() - 0.5F) * 10.0F;
            shard.scale = 1.05F + random.nextFloat() * 1.15F;
            shard.missingTexture = random.nextFloat() < 0.08F;
            shard.maxAge = 40 + random.nextInt(20);
            worldShards.add(shard);
            spawned++;
        }
    }

    private void spawnGlitchCubeNear(Vec3 center, double radius, double speed) {
        if (glitchCubes.size() >= MAX_GLITCH_CUBES) {
            return;
        }
        GlitchCube cube = new GlitchCube();
        double ang = random.nextDouble() * Math.PI * 2.0D;
        double r = (0.45D + random.nextDouble() * 0.55D) * radius;
        cube.x = cube.prevX = center.x + Math.cos(ang) * r;
        cube.y = cube.prevY = center.y + (random.nextDouble() - 0.30D) * 18.0D;
        cube.z = cube.prevZ = center.z + Math.sin(ang) * r;
        cube.vx = (random.nextDouble() - 0.5D) * speed;
        cube.vy = (random.nextDouble() - 0.35D) * speed;
        cube.vz = (random.nextDouble() - 0.5D) * speed;
        cube.size = 0.55F + random.nextFloat() * 1.15F;
        cube.maxAge = 20 + random.nextInt(24);
        glitchCubes.add(cube);
    }

    private void tickParticles() {
        for (int i = coreShards.size() - 1; i >= 0; i--) {
            CoreShard s = coreShards.get(i);
            s.prevX = s.x;
            s.prevY = s.y;
            s.prevZ = s.z;
            s.prevRotX = s.rotX;
            s.prevRotY = s.rotY;
            s.prevRotZ = s.rotZ;
            s.x += s.vx;
            s.y += s.vy;
            s.z += s.vz;
            s.vx *= 0.985D;
            s.vy *= 0.985D;
            s.vz *= 0.985D;
            s.rotX += s.rotVelX;
            s.rotY += s.rotVelY;
            s.rotZ += s.rotVelZ;
            if (++s.age >= s.maxAge) {
                coreShards.remove(i);
            }
        }
        for (int i = worldShards.size() - 1; i >= 0; i--) {
            WorldShard s = worldShards.get(i);
            s.prevX = s.x;
            s.prevY = s.y;
            s.prevZ = s.z;
            s.prevRotX = s.rotX;
            s.prevRotZ = s.rotZ;
            s.vy -= s.gravity;
            s.x += s.vx;
            s.y += s.vy;
            s.z += s.vz;
            s.rotX += s.rotVelX;
            s.rotZ += s.rotVelZ;
            if (++s.age >= s.maxAge) {
                worldShards.remove(i);
            }
        }
        for (int i = glitchCubes.size() - 1; i >= 0; i--) {
            GlitchCube c = glitchCubes.get(i);
            c.prevX = c.x;
            c.prevY = c.y;
            c.prevZ = c.z;
            c.x += c.vx;
            c.y += c.vy;
            c.z += c.vz;
            if (++c.age >= c.maxAge) {
                glitchCubes.remove(i);
            }
        }
        for (int i = shockRings.size() - 1; i >= 0; i--) {
            ShockRing ring = shockRings.get(i);
            if (++ring.age >= ring.maxAge) {
                shockRings.remove(i);
            }
        }
    }

    // ==================== 区块脏标记管理 ====================

    private void markRingDirty(ClientLevel level, float innerR, float outerR) {
        int cx = SectionPos.blockToSectionCoord(Mth.floor(ground.x));
        int cz = SectionPos.blockToSectionCoord(Mth.floor(ground.z));
        int minSecY = Math.max(level.getMinSection(), SectionPos.blockToSectionCoord(Mth.floor(ground.y) - CULL_Y_DOWN));
        int maxSecY = Math.min(level.getMaxSection() - 1, SectionPos.blockToSectionCoord(Mth.floor(ground.y) + CULL_Y_UP));
        int secRadius = Math.min(10, Mth.ceil((outerR + 20.0F) / 16.0F));
        float minSq = Math.max(0.0F, innerR - 22.0F) * Math.max(0.0F, innerR - 22.0F);
        float maxSq = (outerR + 22.0F) * (outerR + 22.0F);
        for (int sx = cx - secRadius; sx <= cx + secRadius; sx++) {
            for (int sz = cz - secRadius; sz <= cz + secRadius; sz++) {
                double dx = (sx * 16 + 8) - ground.x;
                double dz = (sz * 16 + 8) - ground.z;
                double dSq = dx * dx + dz * dz;
                if (dSq < minSq || dSq > maxSq) {
                    continue;
                }
                for (int sy = minSecY; sy <= maxSecY; sy++) {
                    long key = SectionPos.asLong(sx, sy, sz);
                    dirtySections.add(key);
                    affectedSections.add(key);
                }
            }
        }
    }

    private void markChunkGridDirty(ClientLevel level, float prevProgress, float progress, float maxR) {
        int cx = SectionPos.blockToSectionCoord(Mth.floor(ground.x));
        int cz = SectionPos.blockToSectionCoord(Mth.floor(ground.z));
        int minSecY = Math.max(level.getMinSection(), SectionPos.blockToSectionCoord(Mth.floor(ground.y) - CULL_Y_DOWN));
        int maxSecY = Math.min(level.getMaxSection() - 1, SectionPos.blockToSectionCoord(Mth.floor(ground.y) + CULL_Y_UP));
        int secRadius = Math.min(8, Mth.ceil(maxR / 16.0F));
        float prev = Math.max(0.0F, prevProgress);
        for (int sx = cx - secRadius; sx <= cx + secRadius; sx++) {
            for (int sz = cz - secRadius; sz <= cz + secRadius; sz++) {
                int bx = sx * 16 + 8;
                int bz = sz * 16 + 8;
                float th = CullVolume.chunkThreshold(bx, bz, ground.x, ground.z, maxR);
                if (th >= prev - 0.14F && th <= progress + 0.08F) {
                    for (int sy = minSecY; sy <= maxSecY; sy++) {
                        long key = SectionPos.asLong(sx, sy, sz);
                        dirtySections.add(key);
                        affectedSections.add(key);
                    }
                }
            }
        }
    }

    private void flushDirtySections(Minecraft mc) {
        if (dirtySections.isEmpty() || mc.levelRenderer == null) {
            dirtySections.clear();
            return;
        }
        dirtySections.forEach((long packed) -> mc.levelRenderer.setSectionDirtyWithNeighbors(
                SectionPos.x(packed), SectionPos.y(packed), SectionPos.z(packed)));
        dirtySections.clear();
    }

    public static float smooth(float v) {
        float t = Mth.clamp(v, 0.0F, 1.0F);
        return t * t * (3.0F - 2.0F * t);
    }

    // ==================== 数据结构 ====================

    public record CameraPose(boolean active, Vec3 pos, float yaw, float pitch, float roll, float fov) {
        static final CameraPose NONE = new CameraPose(false, Vec3.ZERO, 0.0F, 0.0F, 0.0F, 0.0F);
    }

    public record ShaderState(
            boolean active,
            float mode,
            float strength,
            float shatter,
            float glitch,
            float impact,
            float rays,
            float zoomBlur,
            float shock,
            float blackout,
            float time) {
        public static final ShaderState OFF = new ShaderState(false, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0);
    }

    static final class CellBlock {
        final int x, y, z;
        final BlockState state;
        final int light;

        CellBlock(int x, int y, int z, BlockState state, int light) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.state = state;
            this.light = light;
        }
    }

    /** 地面 6×6 实心划分区块板块：保存真实暴露地表方块，并独立执行上下随机错乱偏移与最终塌陷。 */
    static final class GroundCell {
        final int cellX;
        final int cellZ;
        final double distSqFromCenter;
        final List<CellBlock> blocks = new ArrayList<>();
        int displaceStartTick;
        int collapseStartTick;
        boolean displaced;
        float targetOffsetY;
        float offsetY;
        float prevOffsetY;
        float velY;
        float tiltX;
        float tiltZ;
        float phaseSeed;

        GroundCell(int cellX, int cellZ, double distSqFromCenter) {
            this.cellX = cellX;
            this.cellZ = cellZ;
            this.distSqFromCenter = distSqFromCenter;
        }
    }

    static final class CoreShard {
        double x, y, z, prevX, prevY, prevZ;
        double vx, vy, vz;
        float rotX, rotY, rotZ, prevRotX, prevRotY, prevRotZ;
        float rotVelX, rotVelY, rotVelZ;
        float scale;
        boolean missingTexture;
        BlockState state;
        int age, maxAge;
    }

    static final class WorldShard {
        double x, y, z, prevX, prevY, prevZ;
        double vx, vy, vz;
        float gravity;
        float rotX, rotZ, prevRotX, prevRotZ;
        float rotVelX, rotVelZ;
        float scale;
        boolean missingTexture;
        BlockState state;
        int light;
        int age, maxAge;
    }

    static final class GlitchCube {
        double x, y, z, prevX, prevY, prevZ;
        double vx, vy, vz;
        float size;
        int age, maxAge;
    }

    static final class ShockRing {
        final Vec3 center;
        final float startRadius;
        final float expandPerTick;
        final int maxAge;
        final int argb;
        int age;

        ShockRing(Vec3 center, float startRadius, float expandPerTick, int maxAge, int argb) {
            this.center = center;
            this.startRadius = startRadius;
            this.expandPerTick = expandPerTick;
            this.maxAge = maxAge;
            this.argb = argb;
        }
    }

    private record CullVolume(int mode, double cx, double cy, double cz, float param, float maxRadius,
            boolean hideAll, LongOpenHashSet displacedCells) {
        static final CullVolume NONE = new CullVolume(0, 0, 0, 0, 0, 0, false, null);

        static CullVolume radialOutward(double cx, double cy, double cz, float radius, boolean hideAll,
                LongOpenHashSet displaced) {
            return new CullVolume(1, cx, cy, cz, radius * radius, radius, hideAll, displaced);
        }

        static CullVolume chunkCollapse(double cx, double cy, double cz, float progress, float maxRadius,
                LongOpenHashSet displaced) {
            return new CullVolume(2, cx, cy, cz, progress, maxRadius, progress >= 0.99F, displaced);
        }

        CullVolume withDisplaced(LongOpenHashSet displaced) {
            return new CullVolume(mode, cx, cy, cz, param, maxRadius, hideAll, displaced);
        }

        boolean hides(int x, int y, int z) {
            if (hideAll) {
                return true;
            }
            if (displacedCells != null && !displacedCells.isEmpty()) {
                long cellKey = packCell(Math.floorDiv(x, SLAB_CELL_SIZE), Math.floorDiv(z, SLAB_CELL_SIZE));
                if (displacedCells.contains(cellKey)) {
                    return true;
                }
            }
            if (mode == 0) {
                return false;
            }
            if (mode == 1) {
                double dx = x + 0.5D - cx;
                double dz = z + 0.5D - cz;
                int cellHash = ((x >> 2) * 374761393 + (z >> 2) * 668265263) ^ ((y >> 2) * 2147483647);
                float jag = ((cellHash & 0xFF) / 255.0F - 0.5F) * 14.0F;
                double distSq = dx * dx + dz * dz;
                double threshold = Math.max(0.0D, maxRadius + jag);
                return distSq <= threshold * threshold;
            }
            return chunkThreshold(x, z, cx, cz, maxRadius) <= param;
        }

        static float chunkThreshold(int x, int z, double cx, double cz, float maxRadius) {
            int gx = Math.floorDiv(x, SLAB_CELL_SIZE);
            int gz = Math.floorDiv(z, SLAB_CELL_SIZE);
            double dx = (gx * SLAB_CELL_SIZE + SLAB_CELL_SIZE * 0.5D) - cx;
            double dz = (gz * SLAB_CELL_SIZE + SLAB_CELL_SIZE * 0.5D) - cz;
            float normDist = (float) (Math.sqrt(dx * dx + dz * dz) / Math.max(1.0F, maxRadius));
            int h = gx * 73856093 ^ gz * 19349663;
            h = (h ^ (h >>> 13)) * 1274126177;
            float jitter = ((h & 0xFF) / 255.0F) * 0.34F;
            return Mth.clamp(normDist * 0.72F + jitter, 0.0F, 1.0F);
        }
    }
}
