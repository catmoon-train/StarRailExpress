/*
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package pro.fazeclan.river.stupid_express.modifier.split_personality.cca;

import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.ServerTickRateManager;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemCooldowns;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.noellesroles.game.roles.killer.manipulator.InControlCCA;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;
import org.ladysnake.cca.api.v3.component.tick.ClientTickingComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
import pro.fazeclan.river.stupid_express.StupidExpress;
import pro.fazeclan.river.stupid_express.constants.SEModifiers;
import pro.fazeclan.river.stupid_express.network.SplitBackCamera;
import pro.fazeclan.river.stupid_express.network.SplitPersonalityHotbarS2CPacket;
import pro.fazeclan.river.stupid_express.network.SplitPersonalityInventorySyncS2CPacket;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 重做后的双重人格组件：
 * <ul>
 *   <li>第一人格（{@code mainPersonality}）始终作为唯一实体主体存在（{@link GameType#ADVENTURE}），永不切换为旁观者。</li>
 *   <li>第二人格（{@code secondPersonality}）合体期间始终处于 {@link GameType#SPECTATOR} 并锁定视角附着在第一人格身上。</li>
 *   <li>切换人格仅转移第一人格身体的控制权（通过 {@link InControlCCA} 的远程操控模块实现）。</li>
 *   <li>只有分裂复活（双方均选奉献，或一方奉献一方欺骗）时，第二人格才会在主体位置生成独立实体并恢复冒险模式。</li>
 * </ul>
 */
public class SplitPersonalityComponent implements RoleComponent, ServerTickingComponent, ClientTickingComponent {

    public static final ComponentKey<SplitPersonalityComponent> KEY = ComponentRegistry
            .getOrCreate(StupidExpress.id("split_personality"), SplitPersonalityComponent.class);

    public static final int AUTO_SWITCH_TICKS = 1200; // 60 秒
    public static final int SWITCH_DEBOUNCE_TICKS = 20; // 1 秒防抖

    public enum ChoiceType {
        NONE, // 未选择
        BETRAY, // 欺骗
        SACRIFICE // 奉献
    }

    private final Player player;

    // 两个人格的 UUID
    private UUID mainPersonality;
    private UUID secondPersonality;

    // 当前活跃的人格 (控制身体)
    private UUID currentActivePerson;

    // 基础 tick 计数器（由第一人格权威递增，同步至第二人格）
    private int baseTickCounter = 0;

    // 最后一次切换的 tick 值
    private int lastSwitchTick = 0;

    // 上次同步的 tick 值
    private int lastSyncTick = 0;

    // 标记是否有待同步的重要变更
    private boolean pendingImportantSync = false;

    // 选择相关
    private ChoiceType mainPersonalityChoice = ChoiceType.SACRIFICE;
    private ChoiceType secondPersonalityChoice = ChoiceType.SACRIFICE;

    // 临时复活倒计时 (60秒 = 1200 ticks，-1 表示未处于分裂临时复活阶段)
    private int temporaryRevivalStartTick = -1;

    private boolean isDeath = false;

    // 副人格开局原始职业 ID（合体期间沿用主人格职业，分裂时恢复自身职业）
    private ResourceLocation secondOriginalRoleId = null;

    // 上次同步给第二人格的完整背包/冷却哈希（避免无变化时发包）
    private int lastHotbarStateHash = 0;
    private int lastInventorySyncHash = 0;

    public SplitPersonalityComponent(Player player) {
        this.player = player;
    }

    @Override
    public Player getPlayer() {
        return player;
    }

    @Override
    public void clientTick() {
        if (!isDeath && mainPersonality != null && secondPersonality != null) {
            if (temporaryRevivalStartTick > 1) {
                temporaryRevivalStartTick--;
            } else if (temporaryRevivalStartTick <= 0) {
                baseTickCounter++;
            }
        }
    }

    // ========== 基础 Getter / Setter ==========

    public UUID getMainPersonality() {
        return mainPersonality;
    }

    public void setMainPersonality(UUID uuid) {
        this.mainPersonality = uuid;
        if (this.currentActivePerson == null) {
            this.currentActivePerson = uuid;
        }
        if (this.lastSwitchTick == 0) {
            this.lastSwitchTick = this.baseTickCounter;
        }
        pendingImportantSync = true;
    }

    public UUID getSecondPersonality() {
        return secondPersonality;
    }

    public void setSecondPersonality(UUID uuid) {
        this.secondPersonality = uuid;
        if (this.lastSwitchTick == 0) {
            this.lastSwitchTick = this.baseTickCounter;
        }
        pendingImportantSync = true;
    }

    public UUID getCurrentActivePerson() {
        return currentActivePerson;
    }

    public void setCurrentActivePerson(UUID uuid) {
        this.currentActivePerson = uuid;
        this.lastSwitchTick = this.baseTickCounter;
        pendingImportantSync = true;
    }

    public int getLastSwitchTick() {
        return lastSwitchTick;
    }

    public SplitPersonalityComponent setLastSwitchTick(int lastSwitchTick) {
        this.lastSwitchTick = lastSwitchTick;
        pendingImportantSync = true;
        return this;
    }

    public int getBaseTickCounter() {
        return baseTickCounter;
    }

    public void setBaseTickCounter(int baseTickCounter) {
        this.baseTickCounter = baseTickCounter;
    }

    public int getTemporaryRevivalStartTick() {
        return temporaryRevivalStartTick;
    }

    public void setTemporaryRevivalStartTick(int temporaryRevivalStartTick) {
        this.temporaryRevivalStartTick = temporaryRevivalStartTick;
        this.sync();
    }

    public boolean isDeath() {
        return isDeath;
    }

    public SplitPersonalityComponent setDeath(boolean death) {
        isDeath = death;
        pendingImportantSync = true;
        return this;
    }

    public boolean isMainPersonality() {
        return mainPersonality != null && mainPersonality.equals(player.getUUID());
    }

    public boolean isSecondPersonality() {
        return secondPersonality != null && secondPersonality.equals(player.getUUID());
    }

    public boolean isCurrentlyActive() {
        return currentActivePerson != null && currentActivePerson.equals(player.getUUID());
    }

    /**
     * 是否处于共用身体阶段（未死亡且未分裂）。
     */
    public boolean isMerged() {
        return mainPersonality != null && secondPersonality != null
                && !isDeath && temporaryRevivalStartTick <= 0;
    }

    /**
     * 当前是否由第二人格远程控制第一人格身体。
     */
    public boolean isSecondControllingMain() {
        return isMerged() && currentActivePerson != null && currentActivePerson.equals(secondPersonality);
    }

    public ResourceLocation getSecondOriginalRoleId() {
        return secondOriginalRoleId;
    }

    public void setSecondOriginalRoleId(ResourceLocation roleId) {
        this.secondOriginalRoleId = roleId;
        pendingImportantSync = true;
    }

    public static boolean isMergedSecondControlling(Player player) {
        if (player == null) {
            return false;
        }
        SplitPersonalityComponent spc = KEY.maybeGet(player).orElse(null);
        return spc != null && spc.isSecondPersonality() && spc.isSecondControllingMain();
    }

    /**
     * 若发送者是合体期间正在掌控身体的第二人格，则映射为宿主体第一人格；否则返回原玩家。
     */
    public static ServerPlayer resolveBodyActor(ServerPlayer sender) {
        if (sender == null || !(sender.level() instanceof net.minecraft.server.level.ServerLevel level)) {
            return sender;
        }
        SplitPersonalityComponent spc = KEY.maybeGet(sender).orElse(null);
        if (spc != null && spc.isSecondPersonality() && spc.isSecondControllingMain()) {
            UUID mainId = spc.getMainPersonality();
            if (mainId != null) {
                ServerPlayer mainPlayer = level.getServer().getPlayerList().getPlayer(mainId);
                if (mainPlayer != null) {
                    return mainPlayer;
                }
            }
        }
        return sender;
    }

    /**
     * 若宿主体第一人格当前正由第二人格掌控，则返回在线的第二人格；否则返回宿主体本身。
     */
    public static ServerPlayer resolveActiveController(ServerPlayer bodyPlayer) {
        if (bodyPlayer == null || !(bodyPlayer.level() instanceof net.minecraft.server.level.ServerLevel level)) {
            return bodyPlayer;
        }
        SplitPersonalityComponent spc = KEY.maybeGet(bodyPlayer).orElse(null);
        if (spc != null && spc.isMainPersonality() && spc.isSecondControllingMain()) {
            UUID secondId = spc.getSecondPersonality();
            if (secondId != null) {
                ServerPlayer secondPlayer = level.getServer().getPlayerList().getPlayer(secondId);
                if (secondPlayer != null) {
                    return secondPlayer;
                }
            }
        }
        return bodyPlayer;
    }

    /**
     * 判断 {@code componentOwner} 是否为合体中的主人格且 {@code viewer} 是其合体副人格。
     * 用于将主人格的身体组件状态自动同步给副人格客户端。
     */
    public static boolean isMergedPartnerViewingMain(Player componentOwner, ServerPlayer viewer) {
        if (componentOwner == null || viewer == null || componentOwner == viewer) {
            return false;
        }
        SplitPersonalityComponent spc = KEY.maybeGet(componentOwner).orElse(null);
        return spc != null && spc.isMerged() && spc.isMainPersonality()
                && spc.secondPersonality != null && spc.secondPersonality.equals(viewer.getUUID());
    }

    public void setMainPersonalityChoice(ChoiceType choice) {
        this.mainPersonalityChoice = choice;
        sync();
    }

    public void setSecondPersonalityChoice(ChoiceType choice) {
        this.secondPersonalityChoice = choice;
        sync();
    }

    public ChoiceType getMainPersonalityChoice() {
        return mainPersonalityChoice;
    }

    public ChoiceType getSecondPersonalityChoice() {
        return secondPersonalityChoice;
    }

    public boolean bothMadeChoice() {
        return mainPersonalityChoice != ChoiceType.NONE && secondPersonalityChoice != ChoiceType.NONE;
    }

    // ========== 切换控制权逻辑（不切换旁观，仅切换 InControlCCA 控制权） ==========

    public boolean canSwitch() {
        if (!(player instanceof ServerPlayer)) {
            return false;
        }
        if (!isMerged()) {
            return false;
        }
        if (!SREGameWorldComponent.KEY.get(player.level()).isSkillAvailable) {
            return false;
        }
        var server = player.level().getServer();
        if (server != null) {
            ServerTickRateManager tickRateManager = server.tickRateManager();
            if (tickRateManager.isFrozen()) {
                return false;
            }
        }
        if (!isCurrentlyActive()) {
            return false;
        }
        return (baseTickCounter - lastSwitchTick) >= SWITCH_DEBOUNCE_TICKS;
    }

    @Override
    public boolean shouldSyncWith(ServerPlayer player) {
        return this.player == player
                || (mainPersonality != null && mainPersonality.equals(player.getUUID()))
                || (secondPersonality != null && secondPersonality.equals(player.getUUID()));
    }

    public void switchPersonality() {
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return;
        }
        if (!isMerged()) {
            return;
        }
        if (!canSwitch()) {
            if (isCurrentlyActive()) {
                int ticksLeft = SWITCH_DEBOUNCE_TICKS - (baseTickCounter - lastSwitchTick);
                if (ticksLeft > 0) {
                    double secondsLeft = ticksLeft / 20.0;
                    serverPlayer.displayClientMessage(
                            Component.translatable("msg.stupid_express.split_personality.cooldown",
                                    String.format("%.1f", secondsLeft)).withStyle(ChatFormatting.RED),
                            true);
                }
            }
            return;
        }

        var server = serverPlayer.serverLevel().getServer();
        ServerPlayer mainPlayer = server.getPlayerList().getPlayer(mainPersonality);
        ServerPlayer secondPlayer = server.getPlayerList().getPlayer(secondPersonality);
        if (mainPlayer == null || secondPlayer == null) {
            cleanupMissingPartner(serverPlayer);
            return;
        }

        UUID newActivePerson = currentActivePerson.equals(mainPersonality) ? secondPersonality : mainPersonality;

        var mainComp = SplitPersonalityComponent.KEY.get(mainPlayer);
        var secondComp = SplitPersonalityComponent.KEY.get(secondPlayer);

        mainComp.baseTickCounter = 0;
        mainComp.lastSwitchTick = 0;
        mainComp.currentActivePerson = newActivePerson;
        mainComp.pendingImportantSync = false;

        secondComp.baseTickCounter = 0;
        secondComp.lastSwitchTick = 0;
        secondComp.currentActivePerson = newActivePerson;
        secondComp.pendingImportantSync = false;

        applyControlOwnership(mainPlayer, secondPlayer, newActivePerson);

        mainComp.sync();
        secondComp.sync();
        sendHotbarToSecond(mainPlayer, secondPlayer, true);
        sendInventoryAndCooldownsToSecond(mainPlayer, secondPlayer, true);
    }

    /**
     * 仅切换控制权：第一人格保持 ADVENTURE，第二人格保持 SPECTATOR 且视角始终锁在第一人格。
     */
    private void applyControlOwnership(ServerPlayer mainPlayer, ServerPlayer secondPlayer, UUID newActivePerson) {
        mainPlayer.stopRiding();
        secondPlayer.stopRiding();

        if (mainPlayer.gameMode.getGameModeForPlayer() == GameType.SPECTATOR) {
            mainPlayer.setGameMode(GameType.ADVENTURE);
        }
        mainPlayer.setCamera(mainPlayer);

        if (secondPlayer.gameMode.getGameModeForPlayer() != GameType.SPECTATOR) {
            secondPlayer.setGameMode(GameType.SPECTATOR);
        }
        secondPlayer.setCamera(mainPlayer);

        InControlCCA mainInControl = InControlCCA.KEY.get(mainPlayer);
        if (newActivePerson.equals(secondPlayer.getUUID())) {
            mainInControl.startSplitPersonalityControl(secondPlayer.getUUID());
            secondPlayer.displayClientMessage(
                    Component.translatable("msg.stupid_express.split_personality.your_control")
                            .withStyle(ChatFormatting.YELLOW),
                    true);
            mainPlayer.displayClientMessage(
                    Component.translatable("msg.stupid_express.split_personality.lose_control")
                            .withStyle(ChatFormatting.GRAY),
                    true);
        } else {
            mainInControl.stopSplitPersonalityControl();
            mainPlayer.displayClientMessage(
                    Component.translatable("msg.stupid_express.split_personality.your_control")
                            .withStyle(ChatFormatting.YELLOW),
                    true);
            secondPlayer.displayClientMessage(
                    Component.translatable("msg.stupid_express.split_personality.lose_control")
                            .withStyle(ChatFormatting.GRAY),
                    true);
        }
    }

    private void cleanupMissingPartner(ServerPlayer sp) {
        InControlCCA.KEY.get(sp).stopSplitPersonalityControl();
        if (sp.isSpectator() && isSecondPersonality()) {
            sp.setCamera(sp);
            sp.setGameMode(GameType.ADVENTURE);
        }
        clear();
        WorldModifierComponent.KEY.get(sp.level()).removeModifier(sp.getUUID(), SEModifiers.SPLIT_PERSONALITY);
    }

    // ========== 重置与同步 ==========

    public void init() {
        this.mainPersonality = null;
        this.secondPersonality = null;
        this.currentActivePerson = null;
        this.lastSwitchTick = 0;
        this.baseTickCounter = 0;
        this.mainPersonalityChoice = ChoiceType.NONE;
        this.secondPersonalityChoice = ChoiceType.NONE;
        this.temporaryRevivalStartTick = -1;
        this.isDeath = false;
        this.lastSyncTick = 0;
        this.pendingImportantSync = false;
        this.secondOriginalRoleId = null;
        this.lastHotbarStateHash = 0;
        this.lastInventorySyncHash = 0;
        sync();
    }

    public void sync() {
        if (player != null && !player.level().isClientSide()) {
            pendingImportantSync = false;
            KEY.sync(this.player);
        }
    }

    @Override
    public void readFromSyncNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        if (tag.contains("main_personality")) {
            this.mainPersonality = tag.getUUID("main_personality");
        } else {
            this.mainPersonality = null;
        }
        if (tag.contains("second_personality")) {
            this.secondPersonality = tag.getUUID("second_personality");
        } else {
            this.secondPersonality = null;
        }
        if (tag.contains("current_active")) {
            this.currentActivePerson = tag.getUUID("current_active");
        } else {
            this.currentActivePerson = null;
        }
        if (tag.contains("last_switch_tick")) {
            this.lastSwitchTick = tag.getInt("last_switch_tick");
        } else {
            this.lastSwitchTick = 0;
        }
        if (tag.contains("main_choice")) {
            this.mainPersonalityChoice = ChoiceType.valueOf(tag.getString("main_choice"));
        } else {
            this.mainPersonalityChoice = ChoiceType.NONE;
        }
        if (tag.contains("second_choice")) {
            this.secondPersonalityChoice = ChoiceType.valueOf(tag.getString("second_choice"));
        } else {
            this.secondPersonalityChoice = ChoiceType.NONE;
        }
        this.isDeath = tag.getBoolean("is_death");
        if (tag.contains("temp_revival_start_tick")) {
            this.temporaryRevivalStartTick = tag.getInt("temp_revival_start_tick");
        } else {
            this.temporaryRevivalStartTick = -1;
        }
        if (tag.contains("base_tick_counter")) {
            this.baseTickCounter = tag.getInt("base_tick_counter");
        } else {
            this.baseTickCounter = 0;
        }
        if (tag.contains("second_original_role")) {
            this.secondOriginalRoleId = ResourceLocation.tryParse(tag.getString("second_original_role"));
        } else {
            this.secondOriginalRoleId = null;
        }
        this.lastSyncTick = this.baseTickCounter;
        this.pendingImportantSync = false;
    }

    @Override
    public void writeToSyncNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        if (mainPersonality == null || secondPersonality == null) {
            return;
        }
        tag.putUUID("main_personality", this.mainPersonality);
        tag.putUUID("second_personality", this.secondPersonality);
        if (this.currentActivePerson != null) {
            tag.putUUID("current_active", this.currentActivePerson);
        }
        tag.putInt("last_switch_tick", this.lastSwitchTick);
        tag.putString("main_choice", this.mainPersonalityChoice.name());
        tag.putString("second_choice", this.secondPersonalityChoice.name());
        tag.putBoolean("is_death", this.isDeath);
        tag.putInt("temp_revival_start_tick", this.temporaryRevivalStartTick);
        tag.putInt("base_tick_counter", this.baseTickCounter);
        if (this.secondOriginalRoleId != null) {
            tag.putString("second_original_role", this.secondOriginalRoleId.toString());
        }
    }

    @Override
    public void serverTick() {
        if (mainPersonality == null || secondPersonality == null) {
            if (mainPersonality != secondPersonality) {
                clear();
            }
            return;
        }
        if (!(this.player instanceof ServerPlayer sp)) {
            return;
        }

        if (!WorldModifierComponent.KEY.get(player.level()).isModifier(player, SEModifiers.SPLIT_PERSONALITY)) {
            InControlCCA.KEY.get(sp).stopSplitPersonalityControl();
            clear();
            return;
        }

        boolean needsSync = false;
        if (pendingImportantSync) {
            needsSync = true;
            pendingImportantSync = false;
        }

        // 分裂后的 60 秒临时复活倒计时（两个人都已是独立身体，不再共享控制权）
        if (temporaryRevivalStartTick > 0) {
            InControlCCA.KEY.get(sp).stopSplitPersonalityControl();
            if (temporaryRevivalStartTick == 1) {
                this.setTemporaryRevivalStartTick(-1);
                if (GameUtils.isPlayerAliveAndSurvival(player)) {
                    ServerPlayNetworking.send(sp, new SplitBackCamera());
                    this.init();
                    WorldModifierComponent.KEY.get(player.level())
                            .removeModifier(player.getUUID(), SEModifiers.SPLIT_PERSONALITY);
                    GameUtils.killPlayer(player, true, null, StupidExpress.id("split_personality"));
                    player.displayClientMessage(
                            Component.translatable("msg.stupid_express.split_personality.almostdead")
                                    .withStyle(ChatFormatting.RED),
                            true);
                }
            }
            temporaryRevivalStartTick = temporaryRevivalStartTick - 1;
            if (temporaryRevivalStartTick % 20 == 0) {
                needsSync = true;
            }
            if (needsSync) {
                this.sync();
            }
            return;
        }

        if (isDeath) {
            InControlCCA.KEY.get(sp).stopSplitPersonalityControl();
            return;
        }

        var server = sp.serverLevel().getServer();
        if (isMainPersonality()) {
            ServerPlayer secondPlayer = server.getPlayerList().getPlayer(secondPersonality);
            if (secondPlayer == null) {
                cleanupMissingPartner(sp);
                return;
            }

            // 保证主人格永不意外进入旁观
            if (sp.gameMode.getGameModeForPlayer() == GameType.SPECTATOR) {
                sp.setGameMode(GameType.ADVENTURE);
                sp.setCamera(sp);
            }

            // 计时器只由第一人格推进，消除双端叠加/不同步问题
            baseTickCounter++;
            var secondComp = SplitPersonalityComponent.KEY.get(secondPlayer);
            if (secondComp != null) {
                secondComp.baseTickCounter = this.baseTickCounter;
            }

            // 确保 InControlCCA 状态与当前活跃人格一致
            InControlCCA mainInControl = InControlCCA.KEY.get(sp);
            if (isSecondControllingMain()) {
                if (!mainInControl.isControlledBy(secondPersonality) || !mainInControl.isSplitPersonalityControl()) {
                    mainInControl.startSplitPersonalityControl(secondPersonality);
                }
            } else if (mainInControl.isSplitPersonalityControl()) {
                mainInControl.stopSplitPersonalityControl();
            }

            int ticksSinceLastSwitch = baseTickCounter - lastSwitchTick;
            if (ticksSinceLastSwitch >= AUTO_SWITCH_TICKS) {
                switchPersonality();
                return;
            }

            sendHotbarToSecond(sp, secondPlayer, false);
            sendInventoryAndCooldownsToSecond(sp, secondPlayer, false);

            int ticksSinceLastSync = baseTickCounter - lastSyncTick;
            if (needsSync || ticksSinceLastSync >= 40) {
                sync();
                if (secondComp != null) {
                    secondComp.sync();
                }
                lastSyncTick = baseTickCounter;
            }
        } else if (isSecondPersonality()) {
            ServerPlayer mainPlayer = server.getPlayerList().getPlayer(mainPersonality);
            if (mainPlayer == null) {
                cleanupMissingPartner(sp);
                return;
            }

            // 第二人格在未分裂前始终处于旁观模式且摄像头锁在主人格身上
            if (sp.gameMode.getGameModeForPlayer() != GameType.SPECTATOR) {
                sp.setGameMode(GameType.SPECTATOR);
            }
            if (sp.getCamera() != mainPlayer) {
                sp.setCamera(mainPlayer);
            }
            // 同维度每 tick 无声对齐旁观服务端坐标，避免 teleportTo 干扰客户端镜头，同时保证距离校验/容器/语音精准
            if (sp.serverLevel() != mainPlayer.serverLevel()) {
                sp.teleportTo(mainPlayer.serverLevel(), mainPlayer.getX(), mainPlayer.getY(), mainPlayer.getZ(),
                        sp.getYRot(), sp.getXRot());
            } else if (sp.distanceToSqr(mainPlayer) > 0.01) {
                sp.absMoveTo(mainPlayer.getX(), mainPlayer.getY(), mainPlayer.getZ(), sp.getYRot(), sp.getXRot());
                sp.serverLevel().getChunkSource().move(sp);
            }

            if (needsSync) {
                sync();
            }
        }
    }

    private void sendHotbarToSecond(ServerPlayer mainPlayer, ServerPlayer secondPlayer, boolean force) {
        int hash = mainPlayer.getInventory().selected * 31;
        List<ItemStack> items = new ArrayList<>(9);
        for (int i = 0; i < 9; i++) {
            ItemStack stack = mainPlayer.getInventory().getItem(i);
            items.add(stack);
            hash = hash * 31 + ItemStack.hashItemAndComponents(stack);
        }
        if (force || hash != lastHotbarStateHash) {
            lastHotbarStateHash = hash;
            ServerPlayNetworking.send(secondPlayer,
                    new SplitPersonalityHotbarS2CPacket(mainPlayer.getInventory().selected, items));
        }
    }

    public void sendInventoryAndCooldownsToSecond(ServerPlayer mainPlayer, ServerPlayer secondPlayer, boolean force) {
        int hash = mainPlayer.getInventory().selected * 31;
        List<ItemStack> allItems = new ArrayList<>(SplitPersonalityInventorySyncS2CPacket.TOTAL_SLOTS);
        for (int i = 0; i < 36; i++) {
            ItemStack stack = mainPlayer.getInventory().getItem(i);
            allItems.add(stack);
            hash = hash * 31 + ItemStack.hashItemAndComponents(stack);
        }
        for (int i = 0; i < 4; i++) {
            ItemStack armor = mainPlayer.getInventory().armor.get(i);
            allItems.add(armor);
            hash = hash * 31 + ItemStack.hashItemAndComponents(armor);
        }
        ItemStack offhand = mainPlayer.getInventory().offhand.get(0);
        allItems.add(offhand);
        hash = hash * 31 + ItemStack.hashItemAndComponents(offhand);

        ItemCooldowns cooldowns = mainPlayer.getCooldowns();
        List<SplitPersonalityInventorySyncS2CPacket.CooldownEntry> cdEntries = new ArrayList<>();
        int tickCount = cooldowns.tickCount;
        boolean periodicCooldownResync = false;
        for (Map.Entry<Item, ItemCooldowns.CooldownInstance> e : cooldowns.cooldowns.entrySet()) {
            int remaining = e.getValue().endTime - tickCount;
            if (remaining > 0) {
                ResourceLocation itemId = BuiltInRegistries.ITEM.getKey(e.getKey());
                cdEntries.add(new SplitPersonalityInventorySyncS2CPacket.CooldownEntry(itemId, remaining));
                hash = hash * 31 + itemId.hashCode();
                hash = hash * 31 + e.getValue().endTime;
                if (remaining % 20 == 0) {
                    periodicCooldownResync = true;
                }
            }
        }

        if (force || periodicCooldownResync || hash != lastInventorySyncHash) {
            lastInventorySyncHash = hash;
            ServerPlayNetworking.send(secondPlayer,
                    new SplitPersonalityInventorySyncS2CPacket(mainPlayer.getInventory().selected, allItems, cdEntries));
        }
    }

    @Override
    public void clear() {
        this.init();
    }

    @Override
    public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }

    @Override
    public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
}
