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
import io.wifi.starrailexpress.game.modes.doors.item.DoorFlashlightItem;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.wheelchair.WheelchairModuleEntity;
import org.agmas.noellesroles.vehicle.VehicleEntity;
import org.agmas.noellesroles.vehicle.VehiclePart;

import java.util.HashMap;
import java.util.Map;

/** 轮椅工作灯与 Door 模式安神手电筒动态锥形光束。 */
public class DynamiclightsEntry implements DynamicLightsInitializer {
    private static boolean headlightsOn(VehicleEntity car) {
        return !car.isRemoved() && car.active(VehicleEntity.LIGHTS)
                && !(car.broken(VehiclePart.LAMP_L) && car.broken(VehiclePart.LAMP_R));
    }

    private static final float WORK_LAMP_RADIUS = 6.0F;
    private static final float WORK_LAMP_DEPTH = 12.0F;
    private static final Map<WheelchairModuleEntity, FlashlightLightProvider> lamps = new HashMap<>();
    private static final Map<VehicleEntity, FlashlightLightProvider> headlights = new HashMap<>();
    private static final Map<Player, FlashlightLightProvider> doorFlashlights = new HashMap<>();
    public static DynamicLightsContext context;

    public static void registerClientEvents() {
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            if (context != null) {
                lamps.values().forEach(context.dynamicLightBehaviorManager()::remove);
                headlights.values().forEach(context.dynamicLightBehaviorManager()::remove);
                doorFlashlights.values().forEach(context.dynamicLightBehaviorManager()::remove);
            }
            lamps.clear();
            headlights.clear();
            doorFlashlights.clear();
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
            headlights.entrySet().removeIf(entry -> {
                VehicleEntity car = entry.getKey();
                if (car.level() == level && headlightsOn(car)) return false;
                manager.remove(entry.getValue());
                return true;
            });
            doorFlashlights.entrySet().removeIf(entry -> {
                var p = entry.getKey();
                boolean active = p.level() == level && !p.isRemoved() && !p.isSpectator()
                        && (DoorFlashlightItem.isTurnedOn(p.getMainHandItem())
                        || DoorFlashlightItem.isTurnedOn(p.getOffhandItem()));
                if (active) return false;
                manager.remove(entry.getValue());
                return true;
            });
            for (var entity : level.entitiesForRendering()) {
                if (entity instanceof VehicleEntity car && headlightsOn(car)) {
                    headlights.computeIfAbsent(car, source -> {
                        var light = new FlashlightLightProvider(source, 6, 16);
                        manager.add(light);
                        return light;
                    });
                } else if (entity instanceof WheelchairModuleEntity lamp && lamp.lampLit() && !lamp.isRemoved()) {
                    lamps.computeIfAbsent(lamp, part -> {
                        var light = new FlashlightLightProvider(part, WORK_LAMP_RADIUS, WORK_LAMP_DEPTH);
                        manager.add(light);
                        return light;
                    });
                } else if (entity instanceof Player p && !p.isRemoved() && !p.isSpectator()
                        && (DoorFlashlightItem.isTurnedOn(p.getMainHandItem())
                        || DoorFlashlightItem.isTurnedOn(p.getOffhandItem()))) {
                    doorFlashlights.computeIfAbsent(p, holder -> {
                        var cone = new FlashlightLightProvider(holder);
                        manager.add(cone);
                        return cone;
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
