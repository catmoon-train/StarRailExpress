package net.exmo.sre.npc.patch;

import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.morph.MorphApi;
import io.wifi.starrailexpress.morph.MorphAppearance;
import net.exmo.sre.client.chat.ChatDialogueData;
import net.exmo.sre.client.chat.ChatDialogueManager;
import net.exmo.sre.npc.data.NpcConfigData;
import net.exmo.sre.npc.entity.SreNpcEntity;
import net.exmo.sre.npc.runtime.NpcDialogueSessionManager;
import net.exmo.sre.npc.runtime.NpcRuntimeManager;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import org.jetbrains.annotations.Nullable;
import java.util.List;
import java.util.UUID;

/**
 * 目击者拓展补丁：监听邻近谋杀事件并生成线索、供述与贿赂封口交互。
 */
public final class WitnessPatch {

    public static final class WitnessMemory {
        public UUID killerUuid;
        public String apparentName = "";
        public String victimName = "";
        public String weaponCategory = "";
        public String weaponDisplay = "";
        public String directionLabel = "";
        public long witnessedAtTick;
        public boolean bribed = false;
        public boolean corpseDiscovery = false;
    }

    private WitnessPatch() {
    }

    public static void onPlayerMurder(Player victim, @Nullable Player killer, ResourceLocation deathReason) {
        if (!(victim instanceof ServerPlayer serverVictim)) return;
        if (!(serverVictim.level() instanceof ServerLevel serverLevel)) return;
        long gameTick = serverLevel.getGameTime();

        String apparentName = resolveApparentPlayerName(serverLevel, killer);
        ItemStack held = killer != null ? killer.getMainHandItem() : ItemStack.EMPTY;
        String weaponCategory = classifyWeapon(held, deathReason);
        String weaponDisplay = !held.isEmpty() ? held.getHoverName().getString() : weaponCategory;
        Vec3 scenePos = serverVictim.position();

        for (SreNpcEntity npc : NpcRuntimeManager.getNpcsInLevel(serverLevel)) {
            NpcConfigData cfg = npc.getConfig();
            if (!cfg.witness.enabled || !npc.isAlive() || npc.isRemoved()) continue;

            double maxDistSq = cfg.witness.detectRadius * cfg.witness.detectRadius;
            if (npc.distanceToSqr(serverVictim) > maxDistSq) continue;
            if (cfg.witness.requireLineOfSight
                    && !npc.hasLineOfSight(serverVictim)
                    && (killer == null || !npc.hasLineOfSight(killer))) {
                continue;
            }

            WitnessMemory memory = new WitnessMemory();
            memory.killerUuid = killer != null ? killer.getUUID() : null;
            memory.apparentName = apparentName;
            memory.victimName = serverVictim.getGameProfile().getName();
            memory.weaponCategory = weaponCategory;
            memory.weaponDisplay = weaponDisplay;
            memory.directionLabel = computeDirection(npc.position(), scenePos);
            memory.witnessedAtTick = gameTick;
            memory.bribed = false;
            memory.corpseDiscovery = false;

            npc.addWitnessMemory(memory);
            if (cfg.witness.fleeOnWitness) {
                FleePatch.triggerFlee(npc, killer != null ? killer.position() : scenePos, cfg);
            }
            if (cfg.chatter.enabled && !cfg.chatter.witnessPanicLines.isEmpty()) {
                ChatterPatch.sayRandomPanicLine(npc);
            }
            if (cfg.witness.alertNearbyGuards) {
                GuardPatch.onWitnessAlarm(serverLevel, npc, killer, scenePos);
            }
        }
    }

    public static void tickWitness(SreNpcEntity npc) {
        if (!(npc.level() instanceof ServerLevel level)) return;
        npc.pruneExpiredWitnessMemories();

        NpcConfigData cfg = npc.getConfig();
        if (!cfg.witness.enabled || !cfg.witness.discoverCorpses || npc.tickCount % 20 != 0) {
            return;
        }

        List<PlayerBodyEntity> bodies = level.getEntitiesOfClass(
                PlayerBodyEntity.class,
                npc.getBoundingBox().inflate(cfg.witness.detectRadius));
        for (PlayerBodyEntity body : bodies) {
            if (npc.hasSeenCorpse(body.getId())) continue;
            if (cfg.witness.requireLineOfSight && !npc.hasLineOfSight(body)) continue;

            npc.markCorpseSeen(body.getId());
            String victimName = resolveVictimName(body);
            WitnessMemory mem = new WitnessMemory();
            mem.victimName = victimName;
            mem.weaponCategory = "不明死因";
            mem.weaponDisplay = "现场遗体";
            mem.directionLabel = computeDirection(npc.position(), body.position());
            mem.witnessedAtTick = level.getGameTime();
            mem.corpseDiscovery = true;
            npc.addWitnessMemory(mem);

            if (cfg.witness.fleeOnWitness) {
                FleePatch.triggerFlee(npc, body.position(), cfg);
            }
            if (cfg.chatter.enabled && !cfg.chatter.witnessPanicLines.isEmpty()) {
                ChatterPatch.sayRandomPanicLine(npc);
            }
            if (cfg.witness.alertNearbyGuards) {
                GuardPatch.onWitnessAlarm(level, npc, null, body.position());
            }
            break;
        }
    }

    private static String resolveVictimName(PlayerBodyEntity body) {
        String owner = body.getComponent() != null ? body.getComponent().getOwnerName() : null;
        if (owner != null && !owner.isBlank() && !owner.startsWith("trl:")) {
            return owner;
        }
        if (body.hasCustomName() && body.getCustomName() != null) {
            return body.getCustomName().getString();
        }
        return "遇害者";
    }

    public static List<WitnessMemory> getValidMemories(SreNpcEntity npc) {
        npc.pruneExpiredWitnessMemories();
        return npc.getWitnessMemoriesSnapshot();
    }

    public static @Nullable WitnessMemory getValidMemory(SreNpcEntity npc) {
        List<WitnessMemory> list = getValidMemories(npc);
        return list.isEmpty() ? null : list.get(list.size() - 1);
    }

    public static String buildClueText(SreNpcEntity npc, @Nullable WitnessMemory latest) {
        List<WitnessMemory> all = getValidMemories(npc);
        if (all.isEmpty() && latest == null) {
            return "刚才一切都很平静，我没注意到异常。";
        }
        List<WitnessMemory> source = all.isEmpty() ? List.of(latest) : all;
        List<String> formatted = new java.util.ArrayList<>();
        boolean anyBribed = false;
        for (WitnessMemory mem : source) {
            if (mem == null) continue;
            if (mem.bribed) {
                anyBribed = true;
                continue;
            }
            formatted.add(formatSingleClue(npc, mem));
        }
        if (formatted.isEmpty()) {
            return anyBribed ? "……我什么都没看见，别再问了！" : "刚才一切都很平静，我没注意到异常。";
        }
        return String.join("\n", formatted);
    }

    private static String formatSingleClue(SreNpcEntity npc, WitnessMemory mem) {
        NpcConfigData.WitnessPatchConfig cfg = npc.getConfig().witness;
        long elapsedSec = Math.max(0L, (npc.level().getGameTime() - mem.witnessedAtTick) / 20L);
        if (mem.corpseDiscovery) {
            return switch (cfg.cluePrecision) {
                case "VAGUE" -> String.format("大约 %d 秒前，我在%s好像看到有人倒在地上！", elapsedSec, mem.directionLabel);
                default -> String.format("大约 %d 秒前，我在%s发现了 %s 的遗体！", elapsedSec, mem.directionLabel, mem.victimName);
            };
        }
        return switch (cfg.cluePrecision) {
            case "VAGUE" -> String.format("刚才我看到有人在%s附近拿着%s行凶，吓死我了！",
                    mem.directionLabel, mem.weaponCategory);
            case "EXACT" -> {
                if (cfg.canIdentifyKiller && !mem.apparentName.isEmpty()) {
                    yield String.format("大约 %d 秒前，我在%s看到【%s】用「%s」袭击了 %s！",
                            elapsedSec, mem.directionLabel, mem.apparentName, mem.weaponDisplay, mem.victimName);
                }
                yield String.format("大约 %d 秒前，我在%s看到凶手用「%s」袭击了 %s！",
                        elapsedSec, mem.directionLabel, mem.weaponDisplay, mem.victimName);
            }
            default -> String.format("大约 %d 秒前，我亲眼看见 %s 在%s被「%s」袭击了！",
                    elapsedSec, mem.victimName, mem.directionLabel, mem.weaponDisplay);
        };
    }

    public static ChatDialogueData buildInterrogationDialogue(ServerPlayer player, SreNpcEntity npc) {
        NpcConfigData cfg = npc.getConfig();
        String customId = cfg.witness.interrogateDialogueId;
        if (customId != null && !customId.isEmpty() && player.getServer() != null) {
            ChatDialogueData configured = ChatDialogueManager.getInstance(player.getServer()).get(customId);
            if (configured != null) {
                return configured;
            }
        }

        WitnessMemory mem = getValidMemory(npc);
        ChatDialogueData data = new ChatDialogueData();
        data.id = "__witness__:" + npc.getId();
        data.title = cfg.name + " - 目击证词";
        String clue = buildClueText(npc, mem);

        ChatDialogueData.DialogueLine line = new ChatDialogueData.DialogueLine(
                cfg.name, clue, cfg.nameColor, "");

        boolean canBribe = mem != null && !mem.bribed && cfg.witness.bribeCoins > 0;
        boolean playerIsKiller = SREGameWorldComponent.KEY.get(player.level()).canUseKillerFeatures(player);
        if (canBribe && (playerIsKiller || (mem.killerUuid != null && mem.killerUuid.equals(player.getUUID())))) {
            ChatDialogueData.DialogueChoice bribeChoice = new ChatDialogueData.DialogueChoice();
            bribeChoice.text = "封口费：让我忘记这件事";
            bribeChoice.costCoins = cfg.witness.bribeCoins;
            bribeChoice.actionType = "BRIBE_WITNESS";
            bribeChoice.witnessRequirement = "CAN_BRIBE";
            bribeChoice.failLine = "你的金币不够支付封口费！";
            line.choices.add(bribeChoice);
        }

        if (!cfg.dialogueId.isEmpty()) {
            ChatDialogueData.DialogueChoice normalTalk = new ChatDialogueData.DialogueChoice();
            normalTalk.text = "聊聊别的事情";
            normalTalk.nextDialogue = cfg.dialogueId;
            line.choices.add(normalTalk);
        }

        if (!cfg.trades.isEmpty()) {
            ChatDialogueData.DialogueChoice openTrade = new ChatDialogueData.DialogueChoice();
            openTrade.text = "查看交易";
            openTrade.actionType = "OPEN_TRADE";
            line.choices.add(openTrade);
        }

        if (!line.choices.isEmpty()) {
            ChatDialogueData.DialogueChoice leave = new ChatDialogueData.DialogueChoice();
            leave.text = "离开";
            leave.nextLine = -1;
            line.choices.add(leave);
        }

        data.lines.add(line);
        data.normalize();
        return data;
    }

    public static void handleBribe(ServerPlayer player, SreNpcEntity npc) {
        List<WitnessMemory> list = getValidMemories(npc);
        if (list.isEmpty()) return;
        for (WitnessMemory mem : list) {
            mem.bribed = true;
        }
        npc.refreshWitnessAlertState();
        npc.setChatterBubble("（收下金币，装作什么都没看到）", 60);
    }

    public static String resolveApparentPlayerName(ServerLevel level, @Nullable Player target) {
        if (target == null) return "";
        MorphAppearance appearance = MorphApi.getAppearance(target);
        if (appearance != null && !appearance.isNone()) {
            if (appearance.targetPlayer() != null && level.getServer() != null) {
                Player disguised = level.getServer().getPlayerList().getPlayer(appearance.targetPlayer());
                if (disguised != null) {
                    return disguised.getName().getString();
                }
                var cached = level.getServer().getProfileCache() != null
                        ? level.getServer().getProfileCache().get(appearance.targetPlayer())
                        : java.util.Optional.<com.mojang.authlib.GameProfile>empty();
                if (cached.isPresent()) {
                    return cached.get().getName();
                }
            }
            return "伪装者";
        }
        return target.getDisplayName().getString();
    }

    private static String classifyWeapon(ItemStack held, ResourceLocation deathReason) {
        if (held.is(TMMItems.KNIFE) || deathReason.getPath().contains("knife")) return "利刃";
        if (held.is(TMMItems.REVOLVER) || held.is(TMMItems.SNIPER_RIFLE) || deathReason.getPath().contains("gun")
                || deathReason.getPath().contains("revolver") || deathReason.getPath().contains("sniper")) {
            return "枪械";
        }
        if (held.is(TMMItems.GRENADE) || deathReason.getPath().contains("grenade")) return "爆炸物";
        return held.isEmpty() ? "危险物品" : "器械";
    }

    public static String computeDirection(Vec3 from, Vec3 to) {
        double dx = to.x - from.x;
        double dz = to.z - from.z;
        double dist = Math.hypot(dx, dz);
        String cardinal;
        if (Math.abs(dx) > Math.abs(dz) * 1.5) {
            cardinal = dx > 0 ? "东侧" : "西侧";
        } else if (Math.abs(dz) > Math.abs(dx) * 1.5) {
            cardinal = dz > 0 ? "南侧" : "北侧";
        } else {
            cardinal = (dz > 0 ? "南" : "北") + (dx > 0 ? "东" : "西") + "侧";
        }
        return String.format("%s（约 %.0f 格外）", cardinal, dist);
    }

    public static void openWitnessOrDefault(ServerPlayer player, SreNpcEntity npc) {
        ChatDialogueData witnessData = buildInterrogationDialogue(player, npc);
        NpcDialogueSessionManager.openDynamicDialogue(player, witnessData, npc,
                buildClueText(npc, getValidMemory(npc)));
    }
}
