package io.wifi.starrailexpress.jiangnan;

import io.wifi.starrailexpress.jiangnan.entity.WupengBoatManager;
import io.wifi.starrailexpress.jiangnan.gen.JiangnanTownPackageService;

public final class JiangnanModule {
    private JiangnanModule() {
    }

    public static void registerEvents() {
        WupengBoatManager.registerEvents();
        JiangnanTownPackageService.registerEvents();
    }
}
