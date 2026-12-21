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

package org.agmas.noellesroles.role_data.vigilante;

import io.wifi.starrailexpress.api.data.RoleDataContext;
import io.wifi.starrailexpress.api.impl.SimpleRoleData;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;

/**
 * 民警的单局状态。
 *
 * <p>
 * 只需记录「本局是否已经因目睹凶杀案领过警车」（每局一次，参考巡警的一次性触发标记）。
 * 逮捕与警车押送的运行状态由 {@code CivilPoliceRole} 的全局押送表维护，
 * 与民警本人是否存活无关，因此不放在这里。
 */
public class CivilPoliceRoleData extends SimpleRoleData {

    /** 是否已经因目睹凶杀案获得过警车。 */
    public boolean witnessCarGranted;

    public CivilPoliceRoleData(RoleDataContext context) {
        super(context);
    }

    @Override
    public boolean shouldSyncWith(ServerPlayer player) {
        return player == this.player;
    }

    @Override
    public void init() {
        this.witnessCarGranted = false;
        sync();
    }

    @Override
    public void clear() {
        this.init();
    }

    @Override
    public void readFromSyncNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        this.witnessCarGranted = tag.getBoolean("witnessCarGranted");
    }

    @Override
    public void writeToSyncNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        tag.putBoolean("witnessCarGranted", this.witnessCarGranted);
    }
}
