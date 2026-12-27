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

package org.agmas.noellesroles.init;
import io.wifi.utils.SreI18n;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.RoleSkill;
import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.api.replay.GameReplayUtils;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.*;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import io.wifi.starrailexpress.content.item.CocktailItem;
import io.wifi.starrailexpress.content.item.component.SREWritableBookContent;
import io.wifi.starrailexpress.content.item.component.SREWrittenBookContent;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.SREDataComponentTypes;
import io.wifi.starrailexpress.index.TMMSounds;
import io.wifi.starrailexpress.network.packet.EditNewspaperPacket;
import io.wifi.starrailexpress.util.SREItemUtils;
import io.wifi.starrailexpress.util.ShopEntry;
import io.wifi.starrailexpress.progression.ProgressionDataManager;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.noellesroles.game.motion.Gesture;
import org.agmas.noellesroles.game.motion.SkillMotion;
import net.minecraft.server.network.Filterable;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemCooldowns;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.entity.EntityTypeTest;
import org.agmas.harpymodloader.Harpymodloader;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.harpymodloader.config.HarpyModLoaderConfig;
import org.agmas.noellesroles.ConfigWorldComponent;
import org.agmas.noellesroles.ModDataComponentTypes;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.config.NoellesRolesConfig;
import org.agmas.noellesroles.content.block_entity.LotteryMachineBlockEntity;
import org.agmas.noellesroles.content.block_entity.VendingMachinesBlockEntity;
import org.agmas.noellesroles.content.entity.ThrowingKnifeEntity;
import org.agmas.noellesroles.content.item.ChefFoodItem;
import org.agmas.noellesroles.game.roles.neutral.mushroom_scholar.MushroomScholarRole;
import org.agmas.noellesroles.content.item.StalkerKnifeItem;
import org.agmas.noellesroles.content.item.ThrowingKnife;
import org.agmas.noellesroles.content.item.ZeroOneFiveShootPayload;
import org.agmas.noellesroles.events.OnVendingMachinesBuyItems;
import org.agmas.noellesroles.handler.TouhouHandlers;
import org.agmas.noellesroles.role_data.innocence.BroadcasterRoleData;
import org.agmas.noellesroles.role_data.innocence.ConductorRoleData;
import org.agmas.noellesroles.role_data.innocence.MonitorRoleData;
import org.agmas.noellesroles.role_data.innocence.VoodooRoleData;
import org.agmas.noellesroles.role_data.killer.WarlockRoleData;
import org.agmas.noellesroles.role_data.killer.WizardRoleData;
import org.agmas.noellesroles.role_data.killer.CreeperRoleData;
import org.agmas.noellesroles.role_data.innocence.BuilderRoleData;
import org.agmas.noellesroles.role_data.killer.EmbalmerRoleData;
import org.agmas.noellesroles.role_data.killer.ExecutionerRoleData;
import org.agmas.noellesroles.role_data.killer.InsaneKillerRoleData;
import org.agmas.noellesroles.role_data.killer.ManipulatorRoleData;
import org.agmas.noellesroles.role_data.neutral.AmonRoleData;
import org.agmas.noellesroles.role_data.neutral.MonokumaRoleData;
import org.agmas.noellesroles.role_data.neutral.MorticianBodyMakerRoleData;
import org.agmas.noellesroles.role_data.neutral.PelicanRoleData;
import org.agmas.noellesroles.role_data.killer.MorphlingRoleData;
import org.agmas.noellesroles.role_data.killer.NinjaRoleData;
import org.agmas.noellesroles.role_data.killer.ShadowFalconRoleData;
import org.agmas.noellesroles.role_data.killer.SilencerRoleData;
import org.agmas.noellesroles.role_data.killer.SkincrawlerRoleData;
import org.agmas.noellesroles.role_data.killer.PartyRoleData;
import org.agmas.noellesroles.role_data.killer.StalkerRoleData;
import org.agmas.noellesroles.role_data.killer.SwapperRoleData;
import org.agmas.noellesroles.role_data.killer.YouluRoleData;
import org.agmas.noellesroles.role_data.neutral.VultureRoleData;
import org.agmas.noellesroles.role_data.innocence.PilotRoleData;
import org.agmas.noellesroles.role_data.innocence.MediumRoleData;
import org.agmas.noellesroles.role_data.killer.ImitatorRoleData;
import org.agmas.noellesroles.packet.*;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role.bouns.BounsRoles;
import org.agmas.noellesroles.role.bouns.roles.ProgrammerRole;
import org.agmas.noellesroles.role.touhou.THRedHouseRoles;
import org.agmas.noellesroles.utils.AnatmanAsatyaCorpseGuard;
import org.agmas.noellesroles.utils.ReplayEventLog;
import org.agmas.noellesroles.utils.RoleUtils;
import org.agmas.noellesroles.voice.HeliumBuzzPlayerComponent;
import pro.fazeclan.river.stupid_express.constants.SEModifiers;
import pro.fazeclan.river.stupid_express.modifier.split_personality.cca.SplitPersonalityComponent;

import java.util.*;
import java.util.function.Predicate;

public class ModPacketsReciever {
  private static ServerPlayer resolveActor(ServerPlayNetworking.Context context) {
    return SplitPersonalityComponent.resolveBodyActor(context.player());
  }

  public static void registerPackets() {
    ServerPlayNetworking.registerGlobalReceiver(org.agmas.noellesroles.packet.IdentityScannerRequestC2SPacket.ID,
        (payload, context) -> context.server().execute(() ->
            org.agmas.noellesroles.game.scanner.IdentityScannerService.handleRequest(
                resolveActor(context), payload.pos(), payload.scan())));
    ServerPlayNetworking.registerGlobalReceiver(DirectorSelectActorC2SPacket.ID,
        (payload, context) -> context.server().execute(() ->
            org.agmas.noellesroles.game.roles.neutral.director.DirectorRole.selectLeadActor(
                resolveActor(context), payload.targetUuid())));
    ServerPlayNetworking.registerGlobalReceiver(org.agmas.noellesroles.packet.StockActionC2SPacket.ID,
        (payload, context) -> context.server().execute(() ->
            org.agmas.noellesroles.game.roles.neutral.investor.InvestorRole.handleStockAction(
                resolveActor(context), payload.action(), payload.market())));
    ServerPlayNetworking.registerGlobalReceiver(org.agmas.noellesroles.packet.CloneDoctorActionC2SPacket.ID,
        (payload, context) -> context.server().execute(() ->
            org.agmas.noellesroles.game.roles.killer.clone_doctor.CloneDoctorRole.handleAction(
                resolveActor(context), payload.target(), payload.returnToSelf())));
    ServerPlayNetworking.registerGlobalReceiver(PurpleMonsterEventC2SPacket.ID, (payload, context) ->
        context.server().execute(() -> org.agmas.noellesroles.role.bouns.roles.PurpleMonsterRole
            .handleAction(resolveActor(context), payload)));
    ServerPlayNetworking.registerGlobalReceiver(LoanContractSubmitC2SPacket.ID, (payload, context) ->
        context.server().execute(() ->
            org.agmas.noellesroles.game.roles.neutral.lender.LenderRoleHandler.submit(
                    resolveActor(context), payload.lender(), payload.amount())));
    ServerPlayNetworking.registerGlobalReceiver(InsuranceSubmitC2SPacket.ID, (payload, context) ->
        context.server().execute(() ->
            org.agmas.noellesroles.game.roles.innocence.insurance.InsuranceRoleHandler.submit(
                    resolveActor(context), payload.hand(), payload.reason())));

    // 幽露：自由摄像机位置上报（服务端按最大距离校验后保存）
    ServerPlayNetworking.registerGlobalReceiver(YouluCamPosC2SPacket.ID, (payload, context) -> {
      context.server().execute(() -> {
        ServerPlayer player = resolveActor(context);
        var gameWorld = io.wifi.starrailexpress.cca.SREGameWorldComponent.KEY.get(player.level());
        if (!gameWorld.isRunning() || !gameWorld.isRole(player, ModRoles.YOULU)) {
          return;
        }
        YouluRoleData rd = RoleData.getNullable(YouluRoleData.class, player);
        if (rd != null)
          rd.reportCamPos(player, payload.pos());
      });
    });

    // 幽露：ESC 取消自由摄像机（不生成球烟、不进冷却）
    ServerPlayNetworking.registerGlobalReceiver(YouluFreeCamCancelC2SPacket.ID, (payload, context) -> {
      context.server().execute(() -> {
        ServerPlayer player = resolveActor(context);
        var gameWorld = io.wifi.starrailexpress.cca.SREGameWorldComponent.KEY.get(player.level());
        if (!gameWorld.isRunning() || !gameWorld.isRole(player, ModRoles.YOULU)) {
          return;
        }
        YouluRoleData rd = RoleData.getNullable(YouluRoleData.class, player);
        if (rd != null)
          rd.cancelFreeCam(player);
      });
    });

    ServerPlayNetworking.registerGlobalReceiver(VendingMachinesBuyC2SPacket.TYPE, (payload, context) -> {
      context.server().execute(() -> {
        try {
          ServerPlayer player = resolveActor(context);
          ServerLevel serverLevel = player.serverLevel();
          BlockEntity blockEntity = serverLevel.getBlockEntity(payload.blockPos());
          if (blockEntity instanceof VendingMachinesBlockEntity vendingMachinesBlockEntity) {
            List<ShopEntry> shops = vendingMachinesBlockEntity.getShops();
            Optional<ShopEntry> selectedEntry = Optional.empty();
            if (payload.slot() >= 0 && payload.slot() < shops.size()) {
              selectedEntry = Optional.of(shops.get(payload.slot()));
            }
            if (selectedEntry.isEmpty()) {
              selectedEntry = shops.stream()
                  .filter(a -> BuiltInRegistries.ITEM.getKey(a.stack().getItem()).toString().equals(payload.item()))
                  .findFirst();
            }
            selectedEntry.ifPresent(entry -> {
              if (!entry.hasEnoughCurrency(player)) {
                String messageKey = entry.currency() == ShopEntry.Currency.MINIGAME_TOKEN
                    ? "noellesroles.not_enough_minigame_token"
                    : "noellesroles.not_enough_money";
                player.displayClientMessage(Component.translatable(messageKey)
                    .withStyle(ChatFormatting.RED), true);
                ServerPlayNetworking.send(player,
                    new VendingBuyMessageCallBackS2CPacket(messageKey));
                player.connection.send(new ClientboundSoundPacket(
                    BuiltInRegistries.SOUND_EVENT.wrapAsHolder(TMMSounds.UI_SHOP_BUY_FAIL),
                    SoundSource.PLAYERS, player.getX(), player.getY(), player.getZ(), 1.0F,
                    0.9F + player.getRandom().nextFloat() * 0.2F, player.getRandom().nextLong()));
                player.connection.send(new ClientboundSoundPacket(
                    BuiltInRegistries.SOUND_EVENT.wrapAsHolder(TMMSounds.UI_SHOP_BUY),
                    SoundSource.PLAYERS, player.getX(), player.getY(), player.getZ(), 1.0F,
                    0.9F + player.getRandom().nextFloat() * 0.2F, player.getRandom().nextLong()));
                SRE.REPLAY_MANAGER.recordStoreBuy(player.getUUID(),
                    BuiltInRegistries.ITEM.getKey(entry.stack().getItem()),
                    entry.stack().getCount(), entry.price());
                return;
              } else {
                if (OnVendingMachinesBuyItems.EVENT.invoker().allowBuy(player, entry)) {
                  if (entry.onBuy(player)) {
                    // 金币账本：售货机购物记一笔「售货机支出」（必须在扣款之前登记，供兜底认领）
                    if (entry.currency() == ShopEntry.Currency.MONEY) {
                      org.agmas.noellesroles.game.economy.MoneyFlow.recordExpense(player,
                          org.agmas.noellesroles.game.economy.MoneyFlow.ExpenseType.VENDING,
                          entry.price(), null);
                    }
                    entry.spendCurrency(player);
                    String vendingItemId = BuiltInRegistries.ITEM.getKey(entry.stack().getItem()).toString();
                    ProgressionDataManager.onVendingBuy(player, vendingItemId);
                    ProgressionDataManager.onCurrencySpent(player, entry.currency(), entry.price());
                    // MVP 购物评分：售货机购买同样按消耗的货币折算。
                    io.wifi.starrailexpress.settlement.MvpScoreTracker
                        .recordSpend(player.getUUID(), entry.currency(), entry.price());
                    player.displayClientMessage(Component.translatable("noellesroles.bought_item")
                        .withStyle(ChatFormatting.GREEN), true);
                    ServerPlayNetworking.send(player,
                        new VendingBuyMessageCallBackS2CPacket("noellesroles.bought_item"));
                    player.connection.send(new ClientboundSoundPacket(
                        BuiltInRegistries.SOUND_EVENT.wrapAsHolder(TMMSounds.UI_SHOP_BUY),
                        SoundSource.PLAYERS, player.getX(), player.getY(), player.getZ(), 1.0F,
                        0.9F + player.getRandom().nextFloat() * 0.2F,
                        player.getRandom().nextLong()));
                    SRE.REPLAY_MANAGER.recordStoreBuy(player.getUUID(),
                        BuiltInRegistries.ITEM.getKey(entry.stack().getItem()),
                        entry.stack().getCount(), entry.price());
                    org.agmas.noellesroles.role_data.neutral.LinFamilyRoleData
                        .markMachinePurchased(player);

                  } else {
                    player.displayClientMessage(Component.translatable("noellesroles.cant_buy_item")
                        .withStyle(ChatFormatting.RED), true);
                    ServerPlayNetworking.send(player,
                        new VendingBuyMessageCallBackS2CPacket("noellesroles.cant_buy_item"));
                    player.connection.send(new ClientboundSoundPacket(
                        BuiltInRegistries.SOUND_EVENT.wrapAsHolder(TMMSounds.UI_SHOP_BUY_FAIL),
                        SoundSource.PLAYERS, player.getX(), player.getY(), player.getZ(), 1.0F,
                        0.9F + player.getRandom().nextFloat() * 0.2F,
                        player.getRandom().nextLong()));

                  }
                } else {
                  player.displayClientMessage(Component.translatable("noellesroles.cant_buy_item_event")
                      .withStyle(ChatFormatting.RED), true);
                  ServerPlayNetworking.send(player,
                      new VendingBuyMessageCallBackS2CPacket("noellesroles.cant_buy_item_event"));
                  player.connection.send(new ClientboundSoundPacket(
                      BuiltInRegistries.SOUND_EVENT.wrapAsHolder(TMMSounds.UI_SHOP_BUY_FAIL),
                      SoundSource.PLAYERS, player.getX(), player.getY(), player.getZ(), 1.0F,
                      0.9F + player.getRandom().nextFloat() * 0.2F,
                      player.getRandom().nextLong()));
                }

              }

            });
          }
        } catch (Exception e) {
          e.printStackTrace();
        }
      });
    });
    // 抽奖机：处理抽奖请求
    ServerPlayNetworking.registerGlobalReceiver(LotteryMachineDrawC2SPacket.TYPE, (payload, context) -> {
      ServerPlayer player = resolveActor(context);
      BlockPos pos = payload.blockPos();
      BlockEntity be = player.level().getBlockEntity(pos);
      if (!(be instanceof LotteryMachineBlockEntity lottery)) {
        return;
      }
      if (!lottery.hasPrizes()) {
        ServerPlayNetworking.send(player, new LotteryMachineResultS2CPacket(
            pos, false, "noellesroles.lottery.empty", ItemStack.EMPTY));
        return;
      }
      if (!org.agmas.noellesroles.role_data.neutral.LinFamilyRoleData.allowMachinePurchase(player)) {
        ServerPlayNetworking.send(player, new LotteryMachineResultS2CPacket(
            pos, false, "message.noellesroles.lin_family.vending_cooldown", ItemStack.EMPTY));
        return;
      }
      if (!lottery.canAfford(player)) {
        ServerPlayNetworking.send(player, new LotteryMachineResultS2CPacket(
            pos, false, "noellesroles.not_enough_money", ItemStack.EMPTY));
        return;
      }
      lottery.spendDrawCost(player);
      ProgressionDataManager.onLotteryDraw(player);
      ProgressionDataManager.onCurrencySpent(player, lottery.getDrawCurrency(), lottery.getDrawCost());
      Optional<ShopEntry> result = lottery.draw(player.getRandom());
      if (result.isEmpty()) {
        ServerPlayNetworking.send(player, new LotteryMachineResultS2CPacket(
            pos, false, "noellesroles.lottery.empty", ItemStack.EMPTY));
        return;
      }
      ShopEntry entry = result.get();
      ItemStack prize = entry.stack().copy();
      if (org.agmas.noellesroles.role_data.neutral.LinFamilyRoleData.isLinFamily(player)) {
        org.agmas.noellesroles.role_data.neutral.LinFamilyRoleData.givePurchasedItem(player, prize);
      } else if (!player.getInventory().add(prize)) {
        player.drop(prize, false);
      }
      org.agmas.noellesroles.role_data.neutral.LinFamilyRoleData.markMachinePurchased(player);
      ServerPlayNetworking.send(player, new LotteryMachineResultS2CPacket(
          pos, true, "noellesroles.lottery.won", prize));
      player.connection.send(new ClientboundSoundPacket(
          BuiltInRegistries.SOUND_EVENT.wrapAsHolder(SoundEvents.PLAYER_LEVELUP),
          SoundSource.PLAYERS, player.getX(), player.getY(), player.getZ(), 1.0F, 1.2F,
          player.getRandom().nextLong()));
    });
    ServerPlayNetworking.registerGlobalReceiver(RhythmGameResultC2SPacket.ID, (payload, context) -> {
      TouhouHandlers.handleMystiaResult(resolveActor(context), payload.score());
    });
    ServerPlayNetworking.registerGlobalReceiver(ProblemSetEventC2SPacket.ID, (payload, context) -> {
      ServerPlayer player = resolveActor(context);
      if (player.hasEffect(ModEffects.SAFE_TIME))// 安全时间
        return;
      boolean isForced = payload.forced();
      var mainHandItem = player.getMainHandItem();
      var offHandItem = player.getOffhandItem();
      if (mainHandItem.is(FunnyItems.PROBLEM_SET)) {
        mainHandItem.shrink(1);
      } else {
        if (offHandItem.is(FunnyItems.PROBLEM_SET)) {
          offHandItem.shrink(1);
        }
      }
      var gameWorldComponent = SREGameWorldComponent.KEY.get(player.level());

      if (payload.success()) {
        var psc = SREPlayerShopComponent.KEY.get(player);
        if (isForced) {
          player.displayClientMessage(
              Component.translatable("mathproblem.noellesroles.success").withStyle(ChatFormatting.GREEN), true);
          // 没奖励，太抠门了。
        } else {
          if (gameWorldComponent.isRole(player, THRedHouseRoles.BAKA)) {
            player.displayClientMessage(
                Component.translatable("message.baka.problem_set.success").withStyle(ChatFormatting.GREEN), true);
            psc.addToBalance(200);
          } else {
            player.displayClientMessage(
                Component.translatable("message.baka.not_baka.problem_set.success").withStyle(ChatFormatting.GREEN),
                true);
            psc.addToBalance(100);
          }
        }
      } else {
        if (gameWorldComponent.isRole(player, THRedHouseRoles.BAKA)) {
          player.displayClientMessage(
              Component.translatable("message.baka.problem_set.failed").withStyle(ChatFormatting.YELLOW), true);
          var pmc = SREPlayerMoodComponent.KEY.get(player);
          pmc.setMood(pmc.getMood() * 0.3f);
          return;
        }
        if (!gameWorldComponent.isRunning())
          return;
        if (isForced) {
          player.displayClientMessage(
              Component.translatable("message.exampler.problem_set.failed").withStyle(ChatFormatting.YELLOW),
              true);
          // 如果是小镇做题家给的则杀死玩家
          // 获取所有小镇做题家，给所有小镇做题家同时增加能量
          List<ServerPlayer> allExamplers = player.level().players().stream()
              .filter(p -> p instanceof ServerPlayer && gameWorldComponent.isRole(p, ModRoles.EXAMPLER))
              .map(p -> (ServerPlayer) p)
              .toList();
          ServerPlayer firstKiller = allExamplers.isEmpty() ? null : allExamplers.getFirst();
          for (ServerPlayer killer : allExamplers) {
            var abpc = SREAbilityPlayerComponent.KEY.get(killer);
            abpc.status++;
            // Noellesroles.LOGGER.info("Increase 1");
            if (abpc.status >= 3) {
              if (RoleUtils.insertStackInFreeSlot(killer, ModItems.ExamplerPsychoItemStack.copy())) {
                killer.displayClientMessage(
                    Component.translatable("message.exampler.get_test_psycho").withStyle(ChatFormatting.GOLD),
                    true);
                abpc.status -= 3;
              }
            }
            abpc.sync();
          }
          if (GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(player)) {
            var psc = SREPlayerShopComponent.KEY.get(player);
            if (psc.balance >= 100) {
              psc.addToBalance(-100);
              player.displayClientMessage(
                  Component.translatable("message.exampler.xiaozai", 100).withStyle(ChatFormatting.GREEN,
                      ChatFormatting.BOLD),
                  true);
            } else {
              GameUtils.killPlayer(player, true, firstKiller, Noellesroles.id("fail_exam"));
            }
          }
        } else {
          player.displayClientMessage(
              Component.translatable("message.baka.not_baka.problem_set.failed").withStyle(ChatFormatting.YELLOW),
              true);
          // 如果是baka给的则杀死玩家
          if (GameUtils.isPlayerAliveAndSurvival(player)) {
            GameUtils.killPlayer(player, true, null, Noellesroles.id("baka"));
          }
        }
        // player.displayClientMessage(Component.literal("Failed"), true);
      }
    });
    ServerPlayNetworking.registerGlobalReceiver(ChefCookC2SPacket.ID, (payload, context) -> {
      final var player = resolveActor(context);
      if (SREItemUtils.countItem(player, ModPacketsReciever::isChefCookableFood) < 1
          || SREItemUtils.countItem(player, ModItems.FOOD_STUFF) < 2) {
        player.displayClientMessage(Component.translatable("screen.noellesroles.chef.not_enough_food_stuff")
            .withStyle(ChatFormatting.RED), true);
        return;
      }
      shrinkMatchingItems(player, ModPacketsReciever::isChefCookableFood, 1);
      shrinkMatchingItems(player, foodStuff -> foodStuff.is(ModItems.FOOD_STUFF), 2);
      var cooked_food = ModItems.COOKED_FOOD.getDefaultInstance();
      cooked_food.set(ModDataComponentTypes.COOKED, ModDataComponentTypes.cookedFood(payload.cookInfo()));
      ChefFoodItem.randomModel(cooked_food);
      RoleUtils.insertStackInFreeSlot(player, cooked_food);
    });
    ServerPlayNetworking.registerGlobalReceiver(ChefTrayInteractC2SPacket.ID, (payload, context) -> {
        context.server().execute(() ->
                org.agmas.noellesroles.game.roles.neutral.chef.ChefTrayManager.onRightClick(resolveActor(context), payload.pos()));
    });
    ServerPlayNetworking.registerGlobalReceiver(MushroomCultivationC2SPacket.ID, (payload, context) ->
            context.server().execute(() -> MushroomScholarRole.handleCultivationResult(resolveActor(context), payload.pours())));
    ServerPlayNetworking.registerGlobalReceiver(MushroomScholarSkillC2SPacket.ID, (payload, context) ->
            context.server().execute(() -> {
              ServerPlayer player = resolveActor(context);
              SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
              if (!gameWorld.isRole(player, ModRoles.MUSHROOM_SCHOLAR)
                      || !GameUtils.isPlayerAliveAndSurvival(player)) return;
              var data = RoleData.getNullable(
                      org.agmas.noellesroles.role_data.neutral.MushroomScholarRoleData.class, player);
              if (data == null) return;
              if (payload.toggle()) data.toggleSkill();
              else data.useSelectedSkill(player);
            }));
    ServerPlayNetworking.registerGlobalReceiver(ModPackets.MORPH_PACKET, (payload, context) -> {
      ServerPlayer actor = resolveActor(context);
      if (actor.hasEffect(ModEffects.SAFE_TIME))// 安全时间
        return;
      SREGameWorldComponent gameWorldComponent = (SREGameWorldComponent) SREGameWorldComponent.KEY
          .get(actor.level());
      SREAbilityPlayerComponent abilityPlayerComponent = (SREAbilityPlayerComponent) SREAbilityPlayerComponent.KEY
          .get(actor);

      if (payload.player() == null)
        return;
      if (actor.level().getPlayerByUUID(payload.player()) == null)
        return;

      if (gameWorldComponent.isRole(actor, ModRoles.VOODOO)
          || gameWorldComponent.isRole(actor, BounsRoles.LENGXIAO)) {
        // 巫毒/冷霄使用共享技能冷却。
        if (abilityPlayerComponent.cooldown > 0)
          return;
        abilityPlayerComponent.cooldown = 15 * 20;
        abilityPlayerComponent.sync();
        RoleData.getOptional(VoodooRoleData.class, actor)
            .ifPresent(d -> d.setTarget(payload.player()));

        // 回放记录：巫毒师/冷笑绑定玩家
        SRE.REPLAY_MANAGER.recordCustomEvent(
            Component.translatable("replay.event.voodoo.bind",
                GameReplayUtils.getReplayPlayerDisplayText(actor, true),
                GameReplayUtils.getReplayPlayerDisplayText(actor.level().getPlayerByUUID(payload.player()),
                    true)));

      }
      if (gameWorldComponent.isRole(actor, ModRoles.DIVINER)) {
        // 占卜家：把选中的玩家写入 DivinerRoleData（选人不占用任何冷却）
        RoleData.getOptional(org.agmas.noellesroles.role_data.innocence.DivinerRoleData.class,
            actor)
            .ifPresent(d -> d.setTarget(payload.player()));
      }
      if (gameWorldComponent.isRole(actor, ModRoles.MORPHLING)) {
        MorphlingRoleData morphlingPlayerComponent = RoleData.getNullable(MorphlingRoleData.class, actor);
        // 变形使用自身独立冷却（morphTicks，负值表示冷却中），不受举刀假人共享技能冷却影响。
        if (morphlingPlayerComponent == null || morphlingPlayerComponent.getMorphTicks() != 0)
          return;
        morphlingPlayerComponent.startMorph(payload.player());
      }
    });
    // newspaperHandler
    ServerPlayNetworking.registerGlobalReceiver(EditNewspaperPacket.ID, (payload, context) -> {
      var player = resolveActor(context);
      var mainHandItem = player.getMainHandItem();
      if (mainHandItem.is(ModItems.NEWSPAPER)) {
        var titOpt = payload.title();
        if (titOpt.isPresent()) {
          var list = new ArrayList<Filterable<Component>>();
          for (var p : payload.pages()) {
            list.add(Filterable.passThrough(Component.literal(p)));
          }
          String title = titOpt.get();
          if (title.length() >= SREWrittenBookContent.TITLE_MAX_LENGTH) {
            title = title.substring(0, SREWrittenBookContent.TITLE_MAX_LENGTH);
          }
          String shortTitle = title;
          if (shortTitle.length() >= 10) {
            shortTitle = shortTitle.substring(0, 8) + "...";
          }
          mainHandItem.set(SREDataComponentTypes.WRITTEN_BOOK_CONTENT,
              new SREWrittenBookContent(Filterable.passThrough(title), player.getScoreboardName(), list, true));
          mainHandItem.set(DataComponents.ITEM_NAME,
              Component.translatable("item.noellesroles.newspaper.name",
                  Component.translatable("item.noellesroles.newspaper.title.warp", shortTitle)
                      .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC)));

          if (mainHandItem.has(SREDataComponentTypes.WRITABLE_BOOK_CONTENT)) {
            mainHandItem.remove(SREDataComponentTypes.WRITABLE_BOOK_CONTENT);
          }
        } else {
          var list = new ArrayList<Filterable<String>>();
          for (var p : payload.pages()) {
            list.add(Filterable.passThrough(p));
          }
          mainHandItem.set(DataComponents.ITEM_NAME,
              Component.translatable("item.noellesroles.newspaper.draft",
                  Component.translatable("item.noellesroles.newspaper.draft.warp", player.getName()).withStyle(
                      ChatFormatting.ITALIC, ChatFormatting.GRAY)));
          mainHandItem.set(SREDataComponentTypes.WRITABLE_BOOK_CONTENT, new SREWritableBookContent(list));
        }
      }
    });
    // 静语者技能数据包处理
    ServerPlayNetworking.registerGlobalReceiver(SilencerC2SPacket.ID, (payload, context) -> {
      ServerPlayer actor = resolveActor(context);
      if (actor.hasEffect(ModEffects.SAFE_TIME))
        return;
      SREGameWorldComponent gameWorldComponent = (SREGameWorldComponent) SREGameWorldComponent.KEY
          .get(actor.level());
      if (payload.targetPlayer() == null)
        return;
      if (actor.level().getPlayerByUUID(payload.targetPlayer()) == null)
        return;
      if (gameWorldComponent.isRole(actor, ModRoles.SILENCER)) {
        RoleData.getOptional(SilencerRoleData.class, actor)
            .ifPresent(silencer -> {
              if (silencer.startSkill(payload.targetPlayer())) SkillMotion.play(actor, Gesture.CURSE);
            });
      }
    });

    // 静语者帮助数据包处理（其他玩家右键静语者目标）
    ServerPlayNetworking.registerGlobalReceiver(SilencerHelpC2SPacket.ID, (payload, context) -> {
      ServerPlayer helper = resolveActor(context);
      ServerPlayer targetPlayer = helper.level().getServer().getPlayerList()
          .getPlayer(payload.targetPlayer());
      if (targetPlayer == null)
        return;
      if (!GameUtils.isPlayerAliveAndSurvival(helper))
        return;
      if (!GameUtils.isPlayerAliveAndSurvival(targetPlayer))
        return;
      // Find the silencer who has targetPlayer as their target
      targetPlayer.level().players().forEach(p -> {
        if (p instanceof ServerPlayer sp && GameUtils.isPlayerAliveAndSurvival(sp)) {
          SREGameWorldComponent gw = SREGameWorldComponent.KEY.get(sp.level());
          if (gw.isRole(sp, ModRoles.SILENCER)) {
            RoleData.getOptional(SilencerRoleData.class, sp).ifPresent(sc -> {
              if (sc.phase == 2 && targetPlayer.getUUID().equals(sc.targetUUID)) {
                sc.helpTarget();
                // 提示帮助者
                helper.displayClientMessage(
                    Component.translatable("message.noellesroles.silencer.help_success"),
                    true);
              }
            });
          }
        }
      });
    });

    ServerPlayNetworking.registerGlobalReceiver(NinjaAbilityC2SPacket.ID, (payload, context) -> {
      ServerPlayer actor = resolveActor(context);
      if (RoleSkill.blockForSpectator(actor))
        return;
      if (RoleData.getOptional(NinjaRoleData.class, actor)
          .map(NinjaRoleData::useAbility).orElse(false)) {
        SkillMotion.play(actor, Gesture.GUARD);
        ConfigWorldComponent.onPlayerUsedSkill(actor);
      }
    });
    // 巫师“盔甲护身”：在背包选择玩家后赋予护盾
    ServerPlayNetworking.registerGlobalReceiver(org.agmas.noellesroles.packet.WizardShieldC2SPacket.ID,
        (payload, context) -> {
          ServerPlayer actor = resolveActor(context);
          if (actor.hasEffect(ModEffects.SAFE_TIME))
            return;
          SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(actor.level());
          if (payload.player() == null)
            return;
          if (!gameWorldComponent.isRole(actor, ModRoles.WIZARD))
            return;
          var wizard = RoleData.getNullable(WizardRoleData.class, actor);
          if (wizard == null || wizard.selectedSpell != WizardRoleData.Spell.ARMOR)
            return;
          var target = actor.level().getPlayerByUUID(payload.player());
          if (target instanceof ServerPlayer stp) {
            wizard.grantShieldTo(actor, stp);
          }
        });

    // Wizard数据包处理
    ServerPlayNetworking.registerGlobalReceiver(WizardSwitchSpellC2SPacket.ID, (payload, context) -> {
      ServerPlayer player = resolveActor(context);
      if (player.hasEffect(ModEffects.SAFE_TIME))
        return;
      if (RoleSkill.blockForSpectator(player, false))
        return;
      SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(player.level());
      if (!gameWorldComponent.isSkillAvailable)
        return;
      if (!gameWorldComponent.isRole(player, ModRoles.WIZARD))
        return;
      RoleData.getOptional(WizardRoleData.class, player).ifPresent(WizardRoleData::cycleSpell);
    });

    ServerPlayNetworking.registerGlobalReceiver(ModPackets.MANIPULATOR_PACKET, (payload, context) -> {
      ServerPlayer actor = resolveActor(context);
      if (actor.hasEffect(ModEffects.SAFE_TIME))// 安全时间
        return;
      SREGameWorldComponent gameWorldComponent = (SREGameWorldComponent) SREGameWorldComponent.KEY
          .get(actor.level());
      SREAbilityPlayerComponent abilityPlayerComponent = (SREAbilityPlayerComponent) SREAbilityPlayerComponent.KEY
          .get(actor);

      if (payload.player() == null)
        return;
      if (abilityPlayerComponent.cooldown > 0)
        return;
      if (actor.level().getPlayerByUUID(payload.player()) == null)
        return;

      if (gameWorldComponent.isRole(actor, ModRoles.MANIPULATOR)) {
        // 获取操纵师组件并设置目标；校验（标记/距离/事件）与冷却由 setTarget 内部处理
        ManipulatorRoleData manipulatorPlayerComponent = RoleData
            .getNullable(ManipulatorRoleData.class, actor);
        if (manipulatorPlayerComponent != null) {
          manipulatorPlayerComponent.setTarget(payload.player());
        }
      }
    });

    // 咒术师·领域展开：背包点选一名已被诅咒且存活的目标，对其展开领域（校验/冷却由组件内部处理）
    // 展开领域会批量 setBlock / teleportTo / 改动静态领域表，必须切回服务端主线程执行。
    ServerPlayNetworking.registerGlobalReceiver(
        org.agmas.noellesroles.packet.WarlockDomainC2SPacket.ID, (payload, context) -> {
          context.server().execute(() -> {
            ServerPlayer actor = resolveActor(context);
            if (actor.hasEffect(ModEffects.SAFE_TIME))
              return;
            if (payload.target() == null)
              return;
            SREGameWorldComponent gameWorldComponent = (SREGameWorldComponent) SREGameWorldComponent.KEY
                .get(actor.level());
            if (gameWorldComponent.isRole(actor, ModRoles.WARLOCK)) {
              RoleData.getOptional(WarlockRoleData.class, actor)
                  .ifPresent(d -> d.tryOpenDomainOn(payload.target()));
            }
          });
        });

    // 船长舱门调度：选择目标房间门或取消
    ServerPlayNetworking.registerGlobalReceiver(ConductorSelectDoorC2SPacket.ID, (payload, context) -> {
      context.server().execute(() -> {
        ServerPlayer actor = resolveActor(context);
        SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(actor.level());
        if (!gameWorldComponent.isRole(actor, ModRoles.CONDUCTOR)) {
          return;
        }
        ConductorRoleData data = RoleData.getNullable(ConductorRoleData.class, actor);
        if (data != null) {
          data.selectDestination(payload.pos());
        }
      });
    });

    // 返魂义警「反生」：房间与阵营选择由服务端再次校验
    ServerPlayNetworking.registerGlobalReceiver(
        org.agmas.noellesroles.packet.ReturnVigilanteRebirthC2SPacket.ID, (payload, context) -> {
          context.server().execute(() -> {
            if (!(context.player() instanceof ServerPlayer player)) return;
            SREGameWorldComponent game = SREGameWorldComponent.KEY.get(player.level());
            if (!game.isRole(player, ModRoles.RETURN_VIGILANTE)) return;
            org.agmas.noellesroles.game.roles.vigilante.returnvigilante.ReturnVigilanteRole
                .handleChoice(player, payload);
          });
        });

    // 返魂义警「附魂」：接收器只做薄转发，职业 / 目标校验都在 handlePossessChoice 内
    ServerPlayNetworking.registerGlobalReceiver(
        org.agmas.noellesroles.packet.ReturnVigilantePossessC2SPacket.ID, (payload, context) -> {
          context.server().execute(() -> {
            if (!(context.player() instanceof ServerPlayer player)) return;
            org.agmas.noellesroles.game.roles.vigilante.returnvigilante.ReturnVigilanteRole
                .handlePossessChoice(player, payload);
          });
        });

    // 阿蒙背包点选玩家包：附身到点选的成熟宿主身上（进入附身）。校验由 setPossessTarget 内部处理。
    ServerPlayNetworking.registerGlobalReceiver(ModPackets.AMON_SELECT_TARGET_PACKET, (payload, context) -> {
      ServerPlayer actor = resolveActor(context);
      if (actor.hasEffect(ModEffects.SAFE_TIME))// 安全时间
        return;
      if (payload.player() == null)
        return;
      SREGameWorldComponent gameWorldComponent = (SREGameWorldComponent) SREGameWorldComponent.KEY
          .get(actor.level());
      if (gameWorldComponent.isRole(actor, ModRoles.AMON)) {
        AmonRoleData amonData = RoleData.getNullable(AmonRoleData.class, actor);
        if (amonData != null) {
          amonData.setPossessTarget(payload.player());
        }
      }
    });

    // 远程附身/共用身体移动输入包：驱动被操控目标移动，或请求结束操控
    ServerPlayNetworking.registerGlobalReceiver(
        org.agmas.noellesroles.packet.ManipulatorControlInputC2SPacket.ID, (payload, context) -> {
          ServerPlayer sender = context.player();
          if (payload.stop()) {
            ManipulatorRoleData manipulatorPlayerComponent = RoleData
                .getNullable(ManipulatorRoleData.class, sender);
            if (manipulatorPlayerComponent != null && manipulatorPlayerComponent.isControlling
                && manipulatorPlayerComponent.target != null) {
              manipulatorPlayerComponent.stopControl(false);
            }
            return;
          }
          ServerPlayer targetPlayer = org.agmas.noellesroles.game.roles.killer.manipulator.InControlCCA
              .resolveControlledHost(sender);
          if (targetPlayer == null) {
            return;
          }
          var inControlCCA = org.agmas.noellesroles.game.roles.killer.manipulator.InControlCCA.KEY.get(targetPlayer);
          if (!inControlCCA.isControlledBy(sender.getUUID())) {
            return;
          }
          inControlCCA.applyControlInput(payload.movementBits(), payload.yaw(), payload.pitch(), payload.selectedSlot());
        });

    // 远程操控离散即时动作包：点击/按键边沿即刻转发给宿主体执行
    ServerPlayNetworking.registerGlobalReceiver(
        org.agmas.noellesroles.packet.RemoteControlActionC2SPacket.ID, (payload, context) -> {
          ServerPlayer sender = context.player();
          ServerPlayer targetPlayer = org.agmas.noellesroles.game.roles.killer.manipulator.InControlCCA
              .resolveControlledHost(sender);
          if (targetPlayer == null) {
            return;
          }
          var inControlCCA = org.agmas.noellesroles.game.roles.killer.manipulator.InControlCCA.KEY.get(targetPlayer);
          if (!inControlCCA.isControlledBy(sender.getUUID())) {
            return;
          }
          inControlCCA.handleRemoteAction(targetPlayer, payload);
        });

    // 金属怪钢卷形态输入包：薄转发到职业类（切回服务端线程再访问世界与 RoleData）
    ServerPlayNetworking.registerGlobalReceiver(
        org.agmas.noellesroles.packet.SteelCoilInputC2SPacket.ID, (payload, context) -> context.server()
            .execute(() -> org.agmas.noellesroles.game.roles.neutral.metal_monster.MetalMonsterRole
                .onInput(context.player(), payload.movementBits(), payload.yaw())));

    // 童子军攀爬请求：薄转发到职业类做二次校验与状态维护
    ServerPlayNetworking.registerGlobalReceiver(
        org.agmas.noellesroles.packet.ScoutClimbC2SPacket.ID, (payload, context) -> context.server()
            .execute(() -> org.agmas.noellesroles.role.bouns.roles.ScoutRole.handleClimbPacket(
                context.player(), payload.start(), payload.normal())));

    // 操纵师附身期间：以目标身份释放目标自身技能（冷却记在目标身上）
    ServerPlayNetworking.registerGlobalReceiver(
        org.agmas.noellesroles.packet.ManipulatorAbilityC2SPacket.ID, (payload, context) -> {
          ManipulatorRoleData manipulatorPlayerComponent = RoleData
              .getNullable(ManipulatorRoleData.class, context.player());
          if (manipulatorPlayerComponent == null || !manipulatorPlayerComponent.isControlling
              || manipulatorPlayerComponent.target == null)
            return;
          var targetPlayer = context.player().level().getPlayerByUUID(manipulatorPlayerComponent.target);
          if (!(targetPlayer instanceof net.minecraft.server.level.ServerPlayer targetServerPlayer))
            return;
          var inControlCCA = org.agmas.noellesroles.game.roles.killer.manipulator.InControlCCA.KEY.get(targetPlayer);
          if (!context.player().getUUID().equals(inControlCCA.controller))
            return;
          RoleSkill.beginUseIgnoreSkillBannedEffects(targetServerPlayer);
        });

    ServerPlayNetworking.registerGlobalReceiver(TryThrowItemPacket.ID, (payload, context) -> {
      final var player = resolveActor(context);
      if (player.isSpectator())
        return;
      if (player.hasEffect(ModEffects.SAFE_TIME))// 安全时间
        return;
      ItemStack mainHandItem = player.getMainHandItem();
      if (org.agmas.noellesroles.game.roles.innocence.decree.DecreeService.blocksUse(player, mainHandItem)) return;
      if (org.agmas.noellesroles.role_data.killer.SpellbreakerRoleData.blocksRoleItem(player, mainHandItem)) return;
      if (org.agmas.noellesroles.content.item.TomatoItem.tryThrow(player)) {
        return;
      }
      if (mainHandItem.getItem() instanceof ThrowingKnife tk) {
        // 飞刀（throwing_knife）按 Q 扔出不再进入冷却：否则时停时将无法扔出多个飞刀
        // 注意：下面 shrink(1) 之后手上的物品就没了，凡是「扔出去的是不是飞刀」的判断都得在这之前取好，
        // 否则生存模式下音效会永远判不上（以前就是这样静音的）。
        boolean isThrowingKnife = mainHandItem.is(ModItems.THROWING_KNIFE);
        ItemCooldowns cooldowns1 = player.getCooldowns();
        if (!isThrowingKnife) {
          Map<Item, ItemCooldowns.CooldownInstance> cooldowns = cooldowns1.cooldowns;
          if (GameUtils.isPlayerAliveAndSurvival(player) && cooldowns1.isOnCooldown(tk)
              && cooldowns.get(tk).endTime - cooldowns1.tickCount <= 20)
            return;
        }
        if (!player.isCreative())
          mainHandItem.shrink(1);
        if (!isThrowingKnife && !cooldowns1.isOnCooldown(tk)) {
          cooldowns1.addCooldown(tk, 20);
        }
        ThrowingKnifeEntity entity = new ThrowingKnifeEntity(ModEntities.THROWING_KNIFE, player, player.level(),
            tk.getDefaultInstance());

        entity.setPos(player.getEyePosition().add(0, 0, 0));
        entity.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0f, 1.3f, 1.0f);
        entity.setOwner(player);
        player.level().addFreshEntity(entity);
        player.swing(InteractionHand.MAIN_HAND);
        ServerLevel serverLevel = player.serverLevel();
        if (isThrowingKnife) {
          serverLevel.players().forEach(p -> {
            serverLevel.playSound(p, entity.getX(), entity.getY(), entity.getZ(), SoundEvents.TRIDENT_THROW,
                SoundSource.PLAYERS, 1.0f, 1.0f);
          });
        }
      }
      if (player.getMainHandItem().getItem() instanceof StalkerKnifeItem) {
        if (SREGameWorldComponent.KEY.get(player.level()).isRole(player.getUUID(), ModRoles.STALKER)) {
          StalkerRoleData stalkerPlayerComponent = RoleData.getNullable(StalkerRoleData.class, player);
          if (stalkerPlayerComponent != null && stalkerPlayerComponent.tryStartNormalDash()) {
            SkillMotion.play(player, Gesture.DASH);
            ConfigWorldComponent.onPlayerUsedSkill(player);
          }
        }
      }
      // 阴阳剑Q键突进
      if (player.getMainHandItem()
          .getItem() instanceof org.agmas.noellesroles.game.roles.neutral.monokuma.YinYangSwordItem) {
        if (SREGameWorldComponent.KEY.get(player.level()).isRole(player.getUUID(), ModRoles.MONOKUMA)) {
          var comp = RoleData.getNullable(MonokumaRoleData.class, player);
          if (comp != null && comp.phase == 2) {
            org.agmas.noellesroles.game.roles.neutral.monokuma.YinYangSwordItem.performDashAttack(player);
          }
        }
      }
    });
    ServerPlayNetworking.registerGlobalReceiver(ModPackets.VULTURE_PACKET, (payload, context) -> {
      final var player = resolveActor(context);
      SREGameWorldComponent gameWorldComponent = (SREGameWorldComponent) SREGameWorldComponent.KEY
          .get(player.level());
      if (player.hasEffect(ModEffects.SAFE_TIME))// 安全时间
        return;
      if (!gameWorldComponent.isSkillAvailable) {
        player.displayClientMessage(
            Component.translatable("message.tip.skill_disabled").withStyle(ChatFormatting.RED), true);
        return;
      }
      SREAbilityPlayerComponent abilityPlayerComponent = (SREAbilityPlayerComponent) SREAbilityPlayerComponent.KEY
          .get(player);

      if (gameWorldComponent.isRole(player, ModRoles.VULTURE)
          && GameUtils.isPlayerAliveAndSurvival(player)) {
        if (abilityPlayerComponent.cooldown > 0)
          return;
        abilityPlayerComponent.sync();
        List<PlayerBodyEntity> playerBodyEntities = player.level().getEntities(
            EntityTypeTest.forExactClass(PlayerBodyEntity.class), player.getBoundingBox().inflate(10),
            (playerBodyEntity -> {
              return playerBodyEntity.getUUID().equals(payload.playerBody());
            }));
        if (!playerBodyEntities.isEmpty()) {
          PlayerBodyEntity vultureTarget = playerBodyEntities.getFirst();
          // 待复活尸体（如无我/无妄的搭档仍存活时）不允许被食用
          if (AnatmanAsatyaCorpseGuard.denyInteraction(vultureTarget, player))
            return;
          PlayerBodyEntityComponent bodyDeathReasonComponent = PlayerBodyEntityComponent.KEY
              .get(vultureTarget);
          if (!bodyDeathReasonComponent.vultured) {
            abilityPlayerComponent.cooldown = GameConstants.getInTicks(0,
                NoellesRolesConfig.HANDLER.instance().vultureEatCooldown);
            VultureRoleData vulturePlayerComponent = RoleData.getNullable(VultureRoleData.class, player);
            if (vulturePlayerComponent != null) {
              vulturePlayerComponent.bodiesEaten++;
              SkillMotion.play(player, Gesture.DEVOUR);
              vulturePlayerComponent.sync();
              player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 2));
              if (vulturePlayerComponent.bodiesEaten >= vulturePlayerComponent.bodiesRequired) {
                ArrayList<SRERole> shuffledKillerRoles = new ArrayList<>(Noellesroles.getEnableKillerRoles());
                shuffledKillerRoles.removeIf(role -> role.identifier().equals(ModRoles.EXECUTIONER_ID)
                    || role.identifier().equals(ModRoles.POISONER_ID)
                    || role.identifier().equals(ModRoles.WATER_GHOST_ID)
                    || role.identifier().equals(ModRoles.DIO_ID)
                    || Harpymodloader.VANNILA_ROLES.contains(role) || !role.canUseKiller()
                    || HarpyModLoaderConfig.HANDLER.instance().getDisabled()
                        .contains(role.identifier().getPath()));
                if (shuffledKillerRoles.isEmpty())
                  shuffledKillerRoles.add(TMMRoles.KILLER);
                Collections.shuffle(shuffledKillerRoles);

                SREPlayerShopComponent playerShopComponent = (SREPlayerShopComponent) SREPlayerShopComponent.KEY
                    .get(player);
                // 保存变成杀手之前的金币数量
                int originalBalance = playerShopComponent.balance;
                final var first = shuffledKillerRoles.getFirst();
                // gameWorldComponent.addRole(player, first);
                // ModdedRoleAssigned.EVENT.invoker().assignModdedRole(player,
                // first);
                RoleUtils.changeRole(player, first);
                // 继承变成杀手之前的40%金币 + 150 金币
                playerShopComponent.setBalance((int) ((float) originalBalance * 0.4));
                playerShopComponent.addToBalance(150);

                // 播放全场音效
                player.level().playSound(null, player.blockPosition(),
                    SoundEvents.HOGLIN_CONVERTED_TO_ZOMBIFIED,
                    SoundSource.MASTER, 2.0F, 1.0F);

                RoleUtils.sendWelcomeAnnouncement(player);
              }
            }

            bodyDeathReasonComponent.vultured = true;
            bodyDeathReasonComponent.sync();
          }
        }

      }
    });
    ServerPlayNetworking.registerGlobalReceiver(ModPackets.SWAP_PACKET, (payload, context) -> {
      ServerPlayer actor = resolveActor(context);
      SREGameWorldComponent gameWorldComponent = (SREGameWorldComponent) SREGameWorldComponent.KEY
          .get(actor.level());
      if (actor.hasEffect(ModEffects.SAFE_TIME))// 安全时间
        return;
      if (gameWorldComponent.isRole(actor, ModRoles.SWAPPER)) {
        SREAbilityPlayerComponent abilityPlayerComponent = SREAbilityPlayerComponent.KEY
            .get(actor);
        if (!abilityPlayerComponent.canUseAbility())
          return;

        if (payload.player() != null && payload.player2() != null) {
          if (actor.level().getPlayerByUUID(payload.player()) != null &&
              actor.level().getPlayerByUUID(payload.player2()) != null) {

            var swapperData = RoleData.getOptional(SwapperRoleData.class, actor);
            if (swapperData.isPresent() && !swapperData.get().isSwapping) {
              swapperData.get().startSwap(payload.player(), payload.player2());
            }
          }
        }
      }
    });

    ServerPlayNetworking.registerGlobalReceiver(ModPackets.EXECUTIONER_SELECT_TARGET_PACKET,
        (payload, context) -> {
          // 检查是否启用了手动选择目标功能
          if (!NoellesRolesConfig.HANDLER.instance().executionerCanSelectTarget) {
            return; // 如果未启用，则忽略该数据包
          }
          ServerPlayer actor = resolveActor(context);
          SREGameWorldComponent gameWorldComponent = (SREGameWorldComponent) SREGameWorldComponent.KEY
              .get(actor.level());
          if (gameWorldComponent.isRole(actor, ModRoles.EXECUTIONER)) {
            ExecutionerRoleData executionerPlayerComponent = RoleData.getNullable(ExecutionerRoleData.class,
                actor);
            if (executionerPlayerComponent == null || executionerPlayerComponent.targetSelected)
              return;

            if (payload.target() != null) {
              Player targetPlayer = actor.level().getPlayerByUUID(payload.target());
              if (targetPlayer != null && GameUtils.isPlayerAliveAndSurvival(targetPlayer)) {
                // 与选目标界面同一口径：被阵营修饰符标记纳入杀手阵营的玩家（如迷途船长）不能当目标
                if (!ExecutionerRoleData.judgeRole(actor.level(), targetPlayer)) {
                  executionerPlayerComponent.setTarget(payload.target());
                } else {
                  actor.displayClientMessage(
                      Component.translatable("message.error.executioner.invalid_target"), true);
                }
              } else {
                actor.displayClientMessage(
                    Component.translatable("message.error.executioner.target_not_found"), true);
              }
            }
          }
        });
    ServerPlayNetworking.registerGlobalReceiver(GamblerSelectRoleC2SPacket.ID,
        new GamblerSelectRoleC2SPacket.Receiver());

    // 程序员：终端界面提交的指令。这里只做薄转发，校验/解析/执行全在 ProgrammerRole 里
    ServerPlayNetworking.registerGlobalReceiver(TerminalCommandC2SPacket.ID,
        (payload, context) ->
          context.server().execute(() ->
            ProgrammerRole.executeTerminalCommand(resolveActor(context), payload.command())));

    ServerPlayNetworking.registerGlobalReceiver(PriestChantC2SPacket.ID,
        (payload, context) ->
          context.server().execute(() ->
            org.agmas.noellesroles.game.roles.neutral.priest.PriestRole.submitLyric(
                resolveActor(context), payload.text())));

    ServerPlayNetworking.registerGlobalReceiver(org.agmas.noellesroles.packet.BroadcasterC2SPacket.ID,
        (payload, context) -> {
          ServerPlayer actor = resolveActor(context);
          if (actor.hasEffect(ModEffects.SKILL_BANED)
              || actor.hasEffect(ModEffects.SKILL_FREEZED)) {
            return;
          }
          SREAbilityPlayerComponent abilityPlayerComponent = SREAbilityPlayerComponent.KEY
              .get(actor);
          SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(actor.level());
          SREPlayerShopComponent playerShopComponent = SREPlayerShopComponent.KEY.get(actor);
          if (!GameUtils.isPlayerAliveAndSurvival(actor)) {
            actor.displayClientMessage(
                Component.translatable("message.noellesroles.fuck_death_send"),
                true);
            return;
          }

          // 模仿者使用广播员能力
          if (gameWorldComponent.isRole(actor, ModRoles.IMITATOR)) {
            var imitComp = RoleData.getNullable(ImitatorRoleData.class, actor);
            if (imitComp != null && !payload.onlySave()) {
              imitComp.useMessageAbility(actor, payload.message());
            }
            return;
          }

          if (gameWorldComponent.isRole(actor, ModRoles.BROADCASTER)) {
            var comp = RoleData.getOptional(BroadcasterRoleData.class, actor);
            final String originalMessage = payload.message();
            String message = originalMessage;
            boolean onlySave = payload.onlySave();
            if (onlySave) {
              comp.ifPresent(d -> d.setStoredStr(originalMessage));
              return;
            }
            if (playerShopComponent.balance < 50) {
              actor.displayClientMessage(
                  Component.translatable("message.noellesroles.insufficient_funds"),
                  true);
              comp.ifPresent(d -> d.setStoredStr(originalMessage));
              actor.connection.send(new ClientboundSoundPacket(
                  BuiltInRegistries.SOUND_EVENT.wrapAsHolder(TMMSounds.UI_SHOP_BUY_FAIL),
                  SoundSource.PLAYERS, actor.getX(), actor.getY(), actor.getZ(), 1.0F,
                  0.9F + actor.getRandom().nextFloat() * 0.2F, actor.getRandom().nextLong()));
              return;
            }
            if (message.length() > 256) {
              message = message.substring(0, 256);
            }
            comp.ifPresent(d -> d.setStoredStr(""));
            playerShopComponent.balance -= 50;
            playerShopComponent.sync();

            // 记录广播员发送的消息
            SkillMotion.play(actor, Gesture.SHOUT);
            Noellesroles.LOGGER.info("[Broadcaster] {} sent broadcast: {}", actor.getName().getString(),
                message);

            for (ServerPlayer player : Objects.requireNonNull(actor.getServer())
                .getPlayerList().getPlayers()) {
              org.agmas.noellesroles.packet.BroadcastMessageS2CPacket packet = new org.agmas.noellesroles.packet.BroadcastMessageS2CPacket(
                  Component.translatable("message.noellesroles.broadcaster.general",
                      Component.literal(message).withStyle(ChatFormatting.WHITE))
                      .withStyle(ChatFormatting.GREEN));
              net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(player, packet);
            }
            abilityPlayerComponent.cooldown = 0;
            abilityPlayerComponent.sync();
          }
        });

    ServerPlayNetworking.registerGlobalReceiver(ModPackets.ABILITY_PACKET, (payload, context) -> {
      ServerPlayer actor = resolveActor(context);
      if (org.agmas.noellesroles.game.fake_steve.FakeSteveDirector.handleAbilityInput(actor)) return;
      if (actor.hasEffect(ModEffects.SAFE_TIME))// 安全时间
        return;
      RoleSkill.beginUseShifted(actor);
    });
    ServerPlayNetworking.registerGlobalReceiver(UnifiedSkillInputC2SPacket.ID, (payload, context) -> {
      ServerPlayer actor = resolveActor(context);
      if (org.agmas.noellesroles.game.fake_steve.FakeSteveDirector.isReplaced(actor)
              && org.agmas.noellesroles.game.fake_steve.FakeSteveDirector.ownsBody(actor)) {
        if (payload.phase() == RoleSkill.Phase.PRESS) {
          org.agmas.noellesroles.game.fake_steve.FakeSteveDirector.handleAbilityInput(actor);
        }
        return;
      }
      if (actor.hasEffect(ModEffects.SAFE_TIME)) {
        return;
      }
      RoleSkill.beginUse(actor, payload.target(), payload.slot(), payload.phase(), payload.forceShifted());
    });
    ServerPlayNetworking.registerGlobalReceiver(UnifiedSkillSelectC2SPacket.ID, (payload, context) -> {
      ServerPlayer actor = resolveActor(context);
      if (!org.agmas.noellesroles.game.fake_steve.FakeSteveDirector.isReplaced(actor)
              || !org.agmas.noellesroles.game.fake_steve.FakeSteveDirector.ownsBody(actor)) {
        RoleSkill.selectSkill(actor, payload.slot());
      }
    });
    // 中控员：监控页面按技能键发射激光（薄转发到职业类）
    ServerPlayNetworking.registerGlobalReceiver(
        org.agmas.noellesroles.packet.CentralControlLaserC2SPacket.ID,
        (payload, context) -> context.server().execute(() ->
            org.agmas.noellesroles.game.roles.innocence.central_control.CentralControlRole
                .fireLaser(resolveActor(context), payload.cameraPos(), payload.lookYaw(), payload.lookPitch())));
    // 中控员：监控画面拖动鼠标时同步镜头方向（红外线扫描仪跟着视角照亮）
    ServerPlayNetworking.registerGlobalReceiver(
        org.agmas.noellesroles.packet.CameraViewLookC2SPacket.ID,
        (payload, context) -> context.server().execute(() ->
            org.agmas.noellesroles.game.roles.innocence.central_control.CentralControlRole
                .updateViewerLook(resolveActor(context), payload.cameraPos(), payload.lookYaw(), payload.lookPitch())));
    // 记者终端：观察关系 + 摄像头盔佩戴者的第一人称视角（薄转发到状态类）
    ServerPlayNetworking.registerGlobalReceiver(
        org.agmas.noellesroles.packet.ReporterTerminalWatchC2SPacket.ID,
        (payload, context) -> context.server().execute(() ->
            io.wifi.starrailexpress.network.ReporterTerminalServerState.onWatchRequest(
                context.player(), payload.watching(), payload.targetId())));
    ServerPlayNetworking.registerGlobalReceiver(
        org.agmas.noellesroles.packet.CameraHelmetLookC2SPacket.ID,
        (payload, context) -> context.server().execute(() ->
            io.wifi.starrailexpress.network.ReporterTerminalServerState.onLookReport(
                context.player(), payload.yaw(), payload.pitch())));
    ServerPlayNetworking.registerGlobalReceiver(AbilityWithTargetC2SPacket.ID, (payload, context) -> {
      ServerPlayer actor = resolveActor(context);
      if (org.agmas.noellesroles.game.fake_steve.FakeSteveDirector.handleAbilityInput(actor)) return;
      RoleSkill.beginUseShiftedWithTarget(actor, payload.target());
    });
    ServerPlayNetworking.registerGlobalReceiver(ModPackets.INSANE_KILLER_ABILITY_PACKET, (payload, context) -> {
      ServerPlayer player = resolveActor(context);
      if (player.hasEffect(ModEffects.SAFE_TIME))// 安全时间
        return;
      if (RoleSkill.blockForSpectator(player))
        return;
      var gameWorldComponent = SREGameWorldComponent.KEY.get(player.level());
      if (!gameWorldComponent.isSkillAvailable) {
        player.displayClientMessage(
            Component.translatable("message.tip.skill_disabled").withStyle(ChatFormatting.RED), true);
        return;
      }
      RoleSkill.beforeUse(player, ModRoles.INSANE_KILLER);
      InsaneKillerRoleData component = RoleData.getNullable(InsaneKillerRoleData.class, player);

      // 检查冷却
      if (component != null) {
        if (component.cooldown > 0 && !component.isActive)
          return;

        component.toggleAbility();
        if (component.isActive) SkillMotion.play(player, Gesture.ROAR);
        component.sync();
      }
      RoleSkill.afterUse(player, ModRoles.INSANE_KILLER);
    });
    ServerPlayNetworking.registerGlobalReceiver(RecorderC2SPacket.TYPE, RecorderC2SPacket::handle);
    ServerPlayNetworking.registerGlobalReceiver(MercenaryContractSignC2SPacket.TYPE,
        MercenaryContractSignC2SPacket::handle);

    // 消防斧攻击包处理
    ServerPlayNetworking.registerGlobalReceiver(FireAxeStabPayload.ID, (payload, context) -> {
      ServerPlayer player = resolveActor(context);
      if (player.hasEffect(ModEffects.SAFE_TIME))// 安全时间
        return;
      var stabbed = player.serverLevel().getEntity(payload.target());
      io.wifi.starrailexpress.traindummy.TrainDummyEntity dummyTarget = stabbed instanceof io.wifi.starrailexpress.traindummy.TrainDummyEntity dummy
          && dummy.canReceiveHits() ? dummy : null;
      ServerPlayer target = stabbed instanceof ServerPlayer playerTarget ? playerTarget : null;
      if (target == null && dummyTarget == null)
        return;
      if (stabbed.distanceTo(player) > 3.0)
        return;

      if (dummyTarget == null && !GameUtils.isPlayerAliveAndSurvival(target)) {
        player.displayClientMessage(
            Component.translatable("item.noellesroles.fire_axe.target_dead")
                .withStyle(ChatFormatting.RED),
            true);
        return;
      }

      // 获取玩家手中的消防斧
      var stack = player.getMainHandItem();
      if (!stack.is(ModItems.FIRE_AXE)) {
        return;
      }

      // 击杀需要剩余耐久至少3点（与客户端举起条件一致，防止改包绕过）
      if (!org.agmas.noellesroles.content.item.FireAxeItem.canKill(stack)) {
          player.displayClientMessage(
              Component.translatable("item.noellesroles.fire_axe.not_full_durability")
                  .withStyle(ChatFormatting.RED),
              true);
          return;
      }

      // 检查冷却
      if (player.getCooldowns().isOnCooldown(ModItems.FIRE_AXE)) {
        player.displayClientMessage(
            Component.translatable("item.noellesroles.fire_axe.on_cooldown")
                .withStyle(ChatFormatting.RED),
            true);
        return;
      }

      // 消耗耐久（一次击杀消耗3点）
      if (!player.isCreative()) {
        stack.hurtAndBreak(org.agmas.noellesroles.content.item.FireAxeItem.KILL_DURABILITY_COST,
            player, net.minecraft.world.entity.EquipmentSlot.MAINHAND);
      }

      // 添加冷却
      if (!player.isCreative()) {
        player.getCooldowns().addCooldown(ModItems.FIRE_AXE, 60 * 20); // 60秒冷却
      }

      if (dummyTarget != null) {
        io.wifi.starrailexpress.traindummy.TrainDummyCombat.applyLethal(dummyTarget, player,
            org.agmas.noellesroles.content.item.FireAxeItem.DEATH_REASON_FIRE_AXE);
        dummyTarget.playSound(TMMSounds.ITEM_KNIFE_STAB, 1.0f, 1.0f);
      } else {
        GameUtils.killPlayer(target, true, player, org.agmas.noellesroles.content.item.FireAxeItem.DEATH_REASON_FIRE_AXE);
        target.playSound(TMMSounds.ITEM_KNIFE_STAB, 1.0f, 1.0f);
      }
      player.swing(InteractionHand.MAIN_HAND);

      // 回放记录
      if (SRE.REPLAY_MANAGER != null) {
        SRE.REPLAY_MANAGER.recordItemUse(player.getUUID(),
            net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(ModItems.FIRE_AXE));
      }
    });

    ServerPlayNetworking.registerGlobalReceiver(ModPackets.MONITOR_MARK_PACKET, (payload, context) -> {
      ServerPlayer actor = resolveActor(context);
      if (actor.hasEffect(ModEffects.SAFE_TIME))// 安全时间
        return;
      if (actor.hasEffect(ModEffects.SKILL_BANED) || actor.hasEffect(ModEffects.SKILL_FREEZED)) {
        return;
      }
      SREGameWorldComponent gameWorldComponent = (SREGameWorldComponent) SREGameWorldComponent.KEY
          .get(actor.level());
      if (gameWorldComponent.isRole(actor, ModRoles.MONITOR)) {
        var monitorData = RoleData.getOptional(MonitorRoleData.class, actor);

        // 检查冷却
        if (monitorData.isPresent() && monitorData.get().canUseAbility()) {
          if (payload.target() != null) {
            Player targetPlayer = actor.level().getPlayerByUUID(payload.target());
            if (targetPlayer != null && GameUtils.isPlayerAliveAndSurvival(targetPlayer)) {
              // 标记目标
              monitorData.get().markTarget(payload.target());

              // 发送成功消息
              actor.displayClientMessage(
                  Component
                      .translatable("message.noellesroles.monitor.marked",
                          targetPlayer.getName().getString())
                      .withStyle(ChatFormatting.AQUA),
                  true);
            } else {
              actor.displayClientMessage(
                  Component.translatable("message.noellesroles.monitor.target_not_found"), true);
            }
          }
        } else {
          // 冷却中
          actor.displayClientMessage(
              Component.translatable("message.noellesroles.monitor.cooldown",
                  String.format("%.1f", monitorData.map(MonitorRoleData::getCooldownSeconds).orElse(0f))),
              true);
        }
      }
    });
    ServerPlayNetworking.registerGlobalReceiver(ModPackets.WATER_GHOST_SKILL_PACKET,
        (payload, context) -> {
          ServerPlayer actor = resolveActor(context);
          if (actor.hasEffect(ModEffects.SAFE_TIME))// 安全时间
            return;
          if (actor.hasEffect(ModEffects.SKILL_BANED)
              || actor.hasEffect(ModEffects.SKILL_FREEZED)) {
            return;
          }
          org.agmas.noellesroles.packet.WaterGhostUseSkillC2SPacket.handle(payload, context);
        });

    // 苦力怕技能包处理
    ServerPlayNetworking.registerGlobalReceiver(org.agmas.noellesroles.RicesRoleRhapsody.CREEPER_ABILITY_PACKET,
        (payload, context) -> {
          ServerPlayer player = resolveActor(context);
          if (player.hasEffect(ModEffects.SAFE_TIME))// 安全时间
            return;
          if (RoleSkill.blockForSpectator(player))
            return;
          SREGameWorldComponent gameWorldComponent = (SREGameWorldComponent) SREGameWorldComponent.KEY
              .get(player.level());

          if (!gameWorldComponent.isSkillAvailable) {
            player.displayClientMessage(
                Component.translatable("message.tip.skill_disabled").withStyle(ChatFormatting.RED), true);
            return;
          }

          if (gameWorldComponent.isRole(player, BounsRoles.CREEPER)) {
            if (RoleData.getOptional(CreeperRoleData.class, player)
                .map(CreeperRoleData::ignite).orElse(false)) {
              SkillMotion.play(player, Gesture.BRACE);
              ConfigWorldComponent.onPlayerUsedSkill(player);
            }
          }
        });

    // 交换者 G 键瞬移交换技能：与正前方目标交换位置
    ServerPlayNetworking.registerGlobalReceiver(org.agmas.noellesroles.packet.SwapperFrontSwapC2SPacket.ID,
        (payload, context) -> {
          ServerPlayer player = resolveActor(context);
          if (player.hasEffect(ModEffects.SAFE_TIME))
            return;
          if (RoleSkill.blockForSpectator(player))
            return;
          SREGameWorldComponent gameWorldComponent = (SREGameWorldComponent) SREGameWorldComponent.KEY
              .get(player.level());
          if (!gameWorldComponent.isSkillAvailable) {
            player.displayClientMessage(
                Component.translatable("message.tip.skill_disabled").withStyle(ChatFormatting.RED), true);
            return;
          }
          if (gameWorldComponent.isRole(player, ModRoles.SWAPPER)) {
            RoleData.getOptional(SwapperRoleData.class, player).ifPresent(swapper -> swapper.frontSwap(player));
          }
        });

    // 影隼技能包处理
    ServerPlayNetworking.registerGlobalReceiver(org.agmas.noellesroles.RicesRoleRhapsody.SHADOW_FALCON_ABILITY_PACKET,
        (payload, context) -> {
          ServerPlayer player = resolveActor(context);
          if (player.hasEffect(ModEffects.SAFE_TIME))
            return;
          if (RoleSkill.blockForSpectator(player))
            return;
          SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(player.level());

          if (!gameWorldComponent.isSkillAvailable) {
            player.displayClientMessage(
                Component.translatable("message.tip.skill_disabled").withStyle(ChatFormatting.RED), true);
            return;
          }

          if (gameWorldComponent.isRole(player, ModRoles.SHADOW_FALCON)) {
            var shadowFalconData = RoleData.getOptional(ShadowFalconRoleData.class, player);
            // 蹲下优先脱下喷气背包和鞘翅，无条件优先执行
            if (player.isShiftKeyDown()) {
              shadowFalconData.ifPresent(ShadowFalconRoleData::removeJetpack);
              return;
            }
            // 使用技能
            if (shadowFalconData.map(ShadowFalconRoleData::useAbility).orElse(false)) {
              SkillMotion.play(player, Gesture.LEAP);
              ConfigWorldComponent.onPlayerUsedSkill(player);
            }
          }
        });

    // 飞行员/影隼脱下喷气背包包处理
    ServerPlayNetworking.registerGlobalReceiver(org.agmas.noellesroles.RicesRoleRhapsody.PILOT_REMOVE_JETPACK_PACKET,
        (payload, context) -> {
          ServerPlayer player = resolveActor(context);
          if (player.hasEffect(ModEffects.SAFE_TIME))
            return;
          SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(player.level());

          if (gameWorldComponent.isRole(player, ModRoles.PILOT)) {
            RoleData.getOptional(PilotRoleData.class, player).ifPresent(PilotRoleData::removeJetpack);
          } else if (gameWorldComponent.isRole(player, ModRoles.SHADOW_FALCON)) {
            RoleData.getOptional(ShadowFalconRoleData.class, player).ifPresent(ShadowFalconRoleData::removeJetpack);
          }
        });

    // 派对狂技能包处理
    ServerPlayNetworking.registerGlobalReceiver(PartyKillerC2SPacket.TYPE,
        (payload, context) -> {
          ServerPlayer player = resolveActor(context);
          if (player.hasEffect(ModEffects.SAFE_TIME))
            return;

          if (player.hasEffect(ModEffects.SKILL_BANED)
              || player.hasEffect(ModEffects.SKILL_FREEZED)) {
            return;
          }
          SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(player.level());

          if (!gameWorldComponent.isSkillAvailable) {
            player.displayClientMessage(
                Component.translatable("message.tip.skill_disabled").withStyle(ChatFormatting.RED), true);
            return;
          }

          if (gameWorldComponent.isRole(player, ModRoles.PARTY_KILLER)) {
            if (payload.targetPlayer() == null) {
              player.displayClientMessage(
                  Component.translatable("message.noellesroles.party.no_target"), true);
              return;
            }
            Player target = player.level().getPlayerByUUID(payload.targetPlayer());
            if (target == null || !GameUtils.isPlayerAliveAndSurvival(target)) {
              player.displayClientMessage(
                  Component.translatable("message.noellesroles.party.target_not_found"), true);
              return;
            }

            // 检查冷却
            SREAbilityPlayerComponent ability = SREAbilityPlayerComponent.KEY.get(player);
            if (!ability.canUseAbility()) {
              player.displayClientMessage(Component.translatable("sre.auto.05bb488b7398"), true);
              return;
            }

            // 设置冷却 35秒
            ability.setCooldown(35 * 20);
            ability.sync();

            // 获取基于开局玩家数计算的阈值（已在游戏开始时初始化）
            PartyRoleData pc = RoleData.getNullable(PartyRoleData.class, player);
            if (pc == null)
              return;
            int threshold = pc.getThreshold();

            // 为目标设置氦气变声（4分钟 = 240秒 = 4800 ticks）
            HeliumBuzzPlayerComponent buzz = HeliumBuzzPlayerComponent.KEY.get(target);
            buzz.apply(4 * 60 * 20, 1); // 4分钟，强度1

            // 记录到组件
            pc.addAffectedTarget(target.getUUID());
            pc.schedulePartySound(6 * 20); // 6秒后从当前位置播放
            SkillMotion.play(player, Gesture.THROW);
            pc.sync();

            // 回放记录：派对狂对玩家使用氦气变声
            SRE.REPLAY_MANAGER.recordCustomEvent(
                Component.translatable("replay.event.party.helium_voice",
                    GameReplayUtils.getReplayPlayerDisplayText(player, true),
                    GameReplayUtils.getReplayPlayerDisplayText(target, true)));

            // 检查是否达到触发阈值
            if (pc.getCount() >= threshold) {
              PartyRoleData.triggerPartyTime((ServerLevel) player.level(), player);
              pc.clearCount(); // 只清零自己的计数
            }
          }
        });

    // ==================== 鹈鹕技能网络包处理 ====================
    ServerPlayNetworking.registerGlobalReceiver(PelicanEatC2SPacket.ID,
        (payload, context) -> {
          ServerPlayer player = resolveActor(context);
          if (player.isSpectator())
            return;

          if (player.hasEffect(ModEffects.SKILL_BANED)
              || player.hasEffect(ModEffects.SKILL_FREEZED)) {
            return;
          }
          SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(player.level());
          if (!gameWorldComponent.isSkillAvailable) {
            player.displayClientMessage(
                Component.translatable("message.tip.skill_disabled").withStyle(ChatFormatting.RED), true);
            return;
          }
          if (!gameWorldComponent.isRole(player, ModRoles.PELICAN))
            return;
          PelicanRoleData comp = RoleData.getNullable(PelicanRoleData.class, player);
          if (comp == null) {
            return;
          }
          // 蹲下释放，否则对鼠标准星目标吞噬
          if (player.isShiftKeyDown()) {
            comp.releaseLast();
          } else {
            // 寻找2.15格内有视线的最近存活玩家
            ServerPlayer target = null;
            double closest = 2.15D * 2.15D;
            for (ServerPlayer p : player.serverLevel()
                .getPlayers(p -> p != player && GameUtils.isPlayerAliveAndSurvival(p))) {
              double dist = player.distanceToSqr(p);
              if (dist < closest && player.hasLineOfSight(p)) {
                closest = dist;
                target = p;
              }
            }
            if (target != null) {
              if (comp.tryEat(target)) SkillMotion.play(player, Gesture.DEVOUR);
            } else {
              player.displayClientMessage(
                  Component.translatable("message.noellesroles.pelican.no_target").withStyle(ChatFormatting.RED), true);
            }
          }
        });

    // ==================== 愚者网络包处理 ====================

    // V键祷告/加入会议
    ServerPlayNetworking.registerGlobalReceiver(
        org.agmas.noellesroles.game.roles.innocence.fool.FoolPrayerC2SPacket.ID,
        (payload, context) -> {
          ServerPlayer player = resolveActor(context);
          if (player.hasEffect(ModEffects.SAFE_TIME))// 安全时间
            return;
          if (player.hasEffect(ModEffects.SKILL_BANED)
              || player.hasEffect(ModEffects.SKILL_FREEZED)) {
            return;
          }
          SREGameWorldComponent gameWorldComponent = (SREGameWorldComponent) SREGameWorldComponent.KEY
              .get(player.level());

          if (!gameWorldComponent.isSkillAvailable)
            return;

          org.agmas.noellesroles.game.roles.innocence.fool.PrayerHandler.startPrayer(player);
        });

    // 退出塔罗会
    ServerPlayNetworking.registerGlobalReceiver(
        org.agmas.noellesroles.game.roles.innocence.fool.FoolLeaveMeetingC2SPacket.ID,
        (payload, context) -> {
          ServerPlayer player = resolveActor(context);
          org.agmas.noellesroles.game.roles.innocence.fool.TarotAssemblyManager.memberLeaveMeeting(player);
        });

    // 塔罗会投票
    ServerPlayNetworking.registerGlobalReceiver(
        org.agmas.noellesroles.game.roles.innocence.fool.FoolTarotVoteC2SPacket.ID,
        (payload, context) -> {
          ServerPlayer player = resolveActor(context);
          org.agmas.noellesroles.game.roles.innocence.fool.TarotAssemblyManager.submitVote(player, payload.votedFor());
        });

    // 短管霰弹枪装备音效包处理
    ServerPlayNetworking.registerGlobalReceiver(ShortShotgunEquipPayload.ID, (payload, context) -> {
      ServerPlayer player = resolveActor(context);
      if (player.level().isClientSide)
        return;
      // 播放上膛音效，让附近所有玩家都能听到
      player.level().playSound(null, player.blockPosition(), NRSounds.SHOTGUNU_COCK, SoundSource.PLAYERS, 1.0F, 1.0F);
    });

    // 零一五枪射击包处理
    ServerPlayNetworking.registerGlobalReceiver(ZeroOneFiveShootPayload.ID, new ZeroOneFiveShootPayload.Receiver());

    // 建筑师技能包处理
    ServerPlayNetworking.registerGlobalReceiver(org.agmas.noellesroles.RicesRoleRhapsody.BUILDER_ABILITY_PACKET,
        (payload, context) -> {
          ServerPlayer player = resolveActor(context);
          if (player.hasEffect(ModEffects.SAFE_TIME))
            return;
          if (RoleSkill.blockForSpectator(player))
            return;
          SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(player.level());

          if (!gameWorldComponent.isSkillAvailable) {
            player.displayClientMessage(
                Component.translatable("message.tip.skill_disabled").withStyle(ChatFormatting.RED), true);
            return;
          }

          if (gameWorldComponent.isRole(player, ModRoles.BUILDER)) {
            BuilderRoleData builderComponent = RoleData.getNullable(BuilderRoleData.class, player);
            if (builderComponent == null)
              return;

            // 蹲下按技能键切换模式（不受冷却影响）
            if (payload.shiftDown()) {
              builderComponent.switchMode();
              return;
            }

            // 根据当前模式使用技能
            boolean skillUsed;
            if (builderComponent.isBuildMode()) {
              skillUsed = builderComponent.useBuildAbility();
            } else {
              skillUsed = builderComponent.useDemolishAbility();
            }
            if (skillUsed) {
              SkillMotion.play(player, Gesture.BUILD);
              ConfigWorldComponent.onPlayerUsedSkill(player);
            }
          }
        });

    // 葬仪模式切换包处理
    ServerPlayNetworking.registerGlobalReceiver(ModPackets.MORTICIAN_TOGGLE_MODE_PACKET, (payload, context) -> {
      ServerPlayer player = resolveActor(context);
      if (player.hasEffect(ModEffects.SAFE_TIME))
        return;
      SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(player.level());

      if (!gameWorldComponent.isSkillAvailable) {
        return;
      }

      if (gameWorldComponent.isRole(player, ModRoles.MORTICIAN_BODYMAKER)) {
        MorticianBodyMakerRoleData morticianComponent = RoleData.getNullable(MorticianBodyMakerRoleData.class, player);
        if (morticianComponent != null) {
          morticianComponent.toggleMode();
        }
      }
    });

    // 模仿者切换槽位包处理
    ServerPlayNetworking.registerGlobalReceiver(ModPackets.IMITATOR_SWITCH_SLOT_PACKET, (payload, context) -> {
      ServerPlayer player = resolveActor(context);
      if (player.hasEffect(ModEffects.SAFE_TIME))
        return;
      SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(player.level());

      if (!gameWorldComponent.isSkillAvailable) {
        return;
      }

      if (gameWorldComponent.isRole(player, ModRoles.IMITATOR)) {
        var imitatorComponent = RoleData.getNullable(ImitatorRoleData.class, player);
        if (imitatorComponent != null) {
          imitatorComponent.switchSlot();
        }
      }
    });

    // 葬仪造尸包处理
    ServerPlayNetworking.registerGlobalReceiver(ModPackets.MORTICIAN_CREATE_BODY_PACKET, (payload, context) -> {
      ServerPlayer player = resolveActor(context);

      if (player.hasEffect(ModEffects.SKILL_BANED) || player.hasEffect(ModEffects.SKILL_FREEZED)) {
        return;
      }
      SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(player.level());

      if (gameWorldComponent.isRole(player, ModRoles.MORTICIAN_BODYMAKER)) {
        MorticianBodyMakerRoleData morticianComponent = RoleData.getNullable(MorticianBodyMakerRoleData.class, player);
        if (morticianComponent == null)
          return;

        // 安全时间内直接进入造尸冷却（必须在isSkillAvailable判断之前）
        if (player.hasEffect(ModEffects.SAFE_TIME)) {
          morticianComponent.bodyCreationCooldown = MorticianBodyMakerRoleData.BODY_CREATION_COOLDOWN;
          morticianComponent.sync();
          return;
        }

        if (!gameWorldComponent.isSkillAvailable) {
          return;
        }

        // 检查造尸冷却
        if (!morticianComponent.canCreateBody()) {
          player.displayClientMessage(
              Component
                  .translatable("message.noellesroles.mortician_bodymaker.cooldown",
                      (morticianComponent.bodyCreationCooldown + 19) / 20)
                  .withStyle(ChatFormatting.RED),
              true);
          return;
        }

        // 找到目标玩家
        Player targetPlayer = player.level().getPlayerByUUID(payload.targetUuid());
        if (targetPlayer == null || !(targetPlayer instanceof ServerPlayer)) {
          player.displayClientMessage(
              Component.translatable("message.noellesroles.mortician_bodymaker.create_body.target_not_found")
                  .withStyle(ChatFormatting.RED),
              true);
          return;
        }

        // 创建尸体（冷却在createBody内部设置）
        morticianComponent.createBody((ServerPlayer) targetPlayer, payload.deathReason());
      }
    });

    // ==================== 嬉命人网络包 ====================
    ServerPlayNetworking.registerGlobalReceiver(org.agmas.noellesroles.packet.EmbalmerC2SPacket.ID,
        (payload, context) -> {
          ServerPlayer player = resolveActor(context);
          SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
          if (!gameWorld.isSkillAvailable)
            return;
          if (player.hasEffect(ModEffects.SKILL_BANED)
              || player.hasEffect(ModEffects.SKILL_FREEZED)) {
            return;
          }
          if (player.hasEffect(ModEffects.SAFE_TIME))
            return;
          if (!gameWorld.isRole(player, ModRoles.EMBALMER))
            return;
          if (!GameUtils.isPlayerAliveAndSurvival(player))
            return;
          var comp = RoleData.getNullable(EmbalmerRoleData.class, player);
          if (comp == null)
            return;
          // 变身派对的完整实现已抽到 EmbalmerRoleData#triggerMasquerade，供统一技能系统复用
          EmbalmerRoleData.triggerMasquerade(player);
        });

    // 嬉命人·语音互换：背包 Screen 中选中两名玩家后交换两人的语音发声位置
    ServerPlayNetworking.registerGlobalReceiver(org.agmas.noellesroles.packet.EmbalmerVoiceSwapC2SPacket.ID,
        (payload, context) -> {
          ServerPlayer player = resolveActor(context);
          SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
          if (!gameWorld.isSkillAvailable)
            return;
          if (player.hasEffect(ModEffects.SAFE_TIME))
            return;
          if (player.hasEffect(ModEffects.SKILL_BANED) || player.hasEffect(ModEffects.SKILL_FREEZED))
            return;
          if (!gameWorld.isRole(player, ModRoles.EMBALMER))
            return;
          if (!GameUtils.isPlayerAliveAndSurvival(player))
            return;
          var comp = RoleData.getNullable(EmbalmerRoleData.class, player);
          if (comp == null)
            return;
          if (comp.voiceSwapCooldown > 0) {
            player.displayClientMessage(
                Component
                    .translatable("message.noellesroles.embalmer.voice_swap.cooldown",
                        (comp.voiceSwapCooldown + 19) / 20)
                    .withStyle(ChatFormatting.RED),
                true);
            return;
          }

          ServerPlayer first = player.getServer().getPlayerList().getPlayer(payload.player());
          ServerPlayer second = player.getServer().getPlayerList().getPlayer(payload.player2());
          if (first == null || second == null || first == second)
            return;
          if (first.level() != player.level() || second.level() != player.level())
            return;
          if (!GameUtils.isPlayerAliveAndSurvival(first) || !GameUtils.isPlayerAliveAndSurvival(second))
            return;

          org.agmas.noellesroles.game.roles.killer.embalmer.EmbalmerVoiceSwapManager.swap(first, second,
              player.level().getGameTime());
          comp.voiceSwapCooldown =
              org.agmas.noellesroles.game.roles.killer.embalmer.EmbalmerVoiceSwapManager.COOLDOWN_TICKS;
          comp.sync();
          // 回放记录：xxx 交换了 xxx 和 xxx 的声带
          ReplayEventLog.record("replay.event.embalmer.voice_swap",
              ReplayEventLog.player(player), ReplayEventLog.player(first),
              ReplayEventLog.player(second));

          player.displayClientMessage(
              Component.translatable("message.noellesroles.embalmer.voice_swap.done", first.getName(),
                  second.getName()).withStyle(ChatFormatting.LIGHT_PURPLE),
              true);
        });

    // ==================== 窃皮者网络包 ====================
    ServerPlayNetworking.registerGlobalReceiver(org.agmas.noellesroles.packet.SkincrawlerC2SPacket.ID,
        (payload, context) -> {
          ServerPlayer player = resolveActor(context);
          SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
          if (!gameWorld.isSkillAvailable)
            return;
          if (player.hasEffect(ModEffects.SAFE_TIME))
            return;
          if (player.hasEffect(ModEffects.SKILL_BANED)
              || player.hasEffect(ModEffects.SKILL_FREEZED)) {
            return;
          }
          if (!gameWorld.isRole(player, ModRoles.SKINCRAWLER))
            return;
          if (!GameUtils.isPlayerAliveAndSurvival(player))
            return;
          var comp = RoleData.getOptional(SkincrawlerRoleData.class, player);
          if (comp.isEmpty())
            return;
          if (comp.get().stealCooldown > 0) {
            player.displayClientMessage(
                Component
                    .translatable("message.noellesroles.skincrawler.cooldown", (comp.get().stealCooldown + 19) / 20)
                    .withStyle(ChatFormatting.RED),
                true);
            return;
          }
          io.wifi.starrailexpress.content.entity.PlayerBodyEntity body = null;
          for (io.wifi.starrailexpress.content.entity.PlayerBodyEntity b : player.serverLevel().getEntitiesOfClass(
              io.wifi.starrailexpress.content.entity.PlayerBodyEntity.class, player.getBoundingBox().inflate(3.0D))) {
            if (b.getPlayerUuid() != null && !b.getPlayerUuid().equals(player.getUUID())
                && !b.isNonInteractable()) {
              body = b;
              break;
            }
          }
          if (body != null) {
            UUID prev = comp.get().stolenSkin != null ? comp.get().stolenSkin : player.getUUID();
            comp.get().stolenSkin = body.getPlayerUuid();
            body.getComponent().setSkinUuid(prev);
            comp.get().stealCooldown = SkincrawlerRoleData.STEAL_COOLDOWN;
            SkillMotion.play(player, Gesture.VEIL);
            // 广播皮肤给所有玩家
            for (ServerPlayer p : player.serverLevel().getPlayers(p2 -> true)) {
              ServerPlayNetworking.send(p,
                  new org.agmas.noellesroles.packet.SkincrawlerSkinS2CPacket(player.getUUID(), comp.get().stolenSkin));
            }
            comp.get().sync();
            // 回放记录：窃皮者改变自身皮肤
            Player skincrawlerTarget = player.serverLevel().getPlayerByUUID(comp.get().stolenSkin);
            SRE.REPLAY_MANAGER.recordCustomEvent(
                Component.translatable("replay.event.skincrawler.change_skin",
                    GameReplayUtils.getReplayPlayerDisplayText(player, true),
                    skincrawlerTarget != null ? GameReplayUtils.getReplayPlayerDisplayText(skincrawlerTarget, true)
                        : Component.literal("<???>")));
            player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                net.minecraft.sounds.SoundEvents.ARMOR_EQUIP_LEATHER, net.minecraft.sounds.SoundSource.PLAYERS, 0.8f,
                1.0f);
            player.displayClientMessage(
                Component.translatable("message.noellesroles.skincrawler.stolen").withStyle(ChatFormatting.GOLD), true);
          } else {
            player.displayClientMessage(
                Component.translatable("message.noellesroles.skincrawler.no_body").withStyle(ChatFormatting.RED), true);
          }
        });

    ServerPlayNetworking.registerGlobalReceiver(MediumAnswerC2SPacket.ID, (payload, context) -> {
      ServerPlayer player = context.player();
      context.server().execute(() -> MediumRoleData.handleAnswerPacket(
          SplitPersonalityComponent.resolveBodyActor(player), payload.answerId()));
    });

    ServerPlayNetworking.registerGlobalReceiver(
        org.agmas.noellesroles.packet.RivalBladeClashInputC2SPacket.ID,
        (payload, context) -> context.server().execute(() ->
            org.agmas.noellesroles.game.roles.neutral.rival_blades.RivalBladeClashManager
                .handleInput(resolveActor(context), payload.input())));
    ServerPlayNetworking.registerGlobalReceiver(
        org.agmas.noellesroles.packet.RivalBladesChooseFactionC2SPacket.ID,
        (payload, context) -> context.server().execute(() ->
            org.agmas.noellesroles.game.roles.neutral.rival_blades.RivalBladesRole
                .handleChooseFaction(resolveActor(context), payload.factionOrdinal())));
    ServerPlayNetworking.registerGlobalReceiver(
        org.agmas.noellesroles.packet.RivalBladeSwapC2SPacket.ID,
        (payload, context) -> context.server().execute(() ->
            org.agmas.noellesroles.game.roles.neutral.rival_blades.RivalBladeSwapGuard
                .handleSwapReport(resolveActor(context), payload.kind())));

    ServerPlayNetworking.registerGlobalReceiver(org.agmas.noellesroles.packet.ChalkDrawC2SPacket.ID,
        (payload, context) -> context.server().execute(() ->
            org.agmas.noellesroles.game.roles.innocence.chalk_master.ChalkMarkServerManager
                .handlePacket(resolveActor(context), payload)));

    ServerPlayNetworking.registerGlobalReceiver(TrueDreamActionC2SPacket.ID,
        (payload, context) -> context.server().execute(() ->
            org.agmas.noellesroles.content.effects.TrueDreamManager
                .handleClientAction(context.player(), payload)));
  }

  private static boolean isChefCookableFood(ItemStack food) {
    if (food.is(ModItems.FOOD_STUFF))
      return false;
    if (food.getItem() instanceof CocktailItem)
      return false;
    if (food.has(ModDataComponentTypes.COOKED))
      return false;
    return food.has(DataComponents.FOOD);
  }

  private static int shrinkMatchingItems(Player player, Predicate<ItemStack> predicate, int count) {
    int remaining = count;
    for (int i = 0; i < player.getInventory().getContainerSize() && remaining > 0; i++) {
      ItemStack stack = player.getInventory().getItem(i);
      if (stack.isEmpty() || !predicate.test(stack))
        continue;
      int toShrink = Math.min(remaining, stack.getCount());
      stack.shrink(toShrink);
      remaining -= toShrink;
      if (stack.isEmpty()) {
        player.getInventory().setItem(i, ItemStack.EMPTY);
      }
    }
    player.containerMenu.broadcastChanges();
    player.inventoryMenu.slotsChanged(player.getInventory());
    return count - remaining;
  }
}
