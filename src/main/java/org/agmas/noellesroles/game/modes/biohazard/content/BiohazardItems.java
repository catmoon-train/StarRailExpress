package org.agmas.noellesroles.game.modes.biohazard.content;

import io.wifi.starrailexpress.index.TMMDescItems;
import io.wifi.starrailexpress.index.TMMItems;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.game.modes.biohazard.combat.BiohazardGunSpec;

public final class BiohazardItems {
    private static final java.util.EnumMap<BiohazardGunSpec, BioGunItem> GUNS = new java.util.EnumMap<>(BiohazardGunSpec.class);
    static {
        for (BiohazardGunSpec spec : BiohazardGunSpec.values()) {
            GUNS.put(spec, reg(new BioGunItem(spec, new Item.Properties()), spec.itemId, TMMItems.WEAPONS_GROUP));
        }
    }

    public static final BioGunItem BIO_PISTOL = itemForGun(BiohazardGunSpec.PISTOL);
    public static final BioGunItem BIO_AK47 = itemForGun(BiohazardGunSpec.AK47);
    public static final BioGunItem BIO_SMG = itemForGun(BiohazardGunSpec.SMG);
    public static final BioGunItem BIO_SHOTGUN = itemForGun(BiohazardGunSpec.SHOTGUN);
    public static final BioGunItem BIO_HEAVY_RIFLE = itemForGun(BiohazardGunSpec.HEAVY_RIFLE);
    public static final BioGunItem BIO_MAGNUM = itemForGun(BiohazardGunSpec.MAGNUM);
    public static final BioGunItem BIO_M4A1 = itemForGun(BiohazardGunSpec.M4A1);
    public static final BioGunItem BIO_LMG = itemForGun(BiohazardGunSpec.LMG);
    public static final BioGunItem BIO_PLASMA_RIFLE = itemForGun(BiohazardGunSpec.PLASMA_RIFLE);
    public static final BioGunItem BIO_SPARK = itemForGun(BiohazardGunSpec.SPARK);
    public static final BioGunItem BIO_DUET = itemForGun(BiohazardGunSpec.DUET);
    public static final BioGunItem BIO_FLUX = itemForGun(BiohazardGunSpec.FLUX);
    public static final BioGunItem BIO_VEIL = itemForGun(BiohazardGunSpec.VEIL);
    public static final BioGunItem BIO_ROOK = itemForGun(BiohazardGunSpec.ROOK);
    public static final BioGunItem BIO_CROWN = itemForGun(BiohazardGunSpec.CROWN);
    public static final BioGunItem BIO_ZIP = itemForGun(BiohazardGunSpec.ZIP);
    public static final BioGunItem BIO_WHISPER = itemForGun(BiohazardGunSpec.WHISPER);
    public static final BioGunItem BIO_DRIFT = itemForGun(BiohazardGunSpec.DRIFT);
    public static final BioGunItem BIO_FORGE = itemForGun(BiohazardGunSpec.FORGE);
    public static final BioGunItem BIO_HOUND = itemForGun(BiohazardGunSpec.HOUND);
    public static final BioGunItem BIO_BEACON = itemForGun(BiohazardGunSpec.BEACON);
    public static final BioGunItem BIO_MIST = itemForGun(BiohazardGunSpec.MIST);
    public static final BioGunItem BIO_RIFT = itemForGun(BiohazardGunSpec.RIFT);
    public static final BioGunItem BIO_CREST = itemForGun(BiohazardGunSpec.CREST);
    public static final BioGunItem BIO_KITE = itemForGun(BiohazardGunSpec.KITE);
    public static final BioGunItem BIO_TWIN = itemForGun(BiohazardGunSpec.TWIN);
    public static final BioGunItem BIO_ECLIPSE = itemForGun(BiohazardGunSpec.ECLIPSE);
    public static final BioGunItem BIO_TIDE = itemForGun(BiohazardGunSpec.TIDE);
    public static final BioGunItem BIO_TITAN = itemForGun(BiohazardGunSpec.TITAN);

    public static final BioKnifeItem BIO_KNIFE = reg(
            new BioKnifeItem(new Item.Properties().stacksTo(1)),
            "bio_knife", TMMItems.WEAPONS_GROUP);
    public static final BioWrenchItem BIO_WRENCH = reg(
            new BioWrenchItem(new Item.Properties().stacksTo(16)),
            "bio_wrench", TMMItems.TOOLS_GROUP);
    public static final BioTacticalThrowables.BioShockGrenadeItem BIO_SHOCK_GRENADE = reg(
            new BioTacticalThrowables.BioShockGrenadeItem(new Item.Properties().stacksTo(8)),
            "bio_shock_grenade", TMMItems.TOOLS_GROUP);
    public static final BioTacticalThrowables.BioAcidOrbItem BIO_ACID_ORB = reg(
            new BioTacticalThrowables.BioAcidOrbItem(new Item.Properties().stacksTo(8)),
            "bio_acid_orb", TMMItems.TOOLS_GROUP);

    private BiohazardItems() {}

    @SafeVarargs
    private static <T extends Item> T reg(T item, String id, ResourceKey<CreativeModeTab>... groups) {
        T registered = Registry.register(BuiltInRegistries.ITEM, Noellesroles.id(id), item);
        TMMDescItems.introItems.add(registered);
        for (ResourceKey<CreativeModeTab> group : groups) {
            ItemGroupEvents.modifyEntriesEvent(group).register(entries -> entries.accept(registered));
        }
        ItemGroupEvents.modifyEntriesEvent(TMMItems.NOELLESROLES_ALL_GROUP).register(entries -> entries.accept(registered));
        return registered;
    }

    public static BioGunItem itemForGun(BiohazardGunSpec spec) {
        return GUNS.get(spec);
    }

    public static void register() {
        // 触发静态字段初始化完成注册
    }
}
