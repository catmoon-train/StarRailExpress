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

package io.wifi.starrailexpress.content.item;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.content.block.SmallDoorBlock;
import io.wifi.starrailexpress.content.block_entity.SmallDoorBlockEntity;
import io.wifi.starrailexpress.content.item.api.SREItemProperties.DoorCustomOpenItem;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.index.TMMSounds;
import io.wifi.starrailexpress.util.AdventureUsable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.agmas.noellesroles.role.touhou.THRedHouseRoles;

public class CrowbarItem extends SkinableItem implements AdventureUsable, DoorCustomOpenItem {
    public CrowbarItem(Properties settings) {
        super(settings);
    }

    @Override
    public String getItemSkinType() {
        return io.wifi.starrailexpress.util.ItemSkinManager.SkinTypes.CROWBAR;
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        InteractionResult override = io.wifi.starrailexpress.event.GameplayExtensionEvents.CROWBAR_USE.invoker().use(context);
        if (override != null) return override;
        Level world = context.getLevel();
        Player player = context.getPlayer();
        if (player == null) return InteractionResult.PASS;

        BlockPos pos = context.getClickedPos();
        BlockState clicked = world.getBlockState(pos);
        BlockPos lowerPos = clicked.getBlock() instanceof SmallDoorBlock block ? block.getLowerHalfPos(clicked, pos) : pos;
        if (!(world.getBlockEntity(lowerPos) instanceof SmallDoorBlockEntity door) || door.isBlasted()) {
            return InteractionResult.PASS;
        }
        // 客户端可能还没收到加固状态，只反馈挥手，拆锁和破门由服务端裁决。
        if (world.isClientSide) return InteractionResult.SUCCESS;

        world.playSound(null, pos, TMMSounds.ITEM_CROWBAR_PRY, SoundSource.BLOCKS, 2.5f, 1f);
        if (!player.isCreative()) {
            if (SRE.REPLAY_MANAGER != null) {
                SRE.REPLAY_MANAGER.recordItemUse(player.getUUID(), BuiltInRegistries.ITEM.getKey(this));
            }
            var game = SREGameWorldComponent.KEY.get(world);
            int cooldown = GameConstants.ITEM_COOLDOWNS.getOrDefault(TMMItems.CROWBAR, 45 * 20);
            if (game.isRole(player, TMMRoles.LOOSE_END)) cooldown /= 4;
            else if (game.isRole(player, THRedHouseRoles.FURANDORU)) cooldown /= 6;
            player.getCooldowns().addCooldown(this, cooldown);
        }
        BlockState state = door.getBlockState();
        if (state.getBlock() instanceof SmallDoorBlock sb && !sb.isOpen(state)) {
            sb.open(state, world, door, lowerPos);
        }
        door.blast();
        if (SRE.REPLAY_MANAGER != null) {
            SRE.REPLAY_MANAGER.recordDoorPry(player.getUUID(), pos);
        }
        return InteractionResult.CONSUME;
    }
}
