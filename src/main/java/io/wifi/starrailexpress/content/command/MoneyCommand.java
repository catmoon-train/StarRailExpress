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

package io.wifi.starrailexpress.content.command;

import com.google.common.collect.ImmutableList;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import org.agmas.harpymodloader.Harpymodloader;

import java.util.Collection;

public class MoneyCommand {
  /** 验证失败告警的最小间隔（10 分钟）：验证挡住的玩家每次发钱都会走到这里，必须限频，避免刷屏。 */
  private static final long VERIFY_WARN_INTERVAL_MS = 10 * 60 * 1000L;
  private static final java.util.concurrent.atomic.AtomicLong lastVerifyWarn =
      new java.util.concurrent.atomic.AtomicLong(0L);

  public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
    dispatcher.register(
        Commands.literal("tmm:money")
            .requires(source -> source.hasPermission(2))
            .then(Commands.literal("set").then(Commands.argument("amount", IntegerArgumentType.integer(0))
                .executes(context -> executeSet(context.getSource(),
                    ImmutableList.of(context.getSource().getEntityOrException()),
                    IntegerArgumentType.getInteger(context, "amount")))
                .then(
                    Commands.argument("targets", EntityArgument.entities())
                        .executes(context -> executeSet(context.getSource(),
                            EntityArgument.getEntities(context, "targets"),
                            IntegerArgumentType.getInteger(context, "amount"))))))
            .then(Commands.literal("add").then(Commands.argument("amount", IntegerArgumentType.integer())
                .executes(context -> executeAdd(context.getSource(),
                    ImmutableList.of(context.getSource().getEntityOrException()),
                    IntegerArgumentType.getInteger(context, "amount")))
                .then(
                    Commands.argument("targets", EntityArgument.entities())
                        .executes(context -> executeAdd(context.getSource(),
                            EntityArgument.getEntities(context, "targets"),
                            IntegerArgumentType.getInteger(context, "amount"))))))
            .then(Commands.literal("get").executes(context -> executeGet(context.getSource(),
                ImmutableList.of(context.getSource().getEntityOrException())))
                .then(Commands.argument("targets", EntityArgument.entities())
                    .executes(context -> executeGet(context.getSource(),
                        EntityArgument.getEntities(context, "targets"))))));
  }

  private static int executeSet(CommandSourceStack source, Collection<? extends Entity> targets, int amount) {
    if (moneyDisabled())
      return 0;
    int total = 0;

    for (Entity target : targets) {
      SREPlayerShopComponent.KEY.get(target).setBalance(amount);
      total += SREPlayerShopComponent.KEY.get(target).balance;
    }

    if (targets.size() == 1) {
      Entity target = targets.iterator().next();
      source.sendSuccess(
          () -> Component
              .translatable("commands.sre.setmoney", target.getName().getString(), amount)
              .withStyle(style -> style.withColor(0x00FF00)),
          true);
    } else {
      source.sendSuccess(
          () -> Component.translatable("commands.sre.setmoney.multiple", targets.size(), amount)
              .withStyle(style -> style.withColor(0x00FF00)),
          true);
    }
    return total;
  }

  private static int executeAdd(CommandSourceStack source, Collection<? extends Entity> targets, int amount) {
    if (moneyDisabled())
      return 0;
    int total = 0;
    for (Entity target : targets) {
      SREPlayerShopComponent.KEY.get(target).addToBalance(amount);
      total += SREPlayerShopComponent.KEY.get(target).balance;
    }

    if (targets.size() == 1) {
      Entity target = targets.iterator().next();
      int money = SREPlayerShopComponent.KEY.get(target).balance;

      source.sendSuccess(
          () -> Component
              .translatable("commands.sre.addmoney", target.getName().getString(), amount, money)
              .withStyle(style -> style.withColor(0x00FF00)),
          true);
    } else {
      source.sendSuccess(
          () -> Component.translatable("commands.sre.addmoney.multiple", targets.size(), amount)
              .withStyle(style -> style.withColor(0x00FF00)),
          true);
    }
    return total;
  }

  private static int executeGet(CommandSourceStack source, Collection<? extends Entity> targets) {
    final int total = targets.stream().mapToInt(target -> {
      var ba = SREPlayerShopComponent.KEY.maybeGet(target).orElse(null);
      if (ba != null) {
        return ba.balance;
      }
      return 0;
    }).sum();
    source.sendSuccess(
        () -> Component
            .translatable("commands.sre.getmoney", total)
            .withStyle(style -> style.withColor(0x00FF00)),
        true);
    return total;
  }

  /**
   * 服务器未通过官方验证时，{@code tmm:money} 的加减钱全部是空操作。
   *
   * <p>以前这里是静默 {@code return 0}，日志里一点痕迹都没有；这里补一条限频告警（10 分钟一条）。
   */
  private static boolean moneyDisabled() {
    if (Harpymodloader.officialVerify)
      return false;
    long now = System.currentTimeMillis();
    long last = lastVerifyWarn.get();
    if (now - last >= VERIFY_WARN_INTERVAL_MS && lastVerifyWarn.compareAndSet(last, now)) {
      SRE.LOGGER.warn("服务器未通过官方验证，部分指令被忽略");
    }
    return true;
  }

}
