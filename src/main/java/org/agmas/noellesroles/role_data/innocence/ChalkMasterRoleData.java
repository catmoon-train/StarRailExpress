package org.agmas.noellesroles.role_data.innocence;

import io.wifi.starrailexpress.api.data.RoleDataContext;
import io.wifi.starrailexpress.api.impl.SimpleRoleData;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import org.agmas.noellesroles.game.roles.innocence.chalk_master.ChalkColor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntUnaryOperator;

public class ChalkMasterRoleData extends SimpleRoleData {

    /** 初始仅解锁白色（第 0 位） */
    public int unlockedColorMask = ChalkColor.WHITE.bit();
    public int selectedColorOrdinal = ChalkColor.WHITE.ordinal();

    public ChalkMasterRoleData(RoleDataContext context) {
        super(context);
    }

    @Override
    public void init() {
        this.unlockedColorMask = ChalkColor.WHITE.bit();
        this.selectedColorOrdinal = ChalkColor.WHITE.ordinal();
    }

    @Override
    public void clear() {
        this.unlockedColorMask = ChalkColor.WHITE.bit();
        this.selectedColorOrdinal = ChalkColor.WHITE.ordinal();
        this.sync();
    }

    @Override
    public boolean shouldSyncWith(ServerPlayer player) {
        return player == this.player;
    }

    public boolean hasColor(ChalkColor color) {
        return color != null && (unlockedColorMask & color.bit()) != 0;
    }

    public int unlockedCount() {
        return Integer.bitCount(unlockedColorMask & ChalkColor.ALL_MASK);
    }

    public boolean isAllUnlocked() {
        return (unlockedColorMask & ChalkColor.ALL_MASK) == ChalkColor.ALL_MASK;
    }

    public ChalkColor getSelectedColor() {
        ChalkColor color = ChalkColor.byOrdinal(selectedColorOrdinal);
        return hasColor(color) ? color : ChalkColor.WHITE;
    }

    public @Nullable ChalkColor unlockRandomNewColor(RandomSource random) {
        return unlockRandomNewColor(random::nextInt);
    }

    public @Nullable ChalkColor unlockRandomNewColor(IntUnaryOperator nextInt) {
        List<ChalkColor> locked = new ArrayList<>(8);
        for (ChalkColor color : ChalkColor.values()) {
            if (!hasColor(color)) {
                locked.add(color);
            }
        }
        if (locked.isEmpty()) {
            return null;
        }
        ChalkColor picked = locked.get(nextInt.applyAsInt(locked.size()));
        unlockedColorMask |= picked.bit();
        selectedColorOrdinal = picked.ordinal();
        return picked;
    }

    public ChalkColor cycleNextUnlockedColor() {
        ChalkColor[] all = ChalkColor.values();
        int start = getSelectedColor().ordinal();
        for (int i = 1; i <= all.length; i++) {
            ChalkColor candidate = all[(start + i) % all.length];
            if (hasColor(candidate)) {
                selectedColorOrdinal = candidate.ordinal();
                return candidate;
            }
        }
        selectedColorOrdinal = ChalkColor.WHITE.ordinal();
        return ChalkColor.WHITE;
    }

    @Override
    public void writeToSyncNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        tag.putInt("unlockedMask", unlockedColorMask);
        tag.putInt("selectedColor", selectedColorOrdinal);
    }

    @Override
    public void readFromSyncNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        this.unlockedColorMask = tag.contains("unlockedMask") ? tag.getInt("unlockedMask") : ChalkColor.WHITE.bit();
        if ((this.unlockedColorMask & ChalkColor.WHITE.bit()) == 0) {
            this.unlockedColorMask |= ChalkColor.WHITE.bit();
        }
        this.selectedColorOrdinal = tag.contains("selectedColor") ? tag.getInt("selectedColor") : 0;
    }
}
