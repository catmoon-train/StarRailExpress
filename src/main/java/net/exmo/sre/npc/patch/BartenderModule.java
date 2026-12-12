package net.exmo.sre.npc.patch;

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerMoodComponent;
import io.wifi.starrailexpress.cca.SREPlayerPoisonComponent;
import io.wifi.starrailexpress.content.command.StaminaCommand;
import io.wifi.starrailexpress.index.TMMItems;
import net.exmo.sre.client.chat.ChatDialogueData;
import net.exmo.sre.npc.data.NpcConfigData;
import net.exmo.sre.npc.entity.SreNpcEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.UUID;

/**
 * 餐车调酒师模块：提供三款功能鸡尾酒与团队敬酒举杯社交，同时允许杀手在下一杯暗中掺假毒。
 */
public final class BartenderModule implements NpcModule {

    private static final String COOLDOWN_DRINK = "bartender_drink";
    private static final String COUNT_DRINK = "bartender_drinks";
    private static final String GLOBAL_TOAST_CD = "bartender_toast_cd";
    private static final long TIPSY_WINDOW_TICKS = 90L * 20L;

    @Override
    public String id() {
        return "bartender";
    }

    @Override
    public String displayName() {
        return "餐车调酒";
    }

    @Override
    public boolean isEnabled(NpcConfigData config) {
        return config != null && config.bartender != null && config.bartender.enabled;
    }

    @Override
    public boolean isInteractiveService(NpcConfigData config) {
        return isEnabled(config);
    }

    @Override
    public void onReset(SreNpcEntity npc) {
        npc.clearDrinkState();
    }

    @Override
    public void appendServiceGreeting(SreNpcEntity npc, ServerPlayer player, List<String> notes) {
        NpcConfigData.BartenderModuleConfig cfg = npc.getConfig().bartender;
        if (cfg.maxDrinksPerPlayer > 0) {
            int used = npc.getModulePlayerCount(COUNT_DRINK, player.getUUID());
            notes.add("吧台特调营业中（每人限点 " + used + "/" + cfg.maxDrinksPerPlayer + " 杯，短时间连饮容易微醺）。");
        } else {
            notes.add("吧台特调营业中，欢迎小酌一杯放松心情。");
        }
    }

    @Override
    public void appendServiceChoices(SreNpcEntity npc, ServerPlayer player, List<ChatDialogueData.DialogueChoice> out) {
        NpcConfigData.BartenderModuleConfig cfg = npc.getConfig().bartender;
        out.add(makeDrinkChoice("点一杯【安神莫吉托】（精神恢复+短暂再生）", "CALM_TONIC", cfg.drinkCostCoins));
        out.add(makeDrinkChoice("点一杯【疾风香槟】（补满体力+短暂疾跑）", "SPRINT_FIZZ", cfg.drinkCostCoins));
        out.add(makeDrinkChoice("点一杯【清醒马提尼】（夜视+驱散致盲黑暗）", "KEEN_MARTINI", cfg.drinkCostCoins));

        if (cfg.allowRoundToast) {
            ChatDialogueData.DialogueChoice toast = new ChatDialogueData.DialogueChoice();
            toast.text = "请吧台周围乘客共饮一轮（全员安神）";
            toast.costCoins = cfg.toastCostCoins;
            toast.actionType = "BARTENDER_TOAST";
            toast.nextLine = 0;
            toast.failLine = "无法发起举杯！";
            out.add(toast);
        }

        if (cfg.allowKillerSpike && NpcModuleRegistry.isKillerPlayer(player)) {
            ChatDialogueData.DialogueChoice spike = new ChatDialogueData.DialogueChoice();
            spike.text = "【暗中下药】在下一杯酒里掺入致幻假毒";
            spike.costCoins = cfg.spikeCostCoins;
            spike.actionType = "BARTENDER_SPIKE";
            spike.nextLine = 0;
            spike.failLine = "当前无法下药！";
            out.add(spike);
        }
    }

    private static ChatDialogueData.DialogueChoice makeDrinkChoice(String text, String arg, int cost) {
        ChatDialogueData.DialogueChoice c = new ChatDialogueData.DialogueChoice();
        c.text = text;
        c.costCoins = cost;
        c.actionType = "BARTENDER_DRINK";
        c.actionArg = arg;
        c.nextLine = 0;
        c.failLine = "当前无法点酒！";
        return c;
    }

    @Override
    public ActionCheck checkAction(SreNpcEntity npc, ServerPlayer player, String actionType, String actionArg) {
        NpcConfigData.BartenderModuleConfig cfg = npc.getConfig().bartender;
        if (!cfg.enabled) return new ActionCheck(false, "模块未启用");
        long now = player.serverLevel().getGameTime();

        if ("BARTENDER_DRINK".equals(actionType)) {
            if (cfg.maxDrinksPerPlayer > 0
                    && npc.getModulePlayerCount(COUNT_DRINK, player.getUUID()) >= cfg.maxDrinksPerPlayer) {
                return new ActionCheck(false, "今日饮酒限额已满");
            }
            long rem = npc.getModuleCooldownRemainingTicks(COOLDOWN_DRINK, player.getUUID(), now);
            if (rem > 0) return new ActionCheck(false, "醒酒冷却 " + ((rem + 19) / 20) + "s");
            return ActionCheck.OK;
        }

        if ("BARTENDER_TOAST".equals(actionType)) {
            if (!cfg.allowRoundToast) return new ActionCheck(false, "未开放敬酒");
            long rem = npc.getGlobalCooldownRemainingTicks(GLOBAL_TOAST_CD, now);
            if (rem > 0) return new ActionCheck(false, "敬酒冷却 " + ((rem + 19) / 20) + "s");
            return ActionCheck.OK;
        }

        if ("BARTENDER_SPIKE".equals(actionType)) {
            if (!cfg.allowKillerSpike || !NpcModuleRegistry.isKillerPlayer(player)) {
                return new ActionCheck(false, "仅限杀手阵营");
            }
            if (npc.getBarSpikerUuid() != null) {
                return new ActionCheck(false, "酒杯已被动过手脚");
            }
            return ActionCheck.OK;
        }

        return ActionCheck.OK;
    }

    @Override
    public boolean handleAction(SreNpcEntity npc, ServerPlayer player, String actionType,
                                String actionArg, boolean allowOpenReplyDialogue) {
        NpcConfigData.BartenderModuleConfig cfg = npc.getConfig().bartender;
        if (!cfg.enabled) return false;
        long now = player.serverLevel().getGameTime();

        if ("BARTENDER_DRINK".equals(actionType)) {
            npc.setModuleCooldown(COOLDOWN_DRINK, player.getUUID(), now + cfg.cooldownSeconds * 20L);
            npc.incrementModulePlayerCount(COUNT_DRINK, player.getUUID());
            boolean tipsy = (now - npc.getLastDrinkTick(player.getUUID())) < TIPSY_WINDOW_TICKS;
            npc.setLastDrinkTick(player.getUUID(), now);

            UUID spiker = npc.getBarSpikerUuid();
            if (spiker != null && !spiker.equals(player.getUUID())) {
                npc.setBarSpikerUuid(null);
                SREPlayerPoisonComponent poison = SREPlayerPoisonComponent.KEY.get(player);
                if (poison.getPoisonTicks() <= 0) {
                    poison.setFakePoisonTicks(360, spiker);
                }
                SREPlayerMoodComponent mood = SREPlayerMoodComponent.KEY.get(player);
                mood.setMood(Math.max(0.0f, mood.getMood() - 0.20f));
                player.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 160, 0, false, true));
                player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 160, 0, false, true));
                player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.WITCH_DRINK, SoundSource.PLAYERS, 0.85F, 0.9F);
                player.displayClientMessage(Component.literal("这杯酒味道有些不对劲……你感到一阵强烈眩晕！")
                        .withStyle(ChatFormatting.DARK_PURPLE), true);
                npc.setChatterBubble("客人，您脸色怎么突然发白？", 60);
                return true;
            }

            String arg = actionArg == null ? "CALM_TONIC" : actionArg.trim().toUpperCase();
            Item cupItem;
            switch (arg) {
                case "SPRINT_FIZZ" -> {
                    cupItem = TMMItems.CHAMPAGNE;
                    SRERole role = SREGameWorldComponent.KEY.get(player.level()).getRole(player);
                    int maxSprint = role != null ? role.getMaxSprintTime(player) : -1;
                    if (maxSprint > 0 && maxSprint != Integer.MAX_VALUE) {
                        StaminaCommand.setStamina(player, (float) maxSprint, true);
                    }
                    player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 18 * 20, 0, false, true));
                }
                case "KEEN_MARTINI" -> {
                    cupItem = TMMItems.MARTINI;
                    player.removeEffect(MobEffects.BLINDNESS);
                    player.removeEffect(MobEffects.DARKNESS);
                    player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 30 * 20, 0, false, true));
                }
                default -> {
                    cupItem = TMMItems.MOJITO;
                    SREPlayerMoodComponent mood = SREPlayerMoodComponent.KEY.get(player);
                    mood.setMood(mood.getMood() + 0.28f);
                    player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 8 * 20, 0, false, true));
                }
            }
            if (tipsy) {
                player.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 120, 0, false, true));
                player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 120, 0, false, true));
            }
            if (!player.getInventory().contains(new ItemStack(cupItem))) {
                ItemStack glass = new ItemStack(cupItem);
                if (!player.getInventory().add(glass)) {
                    player.drop(glass, false);
                }
            }
            player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.HONEY_DRINK, SoundSource.PLAYERS, 0.85F, 1.15F);
            player.displayClientMessage(Component.literal(tipsy ? "畅饮生效，但连喝两杯有些微醺……" : "特调生效，口感极佳！")
                    .withStyle(tipsy ? ChatFormatting.YELLOW : ChatFormatting.GREEN), true);
            npc.setChatterBubble("请慢用您的特调饮品！", 50);
            return true;
        }

        if ("BARTENDER_TOAST".equals(actionType)) {
            if (!cfg.allowRoundToast) return false;
            npc.setGlobalCooldown(GLOBAL_TOAST_CD, now + cfg.toastCooldownSeconds * 20L);
            List<ServerPlayer> guests = player.serverLevel().getEntitiesOfClass(
                    ServerPlayer.class,
                    npc.getBoundingBox().inflate(cfg.socialRadius),
                    p -> p.isAlive() && !p.isSpectator());
            String buyerName = player.getGameProfile().getName();
            for (ServerPlayer guest : guests) {
                SREPlayerMoodComponent mood = SREPlayerMoodComponent.KEY.get(guest);
                mood.setMood(mood.getMood() + 0.15f);
                guest.displayClientMessage(Component.literal("【吧台举杯】" + buyerName + " 请在场的大家共饮了一轮！")
                        .withStyle(ChatFormatting.GOLD), false);
            }
            player.serverLevel().playSound(null, npc.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.9F, 1.1F);
            npc.setChatterBubble("干杯！感谢 " + buyerName + " 的慷慨买单！", 70);
            return true;
        }

        if ("BARTENDER_SPIKE".equals(actionType)) {
            if (!cfg.allowKillerSpike || !NpcModuleRegistry.isKillerPlayer(player)) return false;
            if (npc.getBarSpikerUuid() != null) return false;
            npc.setBarSpikerUuid(player.getUUID());
            player.displayClientMessage(Component.literal("已在下一杯酒中掺入致幻假毒！下一位饮酒者将中招。")
                    .withStyle(ChatFormatting.DARK_RED), true);
            return true;
        }

        return false;
    }
}
