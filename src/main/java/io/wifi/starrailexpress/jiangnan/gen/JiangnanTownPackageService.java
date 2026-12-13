package io.wifi.starrailexpress.jiangnan.gen;
import io.wifi.utils.SreI18n;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.mapsystem.MapAsyncExecutor;
import io.wifi.starrailexpress.mapsystem.MapPackageCodec;
import io.wifi.starrailexpress.mapsystem.MapPackageLoader;
import io.wifi.starrailexpress.mapsystem.MapPackageRepository;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import org.jetbrains.annotations.Nullable;

import java.util.concurrent.CompletableFuture;

/** 江南小镇 .sremap 异步生成、验证、自动入库与命令分发服务。 */
public final class JiangnanTownPackageService {
    public static final String MAP_ID = "jiangnan_town";
    public static final long DEFAULT_SEED = 20261212L;

    private JiangnanTownPackageService() {
    }

    public static void registerEvents() {
        ServerLifecycleEvents.SERVER_STARTED.register(JiangnanTownPackageService::ensureDefaultPackageExists);
    }

    private static void ensureDefaultPackageExists(MinecraftServer server) {
        if (MapPackageRepository.hasPackage(server, MAP_ID)) {
            return;
        }
        generateAndSaveAsync(server, DEFAULT_SEED, false).thenAccept(res -> {
            if (res.success()) {
                SRE.LOGGER.info("[Jiangnan] 自动生成默认江南小镇地图包完成: {}", res.message());
            } else {
                SRE.LOGGER.warn("[Jiangnan] 默认江南小镇地图包生成失败: {}", res.message());
            }
        });
    }

    public static CompletableFuture<MapPackageRepository.OperationResult> generateAndSaveAsync(
            MinecraftServer server, long seed, boolean overwrite) {
        var registryAccess = server.registryAccess();
        return MapAsyncExecutor.supplyAsync(() -> {
            JiangnanTownPlanner.TownPlan plan = JiangnanTownPlanner.generate(seed);
            JiangnanTownValidator.ValidationReport report = JiangnanTownValidator.validate(plan);
            if (!report.valid()) {
                return MapPackageRepository.OperationResult.fail(MAP_ID,
                        SreI18n.tr("sre.auto.af8bbef1c2e7") + String.join("; ", report.errors()));
            }
            MapPackageCodec.MapPackage pkg = JiangnanArchitectureBuilder.compile(plan, registryAccess);
            return MapPackageRepository.savePackageAsync(server, pkg.manifest(), pkg.blocks(), overwrite, true, true).join();
        });
    }

    public static int executeGenerateCommand(CommandSourceStack source, long seed, @Nullable BlockPos origin) {
        ServerLevel level = source.getLevel();
        source.sendSuccess(() -> Component.literal(SreI18n.tr("sre.auto.967020d3c9f0") + seed + ") ...").withStyle(ChatFormatting.AQUA), false);
        generateAndSaveAsync(source.getServer(), seed, true).whenComplete((res, err) -> source.getServer().execute(() -> {
            if (err != null || !res.success()) {
                source.sendFailure(Component.literal(err != null ? err.getMessage() : res.message()));
                return;
            }
            source.sendSuccess(() -> Component.literal(SreI18n.tr("sre.auto.cc308280ef86") + res.message()).withStyle(ChatFormatting.GREEN), true);
            if (origin != null) {
                MapPackageLoader.loadMapAsync(level, MAP_ID, origin, true, true).whenComplete((loadRes, loadErr) ->
                        source.getServer().execute(() -> {
                            if (loadErr != null || !loadRes.success()) {
                                source.sendFailure(Component.literal(loadErr != null ? loadErr.getMessage() : loadRes.message()));
                            } else {
                                source.sendSuccess(() -> Component.literal(loadRes.message()).withStyle(ChatFormatting.GOLD), true);
                            }
                        }));
            }
        }));
        return 1;
    }
}
