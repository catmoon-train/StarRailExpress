package io.wifi.starrailexpress.game.modes.doors.item;

import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.modes.doors.SREDoorGameMode;
import io.wifi.starrailexpress.game.modes.doors.killer.DoorKillerRoles;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * 特殊杀手暗影导演快捷栏工具：熄灯 / 反锁 / 专属灾变 / 实体降临。
 */
public class DoorDirectorToolItem extends Item {
    public enum Action {
        BLACKOUT,
        LOCK_DOOR,
        SPECIAL_EVENT,
        MANIFEST
    }

    private final Action action;

    public DoorDirectorToolItem(Action action, Properties properties) {
        super(properties);
        this.action = action;
    }

    public Action getAction() {
        return action;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.getCooldowns().isOnCooldown(this)) {
            return InteractionResultHolder.fail(stack);
        }
        if (level.isClientSide) {
            return InteractionResultHolder.success(stack);
        }
        if (!(player instanceof ServerPlayer sp)) {
            return InteractionResultHolder.pass(stack);
        }
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(level);
        if (!game.isRunning() || !(game.getGameMode() instanceof SREDoorGameMode doorMode)) {
            return InteractionResultHolder.pass(stack);
        }
        if (!GameUtils.isPlayerAliveAndSurvival(sp) || !DoorKillerRoles.isDoorKiller(game.getRole(sp))) {
            return InteractionResultHolder.fail(stack);
        }
        boolean ok = doorMode.triggerDirectorAction(sp, action);
        return ok ? InteractionResultHolder.consume(stack) : InteractionResultHolder.fail(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        String key = switch (action) {
            case BLACKOUT -> "tooltip.sre.door_director_blackout";
            case LOCK_DOOR -> "tooltip.sre.door_director_lock";
            case SPECIAL_EVENT -> "tooltip.sre.door_director_event";
            case MANIFEST -> "tooltip.sre.door_director_manifest";
        };
        tooltip.add(Component.translatable(key).withStyle(ChatFormatting.GRAY));
    }
}
