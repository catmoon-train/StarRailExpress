package net.exmo.sre.npc.patch;

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerMoodComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.content.command.StaminaCommand;
import net.exmo.sre.client.chat.ChatDialogueData;
import net.exmo.sre.npc.data.NpcConfigData;
import net.exmo.sre.npc.data.NpcItemSpec;
import net.exmo.sre.npc.entity.SreNpcEntity;
import net.exmo.sre.npc.runtime.NpcDialogueSessionManager;
import net.exmo.sre.npc.runtime.NpcItemStackHelper;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * 盲盒赌徒模块：付费抽奖获得头奖金币、随机奖池物品、护盾与增益，或触发恶作剧反馈。
 */
public final class GamblerModule implements NpcModule {

    private static final String COOLDOWN_KEY = "gambler_roll";

    @Override
    public String id() {
        return "gambler";
    }

    @Override
    public String displayName() {
        return "盲盒赌徒";
    }

    @Override
    public boolean isEnabled(NpcConfigData config) {
        return config != null && config.gambler != null && config.gambler.enabled;
    }

    @Override
    public boolean isInteractiveService(NpcConfigData config) {
        return isEnabled(config);
    }

    @Override
    public void onReset(SreNpcEntity npc) {
        npc.clearGamblerPlays();
    }

    @Override
    public void appendServiceGreeting(SreNpcEntity npc, ServerPlayer player, List<String> notes) {
        NpcConfigData.GamblerModuleConfig cfg = npc.getConfig().gambler;
        if (cfg.maxPlaysPerPlayer > 0) {
            int used = npc.getGamblerPlays(player.getUUID());
            notes.add("幸运轮盘开放中（已试手气 " + used + "/" + cfg.maxPlaysPerPlayer + " 次）。");
        } else {
            notes.add("幸运轮盘不限次数，欢迎随时来碰碰运气！");
        }
    }

    @Override
    public void appendServiceChoices(SreNpcEntity npc, ServerPlayer player, List<ChatDialogueData.DialogueChoice> out) {
        NpcConfigData.GamblerModuleConfig cfg = npc.getConfig().gambler;
        String suffix = cfg.maxPlaysPerPlayer > 0
                ? "（已抽 " + npc.getGamblerPlays(player.getUUID()) + "/" + cfg.maxPlaysPerPlayer + "）"
                : "";
        ChatDialogueData.DialogueChoice roll = new ChatDialogueData.DialogueChoice();
        roll.text = "幸运轮盘抽奖" + suffix;
        roll.costCoins = cfg.rollCostCoins;
        roll.actionType = "GAMBLE_ROLL";
        roll.nextLine = -1;
        roll.failLine = "当前无法继续抽奖！";
        out.add(roll);
    }

    @Override
    public ActionCheck checkAction(SreNpcEntity npc, ServerPlayer player, String actionType, String actionArg) {
        if (!"GAMBLE_ROLL".equals(actionType)) return ActionCheck.OK;
        NpcConfigData.GamblerModuleConfig cfg = npc.getConfig().gambler;
        if (!cfg.enabled) return new ActionCheck(false, "模块未启用");
        if (cfg.maxPlaysPerPlayer > 0 && npc.getGamblerPlays(player.getUUID()) >= cfg.maxPlaysPerPlayer) {
            return new ActionCheck(false, "次数已用尽");
        }
        long now = player.serverLevel().getGameTime();
        long rem = npc.getModuleCooldownRemainingTicks(COOLDOWN_KEY, player.getUUID(), now);
        if (rem > 0) {
            return new ActionCheck(false, "轮盘转动冷却 " + ((rem + 19) / 20) + "s");
        }
        return ActionCheck.OK;
    }

    @Override
    public boolean handleAction(SreNpcEntity npc, ServerPlayer player, String actionType,
                                String actionArg, boolean allowOpenReplyDialogue) {
        if (!"GAMBLE_ROLL".equals(actionType)) return false;
        NpcConfigData fullCfg = npc.getConfig();
        NpcConfigData.GamblerModuleConfig cfg = fullCfg.gambler;
        if (!cfg.enabled) return false;

        long now = player.serverLevel().getGameTime();
        npc.setModuleCooldown(COOLDOWN_KEY, player.getUUID(), now + cfg.cooldownSeconds * 20L);
        npc.incrementGamblerPlays(player.getUUID());
        double roll = npc.getRandom().nextDouble();
        String resultMsg;

        if (roll < cfg.jackpotChance) {
            SREPlayerShopComponent.KEY.get(player).addToBalance(cfg.jackpotCoins);
            player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.9F, 1.2F);
            resultMsg = "手气爆棚！抽中头奖，直接获得 +" + cfg.jackpotCoins + " 金币！";
            npc.setChatterBubble("哇哦，头奖诞生！", 60);
        } else if (roll < cfg.jackpotChance + cfg.itemRewardChance) {
            if (!cfg.prizePool.isEmpty()) {
                NpcItemSpec picked = cfg.prizePool.get(npc.getRandom().nextInt(cfg.prizePool.size()));
                ItemStack stack = NpcItemStackHelper.toItemStack(picked, player.serverLevel().registryAccess());
                if (!stack.isEmpty()) {
                    String itemName = stack.getHoverName().getString() + " x" + stack.getCount();
                    if (!player.getInventory().add(stack)) {
                        player.drop(stack, false);
                    }
                    player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.85F, 1.15F);
                    resultMsg = "恭喜开出盲盒奖品：【" + itemName + "】！";
                    npc.setChatterBubble("开到好东西啦！", 60);
                } else {
                    int bonus = Math.max(10, cfg.rollCostCoins * 2);
                    SREPlayerShopComponent.KEY.get(player).addToBalance(bonus);
                    resultMsg = "盲盒礼券折算返还 +" + bonus + " 金币！";
                }
            } else {
                int bonus = Math.max(10, cfg.rollCostCoins * 2);
                SREPlayerShopComponent.KEY.get(player).addToBalance(bonus);
                player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.8F, 1.2F);
                resultMsg = "奖池折算中奖，返还 +" + bonus + " 金币！";
                npc.setChatterBubble("小赚一笔！", 60);
            }
        } else if (roll < cfg.jackpotChance + cfg.itemRewardChance + cfg.buffRewardChance) {
            SREPlayerMoodComponent mood = SREPlayerMoodComponent.KEY.get(player);
            mood.setMood(mood.getMood() + 0.30f);
            player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 20 * 20, 0, false, true));
            SRERole role = SREGameWorldComponent.KEY.get(player.level()).getRole(player);
            int maxSprint = role != null ? role.getMaxSprintTime(player) : -1;
            if (maxSprint > 0 && maxSprint != Integer.MAX_VALUE) {
                StaminaCommand.setStamina(player, (float) maxSprint, true);
            }
            player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.9F, 1.2F);
            resultMsg = "幸运祝福！获得 20 秒疾跑、精神舒缓与体力补满！";
            npc.setChatterBubble("吉星高照，状态拉满！", 60);
        } else {
            if (cfg.enablePrankOnLose) {
                player.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 60, 0, false, true));
                player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.WITCH_AMBIENT, SoundSource.PLAYERS, 0.8F, 0.9F);
                resultMsg = "轮盘转到了恶作剧烟雾弹！视野暂时变暗了一会儿……";
                npc.setChatterBubble("哈哈，差点就中了！", 60);
            } else {
                player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.VILLAGER_NO, SoundSource.PLAYERS, 0.7F, 1.1F);
                resultMsg = "很遗憾，指针停在了空奖区，下次一定中！";
                npc.setChatterBubble("再来一局试试手气？", 60);
            }
        }

        if (allowOpenReplyDialogue) {
            ChatDialogueData reply = new ChatDialogueData();
            reply.id = "__gambler_reply__:" + npc.getId();
            reply.title = fullCfg.name + " - 抽奖结果";
            ChatDialogueData.DialogueLine line = new ChatDialogueData.DialogueLine(
                    fullCfg.name, resultMsg, fullCfg.nameColor, "");
            if (cfg.maxPlaysPerPlayer <= 0 || npc.getGamblerPlays(player.getUUID()) < cfg.maxPlaysPerPlayer) {
                ChatDialogueData.DialogueChoice again = new ChatDialogueData.DialogueChoice();
                again.text = "再来一把！";
                again.costCoins = cfg.rollCostCoins;
                again.actionType = "GAMBLE_ROLL";
                line.choices.add(again);
            }
            ChatDialogueData.DialogueChoice back = new ChatDialogueData.DialogueChoice();
            back.text = "返回服务菜单";
            back.actionType = "OPEN_MODULE_HUB";
            line.choices.add(back);
            ChatDialogueData.DialogueChoice leave = new ChatDialogueData.DialogueChoice();
            leave.text = "见好就收";
            leave.nextLine = -1;
            line.choices.add(leave);
            reply.lines.add(line);
            reply.normalize();
            NpcDialogueSessionManager.openDynamicDialogue(player, reply, npc, "");
        } else {
            player.displayClientMessage(Component.literal("【轮盘】" + resultMsg).withStyle(ChatFormatting.YELLOW), false);
        }
        return true;
    }
}
