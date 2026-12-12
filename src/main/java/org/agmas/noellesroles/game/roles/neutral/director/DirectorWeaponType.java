package org.agmas.noellesroles.game.roles.neutral.director;

import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.index.TMMItems;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.init.ModItems;
import org.jetbrains.annotations.Nullable;

import java.util.function.Supplier;

/**
 * 导演银幕可记录的 8 种凶器/死因类型。
 */
public enum DirectorWeaponType {
    KNIFE("knife", GameConstants.DeathReasons.KNIFE, () -> TMMItems.KNIFE.getDefaultInstance()),
    REVOLVER("revolver", GameConstants.DeathReasons.REVOLVER, () -> TMMItems.REVOLVER.getDefaultInstance()),
    BAT("bat", GameConstants.DeathReasons.BAT, () -> TMMItems.BAT.getDefaultInstance()),
    SHORT_SHOTGUN("short_shotgun", GameConstants.DeathReasons.SHORT_SHOTGUN,
            () -> ModItems.SHORT_SHOTGUN.getDefaultInstance()),
    GRENADE("grenade", GameConstants.DeathReasons.GRENADE, () -> TMMItems.GRENADE.getDefaultInstance()),
    THROWING_KNIFE("throwing_knife", GameConstants.DeathReasons.THROWING_KNIFE,
            () -> ModItems.THROWING_KNIFE.getDefaultInstance()),
    THROWING_AXE("throwing_axe", ModItems.THROWING_AXE_DEATH_REASON,
            () -> ModItems.THROWING_AXE.getDefaultInstance()),
    DANMUKU("danmuku", GameConstants.DeathReasons.DANMUKU, () -> ModItems.DANMUKU.getDefaultInstance());

    private static final ResourceLocation THROWING_AXE_HIT_COMPAT = Noellesroles.id("throwing_axe_hit");

    private final String id;
    private final ResourceLocation deathReason;
    private final Supplier<ItemStack> stackFactory;

    DirectorWeaponType(String id, ResourceLocation deathReason, Supplier<ItemStack> stackFactory) {
        this.id = id;
        this.deathReason = deathReason;
        this.stackFactory = stackFactory;
    }

    public String id() {
        return id;
    }

    public ResourceLocation deathReason() {
        return deathReason;
    }

    public ItemStack createWeaponStack() {
        return stackFactory.get().copy();
    }

    public Component displayName() {
        return Component.translatable("weapon.noellesroles.director." + id);
    }

    public boolean matchesDeathReason(@Nullable ResourceLocation reason) {
        if (reason == null) {
            return false;
        }
        if (deathReason.equals(reason)) {
            return true;
        }
        if (this == REVOLVER) {
            return GameConstants.DeathReasons.GUN_SHOT.equals(reason)
                    || GameConstants.DeathReasons.REVOLVER.equals(reason);
        }
        if (this == THROWING_AXE) {
            return THROWING_AXE_HIT_COMPAT.equals(reason);
        }
        return false;
    }

    public boolean matchesItem(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        return switch (this) {
            case KNIFE -> stack.is(TMMItems.KNIFE);
            case REVOLVER -> stack.is(TMMItems.REVOLVER) || stack.is(TMMItems.STANDARD_REVOLVER);
            case BAT -> stack.is(TMMItems.BAT);
            case SHORT_SHOTGUN -> stack.is(ModItems.SHORT_SHOTGUN);
            case GRENADE -> stack.is(TMMItems.GRENADE);
            case THROWING_KNIFE -> stack.is(ModItems.THROWING_KNIFE);
            case THROWING_AXE -> stack.is(ModItems.THROWING_AXE);
            case DANMUKU -> stack.is(ModItems.DANMUKU);
        };
    }

    @Nullable
    public static DirectorWeaponType fromId(@Nullable String id) {
        if (id == null || id.isEmpty()) {
            return null;
        }
        for (DirectorWeaponType type : values()) {
            if (type.id.equals(id)) {
                return type;
            }
        }
        return null;
    }

    @Nullable
    public static DirectorWeaponType byOrdinal(int ordinal) {
        DirectorWeaponType[] values = values();
        if (ordinal < 0 || ordinal >= values.length) {
            return null;
        }
        return values[ordinal];
    }

    @Nullable
    public static DirectorWeaponType fromDeathReason(@Nullable ResourceLocation reason) {
        if (reason == null) {
            return null;
        }
        for (DirectorWeaponType type : values()) {
            if (type.matchesDeathReason(reason)) {
                return type;
            }
        }
        return null;
    }
}
