package org.agmas.noellesroles.mixin.client.biohazard;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.agmas.noellesroles.game.modes.biohazard.client.BioGunClientAnimState;
import org.agmas.noellesroles.game.modes.biohazard.content.BioGunItem;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(ItemRenderer.class)
public abstract class BioGunRenderOwnerMixin {
    @WrapMethod(method = "renderStatic(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;ZLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/world/level/Level;III)V")
    private void bio$trackRenderOwner(
            LivingEntity entity,
            ItemStack stack,
            ItemDisplayContext context,
            boolean left,
            PoseStack poses,
            MultiBufferSource buffers,
            Level level,
            int light,
            int overlay,
            int seed,
            Operation<Void> original) {
        if (entity == null || !(stack.getItem() instanceof BioGunItem)) {
            original.call(entity, stack, context, left, poses, buffers, level, light, overlay, seed);
            return;
        }
        LivingEntity prev = BioGunClientAnimState.CURRENT_RENDER_OWNER.get();
        BioGunClientAnimState.CURRENT_RENDER_OWNER.set(entity);
        try {
            original.call(entity, stack, context, left, poses, buffers, level, light, overlay, seed);
        } finally {
            if (prev != null) {
                BioGunClientAnimState.CURRENT_RENDER_OWNER.set(prev);
            } else {
                BioGunClientAnimState.CURRENT_RENDER_OWNER.remove();
            }
        }
    }
}
