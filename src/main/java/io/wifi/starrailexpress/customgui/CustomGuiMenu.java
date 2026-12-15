package io.wifi.starrailexpress.customgui;

import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.ResolvableProfile;
import java.util.*;
import io.wifi.starrailexpress.customgui.CustomGuiManager.History;
import io.wifi.starrailexpress.customgui.CustomGuiManager.Selection;

/** 原版容器只用于展示。翻页不重新排序，槽位绑定 UUID，点击时重查资格。 */
final class CustomGuiMenu extends ChestMenu {
    private static final List<MenuType<ChestMenu>> TYPES = List.of(MenuType.GENERIC_9x1, MenuType.GENERIC_9x2,
            MenuType.GENERIC_9x3, MenuType.GENERIC_9x4, MenuType.GENERIC_9x5, MenuType.GENERIC_9x6);
    private final ServerPlayer owner;
    private final ServerLevel level;
    private final String id;
    private final GuiDefinition gui;
    private final long expires;
    private final Selection selection;
    private final History history;
    private final List<UUID> targets;
    private final Map<Integer, Choice> choices = new HashMap<>();
    private int page;
    private int pending = -1;
    private boolean consumed;

    private record Choice(GuiDefinition.Action action, UUID target, String value) {}

    CustomGuiMenu(int syncId, ServerPlayer owner, String id, GuiDefinition gui, Selection selection, History history) {
        super(TYPES.get(gui.rows - 1), syncId, owner.getInventory(), new SimpleContainer(gui.rows * 9), gui.rows);
        this.owner = owner;
        this.level = owner.serverLevel();
        this.id = id;
        this.gui = gui;
        this.selection = selection;
        this.history = history;
        expires = level.getGameTime() + gui.timeoutTicks;
        if (gui.selector == null) targets = List.of();
        else {
            Comparator<ServerPlayer> order = gui.selector.nearestFirst
                    ? Comparator.comparingDouble(p -> owner.distanceToSqr(p))
                    : Comparator.comparing(p -> p.getGameProfile().getName(), String.CASE_INSENSITIVE_ORDER);
            targets = level.players().stream().filter(this::eligible).sorted(order).map(Player::getUUID).toList();
        }
        renderPage();
    }

    private boolean eligible(ServerPlayer target) {
        return eligible(owner, target, gui.selector);
    }

    static boolean eligible(ServerPlayer owner, ServerPlayer target, GuiDefinition.Selector s) {
        return target != null && !target.isRemoved() && target.level() == owner.level() && (s.includeSelf || target != owner)
                && (!s.aliveOnly || GameUtils.isPlayerAliveAndSurvival(target))
                && (s.radius == 0 || owner.distanceToSqr(target) <= s.radius * s.radius)
                && (s.targetTag.isEmpty() || target.getTags().contains(s.targetTag))
                && (!s.lineOfSight || owner.hasLineOfSight(target));
    }

    static String expand(String text, ServerPlayer owner, ServerPlayer target, String value) {
        return text.replace("<player>", owner.getGameProfile().getName())
                .replace("<target>", target.getGameProfile().getName()).replace("<value>", value);
    }

    private boolean visible(GuiDefinition.Button b, ServerPlayer target) {
        return b.visible(owner.getTags(), selection == null ? null : target.getTags(), history != null);
    }

    private static ItemStack icon(String id, Component label) {
        var item = BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(id)).orElse(Items.BARRIER);
        ItemStack stack = new ItemStack(item == Items.AIR ? Items.BARRIER : item);
        stack.set(DataComponents.CUSTOM_NAME, label);
        return stack;
    }

    private void renderPage() {
        choices.clear();
        pending = -1;
        ItemStack fill = gui.background.isEmpty() ? ItemStack.EMPTY : icon(gui.background, Component.literal(" "));
        for (int i = 0; i < gui.rows * 9; i++) getSlot(i).set(fill.copy());
        ServerPlayer selected = selection == null ? owner : selection.resolve(owner);
        if (selected == null) return;
        for (var b : gui.buttons) {
            if (!visible(b, selected)) continue;
            ItemStack stack = icon(b.icon, Component.literal(expand(b.label, owner, selected, b.value)));
            if (stack.is(Items.PLAYER_HEAD) && selection != null)
                stack.set(DataComponents.PROFILE, new ResolvableProfile(selected.getGameProfile()));
            if (b.glint) stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
            stack.set(DataComponents.LORE, new ItemLore(b.lore.stream()
                    .<Component>map(line -> Component.literal(expand(line, owner, selected, b.value))).toList()));
            getSlot(b.slot).set(stack);
            choices.put(b.slot, new Choice(b, null, b.value));
        }
        if (gui.selector == null) return;
        int size = gui.capacity();
        if (page > 0) getSlot(size).set(icon("minecraft:arrow", Component.translatable("spectatorMenu.previous_page")));
        if ((page + 1) * size < targets.size()) getSlot(size + 8).set(icon("minecraft:arrow", Component.translatable("spectatorMenu.next_page")));
        for (int i = 0; i < size && page * size + i < targets.size(); i++) {
            ServerPlayer target = lookup(targets.get(page * size + i));
            if (!eligible(target)) continue;
            ItemStack head = icon("minecraft:player_head", target.getName());
            head.set(DataComponents.PROFILE, new ResolvableProfile(target.getGameProfile()));
            getSlot(i).set(head);
            choices.put(i, new Choice(gui.selector, target.getUUID(), ""));
        }
        if (targets.isEmpty()) getSlot(size / 2).set(icon("minecraft:barrier", Component.translatable("argument.entity.notfound.player")));
    }

    private ServerPlayer lookup(UUID uuid) { return level.getServer().getPlayerList().getPlayer(uuid); }

    @Override public boolean stillValid(Player player) {
        return player == owner && owner.level() == level && !consumed && level.getGameTime() < expires
                && CustomGuiManager.allowed(owner, id, gui) && (selection == null || selection.resolve(owner) != null);
    }

    @Override public ItemStack quickMoveStack(Player player, int index) { return ItemStack.EMPTY; }

    @Override public void clicked(int slot, int button, ClickType type, Player player) {
        if (!stillValid(player) || owner.containerMenu != this) return;
        if (type == ClickType.PICKUP && button == 0) choose(slot);
        // 原版客户端会预测取物，未关闭时回发完整状态消除幽灵物品。
        if (owner.containerMenu == this) sendAllDataToRemote();
    }

    private void choose(int slot) {
        int size = gui.capacity();
        if (gui.selector != null && ((slot == size && page > 0)
                || (slot == size + 8 && (page + 1) * size < targets.size()))) {
            page += slot == size ? -1 : 1;
            renderPage();
            return;
        }
        Choice choice = choices.get(slot);
        if (choice == null) return;
        var action = choice.action;
        ServerPlayer target = choice.target != null ? lookup(choice.target) : selection == null ? owner : selection.resolve(owner);
        if (target == null || (choice.target != null && !eligible(target))
                || (action instanceof GuiDefinition.Button b && !visible(b, target))) {
            renderPage();
            return;
        }
        if (action.confirm && pending != slot) {
            renderPage();
            pending = slot;
            var stack = getSlot(slot).getItem();
            stack.set(DataComponents.CUSTOM_NAME, Component.translatable("gui.confirm").append(": ").append(stack.getHoverName()));
            stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
            return;
        }
        consumed = true;
        owner.closeContainer();
        String name = owner.getGameProfile().getName(), other = target.getGameProfile().getName();
        if (!action.message.isEmpty()) owner.sendSystemMessage(Component.literal(action.message
                .replace("<player>", name).replace("<target>", other).replace("<value>", choice.value)));
        if (!action.functionId.isEmpty()) {
            CompoundTag args = new CompoundTag();
            args.putString("player", name);
            args.putString("uuid", owner.getStringUUID());
            args.putString("target", other);
            args.putString("target_uuid", target.getStringUUID());
            args.putString("gui", id);
            args.putString("value", choice.value);
            args.putInt("slot", slot);
            level.getServer().getCommands().performPrefixedCommand(owner.createCommandSourceStack()
                    .withPermission(io.wifi.starrailexpress.SREConfig.instance().customRolePermission).withSuppressedOutput(),
                    "function " + action.functionId + " " + args);
        }
        if (!CustomGuiManager.allowed(owner, id, gui) || owner.level() != level || owner.containerMenu != owner.inventoryMenu) return;
        if (action instanceof GuiDefinition.Button b && b.back && history != null) {
            CustomGuiManager.open(owner, history.id(), history.selection(), history.previous());
        } else if (!action.openGui.isEmpty()) {
            Selection next = selection;
            if (action instanceof GuiDefinition.Selector selector) {
                next = selector.carryTarget ? new Selection(target.getUUID(), id, gui, expires) : null;
            }
            // 限制循环菜单的回退栈，避免无限保留旧页面。
            History parent = history != null && history.depth() >= 32 ? null : history;
            CustomGuiManager.open(owner, action.openGui, next,
                    new History(id, selection, parent, parent == null ? 1 : parent.depth() + 1));
        }
    }
}
