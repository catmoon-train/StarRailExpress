package org.agmas.noellesroles.role_data.neutral;

import io.wifi.starrailexpress.api.data.RoleDataContext;
import io.wifi.starrailexpress.api.impl.SimpleRoleData;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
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

    public @Nullable UUID rivalUuid;
    /** 0 = 红刃 (Crimson), 1 = 蓝刃 (Azure) */
    public int side = 0;
    public Phase phase = Phase.DUELING;
    public ChosenFaction chosenFaction = ChosenFaction.NONE;
    public boolean wearingCloak = true;

    public long duelElapsedTicks = 0L;
    public int outOfCombatTicks = 0;
    public int combatActiveTicks = 0;
    public long lastCombatGameTime = -1L;
    public int unlockedTier = 0;
    public int itemGrantStage = 0;
    public int replenishTimerTicks = 0;
    public int soloGraceTicks = 0;

    public int comboStep = 0;
    public long comboResetAt = 0L;
    public long lastSwingTick = -100L;
    public long parryUntil = 0L;
    public long parryPerfectUntil = 0L;
    public long parryCooldownUntil = 0L;
    public long dodgeIFramesUntil = 0L;
    public long staggerUntil = 0L;
    public long clashCooldownUntil = 0L;
    public boolean inClash = false;

    public final RivalBladesRefugeeState refugee = new RivalBladesRefugeeState();
    public CompoundTag refugeeReturn = new CompoundTag();

    public RivalBladesRoleData(RoleDataContext context) {
        super(context);
    }

    public void resetForMatch() {
        rivalUuid = null;
        side = 0;
        phase = Phase.DUELING;
        chosenFaction = ChosenFaction.NONE;
        wearingCloak = true;
        duelElapsedTicks = 0L;
        outOfCombatTicks = 0;
        combatActiveTicks = 0;
        lastCombatGameTime = -1L;
        unlockedTier = 0;
        itemGrantStage = 0;
        replenishTimerTicks = 0;
        soloGraceTicks = 0;
        comboStep = 0;
        comboResetAt = 0L;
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
        super.clear();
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
        tag.putBoolean("WearingCloak", wearingCloak);
        tag.putLong("DuelElapsed", duelElapsedTicks);
        tag.putInt("OocTicks", outOfCombatTicks);
        tag.putInt("CombatActiveTicks", combatActiveTicks);
        tag.putLong("LastCombatTick", lastCombatGameTime);
        tag.putInt("UnlockedTier", unlockedTier);
        tag.putInt("ItemStage", itemGrantStage);
        tag.putInt("ReplenishTicks", replenishTimerTicks);
        tag.putInt("SoloGrace", soloGraceTicks);
        tag.putInt("ComboStep", comboStep);
        tag.putLong("ComboResetAt", comboResetAt);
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
    }

    @Override
    public void readFromSyncNbt(CompoundTag tag, HolderLookup.Provider registries) {
        rivalUuid = tag.hasUUID("RivalUuid") ? tag.getUUID("RivalUuid") : null;
        side = tag.getInt("Side");
        int pOrd = tag.getInt("Phase");
        phase = pOrd >= 0 && pOrd < Phase.values().length ? Phase.values()[pOrd] : Phase.DUELING;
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
        replenishTimerTicks = tag.getInt("ReplenishTicks");
        soloGraceTicks = tag.getInt("SoloGrace");
        comboStep = tag.getInt("ComboStep");
        comboResetAt = tag.getLong("ComboResetAt");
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
        refugeeReturn = tag.contains("RefugeeReturn") ? tag.getCompound("RefugeeReturn").copy() : new CompoundTag();
    }
}
