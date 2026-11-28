package org.agmas.noellesroles.client;

import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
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
 * 命令方块模式结局演出的客户端总导演。
 *
 * <p>包含：
 * <ul>
 *   <li>6 大命令方块传说实体巨人（HIM、恐惧魔王狂暴形态、铁傀儡、Null、Error404、方块石头人）依次降临、落地剧震与专属威慑音效；</li>
 *   <li>地面 8x8 区块网格切分后的真实地表块随机上下错乱偏移渲染（先错位浮空撕裂，再整片塌陷坠入深渊或向上碎裂湮灭）；</li>
 *   <li>防穿模的多机位电影硬切 + 高密度分层音效 + 物理冲击波与 8-Tap 径向动态模糊后处理。</li>
 * </ul></p>
 */
@Environment(EnvType.CLIENT)
public final class CommandBlockFinaleClient {
    public static final CommandBlockFinaleClient INSTANCE = new CommandBlockFinaleClient();

    /** 地面错乱切分的网格单元尺寸（8x8 方块为一片板块）。 */
    static final int SLAB_CELL_SIZE = 8;
    private static final int MAX_DISPLACED_CELLS = 36;
    private static final int MAX_BLOCKS_PER_CELL = 44;
    private static final int MAX_WORLD_SHARDS = 340;
    private static final int MAX_CORE_SHARDS = 220;
    private static final int MAX_GLITCH_CUBES = 54;
    private static final int SCAN_BUDGET_PER_TICK = 30000;
    private static final int CULL_Y_DOWN = 48;
    private static final int CULL_Y_UP = 64;

    /** 6 座巨型传说实体的依次降落时刻（每 6 tick 砸落一尊，间隔感与威慑感拉满）。 */
    static final int[] TITAN_DROP_TICKS = {54, 60, 66, 72, 78, 84};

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
    private int scanDy;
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
        return Mth.clamp(INSTANCE.arenaRadius * 0.72F, 24.0F, 42.0F);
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
            return INSTANCE.tick >= 78;
        }
        return INSTANCE.tick >= 168;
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
        this.arenaRadius = Mth.clamp(packet.arenaRadius(), 20.0F, 96.0F);
        this.duration = Math.max(80, packet.durationTicks());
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

        this.scanRadius = Mth.clamp(Math.round(this.arenaRadius * 0.85F), 24, 44);
        this.scanDx = -scanRadius;
        this.scanDz = -scanRadius;
        this.scanDy = -16;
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

    // ==================== 逐 Tick 推进与高密度电影音效编排 ====================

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

    /** 命令方块破碎演出（260 tick / 13.0 秒）。 */
    private void tickDestroyed(Minecraft mc) {
        if (tick < 64 && tick % 4 == 0) {
            spawnGlitchCubeNear(anchor, 11.0D, 0.25D);
        }
        if (tick < 60) {
            int hbInterval = tick < 24 ? 10 : (tick < 44 ? 6 : 4);
            if (tick % hbInterval == 0) {
                float rise = 0.72F + (tick / 60.0F) * 0.65F;
                playUi(mc, SoundEvents.WARDEN_HEARTBEAT, 1.0F, rise);
                playUi(mc, SoundEvents.END_PORTAL_FRAME_FILL, 0.78F, rise + 0.1F);
            }
        }
        if (tick == 6 || tick == 28 || tick == 48) {
            playUi(mc, NRSounds.BROKEN_ALARM, 0.85F, 0.90F + (tick / 60.0F) * 0.25F);
            playUi(mc, SoundEvents.RESPAWN_ANCHOR_CHARGE, 0.95F, 0.75F + (tick / 60.0F) * 0.45F);
        }
        if (tick == 14 || tick == 32 || tick == 42 || tick == 52 || tick == 58) {
            playUi(mc, NRSounds.SHORT_CIRCUIT, 0.90F, 0.80F + (tick / 60.0F) * 0.55F);
            playUi(mc, SoundEvents.GLASS_BREAK, 0.85F, 0.68F + random.nextFloat() * 0.4F);
            playUi(mc, SoundEvents.ENDERMAN_TELEPORT, 0.75F, 0.55F + (tick / 60.0F) * 0.6F);
        }
        if (tick == 20) {
            playUi(mc, SoundEvents.ELDER_GUARDIAN_CURSE, 0.85F, 0.68F);
        }
        if (tick == 46) {
            playUi(mc, SoundEvents.LIGHTNING_BOLT_IMPACT, 1.0F, 0.82F);
            playUi(mc, SoundEvents.AMETHYST_CLUSTER_BREAK, 1.0F, 0.65F);
            playUi(mc, SoundEvents.ENDER_DRAGON_FLAP, 0.95F, 0.55F);
        }
        if (tick == 56) {
            playUi(mc, SoundEvents.WARDEN_ROAR, 0.75F, 0.72F);
        }
        if (tick == 60) {
            playUi(mc, NRSounds.TIME_STOP, 1.0F, 1.05F);
            playUi(mc, SoundEvents.BEACON_DEACTIVATE, 1.0F, 0.52F);
        }

        // 第 64 tick：命令方块爆碎！
        if (tick == 64) {
            explodeCommandBlockCore();
            shockRings.add(new ShockRing(anchor, 2.0F, 6.2F, 44, 0xFFDC55FF));
            shockRings.add(new ShockRing(anchor, 1.2F, 4.5F, 52, 0xFFFFFFFF));
            shockRings.add(new ShockRing(ground.add(0.0D, 1.5D, 0.0D), 2.5F, 5.2F, 46, 0xFFB833FF));
            playUi(mc, SoundEvents.WARDEN_SONIC_BOOM, 1.0F, 0.58F);
            playUi(mc, SoundEvents.ENDER_DRAGON_DEATH, 0.82F, 0.72F);
            playUi(mc, SoundEvents.GENERIC_EXPLODE.value(), 1.0F, 0.48F);
            playUi(mc, SoundEvents.TOTEM_USE, 0.88F, 0.62F);
            playUi(mc, SoundEvents.TRIDENT_THUNDER.value(), 1.0F, 0.68F);
            playUi(mc, SoundEvents.GLASS_BREAK, 1.0F, 0.48F);
            playUi(mc, SoundEvents.GLASS_BREAK, 0.95F, 0.92F);
            playUi(mc, SoundEvents.AMETHYST_CLUSTER_BREAK, 1.0F, 0.52F);
        }
        if (tick == 68 || tick == 72 || tick == 76) {
            playUi(mc, SoundEvents.GLASS_BREAK, 0.95F, 0.55F + (tick - 68) * 0.08F);
            playUi(mc, SoundEvents.LIGHTNING_BOLT_THUNDER, 0.90F, 0.60F + (tick - 68) * 0.04F);
            playUi(mc, SoundEvents.GENERIC_EXPLODE.value(), 0.72F, 0.65F);
        }

        // 第 82 tick：先对地面进行 8x8 板块划分并触发随机上下错乱浮空，随后 132 tick 起全图碎裂飞散！
        if (tick == 86 || tick == 134 || tick == 180) {
            playUi(mc, NRSounds.SHORT_CIRCUIT, 0.95F, tick == 134 ? 0.88F : 1.12F);
            playUi(mc, SoundEvents.ENDERMAN_TELEPORT, 0.92F, 0.52F);
            playUi(mc, SoundEvents.ENDER_DRAGON_FLAP, 1.0F, 0.48F);
            playUi(mc, SoundEvents.LIGHTNING_BOLT_IMPACT, 0.95F, 0.72F);
            playUi(mc, SoundEvents.AMETHYST_CLUSTER_BREAK, 1.0F, 0.55F);
            shockRings.add(new ShockRing(ground.add(0.0D, 2.0D, 0.0D), 2.5F, 5.0F, 36,
                    tick == 134 ? 0xFFFF3868 : 0xFFCC44FF));
        }
        if (tick == 104 || tick == 154 || tick == 200) {
            playUi(mc, SoundEvents.WARDEN_SONIC_BOOM, 0.78F, 0.68F);
            playUi(mc, SoundEvents.LIGHTNING_BOLT_THUNDER, 0.95F, 0.58F + random.nextFloat() * 0.22F);
            playUi(mc, SoundEvents.RESPAWN_ANCHOR_DEPLETE.value(), 0.92F, 0.58F);
        }
        if (tick == 180) {
            playUi(mc, SoundEvents.ENDER_DRAGON_GROWL, 0.95F, 0.60F);
            playUi(mc, SoundEvents.ELDER_GUARDIAN_CURSE, 0.80F, 0.52F);
        }

        if (tick >= 124 && tick <= 222) {
            float progress = smooth((tick - 124.0F) / 96.0F);
            float maxR = Math.max(arenaRadius * 1.9F, 96.0F);
            float innerR = progress * maxR;
            cullVolume = CullVolume.radialOutward(ground.x, ground.y, ground.z, innerR,
                    progress >= 0.985F, snapshotDisplacedKeys());
            markRingDirty(mc.level, lastWaveProgress < 0 ? 0.0F : lastWaveProgress * maxR, innerR);
            spawnWorldShatterWave(mc.level, lastWaveProgress < 0 ? 0.0F : lastWaveProgress * maxR, innerR, true);
            lastWaveProgress = progress;

            if (tick % 4 == 0) {
                spawnGlitchCubeNear(ground.add(0.0D, 7.0D, 0.0D), Math.min(innerR + 8.0D, 46.0D), 0.35D);
            }
            if (tick % 5 == 0) {
                int phase = (tick / 5) % 4;
                switch (phase) {
                    case 0 -> playUi(mc, SoundEvents.GLASS_BREAK, 0.85F, 0.55F + random.nextFloat() * 0.45F);
                    case 1 -> playUi(mc, SoundEvents.WITHER_BREAK_BLOCK, 0.78F, 0.46F + random.nextFloat() * 0.28F);
                    case 2 -> playUi(mc, SoundEvents.AMETHYST_CLUSTER_BREAK, 0.88F, 0.50F + random.nextFloat() * 0.45F);
                    default -> {
                        playUi(mc, SoundEvents.DEEPSLATE_BREAK, 0.90F, 0.48F + random.nextFloat() * 0.25F);
                        playUi(mc, SoundEvents.CHORUS_FRUIT_TELEPORT, 0.65F, 0.55F + random.nextFloat() * 0.4F);
                    }
                }
            }
            if (tick % 16 == 0) {
                playUi(mc, SoundEvents.GENERIC_EXPLODE.value(), 0.68F, 0.52F + random.nextFloat() * 0.22F);
                playUi(mc, NRSounds.SHORT_CIRCUIT, 0.68F, 0.85F + random.nextFloat() * 0.35F);
            }
        }

        if (tick == 224) {
            playUi(mc, SoundEvents.END_PORTAL_SPAWN, 1.0F, 0.48F);
            playUi(mc, SoundEvents.CONDUIT_DEACTIVATE, 1.0F, 0.55F);
            playUi(mc, SoundEvents.WARDEN_SONIC_BOOM, 0.82F, 0.48F);
        }
        if (tick == 238) {
            playUi(mc, SoundEvents.TOTEM_USE, 0.75F, 0.52F);
            playUi(mc, SoundEvents.AMETHYST_BLOCK_CHIME, 1.0F, 0.68F);
        }
        if (tick == 248) {
            playUi(mc, SoundEvents.BEACON_DEACTIVATE, 0.95F, 0.48F);
        }
    }

    /** 命令方块获胜演出（300 tick / 15.0 秒）：6 尊传说巨人重锤降临 + 地面 8x8 随机上下错乱板块 + 深渊崩塌。 */
    private void tickVictory(Minecraft mc) {
        // Shot 1 (0..54): 卫星锁定 + 加速滴答扫描 + 警报
        if (tick < 52 && tick % 3 == 0) {
            float p = tick / 52.0F;
            playUi(mc, SoundEvents.UI_BUTTON_CLICK.value(), 0.68F, 1.05F + p * 0.85F);
            if (tick % 6 == 0) {
                playUi(mc, NRSounds.BEEP, 0.65F, 0.88F + p * 0.58F);
            }
            if (tick % 12 == 0) {
                playUi(mc, SoundEvents.WARDEN_HEARTBEAT, 0.92F, 0.85F + p * 0.45F);
            }
        }
        if (tick == 18 || tick == 34) {
            playUi(mc, NRSounds.C4_BEEP, 0.85F, tick == 18 ? 0.95F : 1.25F);
            playUi(mc, SoundEvents.END_PORTAL_FRAME_FILL, 0.92F, tick == 18 ? 0.82F : 1.08F);
        }
        if (tick == 40) {
            playUi(mc, NRSounds.BROKEN_ALARM, 0.88F, 1.0F);
            playUi(mc, SoundEvents.RESPAWN_ANCHOR_CHARGE, 0.95F, 0.85F);
            playUi(mc, SoundEvents.ELDER_GUARDIAN_CURSE, 0.82F, 0.72F);
        }

        // Shot 2 (54..96): 6 尊巨型传说实体逐一从天而降（每尊落地带独立重锤震撼音效 + 脚下冲击环！）
        float titanR = titanRingRadius();
        for (int i = 0; i < TITAN_DROP_TICKS.length; i++) {
            int landTick = TITAN_DROP_TICKS[i] + 4; // 下降 4 tick 后重重砸地！
            if (tick == TITAN_DROP_TICKS[i]) {
                // 降临前破空呼啸
                playUi(mc, SoundEvents.ENDER_DRAGON_FLAP, 0.88F, 0.52F + i * 0.04F);
            }
            if (tick == landTick) {
                double ang = (i / 6.0D) * Math.PI * 2.0D + 0.35D;
                Vec3 footPos = new Vec3(ground.x + Math.cos(ang) * titanR, ground.y + 0.8D, ground.z + Math.sin(ang) * titanR);
                int ringColor = switch (i) {
                    case 0 -> 0xFFFFFFFF; // HIM 圣白
                    case 1 -> 0xFF9C22FF; // 恐惧魔王 暗紫
                    case 2 -> 0xFFDCE6F2; // 铁傀儡 钢白
                    case 3 -> 0xFF552288; // Null 虚空紫黑
                    case 4 -> 0xFFFF142A; // Error404 错误猩红
                    default -> 0xFFFFAA33; // 石头人 熔岩岩土
                };
                shockRings.add(new ShockRing(footPos, 2.2F, 3.8F, 26, ringColor));
                playTitanLandingSound(mc, i);
            }
        }
        if (tick == 54) {
            playUi(mc, SoundEvents.BEACON_ACTIVATE, 1.0F, 0.58F);
            shockRings.add(new ShockRing(ground.add(0.0D, 1.0D, 0.0D), 3.0F, 4.4F, 30, 0xFFFF2244));
        }

        // Shot 3 (96..126): 仰视天穹巨块 + 宽字距故障冲击
        if (tick == 96) {
            playUi(mc, SoundEvents.WITHER_SPAWN, 1.0F, 0.62F);
            playUi(mc, SoundEvents.TRIDENT_THUNDER.value(), 0.95F, 0.65F);
            playUi(mc, SoundEvents.ENDER_DRAGON_FLAP, 1.0F, 0.52F);
        }
        if (tick == 102 || tick == 110 || tick == 116) {
            playUi(mc, NRSounds.SHORT_CIRCUIT, 0.92F, 0.82F + (tick - 102) * 0.025F);
            playUi(mc, SoundEvents.ENDERMAN_TELEPORT, 0.85F, 0.55F + (tick - 102) * 0.03F);
            playUi(mc, SoundEvents.WARDEN_HEARTBEAT, 1.0F, 1.15F);
        }
        if (tick == 121) {
            playUi(mc, NRSounds.TIME_STOP, 1.0F, 0.88F);
            playUi(mc, SoundEvents.WARDEN_ROAR, 0.85F, 0.68F);
        }

        // Shot 4 (126..170): 超广角地平线全景 + 猩红苍穹大爆发
        if (tick == 126) {
            shockRings.add(new ShockRing(anchor, 2.2F, 7.6F, 44, 0xFFFF1830));
            shockRings.add(new ShockRing(ground.add(0.0D, 2.0D, 0.0D), 2.5F, 6.2F, 40, 0xFF33F0FF));
            playUi(mc, SoundEvents.WARDEN_SONIC_BOOM, 1.0F, 0.50F);
            playUi(mc, SoundEvents.END_PORTAL_SPAWN, 1.0F, 0.58F);
            playUi(mc, SoundEvents.LIGHTNING_BOLT_THUNDER, 1.0F, 0.58F);
            playUi(mc, SoundEvents.TRIDENT_THUNDER.value(), 1.0F, 0.62F);
            playUi(mc, SoundEvents.ENDER_DRAGON_GROWL, 0.95F, 0.54F);
            playUi(mc, SoundEvents.TOTEM_USE, 0.82F, 0.55F);
            playUi(mc, SoundEvents.GENERIC_EXPLODE.value(), 0.95F, 0.45F);
        }
        if (tick == 134 || tick == 144 || tick == 156) {
            playUi(mc, SoundEvents.LIGHTNING_BOLT_IMPACT, 0.88F, 0.65F + random.nextFloat() * 0.35F);
            playUi(mc, SoundEvents.RESPAWN_ANCHOR_DEPLETE.value(), 0.92F, 0.62F);
            playUi(mc, NRSounds.SHORT_CIRCUIT, 0.85F, 1.08F);
        }

        // Shot 5 (170..214): 高空战术斜飞 + 地面 8x8 划分并剧烈随机上下错乱隆起/下陷！
        if (tick == 170) {
            playUi(mc, NRSounds.BROKEN_ALARM, 0.88F, 0.88F);
            playUi(mc, SoundEvents.BEACON_ACTIVATE, 1.0F, 0.85F);
            playUi(mc, SoundEvents.ENDER_DRAGON_FLAP, 0.95F, 0.58F);
            shockRings.add(new ShockRing(ground.add(0.0D, 1.5D, 0.0D), 3.0F, 5.8F, 36, 0xFF28F0FF));
        }
        if (tick >= 172 && tick < 212 && tick % 5 == 0) {
            float p = (tick - 172.0F) / 40.0F;
            playUi(mc, NRSounds.BEEP, 0.72F, 1.05F + p * 0.65F);
            playUi(mc, SoundEvents.PISTON_EXTEND, 0.85F, 0.52F + p * 0.38F);
            if (tick % 10 == 0) {
                playUi(mc, SoundEvents.DEEPSLATE_BREAK, 0.92F, 0.48F);
                playUi(mc, SoundEvents.LIGHTNING_BOLT_IMPACT, 0.82F, 0.82F + p * 0.35F);
                playUi(mc, SoundEvents.SHULKER_TELEPORT, 0.78F, 0.65F + p * 0.4F);
            }
        }
        if (tick == 206) {
            playUi(mc, NRSounds.TIME_STOP, 0.95F, 0.95F);
            playUi(mc, SoundEvents.RESPAWN_ANCHOR_CHARGE, 1.0F, 0.62F);
        }

        if (tick >= 126 && tick < 268 && tick % 4 == 0) {
            spawnGlitchCubeNear(ground.add(0.0D, 8.0D, 0.0D), arenaRadius * 0.92D, 0.30D);
        }

        // Shot 6 (214..268): 深渊俯冲镜 + 错乱板块整片坠入漆黑深渊！
        if (tick == 214) {
            shockRings.add(new ShockRing(anchor, 2.2F, 8.4F, 46, 0xFFFFFFFF));
            shockRings.add(new ShockRing(ground.add(0.0D, 1.5D, 0.0D), 4.0F, 6.6F, 48, 0xFFFF1840));
            playUi(mc, SoundEvents.ENDER_DRAGON_DEATH, 0.90F, 0.58F);
            playUi(mc, SoundEvents.WARDEN_SONIC_BOOM, 1.0F, 0.48F);
            playUi(mc, SoundEvents.GENERIC_EXPLODE.value(), 1.0F, 0.42F);
            playUi(mc, SoundEvents.GLASS_BREAK, 1.0F, 0.44F);
            playUi(mc, SoundEvents.TRIDENT_THUNDER.value(), 1.0F, 0.52F);
            playUi(mc, SoundEvents.TOTEM_USE, 0.85F, 0.58F);
        }
        if (tick >= 214 && tick <= 270) {
            float progress = smooth((tick - 214.0F) / 54.0F);
            float maxR = Math.max(arenaRadius * 1.85F, 92.0F);
            cullVolume = CullVolume.chunkCollapse(ground.x, ground.y, ground.z, progress, maxR, snapshotDisplacedKeys());
            markChunkGridDirty(mc.level, lastWaveProgress, progress, maxR);
            spawnChunkCollapseWave(mc.level, lastWaveProgress < 0 ? 0.0F : lastWaveProgress, progress, maxR);
            lastWaveProgress = progress;

            if (tick % 4 == 0) {
                int phase = (tick / 4) % 4;
                switch (phase) {
                    case 0 -> playUi(mc, SoundEvents.WITHER_BREAK_BLOCK, 0.88F, 0.42F + random.nextFloat() * 0.22F);
                    case 1 -> playUi(mc, SoundEvents.DEEPSLATE_BREAK, 0.95F, 0.46F + random.nextFloat() * 0.24F);
                    case 2 -> playUi(mc, SoundEvents.GLASS_BREAK, 0.86F, 0.52F + random.nextFloat() * 0.35F);
                    default -> playUi(mc, SoundEvents.BASALT_BREAK, 0.92F, 0.44F + random.nextFloat() * 0.22F);
                }
            }
            if (tick == 228 || tick == 242 || tick == 256) {
                playUi(mc, SoundEvents.LIGHTNING_BOLT_THUNDER, 0.95F, 0.52F);
                playUi(mc, SoundEvents.GENERIC_EXPLODE.value(), 0.82F, 0.48F);
                playUi(mc, NRSounds.SHORT_CIRCUIT, 0.82F, 0.78F);
            }
        }

        // Shot 7 (266..300)
        if (tick == 266) {
            playUi(mc, SoundEvents.CONDUIT_DEACTIVATE, 1.0F, 0.48F);
            playUi(mc, SoundEvents.WARDEN_SONIC_BOOM, 0.88F, 0.45F);
            playUi(mc, NRSounds.SHORT_CIRCUIT, 0.92F, 0.64F);
        }
        if (tick == 280) {
            playUi(mc, SoundEvents.END_PORTAL_SPAWN, 0.92F, 0.44F);
            playUi(mc, SoundEvents.BEACON_DEACTIVATE, 1.0F, 0.45F);
        }
        if (tick == 290) {
            playUi(mc, SoundEvents.ELDER_GUARDIAN_CURSE, 0.72F, 0.48F);
        }
    }

    /** 每尊传说巨人砸地时的专属多轨威慑重击音效！ */
    private void playTitanLandingSound(Minecraft mc, int titanIndex) {
        // 共同重锤砸地基底
        playUi(mc, SoundEvents.ANVIL_LAND, 1.0F, 0.44F + titanIndex * 0.03F);
        playUi(mc, SoundEvents.GENERIC_EXPLODE.value(), 0.95F, 0.46F + titanIndex * 0.03F);
        playUi(mc, SoundEvents.LIGHTNING_BOLT_IMPACT, 0.92F, 0.68F + titanIndex * 0.04F);
        // 各自标志性威慑声纹
        switch (titanIndex) {
            case 0 -> { // HIM: 雷神三叉戟 + 音爆 + 图腾神威
                playUi(mc, SoundEvents.WARDEN_SONIC_BOOM, 0.95F, 0.64F);
                playUi(mc, SoundEvents.TRIDENT_THUNDER.value(), 1.0F, 0.65F);
            }
            case 1 -> { // 恐惧魔王: 监守者怒吼 + 凋灵降临
                playUi(mc, SoundEvents.WARDEN_ROAR, 0.95F, 0.62F);
                playUi(mc, SoundEvents.WITHER_SPAWN, 0.82F, 0.58F);
            }
            case 2 -> { // 铁傀儡: 巨型金属铁块重击
                playUi(mc, SoundEvents.IRON_GOLEM_REPAIR, 1.0F, 0.45F);
                playUi(mc, SoundEvents.IRON_GOLEM_HURT, 0.95F, 0.52F);
            }
            case 3 -> { // Null: 远古守卫者空间诅咒 + 末影虚空跃迁
                playUi(mc, SoundEvents.ELDER_GUARDIAN_CURSE, 0.92F, 0.55F);
                playUi(mc, SoundEvents.ENDERMAN_TELEPORT, 0.95F, 0.45F);
            }
            case 4 -> { // Error404: 刺耳短路电流 + 警报
                playUi(mc, NRSounds.SHORT_CIRCUIT, 1.0F, 0.88F);
                playUi(mc, NRSounds.BROKEN_ALARM, 0.85F, 1.08F);
            }
            default -> { // 方块石头人: 巨岩崩裂 + 雷鸣
                playUi(mc, SoundEvents.WITHER_BREAK_BLOCK, 1.0F, 0.42F);
                playUi(mc, SoundEvents.DEEPSLATE_BREAK, 1.0F, 0.44F);
                playUi(mc, SoundEvents.LIGHTNING_BOLT_THUNDER, 1.0F, 0.55F);
            }
        }
    }

    private void playStartSounds(Minecraft mc) {
        if (kind == CommandBlockFinaleS2CPacket.KIND_DESTROYED) {
            playUi(mc, SoundEvents.BEACON_DEACTIVATE, 1.0F, 0.68F);
            playUi(mc, SoundEvents.PORTAL_TRIGGER, 0.88F, 0.54F);
            playUi(mc, SoundEvents.WARDEN_HEARTBEAT, 1.0F, 0.75F);
            playUi(mc, NRSounds.SHORT_CIRCUIT, 0.85F, 0.88F);
        } else {
            playUi(mc, SoundEvents.BEACON_ACTIVATE, 1.0F, 1.12F);
            playUi(mc, SoundEvents.PORTAL_TRIGGER, 0.82F, 0.75F);
            playUi(mc, SoundEvents.WARDEN_HEARTBEAT, 0.95F, 0.82F);
            playUi(mc, NRSounds.BEEP, 0.78F, 1.0F);
        }
    }

    private static void playUi(Minecraft mc, SoundEvent sound, float volume, float pitch) {
        LocalPlayer player = mc.player;
        if (player != null && sound != null) {
            player.playNotifySound(sound, SoundSource.MASTER, volume, pitch);
        }
    }

    // ==================== 地面 8x8 随机上下错乱偏移板块系统 ====================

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
            // 错乱上下交替隆起/下陷（+4..+13 格 或 -3.5..-10.5 格），形成极具视觉冲击的断层地景！
            boolean liftUp = ((cell.cellX + cell.cellZ + (hash & 1)) & 1) == 0;
            float mag = 3.8F + ((Math.abs(hash >>> 4) % 100) / 100.0F) * 8.6F;
            cell.targetOffsetY = liftUp ? mag : -mag * 0.82F;
            cell.tiltX = (((hash >>> 12) & 0xFF) / 255.0F - 0.5F) * 9.0F;
            cell.tiltZ = (((hash >>> 20) & 0xFF) / 255.0F - 0.5F) * 9.0F;
            cell.phaseSeed = ((hash >>> 8) & 0xFF) * 0.08F;

            if (kind == CommandBlockFinaleS2CPacket.KIND_VICTORY) {
                // 获胜演出：Shot 5 (170..204) 逐片错乱隆起/下陷；Shot 6 (214..258) 整片掉进虚空！
                cell.displaceStartTick = 170 + (i * 32) / Math.max(1, limit);
                cell.collapseStartTick = 214 + (i * 40) / Math.max(1, limit);
            } else {
                // 破碎演出：Shot 3 (82..126) 逐片错乱隆起/下陷；Shot 4-5 (130..202) 向天空失重飞散！
                cell.displaceStartTick = 82 + (i * 40) / Math.max(1, limit);
                cell.collapseStartTick = 130 + (i * 68) / Math.max(1, limit);
            }
            groundCells.add(cell);
        }
    }

    private void tickDisplacedCells(Minecraft mc) {
        if (!cellsFinalized && (scanDone || tick >= 30)) {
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
                    // 剧烈弹出并伴随微小地壳震颤悬浮
                    float age = (tick - cell.displaceStartTick) / 10.0F;
                    float spring = Mth.clamp(age, 0.0F, 1.0F);
                    // 带一点弹性过冲，视觉上更有“板块猛地弹飞/砸陷”的力量感！
                    float overshoot = 1.0F + 0.16F * Mth.sin(spring * Mth.PI) * (1.0F - spring * 0.5F);
                    float floatWave = Mth.sin(tick * 0.14F + cell.phaseSeed) * 0.65F;
                    cell.offsetY = cell.targetOffsetY * smooth(spring) * overshoot + floatWave;
                } else {
                    // 崩塌阶段：获胜模式向深渊加速坠落；破碎模式向天穹失重撕裂升空
                    if (kind == CommandBlockFinaleS2CPacket.KIND_VICTORY) {
                        cell.velY -= 0.14F;
                    } else {
                        cell.velY += 0.11F;
                    }
                    cell.offsetY += cell.velY;
                }
            }
        }
        if (addedNew) {
            // 同步更新无锁区块剔除快照，让原版和 Sodium 立即隐藏被切出的地面板块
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
        int minSecY = Math.max(level.getMinSection(), SectionPos.blockToSectionCoord(Mth.floor(ground.y) - 20));
        int maxSecY = Math.min(level.getMaxSection() - 1, SectionPos.blockToSectionCoord(Mth.floor(ground.y) + 28));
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

    // ==================== 安全防穿模的多机位电影运镜 ====================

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
        double r = Mth.clamp(arenaRadius * 0.88F, 32.0F, 54.0F);
        double safeLowY = Math.max(ground.y + 8.0D, anchor.y - 11.0D);
        Vec3 camPos;
        Vec3 lookTarget;
        float fov;
        float roll;
        float shake;

        if (t < 46.0F) {
            float p = smooth(t / 46.0F);
            Vec3 from = new Vec3(anchor.x + r * 1.05D, safeLowY - 1.5D, anchor.z + r * 0.42D);
            Vec3 to = new Vec3(anchor.x + r * 0.78D, safeLowY + 2.5D, anchor.z + r * 0.30D);
            camPos = from.lerp(to, p);
            lookTarget = anchor.add(0.0D, -1.5D, 0.0D);
            fov = Mth.lerp(p, 70.0F, 54.0F);
            roll = Mth.lerp(p, -2.5F, 2.5F);
            shake = 0.14F + p * 0.60F;
        } else if (t < 86.0F) {
            if (t < 64.0F) {
                float p = smooth((t - 46.0F) / 18.0F);
                Vec3 from = anchor.add(-26.5D, -5.0D, 14.5D);
                Vec3 to = anchor.add(-23.0D, -3.5D, 12.5D);
                camPos = from.lerp(to, p);
                lookTarget = anchor;
                fov = Mth.lerp(p, 54.0F, 44.0F);
                roll = Mth.sin((t - 46.0F) * 0.55F) * 3.5F;
                shake = 0.50F + p * 0.90F;
            } else {
                float p = smooth((t - 64.0F) / 22.0F);
                float kick = (float) Math.sin(Math.min(1.0F, (t - 64.0F) / 10.0F) * Math.PI * 0.5D);
                Vec3 base = anchor.add(-23.0D, -3.5D, 12.5D);
                Vec3 back = anchor.add(-46.0D, 8.5D, 25.0D);
                camPos = base.lerp(back, kick);
                lookTarget = anchor.lerp(ground.add(0.0D, 4.0D, 0.0D), p * 0.32D);
                fov = Mth.lerp(kick, 44.0F, 96.0F) - p * 8.0F;
                roll = (1.0F - p) * 11.0F * Mth.sin((t - 64.0F) * 0.55F);
                shake = 2.6F * (1.0F - p * 0.58F);
            }
        } else if (t < 134.0F) {
            // Shot 3: 东北高空对角宏大全景——清晰展示地面 8x8 板块猛烈随机上下错乱浮动！
            float p = smooth((t - 86.0F) / 48.0F);
            Vec3 from = new Vec3(ground.x + r * 1.15D, anchor.y + 16.0D, ground.z - r * 1.10D);
            Vec3 to = new Vec3(ground.x + r * 0.92D, anchor.y + 22.0D, ground.z - r * 0.88D);
            camPos = from.lerp(to, p);
            lookTarget = ground.add(0.0D, 3.0D, 0.0D);
            fov = Mth.lerp(p, 84.0F, 78.0F);
            roll = -4.0F + p * 2.0F;
            shake = t < 94.0F ? 1.5F * (1.0F - (t - 86.0F) / 8.0F) : 0.48F;
        } else if (t < 180.0F) {
            float p = smooth((t - 134.0F) / 46.0F);
            Vec3 from = new Vec3(ground.x - r * 1.05D, safeLowY + 2.5D, ground.z - r * 0.35D);
            Vec3 to = new Vec3(ground.x - r * 0.15D, safeLowY + 8.0D, ground.z + r * 0.55D);
            camPos = from.lerp(to, p);
            lookTarget = ground.add(r * 0.32D, Mth.lerp(p, 4.0D, 14.0D), -r * 0.10D);
            fov = Mth.lerp(p, 86.0F, 96.0F);
            roll = 5.5F - p * 8.5F;
            shake = t < 142.0F ? 1.6F * (1.0F - (t - 134.0F) / 8.0F) : 0.58F;
        } else if (t < 224.0F) {
            float p = smooth((t - 180.0F) / 44.0F);
            camPos = new Vec3(ground.x - r * 0.35D, anchor.y + 8.0D + p * 12.0D, ground.z + r * 0.85D);
            Vec3 skyLook = anchor.add(0.0D, 26.0D, 0.0D);
            Vec3 voidLook = ground.add(0.0D, -16.0D, 0.0D);
            lookTarget = skyLook.lerp(voidLook, p);
            fov = Mth.lerp(p, 82.0F, 102.0F);
            roll = Mth.lerp(p, -6.5F, 6.5F);
            shake = 0.72F;
        } else {
            float p = smooth((t - 224.0F) / Math.max(1.0F, duration - 224.0F));
            Vec3 from = new Vec3(ground.x, anchor.y + 18.0D, ground.z + r * 0.90D);
            Vec3 to = new Vec3(ground.x, anchor.y + 34.0D, ground.z + r * 1.75D);
            camPos = from.lerp(to, p);
            lookTarget = anchor.lerp(ground, 0.45D);
            fov = Mth.lerp(p, 96.0F, 114.0F);
            roll = p * 8.0F;
            shake = 0.50F * (1.0F - p);
        }

        return buildPose(camPos, lookTarget, fov, roll, shake, t);
    }

    private CameraPose computeVictoryCamera(float t) {
        double r = Mth.clamp(arenaRadius * 0.90F, 34.0F, 56.0F);
        double titanR = titanRingRadius();
        double safeLowY = Math.max(ground.y + 8.5D, anchor.y - 11.0D);
        Vec3 camPos;
        Vec3 lookTarget;
        float fov;
        float roll;
        float shake;

        if (t < 54.0F) {
            // Shot 1: 高空偏轴卫星俯拍锁定
            float p = smooth(t / 54.0F);
            double y = Mth.lerp(p, anchor.y + 38.0D, anchor.y + 24.0D);
            camPos = new Vec3(ground.x + 18.0D, y, ground.z + 22.0D);
            lookTarget = ground.add(0.0D, 2.0D, 0.0D);
            fov = Mth.lerp(p, 76.0F, 62.0F);
            roll = 0.0F;
            shake = 0.08F + p * 0.16F;
        } else if (t < 96.0F) {
            // Shot 2: 宽广英雄仰拍机位，拉到巨人环外侧（titanR + 24），将 6 尊 17 格高的传说巨人降临尽收眼底！
            float p = smooth((t - 54.0F) / 42.0F);
            double camDist = titanR + 24.0D;
            Vec3 from = new Vec3(ground.x - 6.0D, safeLowY + 1.0D, ground.z + camDist);
            Vec3 to = new Vec3(ground.x + 6.0D, safeLowY + 4.5D, ground.z + camDist - 6.0D);
            camPos = from.lerp(to, p);
            lookTarget = ground.add(0.0D, 11.5D, 0.0D);
            fov = Mth.lerp(p, 78.0F, 72.0F);
            roll = 0.0F;
            // 每尊巨人砸地瞬间（dropTick + 4）触发强力威慑震屏！
            float titanShake = 0.18F;
            for (int drop : TITAN_DROP_TICKS) {
                float sinceLand = t - (drop + 4.0F);
                if (sinceLand >= 0.0F && sinceLand < 5.0F) {
                    float s = 2.35F * (1.0F - sinceLand / 5.0F);
                    if (s > titanShake) {
                        titanShake = s;
                    }
                }
            }
            shake = titanShake;
        } else if (t < 126.0F) {
            // Shot 3: 东南仰视天穹巨块（安全 3D 距离 ~32 格，绝不怼脸穿模）
            float p = smooth((t - 96.0F) / 30.0F);
            Vec3 from = anchor.add(27.0D, -11.5D, -16.0D);
            Vec3 to = anchor.add(24.0D, -9.5D, -14.0D);
            camPos = from.lerp(to, p);
            lookTarget = anchor;
            fov = Mth.lerp(p, 58.0F, 46.0F);
            roll = Mth.lerp(p, -4.5F, 4.5F);
            shake = t < 104.0F ? 1.45F * (1.0F - (t - 96.0F) / 8.0F) : 0.30F;
        } else if (t < 170.0F) {
            // Shot 4: 超远景地平线全景，把 6 尊巨人 + 命令方块 + 60 道猩红光锥同框！
            float p = smooth((t - 126.0F) / 44.0F);
            double farDist = Math.max(r * 1.45D, titanR + 28.0D);
            Vec3 from = new Vec3(ground.x - farDist, safeLowY + 4.0D, ground.z + farDist * 0.42D);
            Vec3 to = new Vec3(ground.x - farDist * 0.88D, safeLowY + 8.5D, ground.z + farDist * 0.22D);
            camPos = from.lerp(to, p);
            lookTarget = ground.lerp(anchor, 0.56D);
            fov = Mth.lerp(p, 92.0F, 78.0F);
            roll = Mth.lerp(p, 4.5F, -2.0F);
            shake = t < 136.0F ? 2.6F * (1.0F - (t - 126.0F) / 10.0F) : 0.36F;
        } else if (t < 214.0F) {
            // Shot 5: 高空斜角无人机直线横飞，壮观俯瞰地面 8x8 板块划分后随机上下剧烈错乱浮动！
            float p = smooth((t - 170.0F) / 44.0F);
            Vec3 from = new Vec3(ground.x + r * 1.24D, anchor.y + 18.0D, ground.z - r * 1.12D);
            Vec3 to = new Vec3(ground.x - r * 0.48D, anchor.y + 20.0D, ground.z - r * 1.15D);
            camPos = from.lerp(to, p);
            lookTarget = ground.add(0.0D, 2.5D, 0.0D);
            fov = Mth.lerp(p, 80.0F, 86.0F);
            roll = -3.0F;
            shake = 0.36F;
        } else if (t < 266.0F) {
            // Shot 6: 高空深渊俯冲机位，俯瞰错乱板块整片坠入漆黑深渊
            float p = smooth((t - 214.0F) / 52.0F);
            Vec3 from = new Vec3(ground.x + 28.0D, anchor.y + 30.0D, ground.z + 30.0D);
            Vec3 to = new Vec3(ground.x + 16.0D, anchor.y + 18.0D, ground.z + 18.0D);
            camPos = from.lerp(to, p);
            lookTarget = ground.add(0.0D, Mth.lerp(p, -2.0D, -26.0D), 0.0D);
            fov = Mth.lerp(p, 88.0F, 104.0F);
            roll = Mth.lerp(p, 5.5F, -7.5F);
            shake = t < 224.0F ? 2.6F * (1.0F - (t - 214.0F) / 10.0F) : 0.62F;
        } else {
            // Shot 7: 终末深渊光柱收束推镜
            float p = smooth((t - 266.0F) / Math.max(1.0F, duration - 266.0F));
            Vec3 from = new Vec3(ground.x + 18.0D, safeLowY + 8.0D, ground.z + 18.0D);
            Vec3 to = new Vec3(ground.x + 11.0D, safeLowY + 2.0D, ground.z + 11.0D);
            camPos = from.lerp(to, p);
            lookTarget = ground.add(0.0D, -16.0D, 0.0D);
            fov = Mth.lerp(p, 74.0F, 48.0F);
            roll = 0.0F;
            shake = 0.42F * (1.0F - p);
        }

        return buildPose(camPos, lookTarget, fov, roll, shake, t);
    }

    private static CameraPose buildPose(Vec3 pos, Vec3 lookAt, float fov, float roll, float shake, float t) {
        boolean dampShake = io.wifi.starrailexpress.SREClientConfig.instance().disableScreenShake;
        float s = dampShake ? shake * 0.15F : shake;
        float shakeYaw = (Mth.sin(t * 3.1F) * 1.15F + Mth.cos(t * 6.7F) * 0.55F) * s;
        float shakePitch = (Mth.cos(t * 2.7F) * 0.95F + Mth.sin(t * 5.9F) * 0.45F) * s;
        double sx = Mth.sin(t * 4.3F) * 0.16D * s;
        double sy = Mth.cos(t * 3.9F) * 0.14D * s;
        double sz = Mth.sin(t * 4.9F + 1.2F) * 0.16D * s;

        Vec3 finalPos = pos.add(sx, sy, sz);
        Vec3 delta = lookAt.subtract(finalPos);
        double horiz = Math.sqrt(delta.x * delta.x + delta.z * delta.z);
        float yaw = (float) (Math.atan2(delta.z, delta.x) * (180.0D / Math.PI)) - 90.0F + shakeYaw;
        float pitch = Mth.clamp((float) (-(Math.atan2(delta.y, Math.max(0.0001D, horiz)) * (180.0D / Math.PI))) + shakePitch,
                -89.5F, 89.5F);
        float finalRoll = dampShake ? roll * 0.25F : roll;
        return new CameraPose(true, finalPos, yaw, pitch, finalRoll, Mth.clamp(fov, 35.0F, 120.0F));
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

    // ==================== 震撼级 Shader 曲线 ====================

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

            float cutPulse = pulse(t, 46.0F, 6.0F) + pulse(t, 86.0F, 6.0F)
                    + pulse(t, 134.0F, 6.0F) + pulse(t, 180.0F, 6.0F);
            float shock = shockWave(t, 64.0F, 18.0F);
            if (shock <= 0.0F) shock = shockWave(t, 86.0F, 14.0F);
            if (shock <= 0.0F) shock = shockWave(t, 134.0F, 14.0F);
            if (shock <= 0.0F) shock = shockWave(t, 180.0F, 16.0F);

            if (t < 64.0F) {
                float p = t / 64.0F;
                strength = 0.25F + p * 0.55F;
                shatter = p * 0.30F;
                glitch = 0.16F + p * 0.42F + cutPulse * 0.48F;
                rays = 0.12F + p * 0.35F;
                zoomBlur = p * p * 0.42F + cutPulse * 0.35F;
            } else if (t < 86.0F) {
                float p = (t - 64.0F) / 22.0F;
                strength = Mth.lerp(p, 1.0F, 0.72F);
                shatter = Mth.lerp(p, 0.78F, 0.48F);
                glitch = Mth.lerp(p, 0.92F, 0.42F);
                rays = Mth.lerp(p, 0.92F, 0.38F);
                zoomBlur = Mth.lerp(p, 0.95F, 0.24F);
                if (t < 67.4F) {
                    impact = 1.0F;
                }
            } else if (t < 224.0F) {
                float p = (t - 86.0F) / 138.0F;
                strength = 0.62F + p * 0.35F;
                shatter = 0.42F + p * 0.48F + cutPulse * 0.22F;
                glitch = 0.34F + p * 0.32F + cutPulse * 0.52F;
                rays = 0.30F + 0.15F * Mth.sin(t * 0.22F);
                zoomBlur = 0.14F + p * 0.26F + cutPulse * 0.55F;
                if ((t >= 134.0F && t < 136.4F) || (t >= 180.0F && t < 182.2F)) {
                    impact = 0.90F;
                }
            } else {
                float p = Mth.clamp((t - 224.0F) / Math.max(1.0F, INSTANCE.duration - 224.0F), 0.0F, 1.0F);
                strength = 1.0F;
                shatter = 0.92F;
                glitch = 0.68F * (1.0F - p * 0.65F);
                rays = 0.62F * (1.0F - p);
                zoomBlur = 0.45F + p * 0.55F;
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

            float cutPulse = pulse(t, 54.0F, 6.0F) + pulse(t, 96.0F, 6.0F)
                    + pulse(t, 126.0F, 8.0F) + pulse(t, 170.0F, 6.0F) + pulse(t, 214.0F, 8.0F);

            // 每尊传说巨人砸地瞬间触发一记独立冲击波脉冲！
            float titanLandPulse = 0.0F;
            float shock = 0.0F;
            for (int drop : TITAN_DROP_TICKS) {
                float landAt = drop + 4.0F;
                titanLandPulse = Math.max(titanLandPulse, pulse(t, landAt, 4.5F));
                float sw = shockWave(t, landAt, 6.0F);
                if (sw > 0.0F) {
                    shock = sw;
                }
            }
            if (shock <= 0.0F) shock = shockWave(t, 126.0F, 20.0F);
            if (shock <= 0.0F) shock = shockWave(t, 170.0F, 14.0F);
            if (shock <= 0.0F) shock = shockWave(t, 214.0F, 20.0F);

            if (t < 54.0F) {
                float p = t / 54.0F;
                strength = 0.20F + p * 0.22F;
                shatter = 0.0F;
                glitch = 0.16F + p * 0.24F;
                rays = 0.08F;
                zoomBlur = 0.05F + p * 0.12F;
            } else if (t < 126.0F) {
                float p = (t - 54.0F) / 72.0F;
                strength = 0.36F + p * 0.28F + titanLandPulse * 0.34F;
                shatter = p * 0.14F + titanLandPulse * 0.16F;
                glitch = 0.22F + p * 0.26F + cutPulse * 0.45F + titanLandPulse * 0.32F;
                rays = 0.18F + p * 0.22F + titanLandPulse * 0.18F;
                zoomBlur = titanLandPulse * 0.48F + cutPulse * 0.42F
                        + (t > 116.0F ? (t - 116.0F) / 10.0F * 0.45F : 0.0F);
                if ((t >= 54.0F && t < 56.0F) || (t >= 96.0F && t < 98.4F)) {
                    impact = 0.88F;
                }
            } else if (t < 214.0F) {
                float p = (t - 126.0F) / 88.0F;
                strength = 0.64F + cutPulse * 0.28F;
                shatter = 0.18F + p * 0.26F;
                glitch = 0.34F + cutPulse * 0.55F;
                rays = t < 170.0F ? (0.85F - ((t - 126.0F) / 44.0F) * 0.25F) : 0.34F;
                zoomBlur = t < 142.0F ? (0.90F * (1.0F - (t - 126.0F) / 16.0F)) : (0.14F + cutPulse * 0.45F);
                if (t < 129.2F) {
                    impact = 1.0F;
                }
            } else if (t < 266.0F) {
                float p = (t - 214.0F) / 52.0F;
                strength = 0.72F + p * 0.22F;
                shatter = 0.44F + p * 0.38F;
                glitch = 0.44F + p * 0.26F + cutPulse * 0.50F;
                rays = 0.52F;
                zoomBlur = t < 230.0F ? (0.95F * (1.0F - (t - 214.0F) / 16.0F)) : (0.24F + p * 0.25F);
                if (t < 217.2F) {
                    impact = 1.0F;
                }
            } else {
                float p = Mth.clamp((t - 266.0F) / Math.max(1.0F, INSTANCE.duration - 266.0F), 0.0F, 1.0F);
                strength = 0.90F;
                shatter = 0.72F;
                glitch = 0.62F * (1.0F - p * 0.65F);
                rays = 0.52F * (1.0F - p);
                zoomBlur = 0.42F + p * 0.58F;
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

    public static boolean overrideSky(float[] rgbOut) {
        if (!isActive()) {
            return false;
        }
        float t = INSTANCE.tick;
        if (INSTANCE.kind == CommandBlockFinaleS2CPacket.KIND_VICTORY) {
            if (t < 126.0F) {
                rgbOut[0] = 0.09F;
                rgbOut[1] = 0.02F;
                rgbOut[2] = 0.14F;
            } else {
                float flash = Mth.clamp(1.0F - (t - 126.0F) / 28.0F, 0.0F, 1.0F);
                rgbOut[0] = Mth.lerp(flash, 0.20F, 0.56F);
                rgbOut[1] = Mth.lerp(flash, 0.015F, 0.04F);
                rgbOut[2] = Mth.lerp(flash, 0.05F, 0.10F);
            }
            return true;
        }
        float burst = (t >= 64.0F && t < 84.0F) ? 1.0F - (t - 64.0F) / 20.0F : 0.0F;
        rgbOut[0] = Mth.lerp(burst, 0.06F, 0.48F);
        rgbOut[1] = Mth.lerp(burst, 0.015F, 0.22F);
        rgbOut[2] = Mth.lerp(burst, 0.12F, 0.66F);
        return true;
    }

    public static void tintSkyVector(Vector3f sky) {
        if (!isActive() || sky == null) {
            return;
        }
        if (INSTANCE.kind == CommandBlockFinaleS2CPacket.KIND_VICTORY) {
            sky.lerp(new Vector3f(0.45F, 0.06F, 0.12F), 0.78F);
        } else {
            sky.lerp(new Vector3f(0.32F, 0.06F, 0.48F), 0.80F);
        }
    }

    // ==================== 场地表面扫描（同步构建 8x8 错乱偏移板块） ====================

    private void scanArenaBlocks(ClientLevel level) {
        if (scanDone) {
            return;
        }
        int cx = Mth.floor(ground.x);
        int cy = Mth.floor(ground.y);
        int cz = Mth.floor(ground.z);
        int r = scanRadius;
        int rSq = r * r;
        int budget = SCAN_BUDGET_PER_TICK;
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        BlockPos.MutableBlockPos above = new BlockPos.MutableBlockPos();
        while (budget > 0 && !scanDone) {
            int distSq = scanDx * scanDx + scanDz * scanDz;
            if (distSq <= rSq) {
                int wx = cx + scanDx;
                int wy = cy + scanDy;
                int wz = cz + scanDz;
                cursor.set(wx, wy, wz);
                if (level.isLoaded(cursor)) {
                    BlockState state = level.getBlockState(cursor);
                    if (!state.isAir() && state.getRenderShape() != RenderShape.INVISIBLE) {
                        above.set(wx, wy + 1, wz);
                        boolean exposed = !level.getBlockState(above).isSolidRender(level, above);
                        if (exposed) {
                            long packed = cursor.asLong();
                            if (seenBlocks.add(packed)) {
                                sampledBlocks.add(packed);
                                int gx = Math.floorDiv(wx, SLAB_CELL_SIZE);
                                int gz = Math.floorDiv(wz, SLAB_CELL_SIZE);
                                long cellKey = packCell(gx, gz);
                                GroundCell cell = cellMap.get(cellKey);
                                if (cell == null) {
                                    double cdx = (gx * SLAB_CELL_SIZE + SLAB_CELL_SIZE * 0.5D) - ground.x;
                                    double cdz = (gz * SLAB_CELL_SIZE + SLAB_CELL_SIZE * 0.5D) - ground.z;
                                    cell = new GroundCell(gx, gz, cdx * cdx + cdz * cdz);
                                    cellMap.put(cellKey, cell);
                                }
                                if (cell.blocks.size() < MAX_BLOCKS_PER_CELL) {
                                    int light = Math.max(LevelRenderer.getLightColor(level, cursor), 0x00A000A0);
                                    cell.blocks.add(new CellBlock(wx, wy, wz, state, light));
                                }
                            }
                        }
                    }
                }
            }
            budget--;
            scanDy += 1;
            if (scanDy > 22) {
                scanDy = -16;
                scanDz += 2;
                if (scanDz > r) {
                    scanDz = -r;
                    scanDx += 2;
                    if (scanDx > r) {
                        scanDone = true;
                        finalizeGroundCells();
                    }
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
            double speed = 0.45D + random.nextDouble() * 1.55D;
            CoreShard shard = new CoreShard();
            shard.x = shard.prevX = anchor.x + dirX * (random.nextDouble() * 4.2D);
            shard.y = shard.prevY = anchor.y + dirY * (random.nextDouble() * 4.2D);
            shard.z = shard.prevZ = anchor.z + dirZ * (random.nextDouble() * 4.2D);
            shard.vx = dirX * speed;
            shard.vy = dirY * speed + 0.12D;
            shard.vz = dirZ * speed;
            shard.rotX = shard.prevRotX = random.nextFloat() * 360.0F;
            shard.rotY = shard.prevRotY = random.nextFloat() * 360.0F;
            shard.rotZ = shard.prevRotZ = random.nextFloat() * 360.0F;
            shard.rotVelX = (random.nextFloat() - 0.5F) * 26.0F;
            shard.rotVelY = (random.nextFloat() - 0.5F) * 26.0F;
            shard.rotVelZ = (random.nextFloat() - 0.5F) * 26.0F;
            shard.scale = 0.70F + random.nextFloat() * 1.85F;
            shard.missingTexture = (i % 6 == 0);
            shard.state = coreStates[i % coreStates.length];
            shard.maxAge = 90 + random.nextInt(70);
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
        for (int i = offset; i < n && spawned < 24 && worldShards.size() < MAX_WORLD_SHARDS; i += step) {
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
            shard.light = Math.max(LevelRenderer.getLightColor(level, pos), 0x00A000A0);
            shard.x = shard.prevX = pos.getX();
            shard.y = shard.prevY = pos.getY();
            shard.z = shard.prevZ = pos.getZ();
            double dist = Math.sqrt(dSq) + 0.01D;
            if (flyUpward) {
                shard.vx = (dx / dist) * (0.26D + random.nextDouble() * 0.38D) + (random.nextDouble() - 0.5D) * 0.22D;
                shard.vy = 0.26D + random.nextDouble() * 0.62D;
                shard.vz = (dz / dist) * (0.26D + random.nextDouble() * 0.38D) + (random.nextDouble() - 0.5D) * 0.22D;
                shard.gravity = -0.011F;
                shard.scale = 0.90F + random.nextFloat() * 0.95F;
                shard.maxAge = 40 + random.nextInt(24);
            } else {
                shard.vx = (random.nextDouble() - 0.5D) * 0.16D;
                shard.vy = -0.18D - random.nextDouble() * 0.34D;
                shard.vz = (random.nextDouble() - 0.5D) * 0.16D;
                shard.gravity = 0.085F;
                shard.scale = 1.15F + random.nextFloat() * 1.35F;
                shard.maxAge = 38 + random.nextInt(18);
            }
            shard.rotVelX = (random.nextFloat() - 0.5F) * 16.0F;
            shard.rotVelZ = (random.nextFloat() - 0.5F) * 16.0F;
            shard.missingTexture = random.nextFloat() < 0.12F;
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
        for (int i = offset; i < n && spawned < 24 && worldShards.size() < MAX_WORLD_SHARDS; i += step) {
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
            shard.light = Math.max(LevelRenderer.getLightColor(level, pos), 0x00A000A0);
            shard.x = shard.prevX = pos.getX();
            shard.y = shard.prevY = pos.getY();
            shard.z = shard.prevZ = pos.getZ();
            shard.vx = (random.nextDouble() - 0.5D) * 0.14D;
            shard.vy = -0.24D - random.nextDouble() * 0.42D;
            shard.vz = (random.nextDouble() - 0.5D) * 0.14D;
            shard.gravity = 0.092F;
            shard.rotVelX = (random.nextFloat() - 0.5F) * 11.0F;
            shard.rotVelZ = (random.nextFloat() - 0.5F) * 11.0F;
            shard.scale = 1.15F + random.nextFloat() * 1.40F;
            shard.missingTexture = random.nextFloat() < 0.16F;
            shard.maxAge = 36 + random.nextInt(20);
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
        double r = (0.35D + random.nextDouble() * 0.65D) * radius;
        cube.x = cube.prevX = center.x + Math.cos(ang) * r;
        cube.y = cube.prevY = center.y + (random.nextDouble() - 0.35D) * 22.0D;
        cube.z = cube.prevZ = center.z + Math.sin(ang) * r;
        cube.vx = (random.nextDouble() - 0.5D) * speed;
        cube.vy = (random.nextDouble() - 0.35D) * speed;
        cube.vz = (random.nextDouble() - 0.5D) * speed;
        cube.size = 0.65F + random.nextFloat() * 1.65F;
        cube.maxAge = 18 + random.nextInt(26);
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

    /** 地面 8x8 划分区块板块：保存真实暴露地表方块，并独立执行上下随机错乱偏移与最终塌陷。 */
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
