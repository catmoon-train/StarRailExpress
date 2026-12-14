package org.agmas.noellesroles.mixin.roles.director;

import io.github.mortuusars.exposure.world.entity.CameraStandEntity;
import io.wifi.starrailexpress.api.hit.HitPriority;
import io.wifi.starrailexpress.api.hit.HitType;
import io.wifi.starrailexpress.api.hit.IsTargetObject;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.game.roles.neutral.director.DirectorScreenGeometry;
import org.agmas.noellesroles.game.roles.neutral.director.DirectorScreenManager;
import org.agmas.noellesroles.game.roles.neutral.director.SreDirectorCameraStand;
import org.agmas.noellesroles.utils.WeaponDestructibleTargets;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 导演相机架拦截：禁止任何玩家交互或拆取相机、拦截常规受伤掉落，并接入统一武器击毁流程。
 */
@Mixin(CameraStandEntity.class)
public abstract class CameraStandEntityMixin implements SreDirectorCameraStand, IsTargetObject {

    @Unique
    private boolean sre$directorStand = false;

    @Unique
    private boolean sre$directorRevealed = false;

    @Override
    public boolean sre$isDirectorCameraStand() {
        return this.sre$directorStand;
    }

    @Override
    public void sre$setDirectorCameraStand(boolean value) {
        this.sre$directorStand = value;
    }

    @Override
    public boolean sre$isDirectorCameraRevealed() {
        return this.sre$directorRevealed;
    }

    @Override
    public void sre$setDirectorCameraRevealed(boolean value) {
        this.sre$directorRevealed = value;
    }

    @Unique
    private boolean sre$isDirectorStandAnySide() {
        CameraStandEntity self = (CameraStandEntity) (Object) this;
        if (this.sre$directorStand || DirectorScreenGeometry.isClientDirectorStand(self.getId())) {
            return true;
        }
        return DirectorScreenManager.isDirectorStandName(self.getCustomName());
    }

    @Unique
    private boolean sre$isRevealedAnySide() {
        CameraStandEntity self = (CameraStandEntity) (Object) this;
        if (self.level().isClientSide) {
            return DirectorScreenGeometry.isClientStandRevealed(self.getId());
        }
        return this.sre$directorRevealed;
    }

    @Inject(method = "interact", at = @At("HEAD"), cancellable = true)
    private void sre$blockDirectorStandInteract(Player player, InteractionHand hand,
            CallbackInfoReturnable<InteractionResult> cir) {
        if (sre$isDirectorStandAnySide()) {
            cir.setReturnValue(InteractionResult.FAIL);
        }
    }

    @Inject(method = "hurt", at = @At("HEAD"), cancellable = true)
    private void sre$blockDirectorStandHurt(DamageSource source, float amount,
            CallbackInfoReturnable<Boolean> cir) {
        if (!sre$isDirectorStandAnySide()) {
            return;
        }
        CameraStandEntity self = (CameraStandEntity) (Object) this;
        if (!self.level().isClientSide && source.getEntity() instanceof ServerPlayer sp
                && sre$isRevealedAnySide()) {
            if (source.is(net.minecraft.tags.DamageTypeTags.IS_PROJECTILE)
                    || (sp.distanceTo(self) <= 4.0D
                            && WeaponDestructibleTargets.isMeleeWeapon(sp.getMainHandItem())
                            && !sp.getCooldowns().isOnCooldown(sp.getMainHandItem().getItem()))) {
                cir.setReturnValue(WeaponDestructibleTargets.tryDestroyWithWeapon(sp, self));
                return;
            }
        }
        cir.setReturnValue(false);
    }

    @Inject(method = "isPickable", at = @At("HEAD"), cancellable = true)
    private void sre$hideUnrevealedPickable(CallbackInfoReturnable<Boolean> cir) {
        if (sre$isDirectorStandAnySide() && !sre$isRevealedAnySide()) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "addAdditionalSaveData", at = @At("TAIL"))
    private void sre$saveDirectorStand(CompoundTag tag, CallbackInfo ci) {
        if (this.sre$directorStand) {
            tag.putBoolean("SreDirectorCameraStand", true);
            tag.putBoolean("SreDirectorCameraRevealed", this.sre$directorRevealed);
        }
    }

    @Inject(method = "readAdditionalSaveData", at = @At("TAIL"))
    private void sre$loadDirectorStand(CompoundTag tag, CallbackInfo ci) {
        this.sre$directorStand = tag.getBoolean("SreDirectorCameraStand");
        this.sre$directorRevealed = tag.getBoolean("SreDirectorCameraRevealed");
        CameraStandEntity self = (CameraStandEntity) (Object) this;
        if (this.sre$directorStand && DirectorScreenManager.isDirectorStandName(self.getCustomName())) {
            // 旧存档里的字面量标签改为可翻译实体名，且继续隐藏名牌。
            self.setCustomName(Component.translatable(DirectorScreenManager.STAND_NAME_KEY));
            self.setCustomNameVisible(false);
        }
    }

    @Override
    public boolean isValidTarget(Player attacker, HitType type) {
        CameraStandEntity self = (CameraStandEntity) (Object) this;
        if (self.isRemoved() || !sre$isDirectorStandAnySide()) {
            return false;
        }
        return sre$isRevealedAnySide();
    }

    @Override
    public HitPriority getTargetPriority(HitType type) {
        return HitPriority.FALLBACK;
    }

    @Override
    public boolean onWeaponHit(Player attacker, HitType type) {
        if (!sre$isDirectorStandAnySide() || !sre$isRevealedAnySide()) {
            return false;
        }
        if (attacker instanceof ServerPlayer sp) {
            return WeaponDestructibleTargets.tryDestroyWithWeapon(sp, (CameraStandEntity) (Object) this);
        }
        return false;
    }
}
