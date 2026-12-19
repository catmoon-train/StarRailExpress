package net.exmo.sre.npc.patch;
import io.wifi.utils.SreI18n;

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
        return SreI18n.tr("sre.auto.3b3f44c14210");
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
            notes.add(SreI18n.tr("sre.auto.7d00395d1251") + used + "/" + cfg.maxDrinksPerPlayer + SreI18n.tr("sre.auto.4c4162dade0e"));
        } else {
            notes.add(SreI18n.tr("sre.auto.795d8dea929e"));
        }
    }

    @Override
    public void appendServiceChoices(SreNpcEntity npc, ServerPlayer player, List<ChatDialogueData.DialogueChoice> out) {
        NpcConfigData.BartenderModuleConfig cfg = npc.getConfig().bartender;
        out.add(makeDrinkChoice(SreI18n.tr("sre.auto.14e8b354dee2"), "CALM_TONIC", cfg.drinkCostCoins));
        out.add(makeDrinkChoice(SreI18n.tr("sre.auto.6f75f3f6ff1e"), "SPRINT_FIZZ", cfg.drinkCostCoins));
        out.add(makeDrinkChoice(SreI18n.tr("sre.auto.6c55ee027d35"), "KEEN_MARTINI", cfg.drinkCostCoins));

        if (cfg.allowRoundToast) {
            ChatDialogueData.DialogueChoice toast = new ChatDialogueData.DialogueChoice();
            toast.text = SreI18n.tr("sre.auto.cd88c396e8b4");
            toast.costCoins = cfg.toastCostCoins;
            toast.actionType = "BARTENDER_TOAST";
            toast.nextLine = 0;
            toast.failLine = SreI18n.tr("sre.auto.3e948d34e377");
            out.add(toast);
        }

        if (cfg.allowKillerSpike && NpcModuleRegistry.isKillerPlayer(player)) {
            ChatDialogueData.DialogueChoice spike = new ChatDialogueData.DialogueChoice();
            spike.text = SreI18n.tr("sre.auto.a09dad7725d7");
            spike.costCoins = cfg.spikeCostCoins;
            spike.actionType = "BARTENDER_SPIKE";
            spike.nextLine = 0;
            spike.failLine = SreI18n.tr("sre.auto.24382ee2077f");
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
        c.failLine = SreI18n.tr("sre.auto.9738aa317634");
        return c;
    }

    @Override
    public ActionCheck checkAction(SreNpcEntity npc, ServerPlayer player, String actionType, String actionArg) {
        NpcConfigData.BartenderModuleConfig cfg = npc.getConfig().bartender;
        if (!cfg.enabled) return new ActionCheck(false, SreI18n.tr("sre.auto.ec27e8b36fcc"));
        long now = player.serverLevel().getGameTime();

        if ("BARTENDER_DRINK".equals(actionType)) {
            if (cfg.maxDrinksPerPlayer > 0
                    && npc.getModulePlayerCount(COUNT_DRINK, player.getUUID()) >= cfg.maxDrinksPerPlayer) {
                return new ActionCheck(false, SreI18n.tr("sre.auto.a536ed3c0749"));
            }
            long rem = npc.getModuleCooldownRemainingTicks(COOLDOWN_DRINK, player.getUUID(), now);
            if (rem > 0) return new ActionCheck(false, SreI18n.tr("sre.auto.c4ddc6427556") + ((rem + 19) / 20) + "s");
            return ActionCheck.OK;
        }

        if ("BARTENDER_TOAST".equals(actionType)) {
            if (!cfg.allowRoundToast) return new ActionCheck(false, SreI18n.tr("sre.auto.3a22f9d1da85"));
            long rem = npc.getGlobalCooldownRemainingTicks(GLOBAL_TOAST_CD, now);
            if (rem > 0) return new ActionCheck(false, SreI18n.tr("sre.auto.c12f8ab9977e") + ((rem + 19) / 20) + "s");
            return ActionCheck.OK;
        }

        if ("BARTENDER_SPIKE".equals(actionType)) {
            if (!cfg.allowKillerSpike || !NpcModuleRegistry.isKillerPlayer(player)) {
                return new ActionCheck(false, SreI18n.tr("sre.auto.961c36806958"));
            }
            if (npc.getBarSpikerUuid() != null) {
                return new ActionCheck(false, SreI18n.tr("sre.auto.5d61237f1104"));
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
                player.displayClientMessage(Component.translatable("sre.auto.f644bbac37be")
                        .withStyle(ChatFormatting.DARK_PURPLE), true);
                npc.setChatterBubble(Component.translatable("sre.auto.5e3956e31a75"), 60);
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
            player.displayClientMessage((tipsy ? Component.translatable("sre.auto.fabbbba8ae95")
                    : Component.translatable("sre.auto.85ce87bf438a"))
                    .withStyle(tipsy ? ChatFormatting.YELLOW : ChatFormatting.GREEN), true);
            npc.setChatterBubble(Component.translatable("sre.auto.4b89a0d99755"), 50);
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
                guest.displayClientMessage(Component.translatable("sre.auto.a0d3b53de058").append(String.valueOf(buyerName)).append(Component.translatable("sre.auto.c2174e7d4b5f"))
                        .withStyle(ChatFormatting.GOLD), false);
            }
            player.serverLevel().playSound(null, npc.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.9F, 1.1F);
            npc.setChatterBubble(Component.translatable("sre.auto.fc1284a88823").append(buyerName).append(Component.translatable("sre.auto.74ca5c3c362c")), 70);
            return true;
        }

        if ("BARTENDER_SPIKE".equals(actionType)) {
            if (!cfg.allowKillerSpike || !NpcModuleRegistry.isKillerPlayer(player)) return false;
            if (npc.getBarSpikerUuid() != null) return false;
            npc.setBarSpikerUuid(player.getUUID());
            player.displayClientMessage(Component.translatable("sre.auto.ad5a9f7c6879")
                    .withStyle(ChatFormatting.DARK_RED), true);
            return true;
        }

        return false;
    }
}
