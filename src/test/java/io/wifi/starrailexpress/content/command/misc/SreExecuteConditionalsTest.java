package io.wifi.starrailexpress.content.command.misc;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.ParseResults;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.tree.CommandNode;
import com.mojang.brigadier.tree.LiteralCommandNode;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SreExecuteConditionalsTest {

    @Test
    void registerBuildsValidBrigadierTreeAndParsesConditionals() {
        CommandDispatcher<CommandSourceStack> dispatcher = new CommandDispatcher<>();
        LiteralCommandNode<CommandSourceStack> executeNode = dispatcher.register(Commands.literal("execute"));

        SreExecuteConditionals.ConditionalAdder adder = (commandNode, argumentBuilder, isIf, predicate) -> argumentBuilder
                .fork(commandNode, ctx -> Collections.singleton(ctx.getSource()))
                .executes(ctx -> 1);

        LiteralArgumentBuilder<CommandSourceStack> ifBranch = Commands.literal("if");
        LiteralArgumentBuilder<CommandSourceStack> unlessBranch = Commands.literal("unless");
        assertDoesNotThrow(() -> {
            SreExecuteConditionals.register(executeNode, ifBranch, true, null, adder);
            SreExecuteConditionals.register(executeNode, unlessBranch, false, null, adder);
        });

        dispatcher.register(Commands.literal("execute")
                .then(ifBranch)
                .then(unlessBranch)
                .then(Commands.literal("run").executes(ctx -> 1)));

        CommandNode<CommandSourceStack> ifNode = executeNode.getChild("if");
        CommandNode<CommandSourceStack> unlessNode = executeNode.getChild("unless");
        assertNotNull(ifNode);
        assertNotNull(unlessNode);

        assertForwardedLeaf(executeNode, ifNode, "sre:blackout");
        assertForwardedLeaf(executeNode, ifNode, "sre:blackout_night");
        assertForwardedLeaf(executeNode, ifNode, "sre:blackout_remaining", "range");
        assertForwardedLeaf(executeNode, ifNode, "sre:psycho", "target_player");
        assertForwardedLeaf(executeNode, ifNode, "sre:psycho_ticks", "target_player", "range");
        assertForwardedLeaf(executeNode, ifNode, "sre:poisoned", "target_player");
        assertForwardedLeaf(executeNode, ifNode, "sre:poisoned_real", "target_player");
        assertForwardedLeaf(executeNode, ifNode, "sre:skill_ready", "target_player");
        assertForwardedLeaf(executeNode, ifNode, "sre:skill_ready_id", "target_player", "skill_id");
        assertForwardedLeaf(executeNode, ifNode, "sre:custom_item", "target_player", "inventory", "item_id");

        assertForwardedLeaf(executeNode, unlessNode, "sre:blackout_night");
        assertForwardedLeaf(executeNode, unlessNode, "sre:poisoned_real", "target_player");

        List<String> parseableCommands = List.of(
                "execute if sre:blackout run",
                "execute if sre:blackout_night run",
                "execute if sre:blackout_remaining 5.. run",
                "execute unless sre:blackout_night",
                "execute if sre:game_running run",
                "execute if sre:monitor_broken run",
                "execute if sre:alive_players 2.. run",
                "execute if sre:alive_ratio 0.5.. run",
                "execute if sre:game_time frozen run");

        for (String command : parseableCommands) {
            ParseResults<CommandSourceStack> parse = dispatcher.parse(command, null);
            assertTrue(parse.getExceptions().isEmpty(),
                    () -> "Failed to parse '" + command + "': " + parse.getExceptions());
            assertNotNull(parse.getContext().getCommand(),
                    () -> "Missing executable command for '" + command + "'");
        }
    }

    private static void assertForwardedLeaf(
            CommandNode<CommandSourceStack> executeNode,
            CommandNode<CommandSourceStack> root,
            String... path) {
        CommandNode<CommandSourceStack> cur = root;
        for (String segment : path) {
            cur = cur.getChild(segment);
            assertNotNull(cur, () -> "Missing node segment '" + segment + "' in path " + String.join(" -> ", path));
        }
        CommandNode<CommandSourceStack> leaf = cur;
        assertSame(executeNode, leaf.getRedirect(),
                () -> "Leaf node '" + leaf.getName() + "' should redirect back to execute");
        assertTrue(leaf.getChildren().isEmpty(),
                () -> "Forwarded node '" + leaf.getName() + "' must not have children");
    }
}
