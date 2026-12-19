package net.exmo.sre.npc.patch;
import io.wifi.utils.SreI18n;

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
        return SreI18n.tr("sre.auto.833f39a7890d");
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
                    sp.displayClientMessage(Component.translatable("sre.auto.cb23b969fa1d")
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
            notes.add(SreI18n.tr("sre.auto.9b4157e5c362") + describeContract(player, cfg, active));
        } else if (claims >= cfg.maxClaimsPerPlayer) {
            notes.add(SreI18n.tr("sre.auto.c46a24e11e28") + cfg.maxClaimsPerPlayer + SreI18n.tr("sre.auto.c3b10c59e551"));
        } else {
            notes.add(SreI18n.tr("sre.auto.131cd2d1d1ed") + (cfg.maxClaimsPerPlayer - claims) + SreI18n.tr("sre.auto.556a2b0c663a") + cfg.rewardCoins + SreI18n.tr("sre.auto.42c8b3c87438"));
        }
    }

    @Override
    public void appendServiceChoices(SreNpcEntity npc, ServerPlayer player, List<ChatDialogueData.DialogueChoice> out) {
        NpcConfigData.BountyModuleConfig cfg = npc.getConfig().bounty;
        SreNpcEntity.BountyContract active = npc.getActiveBounty(player.getUUID());
        if (active == null) {
            ChatDialogueData.DialogueChoice accept = new ChatDialogueData.DialogueChoice();
            accept.text = SreI18n.tr("sre.auto.dfe0676df457") + cfg.rewardCoins + SreI18n.tr("sre.auto.cab4fc466514")
                    + (cfg.bonusMinigameTokens > 0 ? " +" + cfg.bonusMinigameTokens + SreI18n.tr("sre.auto.a10045108b54") : "") + "）";
            accept.costCoins = 0;
            accept.actionType = "BOUNTY_ACCEPT";
            accept.nextLine = 0;
            accept.failLine = SreI18n.tr("sre.auto.7f40cc6a37ff");
            out.add(accept);
        } else {
            ChatDialogueData.DialogueChoice claim = new ChatDialogueData.DialogueChoice();
            claim.text = SreI18n.tr("sre.auto.68992ff01bce") + cfg.rewardCoins + SreI18n.tr("sre.auto.26f3fc9d9505");
            claim.costCoins = 0;
            claim.actionType = "BOUNTY_CLAIM";
            claim.nextLine = 0;
            claim.failLine = SreI18n.tr("sre.auto.298d882860c8");
            out.add(claim);
        }
    }

    @Override
    public ActionCheck checkAction(SreNpcEntity npc, ServerPlayer player, String actionType, String actionArg) {
        NpcConfigData.BountyModuleConfig cfg = npc.getConfig().bounty;
        if (!cfg.enabled) return new ActionCheck(false, SreI18n.tr("sre.auto.ec27e8b36fcc"));

        if ("BOUNTY_ACCEPT".equals(actionType)) {
            if (npc.getActiveBounty(player.getUUID()) != null) {
                return new ActionCheck(false, SreI18n.tr("sre.auto.0dde9ab071b3"));
            }
            if (npc.getModulePlayerCount(COUNT_CLAIMS, player.getUUID()) >= cfg.maxClaimsPerPlayer) {
                return new ActionCheck(false, SreI18n.tr("sre.auto.d176efd9a695"));
            }
            if (!cfg.allowTaskBounty && !cfg.allowSurviveBounty && !cfg.allowCorpseReportBounty) {
                return new ActionCheck(false, SreI18n.tr("sre.auto.58c6551a7e7f"));
            }
            return ActionCheck.OK;
        }

        if ("BOUNTY_CLAIM".equals(actionType)) {
            SreNpcEntity.BountyContract active = npc.getActiveBounty(player.getUUID());
            if (active == null) return new ActionCheck(false, SreI18n.tr("sre.auto.ca6a7a98d7a7"));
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
            player.displayClientMessage(Component.translatable("sre.auto.801218ccc207").append(String.valueOf(describeContract(player, cfg, contract)))
                    .withStyle(ChatFormatting.GOLD), false);
            npc.setChatterBubble(Component.translatable("sre.auto.2031bb3d0c3d"), 60);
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
            player.displayClientMessage(Component.translatable("sre.auto.27407160c8a5")
                    .append(String.valueOf(cfg.rewardCoins))
                    .append(Component.translatable("sre.auto.cab4fc466514"))
                    .append(cfg.bonusMinigameTokens > 0
                            ? Component.literal("、+").append(String.valueOf(cfg.bonusMinigameTokens))
                                    .append(Component.translatable("sre.auto.51d001ec95a5"))
                            : Component.empty())
                    .append("！")
                    .withStyle(ChatFormatting.GREEN), false);
            npc.setChatterBubble(Component.translatable("sre.auto.64e7a44ae73c"), 60);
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
                yield curStreak > c.baselineStreak ? "" : SreI18n.tr("sre.auto.0eddebf927d5");
            }
            case "REPORT_CORPSE" -> c.corpseObserved ? "" : SreI18n.tr("sre.auto.3e5c6bb35212");
            default -> {
                long needTicks = cfg.surviveSeconds * 20L;
                if (elapsedTicks < needTicks) {
                    yield SreI18n.tr("sre.auto.80fcaf1c83bd") + ((needTicks - elapsedTicks + 19) / 20) + "s";
                }
                if (c.maxDistSqReached < cfg.minTravelDistance * cfg.minTravelDistance) {
                    yield SreI18n.tr("sre.auto.a1a78cc8b16f") + String.format("%.0f", cfg.minTravelDistance) + SreI18n.tr("sre.auto.514fb156ecd9");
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
                yield SreI18n.tr("sre.auto.bbdec2e11068") + (ok ? SreI18n.tr("sre.auto.73f5176b931b") : SreI18n.tr("sre.auto.ab0918915f89")) + "）";
            }
            case "REPORT_CORPSE" -> SreI18n.tr("sre.auto.a4f979cce1f3") + (c.corpseObserved ? SreI18n.tr("sre.auto.04115c52ea20") : SreI18n.tr("sre.auto.4b0f7f8e8896")) + "）";
            default -> {
                long elapsedSec = Math.max(0L, player.serverLevel().getGameTime() - c.acceptedAtTick) / 20L;
                double dist = Math.sqrt(c.maxDistSqReached);
                yield String.format(SreI18n.tr("sre.auto.8a4edc7af7ba"),
                        cfg.minTravelDistance, cfg.surviveSeconds, dist, elapsedSec);
            }
        };
    }
}
