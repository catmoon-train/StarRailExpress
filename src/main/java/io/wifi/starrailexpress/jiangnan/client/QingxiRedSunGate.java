package io.wifi.starrailexpress.jiangnan.client;

final class QingxiRedSunGate {
    static boolean requested(boolean shaderReady, boolean hasEffect) {
        return shaderReady && hasEffect;
    }

    static boolean permits(boolean blackout, boolean competingEffect) {
        return !blackout && !competingEffect;
    }
}
