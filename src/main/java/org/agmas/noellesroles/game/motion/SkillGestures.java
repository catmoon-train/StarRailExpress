package org.agmas.noellesroles.game.motion;

import static org.agmas.noellesroles.game.motion.Gesture.*;

/** 按实际执行的技能而非当前选中槽匹配；同一职业的多个动作以及借用身份各自独立。 */
public final class SkillGestures {
    private SkillGestures() {}

    /** 仅在统一入口确认成功后查询。空值表示已有专用表现、非施法，或在更晚的业务成功点播放。 */
    public static Gesture skill(String id, boolean modeSwitch, boolean targeted) {
        if (modeSwitch || id.endsWith("_pose_stand") || id.endsWith("_pose_prone")) return null;
        if (id.startsWith("bio_human_identity_") || id.startsWith("bio_ghost_hunter_identity_")) {
            return legacy(id.substring(id.indexOf("_identity_") + "_identity_".length()));
        }
        return switch (id) {
            // 旧专属演出、面板、频道及选择器不加第二层动作。
            case "him_void_blink", "sukuna_domain", "gojo_domain", "commander_switch_channel", "bee_channel",
                    "rival_blades_choose_faction", "roulette_devil_duel", "error404_terminal", "super_loose_end_shift",
                    "imitator_ability", "priest_open_chant", "mushroom_scholar_cultivate", "mystia",
                    "mushroom_scholar_essence", "alchemist_craft", "bomber_buy_bomb", "clockmaker_use_skill",
                    "dio_timestop", "super_loose_end_ability", "lender_request", "swapper_front_swap",
                    "spirit_walker_soul_out", "return_vigilante_rebirth", "return_vigilante_possess",
                    "conductor_door_warp", "mortician_bodymaker_ability", "shadow_falcon_remove_jetpack",
                    "blood_feudist_toggle" -> null;
            case "noisemaker_ability", "wind_yaose_volume", "echo_listener_sonic_wave", "wraith_wail" -> SHOUT;
            case "jade_general_kick" -> FLYING_KICK;
            case "leon_kick" -> FRONT_KICK;
            case "assault_trooper_charge", "veteran_dash", "komachi_rush", "fat_fish_tail_dash", "wraith_assault",
                    "tartaglia", "christmas_reindeer_dash", "odm_scout_gas_surge", "bio_strain_tempest" -> DASH;
            case "dragon_vault", "cockroach_pounce", "shadow_falcon_predation", "bio_predator_leap",
                    "bio_terminator_leap", "bio_strain_skitter" -> LEAP;
            case "rival_blades_dodge", "christmas_goblin_escape", "cockroach_cowardice" -> DODGE;
            case "athlete_sprint", "striker_positioning" -> SPRINT;
            case "swordsman_quxue", "silent_killer/kill", "dragon_claw", "metal_monster_lethal" -> SLASH;
            case "rival_blades_heavy", "bio_strain_warden", "lao_da" -> SLAM;
            case "agent47_stun", "civil_police_arrest", "infected_infect", "bee_family_poison" -> STUN;
            case "ninja_block", "watcher_stance", "niaoshoushou_cover", "bio_strain_bastion" -> GUARD;
            case "fighter_iron_body", "metal_monster_roll", "salted_fish_sunbathe", "creeper_ignite",
                    "star_gatherer_enhance", "bio_shield_overload", "bio_strain_husk" -> BRACE;
            case "snow_golem_push_snowball", "echo_shove", "pelican_release", "civil_police_release" -> SHOVE;
            case "komachi_pull", "mustard_recall", "star_gatherer_gravity", "lin_family_collector", "bio_strain_leech" -> PULL;
            case "bio_acid_cast", "bio_terminator_acid", "paper_doll_turn", "yukari/break", "utsuho" -> THROW;
            case "aya_steal", "entity_303_steal", "agent47_steal", "thief_ability", "warlock_steal",
                    "chino_head_ride_release", "silent_killer/all_money", "koakuma" -> GRAB;
            case "pelican_eat", "yuyuko/eat_body", "yuyuko/eat_player", "monokuma_eat_bamboo" -> DEVOUR;
            case "amon_plant_seed", "cuckoo_place_egg", "spellbreaker_totem", "chef_place_tray", "yukari/place",
                    "trapper_ability", "paper_doll_arm", "cockroach_egg", "delayer_anchor", "roulette_devil_seed" -> PLANT;
            case "builder_ability", "steve_build", "lin_family_machine", "chalk_master_unlock", "sack_ghost_draw",
                    "cleaner_cleanup", "central_control_dynamic_module" -> BUILD;
            case "dream_brew" -> BREW;
            case "lin_family_generosity", "star_gatherer_alms", "nian_shou_red_packet", "nitori_exchange",
                    "echo_trade", "accountant_ability", "lead_actor_meet", "return_traveler_ability" -> OFFER;
            case "voice_changer_mark", "mamizou_select", "bee_queen/mark", "pendulum_mark", "yukari/pos1",
                    "yukari/pos2", "stringer_mark", "entity_null_redact", "clone_doctor_copy", "leader_recruit" -> MARK;
            case "central_control_infrared_scanner", "youlu_freecam", "glitch_robot_glasses", "shikieiki",
                    "doomed_sinner_revelation", "director_conceive", "bio_strain_seer" -> SCAN;
            case "undead_lord_command", "planner_recommend", "director_rehearse", "director_opening", "decree_mage_cast",
                    "rival_blades_jiao_zheng", "net_cop_swap_hands", "boom_maniac_swap_hands",
                    "diver_remove_gear", "attendant_light", "candle_shade_light", "duck_sabotage" -> SIGNAL;
            case "medium_seance", "anatman_for_him", "asatya_for_him", "anatman_self_sacrifice", "asatya_self_sacrifice",
                    "pooler_praise", "sack_ghost_realm", "kotiya_sanae", "zhang_angel_merge_electricity" -> CHANT;
            case "fat_fish_song", "superstar_spotlight", "voice_changer_apply" -> SING;
            case "watchman_ring_bell", "christmas_santa_chime", "pendulum_clock" -> BELL;
            case "ghost_invisibility", "phantom_invisibility", "candlebearer_invisibility", "fog_guest_hide",
                    "nature_spirit_camouflage", "him_vanish", "embalmer_masquerade", "embalmer_palette", "bio_strain_shade",
                    "hata_no_kokoro/sorrow", "entity_null_self_erase" -> VEIL;
            case "recaller_recall", "rift_walker_enter", "farlands_swap", "error404_dimension", "doomed_sinner_reboot",
                    "konpaku_youmu/leave", "asatya_soul_return", "anatman_soul_return" -> WARP;
            case "reimu_flying", "fog_guest_rise", "rabbit_wansui/self", "hata_no_kokoro/joy" -> RISE;
            case "suika_big", "suika_small", "tomato_head_transform", "scatterer_reform", "dreadlord_form",
                    "wraith_manifest", "roulette_devil_manifest", "pumpkin_spirit_bat", "bio_awaken_hunter",
                    "amon_usurp", "phantom_spirit_possess" -> TRANSFORM;
            case "morphling_dummy", "undead_lord_summon", "dragon_summon", "scatterer_echo", "konpaku_youmu",
                    "pooler_aquarium", "pooler_moon" -> SUMMON;
            case "zhang_angel_lightning", "silver_wing_emp", "white_eyes_flash", "hata_no_kokoro/anger" -> LIGHTNING;
            case "maid_sakuya_timestop", "jojo_timestop", "bio_stasis_field", "bio_hunter_stasis" -> STOP_TIME;
            case "warlock_curse", "kijin_seija_upside_down", "dreadlord_dark", "entity_null_erase",
                    "navigator_lost", "spellbreaker_silence" -> CURSE;
            case "fortuneteller_protect", "bee_queen/improve", "rabbit_wansui/target" -> WARD;
            case "daiyouse", "kokoa", "bio_strain_matron", "hata_no_kokoro/happiness" -> HEAL;
            case "pooler_tide", "sea_king_aoe", "daywalker_release_moments" -> WAVE;
            case "stringer_link" -> STRING;
            case "barbarian_smoke_breath", "eagle_flame_breath", "dragon_flame", "bio_tyrant_surge",
                    "bio_strain_ravager", "leather_pig_frenzy" -> ROAR;
            case "central_control_laser_module", "marisa_magic" -> AIM;
            case "heng_xing_ti", "echo_overload" -> PULSE;
            // 扩展模组和数据包的主动技也能使用相应的基础动作。
            default -> targeted ? MARK : PULSE;
        };
    }

    /** 旧技能、模仿者实际复制的角色以及生化人类身份。未知角色不凭按键猜测释放成功。 */
    public static Gesture legacy(String role) {
        return switch (role) {
            case "noisemaker", "echo_listener", "broadcaster" -> SHOUT;
            case "jade_general" -> FLYING_KICK;
            case "leon" -> FRONT_KICK;
            case "athlete", "striker" -> SPRINT;
            case "veteran", "tartaglia", "wraith_assassin" -> DASH;
            case "phantom", "ghost", "doremy_sweet", "skincrawler" -> VEIL;
            case "hoan_meirin", "pilot" -> RISE;
            case "fighter", "better_vigilante" -> BRACE;
            case "ninja", "guard" -> GUARD;
            case "wizard" -> WARD;
            case "singer", "star" -> SING;
            case "barbarian", "creeper" -> ROAR;
            case "navigator", "spellbreaker", "warlock", "water_ghost", "conspirator" -> CURSE;
            case "dio", "clockmaker" -> STOP_TIME;
            case "zhang_angel" -> LIGHTNING;
            case "agent47" -> STUN;
            case "glitch_robot", "ghost_eye", "stalker", "admirer" -> SCAN;
            case "recaller", "nostalgist", "swapper", "musician_phantom" -> WARP;
            case "alchemist", "cake_maker" -> BREW;
            case "builder", "painter", "bomber" -> BUILD;
            case "accountant", "exampler" -> OFFER;
            case "doctor", "psychologist" -> HEAL;
            case "telegrapher", "monitor", "adventurer" -> MARK;
            case "raven", "shadow_falcon" -> LEAP;
            case "morphling" -> SUMMON;
            case "manipulator", "puppeteer" -> STRING;
            case "the_fool" -> CHANT;
            default -> null;
        };
    }
}
