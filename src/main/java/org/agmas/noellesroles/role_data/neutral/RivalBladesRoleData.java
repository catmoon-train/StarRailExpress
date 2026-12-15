package org.agmas.noellesroles.role_data.neutral;

import io.wifi.starrailexpress.api.data.RoleDataContext;
import io.wifi.starrailexpress.api.impl.SimpleRoleData;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.noellesroles.game.roles.neutral.rival_blades.RivalBladesRefugeeState;
import org.agmas.noellesroles.game.roles.neutral.rival_blades.RivalBladesRole;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * 「对立双刀」单人状态数据：记录宿敌配对、战斗阶段、披风、连招、拼刀冷却与阵营抉择。
 */
public final class RivalBladesRoleData extends SimpleRoleData {
    public enum Phase {
        DUELING,
        WON_PENDING_FACTION,
        WON_DECIDED
    }

    public enum ChosenFaction {
        NONE,
        CIVILIAN,
        KILLER,
        NEUTRAL
    }

    /** 仅服务端使用，绑定本次致死命中，不保存也不同步。 */
    public record PendingKill(@Nullable UUID attacker, ResourceLocation reason) {}
    public @Nullable PendingKill pendingKill;

    public @Nullable UUID rivalUuid;
    /** 0 = 红刃 (Crimson), 1 = 蓝刃 (Azure) */
    public int side = 0;
    public Phase phase = Phase.DUELING;
    public ChosenFaction chosenFaction = ChosenFaction.NONE;
    public long stealthReadyAt;
    public int crouchTicks;
    public boolean isNeutralWinner() {
        return phase == Phase.WON_DECIDED && chosenFaction == ChosenFaction.NEUTRAL;
    }
    public boolean wearingCloak = true;

    public long duelElapsedTicks = 0L;
    public int outOfCombatTicks = 0;
    public int combatActiveTicks = 0;
    public long lastCombatGameTime = -1L;
    public int unlockedTier = 0;
    public int itemGrantStage = 0;
    /** 本局粘液弹 / 燃烧弹的发放顺序：{@code null} 尚未抽签，{@code true} 粘液弹先出。 */
    public @Nullable Boolean slimeFirst;
    public int replenishTimerTicks = 0;
    public int soloGraceTicks = 0;

    public int comboStep = 0;
    public long comboResetAt = 0L;
    /** 重击技能按下后的有效窗口；窗口内下一次命中宿敌才消耗重击。 */
    public long heavyReadyUntil = 0L;
    public long lastSwingTick = -100L;
    public long parryUntil = 0L;
    public long parryPerfectUntil = 0L;
    public long parryCooldownUntil = 0L;
    public long dodgeIFramesUntil = 0L;
    public long staggerUntil = 0L;
    public long clashCooldownUntil = 0L;
    public boolean inClash = false;

    // ---------------------------------------------------------------------
    // 「对立双刃锦标赛」模式专用字段（普通对局下保持默认值，不参与任何逻辑）
    // ---------------------------------------------------------------------
    /** 是否处于锦标赛模式（此时所有玩家都是对立双刃，击杀目标后自动换新目标）。 */
    public boolean tournament = false;
    /** 本阶段轮空等待的候选：没有目标、也不触发获胜结算，下一轮立刻被分配目标。 */
    public boolean tournamentCandidate = false;
    /** 本模式初始护盾层数（锦标赛为常规曲线的一半）。 */
    public int tournamentBaseShields = 0;
    /** 每击杀一个目标累积的额外护盾层数（每多杀一人 +1）。 */
    public int tournamentBonusShields = 0;
    /** 累计击杀的目标数。 */
    public int tournamentKills = 0;

    public final RivalBladesRefugeeState refugee = new RivalBladesRefugeeState();
    public CompoundTag refugeeReturn = new CompoundTag();

    public RivalBladesRoleData(RoleDataContext context) {
        super(context);
    }

    public void resetForMatch() {
        rivalUuid = null;
        pendingKill = null;
        stealthReadyAt = 0;
        crouchTicks = 0;
        side = 0;
        phase = Phase.DUELING;
        chosenFaction = ChosenFaction.NONE;
        wearingCloak = true;
        duelElapsedTicks = 0L;
        outOfCombatTicks = 0;
        combatActiveTicks = 0;
        lastCombatGameTime = -1L;
        unlockedTier = 0;
        // 注意：锦标赛字段不在这里清零，否则每次重新配对（resetForMatch）都会丢掉累积战功。
        // 需要清零时由模式初始化调用 clearTournamentProgress()。
        itemGrantStage = 0;
        slimeFirst = null;
        replenishTimerTicks = 0;
        soloGraceTicks = 0;
        comboStep = 0;
        comboResetAt = 0L;
        heavyReadyUntil = 0L;
        lastSwingTick = -100L;
        parryUntil = 0L;
        parryPerfectUntil = 0L;
        parryCooldownUntil = 0L;
        dodgeIFramesUntil = 0L;
        staggerUntil = 0L;
        clashCooldownUntil = 0L;
        inClash = false;
        refugee.reset();
        refugeeReturn = new CompoundTag();
    }

    @Override
    public void clear() {
        resetForMatch();
        clearTournamentProgress();
        super.clear();
    }

    /** 锦标赛开局时清零累积战功（由模式初始化调用；重新配对时不会动这些字段）。 */
    public void clearTournamentProgress() {
        tournament = false;
        tournamentCandidate = false;
        tournamentBaseShields = 0;
        tournamentBonusShields = 0;
        tournamentKills = 0;
    }

    @Override
    public void serverTick() {
        if (player instanceof ServerPlayer serverPlayer) {
            RivalBladesRole.tick(serverPlayer, this);
        }
    }

    @Override
    public void writeToSyncNbt(CompoundTag tag, HolderLookup.Provider registries) {
        if (rivalUuid != null) {
            tag.putUUID("RivalUuid", rivalUuid);
        }
        tag.putInt("Side", side);
        tag.putInt("Phase", phase.ordinal());
        tag.putInt("ChosenFaction", chosenFaction.ordinal());
        tag.putLong("StealthReadyAt", stealthReadyAt);
        tag.putBoolean("WearingCloak", wearingCloak);
        tag.putLong("DuelElapsed", duelElapsedTicks);
        tag.putInt("OocTicks", outOfCombatTicks);
        tag.putInt("CombatActiveTicks", combatActiveTicks);
        tag.putLong("LastCombatTick", lastCombatGameTime);
        tag.putInt("UnlockedTier", unlockedTier);
        tag.putInt("ItemStage", itemGrantStage);
        tag.putInt("SlimeFirst", ordinalOf(slimeFirst));
        tag.putInt("ReplenishTicks", replenishTimerTicks);
        tag.putInt("SoloGrace", soloGraceTicks);
        tag.putInt("ComboStep", comboStep);
        tag.putLong("ComboResetAt", comboResetAt);
        tag.putLong("HeavyReadyUntil", heavyReadyUntil);
        tag.putLong("LastSwing", lastSwingTick);
        tag.putLong("ParryUntil", parryUntil);
        tag.putLong("ParryPerfectUntil", parryPerfectUntil);
        tag.putLong("ParryCdUntil", parryCooldownUntil);
        tag.putLong("DodgeIFrames", dodgeIFramesUntil);
        tag.putLong("StaggerUntil", staggerUntil);
        tag.putLong("ClashCdUntil", clashCooldownUntil);
        tag.putBoolean("InClash", inClash);
        tag.putBoolean("RefugeePending", refugee.pending());
        tag.putInt("RefugeeReturnGameType", refugee.returnGameType());
        if (!refugeeReturn.isEmpty()) {
            tag.put("RefugeeReturn", refugeeReturn.copy());
        }
        tag.putBoolean("Tournament", tournament);
        tag.putBoolean("TournamentCandidate", tournamentCandidate);
        tag.putInt("TournamentBaseShields", tournamentBaseShields);
        tag.putInt("TournamentBonusShields", tournamentBonusShields);
        tag.putInt("TournamentKills", tournamentKills);
    }

    @Override
    public void readFromSyncNbt(CompoundTag tag, HolderLookup.Provider registries) {
        rivalUuid = tag.hasUUID("RivalUuid") ? tag.getUUID("RivalUuid") : null;
        side = tag.getInt("Side");
        int pOrd = tag.getInt("Phase");
        phase = pOrd >= 0 && pOrd < Phase.values().length ? Phase.values()[pOrd] : Phase.DUELING;
        stealthReadyAt = tag.getLong("StealthReadyAt");
        int fOrd = tag.getInt("ChosenFaction");
        chosenFaction = fOrd >= 0 && fOrd < ChosenFaction.values().length
                ? ChosenFaction.values()[fOrd] : ChosenFaction.NONE;
        wearingCloak = !tag.contains("WearingCloak") || tag.getBoolean("WearingCloak");
        duelElapsedTicks = tag.getLong("DuelElapsed");
        outOfCombatTicks = tag.getInt("OocTicks");
        combatActiveTicks = tag.getInt("CombatActiveTicks");
        lastCombatGameTime = tag.contains("LastCombatTick") ? tag.getLong("LastCombatTick") : -1L;
        unlockedTier = tag.getInt("UnlockedTier");
        itemGrantStage = tag.getInt("ItemStage");
        slimeFirst = fromOrdinal(tag.getInt("SlimeFirst"));
        replenishTimerTicks = tag.getInt("ReplenishTicks");
        soloGraceTicks = tag.getInt("SoloGrace");
        comboStep = tag.getInt("ComboStep");
        comboResetAt = tag.getLong("ComboResetAt");
        heavyReadyUntil = tag.getLong("HeavyReadyUntil");
        lastSwingTick = tag.contains("LastSwing") ? tag.getLong("LastSwing") : -100L;
        parryUntil = tag.getLong("ParryUntil");
        parryPerfectUntil = tag.getLong("ParryPerfectUntil");
        parryCooldownUntil = tag.getLong("ParryCdUntil");
        dodgeIFramesUntil = tag.getLong("DodgeIFrames");
        staggerUntil = tag.getLong("StaggerUntil");
        clashCooldownUntil = tag.getLong("ClashCdUntil");
        inClash = tag.getBoolean("InClash");
        refugee.load(tag.getBoolean("RefugeePending"),
                tag.contains("RefugeeReturnGameType") ? tag.getInt("RefugeeReturnGameType") : 2);
        tournament = tag.getBoolean("Tournament");
        tournamentCandidate = tag.getBoolean("TournamentCandidate");
        tournamentBaseShields = tag.getInt("TournamentBaseShields");
        tournamentBonusShields = tag.getInt("TournamentBonusShields");
        tournamentKills = tag.getInt("TournamentKills");
        refugeeReturn = tag.contains("RefugeeReturn") ? tag.getCompound("RefugeeReturn").copy() : new CompoundTag();
    }

    /** {@code 0} = 未抽签，{@code 1} = 粘液弹先出，{@code 2} = 燃烧弹先出。 */
    public static int ordinalOf(@Nullable Boolean slimeFirst) {
        if (slimeFirst == null) {
            return 0;
        }
        return slimeFirst ? 1 : 2;
    }

    @Nullable
    public static Boolean fromOrdinal(int ordinal) {
        return switch (ordinal) {
            case 1 -> Boolean.TRUE;
            case 2 -> Boolean.FALSE;
            default -> null;
        };
    }
}
