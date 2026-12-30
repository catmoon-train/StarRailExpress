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

package io.wifi.starrailexpress.game.roles;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.InstinctType;
import io.wifi.starrailexpress.api.NormalRole;
import io.wifi.starrailexpress.api.RoleTeam;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.game.modes.funny.wheelchair_war.WheelchairEngineerRole;
import org.agmas.noellesroles.game.roles.special.dirt.DirtRole;
import org.agmas.noellesroles.game.roles.special.ghost_loose_end.GhostLooseEnd;
import org.agmas.noellesroles.game.roles.special.super_loose_end.SuperLooseEnd;
import org.agmas.noellesroles.role_data.special.SuperLooseEndRoleData;
import org.agmas.noellesroles.utils.TestRoleHelper;

import java.awt.*;

public class SpecialGameModeRoles {

  /**
   * 躲猫猫寻找者
   */
  public static final SRERole SEEKER = registerRole(
      new SeekerRole(SRE.wifiId("hide_and_seek_seeker"), TMMRoles.KILLER.color(), false, true,
          SRERole.MoodType.NONE,
          -1, true))
      .setCanPickUpRevolver(true).setCanBeRandomedByOtherRoles(false).setDefaultMax(0).setOtherModeRole(true)
      .setExclusiveModes("hide_and_seek");

  /**
   * 自选职业
   */
  public static final SRERole CUSTOM_PENDING = registerRole(
      new NormalRole(SRE.wifiId("custom_pending"), 0x5CFF4A, false, false, SRERole.MoodType.NONE, -1, true),
      "inner.other_gamemode")
      .setCanPickUpRevolver(false).setNeutrals(true).setNeutralForKiller(false)
      .setCanBeRandomedByOtherRoles(false)
      .setDefaultMax(0).setOtherModeRole(true)
      // 特殊中立（职业待定）
      .setSpecialNeutral(true)
      .setExclusiveModes("role_pick", "dark_role_mode", "role_rotation", "role_rotation_single_select",
              "dark_role_rotation", "risky_reroll_rotation", "volunteer", "volunteer_open_select",
              "ban_pick_draft", "pass_the_pack", "white_elephant_draft", "blind_auction_draft",
              "three_random", "five_random");

  /**
   * 职业：超级亡命徒
   * <p>
   * - 击杀获得增益
   * </p>
   */
  public static SRERole SUPER_LOOSE_END = TMMRoles.registerRole(new SuperLooseEnd(
      SRE.xiaoheihandId("super_loose_end"),
      new Color(0xFF77AA).getRGB(),
      false,
      false,
      SRERole.MoodType.NONE,
      -1,
      true))
      .setRoleData(SuperLooseEndRoleData::new)
      .setCanSeeCoin(true)
      .setCanUseInstinctAndNightVision(true)
      .setCanAutoAddMoney(true).setDefaultMax(0).setCanBeRandomedByOtherRoles(false).setOtherModeRole(true)
      .setToggledOnInstinctType(InstinctType.OBSERVER_ROLE_COLOR)
      .setExclusiveModes("evil_war", "ant_war");

  /**
   * 职业：幽灵亡命徒
   * <p>
   * - 以限时隐身作为邪恶战争中的生存时间
   * - 击杀按边际递减延长隐身
   * </p>
   */
  public static final SRERole GHOST_LOOSE_END = TMMRoles.registerRole(new GhostLooseEnd(
      SRE.xiaoheihandId("ghost_loose_end"),
      new Color(0xFF77AB).getRGB(),
      false,
      false,
      SRERole.MoodType.NONE,
      -1,
      true))
      .setCanSeeCoin(true)
      .setCanUseInstinctAndNightVision(true)
      .setCanAutoAddMoney(true)
      .setDefaultMax(0)
      .setCanBeRandomedByOtherRoles(false)
      .setOtherModeRole(true)
      .setToggledOnInstinctType(InstinctType.OBSERVER_ROLE_COLOR)
      .setExclusiveModes("evil_war");

  /**
   * 职业：土块
   * <p>
   * - 轮盘赌模式特殊职业
   * </p>
   */
  public static SRERole DIRT = TMMRoles.registerRole(new DirtRole(
      SRE.xiaoheihandId("dirt_id"),
      new Color(180, 0, 255).getRGB(),
      false,
      false,
      SRERole.MoodType.FAKE,
      Integer.MAX_VALUE,
      true), "inner.other_gamemode")
      .setCanSeeCoin(true)
      .setCanSeeTime(true)
      .setCanUseInstinctAndNightVision(true)
      .setDefaultMax(0)
      .setCanBeRandomedByOtherRoles(false)
      .setNeutrals(true).setOtherModeRole(true)
      .setExclusiveModes("devil_roulette");

  /**
   * 职业：轮椅工程师（仅轮椅大战模式生成）
   */
  public static final SRERole WHEELCHAIR_ENGINEER = TMMRoles.registerRole(new WheelchairEngineerRole(
      SRE.id("wheelchair_engineer")))
      .setCanSeeCoin(true)
      .setCanSeeTime(true)
      .setCanUseInstinctAndNightVision(true)
      .setCanAutoAddMoney(true)
      .setDefaultMax(0)
      .setCanBeRandomedByOtherRoles(false)
      .setNeutrals(true)
      .setOtherModeRole(true)
      .setExclusiveModes("wheelchair_war");

  /** 春节讨伐专属身份，不参与普通职业抽取。 */
  public static final SRERole NIAN_BEAST = nianRole(new NormalRole(SRE.id("nian_beast"),
      0xE74330, RoleTeam.KILLER, SRERole.MoodType.NONE, -1, true)).setCanUseInstinct(true);
  public static final SRERole NIAN_HUNTER = nianRole(new NormalRole(SRE.id("nian_hunter"),
      0xFFC845, RoleTeam.CIVILIAN, SRERole.MoodType.NONE, -1, true));

  public static boolean isNianRole(SRERole role) {
    return role == NIAN_BEAST || role == NIAN_HUNTER;
  }

  private static SRERole nianRole(SRERole role) {
    TestRoleHelper.markAsTestRole(role);
    return registerRole(role).setDefaultMax(0).setOtherModeRole(true).setExclusiveModes("nianshou")
        .setCanBeRandomedByOtherRoles(false).setCanPickUpRevolver(false).setCanUseInstinctAndNightVision(false)
        .setInitialCoinCount(0).setPassiveIncome(false).setCanSeeCoin(false).setCanEarnKillerCoinAwardsFromKills(false);
  }

  public static SRERole registerRole(SRERole role) {
    return TMMRoles.registerRole(role);
  }

  public static SRERole registerRole(SRERole role, String... flags) {
    return TMMRoles.registerRole(role, flags);
  }

  public static void init() {

  }
}
