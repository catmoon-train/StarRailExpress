package io.wifi.starrailexpress.client.post;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;

@Environment(EnvType.CLIENT)
public final class ClientPostProcessEvents {
    private ClientPostProcessEvents() {
    }

    public static final Event<RenderCallback> WORLD_DEPTH = EventFactory.createArrayBacked(
            RenderCallback.class,
            listeners -> context -> {
                boolean ran = false;
                for (RenderCallback listener : listeners) {
                    ran |= listener.onPostProcess(context);
                }
                return ran;
            });

    public static final Event<RenderCallback> AFTER_LEVEL = EventFactory.createArrayBacked(
            RenderCallback.class,
            listeners -> context -> {
                boolean ran = false;
                for (RenderCallback listener : listeners) {
                    ran |= listener.onPostProcess(context);
                }
                return ran;
            });

    public static final Event<ResizeCallback> RESIZE = EventFactory.createArrayBacked(
            ResizeCallback.class,
            listeners -> (width, height) -> {
                for (ResizeCallback listener : listeners) {
                    listener.onResize(width, height);
                }
            });

    public static final Event<ReloadCallback> RELOAD = EventFactory.createArrayBacked(
            ReloadCallback.class,
            listeners -> () -> {
                for (ReloadCallback listener : listeners) {
                    listener.onReload();
                }
            });

    @FunctionalInterface
    public interface RenderCallback {
        boolean onPostProcess(PostProcessContext context);
    }

    @FunctionalInterface
    public interface ResizeCallback {
        void onResize(int width, int height);
    }

    @FunctionalInterface
    public interface ReloadCallback {
        void onReload();
    }
}
