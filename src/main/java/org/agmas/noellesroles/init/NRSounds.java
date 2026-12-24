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

package org.agmas.noellesroles.init;

import dev.doctor4t.ratatouille.util.registrar.SoundEventRegistrar;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import org.agmas.noellesroles.Noellesroles;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class NRSounds {
    public static final SoundEventRegistrar registrar = new SoundEventRegistrar(Noellesroles.MOD_ID);
    public static final SoundEvent GAMBER_DEATH = registrar.create("noellesroles.gamber_died");
    public static final SoundEvent MUSIC_CLOCK = registrar.create("noellesroles.clock");
    public static final SoundEvent LUNA_TIME_CLOCK = registrar.create("noellesroles.luna_time_clock");
    public static final SoundEvent GONGXI_FACAI = registrar.create("noellesroles.gongxifacai");
    public static final SoundEvent TO_BE_CONTINUED = registrar.create("noellesroles.to_be_continued");
    public static final SoundEvent HARPY_WELCOME = registrar.create("noellesroles.harpy_welcome");
    public static final SoundEvent WIND = registrar.create("noellesroles.wind");
    public static final SoundEvent JESTER_AMBIENT = registrar.create("noellesroles.jester");
    public static final SoundEvent NYAN_CAT = registrar.create("noellesroles.nyan_cat");

    public static final SoundEvent THMUSIC_UN_OWEN = registrar.create("noellesroles.who_kill_un_owen");
    public static final SoundEvent TIME_STOP = registrar.create("noellesroles.time_stop");
    public static final SoundEvent DIO_SPAWN = registrar.create("noellesroles.dio_spawn");
    public static final SoundEvent TIME_START = registrar.create("noellesroles.time_start");
    public static final SoundEvent PARTY_SKILL = registrar.create("noellesroles.party_skill");
    // public static final SoundEvent ITEM_SYRINGE_STAB =
    // registrar.create("item.syringe.stab");
    public static final SoundEvent SHOTGUN_FIRE = registrar.create("noellesroles.shotgun_fire");
    public static final SoundEvent SHORT_CIRCUIT = registrar.create("noellesroles.short_circuit");
    public static final SoundEvent SHOTGUNU_COCK = registrar.create("noellesroles.shotgun_cock");

    // 疫使相关音效
    public static final SoundEvent INFECTED_COUGH = registrar.create("noellesroles.cough");
    public static final SoundEvent INFECTED_INFECT = registrar.create("noellesroles.infect");
    public static final SoundEvent BEEP = registrar.create("noellesroles.role_mine_beep");
    public static final SoundEvent SYRINGE_STAB = registrar.create("noellesroles.syringe_stab");
    public static final SoundEvent C4_BEEP = registrar.create("noellesroles.c4_beep");
    public static final SoundEvent MAFIA = registrar.create("noellesroles.mafia");
    public static final SoundEvent BAKA_BAKA = registrar.create("plush.baka");
    public static final SoundEvent WO_SHI_NAI_LONG = registrar.create("plush.nai_long");
    public static final SoundEvent LEVEL = registrar.create("noellesroles.level");
    public static final SoundEvent SNOW_STORM = registrar.create("noellesroles.winter_storm");
    public static final SoundEvent SAND_STORM = registrar.create("noellesroles.dust_storm");
    public static final SoundEvent BROKEN_ALARM = registrar.create("noellesroles.broken_alarm");
    public static final SoundEvent CIRCUS_BACKGROUND = registrar.create("noellesroles.circus_background");
    public static final SoundEvent A_MENG = registrar.create("noellesroles.a_meng");
    // 黑警时刻登场音效
    public static final SoundEvent FATE = registrar.create("noellesroles.fate");
    // 纵火犯时刻登场音效
    public static final SoundEvent ARSONIST = registrar.create("noellesroles.arsonist");
    // 皮革噶的：疯魔模式神秘追杀音效
    public static final SoundEvent MANHUNT_CHASE = registrar.create("noellesroles.manhunt_chase");
    public static final SoundEvent TOMATO_SPLAT = registrar.create("noellesroles.tomato_splat");
    public static final SoundEvent[] PRIEST_CHANT = new SoundEvent[15];
    public static final SoundEvent PRIEST_CHANTING;
    public static final SoundEvent PRIEST_ENDING;
    static {
        for (int i = 0; i < PRIEST_CHANT.length; i++) {
            PRIEST_CHANT[i] = registrar.create("priest.chant." + String.format("%02d", i));
        }
        PRIEST_CHANTING = registrar.create("priest.chanting");
        PRIEST_ENDING = registrar.create("priest.ending");
    }
    public static final SoundEvent CIRCUS_INDOOR = registrar.create("noellesroles.dasiy_bell");
    public static final SoundEvent FLOWER_OUTDOOR = registrar.create("noellesroles.flower_outdoor");
    public static final SoundEvent MUSIC_INDOOR = registrar.create("noellesroles.music_indoor");
    public static final SoundEvent ODO = registrar.create("noellesroles.odo");

    // 未使用
    public static final SoundEvent MUSIC_SAKURA_MOYU = registrar.create("music.sakura_moyu");
    public static final SoundEvent MUSIC_UNWELCOME_SCHOOL = registrar.create("music.unwelcome_school");
    public static final SoundEvent MUSIC_ZENRIANBANKA = registrar.create("music.zenrianbanka");
    public static final SoundEvent MUSIC_HALLOWEEN = registrar.create("music.halloween_music");

    // 下界合金矛相关音效
    public static final SoundEvent SPEAR_ATTACK = registrar.create("noellesroles.spear_attack");
    public static final SoundEvent SPEAR_HIT = registrar.create("noellesroles.spear_hit");
    public static final SoundEvent SPEAR_USE = registrar.create("noellesroles.spear_use");
    public static final SoundEvent SPEAR_LUNGE = registrar.create("noellesroles.spear_lunge");

    // 武士刀格挡音效（随机二选一）
    public static final SoundEvent KATANA_PARRY_1 = registrar.create("noellesroles.sword_parry_1");
    public static final SoundEvent KATANA_PARRY_2 = registrar.create("noellesroles.sword_parry_2");

    public static final SoundEvent ROLES_LAODA_SEE_YOU_AGAIN = registrar.create("roles.see_you_again");
    public static final SoundEvent ROLES_FURANDORU_FINAL = registrar.create("roles.furandoru.final");
    public static final SoundEvent ROLES_REMILIA = registrar.create("roles.remilia");

    // 逐日者终末追逐音乐 / 音响曲目「心情」/ 命令方块事件环境音效
    public static final SoundEvent DAYWALKER = registrar.create("noellesroles.daywalker");
    public static final SoundEvent MOOD = registrar.create("noellesroles.mood");
    public static final SoundEvent COMMAND_BLOCK = registrar.create("noellesroles.command_block");
    public static final SoundEvent COMMAND_BLOCK_2 = registrar.create("noellesroles.command_block_2");
    public static final SoundEvent COMMAND_BLOCK_3 = registrar.create("noellesroles.command_block_3");


    // ==================== 常量定义 ====================
    public static final SoundEvent MUSIC_DISC_LAVA_CHICKEN_CUT = registrar.create("music_disc.lava_chicken_cut");
    public static final SoundEvent MUSIC_DISC_CREATOR_CUT = registrar.create("music_disc.creator_cut");
    public static final SoundEvent MUSIC_DISC_BROKEN_MOON = registrar.create("music_disc.broken_moon");
    public static final SoundEvent MUSIC_DISC_PIGSTEP_CUT = registrar.create("music_disc.pigstep_cut");
    public static final SoundEvent MUSIC_DISC_LUPINUS = registrar.create("music_disc.lupinus");

    // 导演开幕时刻主题曲 / 音响曲目「导演」
    public static final SoundEvent MUSIC_DIRECTOR = registrar.create("noellesroles.director");

    // ==================== 新宿决战音效 ====================
    // 音频资源位于前置资源库 SRELib（assets/noellesroles/sounds/shinjuku），事件名与其 sounds.json 对应
    private static final Map<String, SoundEvent> SHINJUKU_SOUNDS = new LinkedHashMap<>();

    /** 登记一条新宿决战音效，并按短名（swing / impact / cut ...）建立索引。 */
    private static SoundEvent shinjuku(String key) {
        SoundEvent event = registrar.create("shinjuku." + key);
        SHINJUKU_SOUNDS.put(key, event);
        return event;
    }

    public static final SoundEvent SHINJUKU_LEAF = shinjuku("leaf");
    public static final SoundEvent SHINJUKU_IMPACT = shinjuku("impact");
    public static final SoundEvent SHINJUKU_SWING = shinjuku("swing");
    public static final SoundEvent SHINJUKU_RUSH = shinjuku("rush");
    public static final SoundEvent SHINJUKU_HEAVY = shinjuku("heavy");
    public static final SoundEvent SHINJUKU_GUARD = shinjuku("guard");
    public static final SoundEvent SHINJUKU_BLACK = shinjuku("black");
    public static final SoundEvent SHINJUKU_CLEAVE = shinjuku("cleave");
    public static final SoundEvent SHINJUKU_WORLD = shinjuku("world");
    public static final SoundEvent SHINJUKU_FIRE = shinjuku("fire");
    public static final SoundEvent SHINJUKU_BLUE = shinjuku("blue");
    public static final SoundEvent SHINJUKU_RED = shinjuku("red");
    public static final SoundEvent SHINJUKU_BURST = shinjuku("burst");
    public static final SoundEvent SHINJUKU_FALL = shinjuku("fall");
    public static final SoundEvent SHINJUKU_CUT = shinjuku("cut");
    public static final SoundEvent SHINJUKU_SHRINE = shinjuku("shrine");
    public static final SoundEvent SHINJUKU_VOID = shinjuku("void");
    public static final SoundEvent SHINJUKU_FRACTURE = shinjuku("fracture");
    public static final SoundEvent SHINJUKU_PURPLE = shinjuku("purple");

    /** 按短名取新宿决战音效；未登记的音效返回 null，调用方直接跳过播放。 */
    public static SoundEvent shinjukuSound(String key) {
        return SHINJUKU_SOUNDS.get(key);
    }

    // ==================== 载具音效 ====================
    // 音频资源位于前置资源库 SRELib，名称与 vehicle.* 事件一一对应
    private static final List<String> VEHICLE_SOUND_NAMES = List.of(
            "engine", "start", "stop", "door_open", "door_close", "siren", "horn", "pump", "brake", "crash",
            "rotor", "diesel", "kart", "gravel", "rotor_start", "air_brake", "truck_horn", "boost", "jump", "land",
            "puncture", "indicator", "patrol_engine", "jeep_engine", "van_engine", "bus_engine", "tank_engine",
            "aether_engine", "bastion_engine", "gunship_engine", "boat_engine", "motorcycle_engine", "bicycle_chain",
            "bike_bell", "boat_horn", "launcher", "gunship_cannon");
    private static final Map<String, SoundEvent> VEHICLE_SOUNDS = new LinkedHashMap<>();

    static {
        for (String name : VEHICLE_SOUND_NAMES) {
            VEHICLE_SOUNDS.put(name, registrar.create("vehicle." + name));
        }
    }

    /** 载具音效名称表（与 {@link #vehicleSound(String)} 接受的名称一致）。 */
    public static List<String> vehicleSoundNames() {
        return VEHICLE_SOUND_NAMES;
    }

    /** 按名称取载具音效（engine / start / siren ...）。 */
    public static SoundEvent vehicleSound(String name) {
        return VEHICLE_SOUNDS.get(name);
    }

    // ==================== 万圣节环境音乐 ====================
    // 音频资源位于前置资源库 SRELib（assets/halloween）
    public static final ResourceLocation HALLOWEEN_TOWN_MUSIC_ID =
            ResourceLocation.fromNamespaceAndPath("halloween", "music.town");
    public static final SoundEvent HALLOWEEN_TOWN_MUSIC =
            SoundEvent.createVariableRangeEvent(HALLOWEEN_TOWN_MUSIC_ID);

    // ==================== 资源库与外部命名空间音效 ====================
    private static final Map<ResourceLocation, SoundEvent> DYNAMIC_SOUNDS = new ConcurrentHashMap<>();

    /**
     * 取得（必要时创建）指定资源位置的音效事件。
     * <p>用于命名空间不是 noellesroles、或音效 id 由配置/玩家数据决定的音效
     * （breach 战地音效、外部唱片、场景环境音、自定义玩偶音效等）。</p>
     */
    public static SoundEvent of(ResourceLocation id) {
        return DYNAMIC_SOUNDS.computeIfAbsent(id, SoundEvent::createVariableRangeEvent);
    }

    /** {@link #of(ResourceLocation)} 的「命名空间 + 路径」简写。 */
    public static SoundEvent of(String namespace, String name) {
        return of(ResourceLocation.fromNamespaceAndPath(namespace, name));
    }

    public static void initialize() {
        registrar.registerEntries();
        // 万圣节背景音乐使用 halloween 命名空间，不在 registrar 的命名空间内，单独登记
        Registry.register(BuiltInRegistries.SOUND_EVENT, HALLOWEEN_TOWN_MUSIC_ID, HALLOWEEN_TOWN_MUSIC);
    }
}
