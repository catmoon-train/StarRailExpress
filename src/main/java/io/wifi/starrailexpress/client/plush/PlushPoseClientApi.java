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

package io.wifi.starrailexpress.client.plush;

import io.wifi.starrailexpress.morph.MorphApiClient;
import io.wifi.starrailexpress.plush.PlushPoseConfig;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * 客户端 Fumo 姿势解析入口：
 * <ul>
 *   <li>所有姿势与佩戴位置都绑定到「当前显示皮肤的拥有者 UUID」（见 {@link MorphApiClient#resolveDisplayedOwnerUuid}），
 *       因此他人变形成带有 Fumo 的玩家时，Fumo 的外观、佩戴位置与姿势配置全部保持一致；</li>
 *   <li>在编辑界面内绘制 3D 预览时，支持临时的预览覆盖态，做到所见即所得。</li>
 * </ul>
 */
@Environment(EnvType.CLIENT)
public final class PlushPoseClientApi {
    private static @Nullable UUID previewPlayerUuid;
    private static ItemStack previewStack = ItemStack.EMPTY;
    private static PlushPoseConfig previewPose = PlushPoseConfig.DEFAULT;

    private PlushPoseClientApi() {
    }

    public static void beginPreview(@Nullable UUID playerUuid, ItemStack stack, PlushPoseConfig pose) {
        previewPlayerUuid = playerUuid;
        previewStack = stack == null ? ItemStack.EMPTY : stack;
        previewPose = (pose == null ? PlushPoseConfig.DEFAULT : pose).sanitize();
    }

    public static void endPreview() {
        previewPlayerUuid = null;
        previewStack = ItemStack.EMPTY;
        previewPose = PlushPoseConfig.DEFAULT;
    }

    public static boolean isRenderingPreview(@Nullable Entity entity) {
        return previewPlayerUuid != null && entity != null && previewPlayerUuid.equals(entity.getUUID());
    }

    public static ItemStack getPreviewStack() {
        return previewStack;
    }

    public static PlushPoseConfig getPreviewPose() {
        return previewPose;
    }

    public static boolean shouldConsiderWearableLayer() {
        return previewPlayerUuid != null || ClientPlushPoseCache.hasAnyBodyMounted();
    }

    /**
     * 获取该玩家当前应当展示的 Fumo 姿势配置（跟随显示皮肤拥有者）。
     */
    public static PlushPoseConfig getDisplayedPose(@Nullable AbstractClientPlayer player) {
        if (player == null) {
            return PlushPoseConfig.DEFAULT;
        }
        if (isRenderingPreview(player)) {
            return previewPose;
        }
        UUID owner = MorphApiClient.resolveDisplayedOwnerUuid(player);
        return ClientPlushPoseCache.getPose(owner);
    }

    /**
     * 获取该玩家当前应当展示在头上/肩上的 Fumo 物品（跟随显示皮肤拥有者）。
     */
    public static ItemStack getDisplayedWearableStack(@Nullable AbstractClientPlayer player) {
        if (player == null) {
            return ItemStack.EMPTY;
        }
        if (isRenderingPreview(player)) {
            return previewStack;
        }
        return MorphApiClient.getDisplayedPlushStack(player);
    }
}
