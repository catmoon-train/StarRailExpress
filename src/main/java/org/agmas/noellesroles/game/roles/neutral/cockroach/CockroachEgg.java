package org.agmas.noellesroles.game.roles.neutral.cockroach;

import com.mojang.math.Transformation;
import io.wifi.starrailexpress.game.GameUtils;
import net.exmo.sre.meeting.MeetingManager;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.role_data.neutral.CockroachRoleData;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** 每个职业实例只保留最新的一枚卵，冷却由统一技能系统管理。 */
public final class CockroachEgg {
    private Display.BlockDisplay shell;
    private Vec3 position;
    private boolean pending;

    public boolean lay(ServerPlayer player) {
        if (pending) return false;
        var level = player.serverLevel();
        var next = new Display.BlockDisplay(EntityType.BLOCK_DISPLAY, level) {
            @Override public boolean shouldBeSaved() { return false; }
        };
        next.setBlockState(Blocks.SNIFFER_EGG.defaultBlockState());
        next.setPos(player.getX(), player.getY(), player.getZ());
        next.setTransformation(new Transformation(new Vector3f(-0.06F, 0, -0.06F), new Quaternionf(),
                new Vector3f(0.12F), new Quaternionf()));
        if (!level.addFreshEntity(next)) return false;
        clear();
        shell = next;
        position = player.position();
        player.displayClientMessage(Component.translatable("message.noellesroles.cockroach.egg_laid"), true);
        return true;
    }

    public boolean pendingRevival() {
        return pending;
    }

    public void onDeath() {
        pending = shell != null;
    }

    /** 等待死亡逻辑完成，其他途径已复活时不再传送或消费卵。 */
    public void tick(ServerPlayer player, CockroachRoleData data) {
        if (!pending || MeetingManager.isActive()) return;
        pending = false;
        if (!player.isSpectator() || shell.level() != player.level()) return;
        GameUtils.revivePlayer(player, position.x, position.y, position.z);
        if (player.isSpectator()) return;
        clear();
        data.resetGrowth(player);
        player.displayClientMessage(Component.translatable("message.noellesroles.cockroach.revived"), true);
    }

    public void clear() {
        if (shell != null) shell.discard();
        shell = null;
        position = null;
        pending = false;
    }
}
