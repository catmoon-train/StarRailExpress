package org.agmas.noellesroles.game.command_block;

import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.cca.SREGameRoundEndComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.event.OnGameEnd;
import io.wifi.starrailexpress.game.GameUtils;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.packet.CommandBlockFinaleS2CPacket;

/**
 * 命令方块模式结局演出的服务端/通用协调器。
 *
 * <p>在 {@code GameLifecycle.stopGame} 进入 {@code STOPPING} 时拦截命令方块模式的两种结局：
 * <ul>
 *   <li>命令方块被破坏（{@link CommandBlockFinaleS2CPacket#KIND_DESTROYED}）：天空命令方块崩裂，世界失真并随命令方块一同湮灭破碎。</li>
 *   <li>命令方块获胜（{@link CommandBlockFinaleS2CPacket#KIND_VICTORY}）：终末权限校验、猩红天穹爆裂、区块网格扫描与世界区块塌陷坠入虚空。</li>
 * </ul>
 * 演出期间按住 {@code SREGameWorldComponent} 的停止淡出，待演出落黑后瞬间完成 {@code finalizeGame}。</p>
 */
public final class CommandBlockFinaleManager {
    /** 命令方块破碎演出总时长（13.0 秒）。 */
    public static final int DURATION_DESTROYED = 260;
    /** 命令方块获胜演出总时长（15.0 秒）。 */
    public static final int DURATION_VICTORY = 300;

    private static boolean registered;
    private static boolean delayingThisRound;
    private static int holdTicks;
    private static boolean serverSnap;

    /** 客户端代理回调（避免服务端类加载客户端类）。 */
    public static volatile ClientHoldBridge clientBridge = ClientHoldBridge.NOOP;

    private CommandBlockFinaleManager() {
    }

    public static void register() {
        if (registered) {
            return;
        }
        registered = true;
        OnGameEnd.EVENT.register((world, component) -> resetServerState());
    }

    public static void resetServerState() {
        delayingThisRound = false;
        holdTicks = 0;
        serverSnap = false;
    }

    /** 在 {@code GameLifecycle.stopGame} 进入 STOPPING 时调用。 */
    public static void onGameStopping(ServerLevel world, SREGameWorldComponent component) {
        if (world == null || component == null) {
            return;
        }
        SREGameRoundEndComponent roundEnd = SREGameRoundEndComponent.KEY.get(world);
        GameUtils.WinStatus winStatus = roundEnd.getWinStatus();
        FinaleSpec spec = CommandBlockDirector.resolveFinaleSpec(world, winStatus);
        if (spec == null) {
            return;
        }
        int duration = spec.kind() == CommandBlockFinaleS2CPacket.KIND_VICTORY
                ? DURATION_VICTORY
                : DURATION_DESTROYED;
        int protectTicks = duration + 20;
        CommandBlockFinaleS2CPacket packet = new CommandBlockFinaleS2CPacket(
                spec.kind(),
                spec.anchor().x, spec.anchor().y, spec.anchor().z,
                spec.ground().x, spec.ground().y, spec.ground().z,
                spec.arenaRadius(),
                duration,
                true);
        for (ServerPlayer player : world.players()) {
            player.addEffect(new MobEffectInstance(ModEffects.INVINCIBLE, protectTicks, 0, false, false, false));
            player.addEffect(new MobEffectInstance(ModEffects.USED_BANED, protectTicks, 0, false, false, false));
            player.addEffect(new MobEffectInstance(ModEffects.SKILL_BANED, protectTicks, 0, false, false, false));
            ServerPlayNetworking.send(player, packet);
        }
        delayingThisRound = true;
        holdTicks = duration;
        serverSnap = false;
    }

    /**
     * 管理员调试预览：直接向世界内全体玩家广播指定演出，不影响对局状态。
     */
    public static void triggerPreview(ServerLevel world, int kind, Vec3 fallbackPos) {
        if (world == null) {
            return;
        }
        if (kind == CommandBlockFinaleS2CPacket.KIND_STOP) {
            CommandBlockFinaleS2CPacket stop = CommandBlockFinaleS2CPacket.stop();
            for (ServerPlayer player : world.players()) {
                ServerPlayNetworking.send(player, stop);
            }
            return;
        }
        FinaleSpec spec = CommandBlockDirector.resolvePreviewSpec(world, kind, fallbackPos);
        int duration = kind == CommandBlockFinaleS2CPacket.KIND_VICTORY ? DURATION_VICTORY : DURATION_DESTROYED;
        CommandBlockFinaleS2CPacket packet = new CommandBlockFinaleS2CPacket(
                kind,
                spec.anchor().x, spec.anchor().y, spec.anchor().z,
                spec.ground().x, spec.ground().y, spec.ground().z,
                spec.arenaRadius(),
                duration,
                false);
        for (ServerPlayer player : world.players()) {
            ServerPlayNetworking.send(player, packet);
        }
    }

    /** 根据 playArea 或备用位置估算合适的场地半径。 */
    public static float computeArenaRadius(ServerLevel world, Vec3 fallbackGround) {
        AreasWorldComponent areas = AreasWorldComponent.KEY.get(world);
        AABB play = areas.getPlayArea();
        if (play != null && (play.getXsize() >= 4.0D || play.getZsize() >= 4.0D)) {
            double half = Math.max(play.getXsize(), play.getZsize()) * 0.5D;
            return (float) Mth.clamp(half, 24.0D, 84.0D);
        }
        return 42.0F;
    }

    /** 返回 true 时暂停本 tick 的 STOPPING 淡出推进。 */
    public static boolean shouldHoldFade(Level world) {
        if (world == null) {
            return false;
        }
        if (!world.isClientSide()) {
            if (!delayingThisRound) {
                return false;
            }
            if (holdTicks > 0) {
                holdTicks--;
                return true;
            }
            delayingThisRound = false;
            serverSnap = true;
            return false;
        }
        return clientBridge.shouldHoldFade();
    }

    /** 演出完成后的瞬间直接跳满淡出并收尾，避免二次黑屏等待。 */
    public static boolean consumeSnapFinalize(Level world) {
        if (world == null) {
            return false;
        }
        if (world.isClientSide()) {
            return clientBridge.consumeSnapFinalize();
        }
        boolean snap = serverSnap;
        serverSnap = false;
        return snap;
    }

    public record FinaleSpec(int kind, Vec3 anchor, Vec3 ground, float arenaRadius) {
    }

    public interface ClientHoldBridge {
        ClientHoldBridge NOOP = new ClientHoldBridge() {
            @Override
            public boolean shouldHoldFade() {
                return false;
            }

            @Override
            public boolean consumeSnapFinalize() {
                return false;
            }
        };

        boolean shouldHoldFade();

        boolean consumeSnapFinalize();
    }
}
