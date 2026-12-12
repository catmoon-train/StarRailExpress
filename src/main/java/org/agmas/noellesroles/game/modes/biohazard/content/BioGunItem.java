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
import org.agmas.noellesroles.game.modes.biohazard.combat.BiohazardGunSpec;
import org.jetbrains.annotations.NotNull;

import java.util.List;

public class BioGunItem extends Item implements HeldLikeRevolver, AdventureUsable {
    private static final String TAG_AMMO = "bio_ammo";
    private static final String TAG_LAST_SHOT_TICK = "bio_last_shot";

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

    public static void initStack(ItemStack stack, BiohazardGunSpec spec) {
        if (!spec.hasInfiniteClip()) {
            setAmmo(stack, spec, spec.magSize);
        }
    }

    @Override
    public @NotNull InteractionResultHolder<ItemStack> use(@NotNull Level world, @NotNull Player user, @NotNull InteractionHand hand) {
        ItemStack stack = user.getItemInHand(hand);
        if (hand != InteractionHand.MAIN_HAND || user.isSpectator()) {
            return InteractionResultHolder.pass(stack);
        }
        if (user.getCooldowns().isOnCooldown(this)) {
            return InteractionResultHolder.fail(stack);
        }
        if (world.isClientSide) {
            if (!spec.hasInfiniteClip() && getAmmo(stack, spec) <= 0) {
                BioGunClientBridge.requestReload(user, spec);
                return InteractionResultHolder.fail(stack);
            }
            long now = world.getGameTime();
            CompoundTag tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
            long last = tag.getLong(TAG_LAST_SHOT_TICK);
            if (now - last >= Math.max(1, spec.fireIntervalTicks - 1)) {
                BioGunClientBridge.requestFire(user, spec);
            }
        }
        if (spec.fullAuto) {
            user.startUsingItem(hand);
            return InteractionResultHolder.consume(stack);
        }
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public void onUseTick(@NotNull Level world, @NotNull LivingEntity entity, @NotNull ItemStack stack, int remainingUseTicks) {
        if (!spec.fullAuto || !(entity instanceof Player user) || user.isSpectator()) {
            return;
        }
        if (!world.isClientSide) {
            return;
        }
        if (user.getCooldowns().isOnCooldown(this)) {
            return;
        }
        if (getAmmo(stack, spec) <= 0) {
            BioGunClientBridge.requestReload(user, spec);
            user.stopUsingItem();
            return;
        }
        int used = getUseDuration(stack, entity) - remainingUseTicks;
        int interval = Math.max(2, spec.fireIntervalTicks);
        if (used > 0 && used % interval == 0) {
            BioGunClientBridge.requestFire(user, spec);
        }
    }

    @Override
    public int getUseDuration(@NotNull ItemStack stack, @NotNull LivingEntity user) {
        return spec.fullAuto ? 72000 : 0;
    }

    @Override
    public @NotNull UseAnim getUseAnimation(@NotNull ItemStack stack) {
        return UseAnim.NONE;
    }

    @Override
    public boolean isBarVisible(@NotNull ItemStack stack) {
        return !spec.hasInfiniteClip();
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
        if (spec.hasInfiniteClip()) {
            tooltip.add(Component.translatable("item.noellesroles.bio_gun.ammo_infinite").withStyle(ChatFormatting.AQUA));
        } else {
            tooltip.add(Component.translatable("item.noellesroles.bio_gun.ammo",
                    getAmmo(stack, spec), spec.magSize).withStyle(ChatFormatting.AQUA));
        }
        tooltip.add(Component.translatable("item.noellesroles." + spec.itemId + ".desc").withStyle(ChatFormatting.GRAY));
        super.appendHoverText(stack, context, tooltip, flag);
    }
}
