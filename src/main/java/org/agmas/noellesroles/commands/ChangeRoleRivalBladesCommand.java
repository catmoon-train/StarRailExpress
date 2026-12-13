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

package org.agmas.noellesroles.commands;
import io.wifi.utils.SreI18n;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;

import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.cca.SREPlayerTaskComponent;
import io.wifi.starrailexpress.cca.SRERoleDataPlayerComponent;
import io.wifi.starrailexpress.content.command.ConfigCommand;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.harpymodloader.Harpymodloader;
import org.agmas.noellesroles.game.roles.neutral.rival_blades.RivalBladesRole;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role_data.neutral.RivalBladesRoleData;
import org.agmas.noellesroles.utils.RoleUtils;

/**
 * 指令：把两名玩家一起变成「对立双刀」，并把这两人锁定为唯一的宿敌。
 *
 * <pre>
 * /changeRole &lt;a&gt; rival_blades &lt;b&gt;   // a 红刃、b 蓝刃
 * /changeRole &lt;a&gt; rival_blades &lt;b&gt; 1 // a 蓝刃、b 红刃
 * </pre>
 *
 * <p>拆分在同一条 {@code changeRole} 字面量下、且「对立双刀」是唯一的职业 id 子节点，
 * 因此以角色参数开头的旧用法（{@code /changeRole <玩家> <职业>}）参数结构完全不受影响。</p>
 *
 * <p>顺序很关键：先给双方各自 {@code changeRole}（这会重建 RoleData），再调用
 * {@link RivalBladesRole#bindDuelPair} 写入双向宿敌关系，否则配对会被 RoleData 重建冲掉。</p>
 */
public class ChangeRoleRivalBladesCommand {

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        var playerArgument = dispatcher.getRoot().getChild("changeRole");
        if (playerArgument == null) {
            // /changeRole 尚未注册时不做任何事，避免生成一条悬空的子命令
            return;
        }
        var targetNode = playerArgument.getChild("player");
        if (targetNode == null) {
            return;
        }
        targetNode.addChild(Commands.literal(ModRoles.RIVAL_BLADES_ID.getPath())
                .requires(source -> source.hasPermission(SREConfig.instance().changeRoleRequiredPermission))
                .then(Commands.argument("rival", EntityArgument.player())
                        .executes(ctx -> execute(ctx, 0))
                        .then(Commands.argument("side", IntegerArgumentType.integer(0, 1))
                                .executes(ctx -> execute(ctx,
                                        IntegerArgumentType.getInteger(ctx, "side")))))
                .build());
    }

    /**
     * @param side 第一个玩家（{@code player} 参数）的阵营位：0 = 红刃，1 = 蓝刃
     */
    private static int execute(CommandContext<CommandSourceStack> context, int side)
            throws CommandSyntaxException {
        try {
            if (!Harpymodloader.officialVerify) {
                return 1;
            }
            ServerPlayer a = EntityArgument.getPlayer(context, "player");
            ServerPlayer b = EntityArgument.getPlayer(context, "rival");
            if (a == b) {
                throw ConfigCommand.createSimpleSyntaxException(
                        new Exception(SreI18n.tr("sre.auto.8293f40f6c1f")));
            }

            // 1) 双方都先切成「对立双刀」（会重建各自的 RoleData）
            assignRivalBladeRole(a);
            assignRivalBladeRole(b);

            // 2) 再写入双向宿敌关系，锁定这两个人为唯一仇人
            RivalBladesRole.bindDuelPair(a, b, side);

            context.getSource().sendSuccess(
                    () -> Component.translatable("commands.changerole.rival_blades.success",
                            a.getDisplayName(), b.getDisplayName(), sideDisplayName(side)),
                    true);
        } catch (Exception e) {
            throw ConfigCommand.createSimpleSyntaxException(e);
        }
        return 1;
    }

    private static Component sideDisplayName(int side) {
        return Component.translatable(side == 1
                ? "commands.changerole.rival_blades.side.azure"
                : "commands.changerole.rival_blades.side.crimson");
    }

    /** 与 {@code /changeRole <玩家> <职业>} 相同的换职业流程：清任务、走 RoleUtils.changeRole。 */
    private static void assignRivalBladeRole(ServerPlayer player) {
        SREPlayerTaskComponent taskComponent = SREPlayerTaskComponent.KEY.get(player);
        taskComponent.clear();
        taskComponent.sync();

        RoleUtils.changeRole(player, ModRoles.RIVAL_BLADES, true, false);

        // 换职业后 RoleData 可能尚未重建，这里主动初始化一次，
        // 保证紧接着的 bindDuelPair 一定能拿到 RivalBladesRoleData。
        RivalBladesRoleData data = RoleData.getNullable(RivalBladesRoleData.class, player);
        if (data == null) {
            SRERoleDataPlayerComponent.KEY.get(player).init();
        }
    }
}
