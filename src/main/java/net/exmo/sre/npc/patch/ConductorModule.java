package net.exmo.sre.npc.patch;
import io.wifi.utils.SreI18n;

import io.wifi.starrailexpress.cca.SREPlayerTaskComponent;
import io.wifi.starrailexpress.content.block_entity.DoorBlockEntity;
import net.exmo.sre.client.chat.ChatDialogueData;
import net.exmo.sre.npc.data.NpcConfigData;
import net.exmo.sre.npc.entity.SreNpcEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.chunk.LevelChunk;
import org.agmas.noellesroles.game.roles.neutral.daywalker.DaywalkerRole;

import java.util.ArrayList;
import java.util.List;

/**
 * 列车乘务长模块：巡检周围车门异常与破门痕、复位卡死/爆破门、调换任务（不发奖）以及杀手紧急锁厢反制。
 */
public final class ConductorModule implements NpcModule {

    private static final String GLOBAL_DOOR_CD = "conductor_door_cd";
    private static final String GLOBAL_LOCKDOWN_CD = "conductor_lockdown_cd";
    private static final String COOLDOWN_REROLL = "conductor_reroll";
    private static final String COUNT_REROLL = "conductor_rerolls";

    @Override
    public String id() {
        return "conductor";
    }

    @Override
    public String displayName() {
        return SreI18n.tr("sre.auto.6237a416ed06");
    }

    @Override
    public boolean isEnabled(NpcConfigData config) {
        return config != null && config.conductor != null && config.conductor.enabled;
    }

    @Override
    public boolean isInteractiveService(NpcConfigData config) {
        return isEnabled(config);
    }

    @Override
    public void appendServiceGreeting(SreNpcEntity npc, ServerPlayer player, List<String> notes) {
        NpcConfigData.ConductorModuleConfig cfg = npc.getConfig().conductor;
        List<DoorBlockEntity> doors = findNearbyLowerDoors(npc, cfg.doorRadius);
        int jammed = 0;
        int blasted = 0;
        int tampered = 0;
        for (DoorBlockEntity d : doors) {
            if (d.isJammed()) jammed++;
            if (d.isBlasted()) blasted++;
            if (d.getTamperedTool() > 0) tampered++;
        }
        if (jammed == 0 && blasted == 0 && tampered == 0) {
            notes.add(SreI18n.tr("sre.auto.bacb3dac6214") + doors.size() + SreI18n.tr("sre.auto.bd55a727998e"));
        } else {
            notes.add(String.format(SreI18n.tr("sre.auto.56e4f4bcbe97"),
                    jammed, blasted, tampered));
        }
    }

    @Override
    public void appendServiceChoices(SreNpcEntity npc, ServerPlayer player, List<ChatDialogueData.DialogueChoice> out) {
        NpcConfigData.ConductorModuleConfig cfg = npc.getConfig().conductor;
        ChatDialogueData.DialogueChoice unlock = new ChatDialogueData.DialogueChoice();
        unlock.text = SreI18n.tr("sre.auto.ca2229672d85");
        unlock.costCoins = cfg.doorServiceCostCoins;
        unlock.actionType = "CONDUCTOR_UNLOCK_DOORS";
        unlock.nextLine = 0;
        unlock.failLine = SreI18n.tr("sre.auto.d9b0aac53536");
        out.add(unlock);

        if (cfg.allowTaskReroll) {
            ChatDialogueData.DialogueChoice reroll = new ChatDialogueData.DialogueChoice();
            reroll.text = SreI18n.tr("sre.auto.caf76a8ef48c");
            reroll.costCoins = cfg.rerollTaskCostCoins;
            reroll.actionType = "CONDUCTOR_REROLL_TASK";
            reroll.nextLine = 0;
            reroll.failLine = SreI18n.tr("sre.auto.df5e17b7bbbb");
            out.add(reroll);
        }

        if (cfg.allowKillerLockdown && NpcModuleRegistry.isKillerPlayer(player)) {
            ChatDialogueData.DialogueChoice lock = new ChatDialogueData.DialogueChoice();
            lock.text = SreI18n.tr("sre.auto.3f122ca18aee") + cfg.lockdownSeconds + SreI18n.tr("sre.auto.585d9c5a96a3");
            lock.costCoins = cfg.lockdownCostCoins;
            lock.actionType = "CONDUCTOR_LOCKDOWN";
            lock.nextLine = 0;
            lock.failLine = SreI18n.tr("sre.auto.445bcf04f116");
            out.add(lock);
        }
    }

    @Override
    public ActionCheck checkAction(SreNpcEntity npc, ServerPlayer player, String actionType, String actionArg) {
        NpcConfigData.ConductorModuleConfig cfg = npc.getConfig().conductor;
        if (!cfg.enabled) return new ActionCheck(false, SreI18n.tr("sre.auto.ec27e8b36fcc"));
        long now = player.serverLevel().getGameTime();

        if ("CONDUCTOR_UNLOCK_DOORS".equals(actionType)) {
            long rem = npc.getGlobalCooldownRemainingTicks(GLOBAL_DOOR_CD, now);
            if (rem > 0) return new ActionCheck(false, SreI18n.tr("sre.auto.5252f7859aaa") + ((rem + 19) / 20) + "s");
            boolean hasBroken = false;
            for (DoorBlockEntity d : findNearbyLowerDoors(npc, cfg.doorRadius)) {
                if (d.isJammed() || (cfg.repairBlastedDoors && d.isBlasted())) {
                    hasBroken = true;
                    break;
                }
            }
            if (!hasBroken) return new ActionCheck(false, SreI18n.tr("sre.auto.9921a3002af7"));
            return ActionCheck.OK;
        }

        if ("CONDUCTOR_REROLL_TASK".equals(actionType)) {
            if (!cfg.allowTaskReroll) return new ActionCheck(false, SreI18n.tr("sre.auto.217099c87bd9"));
            if (cfg.maxRerollsPerPlayer > 0
                    && npc.getModulePlayerCount(COUNT_REROLL, player.getUUID()) >= cfg.maxRerollsPerPlayer) {
                return new ActionCheck(false, SreI18n.tr("sre.auto.66bbac312429"));
            }
            long rem = npc.getModuleCooldownRemainingTicks(COOLDOWN_REROLL, player.getUUID(), now);
            if (rem > 0) return new ActionCheck(false, SreI18n.tr("sre.auto.bed5b77a5479") + ((rem + 19) / 20) + "s");
            SREPlayerTaskComponent taskComp = SREPlayerTaskComponent.KEY.get(player);
            if (taskComp.tasks.isEmpty()) return new ActionCheck(false, SreI18n.tr("sre.auto.d919d107da85"));
            return ActionCheck.OK;
        }

        if ("CONDUCTOR_LOCKDOWN".equals(actionType)) {
            if (!cfg.allowKillerLockdown || !NpcModuleRegistry.isKillerPlayer(player)) {
                return new ActionCheck(false, SreI18n.tr("sre.auto.961c36806958"));
            }
            long rem = npc.getGlobalCooldownRemainingTicks(GLOBAL_LOCKDOWN_CD, now);
            if (rem > 0) return new ActionCheck(false, SreI18n.tr("sre.auto.a5c7740f07d3") + ((rem + 19) / 20) + "s");
            if (findNearbyLowerDoors(npc, cfg.doorRadius).isEmpty()) {
                return new ActionCheck(false, SreI18n.tr("sre.auto.a327c9bf3089"));
            }
            return ActionCheck.OK;
        }

        return ActionCheck.OK;
    }

    @Override
    public boolean handleAction(SreNpcEntity npc, ServerPlayer player, String actionType,
                                String actionArg, boolean allowOpenReplyDialogue) {
        NpcConfigData.ConductorModuleConfig cfg = npc.getConfig().conductor;
        if (!cfg.enabled) return false;
        long now = player.serverLevel().getGameTime();

        if ("CONDUCTOR_UNLOCK_DOORS".equals(actionType)) {
            int fixed = 0;
            for (DoorBlockEntity d : findNearbyLowerDoors(npc, cfg.doorRadius)) {
                boolean changed = false;
                if (d.isJammed()) {
                    d.setJammed(0);
                    changed = true;
                }
                if (cfg.repairBlastedDoors && d.isBlasted()) {
                    d.setBlasted(false);
                    if (d.isOpen()) d.toggle(true);
                    changed = true;
                }
                if (changed) {
                    d.sync();
                    fixed++;
                }
            }
            if (fixed <= 0) return false;
            npc.setGlobalCooldown(GLOBAL_DOOR_CD, now + cfg.doorCooldownSeconds * 20L);
            player.serverLevel().playSound(null, npc.blockPosition(), SoundEvents.IRON_DOOR_OPEN, SoundSource.BLOCKS, 1.0F, 1.1F);
            player.displayClientMessage(Component.translatable("sre.auto.80aacbcfb852").append(String.valueOf(fixed)).append(Component.translatable("sre.auto.dd0739224e62")).withStyle(ChatFormatting.GREEN), true);
            npc.setChatterBubble(Component.translatable("sre.auto.d7bfc94d1899"), 60);
            return true;
        }

        if ("CONDUCTOR_REROLL_TASK".equals(actionType)) {
            if (!cfg.allowTaskReroll) return false;
            if (!DaywalkerRole.skipCurrentTask(player)) return false;
            npc.setModuleCooldown(COOLDOWN_REROLL, player.getUUID(), now + cfg.rerollCooldownSeconds * 20L);
            npc.incrementModulePlayerCount(COUNT_REROLL, player.getUUID());
            player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.PLAYERS, 0.8F, 1.2F);
            player.displayClientMessage(Component.translatable("sre.auto.75e31f511ec5").withStyle(ChatFormatting.AQUA), true);
            npc.setChatterBubble(Component.translatable("sre.auto.6ebc0ad9c6aa"), 50);
            return true;
        }

        if ("CONDUCTOR_LOCKDOWN".equals(actionType)) {
            if (!cfg.allowKillerLockdown || !NpcModuleRegistry.isKillerPlayer(player)) return false;
            List<DoorBlockEntity> doors = findNearbyLowerDoors(npc, cfg.doorRadius);
            if (doors.isEmpty()) return false;
            int lockTicks = cfg.lockdownSeconds * 20;
            for (DoorBlockEntity d : doors) {
                if (d.isBlasted()) continue;
                if (d.isOpen()) {
                    d.toggle(true);
                }
                d.setJammed(lockTicks);
                d.sync();
            }
            npc.setGlobalCooldown(GLOBAL_LOCKDOWN_CD, now + cfg.lockdownCooldownSeconds * 20L);
            player.serverLevel().playSound(null, npc.blockPosition(), SoundEvents.IRON_DOOR_CLOSE, SoundSource.BLOCKS, 1.0F, 0.7F);
            player.displayClientMessage(Component.translatable("sre.auto.537b6accb95e").append(String.valueOf(cfg.lockdownSeconds)).append(Component.translatable("sre.auto.5b1efdd2507e"))
                    .withStyle(ChatFormatting.DARK_RED), true);
            npc.setChatterBubble(Component.translatable("sre.auto.9acc4bc6f60e"), 70);
            return true;
        }

        return false;
    }

    private static List<DoorBlockEntity> findNearbyLowerDoors(SreNpcEntity npc, double radius) {
        List<DoorBlockEntity> out = new ArrayList<>();
        if (!(npc.level() instanceof ServerLevel level)) return out;
        BlockPos origin = npc.blockPosition();
        double maxSq = radius * radius;
        int minCx = (int) Math.floor((origin.getX() - radius) / 16.0);
        int maxCx = (int) Math.floor((origin.getX() + radius) / 16.0);
        int minCz = (int) Math.floor((origin.getZ() - radius) / 16.0);
        int maxCz = (int) Math.floor((origin.getZ() + radius) / 16.0);

        for (int cx = minCx; cx <= maxCx; cx++) {
            for (int cz = minCz; cz <= maxCz; cz++) {
                if (!level.hasChunk(cx, cz)) continue;
                LevelChunk chunk = level.getChunk(cx, cz);
                for (BlockEntity be : chunk.getBlockEntities().values()) {
                    if (!(be instanceof DoorBlockEntity door)) continue;
                    if (door.getBlockPos().distSqr(origin) > maxSq) continue;
                    BlockState st = door.getBlockState();
                    if (st.getOptionalValue(BlockStateProperties.DOUBLE_BLOCK_HALF).orElse(DoubleBlockHalf.LOWER) == DoubleBlockHalf.UPPER) {
                        continue;
                    }
                    out.add(door);
                }
            }
        }
        return out;
    }
}
