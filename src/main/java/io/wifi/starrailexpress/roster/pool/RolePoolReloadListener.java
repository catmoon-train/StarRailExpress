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

package io.wifi.starrailexpress.roster.pool;

import io.wifi.starrailexpress.SRE;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;

/** 服务端数据包重载时重新读取职业池 JSON，并同步给在线玩家。 */
public final class RolePoolReloadListener implements SimpleSynchronousResourceReloadListener {

    @Override
    public ResourceLocation getFabricId() {
        return SRE.id("role_pools");
    }

    @Override
    public void onResourceManagerReload(ResourceManager resourceManager) {
        RolePoolRegistry.reload(RolePoolLoader.load(resourceManager));
        if (SRE.SERVER != null) {
            RolePoolSyncServer.sendToAll();
        }
    }
}
