package org.agmas.noellesroles.mixin.client.biohazard;

import io.wifi.starrailexpress.content.block.LockableButtonBlock;
import io.wifi.starrailexpress.content.block.SmallDoorBlock;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.agmas.noellesroles.game.modes.biohazard.client.BioGunClientAnimState;
import org.agmas.noellesroles.game.modes.biohazard.client.BiohazardClientState;
import org.agmas.noellesroles.game.modes.biohazard.content.BioGunItem;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Minecraft.class)
public class BioGunInputMixin {
    @Shadow @Nullable public LocalPlayer player;
    @Shadow @Nullable public Screen screen;
    @Shadow @Nullable public HitResult hitResult;

    @Inject(method = "startAttack", at = @At("HEAD"), cancellable = true)
    private void bio$onLeftClickFire(CallbackInfoReturnable<Boolean> cir) {
        LocalPlayer p = this.player;
        if (p == null || p.isSpectator() || this.screen != null) {
            return;
        }
        if (p.getMainHandItem().getItem() instanceof BioGunItem gunItem) {
            BiohazardClientState.handleLeftClickFire(p, p.getMainHandItem(), gunItem, true);
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "continueAttack", at = @At("HEAD"), cancellable = true)
    private void bio$onLeftHoldFire(boolean leftClick, CallbackInfo ci) {
        LocalPlayer p = this.player;
        if (p == null || p.isSpectator() || this.screen != null) {
            return;
        }
        if (p.getMainHandItem().getItem() instanceof BioGunItem gunItem) {
            if (leftClick && gunItem.spec().fullAuto) {
                BiohazardClientState.handleLeftClickFire(p, p.getMainHandItem(), gunItem, false);
            }
            ci.cancel();
        }
    }

    @Inject(method = "startUseItem", at = @At("HEAD"), cancellable = true)
    private void bio$onRightClickAds(CallbackInfo ci) {
        LocalPlayer p = this.player;
        if (p == null || p.isSpectator() || this.screen != null) {
            return;
        }
        if (!(p.getMainHandItem().getItem() instanceof BioGunItem gunItem)) {
            return;
        }
        if (BioGunClientAnimState.adsPressConsumed()) {
            ci.cancel();
            return;
        }
        if (!BioGunClientAnimState.isLocalAdsHeld() && this.hitResult instanceof BlockHitResult bhr) {
            Block b = p.level().getBlockState(bhr.getBlockPos()).getBlock();
            if (b instanceof SmallDoorBlock || b instanceof LockableButtonBlock || b instanceof ButtonBlock) {
                return;
            }
        }
        BioGunClientAnimState.pressAds(gunItem.spec(), p.getInventory().selected);
        ci.cancel();
    }
}
