/*
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package org.agmas.noellesroles.mixin.client.general;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.DisplayRenderer;
import net.minecraft.world.entity.Display;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 展示实体（{@link Display}）的「隐形」支持。
 *
 * <p>原版 {@code EntityRenderDispatcher} 只在绘制阴影与碰撞箱时参考 {@link net.minecraft.world.entity.Entity#isInvisible()}，
 * {@code DisplayRenderer} 自身并不检查该标记：对展示实体调用 {@code setInvisible(true)} 只是让影子与碰撞箱消失，
 * 方块/物品/文字模型照常绘制。因此这里在渲染入口补一次判定，让 {@code setInvisible(true)} 对展示实体真正生效。</p>
 *
 * <p>只读取展示实体自己的隐形标记，不影响其它实体类型；布谷鸟的隐形鸟蛋正是走这条路径。</p>
 */
@Mixin(DisplayRenderer.class)
public class DisplayInvisibleRenderMixin {

    @Inject(
            method = "render(Lnet/minecraft/world/entity/Display;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void noellesroles$hideInvisibleDisplay(Display entity, float entityYaw, float partialTick,
                                                    PoseStack poseStack, MultiBufferSource bufferSource, int packedLight,
                                                    CallbackInfo ci) {
        if (entity != null && entity.isInvisible()) {
            ci.cancel();
        }
    }
}
