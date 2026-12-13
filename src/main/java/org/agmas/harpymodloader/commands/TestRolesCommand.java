package org.agmas.harpymodloader.commands;

import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import org.agmas.harpymodloader.SREDisableManager;

/** 临时控制测试中职业是否参与抽选。 */
public final class TestRolesCommand {
    private TestRolesCommand() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("testroles")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("on").executes(context -> set(context.getSource(), true)))
                .then(Commands.literal("off").executes(context -> set(context.getSource(), false)))
                .then(Commands.literal("status").executes(context -> {
                    boolean enabled = SREDisableManager.testRolesTemporarilyEnabled;
                    context.getSource().sendSuccess(() -> Component.literal(
                            "测试中职业临时加入抽选：" + (enabled ? "已开启" : "已关闭")), false);
                    return 1;
                })));
    }

    private static int set(CommandSourceStack source, boolean enabled) {
        SREDisableManager.testRolesTemporarilyEnabled = enabled;
        source.sendSuccess(() -> Component.literal(
                "测试中职业临时加入抽选：" + (enabled ? "已开启" : "已关闭") + "（重启后恢复关闭）"), true);
        return 1;
    }
}
