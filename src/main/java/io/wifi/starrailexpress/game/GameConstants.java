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

package io.wifi.starrailexpress.game;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.index.TMMItems;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.init.ModItems;
import pro.fazeclan.river.stupid_express.StupidExpress;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.*;
import java.util.function.Function;

public class GameConstants {
    // Logistics
    public static int FADE_TIME = 40;
    public static int FADE_PAUSE = 20;
    public static int MIN_PLAYER_COUNT = 6;
    public static Function<Long, Integer> PASSIVE_MONEY_TICKER = time -> {
        if (time % getInTicks(0, 10) == 0) {
            return 5;
        }
        return 0;
    };

    public static int getBlackoutCooldownGlobal() {
        return SREConfig.instance().blackoutGlobalCooldown * 20;
    }

    // Blocks
    public static int DOOR_AUTOCLOSE_TIME = getInTicks(0, 5);

    // Items
    public static Map<Item, Integer> ITEM_COOLDOWNS = new HashMap<>();

    /**
     * 初始化游戏常量
     * 在mod初始化时调用
     */
    public static void init() {
        reloadItemCooldowns();
    }

    /**
     * 重新加载物品冷却时间
     * 可以在运行时调用以应用配置更改
     */
    static void reloadItemCooldowns() {
        ITEM_COOLDOWNS.clear();
        ITEM_COOLDOWNS.put(TMMItems.KNIFE, SREConfig.instance().knifeCooldown * 20);
        ITEM_COOLDOWNS.put(ModItems.DESPERADO_KNIFE, SREConfig.instance().knifeCooldown * 20);
        ITEM_COOLDOWNS.put(Items.TRIDENT, 5 * 20);
        ITEM_COOLDOWNS.put(TMMItems.REVOLVER, SREConfig.instance().revolverCooldown * 20);
        ITEM_COOLDOWNS.put(TMMItems.STANDARD_REVOLVER, SREConfig.instance().revolverCooldown * 20);
        ITEM_COOLDOWNS.put(TMMItems.DERRINGER, SREConfig.instance().derringerCooldown * 20);
        ITEM_COOLDOWNS.put(ModItems.DESPERADO_GUN, SREConfig.instance().derringerCooldown * 20);
        ITEM_COOLDOWNS.put(TMMItems.GRENADE, SREConfig.instance().grenadeCooldown * 20);
        ITEM_COOLDOWNS.put(TMMItems.LOCKPICK, SREConfig.instance().lockpickCooldown * 20);
        ITEM_COOLDOWNS.put(TMMItems.CROWBAR, SREConfig.instance().crowbarCooldown * 20);
        ITEM_COOLDOWNS.put(TMMItems.BODY_BAG, SREConfig.instance().bodyBagCooldown * 20);
        ITEM_COOLDOWNS.put(TMMItems.PSYCHO_MODE, SREConfig.instance().psychoModeCooldown * 20);
        ITEM_COOLDOWNS.put(TMMItems.BLACKOUT, SREConfig.instance().blackoutCooldown * 20);
        ITEM_COOLDOWNS.put(ModItems.SHERIFF_REVOLVER, SREConfig.instance().sheriffRevolverReloadCooldown * 20);
        ITEM_COOLDOWNS.put(TMMItems.MONITOR_BROKEN, SREConfig.instance().monitorBrokenCooldown * 20);
        ITEM_COOLDOWNS.put(TMMItems.NUNCHUCK, 160); // 8秒冷却
        ITEM_COOLDOWNS.put(TMMItems.SNIPER_RIFLE, 80); // 4秒冷却
        ITEM_COOLDOWNS.put(TMMItems.PHASE_PEARL, io.wifi.starrailexpress.content.item.PhasePearlItem.COOLDOWN_TICKS);

        SRE.LOGGER.debug("Item cooldown reloaded! Knife={}s, Revolver={}s", SREConfig.instance().knifeCooldown,
                SREConfig.instance().revolverCooldown);
    }

    public static int JAMMED_DOOR_TIME = getInTicks(1, 0);

    // Corpses
    public static int TIME_TO_DECOMPOSITION = getInTicks(1, 0);
    public static int DECOMPOSING_TIME = getInTicks(4, 0);

    // Task Variables
    public static float MOOD_GAIN = 0.5f;
    // 完成一个小游戏任务（指定方块）发放的游戏代币数量（降频后翻倍补偿）
    public static int MINIGAME_TASK_TOKEN_REWARD = 2;
    // 小游戏作为 Mood 任务完成时，在 civilianTaskReward 基础上额外奖励的金币
    public static int MINIGAME_MOOD_EXTRA_COINS = 25;
    // 小游戏任务轮换模式下全局任务刷新冷却的减缓系数（+15% 冷却时长）
    public static float MINIGAME_ROTATION_REFRESH_SLOWDOWN = 1.15f;
    // 小游戏任务轮换模式：刷新多少个普通任务后轮换到小游戏任务（随机下限/上限）
    public static int MINIGAME_ROTATION_MIN_NORMAL_TASKS = 2;
    public static int MINIGAME_ROTATION_MAX_NORMAL_TASKS = 3;
    // 理智流失：单个任务从满到空的时间，4分钟→6分钟，减轻任务treadmill
    public static float MOOD_DRAIN = 1f / getInTicks(6, 0);
    public static int TIME_TO_FIRST_TASK = getInTicks(0, 5);
    public static int MIN_TASK_COOLDOWN = getInTicks(0, 40);
    public static int MAX_TASK_COOLDOWN = getInTicks(1, 15);

    // 连击奖励系统
    public static int STREAK_BONUS_PER_LEVEL = 5; // 每级连击额外金币
    public static int MAX_STREAK_BONUS = 10; // 最大连击额外金币（5级封顶）

    // 并列任务系统
    public static int PARALLEL_TASK_THRESHOLD = getInTicks(1, 10); // 任务超时阈值：70秒
    public static float PARALLEL_TASK_MOOD_DROP = 0.4f; // 情绪下降40%时触发并列任务
    public static float PARALLEL_TASK_REWARD_MULTIPLIER = 1.0f; // 并列任务奖励倍率（完成一个另一个消失，给予完整奖励）
    public static float PARALLEL_TASK_COMPLETION_BONUS = 0.3f; // 并列任务完成额外情绪加成（选择奖励）

    /**
     * 根据游戏已过时间动态调整任务冷却
     * 游戏前期（<2分钟）：正常冷却 30-60秒
     * 游戏中期（2-5分钟）：冷却缩短至 25-50秒（约83%）
     * 游戏后期（>5分钟）：冷却缩短至 20-40秒（约67%）
     */
    public static int getDynamicMinTaskCooldown(long gameElapsedTicks) {
        if (gameElapsedTicks > getInTicks(5, 0)) {
            return getInTicks(0, 30); // 后期：30秒
        } else if (gameElapsedTicks > getInTicks(2, 0)) {
            return getInTicks(0, 35); // 中期：35秒
        }
        return MIN_TASK_COOLDOWN; // 前期：40秒
    }

    public static int getDynamicMaxTaskCooldown(long gameElapsedTicks) {
        if (gameElapsedTicks > getInTicks(5, 0)) {
            return getInTicks(0, 55); // 后期：55秒
        } else if (gameElapsedTicks > getInTicks(2, 0)) {
            return getInTicks(1, 5); // 中期：65秒
        }
        return MAX_TASK_COOLDOWN; // 前期：75秒
    }

    public static int SLEEP_TASK_DURATION = getInTicks(0, 8);
    public static int OUTSIDE_TASK_DURATION = getInTicks(0, 8);
    public static int READ_BOOK_TASK_DURATION = getInTicks(0, 8);
    public static int EXERCISE_TASK_DURATION = getInTicks(0, 6);
    public static int MEDITATE_TASK_DURATION = getInTicks(0, 10); // 冥想
    public static int NOTE_BLOCK_TASK_CLICK_COUNTS = 10; // 音符盒点击次数
    public static int TOILET_TASK_DURATION = getInTicks(0, 6);
    public static int CHAIR_TASK_DURATION = getInTicks(0, 8);
    public static int BATHE_TASK_DURATION = getInTicks(0, 10); // 洗澡任务持续时间
    public static int BREATHE_TASK_DURATION = getInTicks(0, 8); // 呼吸任务持续时间
    public static int BE_ALONE_TASK_DURATION = getInTicks(0, 10); // 一个人静静任务持续时间（与冥想一致）
    public static float MID_MOOD_THRESHOLD = 0.55f;
    public static float DEPRESSIVE_MOOD_THRESHOLD = 0.2f;
    public static float ANGRY_MOOD_THRESHOLD = 0.75f;
    public static float ITEM_PSYCHOSIS_CHANCE = .5f; // in percent
    public static int ITEM_PSYCHOSIS_REROLL_TIME = 200;

    // Shop Variables

    public static int getMoneyStart() {
        return SREConfig.instance().startingMoney;
    }

    public static Function<Long, Integer> getPassiveMoneyTicker() {
        return time -> {
            if (time % (SREConfig.instance().passiveMoneyInterval * 20) == 0) {
                return SREConfig.instance().passiveMoneyAmount;
            }
            return 0;
        };
    }

    /**
     * 被动游戏币收入节拍器：每 25 秒（500 tick）固定发放 1 枚游戏币（MiniGameToken）。
     */
    public static Function<Long, Integer> getPassiveMiniGameTokenTicker() {
        return time -> {
            if (time % (25 * 20) == 0) {
                return 1;
            }
            return 0;
        };
    }

    public static int getMoneyPerKill() {
        return SREConfig.instance().moneyPerKill;
    }

    public static int getPsychoModeArmour() {
        return SREConfig.instance().psychoModeArmor;
    }

    // Timers
    public static int getPsychoTimer() {
        return SREConfig.instance().psychoModeDuration * 20;
    }

    public static int getFirecrackerTimer() {
        return SREConfig.instance().firecrackerDuration * 20;
    }

    public static float getBlackoutRandomRangePercent() {
        return SREConfig.instance().blackoutRandomRangePercent;
    }

    public static int getBlackoutMaxDuration() {
        return SREConfig.instance().blackoutMaxDuration * 20;
    }

    public static int TIME_ON_CIVILIAN_KILL = getInTicks(0, 30);

    public static int getInTicks(int minutes, int seconds) {
        return (minutes * 60 + seconds) * 20;
    }

    public static class DeathReasons {
        public static final ResourceLocation CANNOT_WIN = SRE.id("cannot_win");
        /** 代码死亡：被程序/终端逻辑直接杀死（例如程序员终端的 /kill @s） */
        public static ResourceLocation CODE_DEATH = SRE.id("code_death");
        public static ResourceLocation FALL_DAMAGE = SRE.id("fall_damage");
        public static ResourceLocation DISCONNECT = SRE.id("disconnected");
        public static ResourceLocation DEATH_AFK = SRE.id("death_afk");
        public static ResourceLocation BLACK_WHITE_TIMEOUT = SRE.id("black_white");
        public static ResourceLocation AMON_USURP = SRE.id("amon_usurp");
        public static ResourceLocation BACKFIRE = SRE.id("backfire");
        public static ResourceLocation EXECUTE = SRE.id("execute");
        public static ResourceLocation GENERIC = SRE.id("generic");
        public static ResourceLocation GUN_SHOT = SRE.id("gun_shot");
        public static ResourceLocation KNIFE = SRE.id("knife_stab");
        public static ResourceLocation REVOLVER = SRE.id("revolver_shot");
        public static ResourceLocation DERRINGER = SRE.id("derringer_shot");
        public static ResourceLocation GENERAL_ATTACK = SRE.id("general_attack");
        public static ResourceLocation MORTICIAN_BODYMAKER = Noellesroles.id("mortician_bodymaker");
        public static ResourceLocation BAT = SRE.id("bat_hit");
        public static ResourceLocation GRENADE = SRE.id("grenade");
        public static ResourceLocation POISON = SRE.id("poison");
        public static ResourceLocation SELF_EXPLOSION = SRE.id("self_explosion");
        public static ResourceLocation FELL_OUT_OF_TRAIN = SRE.id("fell_out_of_train");
        public static ResourceLocation TOUCH_INCORRECT = SRE.id("touch_incorrect");
        public static ResourceLocation DEATH_IN_DARKNESS = SRE.id("death_in_darkness");
        public static ResourceLocation CANNOT_SWIM = SRE.id("cant_swim_drowned");
        public static ResourceLocation LAVA = SRE.id("swim_in_lava");
        public static ResourceLocation ARROW = SRE.id("arrow");
        public static ResourceLocation TRIDENT = SRE.id("trident");
        public static ResourceLocation SNIPER_RIFLE = SRE.id("sniper_rifle");
        public static ResourceLocation SNIPER_RIFLE_BACKFIRE = SRE.id("sniper_rifle_backfire");
        public static ResourceLocation NUNCHUCK = SRE.id("nunchuck_hit");
        public static ResourceLocation ZERO_ONE_FIVE = SRE.id("zero_one_five_shot");
        public static ResourceLocation SELF_LOST = SRE.id("self_lost");
        public static ResourceLocation MANHOLE_SUFFOCATION = SRE.id("manhole_suffocation");
        public static ResourceLocation STALACTITE_IMPALE = SRE.id("stalactite_impale");
        public static ResourceLocation FLAMETHROWER_BURNED = SRE.id("flamethrower_burned");
        /**
         * 碾压：被滚石、滚木、DIO 的压路机、钢卷、滚动的雪球等滚动重物压过/撞死时的统一死因。
         *
         * <p>旧的 {@code boulder_crush} / {@code log_crush} / {@code steel_coil_crush} /
         * {@code snowball_crush} 已全部废弃，所有碾压致死路径都必须落到这一个常量上。
         * 列车碾压（{@link #FELL_OUT_OF_TRAIN}）不属于这一类，单独保留。
         */
        public static ResourceLocation CRUSH = SRE.id("crush");
        public static ResourceLocation INCINERATOR_PUSHED = SRE.id("incinerator_pushed");
        public static ResourceLocation ANCIENT_BITE = SRE.id("ancient_bite");
        public static ResourceLocation DROWNED = SRE.id("drowned");
        public static ResourceLocation FROZEN = SRE.id("frozen");
        public static ResourceLocation THIRST = SRE.id("thirst");
        public static ResourceLocation STARVED = SRE.id("starved");
        public static ResourceLocation GOD_COMMAND = Noellesroles.id("god_command");
        public static ResourceLocation HOT_POTATO = SRE.id("hot_potato");
        public static ResourceLocation CAT_KILLER = SRE.wifiId("cat_killer");

        public static final ResourceLocation TARTAGLIA = Noellesroles.id("tartaglia");
        public static final ResourceLocation TARTAGLIA_ARROW = Noellesroles.id("tartaglia_arrow");
        public static final ResourceLocation FAKE_AI_BACKSTAB = Noellesroles.id("fake_steve_backstab");
        public static final ResourceLocation GRAND_FINISH = Noellesroles.id("grand_finish");
        public static ResourceLocation SUIKA_RUSH = Noellesroles.id("suika_rush");
        public static ResourceLocation VOODOO = Noellesroles.id("voodoo");
        public static ResourceLocation SHOT_INNOCENT = Noellesroles.id("shot_innocent");
        public static ResourceLocation INSANE_KILLER_DEATH = Noellesroles.id("insane_killer_death");
        public static ResourceLocation HEART_ATTACK = Noellesroles.id("heart_attack");
        public static ResourceLocation CONSPIRACY_BACKFIRE = Noellesroles.id("conspiracy_backfire");
        public static ResourceLocation BOMB_DEATH = Noellesroles.id("bomb_death");
        /**
         * 玩家傀儡（傀儡师 / 渡鸦 / 愚者 / 克隆博士替身 / 错误404 等）本体被击杀时的统一死因。
         *
         * <p>本体死亡只表达"本体被打死了"这一件事，不区分凶器：旧的
         * {@code knife_puppeteer} / {@code gun_puppeteer} / {@code raven_body_death}
         * 等分散死因已全部废弃。所有傀儡本体致死路径都必须落到这一个常量上，
         * 否则尸体上会显示"未知"死因。
         */
        public static final ResourceLocation PUPPETEER_BODY_DEATH = Noellesroles.id("puppeteer_body_death");
        public static ResourceLocation RECORDER_MISTAKE = Noellesroles.id("recorder_mistake");
        public static ResourceLocation GAMBLE_SELF_KILL = Noellesroles.id("gamble_self_kill");
        public static ResourceLocation WAYFARER_ERROR = Noellesroles.id("wayfarer_error");
        public static ResourceLocation PURPLE_MONSTER_ASSIMILATION = Noellesroles.id("purple_monster_assimilation");
        public static ResourceLocation NIANSHOU_FIRECRACKERS = Noellesroles.id("nianshou_firecrackers");
        public static ResourceLocation BATON_KILL = Noellesroles.id("baton_kill");
        public static ResourceLocation BOWEN = Noellesroles.id("bowen");
        public static ResourceLocation C4_EXPLOSION = Noellesroles.id("c4_explosion");
        /** 场景方块「激光轰击中心」从天而降的激光命中致死。 */
        public static ResourceLocation LASER_PENETRATE = Noellesroles.id("laser_penetrate");
        public static ResourceLocation FIRE_AXE = Noellesroles.id("fire_axe");
        public static ResourceLocation NINJA_KNIFE_KILL = Noellesroles.id("ninja_knife_kill");
        public static ResourceLocation SHORT_SHOTGUN = Noellesroles.id("short_shotgun");
        /** 飞刀统一死因：与投掷物写入尸体的物品 id 一致，不再使用旧的命中别名。 */
        public static ResourceLocation THROWING_KNIFE = Noellesroles.id("throwing_knife");
        public static ResourceLocation BAMBOO_SPEAR = Noellesroles.id("bamboo_spear");
        public static ResourceLocation YINYANG_SWORD_AOE = Noellesroles.id("yinyang_sword_aoe");
        public static ResourceLocation FAIL_EXAM = Noellesroles.id("fail_exam");
        public static ResourceLocation BAKA = Noellesroles.id("baka");
        public static ResourceLocation WATCHER_CALM_KILL = Noellesroles.id("watcher_calm_kill");
        public static ResourceLocation INFECTION = Noellesroles.id("infection");
        public static ResourceLocation UNDEAD_INFECTION = Noellesroles.id("undead_infection");
        public static ResourceLocation WIZARD_FIREBALL = Noellesroles.id("wizard_fireball");
        public static ResourceLocation WIZARD_FIRE_ARROW = Noellesroles.id("wizard_fire_arrow");
        public static ResourceLocation DRY_DEATH = Noellesroles.id("dry_death");
        public static ResourceLocation MACHENXU = Noellesroles.id("machenxu");
        public static ResourceLocation HOAN_MEIRIN_LONELY = Noellesroles.id("hoan_meirin_lonely");
        public static ResourceLocation HOAN_MEIRIN_ATTACK = Noellesroles.id("hoan_meirin_attack");
        public static ResourceLocation DIO_FINAL_CARNIVAL_CANCEL = Noellesroles.id("dio_final_carnival_cancel");
        public static ResourceLocation WRAITH_ASSAULT = Noellesroles.id("wraith_assault");
        public static ResourceLocation VOTED_OUT = Noellesroles.id("voted_out");
        public static ResourceLocation PELICAN_EATEN = Noellesroles.id("pelican_eaten");
        public static ResourceLocation YUYUKO_EATEN = Noellesroles.id("yuyuko_eaten");
        /** 黑警（Licensed Villain）：黑警时刻后误杀非目标阵营玩家，因悔恨自尽而死 */
        public static ResourceLocation REGRET_SUICIDE = Noellesroles.id("regret_suicide");
        /** 独裁者（Dictator）：裁决之剑 / 独裁之书猜中后由闪电处决 */
        public static ResourceLocation DICTATOR_JUDGMENT = Noellesroles.id("dictator_judgment");

        // Dream 特殊原版武器死因（伤害扣除虚拟血量），与铁斧/消防斧同类
        public static ResourceLocation DREAM_DIAMOND_SWORD = Noellesroles.id("dream_diamond_sword");
        public static ResourceLocation DREAM_MACE = Noellesroles.id("dream_mace");
        public static ResourceLocation FIREWORK_CROSSBOW = Noellesroles.id("firework_crossbow");
        /** 下界合金矛（骑兵）：原版伤害 ×2 转为虚拟伤害，归零时按此死因判死 */
        public static ResourceLocation SPEAR = Noellesroles.id("spear");
        /** 武士刀：三连招扣除虚拟血量，归零时按此死因判死 */
        public static ResourceLocation KATANA = Noellesroles.id("katana");

        public static ResourceLocation RADIATION = Noellesroles.id("radiation");
        public static ResourceLocation BROKEN_HEART = StupidExpress.id("broken_heart");
        public static ResourceLocation FAILED_INITIATION = StupidExpress.id("failed_initiation");
        public static ResourceLocation ALLERGIST = StupidExpress.id("allergist");
        public static ResourceLocation FAILED_IGNITE = StupidExpress.id("failed_ignite");
        public static ResourceLocation IGNITED = StupidExpress.id("ignited");
        public static ResourceLocation LOOSE_END = StupidExpress.id("loose_end");
        public static ResourceLocation SPLIT_PERSONALITY = StupidExpress.id("split_personality");

        /** 领袖（Leader）犹豫：200 秒内未释放技能而死 */
        public static ResourceLocation HESITATION = Noellesroles.id("hesitation");
        public static ResourceLocation MISSING_LUNGS = Noellesroles.id("missing_lungs");
        public static ResourceLocation TIMEOUT = Noellesroles.id("timeout");
        public static ResourceLocation BEE_USED_OUT_SKILL = Noellesroles.id("bee_used_out_skill");

        // 封印物致死（SealedArtifactHandler）：扼喉 / 雷击 / 火柴
        public static ResourceLocation SEALED_CHOKE = Noellesroles.id("sealed_choke");
        public static ResourceLocation SEALED_LIGHTNING = Noellesroles.id("sealed_lightning");
        public static ResourceLocation SEALED_MATCH = Noellesroles.id("sealed_match");
        // 垂钓者（Angler）：体力耗尽而死 / 被钓上钩而死
        public static ResourceLocation ANGLER_EXHAUSTED = Noellesroles.id("angler_exhausted");
        public static ResourceLocation ANGLER_CATCH = Noellesroles.id("angler_catch");
        /** Dream 铁斧死因（与消防斧 fire_axe 区分） */
        public static ResourceLocation DREAM_AXE = Noellesroles.id("dream_axe");
        /** 弹幕弹（DanmukuEntity）命中致死 */
        public static ResourceLocation DANMUKU = Noellesroles.id("danmuku");

        // 命令方块杀手事件（异常改写池）死因：him / 烛影 / 远境 / Error404 / 白瞳 / 丝线人 /
        // 实体303 / 死神 / 钟摆 / 纸人 / 雾客 / 石头人投掷物
        public static ResourceLocation HIM_SWORD = Noellesroles.id("him_sword");
        public static ResourceLocation HIM_FIREBALL = Noellesroles.id("him_fireball");
        public static ResourceLocation CANDLE_SNIP = Noellesroles.id("candle_snip");
        public static ResourceLocation FARLANDS_RIFT = Noellesroles.id("farlands_rift");
        public static ResourceLocation ERROR_VOID = Noellesroles.id("error_void");
        public static ResourceLocation ERROR404_PUPPET = Noellesroles.id("error404_puppet");
        public static ResourceLocation WHITE_EYES_NEEDLE = Noellesroles.id("white_eyes_needle");
        public static ResourceLocation STRINGER_BLADE = Noellesroles.id("stringer_blade");
        public static ResourceLocation ENTITY_303_PEEL = Noellesroles.id("entity_303_peel");
        public static ResourceLocation REAPER_SCYTHE = Noellesroles.id("reaper_scythe");
        public static ResourceLocation SECOND_NEEDLE = Noellesroles.id("second_needle");
        public static ResourceLocation PAPER_CUT = Noellesroles.id("paper_cut");
        public static ResourceLocation FOG_BLADE = Noellesroles.id("fog_blade");
        public static ResourceLocation STONE_SPEAR = Noellesroles.id("stone_spear");
        /** 摘星者「星之光环」/「星之引力」召唤的星星砸中致死 */
        public static ResourceLocation STAR = Noellesroles.id("star");
        /** 雪傀儡：靠近炉灶或身上着火，把虚拟生命耗尽而「融化」 */
        public static ResourceLocation MELT = Noellesroles.id("melt");

        // 钟摆（Pendulum）：分针命中处决死因
        public static ResourceLocation MINUTE_NEEDLE = Noellesroles.id("minute_needle");
        // 轮盘恶魔（Roulette Devil）：对决落败死因
        public static ResourceLocation ROULETTE_DEVIL_DUEL = Noellesroles.id("roulette_devil_duel");
        // 马辰虚（布袋鬼）寄生噬魂死因
        public static ResourceLocation GHOST_PARASITE = Noellesroles.id("ghost_parasite");

        // 以下死因已在代码中实际写入尸体，补登记后才会出现在死因列表与命令建议中
        public static ResourceLocation ENTITY_NULL_ERASE = Noellesroles.id("entity_null_erase");
        public static ResourceLocation HALLOWEEN_BLOOD_SAW = Noellesroles.id("halloween_blood_saw");
        public static ResourceLocation HALLOWEEN_FRIGHT_GUN = Noellesroles.id("halloween_fright_gun");
        public static ResourceLocation HALLOWEEN_SOUL_LINK = Noellesroles.id("halloween_soul_link");
        public static ResourceLocation PUMPKIN_SPIRIT_SUPPRESSED = Noellesroles.id("pumpkin_spirit_suppressed");
        public static ResourceLocation HIM_THUNDER_SPEAR = Noellesroles.id("him_thunder_spear");
        public static ResourceLocation HIM_METEOR = Noellesroles.id("him_meteor");
        public static ResourceLocation HIM_VOID_DOMAIN = Noellesroles.id("him_void_domain");
        public static ResourceLocation HIM_JUDGMENT = Noellesroles.id("him_judgment");

        // 以下死因此前只存在于语言文件（尸体上已能显示文本），但没有登记进常量表，
        // 因此不会出现在死因列表、独裁者「选择死因」界面、指令补全与训练假人界面中。
        // 补登记后即可被正常选择。
        /** 代号47误杀平民 */
        public static ResourceLocation AGENT47_MISKILL_CIVILIAN = Noellesroles.id("agent47_miskill_civilian");
        /** 催化剂中毒 */
        public static ResourceLocation CATALYST_POISON = Noellesroles.id("catalyst_poison");
        /** 命令方块「him」虚空瞬移 */
        public static ResourceLocation HIM_VOID_BLINK = Noellesroles.id("him_void_blink");
        /** 足球运动员「比赛用球」命中 */
        public static ResourceLocation MATCH_BALL = Noellesroles.id("match_ball");
        /** 导演：主演演绎失败，导演随之而死 */
        public static ResourceLocation PERFORMANCE_FAILED = Noellesroles.id("performance_failed");
        /** 对立双刃：长刀致死 */
        public static ResourceLocation RIVAL_LONGBLADE = Noellesroles.id("rival_longblade");
        /** 对立双刃：脱离战斗后衰竭而死 */
        public static ResourceLocation RIVAL_OUT_OF_COMBAT = Noellesroles.id("rival_out_of_combat");
        /** 散播者：附身状态 */
        public static ResourceLocation SCATTERER_POSSESSED = Noellesroles.id("scatterer_possessed");
        /** 散播者：重塑 */
        public static ResourceLocation SCATTERER_REFORM = Noellesroles.id("scatterer_reform");

        /** 周年庆糖果：贪食第三颗糖果而流血不止 */
        public static ResourceLocation ANNIVERSARY_CANDY_GREED = SRE.id("anniversary_candy_greed");
        /** 周年庆粉色糖果 */
        public static ResourceLocation ANNIVERSARY_PINK_CANDY = SRE.id("anniversary_pink_candy");

        // 回廊（doors）模式死因
        /** 神圣十字架驱逐 */
        public static ResourceLocation DOOR_Crucifix = SRE.id("door_crucifix");
        /** Dupe 伏击 */
        public static ResourceLocation DOOR_DUPE = SRE.id("door_dupe");
        /** 驱魔之火净化 */
        public static ResourceLocation DOOR_EXORCISM = SRE.id("door_exorcism");
        /** Eyes 之凝视灼烧 */
        public static ResourceLocation DOOR_EYES = SRE.id("door_eyes");
        /** Figure 吞噬 */
        public static ResourceLocation DOOR_FIGURE = SRE.id("door_figure");
        /** Halt 索命 */
        public static ResourceLocation DOOR_HALT = SRE.id("door_halt");
        /** Hide 撕咬 */
        public static ResourceLocation DOOR_HIDE = SRE.id("door_hide");
        /** Rush 冲撞 */
        public static ResourceLocation DOOR_RUSH = SRE.id("door_rush");
        /** Screech 啃咬 */
        public static ResourceLocation DOOR_SCREECH = SRE.id("door_screech");
        /** Seek 捕获 */
        public static ResourceLocation DOOR_SEEK = SRE.id("door_seek");
        /** 暗影陷阱穿刺 */
        public static ResourceLocation DOOR_SNARE = SRE.id("door_snare");
        /** 被虚空吞噬 */
        public static ResourceLocation DOOR_VOID = SRE.id("door_void");

        private static ResourceLocation itemId(Item item) {
            return BuiltInRegistries.ITEM.getKey(item);
        }

        /**
         * 是否为回廊（doors）模式的死因。
         *
         * <p>回廊死因只在回廊玩法里出现，普通对局（推理师罗盘等）不应把它们列进死因列表。</p>
         */
        public static boolean isDoorDeathReason(ResourceLocation reason) {
            return reason != null
                    && SRE.MOD_ID.equals(reason.getNamespace())
                    && reason.getPath().startsWith("door_");
        }

        public static Set<ResourceLocation> getConstantDeathReasons() {
            Set<ResourceLocation> set = new LinkedHashSet<>();
            Field[] fields = DeathReasons.class.getDeclaredFields();
            for (Field field : fields) {
                if (Modifier.isStatic(field.getModifiers()) && field.getType() == ResourceLocation.class) {
                    try {
                        ResourceLocation value = (ResourceLocation) field.get(null);
                        if (value != null) {
                            set.add(value);
                        }
                    } catch (IllegalAccessException ignored) {
                    }
                }
            }
            return set;
        }

        public static Set<ResourceLocation> getItemDeathReasons() {
            Set<ResourceLocation> set = new LinkedHashSet<>();
            set.add(itemId(ModItems.THROWING_KNIFE));
            set.add(itemId(ModItems.THROWING_AXE));
            set.add(itemId(ModItems.NINJA_SHURIKEN));
            set.add(itemId(ModItems.SCARLET_PERCEPTION_SWORD));
            set.add(itemId(ModItems.YOUMU_SWORD));
            set.add(GUN_SHOT);
            set.remove(null);
            return set;
        }

        public static Set<ResourceLocation> getAllDeathReasons() {
            Set<ResourceLocation> set = getConstantDeathReasons();
            set.addAll(getItemDeathReasons());
            return set;
        }

        public static List<String> getAllDeathReasonIds() {
            List<String> ids = new ArrayList<>();
            getAllDeathReasons().stream()
                    .map(ResourceLocation::toString)
                    .distinct()
                    .sorted(Comparator.naturalOrder())
                    .forEach(ids::add);
            return List.copyOf(ids);
        }

        public static ResourceLocation parseOrDefault(String value) {
            if (value == null || value.isBlank() || value.equals("*")) {
                return GENERIC;
            }

            ResourceLocation parsed = ResourceLocation.tryParse(value);
            if (parsed != null && value.contains(":")) {
                return parsed;
            }

            String path = parsed != null ? parsed.getPath() : value;
            for (ResourceLocation deathReason : getAllDeathReasons()) {
                if (deathReason.getPath().equals(path) || deathReason.toString().equals(value)) {
                    return deathReason;
                }
            }
            return parsed != null ? parsed : GENERIC;
        }
    }

    public static int getFurandoruSafeLine() {
        return SREConfig.instance().furandoruSafeTime * 20;
    }

    public static int getMonitorBrokenCooldownGlobal() {
        return SREConfig.instance().monitorBrokenCooldownGlobal * 20;
    }

    public static int getRevolverDefaultTicks() {
        return SREConfig.instance().revolverCooldown * 20;
    }

    public static int getBloodTrackWetDistance() {
        return SREConfig.instance().bloodTrackWetDistance * 20;
    }
}
