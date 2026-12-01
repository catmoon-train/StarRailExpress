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

package org.agmas.noellesroles.client;

import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerPsychoComponent;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.content.item.SkinableItem;
import io.wifi.starrailexpress.event.AllowItemShowInHand;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.index.tag.TMMItemTags;
import io.wifi.starrailexpress.morph.MorphApiClient;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import org.agmas.noellesroles.content.entity.NiaoshoushouMissileEntity;
import org.agmas.noellesroles.content.item.GhostArtItem;
import org.agmas.noellesroles.content.item.HandCuffsItem;
import org.agmas.noellesroles.content.item.StalkerKnifeItem;
import org.agmas.noellesroles.init.FunnyItems;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role.touhou.THMiscRoles;
import org.agmas.noellesroles.content.item.ora.OraPunchManager;
import org.agmas.noellesroles.utils.RoleUtils;

public class InvisbleHandItem {

    public static void register() {
        // Fumo 姿势编辑器 3D 预览：最先拦截，避免玩家快捷栏当前拿着特殊隐藏物品时干扰预览
        AllowItemShowInHand.EVENT.register((player, itemStack, mainHand) -> {
            if (!io.wifi.starrailexpress.client.plush.PlushPoseClientApi.isRenderingPreview(player)) {
                return null;
            }
            if (!mainHand) {
                return ItemStack.EMPTY;
            }
            return io.wifi.starrailexpress.client.plush.PlushPoseClientApi.getPreviewPose().slot()
                    == io.wifi.starrailexpress.plush.PlushMountSlot.HAND
                            ? io.wifi.starrailexpress.client.plush.PlushPoseClientApi.getPreviewStack()
                            : ItemStack.EMPTY;
        });

        AllowItemShowInHand.EVENT.register((player, itemStack, mainHand) -> {
            // 诡物仅隐藏手持模型，背包与快捷栏图标照常显示。
            if (itemStack.getItem() instanceof GhostArtItem || itemStack.is(FunnyItems.BOWEN_BADGE)
                    || itemStack.is(ModItems.PORTABLE_IDENTITY_SCANNER)) {
                return ItemStack.EMPTY;
            }
            if (!mainHand && OraPunchManager.isRushing(player) && OraPunchManager.isHoldingOraPunch(player)) {
                return ItemStack.EMPTY;
            }
            return null;
        });
        AllowItemShowInHand.EVENT.register((player, itemStack, mainHand) -> {
            if (itemStack.is(Items.BONE)) {
                if (RoleUtils.isPlayerTheJob(player, THMiscRoles.KAENBYOU_RIN))
                    return ItemStack.EMPTY;
            }
            return null;
        });
        // 巡飞弹操控期间相机已经绑定到弹体；大油罐改为跟随镜头但相机实体仍是玩家，
        // 这时同样隐藏第一人称手持物品，避免遮挡镜头前方的油罐。
        AllowItemShowInHand.EVENT.register((player, itemStack, mainHand) -> {
            if (Minecraft.getInstance().getCameraEntity() instanceof pro.fazeclan.river.stupid_express.role.arsonist.LargeOilCanEntity
                    || Minecraft.getInstance().getCameraEntity() instanceof NiaoshoushouMissileEntity
                    || Minecraft.getInstance()
                            .getCameraEntity() instanceof org.agmas.noellesroles.content.entity.MechanicalBirdEntity
                    || pro.fazeclan.river.stupid_express.client.ArsonistClient.getActiveOilCanId() >= 0) {
                return ItemStack.EMPTY;
            }
            return null;
        });
        // 怀旧者里世界：隐藏手持物品（主手 + 副手）
        AllowItemShowInHand.EVENT.register((player, itemStack, mainHand) -> {
            if (SREClient.gameComponent != null && SREClient.gameComponent.getRole(player) != null) {
                if (SREClient.gameComponent.getRole(player).equals(ModRoles.SALTED_FISH)) {
                    if (player.isInvisible()) {
                        return ItemStack.EMPTY;
                    }
                }
            }
            if (player.hasEffect(ModEffects.NOSTALGIST_BACKWORLD)) {
                return ItemStack.EMPTY;
            }
            if (player.hasEffect(ModEffects.WRAITH_DIMENSION) && !player.hasEffect(ModEffects.WRAITH_MANIFEST)) {
                return ItemStack.EMPTY;
            }
            return null; // 不修改
        });
        // 显示手铐：
        //  - 第三人称由 HandCuffsFeatureRenderer 画在手腕上，副手保持隐藏以免双重渲染；
        //  - 第一人称不会渲染自己的模型，所以以前戴上后自己什么都看不到 ——
        //    这里把自己视角里的副手直接渲染成手铐堆。
        AllowItemShowInHand.EVENT.register((player, itemStack, mainHand) -> {
            if (mainHand)
                return null;
            if (!HandCuffsItem.hasHandCuff(player))
                return null;
            if (player == Minecraft.getInstance().player
                    && Minecraft.getInstance().options.getCameraType().isFirstPerson()) {
                return HandCuffsItem.getHandCuffItemStack(player);
            }
            return ItemStack.EMPTY; // 第三人称/其他玩家视角：交给 HandCuffsFeatureRenderer
        });
        // 隐藏指定的物品
        AllowItemShowInHand.EVENT.register((player, itemStack, mainHand) -> {
            if (!mainHand)
                return null;
            SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
            if (gameWorld.isRole(player, ModRoles.VETERAN) && itemStack.is(TMMItems.KNIFE)) {
                return ModItems.SP_KNIFE.getDefaultInstance();
            }

            return null; // 不修改
        });

        // 妖梦

        AllowItemShowInHand.EVENT.register((player, itemStack, mainHand) -> {
            if (!GameUtils.isPlayerAliveAndSurvival(player))
                return null;
            SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
            if (gameWorld.isRole(player, THMiscRoles.KONPAKU_YOUMU)) {
                if (player.isInvisible()) {
                    return ItemStack.EMPTY;
                }
            }
            if (gameWorld.isRole(player, THMiscRoles.KONPAKU_YOUMU) && !mainHand) {
                if (player.getMainHandItem().is(ModItems.YOUMU_SWORD)) {
                    return ModItems.YOUMU_SWORD.getDefaultInstance();
                }
            }

            return null; // 不修改
        });
        // HoujuuNue
        AllowItemShowInHand.EVENT.register((player, itemStack, mainHand) -> {
            if (!mainHand)
                return null;
            if (!RoleUtils.isPlayerTheJob(player, THMiscRoles.HOUJUU_NUE)) {
                return null;
            }
            if (itemStack.is(TMMItems.KNIFE)) {
                if (TMMItems.REVOLVER instanceof SkinableItem ri) {
                    return ri.getDefaultInstanceForRenderer(player);
                } else {
                    return TMMItems.REVOLVER.getDefaultInstance();
                }
            } else if (itemStack.is(TMMItemTags.GUNS)) {
                if (TMMItems.KNIFE instanceof SkinableItem ri) {
                    return ri.getDefaultInstanceForRenderer(player);
                } else {
                    return TMMItems.KNIFE.getDefaultInstance();
                }
            } else if (itemStack.is(TMMItems.LOCKPICK)) {
                return ModItems.MASTER_KEY.getDefaultInstance();
            }
            return null; // 不修改
        });
        AllowItemShowInHand.EVENT.register((player, itemStack, mainHand) -> {
            if (!mainHand) {
                if (itemStack.getItem() instanceof StalkerKnifeItem) {
                    if (!(player.getMainHandItem().getItem() instanceof StalkerKnifeItem)) {
                        return ItemStack.EMPTY;
                    }
                }
            }
            if (SREClient.gameComponent != null && SREClient.gameComponent.getRole(player) != null
                    && SREClient.gameComponent.getRole(player).equals(ModRoles.STALKER)) {
                if (player.isCrouching()) {
                    return ItemStack.EMPTY;
                }
            } else if (SREClient.gameComponent != null && SREClient.gameComponent.getRole(player) != null
                    && SREClient.gameComponent.getRole(player).equals(ModRoles.EXECUTIONER)) {
                var ps = SREPlayerPsychoComponent.KEY.get(player);
                if (ps.psychoTicks > 0 && ps.type == 1) {
                    return TMMItems.REVOLVER.getDefaultInstance();
                }
            }
            return null;
        }); 
        
        // Fumo 佩戴在头上/肩上时隐藏第三人称手持，避免双份渲染
        AllowItemShowInHand.EVENT.register((player, itemStack, mainHand) -> {
            if (!(itemStack.getItem() instanceof org.agmas.noellesroles.content.block.SREPlushItem)) {
                return null;
            }
            if (player instanceof net.minecraft.client.player.AbstractClientPlayer clientPlayer
                    && io.wifi.starrailexpress.client.plush.PlushPoseClientApi.getDisplayedPose(clientPlayer)
                            .slot().isBodyMounted()) {
                boolean localFirstPerson = player == Minecraft.getInstance().player
                        && Minecraft.getInstance().options.getCameraType().isFirstPerson();
                if (!localFirstPerson) {
                    return ItemStack.EMPTY;
                }
            }
            return null;
        });

        // 身份玩偶跟随显示皮肤拥有者（与帽子绑定相同）。放在最后，避免抢先覆盖隐身/副手替换。
        AllowItemShowInHand.EVENT.register((player, itemStack, mainHand) -> {
            return MorphApiClient.remapHeldPlush(player, itemStack, mainHand);
        });

    }
}
