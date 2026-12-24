package org.agmas.noellesroles.game.roles.shinjuku;

import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.cca.SREArmorPlayerComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerMoodComponent;
import io.wifi.starrailexpress.cca.SREWeakArmorPlayerComponent;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.roles.killer.dream.DreamHealthComponent;
import org.agmas.noellesroles.game.roles.killer.dream.VirtualShieldComponent;

import java.util.HashMap;
import java.util.Map;

/** 只保存一次。开局保护照常计时，重赛不能洗掉列车武器、位移和限时防护的剩余时间。 */
final class TrainLoadout {
    final Vec3 origin;
    final ListTag items;
    final int slot, health, bonus, virtualShield;
    final CompoundTag armor = new CompoundTag(), weak = new CompoundTag();
    final Map<Item, Integer> cooldowns = new HashMap<>();
    final long step;
    private final float gojoMood;

    TrainLoadout(ServerPlayer p, boolean rematch) {
        origin = p.position();
        gojoMood = SREGameWorldComponent.KEY.get(p.level()).getRole(p) instanceof GojoRole
                ? SREPlayerMoodComponent.KEY.get(p).getMood() : -1f;
        p.closeContainer();
        p.stopUsingItem();
        var inv = p.getInventory();
        slot = inv.selected;
        items = inv.save(new ListTag());
        var dream = DreamHealthComponent.KEY.get(p);
        health = dream.currentHealth(); bonus = dream.bonusMaxHealth;
        virtualShield = VirtualShieldComponent.KEY.get(p).currentShield();
        SREArmorPlayerComponent.KEY.get(p).writeToSyncNbt(armor, p.registryAccess());
        SREWeakArmorPlayerComponent.KEY.get(p).writeToSyncNbt(weak, p.registryAccess());
        var data = RoleData.getNullable(ShinjukuData.class, p);
        step = data == null ? 0 : Math.max(0, data.stepReady - p.level().getGameTime());
        var cd = p.getCooldowns();
        if (rematch) cd.cooldowns.forEach((item, v) -> cooldowns.put(item, v.endTime - cd.tickCount));
    }

    static void enter(ServerPlayer p, int hp) {
        p.stopUsingItem();
        p.getInventory().clearContent();
        p.inventoryMenu.broadcastChanges();
        VirtualShieldComponent.KEY.get(p).clearShield();
        SREArmorPlayerComponent.KEY.get(p).setArmor(0, true);
        SREWeakArmorPlayerComponent.KEY.get(p).clear();
        var dream = DreamHealthComponent.KEY.get(p);
        dream.setBonusMaxHealth(ShinjukuCombat.HEALTH - DreamHealthComponent.maxHealth());
        dream.setHealth(hp);
    }

    void restore(ServerPlayer p, boolean keepGear) {
        var dream = DreamHealthComponent.KEY.get(p);
        dream.setBonusMaxHealth(bonus);
        dream.baseHealth = Math.max(1, health);
        dream.lastHurtGameTime = p.level().getGameTime();
        dream.sync();
        if (!keepGear) return;
        if (gojoMood >= 0 && !p.isSpectator()) SREPlayerMoodComponent.KEY.get(p).setMood(gojoMood);
        p.getInventory().load(items);
        p.getInventory().selected = slot;
        p.inventoryMenu.broadcastChanges();
        var strong = SREArmorPlayerComponent.KEY.get(p);
        strong.readFromSyncNbt(armor, p.registryAccess()); strong.sync();
        var fragile = SREWeakArmorPlayerComponent.KEY.get(p);
        fragile.readFromSyncNbt(weak, p.registryAccess()); fragile.sync();
        VirtualShieldComponent.KEY.get(p).setShield(virtualShield);
        var cd = p.getCooldowns();
        cooldowns.forEach((item, left) -> {
            var current = cd.cooldowns.get(item);
            if (left > 0 && (current == null || current.endTime - cd.tickCount < left)) cd.addCooldown(item, left);
        });
        var data = RoleData.getNullable(ShinjukuData.class, p);
        if (data != null && step > 0) data.stepReady = p.level().getGameTime() + step;
    }
}
