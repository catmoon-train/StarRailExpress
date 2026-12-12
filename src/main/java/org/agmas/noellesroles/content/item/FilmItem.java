package org.agmas.noellesroles.content.item;

import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import org.agmas.noellesroles.game.roles.neutral.director.DirectorWeaponType;
import org.agmas.noellesroles.init.ModItems;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * 导演道具：胶片。记录在银幕中拍到的特定死亡原因。
 */
public class FilmItem extends Item {

    private static final String REASON_TAG = "sre_director_film_reason";

    public FilmItem(Properties properties) {
        super(properties);
    }

    public static ItemStack createFor(DirectorWeaponType type) {
        ItemStack stack = ModItems.FILM.getDefaultInstance();
        if (type != null) {
            CustomData custom = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY);
            CompoundTag tag = custom.copyTag();
            tag.putString(REASON_TAG, type.id());
            stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        }
        return stack;
    }

    @Nullable
    public static DirectorWeaponType getWeaponType(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.is(ModItems.FILM)) {
            return null;
        }
        CustomData custom = stack.get(DataComponents.CUSTOM_DATA);
        if (custom == null) {
            return null;
        }
        String id = custom.copyTag().getString(REASON_TAG);
        return DirectorWeaponType.fromId(id);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        DirectorWeaponType weapon = getWeaponType(stack);
        if (weapon != null) {
            tooltip.add(Component.translatable("item.noellesroles.film.tooltip.reason", weapon.displayName())
                    .withStyle(ChatFormatting.GOLD));
        } else {
            tooltip.add(Component.translatable("item.noellesroles.film.tooltip.empty")
                    .withStyle(ChatFormatting.DARK_GRAY));
        }
        tooltip.add(Component.translatable("item.noellesroles.film.tooltip").withStyle(ChatFormatting.GRAY));
        super.appendHoverText(stack, context, tooltip, flag);
    }
}
