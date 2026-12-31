package io.wifi.starrailexpress.client.gui.screen;

import com.mojang.blaze3d.systems.RenderSystem;
import io.wifi.starrailexpress.cca.SREGameTimeComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.client.InputHandler;
import io.wifi.starrailexpress.client.gui.OpeningPresentationCoordinator;
import io.wifi.starrailexpress.client.gui.RoundTextRenderer;
import io.wifi.starrailexpress.game.modes.funny.nianshou.NianSpawns.Request;
import io.wifi.starrailexpress.game.modes.funny.nianshou.NianSpawns.Snapshot;
import io.wifi.starrailexpress.game.modes.funny.nianshou.SRENianShouGameMode;
import io.wifi.starrailexpress.game.roles.SpecialGameModeRoles;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import org.agmas.noellesroles.client.map.AreaMapManager;

import java.util.List;
import java.util.UUID;

/** 客户端仅持有本人收到的本局快照。收起后不因倒计时、预约或地图更新反复弹窗。 */
public final class NianSpawnClient {
    private static final NianSpawnScreen.Painter PAINTER = NianSpawnClient::drawTerrain;
    private static NianSpawnClient current;
    private final UUID roundId;
    private final ClientLevel level;
    private final SREGameTimeComponent clock;
    private List<NianSpawnScreen.Point> points;
    private int selectedId;
    private long deadline;
    private boolean autoOpen = true;
    private NianSpawnScreen screen;

    private NianSpawnClient(ClientLevel level, UUID roundId) {
        this.level = level;
        this.roundId = roundId;
        this.clock = SREGameTimeComponent.KEY.get(level);
    }

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(Snapshot.ID, (state, context) ->
                context.client().execute(() -> receive(context.client(), state)));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> clear());
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (current != null) current.tick(client);
        });
    }

    private static void receive(Minecraft client, Snapshot state) {
        if (state.remainingTicks() <= 0) {
            if (current != null && current.roundId.equals(state.roundId())) clear();
            return;
        }
        if (client.level == null) return;
        if (current == null || current.level != client.level || !current.roundId.equals(state.roundId())) {
            clear();
            current = new NianSpawnClient(client.level, state.roundId());
        }
        current.deadline = current.clock.getTicksFromGameStart() + state.remainingTicks();
        current.selectedId = state.selectedId();
        current.points = state.sites().stream().map(site -> new NianSpawnScreen.Point(site.id(),
                site.feet().x, site.feet().y, site.feet().z, site.reserved())).toList();
    }

    private int remaining() { return Math.clamp(deadline - clock.getTicksFromGameStart(), 0, Integer.MAX_VALUE); }

    private boolean eligible(Minecraft client) {
        // 只有服务端向本人发过本局选点快照的待部署年兽可用；出战切到冒险后立即失效。
        if (client.level != level || client.player == null || !client.player.isAlive() || !client.player.isSpectator()
                || client.player.isCreative() || remaining() <= 0) return false;
        var game = SREGameWorldComponent.KEY.get(level);
        return game.getGameStatus() == SREGameWorldComponent.GameStatus.ACTIVE
                && game.getGameMode() instanceof SRENianShouGameMode
                && game.getRole(client.player) == SpecialGameModeRoles.NIAN_BEAST;
    }

    private void tick(Minecraft client) {
        if (!eligible(client)) {
            clear();
            return;
        }
        if (screen != client.screen) screen = null;
        if (clock.isTimeFrozen()) {
            if (screen != null) {
                screen.onClose();
                screen = null;
                autoOpen = true;
            }
            return;
        }
        if (screen != null) screen.update(points, selectedId, remaining(), terrain());
        // 默认让开局镜头和职业欢迎先结束；安全期过短时至少留出最后八秒供选点。
        else if (autoOpen && (!RoundTextRenderer.isWelcomeActive() || remaining() <= 160)) open(client);
    }

    /** 复用地图投票键（默认 M），其它模式和非年兽不会消费这次输入。 */
    public static boolean reopen(Minecraft client) {
        if (current == null || !current.eligible(client) || current.clock.isTimeFrozen()) return false;
        current.open(client);
        return true;
    }

    private void open(Minecraft client) {
        if (client.screen != null || client.getOverlay() != null || OpeningPresentationCoordinator.shouldWaitForWelcome())
            return;
        if (RoundTextRenderer.isWelcomeActive()) RoundTextRenderer.clearWelcome();
        autoOpen = false;
        screen = new NianSpawnScreen(points, selectedId, remaining(),
                InputHandler.getOpenVotingScreenKeybind().getTranslatedKeyMessage(), null, this::send);
        client.setScreen(screen);
        send(0);
    }

    private void send(int id) {
        Minecraft client = Minecraft.getInstance();
        if (current == this && screen != null && client.screen == screen && eligible(client) && !clock.isTimeFrozen()
                && ClientPlayNetworking.canSend(Request.ID)) ClientPlayNetworking.send(new Request(roundId, id));
    }

    private static void clear() {
        if (current != null && current.screen != null) current.screen.onClose();
        current = null;
    }

    private static NianSpawnScreen.Terrain terrain() {
        if (!AreaMapManager.hasData()) return null;
        int step = AreaMapManager.getStep();
        double x = -AreaMapManager.worldToCellX(0) * step, z = -AreaMapManager.worldToCellZ(0) * step;
        return new NianSpawnScreen.Terrain(x, z, x + AreaMapManager.getSizeX() * step,
                z + AreaMapManager.getSizeZ() * step, PAINTER);
    }

    private static void drawTerrain(GuiGraphics g, int x, int y, int width, int height) {
        if (!AreaMapManager.hasData()) return;
        int w = AreaMapManager.getSizeX(), h = AreaMapManager.getSizeZ();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        g.blit(AreaMapManager.getBaseTexture(), x, y, width, height, 0, 0, w, h, w, h);
        RenderSystem.disableBlend();
    }
}
