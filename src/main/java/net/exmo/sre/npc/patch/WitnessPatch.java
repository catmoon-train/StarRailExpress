package net.exmo.sre.npc.patch;
import io.wifi.utils.SreI18n;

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
import net.minecraft.network.chat.Component;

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
            mem.weaponCategory = SreI18n.tr("sre.auto.465f3fadcdd2");
            mem.weaponDisplay = SreI18n.tr("sre.auto.124d63ca91cd");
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
        return SreI18n.tr("sre.auto.ace58fe43a26");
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
            return SreI18n.tr("sre.auto.bd3c51459137");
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
            return anyBribed ? SreI18n.tr("sre.auto.c597ce64aec3") : SreI18n.tr("sre.auto.bd3c51459137");
        }
        return String.join("\n", formatted);
    }

    private static String formatSingleClue(SreNpcEntity npc, WitnessMemory mem) {
        NpcConfigData.WitnessPatchConfig cfg = npc.getConfig().witness;
        long elapsedSec = Math.max(0L, (npc.level().getGameTime() - mem.witnessedAtTick) / 20L);
        if (mem.corpseDiscovery) {
            return switch (cfg.cluePrecision) {
                case "VAGUE" -> String.format(SreI18n.tr("sre.auto.a3c07b3f96c8"), elapsedSec, mem.directionLabel);
                default -> String.format(SreI18n.tr("sre.auto.2dee99b772d3"), elapsedSec, mem.directionLabel, mem.victimName);
            };
        }
        return switch (cfg.cluePrecision) {
            case "VAGUE" -> String.format(SreI18n.tr("sre.auto.4f15d081858c"),
                    mem.directionLabel, mem.weaponCategory);
            case "EXACT" -> {
                if (cfg.canIdentifyKiller && !mem.apparentName.isEmpty()) {
                    yield String.format(SreI18n.tr("sre.auto.86793cb00159"),
                            elapsedSec, mem.directionLabel, mem.apparentName, mem.weaponDisplay, mem.victimName);
                }
                yield String.format(SreI18n.tr("sre.auto.55405a8c2e47"),
                        elapsedSec, mem.directionLabel, mem.weaponDisplay, mem.victimName);
            }
            default -> String.format(SreI18n.tr("sre.auto.2f0fe46247c8"),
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
        data.title = cfg.name + SreI18n.tr("sre.auto.8fb055d9c92d");
        String clue = buildClueText(npc, mem);

        ChatDialogueData.DialogueLine line = new ChatDialogueData.DialogueLine(
                cfg.name, clue, cfg.nameColor, "");

        boolean canBribe = mem != null && !mem.bribed && cfg.witness.bribeCoins > 0;
        boolean playerIsKiller = SREGameWorldComponent.KEY.get(player.level()).canUseKillerFeatures(player);
        if (canBribe && (playerIsKiller || (mem.killerUuid != null && mem.killerUuid.equals(player.getUUID())))) {
            ChatDialogueData.DialogueChoice bribeChoice = new ChatDialogueData.DialogueChoice();
            bribeChoice.text = SreI18n.tr("sre.auto.deb009654dc0");
            bribeChoice.costCoins = cfg.witness.bribeCoins;
            bribeChoice.actionType = "BRIBE_WITNESS";
            bribeChoice.witnessRequirement = "CAN_BRIBE";
            bribeChoice.failLine = SreI18n.tr("sre.auto.14ed4af15e49");
            line.choices.add(bribeChoice);
        }

        if (!cfg.dialogueId.isEmpty()) {
            ChatDialogueData.DialogueChoice normalTalk = new ChatDialogueData.DialogueChoice();
            normalTalk.text = SreI18n.tr("sre.auto.a5311b6a5509");
            normalTalk.nextDialogue = cfg.dialogueId;
            line.choices.add(normalTalk);
        }

        if (!cfg.trades.isEmpty()) {
            ChatDialogueData.DialogueChoice openTrade = new ChatDialogueData.DialogueChoice();
            openTrade.text = SreI18n.tr("sre.auto.79c66a1ec3ee");
            openTrade.actionType = "OPEN_TRADE";
            line.choices.add(openTrade);
        }

        if (!line.choices.isEmpty()) {
            ChatDialogueData.DialogueChoice leave = new ChatDialogueData.DialogueChoice();
            leave.text = SreI18n.tr("sre.auto.0a5ada90baf0");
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
        npc.setChatterBubble(Component.translatable("sre.auto.e406e21f9035"), 60);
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
            return SreI18n.tr("sre.auto.ea22c55bf153");
        }
        return target.getDisplayName().getString();
    }

    private static String classifyWeapon(ItemStack held, ResourceLocation deathReason) {
        if (held.is(TMMItems.KNIFE) || deathReason.getPath().contains("knife")) return SreI18n.tr("sre.auto.43f9f48a4b8b");
        if (held.is(TMMItems.REVOLVER) || held.is(TMMItems.SNIPER_RIFLE) || deathReason.getPath().contains("gun")
                || deathReason.getPath().contains("revolver") || deathReason.getPath().contains("sniper")) {
            return SreI18n.tr("sre.auto.3466143589e9");
        }
        if (held.is(TMMItems.GRENADE) || deathReason.getPath().contains("grenade")) return SreI18n.tr("sre.auto.1437be0e1cc3");
        return held.isEmpty() ? SreI18n.tr("sre.auto.75aed4be3dd9") : SreI18n.tr("sre.auto.45a7cc14445d");
    }

    public static String computeDirection(Vec3 from, Vec3 to) {
        double dx = to.x - from.x;
        double dz = to.z - from.z;
        double dist = Math.hypot(dx, dz);
        String cardinal;
        if (Math.abs(dx) > Math.abs(dz) * 1.5) {
            cardinal = dx > 0 ? SreI18n.tr("sre.auto.0705b7093b1f") : SreI18n.tr("sre.auto.b08089584fdb");
        } else if (Math.abs(dz) > Math.abs(dx) * 1.5) {
            cardinal = dz > 0 ? SreI18n.tr("sre.auto.38dc983c9587") : SreI18n.tr("sre.auto.30c6f2ef7b94");
        } else {
            cardinal = (dz > 0 ? SreI18n.tr("sre.auto.48029ea20853") : SreI18n.tr("sre.auto.9e08f63a9cf2")) + (dx > 0 ? SreI18n.tr("sre.auto.d9ca5d6eef84") : SreI18n.tr("sre.auto.d62cb2a2a159")) + SreI18n.tr("sre.auto.69c9eb91ff1f");
        }
        return String.format(SreI18n.tr("sre.auto.eef7ab5ca760"), cardinal, dist);
    }

    public static void openWitnessOrDefault(ServerPlayer player, SreNpcEntity npc) {
        ChatDialogueData witnessData = buildInterrogationDialogue(player, npc);
        NpcDialogueSessionManager.openDynamicDialogue(player, witnessData, npc,
                buildClueText(npc, getValidMemory(npc)));
    }
}
