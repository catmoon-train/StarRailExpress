/*
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package org.agmas.noellesroles.content.effects;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.role.anime.chino.ChinoHeadRideManager;
import org.jetbrains.annotations.Nullable;
import pro.fazeclan.river.stupid_express.modifier.twin_children.TwinChildrenHandler;

/**
 * 重力颠倒。
 *
 * <p>只做<b>垂直方向</b>的重力反向：你会向天空「坠落」，撞到头顶的方块才算落地，跳跃改为向下蹬。
 *
 * <p>效果本身没有 tick 逻辑，纯标记；各层由以下 mixin 消费：
 * <ul>
 *     <li>{@code GravityFlipPhysicsMixin}：重力取反 + 撞天花板视为落地</li>
 *     <li>{@code GravityFlipJumpMixin}：跳跃方向反转</li>
 *     <li>{@code GravityFlipCameraMixin}：世界投影矩阵旋转 180°，视野整体倒转（手部不受影响）</li>
 *     <li>{@code GravityFlipEyeMixin}：眼位改从碰撞箱顶部量（恒定锚在脚 / 天花板下方），
 *     相机下沉到倒立模型的头部，蹲下时视角不跳</li>
 *     <li>{@code GravityFlipInputMixin} / {@code GravityFlipMouseMixin}：
 *     取反左右移动与鼠标两轴，抵消滚转，使操作相对画面恢复正常（世界依旧上下颠倒）</li>
 *     <li>{@code GravityFlipPoseMixin}：倒立时禁止蹲下把碰撞箱压进天花板并退化成趴下</li>
 * </ul>
 * 模型倒立在 {@code LivingEntityRendererMixin#sre$isEntityUpsideDown} 里统一处理。
 *
 * <p>两条触发路径：
 * <ul>
 *     <li>药水效果：创造模式免疫；</li>
 *     <li>反重力方块：不经过药水（避免被清除），由 {@link GravityFlipManager} 在双端维护，
 *     冒险/创造模式均生效，死亡、退出冒险/创造、游戏结束/开始时自动解除。</li>
 * </ul>
 *
 * <p>双生之子 / 卡布奇诺咖啡师这类「两人叠在一起」的组合视为一个整体：
 * 只要其中一人处于反重力，另一人也立刻被判定为反重力（{@link #isFlipped}），
 * 并通过 {@link GravityFlipManager#syncFlipState(ServerPlayer)} 把两个人的状态都同步到客户端。
 */
public class GravityFlipEffect extends SimpleMobEffect {

    public GravityFlipEffect() {
        super(MobEffectCategory.HARMFUL, 0x7B4FE0);
    }

    @Override
    public void onEffectStarted(LivingEntity entity, int amplifier) {
        if (entity instanceof ServerPlayer player) {
            GravityFlipManager.syncFlipState(player);
        }
    }

    @Override
    public void onEffectEnded(ServerPlayer player) {
        GravityFlipManager.syncFlipState(player);
    }

    /**
     * 是否处于重力颠倒（包含叠体同伴）。
     *
     * <p>这是反重力<b>唯一的开关</b>：所有注入点全部以它为闸门，因此效果一旦结束（或玩家死亡、
     * 变旁观者、被移除）就会立刻全部失效，且不会残留任何状态。
     */
    public static boolean isFlipped(Entity entity) {
        if (!hasClientSession(entity)) {
            // 断线后客户端连接已置空，世界卸载前残留的实体仍会触发眼位 / 重力查询。
            // 此时反重力必须直接失效，否则 AbstractClientPlayer#getPlayerInfo() 会空指针。
            return false;
        }
        if (!(entity instanceof Player player)) {
            // 玩家傀儡 / 替身实体：使用 GravityFlipEntityHandler 在生成时记录的反重力快照。
            return GravityFlipEntityHandler.isFlipped(entity);
        }
        if (isInDomain(player)) {
            // 领域标记优先：进入领域期间反重力一律暂停，退出时由 DomainMarkEffect 恢复。
            return false;
        }
        if (isFlippedRaw(player)) {
            return true;
        }
        if (player.level().isClientSide() || !(player instanceof ServerPlayer serverPlayer)) {
            // 客户端拿到的 GravityFlipS2CPacket 已经包含叠体同伴的状态，不需要（也不能）查服务端配对表。
            return false;
        }
        ServerPlayer partner = linkedPartner(serverPlayer);
        return partner != null && !isInDomain(partner) && isFlippedRaw(partner);
    }

    /**
     * 只看玩家自己（不含叠体同伴）的反重力状态。用于配对解析，避免互相递归。
     */
    public static boolean isFlippedRaw(Entity entity) {
        if (!hasClientSession(entity) || !(entity instanceof Player player)) {
            return false;
        }
        // 死亡 / 实体已移除：立即失效，不等效果自然到时
        if (player.isRemoved() || !player.isAlive()) {
            return false;
        }
        if (player.isSpectator()) {
            return false;
        }
        if (isInDomain(player)) {
            return false;
        }
        // 药水效果路径：创造模式免疫
        if (player.hasEffect(ModEffects.GRAVITY_FLIP) && !player.isCreative()) {
            return true;
        }
        // 反重力方块路径：由管理器在双端维护（冒险/创造均生效，含清理规则）
        return GravityFlipManager.isFlipped(player);
    }

    /**
     * 客户端会话是否还有效。
     *
     * <p>断线后 {@code Minecraft#getConnection()} 被清空，而 {@code AbstractClientPlayer}
     * 的 {@code isSpectator()} / {@code isCreative()} 会经 {@code getPlayerInfo()} 解引用它
     * （崩溃栈：{@code class_742.method_3123 -> method_7325}）。服务端实体不受影响。
     */
    private static boolean hasClientSession(Entity entity) {
        if (entity == null || entity.level() == null) {
            return false;
        }
        if (!entity.level().isClientSide()) {
            return true;
        }
        return net.minecraft.client.Minecraft.getInstance().getConnection() != null;
    }

    /** 玩家当前是否处于领域标记保护中（领域内反重力暂停）。 */
    public static boolean isInDomain(Player player) {
        return player != null && player.hasEffect(ModEffects.DOMAIN_MARK);
    }

    /** 双生之子 / 咖啡师叠体关系中的另一人；没有则返回 {@code null}。 */
    @Nullable
    public static ServerPlayer linkedPartner(ServerPlayer player) {
        if (player == null || player.level().isClientSide()) {
            return null;
        }
        ServerPlayer twin = TwinChildrenHandler.getPartner(player);
        if (twin != null) {
            return twin;
        }
        return ChinoHeadRideManager.getPartner(player);
    }
}
