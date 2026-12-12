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
    public static final BioGunItem BIO_PISTOL = reg(
            new BioGunItem(BiohazardGunSpec.PISTOL, new Item.Properties()),
            BiohazardGunSpec.PISTOL.itemId, TMMItems.WEAPONS_GROUP);
    public static final BioGunItem BIO_AK47 = reg(
            new BioGunItem(BiohazardGunSpec.AK47, new Item.Properties()),
            BiohazardGunSpec.AK47.itemId, TMMItems.WEAPONS_GROUP);
    public static final BioGunItem BIO_SMG = reg(
            new BioGunItem(BiohazardGunSpec.SMG, new Item.Properties()),
            BiohazardGunSpec.SMG.itemId, TMMItems.WEAPONS_GROUP);
    public static final BioGunItem BIO_SHOTGUN = reg(
            new BioGunItem(BiohazardGunSpec.SHOTGUN, new Item.Properties()),
            BiohazardGunSpec.SHOTGUN.itemId, TMMItems.WEAPONS_GROUP);
    public static final BioGunItem BIO_HEAVY_RIFLE = reg(
            new BioGunItem(BiohazardGunSpec.HEAVY_RIFLE, new Item.Properties()),
            BiohazardGunSpec.HEAVY_RIFLE.itemId, TMMItems.WEAPONS_GROUP);
    public static final BioGunItem BIO_MAGNUM = reg(
            new BioGunItem(BiohazardGunSpec.MAGNUM, new Item.Properties()),
            BiohazardGunSpec.MAGNUM.itemId, TMMItems.WEAPONS_GROUP);
    public static final BioGunItem BIO_M4A1 = reg(
            new BioGunItem(BiohazardGunSpec.M4A1, new Item.Properties()),
            BiohazardGunSpec.M4A1.itemId, TMMItems.WEAPONS_GROUP);
    public static final BioGunItem BIO_LMG = reg(
            new BioGunItem(BiohazardGunSpec.LMG, new Item.Properties()),
            BiohazardGunSpec.LMG.itemId, TMMItems.WEAPONS_GROUP);
    public static final BioGunItem BIO_PLASMA_RIFLE = reg(
            new BioGunItem(BiohazardGunSpec.PLASMA_RIFLE, new Item.Properties()),
            BiohazardGunSpec.PLASMA_RIFLE.itemId, TMMItems.WEAPONS_GROUP);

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
        return switch (spec) {
            case PISTOL -> BIO_PISTOL;
            case AK47 -> BIO_AK47;
            case SMG -> BIO_SMG;
            case SHOTGUN -> BIO_SHOTGUN;
            case HEAVY_RIFLE -> BIO_HEAVY_RIFLE;
            case MAGNUM -> BIO_MAGNUM;
            case M4A1 -> BIO_M4A1;
            case LMG -> BIO_LMG;
            case PLASMA_RIFLE -> BIO_PLASMA_RIFLE;
        };
    }

    public static void register() {
        // 触发静态字段初始化完成注册
    }
}
