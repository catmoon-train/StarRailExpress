package org.agmas.noellesroles.game.modes.biohazard.content;

import io.wifi.starrailexpress.content.item.api.SREItemProperties.HeldLikeRevolver;
import io.wifi.starrailexpress.util.AdventureUsable;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.level.Level;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.game.modes.biohazard.BiohazardRules;
import org.agmas.noellesroles.game.modes.biohazard.combat.BiohazardGunSpec;
import org.jetbrains.annotations.NotNull;

import java.util.List;

public class BioGunItem extends Item implements HeldLikeRevolver, AdventureUsable {
    private static final String TAG_AMMO = "bio_ammo";

    private final BiohazardGunSpec spec;

    public BioGunItem(BiohazardGunSpec spec, Properties properties) {
        super(applyGunProperties(spec, properties));
        this.spec = spec;
    }

    private static Properties applyGunProperties(BiohazardGunSpec spec, Properties properties) {
        Properties base = properties.stacksTo(1);
        if (Math.abs(spec.moveSpeedBonus) <= 1e-4F) {
            return base;
        }
        ItemAttributeModifiers mods = ItemAttributeModifiers.builder()
                .add(Attributes.MOVEMENT_SPEED,
                        new AttributeModifier(Noellesroles.id("bio_gun_speed_" + spec.itemId),
                                spec.moveSpeedBonus, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL),
                        EquipmentSlotGroup.MAINHAND)
                .build();
        return base.attributes(mods);
    }

    public BiohazardGunSpec spec() {
        return spec;
    }

    public static int getAmmo(ItemStack stack, BiohazardGunSpec spec) {
        if (spec.hasInfiniteClip()) {
            return 0;
        }
        CompoundTag tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        if (!tag.contains(TAG_AMMO)) {
            return spec.magSize;
        }
        return Math.max(0, Math.min(spec.magSize, tag.getInt(TAG_AMMO)));
    }

    public static void setAmmo(ItemStack stack, BiohazardGunSpec spec, int ammo) {
        if (spec.hasInfiniteClip()) {
            return;
        }
        int clamped = Math.max(0, Math.min(spec.magSize, ammo));
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putInt(TAG_AMMO, clamped));
    }

    /** 同款按注册物品判定，不受弹量、名称或其他组件的影响。 */
    public boolean alreadyOwned(Player player) {
        return player.getInventory().countItem(this) > 0 || player.containerMenu.getCarried().is(this);
    }

    public static void initStack(ItemStack stack, BiohazardGunSpec spec) {
        if (!spec.hasInfiniteClip()) {
            setAmmo(stack, spec, spec.magSize);
        }
    }

    @Override
    public @NotNull InteractionResultHolder<ItemStack> use(@NotNull Level world, @NotNull Player user, @NotNull InteractionHand hand) {
        return InteractionResultHolder.pass(user.getItemInHand(hand));
    }

    @Override
    public int getUseDuration(@NotNull ItemStack stack, @NotNull LivingEntity user) {
        return 0;
    }

    @Override
    public @NotNull UseAnim getUseAnimation(@NotNull ItemStack stack) {
        return UseAnim.NONE;
    }

    public static boolean isBreachStack(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data != null && data.copyTag().getInt("breach_mag") > 0;
    }

    @Override
    public boolean isBarVisible(@NotNull ItemStack stack) {
        return !spec.hasInfiniteClip() && !isBreachStack(stack);
    }

    @Override
    public int getBarWidth(@NotNull ItemStack stack) {
        if (spec.hasInfiniteClip()) {
            return 13;
        }
        return Math.round(13.0F * getAmmo(stack, spec) / Math.max(1, spec.magSize));
    }

    @Override
    public int getBarColor(@NotNull ItemStack stack) {
        int ammo = getAmmo(stack, spec);
        if (ammo <= 0) return 0xFF4444;
        if (ammo <= Math.max(2, spec.magSize / 4)) return 0xFFAA33;
        return 0x4ECDC4;
    }

    @Override
    public void appendHoverText(@NotNull ItemStack stack, @NotNull TooltipContext context,
            @NotNull List<Component> tooltip, @NotNull TooltipFlag flag) {
        if (isBreachStack(stack)) {
            super.appendHoverText(stack, context, tooltip, flag);
            return;
        }
        if (spec.hasInfiniteClip()) {
            tooltip.add(Component.translatable("item.noellesroles.bio_gun.ammo_infinite").withStyle(ChatFormatting.AQUA));
        } else {
            tooltip.add(Component.translatable("item.noellesroles.bio_gun.ammo",
                    getAmmo(stack, spec), spec.magSize).withStyle(ChatFormatting.AQUA));
        }
        String bodyStr = spec.pellets > 1 ? (spec.bodyDamage + "x" + spec.pellets) : String.valueOf(spec.bodyDamage);
        String headStr = spec.pellets > 1 ? (spec.headDamage + "x" + spec.pellets) : String.valueOf(spec.headDamage);
        tooltip.add(Component.translatable("item.noellesroles.bio_gun.stat_dmg",
                bodyStr, headStr, spec.maxPenetration).withStyle(ChatFormatting.GOLD));
        int rpm = Math.round(1200.0F / Math.max(1, spec.fireIntervalTicks));
        String reloadStr = spec.hasInfiniteClip() ? "0.0" : String.format(java.util.Locale.ROOT, "%.2f",
                BiohazardRules.reloadDuration(spec.reloadTicks) / 20.0F);
        Component modeTxt = Component.translatable(spec.fullAuto
                ? "item.noellesroles.bio_gun.mode_auto" : "item.noellesroles.bio_gun.mode_semi");
        tooltip.add(Component.translatable("item.noellesroles.bio_gun.stat_handling",
                modeTxt, rpm, reloadStr).withStyle(ChatFormatting.DARK_AQUA));
        if (Math.abs(spec.moveSpeedBonus) > 1e-4F) {
            int pct = Math.round(spec.moveSpeedBonus * 100.0F);
            String signed = (pct > 0 ? "+" : "") + pct + "%";
            tooltip.add(Component.translatable("item.noellesroles.bio_gun.stat_speed", signed)
                    .withStyle(pct > 0 ? ChatFormatting.GREEN : ChatFormatting.RED));
        }
        tooltip.add(Component.translatable("item.noellesroles." + spec.itemId + ".desc").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("item.noellesroles.bio_gun.controls_hint").withStyle(ChatFormatting.DARK_GRAY));
        super.appendHoverText(stack, context, tooltip, flag);
    }
}
