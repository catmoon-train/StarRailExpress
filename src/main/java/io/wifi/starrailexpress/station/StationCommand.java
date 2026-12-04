package io.wifi.starrailexpress.station;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import io.wifi.starrailexpress.station.gen.StationGenerator;
import io.wifi.starrailexpress.station.gen.StationZone;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/**
 * {@code /sre:station} 指令：
 * <ul>
 *     <li>{@code /sre:station generate [x y z] [clearFirst]} —— 在当前或指定坐标生成「终末星空列车」灰白空间站</li>
 *     <li>{@code /sre:station status} —— 查看生成进度与最近一次空间站原点</li>
 *     <li>{@code /sre:station cancel} —— 取消当前生成任务</li>
 *     <li>{@code /sre:station clear} —— 清空最近一次生成的空间站区域</li>
 *     <li>{@code /sre:station teleport <zone>} —— 传送至 12 个功能分区之一</li>
 * </ul>
 */
public final class StationCommand {

    private static final SuggestionProvider<CommandSourceStack> ZONE_SUGGESTIONS = (context, builder) -> {
        for (StationZone zone : StationZone.values()) {
            builder.suggest(zone.id);
        }
        return builder.buildFuture();
    };

    private StationCommand() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("sre:station")
                .then(Commands.literal("generate")
                        .requires(source -> source.hasPermission(2))
                        .executes(ctx -> {
                            BlockPos pos = BlockPos.containing(ctx.getSource().getPosition());
                            return startGenerate(ctx.getSource(), pos, true);
                        })
                        .then(Commands.argument("origin", BlockPosArgument.blockPos())
                                .executes(ctx -> startGenerate(ctx.getSource(),
                                        BlockPosArgument.getLoadedBlockPos(ctx, "origin"), true))
                                .then(Commands.argument("clearFirst", BoolArgumentType.bool())
                                        .executes(ctx -> startGenerate(ctx.getSource(),
                                                BlockPosArgument.getLoadedBlockPos(ctx, "origin"),
                                                BoolArgumentType.getBool(ctx, "clearFirst"))))))
                .then(Commands.literal("status")
                        .requires(source -> source.hasPermission(2))
                        .executes(ctx -> {
                            ctx.getSource().sendSuccess(() -> Component.literal("✦ " + StationGenerator.statusText()), false);
                            return 1;
                        }))
                .then(Commands.literal("cancel")
                        .requires(source -> source.hasPermission(2))
                        .executes(ctx -> {
                            boolean ok = StationGenerator.cancel();
                            ctx.getSource().sendSuccess(() -> Component.literal(
                                    ok ? "✦ 已取消当前空间站生成任务。" : "当前没有进行中的空间站生成任务。"), false);
                            return ok ? 1 : 0;
                        }))
                .then(Commands.literal("clear")
                        .requires(source -> source.hasPermission(2))
                        .executes(ctx -> {
                            BlockPos origin = StationGenerator.getLastOrigin();
                            if (origin == null) {
                                origin = BlockPos.containing(ctx.getSource().getPosition());
                            }
                            return startClear(ctx.getSource(), origin);
                        })
                        .then(Commands.argument("origin", BlockPosArgument.blockPos())
                                .executes(ctx -> startClear(ctx.getSource(),
                                        BlockPosArgument.getLoadedBlockPos(ctx, "origin")))))
                .then(Commands.literal("teleport")
                        .then(Commands.argument("zone", StringArgumentType.word())
                                .suggests(ZONE_SUGGESTIONS)
                                .executes(ctx -> teleportToZone(ctx.getSource(),
                                        StringArgumentType.getString(ctx, "zone"))))));
    }

    private static int startGenerate(CommandSourceStack source, BlockPos origin, boolean clearFirst) {
        String err = StationGenerator.startGenerate(source, source.getLevel(), origin, clearFirst);
        if (err != null) {
            source.sendFailure(Component.literal(err));
            return 0;
        }
        source.sendSuccess(() -> Component.literal(
                "✦ 开始在 (" + origin.getX() + ", " + origin.getY() + ", " + origin.getZ()
                        + ") 生成「终末星空列车」灰白科幻空间站..."), false);
        return 1;
    }

    private static int startClear(CommandSourceStack source, BlockPos origin) {
        String err = StationGenerator.startClear(source, source.getLevel(), origin);
        if (err != null) {
            source.sendFailure(Component.literal(err));
            return 0;
        }
        source.sendSuccess(() -> Component.literal("✦ 正在清空空间站区域..."), false);
        return 1;
    }

    private static int teleportToZone(CommandSourceStack source, String zoneId) {
        ServerPlayer player;
        try {
            player = source.getPlayerOrException();
        } catch (Exception e) {
            source.sendFailure(Component.literal("只有玩家可以使用分区传送。"));
            return 0;
        }
        StationZone zone = StationZone.byId(zoneId);
        if (zone == null) {
            source.sendFailure(Component.literal("未知分区: " + zoneId));
            return 0;
        }
        BlockPos origin = StationGenerator.getLastOrigin();
        ServerLevel targetLevel = StationGenerator.getLastLevel();
        if (origin == null || targetLevel == null) {
            source.sendFailure(Component.literal("请先使用 /sre:station generate 生成空间站。"));
            return 0;
        }
        BlockPos dest = zone.resolveTarget(origin);
        player.teleportTo(targetLevel, dest.getX() + 0.5, dest.getY() + 0.15, dest.getZ() + 0.5,
                zone.yaw, 0.0f);
        source.sendSuccess(() -> Component.literal("✦ 已跃迁至「" + zone.displayName + "」"), true);
        return 1;
    }
}
