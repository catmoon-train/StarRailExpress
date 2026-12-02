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

package org.agmas.harpymodloader.commands;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import io.wifi.starrailexpress.api.SRERole;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import org.agmas.harpymodloader.Harpymodloader;
import org.agmas.harpymodloader.commands.argument.RoleArgumentType;
import org.agmas.harpymodloader.config.HarpyModLoaderConfig;

public class SetRoleWeightCommand {
//     private static final SimpleCommandExceptionType FAILED_EXCEPTION = new SimpleCommandExceptionType(
//             Text.translatable("commands.sre.setroleweight.failed"));

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("setRoleWeight")
                .requires(serverCommandSource -> serverCommandSource.hasPermission(2))
                .then(Commands.literal("resetAll")
                        .executes(context -> resetAll(context.getSource())))
                .then(Commands.literal("reset")
                        .then(Commands.argument("role", RoleArgumentType.create())
                                .executes(context -> resetRole(context.getSource(),
                                        RoleArgumentType.getRole(context, "role")))))
                .then(Commands.argument("role", RoleArgumentType.create())
                        .then(Commands.argument("weight", FloatArgumentType.floatArg(0))
                                .executes(context -> execute(context.getSource(),
                                        RoleArgumentType.getRole(context, "role"),
                                        FloatArgumentType.getFloat(context, "weight"))))));
    }

    private static int execute(CommandSourceStack source, SRERole role, float weight) throws CommandSyntaxException {
        if(!Harpymodloader.officialVerify) {
            return 1;
        }
        // 更新配置中的角色权重
        HarpyModLoaderConfig.HANDLER.instance().roleWeights.put(role.identifier().toString(), weight);
        
        // 保存配置
        HarpyModLoaderConfig.HANDLER.save();
        ListRolesCommand.syncRoleInfoToOps(source.getServer());

        source.sendSuccess(() -> Component.translatable("commands.sre.setroleweight.success", 
                role.getIdentifier().toString(), weight), true);
        return 1;
    }

    private static int resetRole(CommandSourceStack source, SRERole role) {
        if (!Harpymodloader.officialVerify) {
            return 1;
        }
        HarpyModLoaderConfig.HANDLER.instance().roleWeights.remove(role.identifier().toString());
        HarpyModLoaderConfig.HANDLER.save();
        ListRolesCommand.syncRoleInfoToOps(source.getServer());

        source.sendSuccess(() -> Component.translatable("commands.sre.setroleweight.reset",
                role.getIdentifier().toString()), true);
        return 1;
    }

    private static int resetAll(CommandSourceStack source) {
        if (!Harpymodloader.officialVerify) {
            return 1;
        }
        HarpyModLoaderConfig.HANDLER.instance().roleWeights.clear();
        HarpyModLoaderConfig.HANDLER.save();
        ListRolesCommand.syncRoleInfoToOps(source.getServer());

        source.sendSuccess(() -> Component.translatable("commands.sre.setroleweight.reset_all"), true);
        return 1;
    }
}