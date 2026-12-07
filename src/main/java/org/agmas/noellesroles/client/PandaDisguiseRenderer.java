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

package org.agmas.noellesroles.client;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Panda;
import org.agmas.noellesroles.game.roles.neutral.panda.PandaState;

/**
 * 黑白熊猫形态的伪装渲染器：把玩家渲染成熊猫。
 *
 * <p>与 {@link LeatherPigDisguiseRenderer} 同一套路——每个伪装玩家持有一只「不入世界」的客户端熊猫实体，
 * 逐帧复制玩家位置与姿态后交给熊猫渲染器绘制。不入世界就不会被换图清场、区块卸载清掉，
 * 也不会出现「缓存里留着失效引用导致熊猫再也不出现」的问题。
 */
public class PandaDisguiseRenderer {
    private static final Map<UUID, Panda> PANDAS = new HashMap<>();

    public static boolean shouldDisguise(AbstractClientPlayer player) {
        return PandaState.isPanda(player);
    }

    public static boolean render(AbstractClientPlayer player, float yaw, float tickDelta, PoseStack poseStack,
            MultiBufferSource bufferSource, int packedLight) {
        if (player.isSpectator()) {
            return false;
        }
        Panda panda = getPanda(player);
        if (panda == null) {
            return false;
        }
        // 逐帧复制本体的位置、朝向与行走动画
        panda.setPos(player.getX(), player.getY(), player.getZ());
        panda.xo = player.xo;
        panda.yo = player.yo;
        panda.zo = player.zo;
        panda.setYRot(player.getYRot());
        panda.setXRot(player.getXRot());
        panda.yRotO = player.yRotO;
        panda.xRotO = player.xRotO;
        panda.setYHeadRot(player.getYHeadRot());
        panda.yHeadRotO = player.yHeadRotO;
        panda.setYBodyRot(player.yBodyRot);
        panda.yBodyRotO = player.yBodyRotO;
        panda.walkAnimation.position = player.walkAnimation.position;
        panda.walkAnimation.speedOld = player.walkAnimation.speedOld;
        panda.walkAnimation.speed = player.walkAnimation.speed;
        // 吃竹子：原版 PandaModel#setupAnim 只在 sitAmount > 0 时绘制进食姿势，
        // 而 sitAmount / EAT_COUNTER 由 Panda#tick 推进；只 eat(true) 不会有任何表现。
        boolean eating = PandaState.isEating(player);
        if (panda.isEating() != eating) {
            panda.eat(eating);
        }
        if (panda.isSitting() != eating) {
            panda.sit(eating);
        }
        // 熊猫不入世界，Level 不会替它推进 tick；按玩家 tick 补一次，让坐姿插值、
        // 进食计数与吃竹子粒子/音效按原版节奏推进（渲染帧率不影响动画速度）。
        if (panda.tickCount != player.tickCount) {
            panda.tickCount = player.tickCount;
            panda.tick();
        }
        panda.setDeltaMovement(0.0, 0.0, 0.0);
        // 刻意不复制玩家的隐身状态：黑白形态常带隐身（用来隐藏药水气泡），
        // 熊猫本体必须照常显示，否则伪装直接消失。
        panda.setCustomName(null);
        panda.setCustomNameVisible(false);

        EntityRenderer<? super Panda> renderer = Minecraft.getInstance()
                .getEntityRenderDispatcher().getRenderer(panda);
        if (renderer == null) {
            return false;
        }
        // 体型缩放：真黑白熊 1.0、小黑白熊 0.4（缩小 60%，服务端 SCALE 属性同步）、吃竹子 2.0。
        // 熊猫是客户端自建实体，不受玩家 SCALE 属性自动影响，这里手动套到 poseStack 上。
        float scale = player.getScale();
        poseStack.pushPose();
        try {
            if (Math.abs(scale - 1.0F) > 1.0E-3F) {
                poseStack.scale(scale, scale, scale);
            }
            renderer.render(panda, yaw, tickDelta, poseStack, bufferSource, packedLight);
        } finally {
            poseStack.popPose();
        }
        return true;
    }

    private static Panda getPanda(AbstractClientPlayer player) {
        Panda panda = PANDAS.get(player.getUUID());
        if (panda == null || panda.level() != player.level()) {
            panda = EntityType.PANDA.create(player.level());
            if (panda != null) {
                panda.setNoAi(true);
                PANDAS.put(player.getUUID(), panda);
            }
        }
        return panda;
    }

    /** 伪装结束时丢弃缓存的客户端熊猫（实体从未入世界，无需 removeEntity）。 */
    public static void discard(UUID playerId) {
        PANDAS.remove(playerId);
    }

    public static void clear() {
        PANDAS.clear();
    }
}
