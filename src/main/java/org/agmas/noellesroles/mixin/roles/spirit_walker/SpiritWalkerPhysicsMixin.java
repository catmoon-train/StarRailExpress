package org.agmas.noellesroles.mixin.roles.spirit_walker;

import io.wifi.starrailexpress.api.data.RoleData;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.role_data.innocence.SpiritWalkerRoleData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 灵界行者灵魂离体的「穿墙」。
 *
 * <p>
 * 原版 {@code Player.tick()} 第一件事就把 {@code noPhysics} 重置成 {@code isSpectator()}，
 * 因此任何写在 tick 里的 {@code noPhysics = true} 在真正移动之前就被抹掉了。这里和「公路滚筒」
 * 同一套做法：在 {@code Player.tick()} 调用 {@code super.tick()} 之前重新打开无碰撞 ——
 * 此时原版重置已经执行完，而 {@code super.tick()} 里的 {@code aiStep → travel → move} 才是真正位移的地方。
 * 双端都生效：客户端本地预测可以穿过墙体，服务端的玩家实体也保持同样的碰撞状态。
 * </p>
 *
 * <p>
 * <b>为什么选这个注入点</b>（原先注入在 {@code Player.aiStep} 头部）：
 * <ul>
 * <li><b>窗口最小</b>：旧写法从 {@code Player.tick()} 开头重置 {@code noPhysics = false}
 * 到 {@code aiStep} 之间都是无碰撞关闭的状态，这段里任何读 {@code noPhysics} 的位置校验（原版
 * {@code ServerGamePacketListenerImpl.handleMovePlayer} 的「卡进方块就拉回」就是这个判断）都会按普通玩家处理；
 * 现在这段窗口只剩 {@code Player.tick()} 里「重置之后 → {@code super.tick()} 之前」的一小段纯本地代码
 * （已核对 1.21.1 字节码：中间只有 {@code gameMode.tick()} 与几个计数器，不读写 {@code noPhysics}
 * 与 {@code onGround}，也不会处理移动包）。</li>
 * <li><b>不增加每 tick 开销</b>：仍是一处注入 = 每 tick 每玩家一次职业数据查询
 * （{@code RoleData.getNullable} 内部只是 CCA 取指针 + {@code instanceof}，不分配对象）；
 * 旧写法那份 {@code aiStep} 注入已移除，没有变成两次查询。</li>
 * <li><b>查的是当前状态</b>：回归本体时 {@code returnToBody} 会把 {@code soulOut} 置 false，
 * 下一 tick 这里就不再补 {@code noPhysics}，不会多出穿墙帧（因此刻意不做「上一 tick 结果」的字段缓存，
 * 那会带来 1 tick 的滞后）。</li>
 * <li>方块的种类与碰撞形状在这里完全不参与：{@code noPhysics} 为 true 时原版 {@code Entity.move}
 * 直接 {@code setPos} 后 return，本模组的屏障镶板 / 装饰镶板与普通方块一视同仁。</li>
 * <li><b>服务端另有兜底</b>：原版 {@code handleMovePlayer} 的「撞到方块就拉回」是一条<b>位置式</b>检查，
 * 只要那一刻服务端 {@code noPhysics} 为 false 就会被拉回（灵魂飞行速度砍到 25% 之后尤其明显：
 * 以前每 tick 位移能直接跨过方块厚度而蒙混过关，现在跨不过去了）。{@code SpiritWalkerMovePacketMixin}
 * 在移动包处理入口按当前灵魂态把该字段钉回 true，不再依赖 tick 内的写入时机。</li>
 * </ul>
 * </p>
 */
@Mixin(Player.class)
public abstract class SpiritWalkerPhysicsMixin {

    @Inject(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;tick()V", shift = At.Shift.BEFORE))
    private void noellesroles$spiritWalkerNoPhysics(CallbackInfo ci) {
        Player player = (Player) (Object) this;
        // 旁观者：原版刚把 noPhysics 置成 true，这里不必再查一次职业数据（省下这次每 tick 查询）。
        if (player.isSpectator()) {
            return;
        }
        SpiritWalkerRoleData data = RoleData.getNullable(SpiritWalkerRoleData.class, player);
        if (data != null && data.isSoulOut()) {
            player.noPhysics = true;
            player.fallDistance = 0.0F;
            // 无碰撞时 Entity.move 不会更新 onGround，离体时站在地上会让 onGround 一直停在 true；
            // 原版 LocalPlayer.aiStep 末尾「onGround && flying → 关掉飞行」会每 tick 把飞行关掉
            // （服务器又开回来），表现为一直自然下落 + 视野（飞行 FOV）反复伸缩。这里直接判为悬空。
            // 提前到 super.tick() 之前设置同样安全：这之后到 aiStep 之间没有任何地方写 onGround。
            player.setOnGround(false);
            // 灵魂态始终飞行：抵消双击空格切换飞行 / 离体瞬间 OnGround 带来的关闭。
            player.getAbilities().mayfly = true;
            player.getAbilities().flying = true;
        }
    }
}
