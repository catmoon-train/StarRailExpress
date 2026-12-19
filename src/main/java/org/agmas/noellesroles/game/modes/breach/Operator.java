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
import org.agmas.noellesroles.game.modes.biohazard.content.BioGunItem;
import org.agmas.noellesroles.game.modes.biohazard.content.BiohazardItems;
import org.agmas.noellesroles.game.modes.breach.BreachNet.Action;
import org.agmas.noellesroles.game.modes.breach.BreachNet.Agent;

final class Operator {
    final GameProfile profile;
    final int team, slot;
    final Arsenal[] guns = {null, Arsenal.SPARK};
    final int[] ammo = new int[2], reserve = new int[2], paid = new int[2];
    private final GunTrade.Gear[] original = new GunTrade.Gear[2];
    Agent agent;
    boolean locked;
    int hp = BreachNet.MAX_HP;
    final SkillStock skills = new SkillStock();
    int cash, armor, kills, revealed, reload, useUntil, progress;
    /** 整场累计的击败与出局次数，供 Tab 战况页与终局回放显示；不随回合重置。 */
    int totalKills, totalDeaths;
    final ControlEffects controls = new ControlEffects();
    int castUntil, lastFireTick = -100;
    final BreachFire fire = new BreachFire();
    final BreachAcoustics acoustics = new BreachAcoustics();
    final HitRig.History poses = new HitRig.History();
    BreachNet.Input buffered;
    int processed;
    int fieldTicks, concealed, guard, nextDry;
    Vec3 field;
    double speed;
    Vec3 lastPos;
    Arsenal held;
    final EquipDelay draw = new EquipDelay();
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
    int oldArmor, armorPaid, strikeAt, nextSwing, interactionSlot;
    boolean heavy;
    boolean blade(ServerPlayer player) {
        return player.getInventory().selected == 2 && player.getMainHandItem().is(BreachItems.BLADE);
    }
    void spawn(ServerPlayer player, boolean reset) {
        if (reset || hp <= 0) {
            guns[0] = null;
            guns[1] = Arsenal.SPARK;
            armor = 0;
        }
        oldArmor = armor;
        armorPaid = strikeAt = nextSwing = 0;
        hp = BreachNet.MAX_HP;
        field = null;
        fieldTicks = concealed = guard = 0;
        controls.reset();
        castUntil = 0;
        lastFireTick = -100;
        kills = revealed = reload = useUntil = progress = 0;
        for (int i = 0; i < guns.length; i++) clearPurchase(i);
        fire.reset();
        acoustics.reset();
        poses.reset();
        buffered = null;
        nextDry = 0;
        speed = 0;
        lastPos = player.position();
        scale(player, true);
        player.getInventory().clearContent();
        player.getInventory().setItem(2, new ItemStack(BreachItems.BLADE));
        equip(player, guns[1]);
        if (guns[0] != null) equip(player, guns[0]);
        draw.reset(player.getMainHandItem());
    }
    static ItemStack gearStack(Arsenal gun) {
        var stack = new ItemStack(BiohazardItems.itemForGun(gun.model()));
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putInt("breach_mag", gun.capacity));
        return stack;
    }
    private void equip(ServerPlayer p, Arsenal gun) {
        int i = gun.slot();
        p.getInventory().selected = i;
        putGear(p, gun, gun.capacity, gun.capacity * 3);
        p.connection.send(new ClientboundSetCarriedItemPacket(i));
    }
    // 捡取、地面换枪、丢弃和跨轮均切断购买凭证，哪怕拿回的是同款枪。
    private void clearPurchase(int slot) {
        original[slot] = null;
        paid[slot] = 0;
    }
    private void putGear(ServerPlayer p, Arsenal gun, int loaded, int spare) {
        int i = gun.slot();
        guns[i] = gun;
        ammo[i] = loaded;
        reserve[i] = spare;
        clearPurchase(i);
        p.getInventory().setItem(i, gearStack(gun));
        updateHeld(p);
    }
    boolean pickup(ServerPlayer p, Arsenal gun, int loaded, int spare) {
        Arsenal current = guns[gun.slot()];
        if (current != null && current != Arsenal.SPARK) return false;
        putGear(p, gun, loaded, spare);
        return true;
    }
    void replaceGear(ServerPlayer p, Arsenal gun, int loaded, int spare) {
        int slot = gun.slot();
        p.getInventory().selected = slot;
        lowerGun();
        putGear(p, gun, loaded, spare);
        p.connection.send(new ClientboundSetCarriedItemPacket(slot));
    }
    void removeGear(ServerPlayer p, int i, boolean death) {
        if (i == 1 && !death) {
            equip(p, Arsenal.SPARK);
            return;
        }
        // 同步和下回合生成都要求副槽非空；死亡时仅留逻辑占位。
        guns[i] = i == 1 ? Arsenal.SPARK : null;
        ammo[i] = reserve[i] = 0;
        clearPurchase(i);
        p.getInventory().setItem(i, ItemStack.EMPTY);
        updateHeld(p);
    }
    private static boolean gear(ItemStack stack) {
        return stack.is(BreachItems.BLADE) || stack.getItem() instanceof BioGunItem;
    }
    // 以逻辑槽为准，背包里的物品只是显示，不从物品反推所有权或弹药。
    void enforceGear(ServerPlayer p) {
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack stack = inv.getItem(i);
            if (i < guns.length && guns[i] != null) {
                if (stack.getCount() != 1 || !stack.is(BiohazardItems.itemForGun(guns[i].model()))
                        || !BioGunItem.isBreachStack(stack)) inv.setItem(i, gearStack(guns[i]));
            } else if (i == 2) {
                if (!stack.is(BreachItems.BLADE) || stack.getCount() != 1) inv.setItem(i, new ItemStack(BreachItems.BLADE));
            } else if (gear(stack)) inv.setItem(i, ItemStack.EMPTY);
        }
        if (gear(p.containerMenu.getCarried())) p.containerMenu.setCarried(ItemStack.EMPTY);
        updateHeld(p);
    }
    void checkHand(ServerPlayer p, int clock) {
        if (!draw.observe(p.getMainHandItem(), clock)) return;
        updateHeld(p);
        strikeAt = 0;
        lowerGun();
    }
    private void lowerGun() {
        reload = 0;
        buffered = null;
        fire.lower();
    }
    private void updateHeld(ServerPlayer p) {
        Arsenal selected = selected(p);
        if (held == selected) return;
        held = selected;
        lowerGun();
    }
    /** Match 校验采购期及采购区；这里只接受对应商品类型的动作。 */
    boolean trade(ServerPlayer p, Action action, int id) {
        if (action == Action.BUY_SKILL || action == Action.SELL_SKILL) {
            int before = cash;
            cash = action == Action.BUY_SKILL ? skills.purchase(id, cash) : skills.refund(id, cash);
            return cash != before;
        }
        if (id == 20 || id == 21) {
            if (action != Action.BUY && action != Action.SELL_ARMOR) return false;
            boolean sell = action == Action.SELL_ARMOR;
            var trade = new ArmorTrade(oldArmor, armorPaid, armor, cash).exchange(id, sell);
            if (trade.paid() == armorPaid) return false;
            cash = trade.cash();
            armor = trade.points();
            armorPaid = trade.paid();
            return true;
        }
        if (action != Action.BUY && action != Action.SELL_GUN) return false;
        if (id < 0 || id >= Arsenal.values().length) return false;
        Arsenal target = Arsenal.values()[id];
        int i = target.slot();
        var current = new GunTrade.Gear(guns[i], ammo[i], reserve[i]);
        var before = new GunTrade(current, original[i], cash);
        var after = before.exchange(target, action == Action.SELL_GUN);
        if (before == after) return false;
        var gear = after.current();
        if (gear.gun() == null) {
            removeGear(p, i, false);
            if (p.getInventory().selected == i) {
                p.getInventory().selected = 1;
                p.connection.send(new ClientboundSetCarriedItemPacket(1));
                updateHeld(p);
            }
        } else replaceGear(p, gear.gun(), gear.loaded(), gear.spare());
        original[i] = after.original();
        paid[i] = after.paid();
        cash = after.cash();
        return true;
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
    /** 开火请求跟在当帧移动包之后；优先取本帧最后一次已接受的位移，而不是整刻累计路程。 */
    double shotSpeed(ServerPlayer p) {
        return p.position().subtract(lastPos).horizontalDistanceSqr() > 1e-8
                ? p.getKnownMovement().horizontalDistance() : speed;
    }
    void tick(ServerPlayer p) {
        speed = p.position().subtract(lastPos).horizontalDistance();
        lastPos = p.position();
        poses.record(new HitRig(p));
        controls.tick();
        if (castUntil > 0) castUntil--;
        if (revealed > 0) revealed--;
        if (concealed > 0) concealed--;
        if (guard > 0) guard--;
        updateHeld(p);
        if (reload > 0 && --reload == 0 && held != null) {
            int i = held.slot();
            int take = Math.min(held.capacity - ammo[i], reserve[i]);
            reserve[i] -= take;
            ammo[i] += take;
        }
    }
}
