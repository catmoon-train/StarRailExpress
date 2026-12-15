package io.wifi.starrailexpress.jiangnan.client;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;

record QingxiRedSunGate(boolean local, boolean published, boolean overworld, boolean marked,
            String map, boolean voting, boolean playing, boolean blackout, boolean competingEffect) {
    static final String MARKER = "qingxi_red_sun.enabled";

    static boolean marked(Path root) {
        try {
            var attrs = Files.readAttributes(root.resolve(MARKER), BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
            return attrs.isRegularFile() && attrs.size() == 0;
        } catch (IOException | SecurityException unavailable) {
            return false;
        }
    }

    boolean permits(double x, double y, double z) {
        return local && !published && overworld && marked && (map == null || map.isBlank())
                && !voting && !playing && !blackout && !competingEffect
                && x >= -192 && x < 192 && y >= 0 && y < 160 && z >= -192 && z < 192;
    }
}
