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

package net.exmo.sre.nametag;
import io.wifi.utils.SreI18n;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import io.wifi.starrailexpress.SRE;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.ComponentArgument;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

public class NameTagCommand {

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher, CommandBuildContext registryAccess) {
        // /nametag add <nameTag> [target] - 添加名片
        dispatcher.register(Commands.literal("nametag:add").requires(source -> source.hasPermission(2))
                .then(Commands.argument("nameTag", ComponentArgument.textComponent(registryAccess))
                        .then(Commands.argument("target", EntityArgument.player())
                                .executes(
                                        context -> addNametag(context, EntityArgument.getPlayer(context, "target"))))));

        // /nametag remove <nameTag> [target] - 移除名片
        dispatcher.register(Commands.literal("nametag:remove").requires(source -> source.hasPermission(2))
                .then(Commands.argument("nameTag", ComponentArgument.textComponent(registryAccess))
                        .executes(context -> removeNametag(context, EntityArgument.getPlayer(context, "target")))
                        .then(Commands.argument("target", EntityArgument.player())
                                .executes(context -> removeNametag(context,
                                        EntityArgument.getPlayer(context, "target"))))));

        // /nametag set <nameTag> [target] - 设置当前名片
        dispatcher.register(Commands.literal("nametag:set").requires(source -> source.hasPermission(2))
                .then(Commands.argument("nameTag", ComponentArgument.textComponent(registryAccess))
                        .executes(context -> setNametag(context, EntityArgument.getPlayer(context, "target")))
                        .then(Commands.argument("target", EntityArgument.player())
                                .executes(
                                        context -> setNametag(context, EntityArgument.getPlayer(context, "target"))))));

        // /nametag get [target] - 获取当前名片
        dispatcher.register(Commands.literal("nametag:get").requires(source -> source.hasPermission(2))
                .executes(context -> getNametag(context, EntityArgument.getPlayer(context, "target")))
                .then(Commands.argument("target", EntityArgument.player())
                        .executes(context -> getNametag(context, EntityArgument.getPlayer(context, "target")))));

        // /nametag list [target] - 列出所有名片
        dispatcher.register(Commands.literal("nametag:list").requires(source -> source.hasPermission(2))
                .executes(context -> listNametags(context, context.getSource().getPlayerOrException()))
                .then(Commands.argument("target", EntityArgument.player())
                        .executes(context -> listNametags(context, EntityArgument.getPlayer(context, "target")))));

        // /nametag clear [target] - 清空所有名片
        dispatcher.register(Commands.literal("nametag:clear").requires(source -> source.hasPermission(2))
                .executes(context -> clearNametags(context, EntityArgument.getPlayer(context, "target")))
                .then(Commands.argument("target", EntityArgument.player())
                        .executes(context -> clearNametags(context, EntityArgument.getPlayer(context, "target")))));

        // /nametag sync <target> - 从服务器同步名片数据
        dispatcher.register(Commands.literal("nametag:sync").requires(source -> source.hasPermission(2))
                .then(Commands.argument("target", EntityArgument.player())
                        .executes(context -> syncFromServer(context, EntityArgument.getPlayer(context, "target")))));
    }

    /**
     * 添加名片
     */
    private static int addNametag(CommandContext<CommandSourceStack> context, ServerPlayer target) {
        try {

            var nameTag = ComponentArgument.getComponent(context, "nameTag");
            NameTagInventoryComponent component = NameTagInventoryComponent.KEY.get(target);

            component.addNameTag(nameTag.getString());

            context.getSource().sendSuccess(() -> Component.literal(SreI18n.tr("sre.auto.ca959339bd1b"))
                    .append(target.getName())
                    .append(Component.literal(SreI18n.tr("sre.auto.9efde0cab685")))
                    .append((nameTag)), true);

        } catch (Exception e) {
            context.getSource().sendFailure(Component.literal(SreI18n.tr("sre.auto.498a33a5633a")));
            SRE.LOGGER.error("添加名片失败", e);
        }
        return 1;
    }

    /**
     * 移除名片
     */
    private static int removeNametag(CommandContext<CommandSourceStack> context, ServerPlayer target) {
        var nameTag = ComponentArgument.getComponent(context, "nameTag");
        NameTagInventoryComponent component = NameTagInventoryComponent.KEY.get(target);

        if (component.nameTags.contains(nameTag.getString())) {
            component.removeNameTag(nameTag.getString());
            context.getSource().sendSuccess(() -> Component.literal(SreI18n.tr("sre.auto.a97b7cf0ff65"))
                    .append(target.getName())
                    .append(Component.literal(SreI18n.tr("sre.auto.afbc07ac484e")))
                    .append((nameTag)), true);
            return 1;
        } else {
            context.getSource().sendFailure(Component.literal(SreI18n.tr("sre.auto.0b794aefdf42"))
                    .append(target.getName())
                    .append(Component.literal(SreI18n.tr("sre.auto.3b9187ed10c2")))
                    .append((nameTag)));
            return 0;
        }
    }

    /**
     * 设置当前名片
     */
    private static int setNametag(CommandContext<CommandSourceStack> context, ServerPlayer target) {
        var nameTag = ComponentArgument.getComponent(context, "nameTag");
        NameTagInventoryComponent component = NameTagInventoryComponent.KEY.get(target);

        if (component.nameTags.contains(nameTag.getString())) {
            component.setCurrentNameTag(nameTag.getString());
            context.getSource().sendSuccess(() -> Component.literal(SreI18n.tr("sre.auto.ab89e8da78df"))
                    .append(target.getName())
                    .append(Component.literal(SreI18n.tr("sre.auto.f9e0f09c234c")))
                    .append(nameTag), true);
            return 1;
        } else {
            context.getSource().sendFailure(Component.literal(SreI18n.tr("sre.auto.0b794aefdf42"))
                    .append(target.getName())
                    .append(Component.literal(SreI18n.tr("sre.auto.bd4dc1c7781f")))
                    .append((nameTag)));
            return 0;
        }
    }

    /**
     * 获取当前名片
     */
    private static int getNametag(CommandContext<CommandSourceStack> context, ServerPlayer target) {
        NameTagInventoryComponent component = NameTagInventoryComponent.KEY.get(target);
        String currentNametag = component.getCurrentNameTag();

        if (currentNametag.isEmpty()) {
            context.getSource().sendSuccess(() -> Component.literal(SreI18n.tr("sre.auto.0b794aefdf42"))
                    .append(target.getName())
                    .append(Component.literal(SreI18n.tr("sre.auto.aadd0a1568f8"))), false);
        } else {
            context.getSource().sendSuccess(() -> Component.literal(SreI18n.tr("sre.auto.0b794aefdf42"))
                    .append(target.getName())
                    .append(Component.literal(SreI18n.tr("sre.auto.ed6d043552e4")))
                    .append(Component.literal(currentNametag)), false);
        }

        return 1;
    }

    /**
     * 列出所有名片
     */
    private static int listNametags(CommandContext<CommandSourceStack> context, ServerPlayer target) {
        NameTagInventoryComponent component = NameTagInventoryComponent.KEY.get(target);

        if (component.nameTags.isEmpty()) {
            context.getSource().sendSuccess(() -> Component.literal(SreI18n.tr("sre.auto.0b794aefdf42"))
                    .append(target.getName())
                    .append(Component.literal(SreI18n.tr("sre.auto.d1e35d1131bc"))), false);
            return 1;
        }

        var message = Component.literal(SreI18n.tr("sre.auto.0b794aefdf42"))
                .append(target.getName())
                .append(Component.literal(SreI18n.tr("sre.auto.506c60565d6d")))
                .append(Component.literal(String.valueOf(component.nameTags.size())))
                .append(Component.literal("):"));

        for (String nameTag : component.nameTags) {
            String marker = nameTag.equals(component.CurrentNameTag) ? SreI18n.tr("sre.auto.9a5863145dde") : "";
            message.append(Component.literal("\n - ").append(Component.literal(nameTag + marker)));
        }

        context.getSource().sendSuccess(() -> message, false);

        return 1;
    }

    /**
     * 清空所有名片
     */
    private static int clearNametags(CommandContext<CommandSourceStack> context, ServerPlayer target) {
        NameTagInventoryComponent component = NameTagInventoryComponent.KEY.get(target);
        int count = component.nameTags.size();

        if (count > 0) {
            component.clear();
            context.getSource().sendSuccess(() -> Component.literal(SreI18n.tr("sre.auto.074e85f6b838"))
                    .append(target.getName())
                    .append(Component.literal(SreI18n.tr("sre.auto.3425b3fb7fad")))
                    .append(Component.literal(String.valueOf(count)))
                    .append(Component.literal(SreI18n.tr("sre.auto.5191ee07cf3c"))), true);
        } else {
            context.getSource().sendSuccess(() -> Component.literal(SreI18n.tr("sre.auto.0b794aefdf42"))
                    .append(target.getName())
                    .append(Component.literal(SreI18n.tr("sre.auto.f0d58c890d32"))), false);
        }

        return 1;
    }

    /**
     * 从服务器同步名片数据
     */
    private static int syncFromServer(CommandContext<CommandSourceStack> context, ServerPlayer target) {
        NameTagInventoryComponent component = NameTagInventoryComponent.KEY.get(target);

        if (component.isNetworkSyncEnabled()) {
            component.syncFromLinkedServer();
            context.getSource().sendSuccess(() -> Component.literal(SreI18n.tr("sre.auto.b28a4c74aff1"))
                    .append(target.getName())
                    .append(Component.literal(SreI18n.tr("sre.auto.70115849a004"))), true);
        } else {
            context.getSource().sendFailure(Component.literal(SreI18n.tr("sre.auto.d7722e42b472")));
            return 0;
        }

        return 1;
    }
}
