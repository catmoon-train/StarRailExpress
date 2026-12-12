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

import dev.lambdaurora.lambdynlights.api.DynamicLightsContext;
import dev.lambdaurora.lambdynlights.api.DynamicLightsInitializer;
import dev.lambdaurora.lambdynlights.api.item.ItemLightSourceManager;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import org.agmas.noellesroles.wheelchair.WheelchairModuleEntity;

import java.util.HashMap;
import java.util.Map;

/** 轮椅工作灯继续使用独立动态光源，不参与手电筒的第一人称光斑。 */
public class DynamiclightsEntry implements DynamicLightsInitializer {
    private static final float WORK_LAMP_RADIUS = 6.0F;
    private static final float WORK_LAMP_DEPTH = 12.0F;
    private static final Map<WheelchairModuleEntity, FlashlightLightProvider> lamps = new HashMap<>();
    public static DynamicLightsContext context;

    public static void registerClientEvents() {
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            if (context != null) lamps.values().forEach(context.dynamicLightBehaviorManager()::remove);
            lamps.clear();
        });
        ClientTickEvents.START_WORLD_TICK.register(level -> {
            if (context == null) return;
            var manager = context.dynamicLightBehaviorManager();
            lamps.entrySet().removeIf(entry -> {
                var lamp = entry.getKey();
                if (lamp.level() == level && !lamp.isRemoved() && lamp.lampLit()) return false;
                manager.remove(entry.getValue());
                return true;
            });
            for (var entity : level.entitiesForRendering()) {
                if (entity instanceof WheelchairModuleEntity lamp && lamp.lampLit() && !lamp.isRemoved()) {
                    lamps.computeIfAbsent(lamp, part -> {
                        var light = new FlashlightLightProvider(part, WORK_LAMP_RADIUS, WORK_LAMP_DEPTH);
                        manager.add(light);
                        return light;
                    });
                }
            }
        });
    }

    @Override
    public void onInitializeDynamicLights(ItemLightSourceManager itemLightSourceManager) {
    }

    @Override
    public void onInitializeDynamicLights(DynamicLightsContext ctx) {
        context = ctx;
    }
}
