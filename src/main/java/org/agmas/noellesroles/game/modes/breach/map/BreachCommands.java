package org.agmas.noellesroles.game.modes.breach.map;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;
import static org.agmas.noellesroles.game.modes.breach.map.MapZone.*;

final class BreachCommands {
    private BreachCommands() {}

    static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registry, environment) -> {
            var root = literal("breachmap").requires(src -> src.hasPermission(2))
                    .executes(ctx -> message(ctx.getSource(), "generate <地板中心 x y z> | status | list [页] | new | zone <类型> <角1> <角2> | remove <编号> | check | save | discard | open"));
            root.then(literal("generate").then(argument("center", BlockPosArgument.blockPos())
                    .executes(ctx -> run(ctx.getSource(), "generate", 0, BlockPosArgument.getBlockPos(ctx, "center"), null))));
            var zone = literal("zone");
            for (String name : NAMES) {
                zone.then(literal(name).then(argument("from", BlockPosArgument.blockPos())
                        .then(argument("to", BlockPosArgument.blockPos())
                                .executes(ctx -> run(ctx.getSource(), "zone", NAMES.indexOf(name),
                                        BlockPosArgument.getBlockPos(ctx, "from"), BlockPosArgument.getBlockPos(ctx, "to"))))));
            }
            root.then(zone);
            for (String action : List.of("status", "new", "discard", "check", "save", "open"))
                root.then(literal(action).executes(ctx -> run(ctx.getSource(), action, 0, null, null)));
            root.then(literal("list").executes(ctx -> run(ctx.getSource(), "list", 1, null, null))
                    .then(argument("page", IntegerArgumentType.integer(1, 32)).executes(ctx ->
                            run(ctx.getSource(), "list", IntegerArgumentType.getInteger(ctx, "page"), null, null))));
            root.then(literal("remove").then(argument("id", IntegerArgumentType.integer(1, LIMIT)).executes(ctx ->
                    run(ctx.getSource(), "remove", IntegerArgumentType.getInteger(ctx, "id"), null, null))));
            dispatcher.register(root);
        });
    }

    private static int run(CommandSourceStack src, String action, int n, BlockPos p, BlockPos q) {
        ServerLevel level = src.getLevel();
        BreachData data = BreachData.get(level);
        List<MapZone> current = data.draft == null ? data.active : data.draft;
        String label = data.draft == null ? "已发布" : "共享草稿";
        try {
            switch (action) {
                case "generate" -> {
                    if (data.draft != null) throw new IllegalArgumentException("请先保存或丢弃草稿");
                    if (!data.placed.isEmpty()) throw new IllegalArgumentException("请先执行 /breachmap open");
                    AuroraTerminal.generate(level, p, data);
                    return message(src, "极光转运站（" + AuroraTerminal.SIZE + "）已生成并发布，旧建筑保留。\n攻方入口 /tp @s "
                            + p.offset(0, 1, AuroraTerminal.ENTRY_Z).toShortString().replace(",", ""));
                }
                case "new" -> {
                    if (data.draft != null) throw new IllegalArgumentException("已有共享草稿，请先 save 或 discard");
                    data.draft = new ArrayList<>();
                    return message(src, "已开始空白草稿；不会改动已发布配置和方块");
                }
                case "discard" -> {
                    data.draft = null;
                    return message(src, "已返回已发布配置");
                }
                case "zone" -> {
                    MapZone z = new MapZone(n, p, q);
                    if (!legal(level, p) || !legal(level, q)) throw new IllegalArgumentException("坐标超出世界");
                    List<MapZone> copy = new ArrayList<>(current);
                    if (n != WALL && n != CURTAIN) copy.removeIf(old -> old.type() == n);
                    if (copy.size() >= LIMIT) throw new IllegalArgumentException("分区已满");
                    copy.add(z);
                    copy.sort(Comparator.comparingInt(MapZone::type));
                    data.draft = copy;
                    return message(src, "草稿：" + z + "；执行 save 后生效");
                }
                case "remove" -> {
                    if (n > current.size()) throw new IllegalArgumentException("无此编号，请用 list 查看");
                    data.draft = new ArrayList<>(current);
                    return message(src, "草稿已移除 " + data.draft.remove(n - 1) + "；编号已更新");
                }
                case "list" -> {
                    int start = (n - 1) * 8;
                    StringBuilder text = new StringBuilder(label + "，共 " + current.size() + " 条，第 " + n + " 页");
                    for (int i = start; i < Math.min(current.size(), start + 8); i++)
                        text.append('\n').append(i + 1).append(". ").append(current.get(i));
                    return message(src, text.toString());
                }
                case "open" -> {
                    BreachMap.open(level, data);
                    return message(src, "光幕撤回后剩余记录：" + data.placed.size());
                }
                case "status", "check", "save" -> {
                    if (action.equals("status")) {
                        current = data.active;
                        label = "已发布";
                    }
                    if (current.isEmpty()) throw new IllegalArgumentException(label + "：尚未配置地图");
                    BreachMap map = new BreachMap(level, current);
                    if (action.equals("save")) {
                        data.publish(current);
                        label = "已保存并发布";
                    }
                    return message(src, label + "校验通过，分区 " + current.size() + "，光幕记录 " + data.placed.size()
                            + "\n攻 " + map.spawn(true, 0) + " 守 " + map.spawn(false, 0));
                }
                default -> throw new IllegalArgumentException("未知操作");
            }
        } catch (IllegalArgumentException error) {
            src.sendFailure(Component.literal(error.getMessage()));
            return 0;
        }
    }

    private static int message(CommandSourceStack src, String text) {
        src.sendSuccess(() -> Component.literal(text), false);
        return 1;
    }
}
