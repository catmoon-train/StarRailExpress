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

package io.wifi.starrailexpress.api;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.game.modes.SREMurderGameMode;
import io.wifi.starrailexpress.game.modes.SRERoleAssignDebugGameMode;
import io.wifi.starrailexpress.game.modes.WTLooseEndsGameMode;
import io.wifi.starrailexpress.game.modes.funny.*;
import io.wifi.starrailexpress.game.modes.funny.mob.SREMobRiotGameMode;
import io.wifi.starrailexpress.game.modes.funny.nianshou.SRENianShouGameMode;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.game.modes.ChairWheelRaceGame;
import org.agmas.noellesroles.game.modes.fourthroom.game.FourthRoomGameMode;
import io.wifi.starrailexpress.game.modes.funny.wheelchair_war.SREWheelchairWarGameMode;

import java.util.HashMap;

public class SREGameModes {
    public static final HashMap<ResourceLocation, GameMode> GAME_MODES = new HashMap<>();

    // Debug mode
    public static final ResourceLocation DEBUG_ID = SRE.shortId("debug");

    // Modified from Harpymodloader
    public static final ResourceLocation MURDER_ID = SRE.shortId("murder");

    // Wathe Original Mode
    public static final ResourceLocation LOOSE_ENDS_ID = SRE.watheId("loose_ends");

    // Author: wifi_left
    public static final ResourceLocation GAMBLER_MODE_ID = SRE.wifiId("gambler");
    public static final ResourceLocation CUSTOM_SELECTED_MODE_ID = SRE.wifiId("role_pick");
    public static final ResourceLocation LOVERS_MODE_ID = SRE.wifiId("lover");
    public static final ResourceLocation REFUGEE_MODE_ID = SRE.wifiId("refugee");
    public static final ResourceLocation REFUGEE_LOVER_MODE_ID = SRE.wifiId("refugee_lover");
    public static final ResourceLocation HIDE_AND_SEEK_MODE_ID = SRE.wifiId("hide_and_seek");
    public static final ResourceLocation TNT_TAG_MODE_ID = SRE.wifiId("tnt_tag");
    public static final ResourceLocation VOLUNTEER_MODE_ID = SRE.wifiId("volunteer");

    // Author: canyuesama (catmoon233)
    public static final ResourceLocation FOURTH_ROOM_ID = SRE.canyueId("fourth_room");
    public static final ResourceLocation MOB_RIOT_MODE_ID = SRE.canyueId("mob_riot");
    public static final ResourceLocation DOOR_MODE_ID = SRE.canyueId("door_mode");
    public static final ResourceLocation WHEELCHAIR_WAR_MODE_ID = SRE.id("wheelchair_war");
    public static final ResourceLocation NIANSHOU_MODE_ID = SRE.id("nianshou");

    // Author: xiao_hei_hand
    public static final ResourceLocation ANT_WAR_MODE_ID = SRE.xiaoheihandId("ant_war");
    public static final ResourceLocation SNIPER_RIFLE_ID = SRE.xiaoheihandId("sniper_war");
    public static final ResourceLocation EVIL_WAR_MODE_ID = SRE.xiaoheihandId("evil_war");
    public static final ResourceLocation DEVIL_ROULETTE_ID = SRE.xiaoheihandId("devil_roulette");
    public static final ResourceLocation THIEF_MODE_ID = SRE.xiaoheihandId("thief_mode");
    public static final ResourceLocation DARK_ROLE_MODE_ID = SRE.xiaoheihandId("dark_role_mode");

    // Role Rotation Mode (haiman)
    public static final ResourceLocation ROLE_ROTATION_MODE_ID = SRE.haimanId("role_rotation");

    // Dark Role Rotation Mode (canyuesama): hides picked roles in left player list
    public static final ResourceLocation DARK_ROLE_ROTATION_MODE_ID = SRE.canyueId("dark_role_rotation");
    public static final ResourceLocation BAN_PICK_DRAFT_MODE_ID = SRE.canyueId("ban_pick_draft");
    public static final ResourceLocation PASS_THE_PACK_MODE_ID = SRE.canyueId("pass_the_pack");
    public static final ResourceLocation WHITE_ELEPHANT_MODE_ID = SRE.canyueId("white_elephant_draft");
    public static final ResourceLocation BLIND_AUCTION_MODE_ID = SRE.canyueId("blind_auction_draft");
    public static final ResourceLocation DUAL_POCKET_MODE_ID = SRE.canyueId("dual_pocket");
    public static final ResourceLocation RISKY_REROLL_ROTATION_MODE_ID = SRE.canyueId("risky_reroll_rotation");

    // Role Rotation Single Select Mode (haiman)
    public static final ResourceLocation ROLE_ROTATION_SINGLE_SELECT_MODE_ID = SRE
            .haimanId("role_rotation_single_select");

    // Class Change Mode (haiman)
    public static final ResourceLocation CLASS_CHANGE_MODE_ID = SRE.haimanId("class_change");

    // Volunteer Open Select Mode (haiman)
    public static final ResourceLocation VOLUNTEER_OPEN_SELECT_MODE_ID = SRE.haimanId("volunteer_open_select");

    // Three Way War Mode (haiman)
    public static final ResourceLocation THREE_WAY_WAR_MODE_ID = SRE.haimanId("three_way_war");

    // 三项随机模式 (haiman)：阳光志愿 / 职业轮选 / 志愿海选
    public static final ResourceLocation THREE_RANDOM_MODE_ID = SRE.haimanId("three_random");

    // 五项随机模式 (haiman)：谋杀 / 职业轮选 / 志愿海选 / 志愿 / 阳光自选
    public static final ResourceLocation FIVE_RANDOM_MODE_ID = SRE.haimanId("five_random");

    // Tradition Mode (sre)
    public static final ResourceLocation TRADITION_MODE_ID = SRE.shortId("tradition");

    // Discovery Mode (sre)
    public static final ResourceLocation DISCOVERY_MODE_ID = SRE.shortId("discovery");

    // Modified from Harpymodloader
    public static final GameMode MURDER = registerGameMode(new SREMurderGameMode(MURDER_ID));
    // Modified from Harpymodloader
    public static final GameMode DEBUG = registerGameMode(new SRERoleAssignDebugGameMode(DEBUG_ID));

    // Wathe Original Mode
    public static final GameMode LOOSE_ENDS = registerGameMode(new WTLooseEndsGameMode(LOOSE_ENDS_ID));

    // written by wifi
    public static final GameMode GAMBLER_MODE = registerGameMode(new SREGamblerGameMode(GAMBLER_MODE_ID));
    public static final GameMode CUSTOM_SELECTED_MODE = registerGameMode(
            new SRECustomRoleGameMode(CUSTOM_SELECTED_MODE_ID));
    public static final GameMode LOVERS_MODE = registerGameMode(new SRELoverGameMode(LOVERS_MODE_ID));
    public static final GameMode REFUGEE_MODE = registerGameMode(new SRERefugeeGameMode(REFUGEE_MODE_ID));
    public static final GameMode REFUGEE_LOVER_MODE = registerGameMode(
            new SRERefugeeLoversGameMode(REFUGEE_LOVER_MODE_ID));
    public static final GameMode HIDE_AND_SEEK_MODE = registerGameMode(
            new SREHideAndSeekGameMode(HIDE_AND_SEEK_MODE_ID));
    public static final GameMode TNT_TAG_MODE = registerGameMode(new SRETNTTagGameMode(TNT_TAG_MODE_ID));
    public static final GameMode VOLUNTEER_MODE = registerGameMode(new SREVolunteerGameMode(VOLUNTEER_MODE_ID));
    //
    // written by canyuesama
    public static final GameMode FOURTH_ROOM = registerGameMode(new FourthRoomGameMode(FOURTH_ROOM_ID));
    public static final GameMode WHEELCHAR_GAME_MODE = registerGameMode(new ChairWheelRaceGame());
    public static final GameMode WHEELCHAIR_WAR_MODE = registerGameMode(new SREWheelchairWarGameMode(WHEELCHAIR_WAR_MODE_ID));
    public static final GameMode NIANSHOU_MODE = registerGameMode(new SRENianShouGameMode(NIANSHOU_MODE_ID));
    public static final GameMode MOB_RIOT_MODE = registerGameMode(new SREMobRiotGameMode(MOB_RIOT_MODE_ID));
    public static final GameMode DOOR_MODE = registerGameMode(
            new io.wifi.starrailexpress.game.modes.doors.SREDoorGameMode(DOOR_MODE_ID));

    // written by xiao_hei_hand
    public static final GameMode ANT_WAR_MODE = registerGameMode(new SREAntWarGameMode(ANT_WAR_MODE_ID));
    public static final GameMode SNIPER_RIFLE_MODE = registerGameMode(new SRESniperRifleGameMode(SNIPER_RIFLE_ID));
    public static final GameMode EVIL_WAR_MODE = registerGameMode(new SREEvilWarGameMode(EVIL_WAR_MODE_ID));
    public static final GameMode DEVIL_ROULETTE_MODE = registerGameMode(
            new SREDevilRouletteGameMode(DEVIL_ROULETTE_ID));

    public static final GameMode THIEF_MODE = registerGameMode(new SREThiefWarGameMode(THIEF_MODE_ID));
    public static final GameMode DARK_ROLE_PICK = registerGameMode(new SREDarkRoleGameMode(DARK_ROLE_MODE_ID));

    // Role Rotation Mode
    public static final GameMode ROLE_ROTATION_MODE = registerGameMode(
            new SRERoleRotationGameMode(ROLE_ROTATION_MODE_ID));

    // Dark Role Rotation Mode
    public static final GameMode DARK_ROLE_ROTATION_MODE = registerGameMode(
            new SRERoleRotationGameMode(DARK_ROLE_ROTATION_MODE_ID, true));

    public static final GameMode BAN_PICK_DRAFT_MODE = registerGameMode(
            new SREBanPickDraftGameMode(BAN_PICK_DRAFT_MODE_ID));
    public static final GameMode PASS_THE_PACK_MODE = registerGameMode(
            new SREPassThePackGameMode(PASS_THE_PACK_MODE_ID));
    public static final GameMode WHITE_ELEPHANT_MODE = registerGameMode(
            new SREWhiteElephantGameMode(WHITE_ELEPHANT_MODE_ID));
    public static final GameMode BLIND_AUCTION_MODE = registerGameMode(
            new SREBlindAuctionGameMode(BLIND_AUCTION_MODE_ID));
    public static final GameMode DUAL_POCKET_MODE = registerGameMode(
            new SREDualPocketGameMode(DUAL_POCKET_MODE_ID));
    public static final GameMode RISKY_REROLL_ROTATION_MODE = registerGameMode(
            new SRERoleRotationGameMode(RISKY_REROLL_ROTATION_MODE_ID, false, true));

    // Role Rotation Single Select Mode
    public static final GameMode ROLE_ROTATION_SINGLE_SELECT_MODE = registerGameMode(
            new SRERoleRotationSingleSelectGameMode(ROLE_ROTATION_SINGLE_SELECT_MODE_ID));

    // Class Change Mode (haiman)
    public static final GameMode CLASS_CHANGE_MODE = registerGameMode(
            new SREClassChangeGameMode(CLASS_CHANGE_MODE_ID));

    // Volunteer Open Select Mode (haiman)
    public static final GameMode VOLUNTEER_OPEN_SELECT_MODE = registerGameMode(
            new SREVolunteerOpenSelectGameMode(VOLUNTEER_OPEN_SELECT_MODE_ID));

    // Three Way War Mode (haiman)
    public static final GameMode THREE_WAY_WAR_MODE = registerGameMode(
            new SREThreeWayWarGameMode(THREE_WAY_WAR_MODE_ID));

    // Tradition Mode (sre)
    public static final GameMode TRADITION_MODE = registerGameMode(new SRETraditionGameMode(TRADITION_MODE_ID));

    // Discovery Mode (sre)
    public static final GameMode DISCOVERY_MODE = registerGameMode(new SREDiscoveryGameMode(DISCOVERY_MODE_ID));

    // 三项随机模式 (haiman)：发车时从三个模式中随机抽一个
    public static final GameMode THREE_RANDOM_MODE = registerGameMode(new SRERandomGameMode(
            THREE_RANDOM_MODE_ID, VOLUNTEER_MODE, ROLE_ROTATION_MODE, VOLUNTEER_OPEN_SELECT_MODE));

    // 五项随机模式 (haiman)：发车时从五个模式中随机抽一个
    public static final GameMode FIVE_RANDOM_MODE = registerGameMode(new SRERandomGameMode(
            FIVE_RANDOM_MODE_ID, MURDER, ROLE_ROTATION_MODE, VOLUNTEER_OPEN_SELECT_MODE,
            VOLUNTEER_MODE, CUSTOM_SELECTED_MODE));

    // register
    public static GameMode registerGameMode(GameMode gameMode) {
        GAME_MODES.put(gameMode.identifier, gameMode);
        return gameMode;
    }
}
