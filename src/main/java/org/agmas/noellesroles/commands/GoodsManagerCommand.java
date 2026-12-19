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

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import io.wifi.starrailexpress.util.ShopEntry;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.commands.arguments.item.ItemArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.HoverEvent.ItemStackInfo;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.agmas.noellesroles.content.block_entity.GoodsBindingStorage;
import org.agmas.noellesroles.content.block_entity.GoodsContainer;
import org.agmas.noellesroles.content.block_entity.LotteryMachineBlockEntity;

public class GoodsManagerCommand {
  private static final SuggestionProvider<CommandSourceStack> CURRENCY_SUGGESTIONS =
      (context, builder) -> SharedSuggestionProvider.suggest(ShopEntry.Currency.serializedNames(), builder);
  private static final SuggestionProvider<CommandSourceStack> BINDING_FILE_SUGGESTIONS =
      (context, builder) -> SharedSuggestionProvider.suggest(
          GoodsBindingStorage.listNames(context.getSource().getServer()), builder);

  public static void register() {
    CommandRegistrationCallback.EVENT.register(
        (dispatcher, registryAccess, environment) -> {
          dispatcher.register(Commands.literal("goods:add")
              .requires(source -> source.hasPermission(2))
              .then(Commands.argument("pos", BlockPosArgument.blockPos())
                  .then(Commands.literal("player")
                      .then(Commands.argument("player", EntityArgument.player())
                          .then(Commands.argument("price", IntegerArgumentType.integer(0))
                              .executes(GoodsManagerCommand::execute)
                              .then(Commands.argument("currency", StringArgumentType.word())
                                  .suggests(CURRENCY_SUGGESTIONS)
                                  .executes(GoodsManagerCommand::execute)))))
                  .then(Commands.literal("item")
                      .then(Commands.argument("item", ItemArgument.item(registryAccess)).then(Commands.argument("count", IntegerArgumentType.integer(0))
                          .then(Commands.argument("price", IntegerArgumentType.integer(0))
                              .executes(GoodsManagerCommand::executesAddItem)
                              .then(Commands.argument("currency", StringArgumentType.word())
                                  .suggests(CURRENCY_SUGGESTIONS)
                                  .executes(GoodsManagerCommand::executesAddItem))))))));
        });
    CommandRegistrationCallback.EVENT.register(
        (dispatcher, registryAccess, environment) -> {
          dispatcher.register(Commands.literal("goods:remove")
              .requires(source -> source.hasPermission(2))
              .then(Commands.argument("pos", BlockPosArgument.blockPos())
                  .then(Commands.literal("player")
                      .then(Commands.argument("player", EntityArgument.player())
                          .executes(GoodsManagerCommand::executeRemove)))
                  .then(Commands.literal("stack")
                      .then(Commands.argument("stack", IntegerArgumentType.integer(-1))
                          .executes(GoodsManagerCommand::executeRemoveStack)))));
        });
    CommandRegistrationCallback.EVENT.register(
        (dispatcher, registryAccess, environment) -> {
          dispatcher.register(Commands.literal("goods:list")
              .requires(source -> source.hasPermission(2))
              .then(Commands.argument("pos", BlockPosArgument.blockPos())
                  .executes(GoodsManagerCommand::executeList)));
        });
    CommandRegistrationCallback.EVENT.register(
        (dispatcher, registryAccess, environment) -> {
          dispatcher.register(Commands.literal("goods:cost")
              .requires(source -> source.hasPermission(2))
              .then(Commands.argument("pos", BlockPosArgument.blockPos())
                  .then(Commands.argument("price", IntegerArgumentType.integer(0))
                      .executes(GoodsManagerCommand::executeSetCost)
                      .then(Commands.argument("currency", StringArgumentType.word())
                          .suggests(CURRENCY_SUGGESTIONS)
                          .executes(GoodsManagerCommand::executeSetCost)))));
        });
    CommandRegistrationCallback.EVENT.register(
        (dispatcher, registryAccess, environment) -> {
          dispatcher.register(Commands.literal("goods:lottery")
              .requires(source -> source.hasPermission(2))
              .then(Commands.literal("add")
                  .then(Commands.argument("pos", BlockPosArgument.blockPos())
                      .then(Commands.literal("player")
                          .then(Commands.argument("player", EntityArgument.player())
                              .then(Commands.argument("weight", IntegerArgumentType.integer(1))
                                  .executes(GoodsManagerCommand::executeLotteryAddPlayer))))
                      .then(Commands.literal("item")
                          .then(Commands.argument("item", ItemArgument.item(registryAccess))
                              .then(Commands.argument("count", IntegerArgumentType.integer(1))
                                  .then(Commands.argument("weight", IntegerArgumentType.integer(1))
                                      .executes(GoodsManagerCommand::executeLotteryAddItem))))))));
        });
    CommandRegistrationCallback.EVENT.register(
        (dispatcher, registryAccess, environment) -> {
          dispatcher.register(Commands.literal("goods:export")
              .requires(source -> source.hasPermission(2))
              .then(Commands.argument("pos", BlockPosArgument.blockPos())
                  .then(Commands.argument("name", StringArgumentType.string())
                      .suggests(BINDING_FILE_SUGGESTIONS)
                      .executes(GoodsManagerCommand::executeExport))));
        });
    CommandRegistrationCallback.EVENT.register(
        (dispatcher, registryAccess, environment) -> {
          dispatcher.register(Commands.literal("goods:import")
              .requires(source -> source.hasPermission(2))
              .then(Commands.argument("pos", BlockPosArgument.blockPos())
                  .then(Commands.argument("name", StringArgumentType.string())
                      .suggests(BINDING_FILE_SUGGESTIONS)
                      .executes(GoodsManagerCommand::executeImport))));
        });
    CommandRegistrationCallback.EVENT.register(
        (dispatcher, registryAccess, environment) -> {
          dispatcher.register(Commands.literal("goods:unbind")
              .requires(source -> source.hasPermission(2))
              .then(Commands.argument("pos", BlockPosArgument.blockPos())
                  .executes(GoodsManagerCommand::executeUnbind)));
        });

  }

  private static int execute(CommandContext<CommandSourceStack> context) {
    try {
      // 获取参数
      BlockPos pos = BlockPosArgument.getLoadedBlockPos(context, "pos");
      ServerPlayer player = EntityArgument.getPlayer(context, "player");
      int price = IntegerArgumentType.getInteger(context, "price");
      ShopEntry.Currency currency = getCurrency(context);

      // 获取方块实体
      BlockEntity blockEntity = context.getSource().getLevel().getBlockEntity(pos);

      GoodsContainer goodsContainer = asGoodsContainer(blockEntity);
      if (goodsContainer == null) {
        context.getSource().sendFailure(Component.translatable("sre.auto.ce0c1ca5a819"));
        return 0;
      }

      // 获取玩家主手物品
      ItemStack itemStack = player.getMainHandItem();
      if (itemStack.isEmpty()) {
        context.getSource().sendFailure(Component.translatable("sre.auto.4211d41ce748"));
        return 0;
      }

      // 验证物品有效性
      if (itemStack.getItem() == null) {
        context.getSource().sendFailure(Component.translatable("sre.auto.e2dc119266be"));
        return 0;
      }

      // 创建商店条目
      ShopEntry shopEntry = new ShopEntry(itemStack.copy(), price, ShopEntry.Type.TOOL, currency);

      // 添加到自动售货机
      goodsContainer.addItem(shopEntry);

      // 发送成功消息
      context.getSource().sendSuccess(() -> Component.translatable("sre.auto.714b90fe27bd")
          .append(itemStack.getDisplayName())
          .append(Component.translatable("sre.auto.bce404bc8d2a").append(String.valueOf(price)).append(" ").append(String.valueOf(currency.serializedName())))
          .append(Component.translatable("sre.auto.6e54039fee72").append(String.valueOf(pos.toShortString()))),
          true);

      return 1;
    } catch (Exception e) {
      e.printStackTrace();
      context.getSource().sendFailure(Component.translatable("sre.auto.6372f822cf2e").append(String.valueOf(e.getMessage())));
      return 0;
    }
  }
private static int executesAddItem(CommandContext<CommandSourceStack> context) {
    try {
      // 获取参数
      BlockPos pos = BlockPosArgument.getLoadedBlockPos(context, "pos");
      int itemCount = IntegerArgumentType.getInteger(context, "count");
      ItemStack itemStack = ItemArgument.getItem(context, "item").createItemStack(itemCount, true);
      int price = IntegerArgumentType.getInteger(context, "price");
      ShopEntry.Currency currency = getCurrency(context);

      // 获取方块实体
      BlockEntity blockEntity = context.getSource().getLevel().getBlockEntity(pos);

      GoodsContainer goodsContainer = asGoodsContainer(blockEntity);
      if (goodsContainer == null) {
        context.getSource().sendFailure(Component.translatable("sre.auto.ce0c1ca5a819"));
        return 0;
      }

      // 获取物品
      if (itemStack.isEmpty()) {
        context.getSource().sendFailure(Component.translatable("sre.auto.07ffccceda77"));
        return 0;
      }

      // 验证物品有效性
      if (itemStack.getItem() == null) {
        context.getSource().sendFailure(Component.translatable("sre.auto.07ffccceda77"));
        return 0;
      }

      // 创建商店条目
      ShopEntry shopEntry = new ShopEntry(itemStack.copy(), price, ShopEntry.Type.TOOL, currency);

      // 添加到自动售货机
      goodsContainer.addItem(shopEntry);

      // 发送成功消息
      context.getSource().sendSuccess(() -> Component.translatable("sre.auto.714b90fe27bd")
          .append(itemStack.getDisplayName())
          .append(Component.translatable("sre.auto.bce404bc8d2a").append(String.valueOf(price)).append(" ").append(String.valueOf(currency.serializedName())))
          .append(Component.translatable("sre.auto.6e54039fee72").append(String.valueOf(pos.toShortString()))),
          true);
      return 1;
    } catch (Exception e) {
      e.printStackTrace();
      context.getSource().sendFailure(Component.translatable("sre.auto.6372f822cf2e").append(String.valueOf(e.getMessage())));
      return 0;
    }
  }
  private static int executeRemove(CommandContext<CommandSourceStack> context) {
    try {
      // 获取参数
      BlockPos pos = BlockPosArgument.getLoadedBlockPos(context, "pos");
      ServerPlayer player = EntityArgument.getPlayer(context, "player");

      // 获取方块实体
      BlockEntity blockEntity = context.getSource().getLevel().getBlockEntity(pos);

      GoodsContainer goodsContainer = asGoodsContainer(blockEntity);
      if (goodsContainer == null) {
        context.getSource().sendFailure(Component.translatable("sre.auto.ce0c1ca5a819"));
        return 0;
      }

      // 获取玩家主手物品
      ItemStack itemStack = player.getMainHandItem();
      if (itemStack.isEmpty()) {
        context.getSource().sendFailure(Component.translatable("sre.auto.4211d41ce748"));
        return 0;
      }

      // 验证物品有效性
      if (itemStack.getItem() == null) {
        context.getSource().sendFailure(Component.translatable("sre.auto.e2dc119266be"));
        return 0;
      }

      // 创建商店条目

      // 添加到自动售货机
      goodsContainer.removeItem(itemStack);

      // 发送成功消息
      context.getSource().sendSuccess(() -> Component.translatable("sre.auto.f4c14f648106")
          .append(itemStack.getDisplayName())
          .append(Component.translatable("sre.auto.6e54039fee72").append(String.valueOf(pos.toShortString()))),
          true);

      return 1;
    } catch (Exception e) {
      e.printStackTrace();
      context.getSource().sendFailure(Component.translatable("sre.auto.b071a7079adb").append(String.valueOf(e.getMessage())));
      return 0;
    }
  }

  private static int executeList(CommandContext<CommandSourceStack> context) {
    try {
      // 获取参数
      BlockPos pos = BlockPosArgument.getLoadedBlockPos(context, "pos");

      // 获取方块实体
      BlockEntity blockEntity = context.getSource().getLevel().getBlockEntity(pos);

      GoodsContainer goodsContainer = asGoodsContainer(blockEntity);
      if (goodsContainer == null) {
        context.getSource().sendFailure(Component.translatable("sre.auto.ce0c1ca5a819"));
        return 0;
      }
      var items = goodsContainer.getShops();
      MutableComponent result = Component.translatable("The Shop List of [%s]", pos.toShortString())
          .withStyle(ChatFormatting.GOLD);
      if (goodsContainer.getBoundFile() != null) {
        result.append(Component.translatable("sre.auto.837d95915cd2").append(String.valueOf(goodsContainer.getBoundFile())).append(String.valueOf(GoodsBindingStorage.EXTENSION))
            .withStyle(ChatFormatting.LIGHT_PURPLE));
      }
      if (blockEntity instanceof LotteryMachineBlockEntity lotteryMachine) {
        result.append(Component.translatable("sre.auto.1740a2e2a758").append(String.valueOf(lotteryMachine.getDrawCost())).append(" ").append(String.valueOf(lotteryMachine.getDrawCurrency().serializedName())).withStyle(ChatFormatting.YELLOW));
      }
      int totalWeight = blockEntity instanceof LotteryMachineBlockEntity
          ? items.stream().mapToInt(ShopEntry::weight).sum()
          : 0;
      for (var it : items) {
        Style itemHoverStyle = Style.EMPTY
            .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_ITEM, new ItemStackInfo(it.stack())))
            .withColor(ChatFormatting.GREEN);
        Component detail = Component.literal(it.price() + " " + it.currency().serializedName())
            .withStyle(ChatFormatting.YELLOW);
        if (blockEntity instanceof LotteryMachineBlockEntity) {
          double chance = totalWeight <= 0 ? 0.0 : (double) it.weight() * 100.0 / totalWeight;
          detail = Component.translatable("sre.auto.b72853285263", it.weight(), chance)
              .withStyle(ChatFormatting.YELLOW);
        }
        result.append(
            Component
                .translatable("\n%s(%s): %s",
                    Component.literal("").append(it.stack().getDisplayName())
                        .withStyle(itemHoverStyle),
                    it.stack().getCount(),
                    detail)
                .withStyle(ChatFormatting.AQUA));
      }
      // 发送成功消息
      context.getSource().sendSuccess(() -> result,
          true);

      return 1;
    } catch (Exception e) {
      e.printStackTrace();
      context.getSource().sendFailure(Component.translatable("sre.auto.b071a7079adb").append(String.valueOf(e.getMessage())));
      return 0;
    }
  }

  private static int executeRemoveStack(CommandContext<CommandSourceStack> context) {
    try {
      // 获取参数
      BlockPos pos = BlockPosArgument.getLoadedBlockPos(context, "pos");
      int stack = IntegerArgumentType.getInteger(context, "stack");

      // 获取方块实体
      BlockEntity blockEntity = context.getSource().getLevel().getBlockEntity(pos);

      GoodsContainer goodsContainer = asGoodsContainer(blockEntity);
      if (goodsContainer == null) {
        context.getSource().sendFailure(Component.translatable("sre.auto.ce0c1ca5a819"));
        return 0;
      }
      var items = goodsContainer.getShops();
      if (stack < 0) {
        context.getSource().sendFailure(Component.literal("Value too small."));
        return 0;
      }
      if (stack >= items.size()) {
        context.getSource().sendFailure(Component.literal("Value too big."));
        return 0;
      }

      // 添加到自动售货机
      boolean result = goodsContainer.removeItemStack(stack);

      // 发送成功消息
      if (result) {
        context.getSource().sendSuccess(() -> Component.translatable("sre.auto.f4c14f648106")
            .append(String.valueOf(stack) + "(")
            .append(items.get(stack).stack().getDisplayName()).append(")")
            .append(Component.translatable("sre.auto.6e54039fee72").append(String.valueOf(pos.toShortString()))),
            true);
      }

      return 1;
    } catch (Exception e) {
      e.printStackTrace();
      context.getSource().sendFailure(Component.translatable("sre.auto.b071a7079adb").append(String.valueOf(e.getMessage())));
      return 0;
    }
  }

  private static int executeLotteryAddPlayer(CommandContext<CommandSourceStack> context) {
    try {
      BlockPos pos = BlockPosArgument.getLoadedBlockPos(context, "pos");
      ServerPlayer player = EntityArgument.getPlayer(context, "player");
      int weight = IntegerArgumentType.getInteger(context, "weight");
      BlockEntity blockEntity = context.getSource().getLevel().getBlockEntity(pos);
      if (!(blockEntity instanceof LotteryMachineBlockEntity lotteryMachine)) {
        context.getSource().sendFailure(Component.translatable("sre.auto.202541ced3e2"));
        return 0;
      }
      ItemStack itemStack = player.getMainHandItem();
      if (itemStack.isEmpty()) {
        context.getSource().sendFailure(Component.translatable("sre.auto.4211d41ce748"));
        return 0;
      }
      addLotteryPrize(context, lotteryMachine, pos, itemStack.copy(), weight);
      return 1;
    } catch (Exception e) {
      e.printStackTrace();
      context.getSource().sendFailure(Component.translatable("sre.auto.6877f5d92b3a").append(String.valueOf(e.getMessage())));
      return 0;
    }
  }

  private static int executeLotteryAddItem(CommandContext<CommandSourceStack> context) {
    try {
      BlockPos pos = BlockPosArgument.getLoadedBlockPos(context, "pos");
      int itemCount = IntegerArgumentType.getInteger(context, "count");
      int weight = IntegerArgumentType.getInteger(context, "weight");
      ItemStack itemStack = ItemArgument.getItem(context, "item").createItemStack(itemCount, true);
      BlockEntity blockEntity = context.getSource().getLevel().getBlockEntity(pos);
      if (!(blockEntity instanceof LotteryMachineBlockEntity lotteryMachine)) {
        context.getSource().sendFailure(Component.translatable("sre.auto.202541ced3e2"));
        return 0;
      }
      if (itemStack.isEmpty()) {
        context.getSource().sendFailure(Component.translatable("sre.auto.07ffccceda77"));
        return 0;
      }
      addLotteryPrize(context, lotteryMachine, pos, itemStack.copy(), weight);
      return 1;
    } catch (Exception e) {
      e.printStackTrace();
      context.getSource().sendFailure(Component.translatable("sre.auto.6877f5d92b3a").append(String.valueOf(e.getMessage())));
      return 0;
    }
  }

  private static void addLotteryPrize(CommandContext<CommandSourceStack> context,
      LotteryMachineBlockEntity lotteryMachine, BlockPos pos, ItemStack itemStack, int weight) {
    ShopEntry shopEntry = new ShopEntry(itemStack.copy(), 0, ShopEntry.Type.TOOL, ShopEntry.Currency.MONEY, weight);
    lotteryMachine.addItem(shopEntry);
    int totalWeight = lotteryMachine.getShops().stream().mapToInt(ShopEntry::weight).sum();
    double chance = totalWeight <= 0 ? 0.0 : (double) shopEntry.weight() * 100.0 / totalWeight;
    context.getSource().sendSuccess(() -> Component.translatable("sre.auto.d0728eaef870")
        .append(itemStack.getDisplayName())
        .append(Component.translatable("sre.auto.e8553e80b888").append(String.valueOf(shopEntry.weight())))
        .append(Component.translatable("sre.auto.0740d96b23a3", chance))
        .append(Component.translatable("sre.auto.6e54039fee72").append(String.valueOf(pos.toShortString()))), true);
  }

  private static ShopEntry.Currency getCurrency(CommandContext<CommandSourceStack> context) {
    try {
      return ShopEntry.Currency.fromSerializedName(StringArgumentType.getString(context, "currency"));
    } catch (IllegalArgumentException ignored) {
      return ShopEntry.Currency.MONEY;
    }
  }

  private static int executeSetCost(CommandContext<CommandSourceStack> context) {
    try {
      BlockPos pos = BlockPosArgument.getLoadedBlockPos(context, "pos");
      int price = IntegerArgumentType.getInteger(context, "price");
      ShopEntry.Currency currency = getCurrency(context);
      BlockEntity blockEntity = context.getSource().getLevel().getBlockEntity(pos);
      if (!(blockEntity instanceof LotteryMachineBlockEntity lotteryMachine)) {
        context.getSource().sendFailure(Component.translatable("sre.auto.202541ced3e2"));
        return 0;
      }
      lotteryMachine.setDrawCost(price, currency);
      context.getSource().sendSuccess(() -> Component.translatable("sre.auto.405ffe8a192b")
          .append(Component.literal(price + " " + currency.serializedName()))
          .append(Component.translatable("sre.auto.6e54039fee72").append(String.valueOf(pos.toShortString()))), true);
      return 1;
    } catch (Exception e) {
      e.printStackTrace();
      context.getSource().sendFailure(Component.translatable("sre.auto.d54cedc96c39").append(String.valueOf(e.getMessage())));
      return 0;
    }
  }

  private static int executeExport(CommandContext<CommandSourceStack> context) {
    try {
      BlockPos pos = BlockPosArgument.getLoadedBlockPos(context, "pos");
      String name = GoodsBindingStorage.sanitize(StringArgumentType.getString(context, "name"));
      if (name == null) {
        context.getSource().sendFailure(Component.translatable("sre.auto.e099f82ebd83"));
        return 0;
      }
      BlockEntity blockEntity = context.getSource().getLevel().getBlockEntity(pos);
      GoodsContainer goodsContainer = asGoodsContainer(blockEntity);
      if (goodsContainer == null) {
        context.getSource().sendFailure(Component.translatable("sre.auto.ce0c1ca5a819"));
        return 0;
      }
      MinecraftServer server = context.getSource().getServer();
      int count = goodsContainer.getShops().size();
      GoodsBindingStorage.write(server, name, goodsContainer.toBindingTag(context.getSource().registryAccess()));
      context.getSource().sendSuccess(() -> Component.translatable("sre.auto.7c82ddd8870a").append(String.valueOf(count)).append(Component.translatable("sre.auto.c3f71b7bceb8"))
          .append(Component.literal(GoodsBindingStorage.DIR_NAME + "/" + name + GoodsBindingStorage.EXTENSION)
              .withStyle(ChatFormatting.GOLD)), true);
      return 1;
    } catch (Exception e) {
      e.printStackTrace();
      context.getSource().sendFailure(Component.translatable("sre.auto.0316cd994bc7").append(String.valueOf(e.getMessage())));
      return 0;
    }
  }

  private static int executeImport(CommandContext<CommandSourceStack> context) {
    try {
      BlockPos pos = BlockPosArgument.getLoadedBlockPos(context, "pos");
      String name = GoodsBindingStorage.sanitize(StringArgumentType.getString(context, "name"));
      if (name == null) {
        context.getSource().sendFailure(Component.translatable("sre.auto.e099f82ebd83"));
        return 0;
      }
      BlockEntity blockEntity = context.getSource().getLevel().getBlockEntity(pos);
      GoodsContainer goodsContainer = asGoodsContainer(blockEntity);
      if (goodsContainer == null) {
        context.getSource().sendFailure(Component.translatable("sre.auto.ce0c1ca5a819"));
        return 0;
      }
      MinecraftServer server = context.getSource().getServer();
      if (!GoodsBindingStorage.exists(server, name)) {
        context.getSource().sendFailure(Component.translatable("sre.auto.6d748e7f7160").append(String.valueOf(GoodsBindingStorage.DIR_NAME)).append("/").append(String.valueOf(name)).append(String.valueOf(GoodsBindingStorage.EXTENSION)));
        return 0;
      }
      goodsContainer.setBoundFile(name);
      int count = goodsContainer.getShops().size();
      context.getSource().sendSuccess(() -> Component.translatable("sre.auto.bc40aa807eef")
          .append(Component.literal(GoodsBindingStorage.DIR_NAME + "/" + name + GoodsBindingStorage.EXTENSION)
              .withStyle(ChatFormatting.GOLD))
          .append(Component.translatable("sre.auto.f2fd74faca41").append(String.valueOf(count)).append(Component.translatable("sre.auto.b39d0cb8c599"))), true);
      return 1;
    } catch (Exception e) {
      e.printStackTrace();
      context.getSource().sendFailure(Component.translatable("sre.auto.2013e15bba60").append(String.valueOf(e.getMessage())));
      return 0;
    }
  }

  private static int executeUnbind(CommandContext<CommandSourceStack> context) {
    try {
      BlockPos pos = BlockPosArgument.getLoadedBlockPos(context, "pos");
      BlockEntity blockEntity = context.getSource().getLevel().getBlockEntity(pos);
      GoodsContainer goodsContainer = asGoodsContainer(blockEntity);
      if (goodsContainer == null) {
        context.getSource().sendFailure(Component.translatable("sre.auto.ce0c1ca5a819"));
        return 0;
      }
      String previous = goodsContainer.getBoundFile();
      if (previous == null) {
        context.getSource().sendFailure(Component.translatable("sre.auto.97e2bad2c208"));
        return 0;
      }
      goodsContainer.setBoundFile(null);
      context.getSource().sendSuccess(() -> Component.translatable("sre.auto.6c034effa970")
          .append(Component.literal(previous + GoodsBindingStorage.EXTENSION).withStyle(ChatFormatting.GOLD))
          .append(Component.translatable("sre.auto.078d2d4645c1")), true);
      return 1;
    } catch (Exception e) {
      e.printStackTrace();
      context.getSource().sendFailure(Component.translatable("sre.auto.f9662e4e0c90").append(String.valueOf(e.getMessage())));
      return 0;
    }
  }

  private static GoodsContainer asGoodsContainer(BlockEntity blockEntity) {
    if (blockEntity instanceof GoodsContainer goodsContainer) {
      return goodsContainer;
    }
    return null;
  }
}
