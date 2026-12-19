package org.agmas.noellesroles.mixin.roles.spirit_walker;

import io.wifi.starrailexpress.api.data.RoleData;
import net.minecraft.network.protocol.PacketUtils;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.agmas.noellesroles.role_data.innocence.SpiritWalkerRoleData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 灵界行者灵魂离体的「服务端别把人拉回来」。
 *
 * <p>
 * 原版 {@code ServerGamePacketListenerImpl.handleMovePlayer} 有一段位置校验：玩家身上
 * {@code noPhysics == false} 时，如果新包围盒压到了「原来没有压到的方块碰撞箱」，就把玩家
 * {@code teleport} 回移动前的位置。这个检查是<b>位置式</b>而不是扫掠式，所以位移足够大（速度够快）时
 * 会直接跨过整个方块、新位置落在空气里而蒙混过关 —— 这正是以前速度快的灵魂还能穿墙的原因；
 * 速度被砍到 {@code SOUL_FLIGHT_SPEED_FACTOR}（25%）之后，每 tick 位移跨不过方块厚度，
 * 第一次压到方块就被判「卡进方块」并拉回，表现就是「撞到完整方块被直接弹回」。
 * </p>
 *
 * <p>
 * 也就是说：只要服务端在处理移动包的这一刻认为 {@code noPhysics == false}，灵魂就会被拉回。
 * 这里把状态<b>钉死在使用点</b>：处理移动包时若发现 {@code noPhysics} 是 false 且玩家当前
 * 确实处于灵魂态，立刻补回 true，随后的原版校验（以及 {@code noCollision} 分支）都会跳过。
 * 不再依赖「别的 tick 点位有没有及时写」。
 * </p>
 *
 * <p>
 * <b>开销</b>：灵魂态正常时 {@code noPhysics} 本来就是 true，这里只读一个布尔字段就返回，
 * 不查职业数据、不分配对象；只有发现 false（异常情况）才会做一次 `RoleData` 查询。
 * 主线程保证沿用本仓库既有 mixin 的做法（{@code PacketUtils.ensureRunningOnSameThread}），
 * 避免在 Netty 线程里读写 CCA 组件。
 * </p>
 */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class SpiritWalkerMovePacketMixin {
    @Shadow
    public ServerPlayer player;

    @Inject(method = "handleMovePlayer", at = @At("HEAD"))
    private void noellesroles$spiritWalkerKeepNoPhysics(ServerboundMovePlayerPacket packet, CallbackInfo ci) {
        // 与原版一致：先保证在主线程执行（不在主线程时会丢弃本次并重新排队，不会继续往下处理）。
        PacketUtils.ensureRunningOnSameThread(packet, (ServerGamePacketListenerImpl) (Object) this,
                player.serverLevel());
        // 快路径：灵魂态下这个字段本来就是 true；旁观者原版也已经是 true。只读字段、不查数据。
        if (player.noPhysics || player.isSpectator()) {
            return;
        }
        SpiritWalkerRoleData data = RoleData.getNullable(SpiritWalkerRoleData.class, player);
        if (data != null && data.isSoulOut()) {
            player.noPhysics = true;
        }
    }
}
