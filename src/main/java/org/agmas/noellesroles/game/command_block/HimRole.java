package org.agmas.noellesroles.game.command_block;

import java.util.ArrayList;
import java.util.List;

import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role.ModRoles;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.NormalRole;
import io.wifi.starrailexpress.api.RoleSkill;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.util.ShopEntry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/**
 * 重写版 Him：白瞳神明 / 虚空雷霆施法 Boss。
 * <ul>
 *   <li>主动技能：「虚空雷闪」（12 秒冷却）——裂空瞬移并留下白瞳虚影分身。</li>
 *   <li>开局自带：「雷霆万钧」（悬浮苍白雷枪齐射 + 虚影同步共鸣夹击）。</li>
 *   <li>商店法器：「星陨天火」（80 金）、「虚空雷狱」（140 金）、「撬锁器」（80 金）。</li>
 * </ul>
 */
public class HimRole extends NormalRole {
    public HimRole(ResourceLocation id, int color, boolean innocent, boolean killer, SRERole.MoodType mood, int sprint,
            boolean seeTime) {
        super(id, color, innocent, killer, mood, sprint, seeTime);
    }

    public static void registerSkill() {
        HimCombat.register();
        RoleSkill.register(ModRoles.HIM,
                RoleSkill.skill(
                        SRE.id("him_void_blink"),
                        "skill.noellesroles.him.void_blink",
                        context -> HimCombat.castVoidBlink(context.player()))
                        .cooldownSeconds(12).announceToSelf().showOnHud(true).build(),
                RoleSkill.skill(
                        SRE.id("him_vanish"),
                        "skill.noellesroles.him.vanish",
                        context -> HimCombat.toggleVanish(context.player()))
                        .cooldownSeconds(8).toggleable(true).announceToSelf().showOnHud(true).build());
    }

    @Override
    public List<ShopEntry> getShopEntries() {
        List<ShopEntry> shop = new ArrayList<>();
        shop.add(new ShopEntry(ModItems.HIM_SWORD.getDefaultInstance(), 80, ShopEntry.Type.WEAPON));
        shop.add(new ShopEntry(ModItems.HIM_FIREBALL.getDefaultInstance(), 150, ShopEntry.Type.WEAPON));
        shop.add(new ShopEntry(ModItems.HIM_DOMAIN.getDefaultInstance(), 300, ShopEntry.Type.WEAPON));
        shop.add(new ShopEntry(TMMItems.LOCKPICK.getDefaultInstance(), 80, ShopEntry.Type.TOOL));
        return shop;
    }

    @Override
    public List<ItemStack> getDefaultItems() {
        return List.of(ModItems.HIM_SWORD.getDefaultInstance());
    }
}
