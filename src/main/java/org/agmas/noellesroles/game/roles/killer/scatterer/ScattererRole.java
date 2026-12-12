package org.agmas.noellesroles.game.roles.killer.scatterer;

import io.wifi.starrailexpress.api.NormalRole;
import io.wifi.starrailexpress.cca.SREPlayerPsychoComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import org.agmas.noellesroles.utils.TestRoleHelper;

import java.util.List;

/** 黑影以空手附身，Psycho 不给散相客发放常规武器。 */
public final class ScattererRole extends NormalRole {
    public ScattererRole(ResourceLocation id) {
        super(id, 0x70DCCD, false, true, MoodType.FAKE, Integer.MAX_VALUE, true);
        // 散相客是新加入的职业，标记为测试中职业
        TestRoleHelper.markAsTestRole(this);
    }
    @Override public List<Item> getPsychoSupportedWeapons(Player player) { return List.of(); }
    @Override public boolean onPsychoGiveItem(Player player, SREPlayerPsychoComponent component) { return true; }
    @Override public void onDeath(Player victim, boolean spawnBody, Player killer, ResourceLocation reason, boolean forced) {
        if (victim instanceof net.minecraft.server.level.ServerPlayer server) {
            var data = org.agmas.noellesroles.role_data.killer.ScattererRoleData.get(server);
            if (data != null) data.beforeCorpse(server);
        }
        super.onDeath(victim, spawnBody, killer, reason, forced);
    }
}
