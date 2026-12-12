package io.wifi.starrailexpress.client.post;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

@Environment(EnvType.CLIENT)
public enum PostProcessStage {
    WORLD_DEPTH,
    AFTER_LEVEL
}
