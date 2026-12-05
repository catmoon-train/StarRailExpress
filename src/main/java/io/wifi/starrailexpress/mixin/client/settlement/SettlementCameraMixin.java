package io.wifi.starrailexpress.mixin.client.settlement;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import io.wifi.starrailexpress.settlement.client.SettlementCameraAccess;
import io.wifi.starrailexpress.settlement.client.SettlementClient;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 结算镜头：只在需要时覆盖原版结果，<b>不取消原版 setup</b>。
 *
 * <p>旧实现直接在 HEAD 里填几个字段就取消整个 setup；收尾/结束时又只 return 不再写位置，
 * 于是 {@link Camera} 既没有 level 也可能停在旧的舞台机位上——画面只剩天空 + 虚空，
 * 要等服务端传送或别处重建相机才恢复。现在原版照常算完：
 * <ul>
 *   <li>演出中（LOADING/READY/PLAYING）：用舞台机位覆盖；</li>
 *   <li>收尾/离场（FINISHING/DONE）：保留原版结果，镜头自然回到玩家/旁观实体身上。</li>
 * </ul>
 * 优先级仍高于导演、安全摄像头和职业相机。
 */
@Mixin(value = Camera.class, priority = 2500)
public abstract class SettlementCameraMixin implements SettlementCameraAccess {

    @Shadow private boolean initialized;
    @Shadow private BlockGetter level;
    @Shadow private Entity entity;
    @Shadow private boolean detached;
    @Shadow private float partialTickTime;

    /** 本帧是否已经在 {@link #settlement$afterRotation} 里应用过结算机位。 */
    @Unique private boolean settlement$applied;

    @ModifyExpressionValue(method = "setup",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getViewYRot(F)F"))
    private float settlement$reset(float yaw) {
        settlement$applied = false;
        return yaw;
    }

    /** 原版每次写朝向之后才轮到结算机位，位置与朝向都以舞台为准。 */
    @Inject(method = "setRotation", at = @At("RETURN"))
    private void settlement$afterRotation(float yaw, float pitch, CallbackInfo ci) {
        if (!SettlementClient.isActive() || settlement$applied) return;
        settlement$applied = true;
        SettlementClient.applyCamera((Camera) (Object) this, this.partialTickTime);
    }

    @Override
    public void surrenderTo(BlockGetter world, Entity view) {
        // 交给原版后不能再回到 detached 状态，否则相机位置不会跟随实体。
        this.level = world;
        this.entity = view;
        this.detached = false;
        this.initialized = true;
        this.partialTickTime = 1.0F;
    }

    @Override
    public void markSettled() {
        this.initialized = true;
        this.detached = false;
    }
}
