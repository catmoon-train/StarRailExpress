package org.agmas.noellesroles.content.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.TooltipFlag;
import org.agmas.noellesroles.init.ModItems;

import java.util.List;

/** 复用觉醒长刀的格挡、拼刀与左键入口，只替换决斗招式和物品提示。 */
public final class RivalDuelWeaponItem extends RivalLongbladeItem {
    public enum Move { SWEEP, UPPERCUT, THRUST, CLEAVE }

    public record Strike(Move move, int damage) {}

    /** 按 85% 蓄力门槛，基础出招间隔分别为 9、10、13、6 tick。 */
    public enum Kind {
        LONGBLADE(-2.2F, new Strike(Move.SWEEP, 6), new Strike(Move.UPPERCUT, 7),
                new Strike(Move.THRUST, 8), new Strike(Move.CLEAVE, 10)),
        SCYTHE(-2.35F, new Strike(Move.UPPERCUT, 7), new Strike(Move.SWEEP, 8), new Strike(Move.CLEAVE, 11)),
        HAMMER(-2.7F, new Strike(Move.UPPERCUT, 10), new Strike(Move.CLEAVE, 13)),
        DAGGER(-1.3F, new Strike(Move.THRUST, 4), new Strike(Move.SWEEP, 5),
                new Strike(Move.THRUST, 5), new Strike(Move.UPPERCUT, 6), new Strike(Move.THRUST, 7));

        public final float speedModifier;
        public final List<Strike> combo;

        Kind(float speedModifier, Strike... strikes) {
            this.speedModifier = speedModifier;
            combo = List.of(strikes);
        }

        public Item item() {
            return switch (this) {
                case LONGBLADE -> ModItems.RIVAL_LONGBLADE;
                case SCYTHE -> ModItems.RIVAL_SCYTHE;
                case HAMMER -> ModItems.RIVAL_HAMMER;
                case DAGGER -> ModItems.RIVAL_DAGGER;
            };
        }

        public int progress(int completed, long resetAt, long now) {
            return now < resetAt && completed >= 0 && completed <= combo.size() ? completed : 0;
        }

        public Strike next(int progress) {
            return combo.get(progress % combo.size());
        }

        public int damage(Strike strike, int tier) {
            if (tier < 5) return strike.damage();
            return strike.damage() + switch (this) {
                case HAMMER -> 3;
                case DAGGER -> strike.damage() >= 6 ? 2 : 1;
                default -> 2;
            };
        }
    }

    private final Kind kind;

    public RivalDuelWeaponItem(Kind kind) {
        super(createProperties(kind));
        this.kind = kind;
    }

    public static Properties createProperties(Kind kind) {
        return new Item.Properties().stacksTo(1)
                .attributes(SwordItem.createAttributes(Tiers.NETHERITE, 3, kind.speedModifier));
    }

    public static boolean isAwakenedDuelWeapon(ItemStack stack) {
        return stack.getItem() instanceof RivalLongbladeItem && !isBlank(stack);
    }

    /** 仅在已确认为决斗武器时调用。 */
    public static Kind kindOf(ItemStack stack) {
        return stack.getItem() instanceof RivalDuelWeaponItem weapon ? weapon.kind : Kind.LONGBLADE;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable(getDescriptionId() + ".tooltip").withStyle(ChatFormatting.RED));
        tooltip.add(Component.translatable("item.noellesroles.rival_longblade.tooltip.clash").withStyle(ChatFormatting.AQUA));
    }
}
