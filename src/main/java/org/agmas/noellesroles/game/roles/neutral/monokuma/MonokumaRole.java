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

package org.agmas.noellesroles.game.roles.neutral.monokuma;

import io.wifi.starrailexpress.api.CustomWinnerRole;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerPsychoComponent;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.GameUtils.WinStatus;
import io.wifi.starrailexpress.util.TrueFalseResult;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role_data.neutral.MonokumaRoleData;

import java.awt.*;

public class MonokumaRole extends CustomWinnerRole {
  public MonokumaRole() {
    super(ModRoles.MONOKUMA_ID, new Color(128, 128, 128).getRGB(), false, false, MoodType.FAKE, Integer.MAX_VALUE,
        true);
    // 其它职业无需击杀黑白即可完成结算
    setNotCountedInOtherRoleVictory(true);
  }

  @Override
  public ResourceLocation getPsychoSkin(Player player, boolean isSlim) {
    long timeSlot = System.currentTimeMillis() / 3000;
    if (timeSlot % 2 == 0) {
      return Noellesroles.id("textures/entity/custom_psycho/black_psycho.png");
    } else {
      return Noellesroles.id("textures/entity/custom_psycho/white_psycho.png");
    }
  }

  @Override
  public void onKill(Player victim, boolean spawnBody, Player killer, ResourceLocation deathReason) {
    if (killer == null)
      return;
    RoleData.ifPresent(MonokumaRoleData.class, killer, data -> {
      // 试炼（狂暴前奏阶段）期间被黑白杀死的玩家，会被记入黑白熊的"被转化名单"，
      // 等黑白完成试炼变身成黑白熊时，这些被杀玩家也会一并复活并变成黑白熊。
      // 必须先登记当前受害者，再判断是否满足变身条件，否则完成试炼的那一击不会登记进来。
      if (victim instanceof net.minecraft.server.level.ServerPlayer serverVictim) {
        data.registerFrenzyVictim(serverVictim);
      }
      data.onKillPlayer();
    });
    return;
  }

  @Override
  public boolean onPsychoGiveItem(Player player, SREPlayerPsychoComponent comp) {
    // 黑白已经在 onHitTriggered 中给了阴阳剑，不需要再给球棒
    return true;
  }

  @Override
  public Item getPsychoItem() {
    return org.agmas.noellesroles.init.ModItems.YINYANG_SWORD;
  }

  @Override
  public TrueFalseResult onPickUpItem(Player player, ItemStack item) {
    // 黑白熊形态无法捡起任何物品
    var comp = RoleData.getNullable(MonokumaRoleData.class, player);
    if (comp != null && comp.phase == 3) {
      return TrueFalseResult.FALSE; // 禁止捡起所有物品
    }
    return super.onPickUpItem(player, item);
  }

  @Override
  /**
   * 玩家是否获胜。在获胜统计时被调用。
   * 
   * @param player
   * @return
   */
  public boolean didPlayerWin(ServerPlayer player, boolean original, WinStatus winStatus) {
    // 黑白熊：依附最近玩家的阵营获胜
    ServerLevel serverLevel = player.serverLevel();
    SREGameWorldComponent gameComponent = SREGameWorldComponent.KEY.get(serverLevel);
    if (!winStatus.equals(WinStatus.NONE)) {
      MonokumaRoleData comp = RoleData.getNullable(MonokumaRoleData.class, player);
      if (comp == null || comp.phase != 3) {
        // 未变身 → 失败
        return false;
      }

      // 寻找6格内最近的存活玩家（跳过其他黑白，避免黑白互相跟随胜利）
      ServerPlayer nearestPlayer = null;
      double nearestDist = Double.MAX_VALUE;

      for (ServerPlayer p : serverLevel.players()) {
        if (p.getUUID().equals(player.getUUID()))
          continue;
        if (!GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(p))
          continue;
        if (gameComponent.isRole(p, ModRoles.MONOKUMA))
          continue;
        double q = p.distanceToSqr(player);
        if (q < nearestDist) {
          nearestDist = q;
          nearestPlayer = p;
        }
      }

      if (nearestPlayer == null) {
        // 6格内无存活玩家 → 失败
        return false;
      }

      SRERole nearestRole = gameComponent.getRole(nearestPlayer);
      if (nearestRole == null)
        return false;

      if (nearestRole.isInnocent() && winStatus.isInnocentWin()) {
        return true;
      } else if (nearestRole.isKiller() && winStatus.isKillerWin()) {
        // 最近的是杀手 → 黑白熊与坏人一起获胜
        return true;
      }
      return false;
      // 最近的是中立 → 黑白熊失败
      // monokumaResult != null 表示黑白熊成功依附，不修改整体胜负
      // monokumaResult == null 表示黑白熊失败，同样不修改
    }
    return original;
  }

  // @Override
  // public java.util.List<net.minecraft.world.item.ItemStack> getDefaultItems() {
  // return java.util.List.of(
  // new net.minecraft.world.item.ItemStack(TMMItems.REVOLVER)
  // );
  // }

  // @Override
  // public ResourceLocation getDisplayRole(Player player) {
  // // 对所有人（包括自己）显示为义警
  // var comp =
  // org.agmas.noellesroles.role_data.neutral.MonokumaRoleData monokumaComp = RoleData.getNullable(MonokumaRoleData.class, player);
  // if (comp != null && comp.phase <= 2) {
  // return TMMRoles.VIGILANTE.identifier();
  // }
  // return super.getDisplayRole(player);
  // }
}