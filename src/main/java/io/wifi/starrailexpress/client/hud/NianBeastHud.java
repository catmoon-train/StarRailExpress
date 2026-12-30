package io.wifi.starrailexpress.client.hud;

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREGameTimeComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.client.DeathCinematicClient;
import io.wifi.starrailexpress.client.disguise.ClientEntityDisguiseCache;
import io.wifi.starrailexpress.client.gui.OpeningPresentationCoordinator;
import io.wifi.starrailexpress.client.hud.NianSkillBar.Gun;
import io.wifi.starrailexpress.client.hud.NianSkillBar.Icon;
import io.wifi.starrailexpress.client.hud.NianSkillBar.Slot;
import io.wifi.starrailexpress.event.client.ClientGameplayEvents;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.modes.funny.nianshou.NianGunState;
import io.wifi.starrailexpress.game.modes.funny.nianshou.NianShouKit;
import io.wifi.starrailexpress.game.modes.funny.nianshou.SRENianShouGameMode;
import io.wifi.starrailexpress.game.roles.SpecialGameModeRoles;
import io.wifi.starrailexpress.index.TMMEntities;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.CustomModelData;
import org.agmas.noellesroles.init.ModEffects;

import java.util.UUID;
import java.util.function.IntPredicate;

/** 围猎年兽的本地技能条。仅限制年兽选槽，技能释放和冷却仍走原有物品逻辑。 */
public final class NianBeastHud {
    private static final String HUD = "hud.sre.nianshou.";
    private static boolean registered;
    private static NianBeastHud current;

    private final UUID owner;
    private final boolean beast;
    private final Skill[] skills;
    private final Slot[] slots;
    private int tick = -1, selected = -1;
    private boolean hasKit;
    private Component useHint, status;
    private Gun gun;

    private NianBeastHud(UUID owner, boolean beast) {
        this.owner = owner;
        this.beast = beast;
        skills = beast ? new Skill[]{new Skill(Icon.CLAW, "message.sre.nianshou.claw"),
                new Skill(Icon.CHARGE, "message.sre.nianshou.charge"), new Skill(Icon.ROAR, "message.sre.nianshou.roar")}
                : new Skill[]{new Skill(Icon.SHOT, HUD + "shot"), new Skill(Icon.FIRECRACKER, HUD + "firecracker")};
        slots = new Slot[skills.length];
    }

    public static void register() {
        if (registered) return;
        registered = true;
        // 角色回调仅在脏帧入队；原版 GuiGraphics 不进入该重放队列，需逐帧画缓存好的技能签。
        HudRenderCallback.EVENT.register((graphics, delta) -> render(graphics));
        // 本体在开局的世界 tick 开头选中第九格；等发放同步后纠正，不在渲染阶段改选槽。
        ClientTickEvents.END_WORLD_TICK.register(world -> {
            var client = Minecraft.getInstance();
            if (client.level == world && beastActive()) selectBeastSkill(client.player.getInventory(), 0);
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> current = null);
    }

    /** 仅看当前世界和本人身份，不依赖技能签是否已渲染、是否开屏或隐藏 HUD。 */
    public static boolean beastActive() {
        var role = activeRole(Minecraft.getInstance());
        return role != null && role == SpecialGameModeRoles.NIAN_BEAST;
    }

    private static SRERole activeRole(Minecraft client) {
        if (client == null || client.player == null || client.level == null || client.player.level() != client.level)
            return null;
        var game = SREGameWorldComponent.getInstance(client.level);
        if (game.getGameStatus() != SREGameWorldComponent.GameStatus.ACTIVE
                || !(game.getGameMode() instanceof SRENianShouGameMode)) return null;
        LocalPlayer player = client.player;
        return player.isAlive() && !player.isSpectator() && !player.isCreative() && GameUtils.isPlayerAliveAndSurvival(player)
                ? game.getRole(player) : null;
    }

    /** 只认技能签对应的本人绑定物品，不把普通燧石、钥匙或空槽当成技能。 */
    public static boolean beastSkillSlot(Inventory inventory, int slot) {
        if (!Inventory.isHotbarSlot(slot)) return false;
        var stack = inventory.getItem(slot);
        return !stack.isEmpty() && (stack.is(NianShouKit.displayItem(Icon.CLAW.name()))
                || stack.is(NianShouKit.displayItem(Icon.CHARGE.name())) || stack.is(NianShouKit.displayItem(Icon.ROAR.name())))
                && NianShouKit.displayOwned(stack.get(DataComponents.CUSTOM_DATA), inventory.player.getUUID());
    }

    public static void selectBeastSkill(Inventory inventory, double direction) {
        int next = nextBeastSlot(inventory.selected, direction, Inventory.getSelectionSize(),
                slot -> beastSkillSlot(inventory, slot));
        if (next != inventory.selected) inventory.selected = next;
    }

    /** 方向为零时仅修复无效选择；滚轮按原版方向走一步，跳过所有未绑定槽。 */
    static int nextBeastSlot(int selected, double direction, int size, IntPredicate valid) {
        int step = -(int) Math.signum(direction);
        if (step == 0 && valid.test(selected)) return selected;
        for (int i = 0; i < size; i++) {
            int slot = step == 0 ? i : Math.floorMod(selected + step * (i + 1), size);
            if (valid.test(slot)) return slot;
        }
        return selected;
    }

    private static void render(GuiGraphics graphics) {
        Minecraft client = Minecraft.getInstance();
        LocalPlayer player = client.player;
        var role = activeRole(client);
        if (role == null || client.options.hideGui || client.screen != null || client.getCameraEntity() != player
                || OpeningPresentationCoordinator.shouldSuppressGameplayHud() || DeathCinematicClient.shouldHideHud()
                || !ClientGameplayEvents.ALLOW_AUXILIARY_HUD.invoker().allow(player)) {
            current = null;
            return;
        }
        boolean beast = role == SpecialGameModeRoles.NIAN_BEAST;
        if (!beast && role != SpecialGameModeRoles.NIAN_HUNTER) {
            current = null;
            return;
        }
        if (current == null || current.beast != beast || !current.owner.equals(player.getUUID())) {
            current = new NianBeastHud(player.getUUID(), beast);
        }
        if (current.tick != player.tickCount || current.selected != player.getInventory().selected) {
            current.update(client, player);
        }
        if (current.hasKit) NianSkillBar.renderGun(graphics, client.font, current.useHint, current.status,
                current.gun, current.slots);
    }

    private void update(Minecraft client, LocalPlayer player) {
        tick = player.tickCount;
        selected = player.getInventory().selected;
        hasKit = false;
        for (int i = 0; i < skills.length; i++) {
            slots[i] = skills[i].read(player, client.options.keyHotbarSlots, owner);
            hasKit |= slots[i].count() != 0;
        }
        gun = !beast && slots[0].count() != 0 ? skills[0].gun : null;
        boolean bash = gun != null && slots[0].selected() && gun.ammo() == 0;
        KeyMapping action = bash ? client.options.keyAttack : client.options.keyUse;
        useHint = action.isUnbound() ? Component.translatable(HUD + (bash ? "gun.bash_unbound" : "use_unbound"))
                : Component.translatable(HUD + (bash ? "gun.bash" : "use"), action.getTranslatedKeyMessage());
        status = status(client, player);
    }

    static Gun gunInfo(NianGunState state, int ammo) {
        return state == null ? null : new Gun(Component.translatable(HUD + "gun.materials", state.materials()),
                Component.translatable(HUD + "gun.modules", state.chamber(), state.fuse(), state.barrel()),
                state.canUpgrade(), ammo);
    }

    private Component status(Minecraft client, LocalPlayer player) {
        // 安全期由服务端效果同步，不用本地配置猜测时长。
        var safe = player.getEffect(ModEffects.SAFE_TIME);
        if (safe != null && safe.getDuration() > 0) {
            return Component.translatable(HUD + "safe", NianSkillBar.seconds(safe.getDuration()));
        }
        if (!beast) {
            if (gun == null || !slots[0].selected()) return null;
            if (client.options.keyUse.isUnbound()) return gun.ammo() == 0 ? Component.translatable(HUD + "use_unbound") : null;
            var sneak = client.options.keyShift;
            return sneak.isUnbound() ? Component.translatable(HUD + "gun.unbound")
                    : Component.translatable(HUD + "gun.modify", sneak.getTranslatedKeyMessage(),
                            client.options.keyUse.getTranslatedKeyMessage());
        }
        var disguise = ClientEntityDisguiseCache.get(owner);
        var tag = disguise.nbt();
        if (disguise.type() != TMMEntities.NIAN_BEAST || tag == null || !tag.contains("NianStart")) return null;
        String action = tag.getString("NianAction");
        long now = SREGameTimeComponent.KEY.get(player.level()).getTicksFromGameStart();
        int left = actionRemaining(action, tag.getLong("NianStart"), now);
        return left == 0 ? null : Component.translatable(HUD + action, NianSkillBar.seconds(left));
    }

    static int actionRemaining(String action, long start, long now) {
        long age = Math.max(0, now - start);
        return (int) Math.max(0, NianShouKit.actionDuration(action) - age);
    }

    /** 同一叠鞭炮被拆开时，优先显示手上那叠，其次为第一个快捷栏槽。 */
    static int preferredSlot(int previous, int candidate, int selected, int hotbarSize) {
        if (candidate < 0 || candidate >= hotbarSize) return previous;
        return previous < 0 || candidate == selected ? candidate : previous;
    }

    private static final class Skill {
        final Icon icon;
        final Item item;
        final Component name;
        private CustomData lastData;
        private CustomModelData lastModel;
        private Gun gun;
        private boolean owned;

        Skill(Icon icon, String nameKey) {
            this.icon = icon;
            item = NianShouKit.displayItem(icon.name());
            name = Component.translatable(nameKey);
        }

        Slot read(LocalPlayer player, KeyMapping[] keys, UUID owner) {
            var inventory = player.getInventory();
            int slot = -1, count = 0;
            for (int i = 0; i < inventory.getContainerSize(); i++) {
                var stack = inventory.getItem(i);
                if (stack.isEmpty() || !stack.is(item)) continue;
                // 物品组件不可变。只有换了一份数据才拷贝标记校验持有人。
                var data = stack.get(DataComponents.CUSTOM_DATA);
                var model = icon == Icon.SHOT ? stack.get(DataComponents.CUSTOM_MODEL_DATA) : null;
                if (data != lastData || model != lastModel) {
                    lastData = data;
                    lastModel = model;
                    if (icon == Icon.SHOT) {
                        var display = NianShouKit.displayGunInfo(stack, owner, null);
                        gun = display == null ? null : gunInfo(display.state(), display.ammo());
                        owned = gun != null;
                    } else owned = NianShouKit.displayOwned(data, owner);
                }
                if (!owned) continue;
                count += stack.getCount();
                slot = preferredSlot(slot, i, inventory.selected, keys.length);
                if (icon == Icon.SHOT) break;
            }
            boolean limited = icon == Icon.FIRECRACKER;
            Component key;
            if (count == 0) key = Component.translatable(HUD + (limited ? "empty" : "missing"));
            else if (slot < 0) key = Component.translatable(HUD + "stowed");
            else if (keys[slot].isUnbound()) key = Component.translatable(HUD + "unbound");
            else key = keys[slot].getTranslatedKeyMessage();
            var cooldowns = player.getCooldowns();
            var cooldown = cooldowns.cooldowns.get(item);
            int left = cooldown == null ? 0 : Math.max(0, cooldown.endTime - cooldowns.tickCount);
            int total = cooldown == null ? 0 : cooldown.endTime - cooldown.startTime;
            return new Slot(icon, name, key, slot >= 0 && slot == inventory.selected,
                    limited || count == 0 ? count : -1, left, total);
        }
    }
}
