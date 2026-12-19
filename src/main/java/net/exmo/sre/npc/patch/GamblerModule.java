package net.exmo.sre.npc.patch;
import io.wifi.utils.SreI18n;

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
        return SreI18n.tr("sre.auto.bdaba57accb1");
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
            notes.add(SreI18n.tr("sre.auto.f41beb6ecf43") + used + "/" + cfg.maxPlaysPerPlayer + SreI18n.tr("sre.auto.77fe34e93451"));
        } else {
            notes.add(SreI18n.tr("sre.auto.8db62ce3efcc"));
        }
    }

    @Override
    public void appendServiceChoices(SreNpcEntity npc, ServerPlayer player, List<ChatDialogueData.DialogueChoice> out) {
        NpcConfigData.GamblerModuleConfig cfg = npc.getConfig().gambler;
        String suffix = cfg.maxPlaysPerPlayer > 0
                ? SreI18n.tr("sre.auto.e4b23261b929") + npc.getGamblerPlays(player.getUUID()) + "/" + cfg.maxPlaysPerPlayer + "）"
                : "";
        ChatDialogueData.DialogueChoice roll = new ChatDialogueData.DialogueChoice();
        roll.text = SreI18n.tr("sre.auto.e841fa6df96b") + suffix;
        roll.costCoins = cfg.rollCostCoins;
        roll.actionType = "GAMBLE_ROLL";
        roll.nextLine = -1;
        roll.failLine = SreI18n.tr("sre.auto.8879f71e6f0f");
        out.add(roll);
    }

    @Override
    public ActionCheck checkAction(SreNpcEntity npc, ServerPlayer player, String actionType, String actionArg) {
        if (!"GAMBLE_ROLL".equals(actionType)) return ActionCheck.OK;
        NpcConfigData.GamblerModuleConfig cfg = npc.getConfig().gambler;
        if (!cfg.enabled) return new ActionCheck(false, SreI18n.tr("sre.auto.ec27e8b36fcc"));
        if (cfg.maxPlaysPerPlayer > 0 && npc.getGamblerPlays(player.getUUID()) >= cfg.maxPlaysPerPlayer) {
            return new ActionCheck(false, SreI18n.tr("sre.auto.f53c2517e0c9"));
        }
        long now = player.serverLevel().getGameTime();
        long rem = npc.getModuleCooldownRemainingTicks(COOLDOWN_KEY, player.getUUID(), now);
        if (rem > 0) {
            return new ActionCheck(false, SreI18n.tr("sre.auto.2e6766997839") + ((rem + 19) / 20) + "s");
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
            resultMsg = SreI18n.tr("sre.auto.19e9b01def62") + cfg.jackpotCoins + SreI18n.tr("sre.auto.bf877af60cf0");
            npc.setChatterBubble(Component.translatable("sre.auto.b60a1830182b"), 60);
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
                    resultMsg = SreI18n.tr("sre.auto.78336d652ca0") + itemName + "】！";
                    npc.setChatterBubble(Component.translatable("sre.auto.98bdf81571d9"), 60);
                } else {
                    int bonus = Math.max(10, cfg.rollCostCoins * 2);
                    SREPlayerShopComponent.KEY.get(player).addToBalance(bonus);
                    resultMsg = SreI18n.tr("sre.auto.a11af381e4f9") + bonus + SreI18n.tr("sre.auto.bf877af60cf0");
                }
            } else {
                int bonus = Math.max(10, cfg.rollCostCoins * 2);
                SREPlayerShopComponent.KEY.get(player).addToBalance(bonus);
                player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.8F, 1.2F);
                resultMsg = SreI18n.tr("sre.auto.3c8efcf16767") + bonus + SreI18n.tr("sre.auto.bf877af60cf0");
                npc.setChatterBubble(Component.translatable("sre.auto.5c11ba76b3fd"), 60);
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
            resultMsg = SreI18n.tr("sre.auto.5b1387292eb9");
            npc.setChatterBubble(Component.translatable("sre.auto.45dbcfb75ae3"), 60);
        } else {
            if (cfg.enablePrankOnLose) {
                player.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 60, 0, false, true));
                player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.WITCH_AMBIENT, SoundSource.PLAYERS, 0.8F, 0.9F);
                resultMsg = SreI18n.tr("sre.auto.71ef960fabe2");
                npc.setChatterBubble(Component.translatable("sre.auto.6d5a1b8595b6"), 60);
            } else {
                player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.VILLAGER_NO, SoundSource.PLAYERS, 0.7F, 1.1F);
                resultMsg = SreI18n.tr("sre.auto.dfc38730734a");
                npc.setChatterBubble(Component.translatable("sre.auto.5c1f6884f24f"), 60);
            }
        }

        if (allowOpenReplyDialogue) {
            ChatDialogueData reply = new ChatDialogueData();
            reply.id = "__gambler_reply__:" + npc.getId();
            reply.title = fullCfg.name + SreI18n.tr("sre.auto.1a972791271d");
            ChatDialogueData.DialogueLine line = new ChatDialogueData.DialogueLine(
                    fullCfg.name, resultMsg, fullCfg.nameColor, "");
            if (cfg.maxPlaysPerPlayer <= 0 || npc.getGamblerPlays(player.getUUID()) < cfg.maxPlaysPerPlayer) {
                ChatDialogueData.DialogueChoice again = new ChatDialogueData.DialogueChoice();
                again.text = SreI18n.tr("sre.auto.ebb619060aa3");
                again.costCoins = cfg.rollCostCoins;
                again.actionType = "GAMBLE_ROLL";
                line.choices.add(again);
            }
            ChatDialogueData.DialogueChoice back = new ChatDialogueData.DialogueChoice();
            back.text = SreI18n.tr("sre.auto.2c63f5975678");
            back.actionType = "OPEN_MODULE_HUB";
            line.choices.add(back);
            ChatDialogueData.DialogueChoice leave = new ChatDialogueData.DialogueChoice();
            leave.text = SreI18n.tr("sre.auto.5186c314d499");
            leave.nextLine = -1;
            line.choices.add(leave);
            reply.lines.add(line);
            reply.normalize();
            NpcDialogueSessionManager.openDynamicDialogue(player, reply, npc, "");
        } else {
            player.displayClientMessage(Component.translatable("sre.auto.483557793ee9").append(String.valueOf(resultMsg)).withStyle(ChatFormatting.YELLOW), false);
        }
        return true;
    }
}
