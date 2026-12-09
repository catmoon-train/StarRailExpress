package org.agmas.noellesroles.game.roles.killer.ma_chen_xu;

import io.wifi.starrailexpress.api.NormalRole;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.content.item.GhostArtItem;

/** 布袋鬼专属物品及死亡清理，不修改通用SRERole。 */
public final class SackGhostRole extends NormalRole {
    public SackGhostRole() {
        super(Noellesroles.id("ma_chen_xu"), 0x4B0082, false, true, MoodType.FAKE, Integer.MAX_VALUE, true);
    }

    /**
     * 诡物允许走原版丢弃流程：由 {@code GhostArtDropMixin} 销毁掉落物并结清令牌，
     * 原版同时把物品从背包移除，四件持有名额随之释放。
     *
     * <p>这里不能在客户端把数量清零并拒绝丢弃，否则服务端仍保留该物品，
     * 表现为诡物看似丢出却一直提示已达四件上限。</p>
     */
    @Override public InteractionResult onDropItem(Player player, ItemStack stack) {
        if (stack.getItem() instanceof GhostArtItem) return InteractionResult.SUCCESS;
        return super.onDropItem(player, stack);
    }

    @Override public void onDeath(Player victim, boolean spawnBody, Player killer,
            net.minecraft.resources.ResourceLocation reason, boolean forceDeath) {
        var data = SackGhostItems.data(victim);
        if (data != null) data.clear();
    }
}
