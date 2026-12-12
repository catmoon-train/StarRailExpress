/*
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package io.wifi.starrailexpress.mixin.client.scenery;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.AreasSettings;
import io.wifi.starrailexpress.cca.SREGameTimeComponent;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.index.SREBlocks;
import io.wifi.starrailexpress.index.SREDisplayBlocks;
import io.wifi.starrailexpress.index.TMMBlocks;
import io.wifi.starrailexpress.index.TMMParticles;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.storage.WritableLevelData;
import net.minecraft.world.phys.Vec3;

import org.agmas.noellesroles.init.ModBlocks;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

@Mixin(ClientLevel.class)
public abstract class ClientWorldMixin extends Level {
    @Inject(method = "tickTime", at = @At("HEAD"), require = 0, cancellable = true)
    private void tickTime(CallbackInfo ci) {
        SREGameTimeComponent cca = SREGameTimeComponent.KEY.getNullable((Object) this);
        if (cca != null) {
            if (cca.isLevelGameTimeFrozen()) {
                ci.cancel();
            }
        }
    }

    protected ClientWorldMixin(WritableLevelData properties, ResourceKey<Level> registryRef,
            RegistryAccess registryManager, Holder<DimensionType> dimensionEntry, Supplier<ProfilerFiller> profiler,
            boolean isClient, boolean debugWorld, long biomeAccess, int maxChainedNeighborUpdates) {
        super(properties, registryRef, registryManager, dimensionEntry, profiler, isClient, debugWorld, biomeAccess,
                maxChainedNeighborUpdates);
    }

    @Shadow
    public abstract void addParticle(ParticleOptions parameters, double x, double y, double z, double velocityX,
            double velocityY, double velocityZ);

    @Shadow
    @Final
    private Minecraft minecraft;

    @Final
    @Shadow
    @Mutable
    private static Set<Item> MARKER_PARTICLE_ITEMS;

    // 雪花效果性能优化：节流计数器
    private static int sre_snowFrameCount = 0;
    private static final int SRE_SNOW_UPDATE_INTERVAL = 3; // 每3tick更新一次（约50ms）
    private static final int SRE_SNOW_PARTICLES_PER_TICK = 150; // 减少粒子数量

    // 沙尘暴效果性能优化：节流计数器
    private static int sre_sandFrameCount = 0;
    private static final int SRE_SAND_UPDATE_INTERVAL = 3; // 每3tick更新一次
    private static final int SRE_SAND_PARTICLES_PER_TICK = 500; // 粒子数量（比雪花更密集）

    @Unique
    private static int sre_customParticleFrameCount = 0;
    @Unique
    private static String sre_cachedParticleSpec = null;
    @Unique
    private static ParticleOptions sre_cachedParticleOptions = null;

    @SuppressWarnings("rawtypes")
    @Inject(method = "<init>", at = @At("TAIL"))
    public void tmm$addCustomBlockMarkers(ClientPacketListener networkHandler, ClientLevel.ClientLevelData properties,
            ResourceKey registryRef, Holder dimensionTypeEntry, int loadDistance, int simulationDistance,
            Supplier profiler, LevelRenderer worldRenderer, boolean debugWorld, long seed, CallbackInfo ci) {
        MARKER_PARTICLE_ITEMS = new HashSet<>(MARKER_PARTICLE_ITEMS);
        MARKER_PARTICLE_ITEMS.add(TMMBlocks.BARRIER_PANEL.asItem());
        MARKER_PARTICLE_ITEMS.add(SREDisplayBlocks.BLOCK_DISPLAY_BLOCK.asItem());
        MARKER_PARTICLE_ITEMS.add(SREDisplayBlocks.ENTITY_DISPLAY_BLOCK.asItem());
        MARKER_PARTICLE_ITEMS.add(SREDisplayBlocks.ITEM_DISPLAY_BLOCK.asItem());
        MARKER_PARTICLE_ITEMS.add(SREDisplayBlocks.TEXT_DISPLAY_BLOCK.asItem());
        MARKER_PARTICLE_ITEMS.add(SREBlocks.TRAIN_LIGHT.asItem());
        MARKER_PARTICLE_ITEMS.add(SREBlocks.REMOTE_REDSTONE.asItem());
        MARKER_PARTICLE_ITEMS.add(ModBlocks.KILL_BLOCK.asItem());
        MARKER_PARTICLE_ITEMS.add(ModBlocks.KILL_BLOCK_PANEL.asItem());
        MARKER_PARTICLE_ITEMS.add(TMMBlocks.LIGHT_BARRIER.asItem());
        // 手持实体交互方块/镶板时显示屏障粒子
        MARKER_PARTICLE_ITEMS.add(TMMBlocks.ENTITY_INTERACTION_BLOCK.asItem());
        MARKER_PARTICLE_ITEMS.add(TMMBlocks.ENTITY_INTERACTION_PANEL.asItem());
        // 手持小游戏任务点方块/镶板时显示屏障粒子
        MARKER_PARTICLE_ITEMS.add(TMMBlocks.MINIGAME_QUEST_BLOCK.asItem());
        MARKER_PARTICLE_ITEMS.add(TMMBlocks.MINIGAME_QUEST_PANEL.asItem());
        // 太空空气默认不渲染，只有手持它时才画出屏障粒子
        MARKER_PARTICLE_ITEMS.add(SREBlocks.SPACE_AIR.asItem());
        MARKER_PARTICLE_ITEMS.add(SREBlocks.NPC_SPAWN_BLOCK.asItem());
    }

    @Inject(method = "tick", at = @At("TAIL"))
    public void tmm$addSnowflakes(BooleanSupplier shouldKeepTicking, CallbackInfo ci) {
        if (SREClient.areaComponent != null && sre_resolveCustomParticle(SREClient.areaComponent.areasSettings) != null) {
            return;
        }
        // 第1级过滤：快速检查所有条件（零开销）
        // 雪花效果依赖列车移动、下雪启用和地图配置
        if (SREClient.getTrainComponent() == null || !SREClient.isTrainMoving() ||
                !SREClient.getTrainComponent().isSnowing() ||
                SREClient.areaComponent == null ||
                !SREClient.areaComponent.areasSettings.snowEnabled) {
            return;
        }

        // 第2级过滤：节流机制，每3tick更新一次（降低CPU负载66%）
        sre_snowFrameCount++;
        if (sre_snowFrameCount % SRE_SNOW_UPDATE_INTERVAL != 0) {
            return;
        }

        LocalPlayer player = minecraft.player;
        if (player == null)
            return;

        RandomSource random = player.getRandom();
        Vec3 playerVel = player.getKnownMovement();

        // 预计算玩家位置（避免重复调用）
        double playerX = player.getX();
        double playerY = player.getY();
        double playerZ = player.getZ();

        // 性能优化：减少粒子数量从200降到50
        for (int i = 0; i < SRE_SNOW_PARTICLES_PER_TICK; i++) {
            // 使用局部变量减少对象创建
            float randX = random.nextFloat();
            float randY = random.nextFloat();
            float randZ = random.nextFloat();

            // 计算粒子位置（内联计算，避免创建中间Vec3对象）
            double posX = playerX - 20f + randX + playerVel.x();
            double posY = playerY + (randY * 2 - 1) * 10f + playerVel.y();
            double posZ = playerZ + (randZ * 2 - 1) * 10f + playerVel.z();

            // 性能优化：只在部分粒子上检查天空可见性（降低75%的canSeeSky调用）
            boolean shouldCheckSky = (i % 4 == 0);

            if (!shouldCheckSky || this.minecraft.level.canSeeSky(BlockPos.containing(posX, posY, posZ))) {
                // 添加雪花粒子
                this.addParticle(
                        TMMParticles.SNOWFLAKE,
                        posX, posY, posZ,
                        2 + playerVel.x(),
                        playerVel.y(),
                        playerVel.z());
            }
        }
    }

    @Inject(method = "tick", at = @At("TAIL"))
    public void tmm$addSandstorm(BooleanSupplier shouldKeepTicking, CallbackInfo ci) {
        if (SREClient.areaComponent != null && sre_resolveCustomParticle(SREClient.areaComponent.areasSettings) != null) {
            return;
        }
        // 第1级过滤：快速检查所有条件
        if (SREClient.getTrainComponent() == null || (!SREClient.isTrainMoving()
                ||
                !SREClient.getTrainComponent().isSandEnabled() ||
                SREClient.areaComponent == null ||
                !SREClient.areaComponent.areasSettings.sandEnabled)) {
            return;
        }

        // 第2级过滤：节流机制，每3tick更新一次
        sre_sandFrameCount++;
        if (sre_sandFrameCount % SRE_SAND_UPDATE_INTERVAL != 0) {
            return;
        }

        LocalPlayer player = minecraft.player;
        if (player == null)
            return;

        RandomSource random = player.getRandom();
        Vec3 playerVel = player.getKnownMovement();

        double playerX = player.getX();
        double playerY = player.getY();
        double playerZ = player.getZ();

        for (int i = 0; i < SRE_SAND_PARTICLES_PER_TICK; i++) {
            float randX = random.nextFloat();
            float randY = random.nextFloat();
            float randZ = random.nextFloat();

            // 沙尘暴粒子：在玩家周围更大的范围生成
            double posX = playerX - 25f + randX * 10f + playerVel.x();
            double posY = playerY + (randY * 2 - 1) * 12f + playerVel.y();
            double posZ = playerZ + (randZ * 2 - 1) * 12f + playerVel.z();

            // 性能优化：只在部分粒子上检查天空可见性（降低75%的canSeeSky调用）
            boolean shouldCheckSky = (i % 4 == 0);

            if (!shouldCheckSky || this.minecraft.level.canSeeSky(BlockPos.containing(posX, posY, posZ))) {
                this.addParticle(
                        TMMParticles.SAND,
                        posX, posY, posZ,
                        2 + playerVel.x(),
                        playerVel.y(),
                        playerVel.z());
            }
        }
    }

    @Inject(method = "tick", at = @At("TAIL"))
    public void sre$addCustomMapParticles(BooleanSupplier shouldKeepTicking, CallbackInfo ci) {
        if (SRE.isLobby || SREClient.areaComponent == null) {
            return;
        }
        AreasSettings settings = SREClient.areaComponent.areasSettings;
        ParticleOptions particle = sre_resolveCustomParticle(settings);
        if (particle == null) {
            return;
        }
        sre_customParticleFrameCount++;
        if (sre_customParticleFrameCount % 3 != 0) {
            return;
        }
        LocalPlayer player = this.minecraft.player;
        if (player == null) {
            return;
        }
        int count = Mth.clamp(settings.mapParticleCount, 1, 600);
        float range = Mth.clamp(settings.mapParticleRange, 2.0f, 64.0f);
        float halfY = Math.max(2.0f, range * 0.5f);
        double vx = Float.isFinite(settings.mapParticleSpeedX) ? settings.mapParticleSpeedX : 0.0;
        double vy = Float.isFinite(settings.mapParticleSpeedY) ? settings.mapParticleSpeedY : 0.0;
        double vz = Float.isFinite(settings.mapParticleSpeedZ) ? settings.mapParticleSpeedZ : 0.0;
        boolean requireSky = settings.mapParticleRequireSky;
        RandomSource random = player.getRandom();
        double px = player.getX();
        double py = player.getY();
        double pz = player.getZ();
        for (int i = 0; i < count; i++) {
            double x = px + (random.nextFloat() * 2.0f - 1.0f) * range;
            double y = py + (random.nextFloat() * 2.0f - 1.0f) * halfY;
            double z = pz + (random.nextFloat() * 2.0f - 1.0f) * range;
            if (!requireSky || this.canSeeSky(BlockPos.containing(x, y, z))) {
                this.addParticle(particle, x, y, z, vx, vy, vz);
            }
        }
    }

    @Unique
    @Nullable
    private static ParticleOptions sre_resolveCustomParticle(@Nullable AreasSettings settings) {
        if (settings == null || settings.mapParticleId == null) {
            return null;
        }
        String spec = settings.mapParticleId.trim();
        if (spec.isEmpty()) {
            sre_cachedParticleSpec = "";
            sre_cachedParticleOptions = null;
            return null;
        }
        if (spec.equals(sre_cachedParticleSpec)) {
            return sre_cachedParticleOptions;
        }
        ParticleOptions parsed = sre_parseParticleSpec(spec);
        sre_cachedParticleSpec = spec;
        sre_cachedParticleOptions = parsed;
        return parsed;
    }

    @Unique
    @Nullable
    private static ParticleOptions sre_parseParticleSpec(String spec) {
        try {
            String[] parts = spec.split("\\s+");
            if (parts.length == 0) {
                return null;
            }
            String head = parts[0].toLowerCase(Locale.ROOT);
            if ("dust".equals(head) || "minecraft:dust".equals(head)) {
                return sre_parseDustParticle(parts);
            }
            if (parts.length != 1) {
                return null;
            }
            ResourceLocation id = ResourceLocation.tryParse(parts[0]);
            if (id == null) {
                return null;
            }
            ParticleType<?> type = BuiltInRegistries.PARTICLE_TYPE.getOptional(id).orElse(null);
            return type instanceof ParticleOptions options ? options : null;
        } catch (Exception ignored) {
            return null;
        }
    }

    @Unique
    @Nullable
    private static ParticleOptions sre_parseDustParticle(String[] parts) {
        if (parts.length == 2 || parts.length == 3) {
            Vector3f rgb = sre_parseHexColor(parts[1]);
            if (rgb == null) {
                return null;
            }
            float scale = 1.0f;
            if (parts.length == 3) {
                scale = Mth.clamp(Float.parseFloat(parts[2]), 0.1f, 4.0f);
            }
            return new DustParticleOptions(rgb, scale);
        }
        if (parts.length == 4 || parts.length == 5) {
            float r = Float.parseFloat(parts[1]);
            float g = Float.parseFloat(parts[2]);
            float b = Float.parseFloat(parts[3]);
            if (r > 1.0f || g > 1.0f || b > 1.0f) {
                r /= 255.0f;
                g /= 255.0f;
                b /= 255.0f;
            }
            float scale = parts.length == 5 ? Mth.clamp(Float.parseFloat(parts[4]), 0.1f, 4.0f) : 1.0f;
            return new DustParticleOptions(
                    new Vector3f(Mth.clamp(r, 0.0f, 1.0f), Mth.clamp(g, 0.0f, 1.0f), Mth.clamp(b, 0.0f, 1.0f)),
                    scale);
        }
        return null;
    }

    @Unique
    @Nullable
    private static Vector3f sre_parseHexColor(String raw) {
        String s = raw.trim();
        if (s.startsWith("#")) {
            s = s.substring(1);
        } else if (s.startsWith("0x") || s.startsWith("0X")) {
            s = s.substring(2);
        }
        if (s.length() != 6) {
            return null;
        }
        for (int i = 0; i < 6; i++) {
            if (Character.digit(s.charAt(i), 16) < 0) {
                return null;
            }
        }
        int rgb = Integer.parseUnsignedInt(s, 16);
        return new Vector3f(
                ((rgb >> 16) & 0xFF) / 255.0f,
                ((rgb >> 8) & 0xFF) / 255.0f,
                (rgb & 0xFF) / 255.0f);
    }
}
