package org.agmas.noellesroles.game.christmas.gift;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import org.agmas.noellesroles.game.christmas.ChristmasItems;
import org.agmas.noellesroles.game.christmas.ChristmasRuntime;
import io.wifi.starrailexpress.cca.SREPlayerTaskComponent;

/** 真礼盒权重与恶作剧规则。 */
public final class GiftLootRules {
    private GiftLootRules() {}
    public enum Loot { ORNAMENT, CANDY, DEFUSER, BELL, TICKET }
    public static Loot roll(int ticket) {
        if (ticket < 0 || ticket >= 100) throw new IllegalArgumentException("ticket must be in [0,100)");
        if (ticket < 30) return Loot.ORNAMENT;
        if (ticket < 60) return Loot.CANDY;
        if (ticket < 80) return Loot.DEFUSER;
        if (ticket < 90) return Loot.BELL;
        return Loot.TICKET;
    }
    public static void reward(ServerPlayer player) {
        if (!ChristmasRuntime.eligible(player)) return;
        var item = switch (roll(player.getRandom().nextInt(100))) {
            case ORNAMENT -> ChristmasItems.FESTIVE_ORNAMENT;
            case CANDY -> ChristmasItems.HOT_COCOA;
            case DEFUSER -> ChristmasItems.GINGERBREAD_CHARM;
            case BELL -> ChristmasItems.SLEIGH_BELL;
            case TICKET -> ChristmasItems.TASK_SKIP_TICKET;
        };
        ChristmasItems.give(player, new ItemStack(item));
        ChristmasRuntime.reward(player, 2);
    }
    public static void prank(ServerPlayer player) {
        if (!ChristmasRuntime.eligible(player)) return;
        switch (player.getRandom().nextInt(3)) {
            case 0 -> player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 100, 1));
            case 1 -> player.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 60));
            case 2 -> io.wifi.starrailexpress.cca.SREPlayerMoodComponent.KEY.get(player).addMood(-.15f);
        }
    }
    public static boolean skipTask(ServerPlayer player) {
        var data = SREPlayerTaskComponent.KEY.get(player);
        if (data.tasks.isEmpty()) return false;
        var type = data.tasks.keySet().iterator().next();
        data.tasks.remove(type);
        data.parallelTaskTypes.remove(type);
        data.sync();
        return true;
    }
}
