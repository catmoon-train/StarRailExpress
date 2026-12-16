package org.agmas.noellesroles.mixin.client.biohazard;

import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import org.agmas.noellesroles.game.modes.biohazard.combat.ClawTiming;
import org.agmas.noellesroles.game.modes.biohazard.content.BiohazardItems;
import org.agmas.noellesroles.game.modes.biohazard.role.BiohazardRoles;
import org.agmas.noellesroles.game.modes.biohazard.network.BiohazardPayloads;
import org.agmas.noellesroles.init.ModItems;
import org.spongepowered.asm.mixin.Unique;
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

    @Unique
    private static boolean bio$holdingClaw(LocalPlayer p) {
        if (!BiohazardClientState.isActive()) return false;
        var held = p.getMainHandItem();
        if (!held.is(BiohazardItems.BIO_KNIFE) && !held.is(ModItems.DESPERADO_KNIFE)) return false;
        var game = SREGameWorldComponent.KEY.get(p.level());
        return game.isRole(p, BiohazardRoles.BIO_INFECTED) || game.isRole(p, BiohazardRoles.BIO_TERMINATOR);
    }

    @Unique private int bio$clawPlayerId;
    @Unique private int bio$lastClawRequest = -1;
    @Unique private int bio$nextHeldClaw;

    @Unique
    private void bio$requestClaw(LocalPlayer p) {
        if (BiohazardClientState.strain() == null || BiohazardClientState.isTransforming() || p.isUsingItem()) return;

        int now = p.tickCount;
        if (bio$clawPlayerId != p.getId() || now < bio$lastClawRequest) {
            bio$clawPlayerId = p.getId();
            bio$lastClawRequest = -1;
            bio$nextHeldClaw = 0;
        }
        // 单击和长按共用一次请求；动作独立于同一目标的伤害间隔。
        if (now == bio$lastClawRequest) return;
        bio$lastClawRequest = now;
        if (now >= bio$nextHeldClaw) {
            bio$nextHeldClaw = now + ClawTiming.SWING_TICKS;
            // 空挥也立即给本地动作反馈，伤害和群体判定仍以服务端为准。
            p.swing(net.minecraft.world.InteractionHand.MAIN_HAND, false);
        }
        ClientPlayNetworking.send(new BiohazardPayloads.ClawSwing());
    }

    @Inject(method = "startAttack", at = @At("HEAD"), cancellable = true)
    private void bio$onLeftClickFire(CallbackInfoReturnable<Boolean> cir) {
        LocalPlayer p = this.player;
        if (p == null || p.isSpectator() || this.screen != null) {
            return;
        }
        if (org.agmas.noellesroles.game.modes.breach.client.BreachClient.blade(p, 0)) {
            cir.setReturnValue(false);
            return;
        }
        if (bio$holdingClaw(p)) {
            bio$requestClaw(p);
            cir.setReturnValue(false);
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
        if (org.agmas.noellesroles.game.modes.breach.client.BreachClient.blade(p, -1)) {
            ci.cancel();
            return;
        }
        if (bio$holdingClaw(p)) {
            if (leftClick) bio$requestClaw(p);
            ci.cancel();
            return;
        }
        if (p.getMainHandItem().getItem() instanceof BioGunItem gunItem) {
            // 爆破的持续输入只走 END_CLIENT_TICK，由爆破独立判断是否允许连发。
            if (leftClick && gunItem.spec().fullAuto && !org.agmas.noellesroles.game.modes.breach.client.BreachClient.active()) {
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
        if (org.agmas.noellesroles.game.modes.breach.client.BreachClient.blade(p, 1)) {
            ci.cancel();
            return;
        }
        if (bio$holdingClaw(p) && !(this.hitResult instanceof BlockHitResult)) {
            ci.cancel();
            return;
        }
        if (!(p.getMainHandItem().getItem() instanceof BioGunItem gunItem)) {
            return;
        }
        // 爆破不走普通门与按钮的使用分支，避免准心指向可交互方块时吞掉开镜。
        if (org.agmas.noellesroles.game.modes.breach.client.BreachClient.active()) {
            BioGunClientAnimState.breachAimClick();
            ci.cancel();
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
