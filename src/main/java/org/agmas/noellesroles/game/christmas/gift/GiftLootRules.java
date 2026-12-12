package org.agmas.noellesroles.game.christmas.gift;

import io.wifi.starrailexpress.cca.SREPlayerMoodComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.cca.SREPlayerTaskComponent;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.game.christmas.ChristmasItems;
import org.agmas.noellesroles.game.christmas.ChristmasRuntime;

/** 真礼盒权重、圣诞树祈愿等级池与恶作剧规则。 */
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

    /** 圣诞树祈愿物品池：随树等级提升稀有道具（拆弹钳/礼花铃/免做券）概率。 */
    public static Item rollTreeWish(int ticket, int treeLevel) {
        if (ticket < 0 || ticket >= 100) throw new IllegalArgumentException("ticket must be in [0,100)");
        int lv = Math.clamp(treeLevel, 1, 3);
        if (lv == 1) {
            if (ticket < 28) return ChristmasItems.FESTIVE_ORNAMENT;
            if (ticket < 52) return ChristmasItems.CANDY_CANE;
            if (ticket < 72) return ChristmasItems.HOT_COCOA;
            if (ticket < 84) return ChristmasItems.GINGERBREAD_CHARM;
            if (ticket < 92) return ChristmasItems.SLEIGH_BELL;
            if (ticket < 97) return ChristmasItems.DEFUSER;
            return ChristmasItems.PARTY_BELL;
        }
        if (lv == 2) {
            if (ticket < 24) return ChristmasItems.FESTIVE_ORNAMENT;
            if (ticket < 44) return ChristmasItems.CANDY_CANE;
            if (ticket < 60) return ChristmasItems.HOT_COCOA;
            if (ticket < 74) return ChristmasItems.GINGERBREAD_CHARM;
            if (ticket < 84) return ChristmasItems.SLEIGH_BELL;
            if (ticket < 92) return ChristmasItems.DEFUSER;
            if (ticket < 97) return ChristmasItems.PARTY_BELL;
            return ChristmasItems.TASK_SKIP_TICKET;
        }
        if (ticket < 18) return ChristmasItems.FESTIVE_ORNAMENT;
        if (ticket < 34) return ChristmasItems.CANDY_CANE;
        if (ticket < 48) return ChristmasItems.HOT_COCOA;
        if (ticket < 64) return ChristmasItems.GINGERBREAD_CHARM;
        if (ticket < 76) return ChristmasItems.SLEIGH_BELL;
        if (ticket < 86) return ChristmasItems.DEFUSER;
        if (ticket < 94) return ChristmasItems.PARTY_BELL;
        return ChristmasItems.TASK_SKIP_TICKET;
    }

    public static void reward(ServerPlayer player) {
        if (!ChristmasRuntime.eligible(player)) return;
        Item item = switch (roll(player.getRandom().nextInt(100))) {
            case ORNAMENT -> ChristmasItems.FESTIVE_ORNAMENT;
            case CANDY -> ChristmasItems.HOT_COCOA;
            case DEFUSER -> ChristmasItems.GINGERBREAD_CHARM;
            case BELL -> ChristmasItems.SLEIGH_BELL;
            case TICKET -> ChristmasItems.TASK_SKIP_TICKET;
        };
        ChristmasItems.give(player, new ItemStack(item));
        ChristmasRuntime.reward(player, 2);
    }

    public static ItemStack giveTreeWishLoot(ServerPlayer player, int treeLevel) {
        if (!ChristmasRuntime.eligible(player)) return ItemStack.EMPTY;
        Item item = rollTreeWish(player.getRandom().nextInt(100), treeLevel);
        ItemStack stack = new ItemStack(item);
        ChristmasItems.give(player, stack.copy());
        SREPlayerShopComponent.KEY.get(player).addToBalance(10 + Math.max(0, treeLevel - 1) * 5);
        ChristmasRuntime.reward(player, 2);
        return stack;
    }

    /** 惊喜盲盒礼随机 4 选 1 节日祝福事件。 */
    public static int deliverSurpriseEvent(ServerPlayer sender, ServerPlayer target, boolean isKiller) {
        int roll = target.getRandom().nextInt(4);
        switch (roll) {
            case 0 -> {
                SREPlayerShopComponent.KEY.get(target).addToBalance(50);
                target.serverLevel().sendParticles(ParticleTypes.WAX_ON, target.getX(), target.getY() + 1.2, target.getZ(), 16, 0.4, 0.5, 0.4, 0.05);
                target.displayClientMessage(Component.translatable("message.noellesroles.christmas.surprise.coins", sender.getDisplayName()), true);
            }
            case 1 -> {
                ChristmasItems.give(target, new ItemStack(ChristmasItems.CANDY_CANE));
                ChristmasItems.give(target, new ItemStack(ChristmasItems.HOT_COCOA));
                target.displayClientMessage(Component.translatable("message.noellesroles.christmas.surprise.sweets", sender.getDisplayName()), true);
            }
            case 2 -> {
                ChristmasItems.give(target, new ItemStack(ChristmasItems.GINGERBREAD_CHARM));
                SREPlayerMoodComponent.KEY.get(target).setMood(1f);
                target.displayClientMessage(Component.translatable("message.noellesroles.christmas.surprise.charm", sender.getDisplayName()), true);
            }
            default -> {
                if (isKiller) {
                    var knife = io.wifi.starrailexpress.index.TMMItems.KNIFE;
                    target.getCooldowns().addCooldown(knife, Math.max(target.getCooldowns().isOnCooldown(knife) ? 100 : 100, 100));
                    target.displayClientMessage(Component.translatable("message.noellesroles.christmas.surprise.naughty", sender.getDisplayName()), true);
                } else {
                    ChristmasItems.give(target, new ItemStack(ChristmasItems.SLEIGH_BELL));
                    target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 120, 0));
                    target.displayClientMessage(Component.translatable("message.noellesroles.christmas.surprise.bell", sender.getDisplayName()), true);
                }
            }
        }
        return roll;
    }

    public static void prank(ServerPlayer player) {
        if (!ChristmasRuntime.eligible(player)) return;
        switch (player.getRandom().nextInt(3)) {
            case 0 -> player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 100, 1));
            case 1 -> player.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 60));
            case 2 -> SREPlayerMoodComponent.KEY.get(player).addMood(-.15f);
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
