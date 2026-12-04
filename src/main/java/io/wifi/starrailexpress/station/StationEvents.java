package io.wifi.starrailexpress.station;

import io.wifi.starrailexpress.station.gen.StationGenerator;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;

/**
 * 空间站生成器服务端事件绑定。
 */
public final class StationEvents {

    private StationEvents() {
    }

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(StationGenerator::tick);
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> StationGenerator.reset());
    }
}
