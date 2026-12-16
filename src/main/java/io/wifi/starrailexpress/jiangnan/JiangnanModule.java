package io.wifi.starrailexpress.jiangnan;

import io.wifi.starrailexpress.jiangnan.block.BoatRouteCache;
import io.wifi.starrailexpress.jiangnan.entity.WupengBoatManager;
import io.wifi.starrailexpress.jiangnan.gen.JiangnanTownPackageService;

public final class JiangnanModule {
    private JiangnanModule() {
    }

    public static void registerEvents() {
        WupengBoatManager.registerEvents();
        // 航线方块在地图制作阶段的 /tmm:game scan 里顺带扫描并缓存（开局不再扫全图）
        BoatRouteCache.registerScanListener();
        JiangnanTownPackageService.registerEvents();
    }
}
