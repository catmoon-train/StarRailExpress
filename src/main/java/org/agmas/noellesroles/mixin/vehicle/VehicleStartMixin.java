package org.agmas.noellesroles.mixin.vehicle;

import io.wifi.starrailexpress.api.GameMode;
import net.minecraft.server.level.ServerLevel;
import org.agmas.noellesroles.vehicle.VehicleRounds;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 开局载具清场的唯一提前时点：{@code trueStartGame} 会立刻执行地图的 {@code early_start_game} 函数，
 * 清场必须发生在这些地图开局函数之前，否则地图在开局函数里生成的比赛用车会被当成上一局残车清掉。
 */
@Mixin(targets = "io.wifi.starrailexpress.game.GameLifecycle")
public class VehicleStartMixin {
    @Inject(method = "trueStartGame(Lnet/minecraft/server/level/ServerLevel;Lio/wifi/starrailexpress/api/GameMode;I)V",
            at = @At("HEAD"))
    private static void noellesroles$clearVehiclesBeforeStart(ServerLevel world, GameMode gameMode, int time,
            CallbackInfo ci) {
        VehicleRounds.resetForStart(world);
    }
}
