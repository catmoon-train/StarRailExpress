package io.wifi.starrailexpress.station.gen;
import io.wifi.utils.SreI18n;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.replay.board.ReplayBoardSavedData;
import io.wifi.starrailexpress.api.replay.board.ReplayBoardService;
import io.wifi.starrailexpress.station.gen.StationLayout.BlockPlacement;
import io.wifi.starrailexpress.station.gen.StationLayout.Blueprint;
import io.wifi.starrailexpress.station.gen.StationLayout.EntitySetup;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import java.util.List;

/**
 * 终末星空列车空间站服务端分片生成器（避免单 tick 写入过多方块造成卡顿）。
 */
public final class StationGenerator {

    private static final int BLOCKS_PER_TICK = 6000;
    private static final int CLEAR_PER_TICK = 12000;
    private static final int SET_FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    private enum Phase {
        CLEAR, PLACE_BLOCKS, CONFIGURE_ENTITIES, DONE
    }

    private static final class Job {
        final CommandSourceStack source;
        final ServerLevel level;
        final BlockPos origin;
        final Blueprint blueprint;
        final boolean clearMode;
        Phase phase;
        int clearX = StationLayout.MIN_X;
        int clearY = StationLayout.MIN_Y;
        int clearZ = StationLayout.MIN_Z;
        int blockIndex = 0;
        int entityIndex = 0;
        int lastPercent = -1;

        Job(CommandSourceStack source, ServerLevel level, BlockPos origin, Blueprint blueprint,
            boolean skipPlace, boolean clearFirst) {
            this.source = source;
            this.level = level;
            this.origin = origin;
            this.blueprint = blueprint;
            this.clearMode = skipPlace;
            this.phase = (clearFirst || skipPlace) ? Phase.CLEAR : Phase.PLACE_BLOCKS;
        }
    }

    private static Job activeJob;
    private static ServerLevel lastLevel;
    private static BlockPos lastOrigin;

    private StationGenerator() {
    }

    public static synchronized String startGenerate(CommandSourceStack source, ServerLevel level,
                                                    BlockPos origin, boolean clearFirst) {
        if (activeJob != null) {
            return SreI18n.tr("sre.auto.7171d3060ed9");
        }
        Blueprint blueprint = StationLayout.build();
        activeJob = new Job(source, level, origin.immutable(), blueprint, false, clearFirst);
        lastLevel = level;
        lastOrigin = origin.immutable();
        return null;
    }

    public static synchronized String startClear(CommandSourceStack source, ServerLevel level, BlockPos origin) {
        if (activeJob != null) {
            return SreI18n.tr("sre.auto.5ba7acf20483");
        }
        Blueprint empty = new Blueprint(List.of(), List.of());
        activeJob = new Job(source, level, origin.immutable(), empty, true, true);
        return null;
    }

    public static synchronized boolean cancel() {
        if (activeJob == null) {
            return false;
        }
        activeJob = null;
        return true;
    }

    public static synchronized void reset() {
        activeJob = null;
    }

    public static String statusText() {
        Job job = activeJob;
        if (job == null) {
            if (lastOrigin == null) {
                return SreI18n.tr("sre.auto.1a3d412d2148");
            }
            return SreI18n.tr("sre.auto.73e70d5d3f7b") + lastOrigin.getX() + ", "
                    + lastOrigin.getY() + ", " + lastOrigin.getZ() + ")";
        }
        return SreI18n.tr("sre.auto.cdbfb479446f") + job.phase + SreI18n.tr("sre.auto.b899bf4facf0") + job.blockIndex + "/" + job.blueprint.blocks().size();
    }

    public static ServerLevel getLastLevel() {
        return lastLevel;
    }

    public static BlockPos getLastOrigin() {
        return lastOrigin;
    }

    public static void tick(MinecraftServer server) {
        Job job = activeJob;
        if (job == null) {
            return;
        }
        try {
            switch (job.phase) {
                case CLEAR -> tickClear(job);
                case PLACE_BLOCKS -> tickPlace(job);
                case CONFIGURE_ENTITIES -> tickConfigure(job);
                case DONE -> activeJob = null;
            }
        } catch (Throwable t) {
            SRE.LOGGER.error("StationGenerator tick failed", t);
            job.source.sendFailure(Component.translatable("sre.auto.5e56a1f0c1d2").append(String.valueOf(t.getMessage())));
            activeJob = null;
        }
    }

    private static void tickClear(Job job) {
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        BlockState air = Blocks.AIR.defaultBlockState();
        int count = 0;

        while (job.clearX <= StationLayout.MAX_X) {
            while (job.clearZ <= StationLayout.MAX_Z) {
                while (job.clearY <= StationLayout.MAX_Y) {
                    cursor.set(job.origin.getX() + job.clearX,
                            job.origin.getY() + job.clearY,
                            job.origin.getZ() + job.clearZ);
                    if (!job.level.getBlockState(cursor).isAir()) {
                        job.level.setBlock(cursor, air, SET_FLAGS);
                    }
                    job.clearY++;
                    count++;
                    if (count >= CLEAR_PER_TICK) {
                        return;
                    }
                }
                job.clearY = StationLayout.MIN_Y;
                job.clearZ++;
            }
            job.clearZ = StationLayout.MIN_Z;
            job.clearX++;
        }

        if (job.clearMode) {
            cleanupStationReplayEntities(job);
            job.source.sendSuccess(() -> Component.translatable("sre.auto.709cbd61d095"), false);
            job.phase = Phase.DONE;
            activeJob = null;
        } else {
            cleanupStationReplayEntities(job);
            job.phase = Phase.PLACE_BLOCKS;
            job.source.sendSuccess(() -> Component.translatable("sre.auto.684e9e38acb1"), false);
        }
    }

    private static void cleanupStationReplayEntities(Job job) {
        ReplayBoardService.clearScreen(job.level, "station_cinema");
        AABB bounds = new AABB(
                job.origin.getX() + StationLayout.MIN_X,
                job.origin.getY() + StationLayout.MIN_Y,
                job.origin.getZ() + StationLayout.MIN_Z,
                job.origin.getX() + StationLayout.MAX_X + 1.0,
                job.origin.getY() + StationLayout.MAX_Y + 1.0,
                job.origin.getZ() + StationLayout.MAX_Z + 1.0);
        for (net.minecraft.world.entity.Display.TextDisplay td :
                job.level.getEntitiesOfClass(net.minecraft.world.entity.Display.TextDisplay.class, bounds)) {
            if (ReplayBoardService.isReplayDisplayEntity(td)) {
                td.discard();
            }
        }
    }

    private static void tickPlace(Job job) {
        List<BlockPlacement> blocks = job.blueprint.blocks();
        int total = blocks.size();
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        int budget = BLOCKS_PER_TICK;

        while (job.blockIndex < total && budget > 0) {
            BlockPlacement bp = blocks.get(job.blockIndex++);
            cursor.set(job.origin.getX() + bp.rx(), job.origin.getY() + bp.ry(), job.origin.getZ() + bp.rz());
            if (bp.state().isAir() && job.level.getBlockState(cursor).isAir()) {
                continue;
            }
            job.level.setBlock(cursor, bp.state(), SET_FLAGS);
            budget--;
        }

        int percent = total == 0 ? 100 : (job.blockIndex * 100) / total;
        if (percent >= job.lastPercent + 25 && percent < 100) {
            job.lastPercent = percent;
            job.source.sendSuccess(() -> Component.translatable("sre.auto.72683f346978").append(String.valueOf(percent)).append("% (").append(String.valueOf(job.blockIndex)).append("/").append(String.valueOf(total)).append(")"), false);
        }

        if (job.blockIndex >= total) {
            job.phase = Phase.CONFIGURE_ENTITIES;
        }
    }

    private static void tickConfigure(Job job) {
        List<EntitySetup> entities = job.blueprint.entities();
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        while (job.entityIndex < entities.size()) {
            EntitySetup setup = entities.get(job.entityIndex++);
            cursor.set(job.origin.getX() + setup.rx(), job.origin.getY() + setup.ry(), job.origin.getZ() + setup.rz());
            BlockEntity be = job.level.getBlockEntity(cursor);
            if (be != null) {
                setup.configurer().configure(job.origin, cursor.immutable(), be);
            }
        }

        // 自动注册观影厅巨幕为 SRE 默认游戏回放屏幕 (21×9, 朝向 SOUTH)
        BlockPos replayOrigin = job.origin.offset(-10, 2, -62);
        ReplayBoardService.createScreen(job.level, "station_cinema", replayOrigin, 21, 9, Direction.SOUTH);
        ReplayBoardSavedData.get(job.level).setDefaultScreen("station_cinema");

        // 将时间锁定午夜并清除天气，以呈现明亮通透的深空星空效果
        job.level.setDayTime(18000L);
        job.level.setWeatherParameters(1000000, 0, false, false);
        job.level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, job.level.getServer());
        job.level.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, job.level.getServer());

        job.phase = Phase.DONE;
        activeJob = null;

        int blockCount = job.blueprint.blocks().size();
        int beCount = entities.size();
        job.source.sendSuccess(() -> Component.translatable("sre.auto.cde450baef2f").append(Component.translatable("sre.auto.4e87dddf1f0c")).append(String.valueOf(job.origin.getX())).append(", ").append(String.valueOf(job.origin.getY())).append(", ").append(String.valueOf(job.origin.getZ())).append(")").append(Component.translatable("sre.auto.94565df2e9a3")).append(String.valueOf(blockCount)).append(Component.translatable("sre.auto.1798a30e8bc4")).append(String.valueOf(beCount)).append("\n").append(Component.translatable("sre.auto.c3d9d6cf9ed3")), false);

        MutableComponent tpRow = Component.translatable("sre.auto.660b9487de46");
        for (StationZone z : List.of(StationZone.MAIN_ENTRANCE, StationZone.CENTRAL_HALL,
                StationZone.TRAIN_PLATFORM, StationZone.CINEMA, StationZone.GAME_MANAGEMENT)) {
            tpRow.append(Component.literal("§f[§b" + z.displayName + "§f] ")
                    .withStyle(style -> style
                            .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/sre:station teleport " + z.id))
                            .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                                    Component.translatable("sre.auto.35a8c496fe57").append(String.valueOf(z.displayName))))));
        }
        job.source.sendSuccess(() -> tpRow.withStyle(ChatFormatting.WHITE), false);
    }
}
