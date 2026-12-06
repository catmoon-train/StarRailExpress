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

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.packet.GravityFlipS2CPacket;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 玩家傀儡 / 替身的反重力状态传播。
 *
 * <p>技能、被动、愚者开会会在原地留一个玩家形态的实体。它们不是 {@link Player}，
 * 原本完全不参与反重力。这里在生成时（{@code setOwner} / {@code setup}）把源玩家的反重力
 * 状态复制到傀儡实体上，这份快照在傀儡存活期间<b>保持不变</b>：
 * <ul>
 *     <li>服务端按实体 UUID 记录权威状态；</li>
 *     <li>复用 {@link GravityFlipS2CPacket} 把状态同步给所有客户端；</li>
 *     <li>{@code GravityFlipEffect.isFlipped(Entity)} 对非玩家实体查这张表，
 *     于是重力翻转 / 撞天花板落地 / 倒立渲染等现有逻辑对傀儡自动生效；</li>
 *     <li>源玩家掉线或傀儡被清除时状态立即复位，不会留下永久倒立的实体。</li>
 * </ul>
 *
 * <p>源玩家在傀儡持续期间自己踩到反重力方块或喝下药水，都算「期间的变化」：
 * 不会写回傀儡的快照；返回本体时一律由 {@link #clearOwnerFlip(ServerPlayer)}
 * <b>固定清除</b>源玩家自己的反重力。
 */
public final class GravityFlipEntityHandler {

    private record Entry(Entity puppet, UUID ownerId, boolean flipped) {
    }

    private static final Map<UUID, Entry> PUPPETS = new ConcurrentHashMap<>();

    private GravityFlipEntityHandler() {
    }

    public static void register() {
        ServerTickEvents.END_WORLD_TICK.register(GravityFlipEntityHandler::tick);
    }

    /**
     * 生成玩家傀儡时调用：把源玩家此刻的反重力状态复制给傀儡。
     *
     * <p>这份状态此后不再随源玩家变化，直到傀儡被清除。
     */
    public static void bind(ServerPlayer owner, Entity puppet) {
        if (owner == null || puppet == null || puppet.level().isClientSide()) {
            return;
        }
        boolean flipped = GravityFlipEffect.isFlipped(owner);
        Entry previous = PUPPETS.get(puppet.getUUID());
        if (previous != null && previous.flipped() == flipped
                && previous.ownerId().equals(owner.getUUID())) {
            return;
        }
        PUPPETS.put(puppet.getUUID(), new Entry(puppet, owner.getUUID(), flipped));
        broadcast(puppet, flipped);
    }

    /**
     * 玩家返回本体时调用：<b>固定清除</b>源玩家自己的反重力（药水路径 + 方块路径），
     * 并把结果同步给所有客户端。
     *
     * <p>不再还原「释放傀儡前」的快照。释放玩家傀儡的职业（傀儡师 / 渡鸦 / 愚者会议 /
     * 布袋鬼）回到本体时一定是不反重力的普通状态：傀儡期间踩方块、喝药水得到的状态
     * 一律不带回本体，免得带着倒立的身体回到本体，模型与视角继续倒着。
     *
     * <p>叠体同伴（双生之子 / 咖啡师抱人）不受影响：只要另一人仍处于反重力，
     * {@link GravityFlipManager#syncFlipState} 仍会把两人视为一个整体。
     */
    public static void clearOwnerFlip(ServerPlayer owner) {
        if (owner == null || owner.level().isClientSide()) {
            return;
        }
        owner.removeEffect(ModEffects.GRAVITY_FLIP);
        if (GravityFlipManager.isFlipped(owner)) {
            GravityFlipManager.setBlockFlipped(owner, false);
        }
        GravityFlipManager.syncFlipState(owner);
    }

    /** 非玩家实体是否处于反重力（供 GravityFlipEffect 与各 mixin 查询）。 */
    public static boolean isFlipped(Entity entity) {
        if (entity == null) {
            return false;
        }
        if (entity.level().isClientSide()) {
            return GravityFlipManager.isFlipped(entity);
        }
        Entry entry = PUPPETS.get(entity.getUUID());
        return entry != null && entry.flipped();
    }

    private static void tick(ServerLevel world) {
        for (Entry entry : PUPPETS.values()) {
            Entity puppet = entry.puppet();
            if (puppet.level() != world) {
                continue;
            }
            if (puppet.isRemoved()) {
                PUPPETS.remove(puppet.getUUID(), entry);
                if (entry.flipped()) {
                    broadcast(puppet, false);
                }
                continue;
            }
            // 快照不跟随源玩家期间的变化；只在源玩家掉线 / 不在场时复位，避免留下永久倒立的实体。
            Player owner = world.getPlayerByUUID(entry.ownerId());
            if (entry.flipped() && (owner == null || owner.isRemoved() || !owner.isAlive())) {
                PUPPETS.put(puppet.getUUID(), new Entry(puppet, entry.ownerId(), false));
                broadcast(puppet, false);
            }
        }
    }

    private static void broadcast(Entity puppet, boolean flipped) {
        if (!(puppet.level() instanceof ServerLevel level)) {
            return;
        }
        for (ServerPlayer viewer : level.players()) {
            ServerPlayNetworking.send(viewer, new GravityFlipS2CPacket(puppet.getUUID(), flipped));
        }
    }

    public static void clearAll() {
        for (Entry entry : PUPPETS.values()) {
            if (entry.flipped()) {
                broadcast(entry.puppet(), false);
            }
        }
        PUPPETS.clear();
    }
}
