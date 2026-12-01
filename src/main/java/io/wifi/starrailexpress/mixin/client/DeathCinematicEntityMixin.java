package io.wifi.starrailexpress.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import io.wifi.starrailexpress.client.DeathCinematicClient;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * 死亡演出聚焦尸体阶段隐藏其他玩家（以及非自身尸体），仅保留自身尸体与场景。
 */
@Mixin(EntityRenderDispatcher.class)
public abstract class DeathCinematicEntityMixin {

    @ModifyReturnValue(method = "shouldRender", at = @At("RETURN"))
    private boolean sre$hidePlayersDuringDeathCinematic(boolean original, Entity entity) {
        if (!original) {
            return false;
        }
        if (DeathCinematicClient.shouldHideEntity(entity)) {
            return false;
        }
        return true;
    }
}
