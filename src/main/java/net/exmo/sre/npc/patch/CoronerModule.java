package net.exmo.sre.npc.patch;

import io.wifi.starrailexpress.cca.PlayerBodyEntityComponent;
import io.wifi.starrailexpress.cca.SREPlayerPoisonComponent;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import net.exmo.sre.client.chat.ChatDialogueData;
import net.exmo.sre.npc.data.NpcConfigData;
import net.exmo.sre.npc.entity.SreNpcEntity;
import net.exmo.sre.npc.runtime.NpcDialogueSessionManager;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * 法医验尸官模块：鉴定附近遗体死亡类别/时长与假尸真伪、提供自身毒理筛查，及杀手销毁物证反制。
 */
public final class CoronerModule implements NpcModule {

    private static final String COOLDOWN_AUTOPSY = "coroner_autopsy";
    private static final String COOLDOWN_TOX = "coroner_tox";
    private static final String COUNT_AUTOPSY = "coroner_autopsies";

    @Override
    public String id() {
        return "coroner";
    }

    @Override
    public String displayName() {
        return "法医验尸";
    }

    @Override
    public boolean isEnabled(NpcConfigData config) {
        return config != null && config.coroner != null && config.coroner.enabled;
    }

    @Override
    public boolean isInteractiveService(NpcConfigData config) {
        return isEnabled(config);
    }

    @Override
    public void onReset(SreNpcEntity npc) {
        npc.clearTamperedCorpses();
    }

    @Override
    public void appendServiceGreeting(SreNpcEntity npc, ServerPlayer player, List<String> notes) {
        NpcConfigData.CoronerModuleConfig cfg = npc.getConfig().coroner;
        PlayerBodyEntity body = findNearestBody(npc, cfg.autopsyRadius);
        if (body != null) {
            notes.add("法医工具箱就绪：检验区 " + String.format("%.0f", cfg.autopsyRadius) + " 格内存在待检遗体。");
        } else {
            notes.add("法医工具箱就绪：当前检验范围内暂未发现遗体，仍可进行毒理自检。");
        }
    }

    @Override
    public void appendServiceChoices(SreNpcEntity npc, ServerPlayer player, List<ChatDialogueData.DialogueChoice> out) {
        NpcConfigData.CoronerModuleConfig cfg = npc.getConfig().coroner;
        ChatDialogueData.DialogueChoice autopsy = new ChatDialogueData.DialogueChoice();
        autopsy.text = "申请现场遗体尸检（死因类别/死亡时长/真伪）";
        autopsy.costCoins = cfg.autopsyCostCoins;
        autopsy.actionType = "CORONER_AUTOPSY";
        autopsy.nextLine = -1;
        autopsy.failLine = "当前无法进行尸检！";
        out.add(autopsy);

        ChatDialogueData.DialogueChoice tox = new ChatDialogueData.DialogueChoice();
        tox.text = "自身体表毒理筛查";
        tox.costCoins = cfg.toxScreenCostCoins;
        tox.actionType = "CORONER_TOX_SCREEN";
        tox.nextLine = 0;
        tox.failLine = "当前无法进行毒理筛查！";
        out.add(tox);

        if (cfg.allowKillerTamper && NpcModuleRegistry.isKillerPlayer(player)) {
            ChatDialogueData.DialogueChoice tamper = new ChatDialogueData.DialogueChoice();
            tamper.text = "【暗中销毁】用酸液破坏附近遗体创口物证";
            tamper.costCoins = cfg.tamperCostCoins;
            tamper.actionType = "CORONER_TAMPER";
            tamper.nextLine = 0;
            tamper.failLine = "当前无法销毁物证！";
            out.add(tamper);
        }
    }

    @Override
    public ActionCheck checkAction(SreNpcEntity npc, ServerPlayer player, String actionType, String actionArg) {
        NpcConfigData.CoronerModuleConfig cfg = npc.getConfig().coroner;
        if (!cfg.enabled) return new ActionCheck(false, "模块未启用");
        long now = player.serverLevel().getGameTime();

        if ("CORONER_AUTOPSY".equals(actionType)) {
            if (cfg.maxAutopsiesPerPlayer > 0
                    && npc.getModulePlayerCount(COUNT_AUTOPSY, player.getUUID()) >= cfg.maxAutopsiesPerPlayer) {
                return new ActionCheck(false, "验尸次数已用尽");
            }
            long rem = npc.getModuleCooldownRemainingTicks(COOLDOWN_AUTOPSY, player.getUUID(), now);
            if (rem > 0) return new ActionCheck(false, "冷却中 " + ((rem + 19) / 20) + "s");
            if (findNearestBody(npc, cfg.autopsyRadius) == null) {
                return new ActionCheck(false, "附近无遗体可检");
            }
            return ActionCheck.OK;
        }
        if ("CORONER_TOX_SCREEN".equals(actionType)) {
            long rem = npc.getModuleCooldownRemainingTicks(COOLDOWN_TOX, player.getUUID(), now);
            if (rem > 0) return new ActionCheck(false, "冷却中 " + ((rem + 19) / 20) + "s");
            return ActionCheck.OK;
        }
        if ("CORONER_TAMPER".equals(actionType)) {
            if (!cfg.allowKillerTamper || !NpcModuleRegistry.isKillerPlayer(player)) {
                return new ActionCheck(false, "仅限杀手阵营");
            }
            if (findNearestUntamperedBody(npc, cfg.autopsyRadius) == null) {
                return new ActionCheck(false, "附近无可销毁遗体");
            }
            return ActionCheck.OK;
        }
        return ActionCheck.OK;
    }

    @Override
    public boolean handleAction(SreNpcEntity npc, ServerPlayer player, String actionType,
                                String actionArg, boolean allowOpenReplyDialogue) {
        NpcConfigData fullCfg = npc.getConfig();
        NpcConfigData.CoronerModuleConfig cfg = fullCfg.coroner;
        if (!cfg.enabled) return false;
        long now = player.serverLevel().getGameTime();

        if ("CORONER_AUTOPSY".equals(actionType)) {
            PlayerBodyEntity body = findNearestBody(npc, cfg.autopsyRadius);
            if (body == null) return false;
            npc.setModuleCooldown(COOLDOWN_AUTOPSY, player.getUUID(), now + cfg.cooldownSeconds * 20L);
            npc.incrementModulePlayerCount(COUNT_AUTOPSY, player.getUUID());

            String report = buildAutopsyReport(npc, cfg, body);
            player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 0.9F, 1.0F);
            npc.setChatterBubble("尸检报告已经整理完毕。", 60);

            if (allowOpenReplyDialogue) {
                ChatDialogueData reply = new ChatDialogueData();
                reply.id = "__coroner_reply__:" + npc.getId();
                reply.title = fullCfg.name + " - 法医验尸报告";
                ChatDialogueData.DialogueLine line = new ChatDialogueData.DialogueLine(
                        fullCfg.name, report, fullCfg.nameColor, "");
                ChatDialogueData.DialogueChoice back = new ChatDialogueData.DialogueChoice();
                back.text = "返回法医菜单";
                back.actionType = "OPEN_MODULE_HUB";
                line.choices.add(back);
                ChatDialogueData.DialogueChoice close = new ChatDialogueData.DialogueChoice();
                close.text = "收起报告";
                close.nextLine = -1;
                line.choices.add(close);
                reply.lines.add(line);
                reply.normalize();
                NpcDialogueSessionManager.openDynamicDialogue(player, reply, npc, "");
            } else {
                player.displayClientMessage(Component.literal("【法医报告】" + report).withStyle(ChatFormatting.LIGHT_PURPLE), false);
            }
            return true;
        }

        if ("CORONER_TOX_SCREEN".equals(actionType)) {
            npc.setModuleCooldown(COOLDOWN_TOX, player.getUUID(), now + 20L * 20L);
            SREPlayerPoisonComponent poison = SREPlayerPoisonComponent.KEY.get(player);
            if (poison.getPoisonTicks() > 0) {
                if (poison.fakePoison) {
                    player.displayClientMessage(Component.literal("【毒理筛查】检出非致命致幻假毒，仅引发心悸，不会致死。")
                            .withStyle(ChatFormatting.YELLOW), false);
                } else {
                    player.displayClientMessage(Component.literal("【毒理危急】检出高浓度致命神经毒素！请立即寻找船医解毒！")
                            .withStyle(ChatFormatting.RED), false);
                }
            } else {
                player.displayClientMessage(Component.literal("【毒理筛查】血液检测一切正常，未发现残留毒素。")
                        .withStyle(ChatFormatting.GREEN), false);
            }
            npc.setChatterBubble("毒理试纸结果已交付。", 50);
            return true;
        }

        if ("CORONER_TAMPER".equals(actionType)) {
            if (!cfg.allowKillerTamper || !NpcModuleRegistry.isKillerPlayer(player)) return false;
            PlayerBodyEntity body = findNearestUntamperedBody(npc, cfg.autopsyRadius);
            if (body == null) return false;
            npc.markCorpseTampered(body.getId());
            player.serverLevel().playSound(null, body.blockPosition(), SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.5F, 1.4F);
            player.displayClientMessage(Component.literal("已腐蚀该遗体创口物证，法医将无法读取其死因与死亡时间！")
                    .withStyle(ChatFormatting.DARK_RED), true);
            npc.setChatterBubble("奇怪……药箱里怎么少了瓶腐蚀试剂？", 60);
            return true;
        }

        return false;
    }

    private static String buildAutopsyReport(SreNpcEntity npc, NpcConfigData.CoronerModuleConfig cfg, PlayerBodyEntity body) {
        PlayerBodyEntityComponent comp = body.getComponent();
        String victim = comp.getOwnerName();
        if (victim == null || victim.isBlank() || victim.startsWith("trl:")) {
            victim = body.hasCustomName() && body.getCustomName() != null
                    ? body.getCustomName().getString() : "无名乘员";
        }
        if (npc.isCorpseTampered(body.getId())) {
            return "【物证损毁】遗体（" + victim + "）创口已被强酸试剂腐蚀破坏，无法鉴定死因类别与死亡时间！";
        }
        if (cfg.allowDetectFakeBody && comp.isFakeBody) {
            return "【法医警告】经详细化验，这具「" + victim + "」体表没有真实生理代谢痕迹，是一具伪造的假尸体！";
        }
        int deadSec = Math.max(0, body.tickCount / 20);
        String freshness = deadSec < 30 ? "余温尚存" : (deadSec < 120 ? "已出现尸僵" : "遗体已完全冰冷");
        String category = classifyDeathReason(comp.getDeathReason());
        // 严禁在此输出 comp.getKillerUuid()，防止直接点破真凶破坏推理对抗
        return String.format("死者：%s｜预估死亡约 %d 秒（%s）｜死因鉴定：%s。",
                victim, deadSec, freshness, category);
    }

    private static String classifyDeathReason(String raw) {
        if (raw == null || raw.isBlank()) return "不明外力/突发身亡";
        String lower = raw.toLowerCase(Locale.ROOT);
        if (lower.contains("knife") || lower.contains("sword") || lower.contains("katana")
                || lower.contains("spear") || lower.contains("axe") || lower.contains("blade") || lower.contains("needle")) {
            return "尖锐利器穿刺/割裂伤";
        }
        if (lower.contains("revolver") || lower.contains("gun") || lower.contains("shot")
                || lower.contains("sniper") || lower.contains("derringer") || lower.contains("arrow")) {
            return "高速弹丸/枪械贯穿伤";
        }
        if (lower.contains("poison") || lower.contains("radiation") || lower.contains("infected")) {
            return "剧毒或生化制剂急性衰竭";
        }
        if (lower.contains("grenade") || lower.contains("bomb") || lower.contains("c4") || lower.contains("explosion")) {
            return "高能爆炸冲击震荡伤";
        }
        if (lower.contains("bat") || lower.contains("nunchuck") || lower.contains("mace") || lower.contains("crush")) {
            return "重型钝器猛烈击打伤";
        }
        if (lower.contains("burn") || lower.contains("fire") || lower.contains("lava")) {
            return "高温灼烧伤";
        }
        return "非自然突发致死";
    }

    private static PlayerBodyEntity findNearestBody(SreNpcEntity npc, double radius) {
        if (!(npc.level() instanceof ServerLevel level)) return null;
        return level.getEntitiesOfClass(PlayerBodyEntity.class, npc.getBoundingBox().inflate(radius))
                .stream()
                .min(Comparator.comparingDouble(npc::distanceToSqr))
                .orElse(null);
    }

    private static PlayerBodyEntity findNearestUntamperedBody(SreNpcEntity npc, double radius) {
        if (!(npc.level() instanceof ServerLevel level)) return null;
        return level.getEntitiesOfClass(PlayerBodyEntity.class, npc.getBoundingBox().inflate(radius))
                .stream()
                .filter(b -> !npc.isCorpseTampered(b.getId()))
                .min(Comparator.comparingDouble(npc::distanceToSqr))
                .orElse(null);
    }
}
