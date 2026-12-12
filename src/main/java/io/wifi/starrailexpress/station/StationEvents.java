package io.wifi.starrailexpress.station;

import io.wifi.starrailexpress.api.replay.board.ReplayBoardService;
import io.wifi.starrailexpress.station.gen.StationGenerator;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;

public final class StationEvents {

    private StationEvents() {
    }

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(StationGenerator::tick);
        ServerEntityEvents.ENTITY_LOAD.register(ReplayBoardService::onEntityLoad);
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            StationGenerator.reset();
            ReplayBoardService.reset();
        });
    }
}
