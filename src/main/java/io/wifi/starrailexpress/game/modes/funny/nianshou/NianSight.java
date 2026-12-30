package io.wifi.starrailexpress.game.modes.funny.nianshou;

import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.content.entity.NianBeastEntity;
import io.wifi.starrailexpress.game.roles.SpecialGameModeRoles;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import org.agmas.noellesroles.init.ModEffects;

import java.util.OptionalInt;

/** 近距只对观察者本人有效。全场显形来自服务端的伪装发光位或已授权的远距快照。 */
public final class NianSight {
    public static final int RANGE = 16;
    private static final String SUPPLY = "sre:nian_supply";
    private static final OptionalInt GOLD = OptionalInt.of(0xffbf43);

    private NianSight() {}

    static ItemStack supply() {
        var stack = new ItemStack(Items.FIREWORK_ROCKET);
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putBoolean(SUPPLY, true));
        return stack;
    }

    public static boolean participant(SREGameWorldComponent game, Player viewer) {
        return game != null && game.getGameStatus() == SREGameWorldComponent.GameStatus.ACTIVE
                && game.getGameMode() instanceof SRENianShouGameMode && playing(viewer);
    }

    private static boolean playing(Player player) {
        return player != null && player.isAlive() && !player.isRemoved() && !player.isSpectator() && !player.isCreative();
    }

    public static boolean hunter(SREGameWorldComponent game, Player viewer) {
        return participant(game, viewer) && game.getRole(viewer) == SpecialGameModeRoles.NIAN_HUNTER;
    }

    /** 复用杀手视野的开关与阵营配色，但不额外暴露普通掉落物、已布置的鞭炮或旁观者。 */
    public static boolean beastTarget(SREGameWorldComponent game, Player viewer, Entity target) {
        if (!(target instanceof Player other) || other == viewer || !playing(other)) return false;
        return SpecialGameModeRoles.isNianRole(game.getRole(other));
    }

    static boolean visible(double distanceSqr, boolean revealed) {
        return revealed || distanceSqr <= RANGE * RANGE;
    }

    /** 仅供存活讨伐者使用。展示实体的物品栈可正常同步，服务端 Rocket 子类本身不会同步。 */
    public static OptionalInt hunterOutline(SREGameWorldComponent game, Player viewer, Entity target, boolean remote) {
        if (target instanceof Display.ItemDisplay display) {
            var stack = display.getSlot(0).get();
            return stack.is(Items.FIREWORK_ROCKET) && stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY)
                    .contains(SUPPLY) ? GOLD : OptionalInt.empty();
        }
        if (target instanceof Player beast && beast != viewer && playing(beast)
                && game.getRole(beast) == SpecialGameModeRoles.NIAN_BEAST && !viewer.hasEffect(ModEffects.SAFE_TIME)
                && visible(viewer.distanceToSqr(beast), remote || beast.isCurrentlyGlowing() || NianBeastEntity.isRevealed(beast))) {
            return OptionalInt.of(SpecialGameModeRoles.NIAN_BEAST.color());
        }
        return OptionalInt.empty();
    }
}
