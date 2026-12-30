package io.wifi.starrailexpress.client.gui.screen;

import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.modes.funny.nianshou.NianGun;
import io.wifi.starrailexpress.game.modes.funny.nianshou.NianGunState;
import io.wifi.starrailexpress.game.modes.funny.nianshou.NianShouKit;
import io.wifi.starrailexpress.game.modes.funny.nianshou.SRENianShouGameMode;
import io.wifi.starrailexpress.game.roles.SpecialGameModeRoles;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.event.client.player.ClientPreAttackCallback;
import net.minecraft.client.Minecraft;

import java.util.UUID;

/** 改装状态随界面销毁，不跨世界缓存枪、玩家或回调。 */
public final class NianGunClient {
    private static boolean registered;

    private NianGunClient() {}

    public static void register() {
        if (registered) return;
        registered = true;
        ClientPlayNetworking.registerGlobalReceiver(NianGun.Panel.TYPE, (packet, context) -> receive(context.client(), packet));
        ClientPreAttackCallback.EVENT.register((client, player, clickCount) -> {
            if (client.screen != null || client.player != player || client.getCameraEntity() != player || !hunter(client))
                return false;
            var gun = NianShouKit.displayGunInfo(player.getMainHandItem(), player.getUUID(), null);
            if (gun == null || gun.ammo() != 0) return false;
            // 长按时也拦截原版挖掘、挥手和攻击；只在按下的这一刻发送一次意图。
            if (clickCount > 0 && ClientPlayNetworking.canSend(NianGun.Bash.TYPE)) {
                ClientPlayNetworking.send(new NianGun.Bash(gun.roundId()));
            }
            return true;
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (!(client.screen instanceof NianGunScreen screen) || screen.roundId == null) return;
            NianGunState state = held(client, screen.roundId);
            if (state == null) screen.onClose();
            else screen.update(state);
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            if (client.screen instanceof NianGunScreen screen && screen.roundId != null) screen.onClose();
        });
    }

    private static boolean hunter(Minecraft client) {
        var player = client.player;
        if (client.level == null || player == null || !player.isAlive() || player.isSpectator() || player.isCreative())
            return false;
        var game = SREGameWorldComponent.KEY.get(client.level);
        return game.getGameMode() instanceof SRENianShouGameMode
                && game.getGameStatus() == SREGameWorldComponent.GameStatus.ACTIVE
                && game.getRole(player) == SpecialGameModeRoles.NIAN_HUNTER;
    }

    private static NianGunState held(Minecraft client, UUID roundId) {
        if (!hunter(client)) return null;
        var player = client.player;
        return NianShouKit.displayGun(player.getMainHandItem(), player.getUUID(), roundId);
    }

    private static void receive(Minecraft client, NianGun.Panel packet) {
        UUID round = packet.roundId();
        if (packet.signal() == NianGun.Signal.OPEN) {
            if (client.screen != null) return;
            NianGunState state = held(client, round);
            if (state == null) return;
            var damage = NianShouKit.displayGunDamage(client.player.getMainHandItem());
            client.setScreen(new NianGunScreen(round, state, damage, (module, revision) ->
                    ClientPlayNetworking.send(new NianGun.Upgrade(round, module, revision))));
            return;
        }
        // 迟到的回应不能重开已关闭的面板，也不能干扰新一局或其它界面。
        if (!(client.screen instanceof NianGunScreen screen) || !round.equals(screen.roundId)) return;
        NianGunState state = held(client, round);
        if (packet.signal() == NianGun.Signal.CLOSE || state == null) screen.onClose();
        else screen.acknowledge(state, packet.signal() == NianGun.Signal.APPLIED);
    }
}
