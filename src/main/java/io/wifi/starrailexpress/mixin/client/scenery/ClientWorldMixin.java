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

import io.wifi.starrailexpress.SREClientConfig;
import io.wifi.starrailexpress.api.AreasSettings;
import io.wifi.starrailexpress.cca.SREGameTimeComponent;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.render.weather.WeatherBlend;
import io.wifi.starrailexpress.index.SREBlocks;
import io.wifi.starrailexpress.jiangnan.JiangnanBlocks;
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
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.storage.WritableLevelData;
import net.minecraft.world.phys.Vec3;

import org.agmas.noellesroles.init.ModBlocks;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.HashSet;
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

    // ==================== 天气粒子（雪 / 沙尘） ====================
    /** 生成预算的余数：速率可以不是整数颗/tick，也不会被节流攒成脉冲。 */
    @Unique
    private static float sre$snowBudget;
    @Unique
    private static float sre$sandBudget;
    /** 复用的取样坐标，避免每颗粒子 new 一个 BlockPos。 */
    @Unique
    private static final BlockPos.MutableBlockPos sre$weatherSample = new BlockPos.MutableBlockPos();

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
        // 航线方块默认不渲染，只有手持它时才画出屏障粒子
        MARKER_PARTICLE_ITEMS.add(JiangnanBlocks.BOAT_ROUTE.asItem());
    }

    /** 室内/室外过渡系数每 tick 推进一次，粒子率与飘带层都读同一个值。 */
    @Inject(method = "tick", at = @At("TAIL"))
    public void sre$updateWeatherBlend(BooleanSupplier shouldKeepTicking, CallbackInfo ci) {
        if (!sre$weatherActive(true) && !sre$weatherActive(false)) {
            WeatherBlend.reset();
            return;
        }
        LocalPlayer player = minecraft.player;
        boolean outside = player != null && minecraft.level != null
                && minecraft.level.canSeeSky(player.blockPosition());
        WeatherBlend.tick(outside, SREClientConfig.instance().weatherBlendTicks);
    }

    @Inject(method = "tick", at = @At("TAIL"))
    public void tmm$addSnowflakes(BooleanSupplier shouldKeepTicking, CallbackInfo ci) {
        if (!sre$weatherActive(true)) {
            sre$snowBudget = 0.0F;
            return;
        }
        LocalPlayer player = minecraft.player;
        if (player == null || minecraft.level == null) {
            sre$snowBudget = 0.0F;
            return;
        }

        SREClientConfig config = SREClientConfig.instance();
        // 内外景分档：室内低速率、室外高速率；切换时由 WeatherBlend 平滑过渡，不会突跳
        float rate = Mth.lerp(WeatherBlend.outdoor(),
                (float) config.snowParticlesPerTickIndoor, (float) config.snowParticlesPerTick);
        if (config.isUltraPerfMode()) {
            rate = Math.min(rate, (float) config.snowParticlesPerTickIndoor);
        }

        // 预算累加器：允许速率是小数，也不会因为整 tick 取整而攒出脉冲
        sre$snowBudget += Math.max(0.0F, rate);
        int count = (int) sre$snowBudget;
        sre$snowBudget -= count;
        if (count <= 0) {
            return;
        }

        sre$spawnWeatherParticles(TMMParticles.SNOWFLAKE, player, count, 20.0D, 1.0D, 10.0F);
    }

    @Inject(method = "tick", at = @At("TAIL"))
    public void tmm$addSandstorm(BooleanSupplier shouldKeepTicking, CallbackInfo ci) {
        if (!sre$weatherActive(false)) {
            sre$sandBudget = 0.0F;
            return;
        }
        LocalPlayer player = minecraft.player;
        if (player == null || minecraft.level == null) {
            sre$sandBudget = 0.0F;
            return;
        }

        SREClientConfig config = SREClientConfig.instance();
        float rate = Mth.lerp(WeatherBlend.outdoor(),
                (float) config.sandParticlesPerTickIndoor, (float) config.sandParticlesPerTick);
        if (config.isUltraPerfMode()) {
            rate = Math.min(rate, (float) config.sandParticlesPerTickIndoor);
        }

        sre$sandBudget += Math.max(0.0F, rate);
        int count = (int) sre$sandBudget;
        sre$sandBudget -= count;
        if (count <= 0) {
            return;
        }

        sre$spawnWeatherParticles(TMMParticles.SAND, player, count, 25.0D, 10.0D, 12.0F);
    }

    /**
     * 在玩家前方一段箱体内撒粒子。
     *
     * @param lead      出生箱前缘相对玩家的距离
     * @param spread    X 方向的宽度（雪只有 1 格，沙尘扩散到 10 格）
     * @param halfRange Y/Z 方向的半高
     */
    @Unique
    private void sre$spawnWeatherParticles(ParticleOptions particle, LocalPlayer player, int count,
            double lead, double spread, float halfRange) {
        RandomSource random = player.getRandom();
        Vec3 movement = player.getKnownMovement();
        double playerX = player.getX();
        double playerY = player.getY();
        double playerZ = player.getZ();
        double velocityX = 2.0D + movement.x();
        // 室外基本处处见天，不必逐颗取样；室内才逐颗判定，避免雪/沙尘穿进车厢
        boolean checkSky = WeatherBlend.outdoor() < 0.99F;

        for (int i = 0; i < count; i++) {
            double posX = playerX - lead + random.nextFloat() * spread + movement.x();
            double posY = playerY + (random.nextFloat() * 2.0D - 1.0D) * halfRange + movement.y();
            double posZ = playerZ + (random.nextFloat() * 2.0D - 1.0D) * halfRange + movement.z();

            if (checkSky) {
                sre$weatherSample.set(Mth.floor(posX), Mth.floor(posY), Mth.floor(posZ));
                if (!minecraft.level.canSeeSky(sre$weatherSample)) {
                    continue;
                }
            }

            this.addParticle(particle, posX, posY, posZ, velocityX, movement.y(), movement.z());
        }
    }

    /** 雪 / 沙尘的启用条件：列车在跑、对应天气开启、地图配置也允许。 */
    @Unique
    private static boolean sre$weatherActive(boolean snow) {
        if (SREClient.getTrainComponent() == null || !SREClient.isTrainMoving()
                || SREClient.areaComponent == null) {
            return false;
        }
        AreasSettings settings = SREClient.areaComponent.areasSettings;
        if (settings == null) {
            return false;
        }
        // 客户端总开关：关闭后不再生成雪花/沙尘暴粒子（同时也会清空两者的生成预算）
        if (!SREClientConfig.instance().enableMapWeather) {
            return false;
        }
        return snow
                ? SREClient.getTrainComponent().isSnowing() && settings.snowEnabled
                : SREClient.getTrainComponent().isSandEnabled() && settings.sandEnabled;
    }
}
