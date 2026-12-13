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

package org.agmas.noellesroles.content.item;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.compat.CrosshairaddonsCompat;
import io.wifi.starrailexpress.content.item.KnifeItem;
import io.wifi.starrailexpress.network.original.KnifeStabPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.packet.TryThrowItemPacket;

public class ThrowingKnife extends KnifeItem {
    public ThrowingKnife(Properties properties) {
        super(properties);
    }

    @Override
    public void releaseUsing(ItemStack stack, Level world, LivingEntity user, int remainingUseTicks) {
        if (!user.isSpectator()) {
            if (remainingUseTicks < this.getUseDuration(stack, user) - 8 && user instanceof Player) {
                Player attacker = (Player) user;
                if (world.isClientSide) {
                    SREGameWorldComponent game = (SREGameWorldComponent) SREGameWorldComponent.KEY.get(world);
                    SRERole role = game.getRole(attacker);
                    if (role != null && !role.onUseKnife(attacker)) {
                        return;
                    }

                    HitResult collision = getKnifeTarget(attacker);
                    if (collision instanceof EntityHitResult) {
                        EntityHitResult entityHitResult = (EntityHitResult) collision;
                        Entity target = entityHitResult.getEntity();
                        if (SRE.REPLAY_MANAGER != null) {
                            SRE.REPLAY_MANAGER.recordItemUse(user.getUUID(), BuiltInRegistries.ITEM.getKey(this));
                        }

                        ClientPlayNetworking.send(new KnifeStabPayload(target.getId()));
                        // 右键命中只取准星标记，不触发左键近战的重击音效与红色血雾。
                        CrosshairaddonsCompat.onHit(target);
                    } else {
                        // 发射飞刀
                        if (attacker.getMainHandItem().is(ModItems.THROWING_KNIFE)) {
                            ClientPlayNetworking.send(new TryThrowItemPacket());
                        }
                    }
                    return;
                }
            }

        }
    }

    @Override
    public String getItemSkinType() {
        return "thrown_knife";
    }
}
