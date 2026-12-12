package net.exmo.sre.npc.patch;

import io.wifi.starrailexpress.cca.SREPlayerMinigameTaskComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.cca.SREPlayerTaskComponent;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import net.exmo.sre.client.chat.ChatDialogueData;
import net.exmo.sre.npc.data.NpcConfigData;
import net.exmo.sre.npc.entity.SreNpcEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 悬赏委托官模块：发放限时巡查/任务/现场勘查委托，达成实际对局行动后方可交付领取赏金与代币。
 */
public final class BountyModule implements NpcModule {

    private static final String COUNT_CLAIMS = "bounty_claims";

    @Override
    public String id() {
        return "bounty";
    }

    @Override
    public String displayName() {
        return "悬赏委托";
    }

    @Override
    public boolean isEnabled(NpcConfigData config) {
        return config != null && config.bounty != null && config.bounty.enabled;
    }

    @Override
    public boolean isInteractiveService(NpcConfigData config) {
        return isEnabled(config);
    }

    @Override
    public void onReset(SreNpcEntity npc) {
        npc.clearBounties();
    }

    @Override
    public void onTick(SreNpcEntity npc) {
        NpcConfigData.BountyModuleConfig cfg = npc.getConfig().bounty;
        if (!cfg.enabled) {
            if (!npc.getActiveBountiesView().isEmpty()) npc.clearBounties();
            return;
        }
        if (npc.tickCount % 20 != 0) return;
        if (!(npc.level() instanceof ServerLevel level) || level.getServer() == null) return;
        if (npc.getActiveBountiesView().isEmpty()) return;

        var it = npc.getActiveBountiesView().entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, SreNpcEntity.BountyContract> entry = it.next();
            ServerPlayer sp = level.getServer().getPlayerList().getPlayer(entry.getKey());
            if (sp == null || !sp.isAlive() || sp.isSpectator() || sp.level() != level) {
                it.remove();
                continue;
            }
            SreNpcEntity.BountyContract c = entry.getValue();
            double distSq = sp.distanceToSqr(npc);
            if (distSq > c.maxDistSqReached) {
                c.maxDistSqReached = distSq;
            }
            if ("REPORT_CORPSE".equals(c.type) && !c.corpseObserved) {
                boolean nearBody = !level.getEntitiesOfClass(
                        PlayerBodyEntity.class, sp.getBoundingBox().inflate(8.0)).isEmpty();
                if (nearBody) {
                    c.corpseObserved = true;
                    sp.displayClientMessage(Component.literal("【委托更新】已完成现场遗体目击核实，请返回向委托官复命！")
                            .withStyle(ChatFormatting.GREEN), true);
                }
            }
        }
    }

    @Override
    public void appendServiceGreeting(SreNpcEntity npc, ServerPlayer player, List<String> notes) {
        NpcConfigData.BountyModuleConfig cfg = npc.getConfig().bounty;
        int claims = npc.getModulePlayerCount(COUNT_CLAIMS, player.getUUID());
        SreNpcEntity.BountyContract active = npc.getActiveBounty(player.getUUID());
        if (active != null) {
            notes.add("进行中的委托：" + describeContract(player, cfg, active));
        } else if (claims >= cfg.maxClaimsPerPlayer) {
            notes.add("你已完成本局全部 " + cfg.maxClaimsPerPlayer + " 次巡查委托。");
        } else {
            notes.add("列车巡查悬赏开放接取（剩余可领奖次数 " + (cfg.maxClaimsPerPlayer - claims) + "，奖励 " + cfg.rewardCoins + " 金币）。");
        }
    }

    @Override
    public void appendServiceChoices(SreNpcEntity npc, ServerPlayer player, List<ChatDialogueData.DialogueChoice> out) {
        NpcConfigData.BountyModuleConfig cfg = npc.getConfig().bounty;
        SreNpcEntity.BountyContract active = npc.getActiveBounty(player.getUUID());
        if (active == null) {
            ChatDialogueData.DialogueChoice accept = new ChatDialogueData.DialogueChoice();
            accept.text = "接取列车巡查委托（完成奖励 +" + cfg.rewardCoins + " 金币"
                    + (cfg.bonusMinigameTokens > 0 ? " +" + cfg.bonusMinigameTokens + "游戏币" : "") + "）";
            accept.costCoins = 0;
            accept.actionType = "BOUNTY_ACCEPT";
            accept.nextLine = 0;
            accept.failLine = "当前无法接取委托！";
            out.add(accept);
        } else {
            ChatDialogueData.DialogueChoice claim = new ChatDialogueData.DialogueChoice();
            claim.text = "交付巡查委托（领取 +" + cfg.rewardCoins + " 金币）";
            claim.costCoins = 0;
            claim.actionType = "BOUNTY_CLAIM";
            claim.nextLine = 0;
            claim.failLine = "委托尚未达成目标！";
            out.add(claim);
        }
    }

    @Override
    public ActionCheck checkAction(SreNpcEntity npc, ServerPlayer player, String actionType, String actionArg) {
        NpcConfigData.BountyModuleConfig cfg = npc.getConfig().bounty;
        if (!cfg.enabled) return new ActionCheck(false, "模块未启用");

        if ("BOUNTY_ACCEPT".equals(actionType)) {
            if (npc.getActiveBounty(player.getUUID()) != null) {
                return new ActionCheck(false, "已有进行中委托");
            }
            if (npc.getModulePlayerCount(COUNT_CLAIMS, player.getUUID()) >= cfg.maxClaimsPerPlayer) {
                return new ActionCheck(false, "本局委托次数已满");
            }
            if (!cfg.allowTaskBounty && !cfg.allowSurviveBounty && !cfg.allowCorpseReportBounty) {
                return new ActionCheck(false, "未配置可用委托类型");
            }
            return ActionCheck.OK;
        }

        if ("BOUNTY_CLAIM".equals(actionType)) {
            SreNpcEntity.BountyContract active = npc.getActiveBounty(player.getUUID());
            if (active == null) return new ActionCheck(false, "尚未接取委托");
            String missing = checkCompletionFailure(player, cfg, active);
            if (!missing.isEmpty()) {
                return new ActionCheck(false, missing);
            }
            return ActionCheck.OK;
        }

        return ActionCheck.OK;
    }

    @Override
    public boolean handleAction(SreNpcEntity npc, ServerPlayer player, String actionType,
                                String actionArg, boolean allowOpenReplyDialogue) {
        NpcConfigData.BountyModuleConfig cfg = npc.getConfig().bounty;
        if (!cfg.enabled) return false;
        long now = player.serverLevel().getGameTime();

        if ("BOUNTY_ACCEPT".equals(actionType)) {
            if (npc.getActiveBounty(player.getUUID()) != null) return false;
            String type = pickContractType(npc, player, cfg);
            SREPlayerTaskComponent taskComp = SREPlayerTaskComponent.KEY.get(player);
            SreNpcEntity.BountyContract contract = new SreNpcEntity.BountyContract(
                    type, now, taskComp.taskStreak, taskComp.tasks.size());
            npc.setActiveBounty(player.getUUID(), contract);
            player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 0.85F, 1.15F);
            player.displayClientMessage(Component.literal("已接取委托：" + describeContract(player, cfg, contract))
                    .withStyle(ChatFormatting.GOLD), false);
            npc.setChatterBubble("祝你顺利完成巡查，安全第一！", 60);
            return true;
        }

        if ("BOUNTY_CLAIM".equals(actionType)) {
            SreNpcEntity.BountyContract active = npc.getActiveBounty(player.getUUID());
            if (active == null || !checkCompletionFailure(player, cfg, active).isEmpty()) return false;

            npc.setActiveBounty(player.getUUID(), null);
            npc.incrementModulePlayerCount(COUNT_CLAIMS, player.getUUID());
            if (cfg.rewardCoins > 0) {
                SREPlayerShopComponent.KEY.get(player).addToBalance(cfg.rewardCoins);
            }
            if (cfg.bonusMinigameTokens > 0) {
                SREPlayerMinigameTaskComponent.KEY.get(player).addTokens(cfg.bonusMinigameTokens);
            }
            player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.85F, 1.3F);
            player.displayClientMessage(Component.literal("【委托达成】领取赏金 +" + cfg.rewardCoins + " 金币"
                    + (cfg.bonusMinigameTokens > 0 ? "、+" + cfg.bonusMinigameTokens + " 游戏币" : "") + "！")
                    .withStyle(ChatFormatting.GREEN), false);
            npc.setChatterBubble("干得漂亮，这是你的酬劳！", 60);
            return true;
        }

        return false;
    }

    private static String pickContractType(SreNpcEntity npc, ServerPlayer player, NpcConfigData.BountyModuleConfig cfg) {
        List<String> pool = new ArrayList<>();
        if (cfg.allowTaskBounty) pool.add("FINISH_TASK");
        if (cfg.allowSurviveBounty) pool.add("SURVIVE_TIME");
        if (cfg.allowCorpseReportBounty && player.level() instanceof ServerLevel level) {
            boolean hasAnyBody = !level.getEntitiesOfClass(
                    PlayerBodyEntity.class, npc.getBoundingBox().inflate(48.0)).isEmpty();
            if (hasAnyBody) pool.add("REPORT_CORPSE");
        }
        if (pool.isEmpty()) {
            return cfg.allowSurviveBounty ? "SURVIVE_TIME" : (cfg.allowTaskBounty ? "FINISH_TASK" : "REPORT_CORPSE");
        }
        return pool.get(npc.getRandom().nextInt(pool.size()));
    }

    private static String checkCompletionFailure(ServerPlayer player, NpcConfigData.BountyModuleConfig cfg,
                                                 SreNpcEntity.BountyContract c) {
        long elapsedTicks = Math.max(0L, player.serverLevel().getGameTime() - c.acceptedAtTick);
        return switch (c.type) {
            case "FINISH_TASK" -> {
                int curStreak = SREPlayerTaskComponent.KEY.get(player).taskStreak;
                yield curStreak > c.baselineStreak ? "" : "需先完成1项列车任务";
            }
            case "REPORT_CORPSE" -> c.corpseObserved ? "" : "需先实地靠近8格核实遗体";
            default -> {
                long needTicks = cfg.surviveSeconds * 20L;
                if (elapsedTicks < needTicks) {
                    yield "还需巡查存活 " + ((needTicks - elapsedTicks + 19) / 20) + "s";
                }
                if (c.maxDistSqReached < cfg.minTravelDistance * cfg.minTravelDistance) {
                    yield "需离开至少 " + String.format("%.0f", cfg.minTravelDistance) + " 格巡查";
                }
                yield "";
            }
        };
    }

    private static String describeContract(ServerPlayer player, NpcConfigData.BountyModuleConfig cfg,
                                           SreNpcEntity.BountyContract c) {
        return switch (c.type) {
            case "FINISH_TASK" -> {
                boolean ok = SREPlayerTaskComponent.KEY.get(player).taskStreak > c.baselineStreak;
                yield "完成 1 项列车常规/小游戏任务（" + (ok ? "已达成，可交付" : "待完成") + "）";
            }
            case "REPORT_CORPSE" -> "前往现场勘查核实遗体后返回汇报（" + (c.corpseObserved ? "已核实，可交付" : "未核实") + "）";
            default -> {
                long elapsedSec = Math.max(0L, player.serverLevel().getGameTime() - c.acceptedAtTick) / 20L;
                double dist = Math.sqrt(c.maxDistSqReached);
                yield String.format("外出巡查≥%.0f米并存活%d秒（当前 %.0f米 / %d秒）",
                        cfg.minTravelDistance, cfg.surviveSeconds, dist, elapsedSec);
            }
        };
    }
}
