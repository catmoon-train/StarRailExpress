package io.wifi.starrailexpress.mixin.client.settlement;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import io.wifi.starrailexpress.settlement.client.SettlementClient;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * 结算期间不让 {@link LevelRenderer} 因为「相机周围没有已编译区块」而跳过整个世界。
 *
 * <p>演出镜头会被放到远处的舞台（服务端刚强载、客户端刚拿到），交还首帧又可能落在
 * 玩家真实位置尚未编译完的区块上。这个判定一旦为假，画面就只剩天空 + 虚空，
 * 看起来就是「世界变成虚空，过一会儿才恢复」。
 */
@Mixin(value = LevelRenderer.class, priority = 2500)
public abstract class SettlementWorldRenderMixin {

    @ModifyExpressionValue(method = "renderLevel",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/LevelRenderer;isSectionCompiled(Lnet/minecraft/core/BlockPos;)Z"))
    private boolean settlement$keepWorld(boolean original) {
        return original || SettlementClient.isPerforming();
    }
}
