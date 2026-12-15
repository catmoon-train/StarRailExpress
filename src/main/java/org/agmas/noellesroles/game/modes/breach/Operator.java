package org.agmas.noellesroles.game.modes.breach;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.game.modes.biohazard.content.BiohazardItems;
import org.agmas.noellesroles.game.modes.breach.BreachNet.Agent;

final class Operator {
    final GameProfile profile;
    final int team, slot;
    final Arsenal[] guns = {null, Arsenal.SPARK};
    final int[] ammo = new int[2], reserve = new int[2], paid = new int[2];
    Agent agent;
    boolean locked;
    int hp = BreachNet.MAX_HP;
    final SkillStock skills = new SkillStock();
    int cash, armor, kills, revealed, reload, lastShot, chain, aim, useUntil, progress;
    int silenced, fieldTicks, concealed, guard;
    Vec3 field;
    double nextShot, speed;
    Vec3 lastPos;
    Arsenal held;
    boolean online = true;

    Operator(ServerPlayer player, int index) {
        profile = player.getGameProfile();
        team = index % 2;
        slot = index / 2;
        agent = Agent.DRAFT.get(slot % Agent.DRAFT.size());
    }
    static void scale(ServerPlayer player, boolean enabled) {
        var attr = player.getAttribute(Attributes.SCALE);
        var id = Noellesroles.id("breach_size");
        if (attr == null) return;
        attr.removeModifier(id);
        if (enabled) attr.addTransientModifier(new AttributeModifier(id, -.30, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    }
    void spawn(ServerPlayer player, boolean reset) {
        if (reset || hp <= 0) {
            guns[0] = null;
            guns[1] = Arsenal.SPARK;
            armor = 0;
        }
        hp = BreachNet.MAX_HP;
        field = null;
        fieldTicks = silenced = concealed = guard = 0;
        paid[0] = paid[1] = kills = revealed = reload = chain = aim = useUntil = progress = 0;
        nextShot = speed = 0;
        lastShot = -100;
        lastPos = player.position();
        scale(player, true);
        player.getInventory().clearContent();
        equip(player, guns[1]);
        if (guns[0] != null) equip(player, guns[0]);
    }
    private void equip(ServerPlayer p, Arsenal gun) {
        int i = gun.slot();
        guns[i] = held = gun;
        ammo[i] = gun.capacity;
        reserve[i] = gun.capacity * 3;
        var stack = new ItemStack(BiohazardItems.itemForGun(gun.model()));
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putInt("breach_mag", gun.capacity));
        p.getInventory().setItem(i, stack);
        p.getInventory().selected = i;
        p.connection.send(new ClientboundSetCarriedItemPacket(i));
    }
    void buy(ServerPlayer p, int id) {
        if (id == 20 || id == 21) {
            int points = id == 20 ? 25 : 50, price = id == 20 ? 400 : 1000;
            if (armor < points && cash >= price) {
                cash -= price;
                armor = points;
            }
        } else if (id >= 0 && id < Arsenal.values().length) {
            var gun = Arsenal.values()[id];
            int i = gun.slot();
            if (guns[i] == gun || cash + paid[i] < gun.price) return;
            cash += paid[i] - gun.price;
            paid[i] = gun.price;
            equip(p, gun);
        }
    }
    Arsenal selected(ServerPlayer p) {
        int i = p.getInventory().selected;
        return i < 2 && guns[i] != null && p.getMainHandItem().is(BiohazardItems.itemForGun(guns[i].model())) ? guns[i] : null;
    }
    void earn(int value) { cash = Math.min(9000, cash + value); }
    void damage(int amount) {
        if (guard > 0) amount = Math.max(1, Math.round(amount * .7f));
        int absorbed = Math.min(armor, Math.round(amount * .66f));
        armor -= absorbed;
        hp = Math.max(0, hp - amount + absorbed);
    }
    void tick(ServerPlayer p) {
        speed = p.position().subtract(lastPos).horizontalDistance();
        lastPos = p.position();
        if (silenced > 0) silenced--;
        if (revealed > 0) revealed--;
        if (concealed > 0) concealed--;
        if (guard > 0) guard--;
        if (held != selected(p)) {
            held = selected(p);
            reload = chain = aim = 0;
        }
        if (reload > 0 && --reload == 0 && held != null) {
            int i = held.slot();
            int take = Math.min(held.capacity - ammo[i], reserve[i]);
            reserve[i] -= take;
            ammo[i] += take;
        }
    }
}
