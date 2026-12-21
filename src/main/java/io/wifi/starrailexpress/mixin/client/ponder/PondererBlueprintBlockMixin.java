package io.wifi.starrailexpress.mixin.client.ponder;

import com.nododiiiii.ponderer.features.blueprint.BlueprintHandler;
import io.wifi.starrailexpress.SREConfig;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 静默禁用 Ponderer 蓝图工具（默认载体是原版纸）在世界内的全部操作：
 * 右键选角 / 划定范围、Ctrl+滚轮缩放范围、右键确认保存结构、潜行右键取消。
 *
 * <p>{@code BlueprintHandler#isActive()} 是这些操作的唯一总开关：
 * {@code tick()} 在它返回 false 时不会绘制选区框与提示，
 * {@code onMouseInput()} / {@code mouseScrolled()} 也直接返回 false。
 * 因此这里只拦截该方法即可，不向玩家发送任何提示消息。</p>
 */
@Mixin(value = BlueprintHandler.class, remap = false)
public class PondererBlueprintBlockMixin {
    @Inject(method = "isActive", at = @At("HEAD"), cancellable = true, remap = false)
    private void sre$blockBlueprintSelection(CallbackInfoReturnable<Boolean> cir) {
        if (SREConfig.instance().blockPondererBlueprint) {
            cir.setReturnValue(false);
        }
    }
}
