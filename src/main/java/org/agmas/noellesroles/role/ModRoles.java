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

package org.agmas.noellesroles.role;

import java.awt.Color;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

import io.wifi.starrailexpress.SRE;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.component.DefibrillatorComponent;
import org.agmas.noellesroles.component.FoodDrinkGlowComponent;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.content.item.StalkerKnifeItem;
import org.agmas.noellesroles.game.roles.innocence.adventurer.AdventurerRole;
import org.agmas.noellesroles.game.roles.innocence.assault.AssaultTrooperRole;
import org.agmas.noellesroles.game.roles.innocence.auto_mechanic.AutoMechanicRole;
import org.agmas.noellesroles.game.roles.innocence.central_control.CentralControlRole;
import org.agmas.noellesroles.game.roles.innocence.spirit_walker.SpiritWalkerRole;
import org.agmas.noellesroles.game.roles.innocence.planner.PlannerRole;
import org.agmas.noellesroles.game.roles.killer.serial_killer.SerialKillerRole;
import org.agmas.noellesroles.game.roles.shinjuku.GojoRole;
import org.agmas.noellesroles.game.roles.shinjuku.ShinjukuDuel;
import org.agmas.noellesroles.game.roles.shinjuku.ShinjukuWeapons;
import org.agmas.noellesroles.game.roles.shinjuku.SukunaRole;
import org.agmas.noellesroles.game.roles.innocence.cake_maker.CakeMakerRole;
import org.agmas.noellesroles.game.roles.innocence.great_detective.GreatDetectiveRole;
import org.agmas.noellesroles.game.roles.innocence.mortician.MorticianRole;
import org.agmas.noellesroles.game.roles.innocence.nurse.NurseRole;
import org.agmas.noellesroles.game.roles.innocence.striker.StrikerRole;
import org.agmas.noellesroles.game.roles.killer.boom_maniac.BoomManiacRole;
import org.agmas.noellesroles.game.roles.innocence.watchman.WatchmanRole;
import org.agmas.noellesroles.game.roles.innocence.magician.MagicianRole;
import org.agmas.noellesroles.game.roles.innocence.tailor.TailorRole;
import org.agmas.noellesroles.game.roles.innocence.insurance.InsuranceRole;
import org.agmas.noellesroles.game.roles.innocence.waiter.WaiterRole;
import org.agmas.noellesroles.game.roles.innocence.veteran.VeteranKnifeHandler;
import org.agmas.noellesroles.game.roles.killer.manipulator.ManipulatorRole;
import org.agmas.noellesroles.game.roles.killer.ninja.NinjaRole;
import org.agmas.noellesroles.game.roles.killer.nostalgist.NostalgistRole;
import org.agmas.noellesroles.game.roles.killer.siege.SiegeRole;
import org.agmas.noellesroles.game.roles.killer.undead_lord.UndeadLordRole;
import org.agmas.noellesroles.game.roles.killer.watcher.WatcherRole;
import org.agmas.noellesroles.game.roles.killer.wraith_assassin.WraithAssassinRole;
import org.agmas.noellesroles.game.roles.killer.nature_spirit.NatureSpiritRole;
import org.agmas.noellesroles.game.roles.neutral.chef.ChefRole;
import org.agmas.noellesroles.game.roles.neutral.mushroom_scholar.MushroomScholarRole;
import org.agmas.noellesroles.game.roles.neutral.gambler.GamblerRole;
import org.agmas.noellesroles.game.roles.neutral.jester.JesterHandler;
import org.agmas.noellesroles.game.roles.neutral.jester.JesterRole;
import org.agmas.noellesroles.game.roles.neutral.leader.LeaderRole;
import org.agmas.noellesroles.game.roles.neutral.lender.LenderRole;
import org.agmas.noellesroles.game.roles.neutral.mafia.MafiaRole;
import org.agmas.noellesroles.game.roles.neutral.monokuma.MonokumaRole;
import org.agmas.noellesroles.game.roles.neutral.nian_shou.NianShouRole;
import org.agmas.noellesroles.game.roles.neutral.priest.PriestRole;
import org.agmas.noellesroles.game.roles.neutral.snow_golem.SnowGolemRole;
import org.agmas.noellesroles.game.roles.neutral.puppeteer.PuppeteerPlayerComponent;
import org.agmas.noellesroles.game.fake_steve.FakeSteveDirector;
import org.agmas.noellesroles.game.command_block.CommandBlockDirector;
import org.agmas.noellesroles.game.command_block.Entity303Role;
import org.agmas.noellesroles.game.command_block.EntityNullRole;
import org.agmas.noellesroles.game.command_block.FarlandsRole;
import org.agmas.noellesroles.game.command_block.WhiteEyesRole;
import org.agmas.noellesroles.game.command_block.PaperDollRole;
import org.agmas.noellesroles.game.command_block.MustardRole;
import org.agmas.noellesroles.game.command_block.MustardPuppetRole;
import org.agmas.noellesroles.role_data.killer.MustardRoleData;
import org.agmas.noellesroles.role_data.killer.MustardPuppetRoleData;
import org.agmas.noellesroles.game.command_block.PendulumRole;
import org.agmas.noellesroles.game.command_block.CandleShadeRole;
import org.agmas.noellesroles.game.command_block.DreadlordRole;
import org.agmas.noellesroles.game.command_block.StringerRole;
import org.agmas.noellesroles.game.command_block.Error404Role;
import org.agmas.noellesroles.game.command_block.HimRole;
import org.agmas.noellesroles.game.command_block.StoneManRole;
import org.agmas.noellesroles.game.command_block.SteveRole;
import org.agmas.noellesroles.game.roles.neutral.raven.RavenRole;
import org.agmas.noellesroles.game.roles.neutral.daywalker.DaywalkerRole;
import org.agmas.noellesroles.game.roles.neutral.skeleton.SkeletonRole;
import org.agmas.noellesroles.game.roles.vigilante.genshin.TartagliaRole;
import org.agmas.noellesroles.game.roles.vigilante.magic_apprentice.MagicApprenticeRole;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role.bouns.BounsRoles;
import org.agmas.noellesroles.role.bouns.roles.BarbarianRole;
import org.agmas.noellesroles.role.bouns.roles.NiaoshoushouRole;
import org.agmas.noellesroles.role_data.killer.*;
import org.agmas.noellesroles.role_data.innocence.*;
import org.agmas.noellesroles.role_data.neutral.*;
import org.agmas.noellesroles.role_data.vigilante.*;
import org.agmas.noellesroles.role_data.special.*;
import org.agmas.noellesroles.utils.MCItemsUtils;
import org.agmas.noellesroles.utils.RandomColorUtil;
import org.agmas.noellesroles.utils.RoleUtils;
import org.jetbrains.annotations.Nullable;

import com.mojang.serialization.Codec;

import io.wifi.starrailexpress.api.AreasSettingUtils.MapSpecialFeatures;
import io.wifi.starrailexpress.api.EggRole;
import io.wifi.starrailexpress.api.ExtraEffectRole;
import io.wifi.starrailexpress.api.InstinctType;
import io.wifi.starrailexpress.api.NormalRole;
import io.wifi.starrailexpress.api.RoleSkill;
import io.wifi.starrailexpress.api.RoleTeam;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.api.NormalRole.RoleType;
import io.wifi.starrailexpress.api.SRERole.MoodType;
import io.wifi.starrailexpress.api.data.RoleData;
import org.agmas.noellesroles.init.TaskWeaponRewards;
import io.wifi.starrailexpress.cca.SREArmorPlayerComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerMoodComponent;
import io.wifi.starrailexpress.cca.SREPlayerTaskComponent;
import io.wifi.starrailexpress.cca.SREPlayerPoisonComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.cca.SREWeakArmorPlayerComponent;
import io.wifi.starrailexpress.client.gui.RoleAnnouncementTexts;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.data.MapStatusBarType;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.index.tag.TMMItemTags;
import io.wifi.starrailexpress.util.SREItemUtils;
import io.wifi.starrailexpress.util.TrueFalseResult;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import pro.fazeclan.river.stupid_express.constants.SEModifiers;
import pro.fazeclan.river.stupid_express.constants.SERoles;

/**
 * 角色定义类
 *
 * 在这里定义所有自定义角色
 *
 * ==================== 角色参数说明 ====================
 *
 * Role 构造函数参数：
 * 1. identifier - 角色唯一标识符 (Identifier)
 * 2. color - 角色颜色 (int RGB)，用于 UI 显示
 * 3. isInnocent - 是否为无辜者阵营 (boolean)
 * true = 乘客阵营（需要完成任务，被杀手视为目标）
 * false = 非乘客阵营
 * 4. canUseKiller - 是否可以使用杀手功能 (boolean)
 * true = 可以使用刀、地道、杀手聊天、杀手商店
 * false = 不能使用杀手功能
 * 5. moodType - 心情类型 (Role.MoodType)
 * REAL = 真实心情（乘客用）
 * FAKE = 假心情（杀手用，不会真正疯狂）
 * 6. maxSprintTime - 最大冲刺时间 (int)
 * 使用 TMMRoles.CIVILIAN.getMaxSprintTime() 获取默认值
 * Integer.MAX_VALUE = 无限冲刺
 * 7. hideOnScoreboard - 是否在计分板上隐藏 (boolean)
 * true = 隐藏（杀手/中立通常隐藏）
 * false = 显示（乘客通常显示）
 *
 * ==================== 阵营类型 ====================
 *
 * | 阵营 | isInnocent | canUseKiller | 说明 |
 * |----------|------------|--------------|------|
 * | 乘客 | true | false | 普通平民，需要完成任务 |
 * | 杀手 | false | true | 可以杀人，使用地道和杀手商店 |
 * | 中立 | false | false | 特殊胜利条件，无杀手能力 |
 * | 邪恶乘客 | true | true | 乘客阵营但有杀手能力（特殊） |
 */
public class ModRoles {
    public static final SRERole DRAGON_BOY = TMMRoles.registerRole(
            new org.agmas.noellesroles.game.dragon.DragonRole(Noellesroles.id("dragon_boy"), true));
    public static final SRERole EVIL_DRAGON = TMMRoles.registerRole(
            new org.agmas.noellesroles.game.dragon.DragonRole(Noellesroles.id("evil_dragon"), false));


    @SuppressWarnings("deprecation")
    public static final AttachmentType<String> ENTITY_NOTE_MAKER = AttachmentRegistry.<String>builder()
            .persistent(Codec.STRING)
            .buildAndRegister(Noellesroles.id("entity_note_maker"));

    public static ResourceLocation id(String path) {
        return Noellesroles.id(path);
    }

    public static final ResourceLocation CLONE_DOCTOR_ID = Noellesroles.id("clone_doctor");
    public static final SRERole CLONE_DOCTOR = TMMRoles.registerRole(
            new org.agmas.noellesroles.game.roles.killer.clone_doctor.CloneDoctorRole())
            .setAddedVersion("4.5");
    // ==================== 角色 ID 定义 ====================
    // 建议格式：MOD_ID:role_name

    // 乘客阵营角色 ID

    public static final ResourceLocation MA_CHEN_XU_ID = Noellesroles.id("ma_chen_xu");
    public static ResourceLocation JESTER_ID = Noellesroles.id("jester");
    public static ResourceLocation CONDUCTOR_ID = Noellesroles.id("conductor");
    public static ResourceLocation BARTENDER_ID = Noellesroles.id("bartender");
    public static ResourceLocation WAITER_ID = Noellesroles.id("waiter");
    public static ResourceLocation NOISEMAKER_ID = Noellesroles.id("noisemaker");
    public static ResourceLocation AWESOME_BINGLUS_ID = Noellesroles.id("awesome_binglus");
    public static ResourceLocation VOODOO_ID = Noellesroles.id("voodoo");
    public static ResourceLocation RECALLER_ID = Noellesroles.id("recaller");
    public static final ResourceLocation BETTER_VIGILANTE_ID = Noellesroles.id("better_vigilante");
    public static ResourceLocation BROADCASTER_ID = Noellesroles.id("broadcaster");
    public static ResourceLocation GHOST_ID = Noellesroles.id("ghost");
    public static ResourceLocation DOCTOR_ID = Noellesroles.id("doctor");
    public static ResourceLocation ATTENDANT_ID = Noellesroles.id("attendant");
    public static ResourceLocation CORONER_ID = Noellesroles.id("coroner");
    /** 攻城手角色 ID - 仅攻城手（SIEGE）地图刷新 */
    public static final ResourceLocation SIEGE_ID = Noellesroles.id("siege");
    public static ResourceLocation PATROLLER_ID = Noellesroles.id("patroller");
    public static final ResourceLocation SHERIFF_ID = Noellesroles.id("sheriff");
    // 鬼眼·杨间角色 ID - 警长阵营
    public static final ResourceLocation GHOST_EYE_ID = Noellesroles.id("ghost_eye");
    public static final ResourceLocation LEON_ID = Noellesroles.id("leon");
    public static final ResourceLocation GLITCH_ROBOT_ID = Noellesroles.id("glitch_robot");
    public static final ResourceLocation AVENGER_ID = Noellesroles.id("avenger");
    public static final ResourceLocation PRANKSTER_ID = Noellesroles.id("prankster");
    public static final ResourceLocation ENGINEER_ID = Noellesroles.id("engineer");
    public static final ResourceLocation AUTO_MECHANIC_ID = SRE.xiaoheihandId("auto_mechanic");
    public static final ResourceLocation FIGHTER_ID = Noellesroles.id("fighter");
    public static final ResourceLocation AGENT_ID = Noellesroles.id("agent");
    public static final ResourceLocation ATHLETE_ID = Noellesroles.id("athlete");
    public static final ResourceLocation SUPERSTAR_ID = Noellesroles.id("star");
    public static final ResourceLocation VETERAN_ID = Noellesroles.id("veteran");
    public static final ResourceLocation SINGER_ID = Noellesroles.id("singer");
    public static final ResourceLocation PSYCHOLOGIST_ID = Noellesroles.id("psychologist");
    public static final ResourceLocation PHOTOGRAPHER_ID = Noellesroles.id("photographer");
    public static final ResourceLocation PAINTER_ID = Noellesroles.id("painter");
    public static final ResourceLocation CHALK_MASTER_ID = Noellesroles.id("chalk_master");
    public static ResourceLocation ELF_ID = Noellesroles.id("elf");
    public static ResourceLocation WIND_YAOSE_ID = Noellesroles.id("wind_yaose");
    public static ResourceLocation CHEF_ID = Noellesroles.id("chef");
    public static final ResourceLocation MUSHROOM_SCHOLAR_ID = Noellesroles.id("mushroom_scholar");
    public static ResourceLocation MAGICIAN_ID = Noellesroles.id("magician");
    public static ResourceLocation CLOCKMAKER_ID = Noellesroles.id("clockmaker");
    public static final ResourceLocation PRIEST_ID = Noellesroles.id("priest");
    public static final ResourceLocation RESCUER_ID = Noellesroles.id("rescuer");
    public static final ResourceLocation FIREFIGHTER_ID = Noellesroles.id("firefighter");
    public static final ResourceLocation ACCOUNTANT_ID = Noellesroles.id("accountant");
    public static final ResourceLocation ALCHEMIST_ID = Noellesroles.id("alchemist");
    public static final ResourceLocation DIVER_ID = Noellesroles.id("diver");
    public static final ResourceLocation SWAST_ID = Noellesroles.id("swast");
    public static final ResourceLocation MARTIAL_ARTS_INSTRUCTOR_ID = Noellesroles.id("martial_arts_instructor");
    public static final ResourceLocation SEA_KING_ID = Noellesroles.id("sea_king");
    public static final ResourceLocation WATER_GHOST_ID = Noellesroles.id("water_ghost");
    /** 祈月者：杀手阵营，只在水下地图刷新，与摘星者绑定生成。 */
    public static final ResourceLocation POOLER_ID = Noellesroles.id("pooler");
    /** 摘星者：警长阵营，只在水下地图刷新，只能与祈月者绑定生成。 */
    public static final ResourceLocation STAR_GATHERER_ID = Noellesroles.id("star_gatherer");

    // 飞行员角色 ID
    public static final ResourceLocation PILOT_ID = Noellesroles.id("pilot");
    // 影隼角色 ID
    public static final ResourceLocation SHADOW_FALCON_ID = Noellesroles.id("shadow_falcon");
    // 肉汁角色 ID
    public static final ResourceLocation MEATBALL_ID = Noellesroles.id("meatball");
    // 前锋角色 ID
    public static final ResourceLocation STRIKER_ID = Noellesroles.id("striker");
    // 殡仪员角色 ID
    public static final ResourceLocation MORTICIAN_ID = Noellesroles.id("mortician");
    // 大侦探角色 ID
    public static final ResourceLocation GREAT_DETECTIVE_ID = Noellesroles.id("great_detective");
    // 通灵师角色 ID
    public static final ResourceLocation MEDIUM_ID = Noellesroles.id("medium");
    // 建筑师角色 ID
    public static final ResourceLocation BUILDER_ID = Noellesroles.id("builder");
    // 玉将军角色 ID
    public static final ResourceLocation JADE_GENERAL_ID = Noellesroles.id("jade_general");
    // 巫师角色 ID
    public static final ResourceLocation WIZARD_ID = Noellesroles.id("wizard");
    public static final ResourceLocation MAGIC_APPRENTICE_ID = Noellesroles.id("magic_apprentice");
    public static final ResourceLocation CAKE_MAKER_ID = Noellesroles.id("cake_maker");
    public static final ResourceLocation ADVENTURER_ID = Noellesroles.id("adventurer");
    public static final ResourceLocation SALTED_FISH_ID = Noellesroles.id("salted_fish");
    // 归途旅人角色 ID
    public static final ResourceLocation RETURN_TRAVELER_ID = Noellesroles.id("return_traveler");
    // 裂隙行者角色 ID
    public static final ResourceLocation RIFT_WALKER_ID = Noellesroles.id("rift_walker");
    // 残疾患者角色 ID
    public static final ResourceLocation DISABLED_PATIENT_ID = Noellesroles.id("disabled_patient");
    // 皮革噶的角色 ID
    public static final ResourceLocation LEATHER_PIG_ID = Noellesroles.id("leather_pig");
    // 特码头角色 ID
    public static final ResourceLocation TOMATO_HEAD_ID = Noellesroles.id("tomato_head");
    // 幻灵角色 ID
    public static final ResourceLocation PHANTOM_SPIRIT_ID = BounsRoles.id("phantom_spirit");
    // 张天使角色 ID
    public static final ResourceLocation ZHANG_ANGEL_ID = BounsRoles.id("zhang_angel");
    // 野人角色 ID
    public static final ResourceLocation BARBARIAN_ID = BounsRoles.id("barbarian");
    // 亡灵之主角色 ID
    public static final ResourceLocation UNDEAD_LORD_ID = Noellesroles.id("undead_lord");

    // 悍匪角色 ID
    public static final ResourceLocation GANGSTERS_ID = Noellesroles.id("gangsters");
    // 钳工角色 ID
    public static final ResourceLocation FITTER_ID = Noellesroles.id("fitter");

    // 杀手阵营角色 ID
    public static ResourceLocation MORPHLING_ID = Noellesroles.id("morphling");
    public static ResourceLocation PARTY_KILLER_ID = Noellesroles.id("party_killer");
    public static ResourceLocation PHANTOM_ID = Noellesroles.id("phantom");
    public static ResourceLocation SWAPPER_ID = Noellesroles.id("swapper");
    public static ResourceLocation EXECUTIONER_ID = Noellesroles.id("executioner");
    public static ResourceLocation SHOOTING_FRENZY_ID = Noellesroles.id("shooting_frenzy");
    public static ResourceLocation GAMBLER_ID = Noellesroles.id("gambler");
    public static ResourceLocation TAMER_ID = Noellesroles.id("tamer");
    public static ResourceLocation HUNTER_ID = Noellesroles.id("hunter");
    public static ResourceLocation POISONER_ID = Noellesroles.id("poisoner");
    public static ResourceLocation SPELLBREAKER_ID = Noellesroles.id("spellbreaker");
    public static ResourceLocation LEADER_ID = Noellesroles.id("leader");
    public static final ResourceLocation LENDER_ID = Noellesroles.id("lender");
    public static final ResourceLocation INSURANCE_ID = Noellesroles.id("insurance");
    public static final ResourceLocation ECHO_LISTENER_ID = BounsRoles.id("echo_listener");

    public static ResourceLocation LOCKSMITH_ID = Noellesroles.id("locksmith");
    public static ResourceLocation EXAMPLER_ID = Noellesroles.id("exampler");
    public static final ResourceLocation NINJA_ID = Noellesroles.id("ninja");
    public static final ResourceLocation NIAOSHOU_SHOU_ID = BounsRoles.id("niaoshoushou");

    public static ResourceLocation INSANE_KILLER_ID = Noellesroles
            .id("the_insane_damned_paranoid_killer");
    public static ResourceLocation DELAYER_ID = Noellesroles.id("delayer");

    public static final ResourceLocation CONSPIRATOR_ID = Noellesroles.id("conspirator");
    public static final ResourceLocation CLEANER_ID = Noellesroles.id("cleaner");
    public static final ResourceLocation TRAPPER_ID = Noellesroles.id("trapper");
    public static final ResourceLocation BOMBER_ID = Noellesroles.id("bomber");
    public static final ResourceLocation LOST_KILLER_ID = Noellesroles.id("lost_killer");
    public static final ResourceLocation MANIPULATOR_ID = Noellesroles.id("manipulator");
    public static final ResourceLocation BANDIT_ID = Noellesroles.id("bandit");
    public static final ResourceLocation BLOOD_FEUDIST_ID = Noellesroles.id("blood_feudist");
    public static final ResourceLocation GUEST_GHOST_ID = Noellesroles.id("guest_ghost");
    public static final ResourceLocation SILENCER_ID = Noellesroles.id("silencer");
    public static final ResourceLocation WATCHER_ID = Noellesroles.id("watcher");
    public static final ResourceLocation NATURE_SPIRIT_ID = Noellesroles.id("nature_spirit");
    public static final ResourceLocation YOULU_ID = Noellesroles.id("youlu");
    public static final ResourceLocation IMITATOR_ID = Noellesroles.id("imitator");
    public static final ResourceLocation NOSTALGIST_ID = Noellesroles.id("nostalgist");
    public static final ResourceLocation WRAITH_ASSASSIN_ID = Noellesroles.id("wraith_assassin");
    public static final ResourceLocation SCATTERER_ID = Noellesroles.id("scatterer");
    public static final ResourceLocation NAVIGATOR_ID = Noellesroles.id("navigator");

    // 中立阵营
    public static final ResourceLocation STALKER_ID = Noellesroles.id("stalker");
    public static final ResourceLocation ADMIRER_ID = Noellesroles.id("admirer");
    public static final ResourceLocation PUPPETEER_ID = Noellesroles.id("puppeteer");
    public static final ResourceLocation MONITOR_ID = Noellesroles.id("monitor");
    /** 中控员：平民阵营，可改造监控摄像头。 */
    public static final ResourceLocation CENTRAL_CONTROL_ID = Noellesroles.id("central_control");
    /** 灵界行者（Spark 联动职业）：平民阵营，灵魂离体。 */
    public static final ResourceLocation SPIRIT_WALKER_ID = Noellesroles.id("spirit_walker");
    /** 连环杀手（Spark 联动职业）：杀手阵营，随机锁定本能透视目标。 */
    public static final ResourceLocation SERIAL_KILLER_ID = Noellesroles.id("serial_killer");
    /** 规划大师（Spark 联动职业）：平民阵营，预知并推荐任务。 */
    public static final ResourceLocation PLANNER_ID = Noellesroles.id("planner");
    public static final ResourceLocation COMMANDER_ID = Noellesroles.id("commander");
    public static final ResourceLocation RECORDER_ID = Noellesroles.id("recorder");
    public static ResourceLocation VULTURE_ID = Noellesroles.id("vulture");
    public static ResourceLocation PELICAN_ID = Noellesroles.id("pelican");
    public static ResourceLocation GODFATHER_ID = Noellesroles.id("godfather");
    public static ResourceLocation MAFIOSO_ID = Noellesroles.id("mafioso");
    public static ResourceLocation JANITOR_ID = Noellesroles.id("janitor");
    public static ResourceLocation NUTRITIONIST_ID = Noellesroles.id("nutritionist");
    public static ResourceLocation PARASOL_ID = Noellesroles.id("parasol");
    public static final ResourceLocation NIAN_SHOU_ID = Noellesroles.id("nianshou");
    public static final ResourceLocation OLDMAN_ID = Noellesroles.id("oldman");
    public static final ResourceLocation THIEF_ID = Noellesroles.id("thief");
    public static final ResourceLocation MERCENARY_ID = Noellesroles.id("mercenary");
    public static final ResourceLocation WARLOCK_ID = Noellesroles.id("warlock");
    public static final ResourceLocation DREAM_ID = Noellesroles.id("dream");
    public static final ResourceLocation EMBALMER_ID = Noellesroles.id("embalmer");
    public static final ResourceLocation SKINCRAWLER_ID = Noellesroles.id("skincrawler");
    public static final ResourceLocation CANDLE_BEARER_ID = Noellesroles.id("candlebearer");
    public static final ResourceLocation RAVEN_ID = Noellesroles.id("raven");
    public static final ResourceLocation DAYWALKER_ID = Noellesroles.id("daywalker");
    public static final ResourceLocation REASONER_ID = Noellesroles.id("reasoner");
    public static final ResourceLocation AMON_ID = Noellesroles.id("amon");
    public static final ResourceLocation VOICE_CHANGER_ID = Noellesroles.id("voice_changer");
    public static final ResourceLocation DOOMED_SINNER_ID = Noellesroles.id("doomed_sinner");
    public static final ResourceLocation LIN_FAMILY_ID = Noellesroles.id("lin_family");
    public static final ResourceLocation FORTUNETELLER_ID = Noellesroles.id("fortuneteller");
    // 占卜家角色 ID
    public static final ResourceLocation DIVINER_ID = Noellesroles.id("diviner");
    // 疫使 ID - 杀手方中立
    public static final ResourceLocation INFECTED_ID = Noellesroles.id("infected");
    public static final ResourceLocation FAKE_STEVE_ID = BounsRoles.id("fake_steve");
    public static final ResourceLocation COMMAND_BLOCK_ID = Noellesroles.id("command_block");
    public static final ResourceLocation STONE_MAN_ID = Noellesroles.id("stone_man");
    public static final ResourceLocation HIM_ID = Noellesroles.id("him");
    public static final ResourceLocation ERROR_404_ID = Noellesroles.id("error_404");
    public static final ResourceLocation ENTITY_303_ID = Noellesroles.id("entity_303");
    public static final ResourceLocation ENTITY_NULL_ID = Noellesroles.id("entity_null");
    public static final ResourceLocation FARLANDS_ID = Noellesroles.id("farlands");
    public static final ResourceLocation WHITE_EYES_ID = Noellesroles.id("white_eyes");
    public static final ResourceLocation STRINGER_ID = Noellesroles.id("stringer");
    public static final ResourceLocation PAPER_DOLL_ID = Noellesroles.id("paper_doll");
    public static final ResourceLocation MUSTARD_ID = Noellesroles.id("mustard");
    public static final ResourceLocation MUSTARD_PUPPET_ID = Noellesroles.id("mustard_puppet");
    public static final ResourceLocation PENDULUM_ID = Noellesroles.id("pendulum");
    public static final ResourceLocation CANDLE_SHADE_ID = Noellesroles.id("candle_shade");
    public static final ResourceLocation DREADLORD_ID = Noellesroles.id("dreadlord");
    public static final ResourceLocation ABNORMAL_ID = Noellesroles.id("abnormal");
    public static final ResourceLocation STEVE_ID = Noellesroles.id("steve");

    // 葬仪 ID - 杀手方中立
    public static final ResourceLocation MORTICIAN_BODYMAKER_ID = Noellesroles.id("mortician_bodymaker");

    // 幻音师 ID - 杀手方中立
    public static final ResourceLocation PHANTOM_MUSICIAN_ID = Noellesroles.id("musician_phantom");
    public static final ResourceLocation CUPID_ID = Noellesroles.id("cupid");
    public static final ResourceLocation SILVER_WING_ID = Noellesroles.id("silver_wing");

    public static final ResourceLocation WAYFARER_ID = Noellesroles.id("wayfarer");
    // 骷髅 - PEAK 爬山图专属中立，只能由骸骨之书复活得到
    public static final ResourceLocation SKELETON_ID = Noellesroles.id("skeleton");
    // 雪傀儡 - 只在有「保暖值」状态栏的地图刷新的好人方中立
    public static final ResourceLocation SNOW_GOLEM_ID = Noellesroles.id("snow_golem");
    // 金属怪 - 杀手方中立，化身钢卷滚动撞击
    public static final ResourceLocation METAL_MONSTER_ID = Noellesroles.id("metal_monster");
    public static final ResourceLocation DIO_ID = Noellesroles.id("dio");
    public static final ResourceLocation JOJO_ID = Noellesroles.id("jojo");

    // 愚者 (好人阵营)
    public static final ResourceLocation THE_FOOL_ID = Noellesroles.id("the_fool");
    // 黑白 (中立阵营)
    public static final ResourceLocation MONOKUMA_ID = Noellesroles.id("monokuma");

    /**
     * 飞行员角色 - 平民阵营
     * - 属于平民阵营 (isInnocent = true)
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 真实心情系统
     * - 标准冲刺时间
     * - 在计分板上显示
     * - 与影隼绑定生成
     * - 仅在空港(areas_konggang)生成
     * - 可在商店花费175金币购买喷气背包
     * - 技能：按下技能键脱下喷气背包
     */
    public static SRERole PILOT = TMMRoles.registerRole(new NormalRole(
            PILOT_ID, // 角色 ID
            new Color(135, 206, 250).getRGB(), // 天空蓝色 - 代表飞行员/航空
            true, // isInnocent = 平民阵营
            false, // canUseKiller = 无杀手能力
            SRERole.MoodType.REAL, // 真实心情
            TMMRoles.CIVILIAN.getMaxSprintTime(), // 标准冲刺时间
            false // 显示计分板
    )).setCanSeeCoin(true).setCanBeRandomedByOtherRoles(false)
            .setSpecialMapRole(MapSpecialFeatures.FLY).setDefaultMax(0)
            .setRoleData(PilotRoleData::new);

    // 更夫角色 ID
    public static final ResourceLocation WATCHMAN_ID = Noellesroles.id("watchman");

    /**
     * 更夫 - 平民阵营
     * - 属于平民阵营 (isInnocent = true)
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 真实心情系统、标准冲刺时间
     * - 可以透视到游戏时间 (canSeeTime = true)
     * - 技能「敲钟」：按下技能键敲钟，使附近玩家短暂透视游戏时间 15 秒（CD 90 秒）
     * - 商店：锣（100）、梆（100），每次购买价格 +25（冷却固定 120 秒）
     * - 职业相关规则全部集中在 WatchmanRole / WatchmanRoleData 里
     */
    public static SRERole WATCHMAN = TMMRoles.registerRole(new WatchmanRole(
            WATCHMAN_ID, // 角色 ID
            new Color(96, 112, 200).getRGB(), // 夜幕蓝 - 代表更夫/夜间报时
            true, // isInnocent = 平民阵营
            false, // canUseKiller = 无杀手能力
            SRERole.MoodType.REAL, // 真实心情
            TMMRoles.CIVILIAN.getMaxSprintTime(), // 标准冲刺时间
            true // 可以透视游戏时间
    ))
            .setCanSeeCoin(true)
            .setCanBeRandomedByOtherRoles(true)
            .setRoleData(WatchmanRoleData::new)
            .setAddedVersion("4.4");

    // 裁缝角色 ID
    public static final ResourceLocation TAILOR_ID = Noellesroles.id("tailor");

    /**
     * 裁缝 - 平民阵营
     * - 属于平民阵营 (isInnocent = true)
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 真实心情系统、标准冲刺时间
     * - 开局自带一根缝纫针和一个毛线球
     * - 缝纫针长按右键玩家 5 秒，消耗一个毛线球为其编织一件「裁缝的衣服」（随机颜色的皮革胸甲）
     * - 身着「裁缝的衣服」：受到非 forcekill 的击杀有 5% 概率被衣服抵挡（衣服破损消失），
     *   攻击者主手物品进入冷却时额外 +5 秒，且保暖值不再自然下降
     * - 商店：毛线球初始 75 金币、每次购买 +50；缝纫针 25 金币（物品栏中没有时才可购买）
     * - 职业相关规则全部集中在 TailorRole / TailorRoleData / TailorClothesHandler 里
     */
    public static SRERole TAILOR = TMMRoles.registerRole(new TailorRole(
            TAILOR_ID, // 角色 ID
            new Color(224, 122, 144).getRGB(), // 裁缝粉 - 代表毛线/布料
            true, // isInnocent = 平民阵营
            false, // canUseKiller = 无杀手能力
            SRERole.MoodType.REAL, // 真实心情
            TMMRoles.CIVILIAN.getMaxSprintTime(), // 标准冲刺时间
            false // 不显示计时
    ))
            .setCanSeeCoin(true)
            .setCanBeRandomedByOtherRoles(true)
            .setRoleData(TailorRoleData::new)
            .setAddedVersion("4.5");

    /**
     * 影隼角色 - 杀手阵营
     * - 属于杀手阵营 (isInnocent = false, canUseKiller = true)
     * - 假心情系统
     * - 无限体力 (Integer.MAX_VALUE)
     * - 在计分板上隐藏
     * - 与飞行员绑定生成
     * - 仅在空港(areas_konggang)生成
     * - 商店：刀(130g)、飞刀(200g)、跳跃提升2(180g, 30秒)、手榴弹(350g)、撬棍(35g)、撬锁器(100g)
     * - 技能：掠食
     * - 开局60秒冷却
     * - 使用后获得20秒创造模式飞行
     * - 浮空时获得1层临时护盾（被打掉就没了）
     * - 技能持续20秒，冷却240秒
     * - 死亡后为所有存活杀手提供喷气背包
     */
    public static SRERole SHADOW_FALCON = TMMRoles.registerRole(new NormalRole(
            SHADOW_FALCON_ID, // 角色 ID
            new Color(47, 79, 79).getRGB(), // 暗灰色 - 代表影隼的隐匿
            false, // isInnocent = 非平民阵营（杀手）
            true, // canUseKiller = 有杀手能力
            SRERole.MoodType.FAKE, // 假心情
            Integer.MAX_VALUE, // 无限体力
            true // 隐藏计分板
    )).setCanSeeCoin(true).setCanBeRandomedByOtherRoles(false)
            .setSpecialMapRole(MapSpecialFeatures.FLY).setDefaultMax(1)
            .setRoleData(ShadowFalconRoleData::new);

    /**
     * 肉汁角色 - 乘客阵营
     * - 属于乘客阵营 (isInnocent = true)
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 真实心情系统
     * - 标准冲刺时间
     * - 在计分板上显示
     * - 被动技能：san值消耗较慢
     * - 自带 mood_drain_reduction 效果等级2（减少60% san消耗）
     * - 被动技能：无碰撞
     * - 自带 no_collide 效果，无需担心被玩家碰撞卡位
     * - 被动技能：独处保护
     * - 杀手/中立只能在与你单独相处时击杀你
     * - 条件：4格半径范围内（y轴为3格）没有其他好人
     * - 必须判断造成伤害的来源是否来自非乘客阵营
     * - 被动技能：悬赏
     * - 每完成一个任务会增加自己40金币的悬赏
     * - HUD显示当前悬赏金额
     * - 杀手击杀你会获得所有悬赏
     * - 提示：请尽量通过非任务的方式回复san值
     */
    public static SRERole MEATBALL = TMMRoles
            .registerRole(new org.agmas.noellesroles.game.roles.innocence.meatball.MeatballRole(
                    MEATBALL_ID, // 角色 ID
                    new Color(205, 133, 63).getRGB(), // 棕色 - 代表肉汁
                    true, // isInnocent = 乘客阵营
                    false, // canUseKiller = 无杀手能力
                    SRERole.MoodType.REAL, // 真实心情
                    TMMRoles.CIVILIAN.getMaxSprintTime(), // 标准冲刺时间
                    false // 不隐藏计分板
            ).addEffect(
                    new MobEffectInstance(
                            ModEffects.MOOD_DRAIN_REDUCTION,
                            30 * 20, // 持续时间 30s（tick），ambient=true时自动续期
                            0,
                            true, // ambient（环境效果，如信标）
                            false, // showParticles（显示粒子）
                            false // showIcon（显示图标）
                    ))
                    .addEffect(
                            new MobEffectInstance(
                                    ModEffects.NO_COLLIDE,
                                    60 * 20, // 持续时间 60s（tick），ambient=true时自动续期
                                    0,
                                    true, // ambient（环境效果，如信标）
                                    false, // showParticles（显示粒子）
                                    false // showIcon（显示图标）
                            )))
            .setCanSeeCoin(true).setRoleData(MeatballRoleData::new).setDefaultMax(1)
            .setCanBeRandomedByOtherRoles(false)
            .setDefaultEnableChance(2500).setDefaultEnableNeededPlayerCount(12);

    /**
     * 前锋角色 - 平民阵营
     */
    public static SRERole STRIKER = TMMRoles.registerRole(
            new StrikerRole(STRIKER_ID, new Color(245, 158, 11).getRGB()))
            .setCanSeeCoin(true)
            .setRoleData(org.agmas.noellesroles.role_data.innocence.StrikerRoleData::new)
            .setDefaultMax(1);

    /**
     * 殡仪员角色 - 平民阵营
     * - 属于乘客阵营 (isInnocent = true)
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 真实心情系统
     * - 标准冲刺时间
     * - 在计分板上显示
     * - 被动技能：透视物品掉落物
     * - 10格范围内（y轴3格）的物品掉落物发光
     * - 技能：搜刮尸体
     * - 打开尸体的物品栏
     * - 最多拿取2个物品
     * - 无法拿取命令方块（普通、循环、连锁）
     * - 拿取后物品放到物品栏，关闭页面
     * - 无法再次打开已打开过的尸体
     * - CD 240秒
     */
    public static SRERole MORTICIAN = TMMRoles.registerRole(new MorticianRole(
            MORTICIAN_ID, // 角色 ID
            new Color(105, 105, 105).getRGB(), // 深灰色 - 代表殡仪员
            true, // isInnocent = 平民阵营
            false, // canUseKiller = 无杀手能力
            SRERole.MoodType.REAL, // 真实心情
            TMMRoles.CIVILIAN.getMaxSprintTime(), // 标准冲刺时间
            false // 不隐藏计分板
    )).setCanSeeCoin(true).setRoleData(MorticianRoleData::new).setDefaultMax(1);

    /**
     * 大侦探角色 - 平民阵营
     * 对着尸体右键开始短时勘察（需静止），记下死亡时间并随机一条凶手碎片线索。
     * 推理之书按凶手分页；线索 ≥ 3 条时可选择查明方位或生死。
     * 对亡语杀手伪装尸体在勘察开始时揭穿。
     */
    public static SRERole GREAT_DETECTIVE = TMMRoles.registerRole(new GreatDetectiveRole(
            GREAT_DETECTIVE_ID, // 角色 ID
            new Color(72, 61, 139).getRGB(), // 暗紫蓝 - 名侦探
            true, // isInnocent = 平民阵营
            false, // canUseKiller = 无杀手能力
            SRERole.MoodType.REAL, // 真实心情
            TMMRoles.CIVILIAN.getMaxSprintTime(), // 标准冲刺时间
            false // 不隐藏计分板
    )).setRoleData(GreatDetectiveRoleData::new).setDefaultMax(1);

    /**
     * 通灵师角色 - 平民阵营
     * 对着尸体花费 150 金币，在 20 秒内询问死者。
     * 死者会被强制传送到尸体上，并以四个固定选项作答。
     */
    public static SRERole MEDIUM = TMMRoles.registerRole(new NormalRole(
            MEDIUM_ID,
            new Color(92, 78, 168).getRGB(),
            true,
            false,
            SRERole.MoodType.REAL,
            TMMRoles.CIVILIAN.getMaxSprintTime(),
            false)).setCanSeeCoin(true).setRoleData(MediumRoleData::new).setDefaultMax(1)
            .setAddedVersion("4.4");

    /**
     * 建筑师角色 - 平民阵营
     * - 属于乘客阵营 (isInnocent = true)
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 真实心情系统
     * - 标准冲刺时间
     * - 在计分板上显示
     * - 技能：建造模式（默认）- 按技能键在自身位置建造一堵客户端墙
     * - 墙长4格高3格厚1格，沿视角朝向垂直建造
     * - 只替换空气方块
     * - 墙会在25秒后消失
     * - 技能冷却45秒，开局120秒冷却
     * - 技能：拆除模式 - 按技能键拆除墙体，无冷却
     * - 蹲下按技能键切换模式（不受冷却影响）
     * - 游戏结束时清除所有客户端墙
     */
    public static SRERole BUILDER = TMMRoles.registerRole(new NormalRole(
            BUILDER_ID, // 角色 ID
            new Color(205, 133, 63).getRGB(), // 铜棕色 - 代表建筑师/砖块
            true, // isInnocent = 平民阵营
            false, // canUseKiller = 无杀手能力
            SRERole.MoodType.REAL, // 真实心情
            TMMRoles.CIVILIAN.getMaxSprintTime(), // 标准冲刺时间
            false // 不隐藏计分板
    )).setCanSeeCoin(true).setRoleData(BuilderRoleData::new).setDefaultMax(1)
            .setDefaultEnableChance(7000).setDefaultEnableNeededPlayerCount(12);

    /**
     * 玉将军（平民阵营）。
     * 飞踢（X 技能）：向视线方向位移约五格，可踹开沿途任意房门；踢中目标将其击退两格，
     * 击退撞墙眩晕 4 秒、否则 2 秒，并附加减速 5 秒；命中有概率使目标变老人（无法购买轮椅），
     * 踢得越多概率越高（1%→2%→4%→8% 封顶）。释放后清空自身体力条。冷却 35 秒。
     */
    public static SRERole JADE_GENERAL = TMMRoles.registerRole(new EggRole(
            JADE_GENERAL_ID, // 角色 ID
            new Color(0, 168, 107).getRGB(), // 玉绿色
            true, // isInnocent = 平民阵营
            false, // canUseKiller = 无杀手能力
            SRERole.MoodType.REAL, // 真实心情
            TMMRoles.CIVILIAN.getMaxSprintTime(), // 标准冲刺时间
            false // 不隐藏计分板
    )).setCanSeeCoin(true).setRoleData(JadeGeneralRoleData::new).setDefaultMax(1)
            .setDefaultEnableChance(9000).setDefaultEnableNeededPlayerCount(8);

    /**
     * 巫师（杀手阵营）。开局携带法杖与魔药；所有金币收入转化为魔素（bossbar）。
     * 法杖：右键蓄力火焰箭（最多贯穿 2 名、命中即死），左键击退；魔药：大量魔素 + 60 秒一次攻击免疫。
     * 法术池（潜行+技能键切换，技能键释放）：盔甲护身 / 冰霜震慑 / 笼罩暗影 / Explosion!。
     */
    public static SRERole WIZARD = TMMRoles.registerRole(new NormalRole(
            WIZARD_ID, // 角色 ID
            new Color(123, 104, 238).getRGB(), // 紫罗兰 - 魔法
            false, // isInnocent = 杀手阵营
            true, // canUseKiller = 杀手能力
            SRERole.MoodType.FAKE, // 假心情
            Integer.MAX_VALUE, // 无限冲刺
            true // 隐藏计分板
    )).setCanSeeCoin(false).setRoleData(WizardRoleData::new).setCanBeRandomedByOtherRoles(false)
            .setNoCoinSystem(true) // 不拥有金币系统，金币数始终为 0
            .setDefaultMax(1).setDefaultEnableChance(2500);

    /** 魔法学徒：特殊警长。法杖法术由独立魔力池驱动，金币收入仍保留为被动收入。 */
    public static SRERole MAGIC_APPRENTICE = TMMRoles.registerRole(new MagicApprenticeRole(
            MAGIC_APPRENTICE_ID, new Color(62, 143, 210).getRGB(), true, false,
            SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), false))
            .setVigilanteTeam(true).setSpecialVigilante(true).setCanSeeCoin(true)
            .setCanAutoAddMoney(true)
            .setRoleData(org.agmas.noellesroles.role_data.vigilante.MagicApprenticeRoleData::new)
            .setDefaultMax(1).setDefaultEnableChance(5000);

    /**
     * 亡灵之主（杀手阵营，控场 / 滚雪球）。
     * 右键尸体发动【亡者复苏】将其转化为无意识亡灵（最多同时 3 个，45 秒冷却）。
     * 亡灵追击活人并以攻击累积感染值，满值 3 秒后死亡并转化为新的亡灵。
     * 专属商店：亡灵延命药剂 / 瘟疫之雾 / 亡者召唤符 / 感染增幅器 / 灵魂锁链 / 时之沙漏。
     */
    public static SRERole UNDEAD_LORD = TMMRoles.registerRole(
            new UndeadLordRole(
                    UNDEAD_LORD_ID, // 角色 ID
                    new Color(148, 0, 211).getRGB(), // 灰紫色 - 亡灵
                    false, // isInnocent = 杀手阵营
                    true, // canUseKiller = 有杀手能力
                    SRERole.MoodType.FAKE, // 假心情
                    Integer.MAX_VALUE, // 无限冲刺
                    true // 隐藏计分板
            )).setCanSeeCoin(true).setRoleData(UndeadLordRoleData::new)
            .setCanBeRandomedByOtherRoles(false).setDefaultMax(1).setDefaultEnableChance(5000)
            .setDefaultEnableNeededPlayerCount(12);

    public static SRERole GUEST_GHOST = TMMRoles.registerRole(new NormalRole(
            GUEST_GHOST_ID, // 角色 ID
            new Color(175, 245, 130).getRGB(), // 不知道啥颜色
            true, // isInnocent = 非乘客阵营（杀手）
            false, // canUseKiller = 有杀手能力
            SRERole.MoodType.REAL, // 假心情
            TMMRoles.CIVILIAN.getMaxSprintTime(), // 无限冲刺时间
            true // 隐藏计分板
    )).setCanSeeCoin(true).setOccupiedRoleCount(2).setVigilanteTeam(true).setCanBeRandomedByOtherRoles(false)
            .setSpecialMapRole(MapSpecialFeatures.QIYUCUN).setDefaultMax(0);
    public static SRERole MA_CHEN_XU = TMMRoles.registerRole(
            new org.agmas.noellesroles.game.roles.killer.ma_chen_xu.SackGhostRole())
            .setRoleData(MaChenXuRoleData::new).setCanSeeCoin(true).setOccupiedRoleCount(2)
            .setCanBeRandomedByOtherRoles(false).setSpecialMapRole(MapSpecialFeatures.QIYUCUN)
            .setDefaultMax(1).setDefaultEnableNeededPlayerCount(18).setToggledOnInstinctType(
                    InstinctType.customWithFunction((self, target, selfRole, targetRole) -> {
                        MaChenXuRoleData macComp = RoleData.getNullable(MaChenXuRoleData.class,
                                self);
                        if (macComp != null && macComp.otherworldActive) {
                            return InstinctType.NONE;
                        }
                        return InstinctType.DEFAULT;
                    }));

    // DIO 迪奥
    public static SRERole DIO = TMMRoles.registerRole(new EggRole(
            DIO_ID, // 角色 ID
            new Color(255, 215, 0).getRGB(), // 黄色 - 代表 DIO 的金色气场
            false, // isInnocent = 非乘客阵营（杀手）
            true, // canUseKiller = 杀手能力
            SRERole.MoodType.FAKE, // 真实心情
            Integer.MAX_VALUE, // 无限冲刺时间
            true // 不隐藏计分板
    )).setCanSeeCoin(true).setRoleData(DIORoleData::new).setOccupiedRoleCount(2).setCanSeeBodyDeathReason(true)
            .setCanBeRandomedByOtherRoles(false).setDefaultMax(1);
    // JOJO 承太郎
    public static SRERole JOJO = TMMRoles.registerRole(new EggRole(
            JOJO_ID, // 角色 ID
            Color.YELLOW.getRGB(),
            true, // isInnocent = 非乘客阵营（杀手）
            false, // canUseKiller = 杀手能力
            SRERole.MoodType.REAL, // 真实心情
            TMMRoles.CIVILIAN.getMaxSprintTime(),
            false // 不隐藏计分板
    )).setCanSeeCoin(true).setVigilanteTeam(true).setCanBeRandomedByOtherRoles(false).setDefaultMax(0)
            .setCanSetSpawnInfoInConfig(false).setCanPickUpRevolver(true);
    // 欧拉一拳的连打状态不再挂在职业数据上（改为 OraPunchManager 按 UUID 维护），
    // 这样任何职业拿到欧拉一拳都能用，所以这里不再 setRoleData。

    // ==================== 已注册角色定义 ====================
    // 乘客阵营角色
    // 狼：小镇做题家
    public static SRERole EXAMPLER = TMMRoles.registerRole(
            new EggRole(EXAMPLER_ID, new Color(213, 95, 214).getRGB(),
                    false, true, SRERole.MoodType.FAKE,
                    Integer.MAX_VALUE, true))
            .setCanSeeCoin(true)
            .setCanSeeTeammateKillerRole(true)
            .setCanUseInstinctAndNightVision(true)
            .setDefaultMax(1)
            .setDefaultEnableNeededPlayerCount(12)
            .setDefaultEnableChance(400);

    // 好人：锁匠
    public static SRERole LOCKSMITH = TMMRoles.registerRole(
            new NormalRole(LOCKSMITH_ID, new Color(100, 200, 200).getRGB(),
                    true, false, SRERole.MoodType.REAL,
                    TMMRoles.CIVILIAN.getMaxSprintTime(), false))
            .setCanSeeCoin(true).setRoleData(LocksmithInspirationRoleData::new)
            .setCanSetSpawnInfoInConfig(true)
            .setDefaultMax(0);

    public static SRERole OLDMAN = TMMRoles.registerRole(
            new ExtraEffectRole(OLDMAN_ID, new Color(112, 146, 190).getRGB(),
                    true, false, SRERole.MoodType.REAL,
                    TMMRoles.CIVILIAN.getMaxSprintTime(), false).addEffect(
                            new MobEffectInstance(
                                    ModEffects.LIMP,
                                    30 * 20, // 持续时间 60s（tick）
                                    0, // 等级（0 = 缓慢 I）
                                    true, // ambient（环境效果，如信标）
                                    false, // showParticles（显示粒子）
                                    true // showIcon（显示图标）
                            )))
            .setCanSeeCoin(true);
    // 算命大师
    public static SRERole FORTUNETELLER = TMMRoles.registerRole(
            new NormalRole(FORTUNETELLER_ID, new Color(239, 228, 176).getRGB(),
                    true, false, SRERole.MoodType.REAL,
                    TMMRoles.CIVILIAN.getMaxSprintTime(), false))
            .setCanSeeCoin(true).setCanSeeTime(false).setRoleData(FortunetellerRoleData::new);

    /**
     * 占卜家。
     */
    public static SRERole DIVINER = TMMRoles.registerRole(
            new NormalRole(DIVINER_ID, new Color(148, 0, 211).getRGB(), // 紫水晶色
                    true, false, SRERole.MoodType.REAL,
                    TMMRoles.CIVILIAN.getMaxSprintTime(), false))
            .setCanSeeCoin(true).setRoleData(DivinerRoleData::new)
            .setDefaultEnableChance(6000);

    public static SRERole SALTED_FISH = TMMRoles.registerRole(
            new NormalRole(SALTED_FISH_ID, new Color(255, 184, 87).getRGB(),
                    true, false, SRERole.MoodType.REAL,
                    TMMRoles.CIVILIAN.getMaxSprintTime(), false))
            .setCanSeeCoin(true)
            .setRoleData(SaltedFishRoleData::new)
            .setDefaultMax(1)
            .setDefaultEnableChance(5000);

    /**
     * 归途旅人（乘客阵营）。
     * - 拥有两个可切换技能「旧日渡口」「末班车」，玩法见 {@code ReturnTravelerRoleData}。
     * - 旧日渡口：把附近最近的 2 名玩家拉入里世界 10 秒，结束后自身隐匿 15 秒。
     * - 末班车：一局一次，把 12 格内除自己外的玩家拉入里世界 30 秒，期间再次按键转为平民。
     */
    public static SRERole RETURN_TRAVELER = TMMRoles.registerRole(
            new EggRole(RETURN_TRAVELER_ID, new Color(120, 200, 180).getRGB(), // 青碧色 - 归途旅人
                    true, false, SRERole.MoodType.REAL,
                    TMMRoles.CIVILIAN.getMaxSprintTime(), false))
            .setCanSeeCoin(true)
            .setRoleData(ReturnTravelerRoleData::new)
            .setDefaultMax(1)
            .setDefaultEnableChance(4000);

    /**
     * 裂隙行者（乘客阵营）。
     * - 技能【进入裂隙】：消耗 125 金币，2 秒前摇后进入裂隙 15 秒。
     * - 前摇期间被杀死则技能不生效。
     * - 技能期间获得隔离、隐身、无敌、速度 IV，并触发破镜重圆世界崩裂。冷却 90 秒。
     */
    public static SRERole RIFT_WALKER = TMMRoles.registerRole(
            new NormalRole(RIFT_WALKER_ID, new Color(140, 120, 180).getRGB(),
                    true, false, SRERole.MoodType.REAL,
                    TMMRoles.CIVILIAN.getMaxSprintTime(), false))
            .setCanSeeCoin(true)
            .setRoleData(RiftWalkerRoleData::new)
            .setDefaultMax(1)
            .setDefaultEnableChance(4000)
            .setAddedVersion("4.4");

    /**
     * 残疾患者（乘客阵营）。
     * - 每 70 秒获得一种永久负面药水，并获得 100 金币。
     * - 商店：一次性手枪 300、弱效护盾试剂 500、劣质开锁器 200。
     */
    public static SRERole DISABLED_PATIENT = TMMRoles.registerRole(
            new NormalRole(DISABLED_PATIENT_ID, new Color(168, 148, 128).getRGB(),
                    true, false, SRERole.MoodType.REAL,
                    TMMRoles.CIVILIAN.getMaxSprintTime(), false))
            .setCanSeeCoin(true)
            .setRoleData(DisabledPatientRoleData::new)
            .setDefaultMax(1)
            .setDefaultEnableChance(4000)
            .setAddedVersion("4.4");

    /**
     * 皮革噶的 - 平民阵营
     * - 被动：模型变成一头猪
     * - 技能（G）：消耗 150 金币进入疯魔模式 30 秒，开启直觉并获得速度 III，
     * 期间播放神秘追杀音效（Dream带带带！）
     */
    public static SRERole LEATHER_PIG = TMMRoles.registerRole(
            new EggRole(LEATHER_PIG_ID, new Color(255, 158, 170).getRGB(),
                    true, false, SRERole.MoodType.REAL,
                    TMMRoles.CIVILIAN.getMaxSprintTime(), false)
                    .setRoleData(LeatherPigRoleData::new))
            .setCanSeeCoin(true)
            .setDefaultMax(1)
            .setDefaultEnableChance(5000)
            .addBothRelatedRole(ModRoles.DREAM)
            .setCanBeRandomedByOtherRoles(false);

    /**
     * 幻灵 - 好人方中立
     * - 外形为悦灵，始终无碰撞，离地 1.2 格悬浮，空格可跳但会沉回；靠近其他玩家才能交流
     * - 技能：附身玩家头上 20 秒（冷却 60 秒）；附身期间可再按一次技能透视周围 10 格 2 秒
     * - 宿主被击杀时幻灵代死；宿主获得速度 I
     * - 杀手无法透视未骑乘的幻灵，可以透视骑在别人头上的幻灵
     * - 幻灵与好人互杀会触发小脑惩罚；无法附身隐身目标
     * - 与阴谋家互斥生成
     */
    public static SRERole PHANTOM_SPIRIT = TMMRoles.registerRole(
            new EggRole(PHANTOM_SPIRIT_ID, new Color(90, 196, 208).getRGB(),
                    RoleType.NEUTRALS_FOR_INNOCENT, SRERole.MoodType.REAL,
                    TMMRoles.CIVILIAN.getMaxSprintTime(), false)
                    .setRoleData(PhantomSpiritRoleData::new))
            .setCanSeeCoin(true)
            .setNeutralForInnocent(true)
            .setCanXiaonao(false)
            .setCanBeXiaonao(true)
            // 其它独立胜利中立无需击杀幻灵即可完成结算（与黑白、轮盘恶魔一致）
            .setNotCountedInOtherRoleVictory(true)
            .setDefaultMax(1)
            .setDefaultEnableChance(2000)
            .setAddedVersion("4.4");

    /**
     * 张天使 - 平民中立（与乘客一同胜利）
     * - 每 10 秒吞电，使周围灯光闪烁
     * - 处于黑暗（亮度≤5 或关灯）时隐身并获得速度 I
     * - 积攒 10 次吞电后，花费 100 金币对准目标召雷：随机施加缓慢 II、失明+盲视、耳聋或腿瘸
     */
    public static SRERole ZHANG_ANGEL = TMMRoles.registerRole(
            new EggRole(ZHANG_ANGEL_ID, new Color(170, 200, 255).getRGB(),
                    RoleType.NEUTRALS_FOR_INNOCENT, SRERole.MoodType.REAL,
                    TMMRoles.CIVILIAN.getMaxSprintTime(), true)
                    .setRoleData(ZhangAngelRoleData::new))
            .setCanSeeCoin(true)
            .setDarknessImmune(true)
            .setDefaultMax(1)
            .setDefaultEnableChance(500)
            .setAddedVersion("4.4");

    /**
     * 野人 - 平民阵营。
     * 持有足够金币时首次被杀手击杀会进入 30 秒魔了形态；此期间只能用专属刀攻击中立与杀手。
     */
    public static SRERole BARBARIAN = TMMRoles.registerRole(
            new BarbarianRole(BARBARIAN_ID, new Color(106, 76, 48).getRGB(), true, false,
                    SRERole.MoodType.REAL,
                    TMMRoles.CIVILIAN.getMaxSprintTime(), false))
            .setRoleData(BarbarianRoleData::new)
            .setCanSeeCoin(true)
            .setDefaultMax(1)
            .setCanPickUpRevolver(false)
            .setInstinctType(InstinctType.DEFAULT, InstinctType.NONE)
            .setCanXiaonao(true)
            .setDefaultEnableNeededPlayerCount(18)
            .setDefaultEnableChance(4000);

    /**
     * 鸟兽兽 - 杀手阵营。
     * 通过冲刺获得速度、燃烧击杀后的尸体，利用巡飞弹、关灯和临时掩体进行追猎。
     */
    public static final SRERole NIAOSHOU_SHOU = TMMRoles.registerRole(
            new NiaoshoushouRole(NIAOSHOU_SHOU_ID, new Color(220, 70, 20).getRGB(),
                    false, true, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true)
                    .setRoleData(NiaoshoushouRoleData::new)
                    .setCanSeeCoin(true)
                    .setCanBeRandomedByOtherRoles(false)
                    .setDefaultMax(1)
                    .setOccupiedRoleCount(1)
                    .setDefaultEnableNeededPlayerCount(18)
                    .setDefaultEnableChance(1000));

    // 忍者
    public static final SRERole NINJA = TMMRoles.registerRole(
            new NinjaRole(
                    NINJA_ID,
                    new Color(44, 44, 44).getRGB(),
                    false, // 杀手阵营
                    true, // 有杀手能力
                    SRERole.MoodType.FAKE,
                    Integer.MAX_VALUE,
                    true)
                    .setRoleData(NinjaRoleData::new)
                    .setCanSeeCoin(true)
                    .setDefaultMax(1));

    /**
     * 怀旧者（杀手阵营）。
     * - 处于「里世界」时：视角灰白，对所有阵营隐身、奔跑无声无粒子、不可被看见/听见/攻击；
     * 但身处里世界无法击杀任何人，只能潜行/开锁/侦察。
     * - 商店仅出售撬锁器与刀。
     * - 当场上仅剩怀旧者一名杀手时，里世界崩塌，现身为普通杀手并可正常击杀。
     */
    public static SRERole NOSTALGIST = TMMRoles.registerRole(new NostalgistRole(
            NOSTALGIST_ID, // 角色 ID
            new Color(150, 160, 170).getRGB(), // 灰白色 - 代表里世界
            false, // isInnocent = 杀手阵营
            true, // canUseKiller = 有杀手能力
            SRERole.MoodType.FAKE, // 假心情
            Integer.MAX_VALUE, // 无限冲刺
            true // 隐藏计分板
    ).addEffect(new MobEffectInstance(ModEffects.NO_COLLIDE, 99999, 0, false, false, false)))
            .setRoleData(NostalgistRoleData::new).setCanSeeCoin(true)
            .setCanBeRandomedByOtherRoles(false).setDefaultMax(1).setDefaultEnableChance(2500)
            .setDefaultEnableNeededPlayerCount(12);

    public static SRERole WRAITH_ASSASSIN = TMMRoles.registerRole(new WraithAssassinRole(
            WRAITH_ASSASSIN_ID,
            new Color(49, 91, 124).getRGB(),
            false,
            true,
            SRERole.MoodType.FAKE,
            Integer.MAX_VALUE,
            true))
            .setRoleData(WraithAssassinRoleData::new)
            .setCanSeeCoin(true)
            .setCanUseInstinctAndNightVision(true)
            .setCanSeeTeammateKillerRole(true)
            .setCanBeRandomedByOtherRoles(false)
            .setDefaultMax(1)
            .setDefaultEnableChance(2500)
            .setDefaultEnableNeededPlayerCount(12);

    public static SRERole DELAYER = TMMRoles.registerRole(new NormalRole(
            DELAYER_ID,
            new Color(100, 100, 200).getRGB(), // 淡蓝紫色
            false, // 非乘客阵营
            true, // 有杀手能力
            SRERole.MoodType.FAKE,
            Integer.MAX_VALUE, // 无限冲刺 / 疲劳
            true // 隐藏计分板
    )).setRoleData(DelayerRoleData::new).setCanSeeCoin(true).setDefaultMax(1).setDefaultEnableChance(8000);
    public static SRERole ELF = TMMRoles.registerRole(
            new NormalRole(ELF_ID, new Color(106, 255, 179).getRGB(),
                    true, false, SRERole.MoodType.REAL,
                    TMMRoles.CIVILIAN.getMaxSprintTime(), false))
            .setVigilanteTeam(true).setCanSeeCoin(true).setCanPickUpRevolver(false).setCanAutoAddMoney(true)
            .setSpecialVigilante(true).setDefaultMax(1).setDefaultEnableChance(7000)
            .setRefreshableSpecialVigilante(1000, true)
            .setCanKillWithBowAndCrossbow(true)
            .setHiddenForRoleRotation(true);
    /**
     * 网警角色（警长阵营特殊巡警）
     * - 属于警长阵营 (isInnocent = true, setVigilanteTeam = true)
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 真实心情系统
     * - 与平民一致的体力，隐藏计分板
     * - 无金币系统，不显示金币
     * - 拥有被动游戏币收入（canAutoAddMiniGameToken），随时间自然获得游戏币
     * - 完成普通任务获得 1 个游戏代币；完成小游戏任务额外获得 1 个游戏代币
     * - 完成小游戏任务额外恢复 30% 理智；小游戏任务刷新不受轮换模式普通任务限制
     * - 商店使用小游戏代币依次购买 Dream 铁斧/钻石剑/重锤（见 RoleShopHandler）
     * - 用 Dream 武器击杀玩家后武器进入 20 秒冷却；死亡时武器掉落为左轮手枪
     */
    public static final ResourceLocation NET_COP_ID = Noellesroles.id("net_cop");
    public static SRERole NET_COP = TMMRoles.registerRole(
            new NormalRole(NET_COP_ID, 0x00BFD8,
                    true, false, SRERole.MoodType.REAL,
                    TMMRoles.CIVILIAN.getMaxSprintTime(), false))
            .setCanSeeCoin(false).setVigilanteTeam(true).setCanPickUpRevolver(false)
            .setSpecialVigilante(true).setDefaultMax(1).setDefaultEnableChance(6500)
            .setCanUseSpVanillaWeapon(true).setNoCoinSystem(true).setCanBeRandomedByOtherRoles(false)
            .setSpecialMapRolesCondition((t) -> t.contains(MapSpecialFeatures.CAN_JUMP)
                    && t.contains(MapSpecialFeatures.MINIGAME_QUEST))
            // 小游戏任务独立计算：不并入轮换派发，始终独立计时刷新
            .setIndependentMinigameTiming(true)
            .setCanAutoAddMiniGameToken(true)
            .setRoleData(NetCopRoleData::new);
    /**
     * 护士角色（平民阵营，与爆炸狂绑定生成）
     * - 属于平民阵营 (isInnocent = true)，真实心情，平民体力，看不到计时/计分板
     * - 每局最多 1 人，不会被其它职业随机到
     * - 始终能看到其它玩家的虚拟血量条；能透视 30 格内虚拟血量不满的玩家
     * - 因虚拟血量归零（dream_axe）死亡的尸体，自生成起 30 秒内可被护士透视
     * - 开局自带一个康复试剂；商店可购买康复药丸（50金币）与康复试剂（150金币）
     * - 规则集中在 NurseRole（game/roles/innocence/nurse）
     */
    public static final ResourceLocation NURSE_ID = Noellesroles.id("nurse");
    public static SRERole NURSE = TMMRoles.registerRole(new NurseRole(
            NURSE_ID, 0xE88BB0,
            true, false, SRERole.MoodType.REAL,
            TMMRoles.CIVILIAN.getMaxSprintTime(), false))
            .setDefaultMax(0)
            .setCanBeRandomedByOtherRoles(false)
            .setAddedVersion("4.4");
    /**
     * 爆炸狂角色（杀手阵营，与护士绑定生成）
     * - 属于杀手阵营 (isInnocent = false, canUseKiller = true)，假心情，无限体力，看得到计分板
     * - 可使用 Dream 武器（canUseSpVanillaWeapon）
     * - 初始物品：一把弩
     * - 商店：85 金币购买飞行时间为 3 的小型球状烟花火箭；
     *   其余为通用杀手商店去掉刀 / 左轮手枪 / 短管霰弹枪 / 疯狂模式（价格沿用配置项）
     * - 技能：将主手物品切换至副手（参考网警）
     * - 规则集中在 BoomManiacRole（game/roles/killer/boom_maniac）
     */
    public static final ResourceLocation BOOM_MANIAC_ID = Noellesroles.id("boom_maniac");
    public static SRERole BOOM_MANIAC = TMMRoles.registerRole(new BoomManiacRole(
            BOOM_MANIAC_ID, 0xD2572A,
            false, true, SRERole.MoodType.FAKE,
            -1, true))
            .setCanUseSpVanillaWeapon(true)
            .setDefaultMax(1)
            .setAddedVersion("4.4");
    public static final ResourceLocation GUARD_ID = Noellesroles.id("guard");
    public static SRERole GUARD = TMMRoles.registerRole(new NormalRole(GUARD_ID, new Color(170, 170, 170).getRGB(),
            true, false, SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), false) {
        @Override
        public TrueFalseResult onPickUpItem(Player player, ItemStack item) {
            if (item.is(TMMItemTags.GUNS)) {
                if (MCItemsUtils.hasItem(player, ModItems.BATON)) {
                    return TrueFalseResult.FALSE;
                }
            }
            return TrueFalseResult.PASS;
        }
    })
            .setCanSeeCoin(true)
            .setCanPickUpRevolver(true)
            .setCanAutoAddMoney(false)
            .setVigilanteTeam(true)
            .setRoleData(org.agmas.noellesroles.role_data.vigilante.GuardRoleData::new)
            .setDefaultMax(1)
            .setCanSetSpawnInfoInConfig(false);

    /** 突击兵：平民阵营，体力为平民的 1.6 倍，自带扑击手套。 */
    public static final ResourceLocation ASSAULT_TROOPER_ID = Noellesroles.id("assault_trooper");
    public static SRERole ASSAULT_TROOPER = TMMRoles.registerRole(new AssaultTrooperRole(
            ASSAULT_TROOPER_ID, 0xD98B2B,
            true, false, SRERole.MoodType.REAL,
            (int) (TMMRoles.CIVILIAN.getMaxSprintTime() * 1.6), false))
            .setRoleData(AssaultTrooperRoleData::new)
            .setSpecialMapRole(MapSpecialFeatures.CAN_JUMP)
            .setCanSeeCoin(true)
            .setDefaultMax(1)
            .setDefaultEnableChance(8000)
            .setCanBeRandomedByOtherRoles(false)
            .setAddedVersion("4.5");

    /**
     * 警卫角色
     * - 属于警长阵营 (isInnocent = true, setVigilanteTeam = true)
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 真实心情系统
     * - 首次任务有一半概率获得左轮手枪，第二次保底。
     * - 商店：可花费150金币购买手铐
     */
    public static SRERole SHERIFF = TMMRoles.registerRole(
            new NormalRole(SHERIFF_ID, 0x1B8AE5, true, false, SRERole.MoodType.REAL,
                    TMMRoles.CIVILIAN.getMaxSprintTime(), false) {
                @Override
                public void onDeath(Player victim, boolean spawnBody, @Nullable Player killer,
                        ResourceLocation deathReason, boolean forceDeath) {
                    // 未解锁左轮手枪前死亡：在死亡位置掉落一把左轮手枪
                    dropUnearnedRevolverOnDeath(victim, this);
                    super.onDeath(victim, spawnBody, killer, deathReason, forceDeath);
                }
            })
            .setVigilanteTeam(true).setCanPickUpRevolver(true).setCanAutoAddMoney(true);

    /**
     * 鬼眼·杨间（警长阵营）。通过警长任务奖励获得左轮手枪。
     * - 被动·鬼眼：每隔 16 秒自动扫描周身 20 格，短暂（2 秒）以白色直觉显示所有玩家轮廓。
     * - 主动·诡域（冷却 70 秒）：只收展开时半径 13 格内的玩家，随杨间移动 6 秒，内外玩家互不可见。
     * 杨间以直觉看见域内玩家；其他人无法走出，失去直觉，受到缓慢 II、黑暗和失明。
     */
    public static SRERole GHOST_EYE = TMMRoles.registerRole(
            new EggRole(GHOST_EYE_ID, new Color(132, 196, 200).getRGB(),
                    true, false, SRERole.MoodType.REAL,
                    TMMRoles.CIVILIAN.getMaxSprintTime(), false) {
                @Override
                public void onDeath(Player victim, boolean spawnBody, @Nullable Player killer,
                        ResourceLocation deathReason, boolean forceDeath) {
                    // 未解锁左轮手枪前死亡：在死亡位置掉落一把左轮手枪
                    dropUnearnedRevolverOnDeath(victim, this);
                    super.onDeath(victim, spawnBody, killer, deathReason, forceDeath);
                }
            })
            .setVigilanteTeam(true).setCanPickUpRevolver(true).setCanAutoAddMoney(true)
            .setRoleData(GhostEyeRoleData::new)
            .setSpecialVigilante(true).setDefaultMax(1).setDefaultEnableChance(5000)
            .setDefaultEnableNeededPlayerCount(8);

    /**
     * 警卫 / 鬼眼·杨间 共用：在尚未通过任务解锁左轮手枪、且身上也没有左轮手枪时死亡，
     * 于死亡位置掉落一把左轮手枪。
     */
    public static void dropUnearnedRevolverOnDeath(Player victim, SRERole role) {
        if (!(victim instanceof ServerPlayer sp))
            return;
        // 首次死亡已补枪或由通用掉落移除了原枪。回光返照结束时背包为空，不能再次补发。
        if (TraitorAndModifiers.LAST_GASP_TRIGGERED.contains(sp.getUUID()) || TaskWeaponRewards.received(sp, role))
            return;
        if (SREItemUtils.countItem(sp, TMMItems.REVOLVER) > 0)
            return;
        sp.drop(TMMItems.REVOLVER.getDefaultInstance(), false);
    }

    public static SRERole WIND_YAOSE = TMMRoles.registerRole(
            new ExtraEffectRole(WIND_YAOSE_ID, new Color(127, 231, 255).getRGB(),
                    false, false, SRERole.MoodType.FAKE,
                    TMMRoles.CIVILIAN.getMaxSprintTime(), false).addEffect(
                            new MobEffectInstance(
                                    MobEffects.INVISIBILITY,
                                    30 * 20, // 持续时间 60s（tick）
                                    1, // 等级（0 = 速度 I）
                                    true, // ambient（环境效果，如信标）
                                    false, // showParticles（显示粒子）
                                    true // showIcon（显示图标）
                            )))
            .setCanSeeCoin(true).setCanPickUpRevolver(false).setNeutrals(true)
            .setCanUseInstinctAndNightVision(true)
            .setNeutralForKiller(true)
            .setToggledOnInstinctType(InstinctType.OBSERVER_ROLE_COLOR);
    public static SRERole CHEF = TMMRoles.registerRole(
            new ChefRole(CHEF_ID, new Color(229, 255, 0).getRGB(),
                    true, false, SRERole.MoodType.REAL,
                    TMMRoles.CIVILIAN.getMaxSprintTime(), false))
            .setCanSeeCoin(true).setCanPickUpRevolver(true)
            .setRoleData(org.agmas.noellesroles.role_data.neutral.ChefRoleData::new)
            .setComponentKey(FoodDrinkGlowComponent.KEY)
            .setTaskReward(1, -1, ModItems.FOOD_STUFF.getDefaultInstance())
            .setTaskRewardSilent(true); // 每完成一个任务给 1 个食材，不限次数，静默发放
    public static final SRERole DECREE_MAGE = TMMRoles.registerRole(
            new org.agmas.noellesroles.game.roles.innocence.decree.DecreeMageRole())
            .setAddedVersion("4.5");
    public static SRERole MUSHROOM_SCHOLAR = TMMRoles.registerRole(
            new MushroomScholarRole(MUSHROOM_SCHOLAR_ID, new Color(116, 87, 58).getRGB(),
                    true, false, SRERole.MoodType.REAL,
                    TMMRoles.CIVILIAN.getMaxSprintTime(), false))
            .setCanSeeCoin(true).setCanPickUpRevolver(true)
            .setRoleData(org.agmas.noellesroles.role_data.neutral.MushroomScholarRoleData::new)
            .setCanSpawnInMap((map, settings) -> settings == null || settings.disabledTasks == null
                    || !settings.disabledTasks.contains("sleep"));
    public static SRERole CAKE_MAKER = TMMRoles.registerRole(
            new CakeMakerRole(CAKE_MAKER_ID, new Color(244, 173, 193).getRGB(), true, false,
                    SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), false))
            .setCanSeeCoin(true).setCanPickUpRevolver(true).setDefaultEnableNeededPlayerCount(8)
            .setRoleData(CakeMakerRoleData::new);
    // 冒险家
    public static SRERole ADVENTURER = TMMRoles.registerRole(
            new AdventurerRole(ADVENTURER_ID, new Color(34, 139, 34).getRGB(), true, false,
                    SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime() * 2, false))
            .setCanSeeCoin(true).setCanPickUpRevolver(true)
            .setCanJumpManhole(true).setCanAcrossFog(true)
            .setRoleData(AdventurerRoleData::new)
            .setDefaultEnableNeededPlayerCount(6)
            .setSpecialMapRole(MapSpecialFeatures.TRAP).setDefaultMax(1)
            .setCanBeRandomedByOtherRoles(false)
            .setEnvironmentalImmunity(true);
    // 红尘客
    public static SRERole WAYFARER = TMMRoles.registerRole(
            new NormalRole(WAYFARER_ID, new Color(255, 54, 105).getRGB(),
                    false, false, SRERole.MoodType.FAKE,
                    Integer.MAX_VALUE, false))
            .setCanSeeCoin(true).setNeutrals(true).setCanPickUpRevolver(false)
            .setRoleData(WayfarerRoleData::new).setCanUseInstinctAndNightVision(false)
            .setCanSeeBodyDeathReason(true)
            .setDefaultEnableChance(2500).setDefaultEnableNeededPlayerCount(10);
    public static final ResourceLocation CUCKOO_ID = Noellesroles.id("cuckoo");

    public static SRERole CUCKOO = TMMRoles.registerRole(
            new NormalRole(CUCKOO_ID, new Color(200, 170, 60).getRGB(),
                    false, false, SRERole.MoodType.FAKE,
                    Integer.MAX_VALUE, true))
            .setCanSeeCoin(true).setRoleData(CuckooRoleData::new).setCanBeRandomedByOtherRoles(false)
            .setCanUseInstinctAndNightVision(true).setNeutrals(true).setDefaultMax(1)
            .setDefaultEnableChance(4500);

    // 无我（Anatman）：独立胜利中立，与无妄绑定生成，与年兽互斥生成
    public static final ResourceLocation ANATMAN_ID = Noellesroles.id("anatman");
    public static SRERole ANATMAN = TMMRoles.registerRole(
            new NormalRole(ANATMAN_ID, new Color(216, 216, 216).getRGB(),
                    false, false, SRERole.MoodType.FAKE,
                    Integer.MAX_VALUE, true))
            .setRoleData(AnatmanRoleData::new)
            .setNeutrals(true).setNeutralForKiller(false)
            .setCanBeRandomedByOtherRoles(false)
            .setCanUseInstinctAndNightVision(true)
            .setDefaultEnableChance(2000).setDefaultEnableNeededPlayerCount(12)
            .setAddedVersion("4.4")
            .setDefaultMax(1)
            .setCannotAppearInCommandBlockEvent(true);

    // 无妄（Asatya）：独立胜利中立，职业定义与无我一致（绑定/互斥在 init 中由无我设置）
    public static final ResourceLocation ASATYA_ID = Noellesroles.id("asatya");
    public static SRERole ASATYA = TMMRoles.registerRole(
            new NormalRole(ASATYA_ID, new Color(179, 157, 219).getRGB(),
                    false, false, SRERole.MoodType.FAKE,
                    Integer.MAX_VALUE, true))
            .setRoleData(AsatyaRoleData::new)
            .setNeutrals(true).setNeutralForKiller(false)
            .setCanBeRandomedByOtherRoles(false)
            .setCanUseInstinctAndNightVision(true)
            .setDefaultMax(0)
            .setAddedVersion("4.4")
            .setCannotAppearInCommandBlockEvent(true);

    // 骷髅：PEAK 爬山图专属中立职业，常态不刷新，只能由骸骨之书把死亡玩家复活而来
    public static SRERole SKELETON = TMMRoles.registerRole(
            new SkeletonRole(SKELETON_ID, new Color(199, 195, 191).getRGB(),
                    false, false, SRERole.MoodType.FAKE,
                    Integer.MAX_VALUE, true)
                    // 常态药水效果（ExtraEffectRole 每秒自动续期）：
                    // 静音（别人听不到他说话）+ 禁用聊天栏（文字聊天没人看得到）+ 速度 1
                    .addEffect(new MobEffectInstance(ModEffects.VOICE_SILENCE, 30 * 20, 0, true, false, false))
                    .addEffect(new MobEffectInstance(ModEffects.CHAT_BAN, 30 * 20, 0, true, false, false))
                    .addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 30 * 20, 0, true, false, false)))
            .setRoleData(SkeletonRoleData::new)
            .setNeutrals(true)
            .setCanUseInstinctAndNightVision(false)   // 无法打开本能透视
            .setCanSeeCoin(true)
            .setCanPickUpRevolver(false)
            .setCanClimbWalls(true)                   // 可以爬墙（复用童子军的攀爬系统）
            .addFlag("peak")
            .setCanBeRandomedByOtherRoles(false)      // 无法被其它职业（赌徒等）随机到
            .setSpecialMapRolesCondition((t) -> t.contains(MapSpecialFeatures.PEAK)) // 仅 PEAK 地图
            .setDefaultMax(0)                         // 常态不刷新
            // 特殊中立
            .setSpecialNeutral(true)
            .setAddedVersion("4.4");

    static {
        // U 键介绍「关联内容」页的「关联物品」：骷髅只能由骸骨之书复活而来
        SKELETON.relatedItems.add(ModItems.BONE_BOOK);
    }

    /**
     * 南方大蟑螂：特殊中立，靠技能偷金币长大，达到体型门槛后依附本局胜方。
     * - 主题色：棕褐 #7F421D；假心情；体力无限；开局金币 0，不能靠被动收入赚钱
     * - 三个技能：扑倒吸金（吸取金币长体型）、怯懦（体型 0.10 解锁）、产卵（死亡时孵化重生）
     * - 特殊中立（setSpecialNeutral）：只参与个人结算，不主动结束对局，文案写「依附任意一方获胜」
     * - 投票池 11.5% 概率刷新，最多 1 人，不能被其它职业随机转换
     */
    public static final SRERole SOUTHERN_COCKROACH = TMMRoles.registerRole(
            new org.agmas.noellesroles.game.roles.neutral.cockroach.CockroachRole())
            .setCanBeRandomedByOtherRoles(false).setDefaultMax(1)
            .setDefaultEnableChance(1150).setAddedVersion("4.5");
    /**
     * 雪傀儡 —— 好人方中立，只在「有保暖值状态栏」的地图刷新。
     *
     * <p>
     * 规则本体见 {@link org.agmas.noellesroles.game.roles.snow_golem.SnowGolemRole}，这里只做注册：
     * <ul>
     * <li>{@code RoleType.NEUTRALS_FOR_INNOCENT} = 好人方中立（与乘客同阵营胜利）；</li>
     * <li>{@code setCanBeRandomedByOtherRoles(false)}：不能被赌徒等职业随机到；</li>
     * <li>{@code setCanSpawnInMap}：直接读地图配置 {@code AreasSettings.mapStatusBar}，
     * 只有 {@link MapStatusBarType#WARMTH} 的地图才进候选池——{@code MapSpecialFeatures.MAP_STATUS_BAR}
     * 是「任意状态条」（口渴 / 饥饿 / 污染都算），不能用来限定保暖值地图；</li>
     * <li>{@code addUnrefreshableTasks(LIGHT_STOVE)}：不刷新「取暖」任务——
     * 这是任务生成时的黑名单（{@code SRERole.canRefreshTask}），比老人那种「刷出来再跳过」更彻底；</li>
     * <li>概率 8500/10000，最多 1 个。</li>
     * </ul>
     */
    public static SRERole SNOW_GOLEM = TMMRoles.registerRole(
            new SnowGolemRole(SNOW_GOLEM_ID, new Color(226, 240, 255).getRGB(),
                    RoleType.NEUTRALS_FOR_INNOCENT, SRERole.MoodType.REAL,
                    TMMRoles.CIVILIAN.getMaxSprintTime(), false))
            .setRoleData(SnowGolemRoleData::new)
            .setNeutrals(true)
            .setNeutralForInnocent(true)
            .setCanBeRandomedByOtherRoles(false)
            // 只有「保暖值」地图才刷新：直接判定地图配置，而不是 MAP_STATUS_BAR（任意状态条都算）
            .setCanSpawnInMap((mapId, settings) -> settings != null
                    && settings.mapStatusBar == MapStatusBarType.WARMTH)
            .addUnrefreshableTasks(SREPlayerTaskComponent.Task.LIGHT_STOVE)
            .setCanSeeCoin(true)
            .setDefaultMax(1)
            .setDefaultEnableChance(8500)
            .setAddedVersion("4.5");

    /**
     * 金属怪 —— 杀手方中立，开局自带一层护盾。
     *
     * <p>规则本体见 {@link org.agmas.noellesroles.game.roles.neutral.metal_monster.MetalMonsterRole}：
     * 一技能化身两格宽钢卷滚动撞击（V 键与二技能切换），二技能 2.5 秒内让撞击致命。
     */
    public static SRERole METAL_MONSTER = TMMRoles.registerRole(
            new org.agmas.noellesroles.game.roles.neutral.metal_monster.MetalMonsterRole(
                    METAL_MONSTER_ID, new Color(150, 160, 170).getRGB(),
                    RoleType.NEUTRALS_FOR_KILLERS, SRERole.MoodType.FAKE,
                    Integer.MAX_VALUE, true))
            .setRoleData(org.agmas.noellesroles.role_data.neutral.MetalMonsterRoleData::new)
            .setNeutrals(true)
            .setSpecialMapRole(MapSpecialFeatures.BIGMAP)
            .setDefaultMax(1)
            .setDefaultEnableChance(1000)
            .setCanBeRandomedByOtherRoles(false)
            .setAddedVersion("4.5");
    public static SRERole JESTER = TMMRoles
            .registerRole(new JesterRole(JESTER_ID, new Color(186, 85, 211).getRGB(), false,
                    false, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true))
            .setCanPickUpRevolver(false)
            .setNeutralForKiller(true)
            .setCanSeeTeammateKillerRole(false)
            .setCanUseInstinctAndNightVision(true)
            .setPassiveIncome(true)
            .setServerGameTickEvent((sp, cca) -> JesterHandler.handler(sp, cca))
            .setDefaultMax(1)
            .setToggledOnInstinctType(InstinctType.OBSERVER_ROLE_COLOR);
    public static SRERole CONDUCTOR = TMMRoles
            .registerRole(new NormalRole(CONDUCTOR_ID, new Color(184, 134, 11).getRGB(), true,
                    false, SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), false))
            .setRoleData(ConductorRoleData::new)
            .setCanSeeCoin(true)
            .setDefaultMax(1);
    public static SRERole BARTENDER = TMMRoles
            .registerRole(new NormalRole(BARTENDER_ID, new Color(217, 241, 240).getRGB(), true,
                    false, SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), false))
            .setComponentKey(FoodDrinkGlowComponent.KEY).setDefaultMax(1);
    public static SRERole WAITER = TMMRoles
            .registerRole(new WaiterRole(WAITER_ID, new Color(232, 190, 142).getRGB(), true,
                    false, SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), false))
            .setCanSeeCoin(true).setCanPickUpRevolver(true).setDefaultMax(1);
    public static SRERole NOISEMAKER = TMMRoles
            .registerRole(new NormalRole(NOISEMAKER_ID, new Color(200, 255, 0).getRGB(), true,
                    false, SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), false) {
                @Override
                public void onDeathWithBody(Player victim, boolean spawnBody, @Nullable Player killer,
                        ResourceLocation deathReason, PlayerBodyEntity playerBodyEntity) {
                    super.onDeathWithBody(victim, spawnBody, killer, deathReason, playerBodyEntity);
                    SREGameWorldComponent gameWorldComponent = (SREGameWorldComponent) SREGameWorldComponent.KEY
                            .get(victim.level());
                    if (gameWorldComponent.isRole(victim, ModRoles.NOISEMAKER)) {
                        playerBodyEntity.addEffect(
                                new MobEffectInstance(MobEffects.GLOWING, 20 * 60, 0));
                        var serverLevel = victim.level();
                        for (Player p : serverLevel.players()) {
                            if (p.isSpectator()) {
                                continue;
                            }
                            if (!GameUtils.isPlayerAliveAndSurvival(p)) {
                                continue;
                            }
                            serverLevel.playSound(
                                    p,
                                    victim.getX(),
                                    victim.getY(),
                                    victim.getZ(),
                                    SoundEvents.WITHER_DEATH,
                                    SoundSource.MASTER,
                                    3.0F,
                                    1.0F);
                        }
                    }
                }
            }).setRoleData(NoiseMakerRoleData::new).setDefaultMax(1);
    public static SRERole AWESOME_BINGLUS = TMMRoles
            .registerRole(new NormalRole(AWESOME_BINGLUS_ID, new Color(155, 255, 168).getRGB(), true, false,
                    SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), false))
            .setRoleData(AwesomeRoleData::new)
            .setDefaultMax(1);
    public static SRERole VOODOO = TMMRoles
            .registerRole(new NormalRole(VOODOO_ID, new Color(128, 114, 253).getRGB(), true,
                    false, SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), false)
                    .setRoleData(VoodooRoleData::new))
            .setDefaultMax(1);
    public static SRERole RECALLER = TMMRoles
            .registerRole(new NormalRole(RECALLER_ID, new Color(135, 206, 235).getRGB(), true,
                    false, SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), false)
                    .setRoleData(RecallerRoleData::new))
            .setDefaultMax(1);
    public static SRERole BETTER_VIGILANTE = TMMRoles
            .registerRole(new NormalRole(BETTER_VIGILANTE_ID, new Color(0, 255, 255).getRGB(), true, false,
                    SRERole.MoodType.FAKE, TMMRoles.CIVILIAN.getMaxSprintTime(), false)
                    .setRoleData(BetterVigilanteRoleData::new))
            .setCanBeRandomedByOtherRoles(false).setDefaultMax(0)
            .setCanUseSpVanillaWeapon(true);
    public static SRERole BROADCASTER = TMMRoles
            .registerRole(new NormalRole(BROADCASTER_ID, new Color(0, 255, 0).getRGB(), true,
                    false, SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), true)
                    .setRoleData(BroadcasterRoleData::new))
            .setDefaultMax(1);
    public static SRERole GHOST = TMMRoles
            .registerRole(new NormalRole(GHOST_ID, new Color(200, 200, 200).getRGB(), true, false,
                    SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), true))
            .setRoleData(GhostRoleData::new)
            .setDefaultMax(1).setHiddenForRoleRotation(true)
            .setBeSeenInstinctType(InstinctType.DEFAULT, InstinctType.NONE);
    public static SRERole DOCTOR = TMMRoles
            .registerRole(new NormalRole(DOCTOR_ID, new Color(30, 144, 255).getRGB(), true,
                    false, SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), false))
            .setCanSetSpawnInfoInConfig(true).setDefaultMax(0);
    public static SRERole ATTENDANT = TMMRoles
            .registerRole(new NormalRole(ATTENDANT_ID, (new Color(198, 185, 36)).getRGB(),
                    true, false, SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(),
                    false));
    public static SRERole PATROLLER = TMMRoles
            .registerRole(new NormalRole(PATROLLER_ID, 0x2F6BFF, true, false, SRERole.MoodType.REAL,
                    io.wifi.starrailexpress.game.GameConstants.getInTicks(0, 10), false)
                    .setVigilanteTeam(true).setRoleData(PatrollerRoleData::new))
            .setCanPickUpRevolver(true).setSpecialVigilante(true).setDefaultMax(1).setCanAutoAddMoney(true)
            .setDefaultEnableChance(8000)
            .setRefreshableSpecialVigilante(2000, true);

    /**
     * 民警（警长阵营 · 特殊警长，4.5 版本新增）
     * - 警长阵营 + 特殊警长 + 被动收入；最大 1 人；生成概率 65%
     * - 仅 12 人及以上对局、且仅大图（BIGMAP）刷新；不能被其它职业随机成其它身份
     * - 完成 2 个任务后获得一把消音左轮（沿用警长的任务奖励链）
     * - 目睹凶杀案获得警车、商店、逮捕 / 释放技能与 20 秒自动放人全部集中在
     * {@link org.agmas.noellesroles.role.vigilante.CivilPoliceRole}
     */
    public static final ResourceLocation CIVIL_POLICE_ID = Noellesroles.id("civil_police");
    public static SRERole CIVIL_POLICE = TMMRoles.registerRole(
            new org.agmas.noellesroles.role.vigilante.CivilPoliceRole(
                    CIVIL_POLICE_ID, new Color(52, 110, 208).getRGB(), true, false,
                    SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), false)
                    .setRoleData(org.agmas.noellesroles.role_data.vigilante.CivilPoliceRoleData::new))
            .setVigilanteTeam(true).setSpecialVigilante(true)
            .setCanPickUpRevolver(true).setCanAutoAddMoney(true)
            .setCanBeRandomedByOtherRoles(false)
            .setDefaultMax(1).setDefaultEnableChance(6500)
            .setDefaultEnableNeededPlayerCount(12)
            .setSpecialMapRolesCondition((t) -> t.contains(MapSpecialFeatures.BIGMAP))
            .setAddedVersion("4.5");

    /**
     * 空军（警长阵营 · 特殊警长，4.5 版本新增）
     * - 警长阵营 + 特殊警长 + 被动收入；最大 1 人；生成概率 65%
     * - 仅 18 人及以上对局、且仅飞行地图（FLY，即配置里的直升机地图）刷新
     * - 开局自带一架直升机（血量 180）；商店与枪械集中在
     * {@link org.agmas.noellesroles.role.vigilante.AirForceRole}
     */
    public static final ResourceLocation AIR_FORCE_ID = Noellesroles.id("air_force");
    public static SRERole AIR_FORCE = TMMRoles.registerRole(
            new org.agmas.noellesroles.role.vigilante.AirForceRole(
                    AIR_FORCE_ID, new Color(96, 152, 224).getRGB(), true, false,
                    SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), false))
            .setVigilanteTeam(true).setSpecialVigilante(true)
            .setCanPickUpRevolver(true).setCanAutoAddMoney(true)
            .setCanBeRandomedByOtherRoles(false)
            .setDefaultMax(1).setDefaultEnableChance(6500)
            .setDefaultEnableNeededPlayerCount(18)
            .setSpecialMapRolesCondition((t) -> t.contains(MapSpecialFeatures.FLY))
            .setAddedVersion("4.5");

    /**
     * 里昂（警长阵营）。
     * - 警长阵营（isInnocent = true, setVigilanteTeam = true），不能使用杀手能力。
     * - 开局拥有一把左轮手枪（{@link io.wifi.starrailexpress.index.TMMItems#REVOLVER}，死亡时掉落）。
     * - 格斗体术（按 G 触发，见 {@link org.agmas.noellesroles.AbilityHandler}）：向面前玩家猛踹一脚，
     * 造成较远击退与减速。
     * - 被动「幸存之人」（见
     * {@link org.agmas.noellesroles.role_data.vigilante.LeonRoleData}）：
     * 场上剩 6 人时获得蓝色草药（刷新格斗体术），剩 3 人时获得红色草药（套盾，不可叠加）。
     * - 不与远征队等任何修饰符共存（见 {@link org.agmas.noellesroles.game.modifier.NRModifiers}）。
     */
    public static SRERole LEON = TMMRoles
            .registerRole(new NormalRole(LEON_ID, 0x2E6FB0, true, false, SRERole.MoodType.REAL,
                    TMMRoles.CIVILIAN.getMaxSprintTime(), false)
                    .setVigilanteTeam(true)
                    .setRoleData(LeonRoleData::new))
            .setCanPickUpRevolver(true).setDefaultMax(1).setDefaultEnableChance(5000)
            .setDefaultEnableNeededPlayerCount(12)
            .setSpecialVigilante(true);

    /**
     * 搜救员角色
     * - 属于乘客阵营 (isInnocent = true)
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 真实心情系统
     * - 标准冲刺时间
     * - 在计分板上显示
     * - 专属商店：绳索(150金币)、裹尸袋(150金币)
     * - 只在中级及高级场中出现
     */
    // 搜救员角色 - 乘客阵营
    public static SRERole RESCUER = TMMRoles.registerRole(new NormalRole(
            RESCUER_ID, // 角色 ID
            new Color(255, 140, 0).getRGB(), // 橙色 - 代表救援
            true, // isInnocent = 乘客阵营
            false, // canUseKiller = 无杀手能力
            SRERole.MoodType.REAL, // 真实心情
            TMMRoles.CIVILIAN.getMaxSprintTime(), // 标准冲刺时间
            false // 不隐藏计分板
    )).setCanSeeCoin(true);

    /**
     * 消防员角色
     * - 属于乘客阵营 (isInnocent = true)
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 真实心情系统
     * - 标准冲刺时间
     * - 在计分板上显示
     * - 专属商店：消防斧(150金币)、灭火器(150金币)
     * - 只在中级及高级场中出现
     */
    // 消防员角色 - 乘客阵营
    public static SRERole FIREFIGHTER = TMMRoles.registerRole(new NormalRole(
            FIREFIGHTER_ID, // 角色 ID
            new Color(255, 69, 0).getRGB(), // 红橙色 - 代表消防
            true, // isInnocent = 乘客阵营
            false, // canUseKiller = 无杀手能力
            SRERole.MoodType.REAL, // 真实心情
            TMMRoles.CIVILIAN.getMaxSprintTime(), // 标准冲刺时间
            false // 不隐藏计分板
    )).setCanSeeCoin(true).setDefaultMax(0)
            .setRoleData(org.agmas.noellesroles.role_data.innocence.FirefighterRoleData::new);

    /**
     * 会计角色
     * - 属于乘客阵营 (isInnocent = true)
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 真实心情系统
     * - 标准冲刺时间
     * - 在计分板上显示
     * - 被动：每60秒获得25金币
     * - 技能：蹲下按技能键切换收入/支出模式，直接按技能键花费175金币发动技能
     * - 收入模式：查看目标玩家最近一次的金币收入来源
     * （被动/任务/击杀/扒窃/偷窃/掠夺/存折/技能/其它/无收入，扒窃、偷窃、掠夺优先显示）
     * - 支出模式：标记目标玩家，30秒后得知其金币支出渠道
     * （商店购买优先并带商品名，另有售货机/技能/被偷/存折/其它/无支出）
     * - 专属商店：存折(100金币)
     */
    // 会计角色 - 乘客阵营
    public static SRERole ACCOUNTANT = TMMRoles.registerRole(new NormalRole(
            ACCOUNTANT_ID, // 角色 ID
            new Color(46, 139, 87).getRGB(), // 海绿色 - 代表会计的稳重与秩序
            true, // isInnocent = 乘客阵营
            false, // canUseKiller = 无杀手能力
            SRERole.MoodType.REAL, // 真实心情
            TMMRoles.CIVILIAN.getMaxSprintTime(), // 标准冲刺时间
            false // 不隐藏计分板
    )).setCanSeeCoin(true).setRoleData(AccountantRoleData::new);

    /**
     * 特码头 - 平民阵营
     * - 任意玩家可左键将其击退
     * - 技能花费 100 金币、90 秒冷却：变成西红柿 30 秒
     * - 死后掉落可 Q 键远投的西红柿
     */
    public static SRERole TOMATO_HEAD = TMMRoles.registerRole(new NormalRole(
            TOMATO_HEAD_ID,
            new Color(220, 48, 48).getRGB(),
            true,
            false,
            SRERole.MoodType.REAL,
            TMMRoles.CIVILIAN.getMaxSprintTime(),
            false)).setCanSeeCoin(true).setRoleData(TomatoHeadRoleData::new).setDefaultMax(1)
            .setDefaultEnableChance(4000)
            .setAddedVersion("4.4");

    /**
     * 药剂师角色
     * - 属于乘客阵营 (isInnocent = true)
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 真实心情系统
     * - 标准冲刺时间
     * - 在计分板上显示
     * - 被动：持续蹲下每30秒获取一次药剂素材
     * - 技能：蹲下按技能键切换药剂，直接按技能键调制药剂
     * - 药剂：肾上腺素(100金币)、抗生素(100金币)、鹤顶红(200金币)、狗皮膏药(150金币)
     * - 限制：每种药剂只能调两次
     */
    // 药剂师角色 - 乘客阵营
    public static SRERole ALCHEMIST = TMMRoles.registerRole(new NormalRole(
            ALCHEMIST_ID, // 角色 ID
            new Color(128, 0, 128).getRGB(), // 紫色 - 代表药剂
            true, // isInnocent = 乘客阵营
            false, // canUseKiller = 无杀手能力
            SRERole.MoodType.REAL, // 真实心情
            TMMRoles.CIVILIAN.getMaxSprintTime(), // 标准冲刺时间
            false // 不隐藏计分板
    )).setCanSeeCoin(true).setRoleData(AlchemistRoleData::new);

    /**
     * 潜水员角色
     * - 属于平民阵营 (isInnocent = true)
     * - 无限体力 (Integer.MAX_VALUE)
     * - 自带水下呼吸效果
     * - 可以购买潜水头盔(125金币)和潜水靴(225金币)
     * - 潜水头盔：提供水下呼吸和海豚恩惠1，可以丢出给其他人，渲染为钻石头盔
     * - 潜水靴：自带深海探索者3，渲染为金靴子
     * - 技能：按技能键脱掉身上的装备
     */
    // 潜水员角色 - 乘客阵营
    public static SRERole DIVER = TMMRoles.registerRole(new ExtraEffectRole(
            DIVER_ID, // 角色 ID
            new Color(0, 105, 148).getRGB(), // 深青色 - 代表海洋
            true, // isInnocent = 乘客阵营
            false, // canUseKiller = 无杀手能力
            SRERole.MoodType.REAL, // 真实心情
            Integer.MAX_VALUE, // 无限冲刺时间
            false // 不隐藏计分板
    ).addEffect(
            new MobEffectInstance(
                    MobEffects.WATER_BREATHING,
                    30 * 20, // 持续时间 60s（tick）
                    0, // 等级（水下呼吸 I）
                    true, // ambient（环境效果，如信标）
                    false, // showParticles（显示粒子）
                    true // showIcon（显示图标）
            )))
            .setCanSeeCoin(true).setCanBeRandomedByOtherRoles(false)
            .setRoleData(DiverRoleData::new)
            .setSpecialMapRole(MapSpecialFeatures.UNDERWATER).setDefaultMax(0);

    /**
     * 特警角色
     * - 属于警长阵营 (isInnocent = true, setVigilanteTeam = true)
     * - 仅在特警地图（SWAST，由配置 swastMaps 指定）或大图（BIGMAP，由地图自身声明）生成
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 真实心情系统
     * - 标准冲刺时间
     * - 在计分板上显示
     * - 无法捡起左轮手枪
     * - 开局物品：狙击枪、马格南子弹×1
     * - 专属商店：马格南子弹(150金币)、瞄准镜(100金币)、铁门钥匙(75金币)
     */
    // 特警角色 - 警长阵营
    public static SRERole SWAST = TMMRoles.registerRole(new NormalRole(
            SWAST_ID, // 角色 ID
            new Color(0, 191, 255).getRGB(), // 深天蓝色 - 代表特警的专业与冷静
            true, // isInnocent = 乘客阵营
            false, // canUseKiller = 无杀手能力
            SRERole.MoodType.REAL, // 真实心情
            TMMRoles.CIVILIAN.getMaxSprintTime(), // 标准冲刺时间
            false // 不隐藏计分板
    )).setCanSeeCoin(true).setVigilanteTeam(true).setCanPickUpRevolver(false)
            .setServerGameTickEvent((player, gameComponent) -> {
                org.agmas.noellesroles.game.roles.vigilante.swast.SwastTickHandler.serverTick(player,
                        gameComponent);
            }).setSpecialVigilante(true)
            // 特警地图（SWAST，配置 swastMaps）与大图（BIGMAP，地图自身声明）都能刷新特警
            .setSpecialMapRolesCondition((features) -> features.contains(MapSpecialFeatures.SWAST)
                    || features.contains(MapSpecialFeatures.BIGMAP))
            .setDefaultMax(1).setDefaultEnableChance(7000);

    /**
     * 武术教官角色
     * - 属于警长阵营 (isInnocent = true, setVigilanteTeam = true)
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 真实心情系统
     * - 标准冲刺时间
     * - 在计分板上显示
     * - 无法捡起左轮手枪
     * - 开局物品：双节棍
     */
    // 武术教官角色 - 警长阵营
    public static SRERole MARTIAL_ARTS_INSTRUCTOR = TMMRoles.registerRole(new NormalRole(
            MARTIAL_ARTS_INSTRUCTOR_ID, // 角色 ID
            new Color(255, 170, 0).getRGB(), // 琥珀金 - 代表武术的荣耀与威严
            true, // isInnocent = 乘客阵营
            false, // canUseKiller = 无杀手能力
            SRERole.MoodType.REAL, // 真实心情
            (int) (TMMRoles.CIVILIAN.getMaxSprintTime() * 2.5), // 2.5倍平民体力
            false // 不隐藏计分板
    )).setCanSeeCoin(true).setVigilanteTeam(true).setCanPickUpRevolver(false)
            .setSpecialVigilante(true).setDefaultMax(1).setDefaultEnableChance(6000);

    /**
     * 海王角色
     * - 属于警长阵营 (isInnocent = true, setVigilanteTeam = true)
     * - 仅在areas14地图生成
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 真实心情系统
     * - 无限体力
     * - 在计分板上显示
     * - 无法捡起左轮手枪
     * - 开局物品：忠诚3的三叉戟
     * - 专属商店：普通三叉戟(150金币)
     */
    // 海王角色 - 警长阵营
    public static SRERole SEA_KING = TMMRoles.registerRole(new ExtraEffectRole(
            SEA_KING_ID, // 角色 ID
            new Color(0, 180, 216).getRGB(), // 海洋蓝 - 代表海王的海洋力量
            true, // isInnocent = 乘客阵营
            false, // canUseKiller = 无杀手能力
            SRERole.MoodType.REAL, // 真实心情
            Integer.MAX_VALUE, // 无限体力
            false // 不隐藏计分板
    ).addEffect(
            new MobEffectInstance(
                    MobEffects.WATER_BREATHING,
                    30 * 20, // 持续时间 60s（tick）
                    0, // 等级（水下呼吸 I）
                    true, // ambient（环境效果，如信标）
                    false, // showParticles（显示粒子）
                    true // showIcon（显示图标）
            )))
            .setCanSeeCoin(true).setVigilanteTeam(true).setCanPickUpRevolver(false)
            .setSpecialPolice(true)
            .setSpecialMapRole(MapSpecialFeatures.UNDERWATER).setDefaultMax(1)
            .setCanKillWithTrident(true);

    /**
     * 水鬼角色
     *
     * 杀手阵营，假心情，无限体力
     *
     * 武器：激流2三叉戟（Mixin实现）
     *
     * 商店：可花费100金币购买开锁器，150金币购买下雨
     *
     * 技能：按下技能键获得10秒海豚的恩惠1，冷却40秒
     *
     * 被动：在非水中环境超过90秒时会死亡（死因：干涸而死）
     */
    public static SRERole WATER_GHOST = TMMRoles.registerRole(new ExtraEffectRole(
            WATER_GHOST_ID, // 角色 ID
            new Color(30, 100, 180).getRGB(), // 深蓝色 - 代表水鬼的水属性
            false, // isInnocent = 非乘客阵营（杀手）
            true, // canUseKiller = 有杀手能力
            SRERole.MoodType.FAKE, // 假心情
            Integer.MAX_VALUE, // 无限体力
            true // 隐藏计分板
    ).addEffect(
            new MobEffectInstance(
                    MobEffects.WATER_BREATHING,
                    30 * 20, // 持续时间 60s（tick）
                    0, // 等级（水下呼吸 I）
                    true, // ambient（环境效果，如信标）
                    false, // showParticles（显示粒子）
                    true // showIcon（显示图标）
            )))
            .setRoleData(WaterGhostRoleData::new).setCanSeeCoin(true)
            .setCanBeRandomedByOtherRoles(false).setSpecialMapRole(MapSpecialFeatures.UNDERWATER)
            .setDefaultMax(1)
            .setCanKillWithTrident(true);

    // 杀手阵营角色
    public static SRERole CLEANER = TMMRoles
            .registerRole(new NormalRole(CLEANER_ID, new Color(255, 1, 124).getRGB(), false,
                    true, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true)
                    .setCanPickUpRevolver(true));
    public static SRERole MORPHLING = TMMRoles
            .registerRole(new NormalRole(MORPHLING_ID, new Color(220, 20, 60).getRGB(), false,
                    true, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true)
                    .setRoleData(MorphlingRoleData::new))
            .setDefaultMax(1);

    /**
     * 静语者角色 - 杀手阵营
     * - 属于杀手阵营 (isInnocent = false, canUseKiller = true)
     * - 假心情 (MoodType.FAKE)
     * - 无限体力 (Integer.MAX_VALUE)
     * - 计分板隐藏
     * - 技能：打开技能页面点击玩家头像，使目标进入静语阶段
     * - 第一阶段（禁言）：45秒 voice_silence + chat_ban
     * - 第二阶段（求助）：30秒 chat_ban，其它玩家可右键解救
     * - 第三阶段（惩罚）：清空心情+体力，全体静语者+120金币
     */
    public static SRERole SILENCER = TMMRoles
            .registerRole(new NormalRole(SILENCER_ID, new Color(160, 40, 100).getRGB(), false,
                    true, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true)
                    .setRoleData(SilencerRoleData::new))
            .setDefaultEnableChance(6000).setDefaultMax(1);

    public static SRERole PARTY_KILLER = TMMRoles.registerRole(new NormalRole(PARTY_KILLER_ID,
            new Color(255, 105, 180).getRGB(), // 派对色
            false, // 非乘客（杀手）
            true, // 有杀手功能
            SRERole.MoodType.FAKE,
            Integer.MAX_VALUE,
            true)).setRoleData(PartyRoleData::new).setCanSeeCoin(true).setDefaultMax(1);
    public static SRERole MANIPULATOR = TMMRoles
            .registerRole(new ManipulatorRole(MANIPULATOR_ID, new Color(90, 20, 61).getRGB(), false,
                    true, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true)
                    .setRoleData(ManipulatorRoleData::new))
            .setDefaultMax(0);
    public static SRERole PHANTOM = TMMRoles
            .registerRole(new NormalRole(PHANTOM_ID, new Color(80, 5, 5, 192).getRGB(), false,
                    true, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true))
            .setComponentKey(ModComponents.ABILITY).setDefaultMax(1);
    public static SRERole SWAPPER = TMMRoles
            .registerRole(new NormalRole(SWAPPER_ID, new Color(255, 0, 255).getRGB(), false,
                    true, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true))
            .setRoleData(SwapperRoleData::new).setDefaultMax(1);
    public static SRERole EXECUTIONER = TMMRoles
            .registerRole(new NormalRole(EXECUTIONER_ID, new Color(74, 27, 5).getRGB(),
                    false, true, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true) {
                @Override

                public Item getPsychoItem() {
                    return TMMItems.REVOLVER;
                };
            }
                    .setRoleData(ExecutionerRoleData::new))
            .setDefaultMax(1);
    public static SRERole GAMBLER = TMMRoles
            .registerRole(new GamblerRole(GAMBLER_ID, new Color(72, 61, 139).getRGB(), false,
                    false, SRERole.MoodType.FAKE, TMMRoles.CIVILIAN.getMaxSprintTime(), true))
            .setCanPickUpRevolver(true).setRoleData(GamblerRoleData::new).setNeutrals(true)
            .setBeSeenInstinctType(InstinctType.DEFAULT, InstinctType.NONE)
            .setDefaultMax(1).setHiddenForRoleRotation(true);
    /**
     * 领袖（Leader）：中立阵营，非杀手方中立。
     * <ul>
     * <li>无限体力（Integer.MAX_VALUE）、假心情、可见计分板</li>
     * <li>不可被赌徒等职业随机到</li>
     * <li>仅 18 人及以上对局生成</li>
     * <li>本能透视：追随者蓝、非杀手方中立黄、其余领袖色</li>
     * </ul>
     */
    public static SRERole LEADER = TMMRoles
            .registerRole(new LeaderRole(LEADER_ID, new Color(255, 0, 255).getRGB(), false,
                    false, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true))
            .setRoleData(LeaderRoleData::new)
            .setCanBeRandomedByOtherRoles(false)
            .setDefaultMax(1)
            .setDefaultEnableNeededPlayerCount(18)
            .setDefaultEnableChance(2000)
            .setCanSeeCoin(true)
            .setCanUseInstinctAndNightVision(true)
            // 只有本能开启时才透视；关闭时不显示任何颜色
            .setToggledOffInstinctType(InstinctType.NONE)
            .setToggledOnInstinctType(
                    InstinctType.customWithFunction((self, target, selfRole, targetRole) -> {
                        if (target == null || targetRole == null) {
                            return InstinctType.custom(new Color(255, 0, 255).getRGB());
                        }
                        LeaderRoleData data = RoleData.getNullable(LeaderRoleData.class, self);
                        boolean isFollower = data != null && data.isFollower(target.getUUID());
                        boolean isNonKillerNeutral = targetRole.isNeutrals()
                                && !targetRole.isNeutralForKiller()
                                && !targetRole.isInnocent();
                        // 好人方中立（isNeutralForInnocent）：除失忆患者(amnesiac)与初学者(initiate)外，领袖无法透视到
                        boolean isGoodSideNeutral = targetRole.isNeutralForInnocent();
                        boolean seeableGoodNeutral = isGoodSideNeutral
                                && (targetRole.identifier().getPath().equals("amnesiac")
                                        || targetRole.identifier().getPath()
                                                .equals("initiate"));
                        boolean showNonKillerNeutral = isNonKillerNeutral
                                && (!isGoodSideNeutral || seeableGoodNeutral);
                        boolean hasFollowers = data != null && !data.followers.isEmpty();
                        // 自己的追随者 → 蓝色（可无限距离透视）
                        if (isFollower) {
                            return InstinctType.custom(new Color(0, 0, 255).getRGB());
                        }
                        // 有追随者时：不再额外显示其它非杀手方中立的特殊框
                        if (hasFollowers && showNonKillerNeutral) {
                            return InstinctType.NONE;
                        }
                        double dist = self.distanceTo(target);
                        // 超出 10 格：仅当没有追随者时可无限透视非杀手方中立（黄色），其余不透视
                        if (dist > 10.0D) {
                            if (!hasFollowers && showNonKillerNeutral) {
                                return InstinctType.custom(
                                        new Color(255, 255, 0).getRGB());
                            }
                            return InstinctType.NONE;
                        }
                        // 10 格内
                        if (showNonKillerNeutral) {
                            return InstinctType.custom(new Color(255, 255, 0).getRGB());
                        }
                        // 其余（杀手、好人、杀手方中立、好人方中立、自己） → 领袖色
                        return InstinctType.custom(new Color(255, 0, 255).getRGB());
                    }));
    /** 放贷人：中立阵营，以合同把金币借给其他玩家。存活到最后随任意一方获胜（非独立胜利）。 */
    public static SRERole LENDER = TMMRoles.registerRole(new LenderRole(
            LENDER_ID, new Color(184, 134, 11).getRGB(), RoleType.NEUTRALS,
            SRERole.MoodType.FAKE, Integer.MAX_VALUE, true))
            .setCanSeeCoin(true)
            .setCanUseInstinctAndNightVision(false)
            // 初始金币 175：走通用机制（ModdedRoleAssigned 事件统一按 getInitialCoinCount 设置余额）
            .setInitialCoinCount(175)
            .setDefaultMax(1)
            .setDefaultEnableChance(5000)
            // 特殊中立
            .setSpecialNeutral(true);

    /** 保险职员：平民阵营，可以在职业商店购买保险。 */
    public static SRERole INSURANCE = TMMRoles.registerRole(new InsuranceRole(
            INSURANCE_ID, new Color(35, 105, 180).getRGB()))
            .setCanSeeCoin(true)
            .setDefaultMax(1)
            .setDefaultEnableChance(5000);

    public static SRERole TAMER = TMMRoles
            .registerRole(new NormalRole(TAMER_ID, new Color(210, 180, 140).getRGB(), true,
                    false, SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), false))
            .setNeutrals(false).setCanSeeCoin(true)
            .setSpecialMapRole(MapSpecialFeatures.HORSE).setDefaultMax(0)
            .setCanBeRandomedByOtherRoles(false);

    /**
     * 骑兵角色（警长阵营特殊警长）
     * - 属于警长阵营 (isInnocent = true, setVigilanteTeam = true)，为特殊警长
     * - 真实心情系统；体力为平民的 2.5 倍
     * - 仅在 HORSE 类型地图中刷新（与驯马师一致）
     * - 开局自带一个超级猪马蹄铁；商店可买下界合金矛 / 突进 III 附魔 / 超级猪马蹄铁
     * - 开启了 canUseSpVanillaWeapon：可用下界合金矛削他人虚拟血量并击杀（死因 spear）
     */
    public static final ResourceLocation CAVALRY_ID = Noellesroles.id("cavalry");
    public static SRERole CAVALRY = TMMRoles
            .registerRole(new org.agmas.noellesroles.role.vigilante.CavalryRole(
                    CAVALRY_ID, new Color(150, 90, 40).getRGB(), true,
                    false, SRERole.MoodType.REAL,
                    (int) (TMMRoles.CIVILIAN.getMaxSprintTime() * 2.5), false))
            .setCanSeeCoin(true)
            .setVigilanteTeam(true)
            .setSpecialVigilante(true)
            .setCanUseSpVanillaWeapon(true)
            .setSpecialMapRole(MapSpecialFeatures.HORSE)
            .setDefaultMax(1)
            .setDefaultEnableChance(7000)
            .setCanBeRandomedByOtherRoles(false)
            .setCanPickUpRevolver(false)
            .setRoleData(org.agmas.noellesroles.role_data.vigilante.CavalryRoleData::new)
            .setAddedVersion("4.4");

    /**
     * 剑客角色（警长阵营特殊警）
     * - 属于警长阵营 (isInnocent = true, setVigilanteTeam = true)，为特殊警
     * - 开启了 canUseSpVanillaWeapon：可用武士刀削他人虚拟血量（死因 katana）
     * - 真实心情系统；25% 刷新概率；单局最多 1 人
     * - 开局自带一把武士刀
     * - 技能「淬血」：扣除自身虚拟血量上限 50% 的血量（不会低于 1 点，虚拟血量为 1 时无法使用），
     * 15 秒内武士刀附带附魔光效、虚拟血量伤害 ×2，并获得速度 II + 急迫 II
     * - 商店：回复虚拟血量（200 金币，虚拟血量满时不可购买）、
     * 锻刀（100 金币，回复手上武士刀 3 点耐久，耐久满时不可购买）
     */
    public static final ResourceLocation SWORDSMAN_ID = Noellesroles.id("swordsman");
    public static SRERole SWORDSMAN = TMMRoles
            .registerRole(new org.agmas.noellesroles.role.vigilante.SwordsmanRole(
                    SWORDSMAN_ID, new Color(198, 72, 72).getRGB(), true,
                    false, SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), false))
            .setCanSeeCoin(true)
            .setVigilanteTeam(true)
            .setSpecialVigilante(true)
            .setCanUseSpVanillaWeapon(true)
            .setCanPickUpRevolver(false)
            .setDefaultMax(1)
            .setDefaultEnableChance(2500)
            .setCanBeRandomedByOtherRoles(true)
            .setRoleData(org.agmas.noellesroles.role_data.vigilante.SwordsmanRoleData::new)
            .setAddedVersion("4.4");

    /**
     * 返魂义警角色（警长阵营特殊警）
     * - 开局以旁观状态等待复生，150 秒内可两次释放「反生」选择房间复生为义警
     * - 复生期间携带反生次数与冷却，义警死亡后回到本职业
     * - 最大生成 1 人，刷新概率 25%，不可被其他职业随机到
     */
    public static final ResourceLocation RETURN_VIGILANTE_ID = Noellesroles.id("return_vigilante");
    public static SRERole RETURN_VIGILANTE = TMMRoles.registerRole(
            new org.agmas.noellesroles.game.roles.vigilante.returnvigilante.ReturnVigilanteRole(
                    RETURN_VIGILANTE_ID, new Color(236, 208, 110).getRGB()))
            .setVigilanteTeam(true)
            .setSpecialVigilante(true)
            .setCanUseSkillWhileSpectator(true)
            .setCanPickUpRevolver(false)
            .setDefaultMax(1)
            .setDefaultEnableChance(2500)
            .setCanBeRandomedByOtherRoles(false)
            .setComponentKey(org.agmas.noellesroles.game.roles.vigilante.returnvigilante.ReturnVigilantePlayerComponent.KEY)
            .setAutoReset(false)
            .setAddedVersion("4.5");

    /**
     * 微型调查兵（ODM Scout）：杀手阵营职业，4.5 版本新增。
     * - 主题色：草绿 #3A7D4C；假心情；体力无限（冲刺上限 -1）
     * - 开局自带「立体机动开关」，切换后进入小型立体机动模式，获得钢索与调查兵团双刃
     * - 双刃扣除目标虚拟生命（地面 5 点、空中 7 点），清空即击杀；两个技能为「瓦斯突袭」与「回旋刃舞」
     * - 投票池低概率刷新（5%），最多 1 人，不能被其它职业随机转换
     */
    public static final ResourceLocation ODM_SCOUT_ID = Noellesroles.id("odm_scout");
    public static SRERole ODM_SCOUT = TMMRoles.registerRole(
            new org.agmas.noellesroles.role.vigilante.OdmScoutRole(
                    ODM_SCOUT_ID, new Color(58, 125, 76).getRGB(), false,
                    true, SRERole.MoodType.FAKE, -1, true))
            .setCanSeeCoin(true)
            .setDefaultMax(1)
            .setDefaultEnableChance(500)
            .setDefaultEnableNeededPlayerCount(18)
            .setCanBeRandomedByOtherRoles(false)
            .setRoleData(org.agmas.noellesroles.role_data.vigilante.OdmScoutRoleData::new)
            .setAddedVersion("4.5");

    /**
     * 独裁者角色（警长阵营特殊警卫）
     * - 占用 2 个警长位 (setOccupiedRoleCount(2))；仅 18 人及以上对局出现；默认最大 1 人
     * - 假心情（心情条为蓝色，参考大妖精 setMoodColor）；能看到计分板（构造器最后一项 true）
     * - 体力为平民的 2.5 倍；拥有被动收入 (setCanAutoAddMoney)；刷新概率 30%
     * - 本能透视仅 8 格，且所有玩家都显示为自己的颜色（客户端注册见 RoleInstinctRegister）
     * - 开局自带一把左轮手枪；商店可买裁决之剑（150，每次涨价 25）/ 独裁之书（150，仅一次）
     * - 死亡时掉落两把左轮手枪
     */
    public static final ResourceLocation DICTATOR_ID = Noellesroles.id("dictator");
    public static SRERole DICTATOR = TMMRoles.registerRole(
            new org.agmas.noellesroles.role.vigilante.DictatorRole(DICTATOR_ID,
                    new Color(60, 96, 176).getRGB(), true, false, SRERole.MoodType.FAKE,
                    (int) (TMMRoles.CIVILIAN.getMaxSprintTime() * 2.5), true))
            .setCanSeeCoin(true)
            .setVigilanteTeam(true)
            .setSpecialVigilante(true)
            .setOccupiedRoleCount(2)
            .setDefaultEnableNeededPlayerCount(18)
            .setDefaultMax(1)
            .setCanBeRandomedByOtherRoles(false)
            .setCanAutoAddMoney(true)
            .setDefaultEnableChance(3000)
            .setMoodColor(new Color(40, 110, 255))
            .setCanUseInstinctAndNightVision(true)
            .setToggledOnInstinctType(InstinctType.OBSERVER_ROLE_COLOR)
            .setRoleData(org.agmas.noellesroles.role_data.vigilante.DictatorRoleData::new)
            .setAddedVersion("4.4");

    /**
     * 祈月者 - 杀手阵营（只在水下地图刷新）。
     * <ul>
     * <li>常态拥有水下呼吸，可使用三叉戟（{@code setCanKillWithTrident}）</li>
     * <li>占用 2 个杀手位、刷新概率 50%、只在 18 人及以上对局刷新</li>
     * <li>与摘星者绑定生成；与水鬼、愚者双向互斥；无法被其它职业随机到</li>
     * <li>开局：忠诚 III 三叉戟 + 月之祝福；四个可切换技能见 {@code PoolerRoleData}</li>
     * </ul>
     */
    public static SRERole POOLER = TMMRoles.registerRole(new ExtraEffectRole(
            POOLER_ID,
            new Color(120, 180, 255).getRGB(), // 月白蓝
            false, // 杀手阵营
            true, // 有杀手能力
            SRERole.MoodType.FAKE,
            Integer.MAX_VALUE,
            true) {
        /** 祈月者的专属商店（三叉戟 / 减冷却 / 关灯 / 开锁器 / 撬棍 / 疯狂模式）。 */
        @Override
        public java.util.List<io.wifi.starrailexpress.util.ShopEntry> getShopEntries() {
            return org.agmas.noellesroles.role_data.killer.PoolerRoleData.buildShopEntries();
        }

        /** 疯狂模式拿三叉戟而不是球棒，并且职业武器结束时不回收。 */
        @Override
        public Item getPsychoItem() {
            return Items.TRIDENT;
        }

        @Override
        public boolean shouldClearGrantedPsychoWeapon(Player player, Item weapon) {
            return false;
        }
    }.addEffect(
                    new MobEffectInstance(
                            MobEffects.WATER_BREATHING,
                            30 * 20,
                            0,
                            true,
                            false,
                            true)))
            .setRoleData(org.agmas.noellesroles.role_data.killer.PoolerRoleData::new)
            .setCanSeeCoin(true)
            .setCanBeRandomedByOtherRoles(false)
            .setSpecialMapRole(MapSpecialFeatures.UNDERWATER)
            .setOccupiedRoleCount(2)
            .setDefaultMax(1)
            .setDefaultEnableChance(5000) // 50%
            .setDefaultEnableNeededPlayerCount(18)
            .setCanKillWithTrident(true)
            .setAddedVersion("4.5");

    /**
     * 摘星者 - 警长阵营（只在水下地图刷新）。
     * <ul>
     * <li>常态水下呼吸 + 夜视，可使用三叉戟与特殊原版武器，无法捡起左轮手枪</li>
     * <li>占用 2 个警长位，最大生成数量 0（只能与祈月者绑定生成），无法被其它职业随机到</li>
     * <li>开局：星之权杖；被动星之光环见 {@code StarGathererRoleData}</li>
     * </ul>
     */
    public static SRERole STAR_GATHERER = TMMRoles.registerRole(new ExtraEffectRole(
            STAR_GATHERER_ID,
            new Color(255, 230, 140).getRGB(), // 星光金
            true, // 警长阵营走 setVigilanteTeam
            false, // 无杀手能力
            SRERole.MoodType.REAL,
            Integer.MAX_VALUE,
            false).addEffect(
                    new MobEffectInstance(
                            MobEffects.WATER_BREATHING,
                            60 * 20,
                            0,
                            true,
                            false,
                            true))
                    .addEffect(
                            new MobEffectInstance(
                                    MobEffects.NIGHT_VISION,
                                    60 * 20,
                                    0,
                                    true,
                                    false,
                                    true)))
            .setRoleData(org.agmas.noellesroles.role_data.innocence.StarGathererRoleData::new)
            .setCanSeeCoin(true)
            .setVigilanteTeam(true)
            .setSpecialPolice(true)
            .setCanBeRandomedByOtherRoles(false)
            .setSpecialMapRole(MapSpecialFeatures.UNDERWATER)
            .setOccupiedRoleCount(2)
            .setDefaultMax(0)
            .setCanKillWithTrident(true)
            .setCanUseSpVanillaWeapon(true)
            .setCanPickUpRevolver(false)
            .setAddedVersion("4.5");

    /**
     * 攻城手 - 杀手阵营
     * - 属于杀手阵营 (isInnocent = false, canUseKiller = true)
     * - 假心情系统、无限冲刺时间、在计分板上显示
     * - 仅在使用「攻城手」（{@code MapSpecialFeatures.SIEGE}）标签的地图刷新，刷新概率 30%
     * - 无法被其它职业（赌徒等）随机到
     * - 商店：普通杀手商店 + 破墙弹（200 金币）/ 粘液弹（140 金币），见
     * {@link SiegeRole#getShopEntries()}
     */
    public static SRERole SIEGE = TMMRoles
            .registerRole(new SiegeRole(SIEGE_ID, new Color(178, 84, 42).getRGB(), false,
                    true, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true))
            .setSpecialMapRole(MapSpecialFeatures.SIEGE) // 仅攻城手地图
            .setCanBeRandomedByOtherRoles(false)         // 无法被其它职业随机到
            .setDefaultEnableChance(3000)                // 刷新概率 30%
            .setAddedVersion("4.4")
            .setDefaultMax(1);

    public static SRERole HUNTER = TMMRoles
            .registerRole(new NormalRole(HUNTER_ID, new Color(160, 82, 45).getRGB(), false,
                    true, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true))
            .setNeutrals(false).setCanSeeCoin(true)
            .setSpecialMapRole(MapSpecialFeatures.HORSE).setDefaultMax(1)
            .setCanBeRandomedByOtherRoles(false)
            .setRoleData(HunterRoleData::new)
            .setCanKillWithBowAndCrossbow(true);
    public static SRERole POISONER = TMMRoles
            .registerRole(new NormalRole(POISONER_ID, (new Color(115, 0, 57)).getRGB(), false,
                    true, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true))
            .setCanBePoisoned(false)
            .setDefaultEnableChance(5500).setDefaultEnableNeededPlayerCount(12);

    // 疫使与毒师互斥生成
    public static SRERole INFECTED = TMMRoles
            .registerRole(new NormalRole(INFECTED_ID, new Color(66, 181, 0).getRGB(), false,
                    false, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true) {
                // 阻止只存在疫使结束游戏
                @Override
                public boolean canIncreaseSurvivingKillers() {
                    return true;
                }
            })
            .setNeutralForKiller(true)
            .setCanUseInstinctAndNightVision(true)
            .setDefaultMax(1)
            .setCanSeeCoin(true)
            .setCanBeRandomedByOtherRoles(false)
            .setDefaultEnableChance(5000)
            .setDefaultEnableNeededPlayerCount(12)
            .setCannotAppearInCommandBlockEvent(true);

    /**
     * 葬仪角色 - 杀手方中立阵营
     * - 杀手方中立阵营 (isInnocent = false, canUseKiller = false, setNeutralForKiller =
     * true)
     * - 假心情系统
     * - 无限冲刺时间
     * - 在计分板上隐藏
     *
     * 技能（蹲下按技能键切换模式）：
     * - 曳柩：对尸体按下技能键，可以拖动尸体，再次按下放下并进入45秒冷却
     * - 丧钟：5格半径内玩家体力减少60%，进入60秒冷却
     * - 清洗：消除3格半径内血液，进入45秒冷却
     *
     * 尸匠：拥有造尸能力（搬运KinsWathe中造尸怪bodymaker的技能）
     * - 造出来的尸体物品栏为空
     *
     * 被动-引渡：杀手/杀手方中立/魔术师死亡时向所有杀手、杀手方中立和魔术师广播
     *
     * 商店：乘务员钥匙(100金币)、裹尸袋(150金币)、血瓶(75金币)
     */
    public static SRERole MORTICIAN_BODYMAKER = TMMRoles
            .registerRole(new NormalRole(MORTICIAN_BODYMAKER_ID, new Color(180, 160, 220).getRGB(), false,
                    false, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true))
            .setRoleData(MorticianBodyMakerRoleData::new)
            .setNeutralForKiller(true)
            .setCanUseInstinctAndNightVision(true)
            .setCanSeeCoin(true)
            .setDefaultMax(1);

    public static SRERole CUPID = TMMRoles
            .registerRole(new NormalRole(CUPID_ID, new Color(255, 105, 180).getRGB(), false,
                    false, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true))
            .setRoleData(CupidRoleData::new)
            .setNeutralForKiller(true)
            .setCanUseInstinctAndNightVision(true)
            .setCanSeeCoin(true)
            .setDefaultMax(1)
            .setDefaultEnableChance(5000).setDefaultEnableNeededPlayerCount(8);

    /**
     * 银翼 - 杀手方中立
     * - 技能 50s：获得一个电磁脉冲炸弹（最多持有一个）
     * - 使用炸弹后若技能没有冷却则进入 15s 冷却
     * - 炸弹命中：4s 无法使用物品 + 缓慢 III 4s
     * - 存活时每 5 秒获得 5 金币
     * - 正常做任务获得 50 金币
     * - 商店 125 金币购买机械小鸟
     */
    public static SRERole SILVER_WING = TMMRoles
            .registerRole(new NormalRole(SILVER_WING_ID, new Color(176, 196, 222).getRGB(), false,
                    false, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true)
                    .setRoleData(SilverWingRoleData::new))
            .setNeutralForKiller(true)
            .setCanUseInstinctAndNightVision(true)
            .setCanSeeCoin(true)
            .setDefaultMax(1)
            .setDefaultEnableChance(1000)
            .setDefaultEnableNeededPlayerCount(18)
            .setAddedVersion("4.4"); // versiontag 4.4

    public static SRERole SPELLBREAKER = TMMRoles
            .registerRole(new NormalRole(SPELLBREAKER_ID, (new Color(132, 46, 170)).getRGB(), false,
                    true, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true)
                    .setRoleData(SpellbreakerRoleData::new))
            .setCanSeeCoin(true).setDefaultMax(1);

    public static SRERole INSANE_KILLER = TMMRoles
            .registerRole(new NormalRole(
                    INSANE_KILLER_ID,
                    new Color(255, 0, 0, 192).getRGB(), false, true, SRERole.MoodType.FAKE,
                    Integer.MAX_VALUE, true).setRoleData(InsaneKillerRoleData::new));

    // 中立阵营角色
    public static SRERole COMMANDER = TMMRoles.registerRole(
            new NormalRole(COMMANDER_ID, new Color(185, 122, 87).getRGB(),
                    false, false, SRERole.MoodType.FAKE,
                    Integer.MAX_VALUE, true))
            .setCanSeeCoin(true).setCanPickUpRevolver(false).setNeutrals(true).setNeutralForKiller(true)
            .setCanUseInstinctAndNightVision(true);

    /**
     * Metadata-only neutral role. Players keep their original role after
     * replacement.
     */
    public static final SRERole FAKE_STEVE = TMMRoles.registerRole(
            new EggRole(FAKE_STEVE_ID, new Color(48, 48, 48).getRGB(),
                    false, false, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true))
            .setNeutrals(true)
            .setNeutralForKiller(false)
            .setCanSeeTeammateKillerRole(false)
            .setCanUseInstinctAndNightVision(false)
            .setCanPickUpRevolver(false)
            .setCanBeRandomedByOtherRoles(false)
            .setCanSetSpawnInfoInConfig(false)
            .setDefaultMax(0)
            .setEventEnableChance(FakeSteveDirector::onEventRollResult,
                    FakeSteveDirector::onEventRoundEnd,
                    () -> org.agmas.noellesroles.config.NoellesRolesConfig.instance().fakeSteveEnableChance)
            // 事件中立：登场由每局开局的随机事件掷骰决定
            .setEventNeutral(true)
            .setAddedVersion("4.4");

    /**
     * 命令方块事件本体。不分配给玩家，占满杀手名额。
     */
    public static final SRERole COMMAND_BLOCK = TMMRoles.registerRole(
            new EggRole(COMMAND_BLOCK_ID, new Color(90, 0, 140).getRGB(),
                    false, false, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true))
            .setNeutrals(true)
            .setNeutralForKiller(false)
            .setCanBeRandomedByOtherRoles(false)
            .setCanSetSpawnInfoInConfig(false)
            .setDefaultMax(0)
            .setHiddenForRoleRotation(true)
            .setEventEnableChance(CommandBlockDirector::onEventRollResult,
                    CommandBlockDirector::onEventRoundEnd,
                    CommandBlockDirector::chance)
            .setEventNeutral(true)
            .addFlag("Command_Role")
            .setAddedVersion("4.5");

    /** 黑夜事件元数据：不分配给玩家，不占职业名额，默认只由命令触发。 */
    public static final SRERole NIGHT_EVENT = TMMRoles.registerRole(
            new EggRole(Noellesroles.id("night_event"), new Color(42, 30, 64).getRGB(),
                    false, false, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true))
            .setNeutrals(true)
            .setNeutralForKiller(false)
            .setCanBeRandomedByOtherRoles(false)
            .setCanSetSpawnInfoInConfig(false)
            .setDefaultMax(0)
            .setHiddenForRoleRotation(true)
            .setEventEnableChance(org.agmas.noellesroles.game.night.NightEvent::onEventRollResult,
                    org.agmas.noellesroles.game.night.NightEvent::clear,
                    org.agmas.noellesroles.game.night.NightEvent::chance)
            .setEventNeutral(true)
            .setAddedVersion("4.5");

    /**
     * 万圣节事件元数据：不分配给玩家，不占职业名额。
     * 仅在启用了万圣节配置（settings.halloweenEventEnabled）的谋杀地图中必定生效，
     * 因此不需要设置事件发生概率；具体玩法由 HalloweenRuntime 按地图配置统一开关。
     */
    public static final SRERole HALLOWEEN_EVENT = TMMRoles.registerRole(
            new EggRole(Noellesroles.id("halloween_event"), new Color(142, 68, 173).getRGB(),
                    false, false, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true))
            .setNeutrals(true)
            .setNeutralForKiller(false)
            .setCanBeRandomedByOtherRoles(false)
            .setCanSetSpawnInfoInConfig(false)
            .setDefaultMax(0)
            .setHiddenForRoleRotation(true)
            .setEventNeutral(true)
            .setCanSpawnInMap((map, settings) -> settings != null && settings.halloweenEventEnabled)
            .setAddedVersion("4.5");

    /** 方块石头人。只由命令方块事件改写产生。 */
    public static final SRERole STONE_MAN = TMMRoles.registerRole(
            new StoneManRole(STONE_MAN_ID, new Color(130, 130, 130).getRGB(),
                    false, true, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true))
            .setCanSeeCoin(true)
            .setCanBeRandomedByOtherRoles(false)
            .setCanSetSpawnInfoInConfig(false)
            .setDefaultMax(0)
            .setHiddenForRoleRotation(true)
            .addFlag("Command_Role")
            .setAddedVersion("4.5");

    /** him。只由命令方块事件改写产生。 */
    public static final SRERole HIM = TMMRoles.registerRole(
            new HimRole(HIM_ID, new Color(40, 0, 0).getRGB(),
                    false, true, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true))
            .setCanSeeCoin(true)
            .setCanUseSpVanillaWeapon(true)
            .setCanBeRandomedByOtherRoles(false)
            .setCanSetSpawnInfoInConfig(false)
            .setDefaultMax(0)
            .setHiddenForRoleRotation(true)
            .addFlag("Command_Role")
            .setAddedVersion("4.5");

    /** Error404。只由命令方块事件改写产生。 */
    public static final SRERole ERROR_404 = TMMRoles.registerRole(
            new Error404Role(ERROR_404_ID, new Color(48, 0, 64).getRGB(),
                    false, true, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true))
            .setCanSeeCoin(true)
            .setCanBeRandomedByOtherRoles(false)
            .setCanSetSpawnInfoInConfig(false)
            .setDefaultMax(0)
            .setHiddenForRoleRotation(true)
            .addFlag("Command_Role")
            .setAddedVersion("4.5");


    /** 实体303。只由命令方块事件改写产生。无限体力。 */
    public static final SRERole ENTITY_303 = TMMRoles.registerRole(
            new Entity303Role(ENTITY_303_ID, new Color(120, 12, 12).getRGB(),
                    false, true, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true)
                    .setRoleData(Entity303RoleData::new))
            .setCanSeeCoin(true)
            .setCanBeRandomedByOtherRoles(false)
            .setCanSetSpawnInfoInConfig(false)
            .setDefaultMax(0)
            .setHiddenForRoleRotation(true)
            .addFlag("Command_Role")
            .setAddedVersion("4.5");

    /** Null。只由命令方块事件改写产生。无限体力。 */
    public static final SRERole ENTITY_NULL = TMMRoles.registerRole(
            new EntityNullRole(ENTITY_NULL_ID, new Color(70, 70, 88).getRGB(),
                    false, true, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true)
                    .setRoleData(EntityNullRoleData::new))
            .setCanSeeCoin(true)
            .setCanBeRandomedByOtherRoles(false)
            .setCanSetSpawnInfoInConfig(false)
            .setDefaultMax(0)
            .setHiddenForRoleRotation(true)
            .addFlag("Command_Role")
            .setAddedVersion("4.5");

    /** 远境。只由命令方块事件改写产生。无限体力。 */
    public static final SRERole FARLANDS = TMMRoles.registerRole(
            new FarlandsRole(FARLANDS_ID, new Color(120, 70, 200).getRGB(),
                    false, true, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true)
                    .setRoleData(FarlandsRoleData::new))
            .setCanSeeCoin(true)
            .setCanBeRandomedByOtherRoles(false)
            .setCanSetSpawnInfoInConfig(false)
            .setDefaultMax(0)
            .setHiddenForRoleRotation(true)
            .addFlag("Command_Role")
            .setAddedVersion("4.5");

    /** 白瞳。只由命令方块事件改写产生。无限体力。 */
    public static final SRERole WHITE_EYES = TMMRoles.registerRole(
            new WhiteEyesRole(WHITE_EYES_ID, new Color(230, 230, 245).getRGB(),
                    false, true, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true)
                    .setRoleData(WhiteEyesRoleData::new))
            .setCanSeeCoin(true)
            .setCanBeRandomedByOtherRoles(false)
            .setCanSetSpawnInfoInConfig(false)
            .setDefaultMax(0)
            .setHiddenForRoleRotation(true)
            .addFlag("Command_Role")
            .setAddedVersion("4.5");

    /** 雾客。只由命令方块事件改写产生。 */
    public static final SRERole FOG_GUEST = TMMRoles.registerRole(
            new org.agmas.noellesroles.game.command_block.FogGuestRole())
            .setCanBeRandomedByOtherRoles(false)
            .setCanSetSpawnInfoInConfig(false)
            .setDefaultMax(0)
            .setHiddenForRoleRotation(true)
            .addFlag("Command_Role")
            .setAddedVersion("4.5");

    /** 丝线人。只由命令方块事件改写产生。冲刺不缩短。 */
    public static final SRERole STRINGER = TMMRoles.registerRole(
            new StringerRole(STRINGER_ID, new Color(214, 176, 64).getRGB(),
                    false, true, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true)
                    .setRoleData(StringerRoleData::new))
            .setCanSeeCoin(true)
            .setCanBeRandomedByOtherRoles(false)
            .setCanSetSpawnInfoInConfig(false)
            .setDefaultMax(0)
            .setHiddenForRoleRotation(true)
            .addFlag("Command_Role")
            .setAddedVersion("4.5");

    /** 纸人。只由命令方块事件改写产生。冲刺不缩短。 */
    public static final SRERole PAPER_DOLL = TMMRoles.registerRole(
            new PaperDollRole(PAPER_DOLL_ID, new Color(236, 228, 206).getRGB(),
                    false, true, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true)
                    .setRoleData(PaperDollRoleData::new))
            .setCanSeeCoin(true)
            .setCanBeRandomedByOtherRoles(false)
            .setCanSetSpawnInfoInConfig(false)
            .setDefaultMax(0)
            .setHiddenForRoleRotation(true)
            .addFlag("Command_Role")
            .setAddedVersion("4.5");

    /** 芥末。只由命令方块事件改写产生，使用核心复活并升级傀儡。 */
    public static final SRERole MUSTARD = TMMRoles.registerRole(
            new MustardRole(MUSTARD_ID, new Color(174, 165, 56).getRGB(),
                    false, true, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true)
                    .setRoleData(MustardRoleData::new))
            .setCanSeeCoin(true)
            .setCanBeRandomedByOtherRoles(false)
            .setCanSetSpawnInfoInConfig(false)
            .setDefaultMax(0)
            .setHiddenForRoleRotation(true)
            .addFlag("Command_Role")
            .setAddedVersion("4.5");

    /** 芥末复活的玩家傀儡，不进入异常改写池。 */
    public static final SRERole MUSTARD_PUPPET = TMMRoles.registerRole(
            new MustardPuppetRole(MUSTARD_PUPPET_ID)
                    .setRoleData(MustardPuppetRoleData::new))
            .setCanBeRandomedByOtherRoles(false)
            .setCanSetSpawnInfoInConfig(false)
            .setDefaultMax(0)
            .setHiddenForRoleRotation(true)
            .setPassiveIncome(false)
            .setCanSeeCoin(false)
            .setAddedVersion("4.5");

    /** 钟摆。只由命令方块事件改写产生。先记下位置，再摆回去。 */
    public static final SRERole PENDULUM = TMMRoles.registerRole(
            new PendulumRole(PENDULUM_ID, new Color(210, 170, 70).getRGB(),
                    false, true, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true)
                    .setRoleData(PendulumRoleData::new))
            .setCanSeeCoin(true)
            .setCanBeRandomedByOtherRoles(false)
            .setCanSetSpawnInfoInConfig(false)
            .setDefaultMax(0)
            .setHiddenForRoleRotation(true)
            .addFlag("Command_Role")
            .setAddedVersion("4.5");

    /** 烛影。只由命令方块事件改写产生。看着烛火会把它吹灭。 */
    public static final SRERole CANDLE_SHADE = TMMRoles.registerRole(
            new CandleShadeRole(CANDLE_SHADE_ID, new Color(255, 150, 40).getRGB(),
                    false, true, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true)
                    .setRoleData(CandleShadeRoleData::new))
            .setCanSeeCoin(true)
            .setCanBeRandomedByOtherRoles(false)
            .setCanSetSpawnInfoInConfig(false)
            .setDefaultMax(0)
            .setHiddenForRoleRotation(true)
            .addFlag("Command_Role")
            .setAddedVersion("4.5");

    /** 恐惧魔王。只由命令方块事件改写产生。伪装成乘客，盯住别人会让所有人看见自己被注视。 */
    public static final SRERole DREADLORD = TMMRoles.registerRole(
            new DreadlordRole(DREADLORD_ID, new Color(40, 8, 48).getRGB(),
                    false, true, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true)
                    .setRoleData(DreadlordRoleData::new))
            .setCanSeeCoin(true)
            .setCanBeRandomedByOtherRoles(false)
            .setCanSetSpawnInfoInConfig(false)
            .setDefaultMax(0)
            .setHiddenForRoleRotation(true)
            .addFlag("Command_Role")
            .setAddedVersion("4.5");

    /**
     * Steve。命令方块局里必然出现的警长，不会自然刷新。
     * 铁镐挖任务点换成基础掉落，商店用这些掉落购买。
     */
    public static final SRERole STEVE = TMMRoles.registerRole(
            new SteveRole(STEVE_ID, new Color(80, 170, 70).getRGB(),
                    true, false, SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), false))
            .setVigilanteTeam(true)
            .setSpecialVigilante(true)
            .setCanSeeCoin(false)
            .setCanPickUpRevolver(false)
            .setCanUseSpVanillaWeapon(true)
            .setCanBeRandomedByOtherRoles(false)
            .setCanSetSpawnInfoInConfig(false)
            .setDefaultMax(0)
            .setHiddenForRoleRotation(true)
            .addFlag("Command_Role")
            .setAddedVersion("4.5");

    /** 异常。命令方块转化前一分钟的空壳中立，不会自然刷新。 */
    public static final SRERole ABNORMAL = TMMRoles.registerRole(
            new NormalRole(ABNORMAL_ID, new Color(180, 90, 220).getRGB(),
                    false, false, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true))
            .setNeutrals(true)
            .setNeutralForKiller(false)
            .setCanSeeCoin(false)
            .setCanPickUpRevolver(false)
            .setCanUseInstinctAndNightVision(false)
            .setCanBeRandomedByOtherRoles(false)
            .setCanSetSpawnInfoInConfig(false)
            .setDefaultMax(0)
            .setHiddenForRoleRotation(true)
            .setSpecialNeutral(true)
            .addFlag("Command_Role")
            .setAddedVersion("4.5");
    public static SRERole VULTURE = TMMRoles
            .registerRole(new NormalRole(VULTURE_ID, new Color(210, 105, 30).getRGB(), false,
                    false, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true)
                    .setRoleData(VultureRoleData::new))
            .setNeutralForKiller(true).setCanSeeTeammateKillerRole(false).setCanSeeBodyDeathReason(true)
            .setDefaultEnableNeededPlayerCount(8).setDefaultMax(1);

    /**
     * 鹈鹕角色 (Pelican)
     * - 独立胜利中立阵营 (isInnocent = false, canUseKiller = false, setNeutrals(true))
     * - 不帮助杀手阵营 (setNeutralForKiller(false))
     * - 技能：吞噬面前2.15格内的存活玩家进肚子里
     * - 蹲下+技能：释放最后吞噬的玩家
     * - 胜利条件：吞噬开局玩家数80%的玩家
     * - 本能透视范围：25格
     * - 只在12人及以上对局中出现（可配置）
     * - 刷新几率25%（可配置）
     */
    public static SRERole PELICAN = TMMRoles
            .registerRole(new NormalRole(PELICAN_ID, new Color(111, 138, 36).getRGB(), false,
                    false, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true)
                    .setRoleData(PelicanRoleData::new))
            .setNeutrals(true).setNeutralForKiller(false).setCanSeeTeammateKillerRole(false)
            .setDefaultMax(1)
            .setCanUseInstinctAndNightVision(true).setCanSeeCoin(true).setCanPickUpRevolver(false)
            .setCanBeRandomedByOtherRoles(false).setDefaultEnableNeededPlayerCount(16)
            .setDefaultEnableChance(4000);

    // ==================== Mafia 家族角色 归到彩蛋里 ====================
    // 注意：setMafiaTeam(true) 必须在 registerRole() 之前调用，否则角色不会被收集进
    // TMMRoles.CACHE.MAFIA_ROLES，导致 RoleInstinctRegister 的家族本能循环遗漏该角色。
    public static SRERole GODFATHER = TMMRoles
            .registerRole(new MafiaRole(GODFATHER_ID, new Color(199, 21, 133).getRGB(), false,
                    false, SRERole.MoodType.FAKE, TMMRoles.CIVILIAN.getMaxSprintTime() * 2, true)
                    .setMafiaTeam(true))
            .setNeutrals(true).setCanSeeTeammateKillerRole(false).setCanUseInstinctAndNightVision(true)
            .setCanSeeCoin(true).setOccupiedRoleCount(3).setDefaultMax(1)
            .setCanBeRandomedByOtherRoles(false)
            .setDefaultEnableNeededPlayerCount(18).setDefaultEnableChance(2000).setKillExtraCoinAwards(50)
            .setRoleData(GodfatherRoleData::new);
    public static SRERole MAFIOSO = TMMRoles
            .registerRole(new MafiaRole(MAFIOSO_ID, new Color(218, 112, 214).getRGB(), false,
                    false, SRERole.MoodType.FAKE, TMMRoles.CIVILIAN.getMaxSprintTime() * 2, true)
                    .setMafiaTeam(true))
            .setNeutrals(true).setCanSeeTeammateKillerRole(false).setCanUseInstinctAndNightVision(true)
            .setCanSeeCoin(true)
            .setDefaultMax(0)
            .setCanBeRandomedByOtherRoles(false)
            .setKillExtraCoinAwards(75);
    public static SRERole JANITOR = TMMRoles
            .registerRole(new MafiaRole(JANITOR_ID, new Color(255, 105, 180).getRGB(), false,
                    false, SRERole.MoodType.FAKE, TMMRoles.CIVILIAN.getMaxSprintTime() * 2, true)
                    .setMafiaTeam(true))
            .setNeutrals(true).setCanSeeTeammateKillerRole(false).setCanUseInstinctAndNightVision(true)
            .setCanSeeCoin(true).setDefaultMax(0).setCanBeRandomedByOtherRoles(false)
            .setKillExtraCoinAwards(75);
    public static SRERole NUTRITIONIST = TMMRoles
            .registerRole(new MafiaRole(NUTRITIONIST_ID, new Color(50, 205, 50).getRGB(), false,
                    false, SRERole.MoodType.FAKE, TMMRoles.CIVILIAN.getMaxSprintTime() * 2, true)
                    .setMafiaTeam(true))
            .setNeutrals(true).setCanSeeTeammateKillerRole(false).setCanUseInstinctAndNightVision(true)
            .setCanSeeCoin(true).setDefaultMax(0).setCanBeRandomedByOtherRoles(false)
            .setKillExtraCoinAwards(75);
    public static SRERole PARASOL = TMMRoles
            .registerRole(new MafiaRole(PARASOL_ID, new Color(0, 139, 139).getRGB(), false,
                    false, SRERole.MoodType.FAKE, TMMRoles.CIVILIAN.getMaxSprintTime() * 2, true)
                    .setMafiaTeam(true))
            .setNeutrals(true).setCanSeeTeammateKillerRole(false).setCanUseInstinctAndNightVision(true)
            .setCanSeeCoin(true).setDefaultMax(0).setCanBeRandomedByOtherRoles(false)
            .setKillExtraCoinAwards(50);

    // 验尸官
    public static SRERole CORONER = TMMRoles
            .registerRole(new CoronerRole(CORONER_ID, new Color(122, 122, 122).getRGB(),
                    TMMRoles.CIVILIAN.getMaxSprintTime()))
            .setCanSeeBodyDeathReason(true).setCanSeeBodyRoleInfo(true).setCanSeeBodyItems(true)
            .setDefaultMax(1).setCanSeeBodyKiller(false);

    // ==================== 自定义角色对象定义 ====================
    // 乘客阵营角色
    /**
     * 复仇者角色
     * - 属于乘客阵营 (isInnocent = true)
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 开局白板，没有任何物品
     * - 当绑定的玩家死亡时，获得左轮手枪并看到凶手
     * - 绑定方式：默认随机，可配置为瞄准绑定
     */
    public static SRERole AVENGER = TMMRoles.registerRole(new NormalRole(
            AVENGER_ID, // 角色 ID
            new Color(255, 140, 0).getRGB(), // 橙黄色 - 代表复仇的火焰
            true, // isInnocent = 乘客阵营
            false, // canUseKiller = 无杀手能力
            SRERole.MoodType.REAL, // 真实心情
            TMMRoles.CIVILIAN.getMaxSprintTime(), // 标准冲刺时间
            false // 不显示计分板
    ).setRoleData(AvengerRoleData::new));

    /**
     * 捣蛋鬼角色
     * - 不属于乘客阵营 (isInnocent = false)
     * - 不能使用杀手能力 (canUseKiller = false)，但有专属商店
     * - 假心情系统
     * - 标准冲刺时间
     * - 在计分板上隐藏
     * - 被动技能：每10秒获取50金币
     * - 专属商店：空包弹(100)、烟雾弹(300)、撬锁器(50)、关灯(200)
     * - 胜利条件：与杀手同胜
     */
    public static SRERole PRANKSTER = TMMRoles.registerRole(new NormalRole(
            PRANKSTER_ID, // 角色 ID
            new Color(176, 196, 222).getRGB(), // 灰色 - 代表捣蛋鬼的隐匿
            false, // isInnocent = 非乘客阵营
            false, // canUseKiller = 无杀手能力（使用专属商店）
            SRERole.MoodType.FAKE, // 假心情
            TMMRoles.CIVILIAN.getMaxSprintTime(), // 标准冲刺时间
            true // 隐藏计分板
    )).setNeutralForKiller(true)
            .setCanUseInstinctAndNightVision(true)
            .setCanSeeTeammateKillerRole(true)
            .setInstinctType(InstinctType.DEFAULT, InstinctType.NONE)
            .setBeSeenInstinctType(InstinctType.DEFAULT, InstinctType.NONE)
            .setRoleData(SlipperyGhostRoleData::new);

    /**
     * 工程师角色
     * - 属于乘客阵营 (isInnocent = true)
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 真实心情系统
     * - 标准冲刺时间
     * - 在计分板上显示
     * - 专属商店：
     * - 加固门道具(75金币)：右键门使其能防一次撬棍，蹲下右键被卡住的门可解除卡住
     * - 警报陷阱(120金币)：放置在门上，撬棍触发时发出警报声
     */
    public static SRERole ENGINEER = TMMRoles.registerRole(new NormalRole(
            ENGINEER_ID, // 角色 ID
            new Color(255, 179, 71).getRGB(), // 琥珀橙 - 代表工程帽/工具
            true, // isInnocent = 乘客阵营
            false, // canUseKiller = 无杀手能力
            SRERole.MoodType.REAL, // 真实心情
            TMMRoles.CIVILIAN.getMaxSprintTime(), // 标准冲刺时间
            false // 不显示计分板
    ));;

    public static final SRERole AUTO_MECHANIC = TMMRoles.registerRole(new AutoMechanicRole(AUTO_MECHANIC_ID))
            .setDefaultMax(1)
            .setAddedVersion("4.5");

    /**
     * 斗士角色
     * - 属于乘客阵营 (isInnocent = true)
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 真实心情系统
     * - 标准冲刺时间
     * - 在计分板上显示
     * - 技能"准备姿势"：
     * - 开局冷却45秒
     * - 使用后进入3秒攻击架势，获得"拳头"武器
     * - 进入架势时有1秒无敌
     * - 拳头左键：击退目标并造成4秒缓慢效果
     * - 攻击间隔1.2秒
     * - 使用后冷却80秒
     */
    public static SRERole FIGHTER = TMMRoles.registerRole(new NormalRole(
            FIGHTER_ID, // 角色 ID
            new Color(205, 92, 92).getRGB(), // 猩红色 - 代表热血/格斗
            true, // isInnocent = 乘客阵营
            false, // canUseKiller = 无杀手能力
            SRERole.MoodType.REAL, // 真实心情
            TMMRoles.CIVILIAN.getMaxSprintTime(), // 标准冲刺时间
            false // 不显示计分板
    ).setRoleData(BoxerRoleData::new));

    /**
     * 探员角色
     * - 属于乘客阵营 (isInnocent = true)
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 真实心情系统
     * - 标准冲刺时间
     * - 在计分板上显示
     * - 技能"审查"：
     * - 花费100金币
     * - 指针对准一名玩家并按下技能键
     * - 可以查看目标玩家的物品栏界面
     * - 如果目标玩家移动则会关闭界面
     * - 使用后冷却60秒
     */
    public static SRERole AGENT = TMMRoles.registerRole(new NormalRole(
            AGENT_ID, // 角色 ID
            new Color(205, 133, 63).getRGB(), // 棕色 - 代表侦探风衣
            true, // isInnocent = 乘客阵营
            false, // canUseKiller = 无杀手能力
            SRERole.MoodType.REAL, // 真实心情
            TMMRoles.CIVILIAN.getMaxSprintTime(), // 标准冲刺时间
            false // 不显示计分板
    ).setRoleData(AgentRoleData::new));;

    /**
     * 运动员角色
     * - 属于乘客阵营 (isInnocent = true)
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 真实心情系统
     * - 无限冲刺时间 (Integer.MAX_VALUE)
     * - 在计分板上显示
     * - 技能"疾跑"：
     * - 使用后获得20秒的速度效果（无粒子，不显示效果图标）
     * - 使用后冷却120秒（2分钟）
     */
    public static SRERole ATHLETE = TMMRoles.registerRole(new NormalRole(
            ATHLETE_ID, // 角色 ID
            new Color(65, 105, 225).getRGB(), // 天蓝色 - 代表运动/活力
            true, // isInnocent = 乘客阵营
            false, // canUseKiller = 无杀手能力
            SRERole.MoodType.REAL, // 真实心情
            Integer.MAX_VALUE, // 无限冲刺
            false // 不显示计分板
    )).setRoleData(AthleteRoleData::new);;

    /**
     * 明星角色
     * - 属于乘客阵营 (isInnocent = true)
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 真实心情系统
     * - 标准冲刺时间
     * - 在计分板上显示
     * - 被动技能：每20秒自动发光2秒
     * - 主动技能"聚光灯"：
     * - 使用后让10格范围内的玩家视野都看向自己
     * - 30秒冷却
     */
    public static SRERole SUPERSTAR = TMMRoles.registerRole(new NormalRole(
            SUPERSTAR_ID, // 角色 ID
            new Color(255, 240, 120).getRGB(), // 星辉黄 - 代表明星的聚光灯
            true, // isInnocent = 乘客阵营
            false, // canUseKiller = 无杀手能力
            SRERole.MoodType.REAL, // 真实心情
            TMMRoles.CIVILIAN.getMaxSprintTime(), // 标准冲刺时间
            false // 不显示计分板
    ).setRoleData(SuperStarRoleData::new));

    /**
     * 退伍军人角色
     * - 属于好人阵营 (isInnocent = true)
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 真实心情系统
     * - 标准冲刺时间
     * - 在计分板上显示
     * - 特殊能力：
     * - 开局获得一把刀
     * - 左键或右键击杀一人后刀消失
     */
    public static SRERole VETERAN = TMMRoles.registerRole(new NormalRole(
            VETERAN_ID, // 角色 ID
            new Color(85, 107, 47).getRGB(), // 暗橄榄绿 - 代表军装颜色
            true, // isInnocent = 好人阵营
            false, // canUseKiller = 无杀手能力
            SRERole.MoodType.REAL, // 真实心情
            TMMRoles.CIVILIAN.getMaxSprintTime(), // 标准冲刺时间
            false // 不显示计分板
    )).setCannotKnifeLeftClick(true).setServerGameTickEvent((player, gamecca) -> {
        VeteranKnifeHandler.tick(player);
    });

    /**
     * 歌手角色
     * - 属于好人阵营 (isInnocent = true)
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 真实心情系统
     * - 标准冲刺时间
     * - 在计分板上显示
     * - 特殊能力：
     * - 按技能键随机播放原版唱片音乐
     * - 60秒冷却
     */
    public static SRERole SINGER = TMMRoles.registerRole(new NormalRole(
            SINGER_ID, // 角色 ID
            new Color(255, 105, 180).getRGB(), // 热粉色 - 代表音乐与激情
            true, // isInnocent = 好人阵营
            false, // canUseKiller = 无杀手能力
            SRERole.MoodType.REAL, // 真实心情
            TMMRoles.CIVILIAN.getMaxSprintTime(), // 标准冲刺时间
            false // 不显示计分板
    ).setRoleData(SingerRoleData::new));

    /**
     * 心理学家角色
     * - 属于好人阵营 (isInnocent = true)
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 真实心情系统
     * - 标准冲刺时间
     * - 在计分板上显示
     * - 特殊能力：
     * - san满时，使用技能对准一个人
     * - 对方不动，超过10秒可以把对方san回复满
     * - 3分钟冷却
     */
    public static SRERole PSYCHOLOGIST = TMMRoles.registerRole(new NormalRole(
            PSYCHOLOGIST_ID, // 角色 ID
            new Color(64, 224, 208).getRGB(), // 青绿色 - 代表心灵治愈
            true, // isInnocent = 好人阵营
            false, // canUseKiller = 无杀手能力
            SRERole.MoodType.REAL, // 真实心情
            TMMRoles.CIVILIAN.getMaxSprintTime(), // 标准冲刺时间
            false // 不显示计分板
    ).setRoleData(PsychologistRoleData::new));

    /**
     * 摄影师角色
     * - 属于好人阵营 (isInnocent = true)
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 真实心情系统
     * - 标准冲刺时间
     * - 在计分板上显示
     * - 特殊能力：
     * - 可在商店购买拍立得相机
     * - 闪光灯致盲前方玩家并使隐身玩家发光3秒
     * - 可以拍摄照片记录犯罪现场
     * - 死亡时掉落照片
     */
    public static SRERole PHOTOGRAPHER = TMMRoles.registerRole(new NormalRole(
            PHOTOGRAPHER_ID, // 角色 ID
            new Color(72, 209, 204).getRGB(), // 青石色 - 代表相机镜头
            true, // isInnocent = 好人阵营
            false, // canUseKiller = 无杀手能力
            SRERole.MoodType.REAL, // 真实心情
            TMMRoles.CIVILIAN.getMaxSprintTime(), // 标准冲刺时间
            false // 不显示计分板
    ).setRoleData(PhotographerRoleData::new));

    /**
     * 画家角色
     * - 属于乘客阵营 (isInnocent = true)
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 真实心情系统
     * - 标准冲刺时间
     * - 在计分板上显示
     * - 技能一：绘画灵感 - 触发以下场景时获得画板，每种场景只会给予一次
     * 1. 捡起摄影师丢在地上的照片（exposure:stacked_photographs 或 exposure:photograph）
     * 2. 从地上捡起左轮手枪/巡警手枪
     * 3. 坐着的时间达到40秒
     * - 技能二：求索 - 游戏时间每过4分钟获得一个画板
     * - 技能三：挚友 - 当场上同时存在画家和作家时，同时给予作家和画家一个画板
     */
    public static SRERole PAINTER = TMMRoles.registerRole(new NormalRole(
            PAINTER_ID, // 角色 ID
            new Color(255, 182, 193).getRGB(), // 粉红色 - 代表画家的艺术气息
            true, // isInnocent = 乘客阵营
            false, // canUseKiller = 无杀手能力
            SRERole.MoodType.REAL, // 真实心情
            TMMRoles.CIVILIAN.getMaxSprintTime(), // 标准冲刺时间
            false // 不隐藏计分板
    )).setRoleData(PainterRoleData::new).setCanSeeCoin(true).setDefaultMax(1)
            .setDefaultEnableNeededPlayerCount(12)
            .setDefaultEnableChance(5000);

    public static SRERole CHALK_MASTER = TMMRoles.registerRole(
            new org.agmas.noellesroles.game.roles.innocence.chalk_master.ChalkMasterRole(CHALK_MASTER_ID))
            .setRoleData(org.agmas.noellesroles.role_data.innocence.ChalkMasterRoleData::new)
            .setCanSeeCoin(true)
            .setDefaultMax(1)
            .setDefaultEnableChance(4500);

    // 杀手阵营角色
    /**
     * 阴谋家角色
     * - 属于杀手阵营 (isInnocent = false, canUseKiller = true)
     * - 可以在商店购买"书页"物品（250金币）
     * - 右键使用书页打开GUI：选择玩家头像，再选择角色
     * - 如果猜测正确，目标玩家40秒后死亡
     * - 猜测错误无惩罚，但书页消耗
     */
    public static SRERole CONSPIRATOR = TMMRoles.registerRole(new NormalRole(
            CONSPIRATOR_ID, // 角色 ID
            new Color(85, 26, 139).getRGB(), // 深紫色 - 代表阴谋与神秘
            false, // isInnocent = 非乘客阵营
            true, // canUseKiller = 有杀手能力（可以使用地道、杀手聊天）
            SRERole.MoodType.FAKE, // 假心情
            Integer.MAX_VALUE, // 标准冲刺时间
            true // 隐藏计分板
    ).setRoleData(ConspiratorRoleData::new)).setCanBeRandomedByOtherRoles(false).setHiddenForRoleRotation(false);

    /**
     * 设陷者角色
     * - 属于杀手阵营 (isInnocent = false, canUseKiller = true)
     * - 假心情系统
     * - 标准冲刺时间
     * - 在计分板上隐藏
     * - 技能"灾厄印记"：
     * - 使用技能对准地面设置隐形陷阱
     * - 隐形的灾厄印记，其他玩家踩中会触发
     * - 触发效果：发出巨响暴露位置并发光，施加"标记"
     * - 被标记的玩家被囚禁在原地3秒
     * - 触发两次后囚禁延长到10秒
     * - 触发三次后囚禁延长到25秒
     */
    public static SRERole TRAPPER = TMMRoles.registerRole(new NormalRole(
            TRAPPER_ID, // 角色 ID
            new Color(180, 30, 20).getRGB(), // 深红色 - 代表陷阱与危险
            false, // isInnocent = 非乘客阵营
            true, // canUseKiller = 有杀手能力
            SRERole.MoodType.FAKE, // 假心情
            Integer.MAX_VALUE, // 标准冲刺时间
            true // 隐藏计分板
    ).setRoleData(TrapperRoleData::new));

    /**
     * 炸弹客角色
     * - 属于杀手阵营 (isInnocent = false, canUseKiller = true)
     * - 可以在商店购买炸弹
     * - 炸弹倒计时10秒，前5秒隐形
     * - 右键传递炸弹
     */
    public static SRERole BOMBER = TMMRoles.registerRole(new NormalRole(
            BOMBER_ID, // 角色 ID
            new Color(51, 51, 51).getRGB(), // 黑色/深灰色
            false, // isInnocent = 非乘客阵营
            true, // canUseKiller = 有杀手能力
            SRERole.MoodType.FAKE, // 假心情
            Integer.MAX_VALUE, // 标准冲刺时间
            true // 隐藏计分板
    ).setRoleData(BomberRoleData::new));

    /**
     * 迷失杀手角色 - 杀手阵营
     * - 杀手阵营 (isInnocent = false, canUseKiller = true)
     * - 默认杀手商店
     * - 与魔术师互斥生成
     * - 与命令方块事件互斥 (setCannotAppearInCommandBlockEvent(true))
     * - 不占用杀手位 (setOccupiedRoleCount(0))
     * - 没有杀手透视 (setCanUseInstinct(false))
     * - 杀手本能透视你时框与平民一致，看不到杀手同伙和职业信息 (setCanSeeTeammateKiller(false))
     * - 开局自带一把左轮手枪
     */
    public static SRERole LOST_KILLER = TMMRoles.registerRole(new NormalRole(
            LOST_KILLER_ID, // 角色 ID
            new Color(180, 30, 45).getRGB(), // 暗红色 - 独特的迷失感
            false, // isInnocent = 非乘客阵营
            true, // canUseKiller = 有杀手能力（默认杀手商店）
            SRERole.MoodType.FAKE, // 假心情
            Integer.MAX_VALUE, // 无限冲刺时间
            false // 隐藏计分板
    )).setOccupiedRoleCount(0) // 不占用杀手位
            .setCanUseInstinctAndNightVision(false) // 没有杀手透视
            .setCanSeeTeammateKillerRole(false) // 杀手本能看不到队友，对杀手的框显示如平民
            .setKillerTeammateScreenVisibility(true, false) // 其它职业的 screen 看不到迷失杀手的杀手同伙
            .setHideRoleInfoWhenSeen(true) // 别人靠近查看时不显示身份与杀手同伙
            .setCanBeRandomedByOtherRoles(false)
            .setCannotAppearInCommandBlockEvent(true) // 与命令方块事件互斥
            .setCanBeXiaonao(true) // 迷失可能小脑
            .setCanXiaonao(true) // 迷失可能小脑
            .setDefaultMax(1).setDefaultEnableChance(2000).setDefaultEnableNeededPlayerCount(12);

    /**
     * 判断角色是否应该在技能页面（Widget）中显示为可见的杀手同伙。
     * 若角色启用了杀手同伙可见性覆盖（{@link io.wifi.starrailexpress.api.SRERole#setKillerTeammateScreenVisibility}），
     * 则按该角色自身配置决定是否可见；否则按默认的杀手阵营逻辑判断。
     */
    public static boolean isVisibleKillerTeammate(io.wifi.starrailexpress.api.SRERole role) {
        if (role == null)
            return false;
        if (role.hasKillerTeammateVisibilityOverride())
            return role.canBeSeenAsKillerTeammate();
        // 杀手团队（含隐藏身份为杀手团队）：权威判定见 RoleTeam.isKillerTeam。
        if (RoleTeam.isKillerTeam(role) || RoleTeam.isKiller(role)) {
            return true;
        }
        return false;
    }

    // 中立阵营角色
    /**
     * 跟踪者角色
     * - 初始为中立阵营 (isInnocent = false, canUseKiller = false)
     * - 假心情系统
     * - 无限冲刺（一阶段）
     * - 在计分板上隐藏
     * - 两阶段进化 + 可购买刺客形态：
     * - 一阶段（潜伏者）：群体窥视积累能量，满150能量进阶
     * - 二阶段（觉醒猎手）：获得双刀能力，冷却沿用普通刀
     * - 刺客形态：商店购买后进入 Psycho 30秒并获得无碰撞，可以奔跑；
     * 右键走猎刀 usingItem 蓄力后向量冲刺，命中把一把未冷却的猎刀打上 5 秒冷却，
     * 释放后技能进入 3.5 秒冷却；Q 普通冲刺最多 1 次，贴墙仅此形态生效
     */
    public static SRERole STALKER = TMMRoles.registerRole(new NormalRole(
            STALKER_ID, // 角色 ID
            new Color(47, 79, 79).getRGB(), // 暗紫色 #4B0082
            false, // isInnocent = 非乘客阵营
            true, // canUseKiller = 杀手阵营
            SRERole.MoodType.FAKE, // 假心情
            Integer.MAX_VALUE, // 无限冲刺
            true // 隐藏计分板
    ) {
        @Override
        public Item getPsychoItem() {
            return ModItems.STALKER_KNIFE;
        }

        @Override
        public List<Item> getPsychoSupportedWeapons(Player player) {
            // 主副手狩猎匕首都是潜行者的 Psycho 兼容武器。
            return List.of(ModItems.STALKER_KNIFE, ModItems.STALKER_KNIFE_OFFHAND);
        }

        @Override
        public boolean shouldClearGrantedPsychoWeapon(Player player, Item weapon) {
            return false;
        }

        @Override
        public void serverTick(ServerPlayer player) {
            if (player.getOffhandItem().getItem() instanceof StalkerKnifeItem) {
                if (player.getMainHandItem().getItem() instanceof StalkerKnifeItem) {
                    if (player.getCooldowns().isOnCooldown(player.getMainHandItem().getItem())
                            && !player.getCooldowns().isOnCooldown(
                                    player.getOffhandItem().getItem())) {
                        // 交换位置
                        var temp = player.getMainHandItem();
                        var temp2 = player.getOffhandItem();
                        player.setItemInHand(InteractionHand.MAIN_HAND, temp2);
                        player.setItemInHand(InteractionHand.OFF_HAND, temp);

                    }
                    if (player.getCooldowns().isOnCooldown(player.getMainHandItem().getItem())
                            && !player.getCooldowns().isOnCooldown(
                                    player.getOffhandItem().getItem())) {
                        // 交换位置
                        var temp = player.getMainHandItem();
                        var temp2 = player.getOffhandItem();
                        player.setItemInHand(InteractionHand.MAIN_HAND, temp2);
                        player.setItemInHand(InteractionHand.OFF_HAND, temp);

                    }
                }
            }
            super.serverTick(player);
        }
    }.setRoleData(StalkerRoleData::new))
            .setMaxSprintTime(StalkerRoleData.MAX_SPRINT_TIME_IntSupplier);

    /**
     * 慕恋者角色
     * - 中立阵营 (isInnocent = false, canUseKiller = false)
     * - 假心情系统
     * - 标准冲刺时间
     * - 在计分板上隐藏
     * - 技能"群体窥视"：
     * - 按住技能键观察视野内的玩家
     * - 每名被观察玩家每秒 +1 能量
     * - 满300能量后变为随机杀手角色
     */
    public static SRERole ADMIRER = TMMRoles.registerRole(new NormalRole(
            ADMIRER_ID, // 角色 ID
            new Color(255, 192, 203).getRGB(), false, false, SRERole.MoodType.FAKE, Integer.MAX_VALUE,
            true)).setRoleData(AdmirerRoleData::new).setNeutralForKiller(true)
            .setCanUseInstinctAndNightVision(true)
            .setCanSeeTeammateKillerRole(false)
            .setToggledOnInstinctType(InstinctType.OBSERVER_ROLE_COLOR);

    /**
     * 傀儡师角色
     * - 初始为中立阵营 (isInnocent = false, canUseKiller = false)
     * - 假心情系统
     * - 标准冲刺时间
     * - 在计分板上隐藏
     * - 阶段一（收集阶段）：
     * - 右键尸体回收（消失），10秒冷却
     * - 收集人数 >= 游戏总人数/6 时变为杀手阵营
     * - 阶段二（杀手阶段）：
     * - 无法再回收尸体
     * - 使用技能制造假人（使用收集的尸体皮肤）
     * - 操控假人时，随机获得杀手职业
     * - 假人和本体物品栏独立
     * - 假人死亡回到本体，本体死亡则真正死亡
     * - 操控限时1分钟，技能冷却3分钟
     * - 本体状态无法购买商店
     */
    public static RandomColorUtil PUPPETEER_COLOR = new RandomColorUtil(50, true);
    public static SRERole PUPPETEER = TMMRoles.registerRole(new NormalRole(
            PUPPETEER_ID, // 角色 ID
            new Color(138, 43, 226).getRGB(), // 深紫罗兰色 - 代表操控与神秘
            false, // isInnocent = 非乘客阵营
            false, // canUseKiller = 无杀手能力（初始）
            SRERole.MoodType.FAKE, // 假心情
            TMMRoles.CIVILIAN.getMaxSprintTime(), // 标准冲刺时间
            true // 隐藏计分板
    ) {
        @Override
        public int getMoodColor() {
            return PUPPETEER_COLOR.getOrRandomColor();
        }
    }).setComponentKey(PuppeteerPlayerComponent.KEY).setAutoReset(false).setNeutralForKiller(true)
            .setHiddenForRoleRotation(true)
            .setCanUseInstinctAndNightVision(true);

    /**
     * 监察员角色
     * - 属于好人阵营 (isInnocent = true)
     * - 技能：标记一名玩家并透视其位置，冷却60秒
     */
    public static SRERole MONITOR = TMMRoles.registerRole(new NormalRole(
            MONITOR_ID, // 角色 ID
            new Color(32, 201, 151).getRGB(), // 蓝绿色
            true, // isInnocent = 好人阵营
            false, // canUseKiller = 无杀手能力
            SRERole.MoodType.REAL, // 真实心情
            TMMRoles.CIVILIAN.getMaxSprintTime(), // 标准冲刺时间
            false // 不显示计分板
    ).setRoleData(MonitorRoleData::new).setCanSeeCoin(true))
            .setDefaultEnableChance(7500);

    /**
     * 中控员角色
     * - 平民阵营（isInnocent = true），没有杀手能力
     * - 真实心情、标准冲刺时间、显示计分板
     * - 任务点透视：可以透视场上所有监控摄像头与控制台的位置（与滞时鬼一致）
     * - 商店：100 金币的远程监控终端（与保安商店中的一致）
     * - 三个技能共用技能切换键：动态模块 / 红外线扫描仪 / 激光模块
     * - 改造只影响摄像头监控画面与监控区域，不改动摄像头本身的位置
     * - 职业相关规则全部集中在 CentralControlRole 里
     */
    public static SRERole CENTRAL_CONTROL = TMMRoles.registerRole(new CentralControlRole(
            CENTRAL_CONTROL_ID,
            new Color(64, 196, 214).getRGB(), // 青色 - 代表监控与线路
            true, // isInnocent = 平民阵营
            false, // canUseKiller = 没有杀手能力
            SRERole.MoodType.REAL,
            TMMRoles.CIVILIAN.getMaxSprintTime(),
            false // 不隐藏计分板
    ).setRoleData(CentralControlRoleData::new))
            .setCanSeeCoin(true)
            .setCanUseInstinctAndNightVision(false)
            .setDefaultEnableChance(8000)
            .setDefaultMax(1)
            .setAddedVersion("4.5");

    /**
     * 灵界行者角色（Spark 联动职业）
     * - 平民阵营（isInnocent = true），没有杀手能力
     * - 真实心情、标准冲刺时间
     * - 技能：灵魂离体（持续 15 秒，冷却 40 秒），原地留下玩家傀儡（玩家傀儡本体死亡则直接死亡）
     * - 灵魂态：隐身、无敌、里世界滤镜、里世界视野、耳聋、本能隐匿；可以飞行、穿墙，最远离开本体 30 格
     * - 第二次按技能键返回本体，并清理重置一切灵魂态附加内容
     * - 职业相关规则全部集中在 SpiritWalkerRoleData 里
     */
    public static SRERole SPIRIT_WALKER = TMMRoles.registerRole(new SpiritWalkerRole(
            SPIRIT_WALKER_ID,
            new Color(160, 100, 220).getRGB(), // 灵魂紫 - 代表灵魂离体
            true, // isInnocent = 平民阵营
            false, // canUseKiller = 没有杀手能力
            SRERole.MoodType.REAL,
            TMMRoles.CIVILIAN.getMaxSprintTime(),
            false // 不隐藏计分板
    ).setRoleData(SpiritWalkerRoleData::new))
            .setCanSeeCoin(true)
            .setCanUseInstinctAndNightVision(false)
            .setDefaultMax(1)
            .addFlag("spark_link")
            .setAddedVersion("4.5");

    /**
     * 连环杀手角色（Spark 联动职业）
     * - 杀手阵营（isInnocent = false, canUseKiller = true）
     * - 假心情、无限冲刺、显示计分板
     * - 开局随机锁定一名非杀手阵营的目标（优先排除拥有无敌 / 隐身效果的玩家），目标中途获得无敌或隐身时自动更换
     * - 目标在本能透视中显示为蓝色框
     * - 亲手击杀目标额外获得 50 金币；若用刀 / 左轮手枪击杀，对应武器冷却减少 50%
     * - 商店沿用杀手默认商店
     * - 职业相关规则全部集中在 SerialKillerRoleData 里
     */
    public static SRERole SERIAL_KILLER = TMMRoles.registerRole(new SerialKillerRole(
            SERIAL_KILLER_ID,
            new Color(102, 34, 34).getRGB(), // 暗红 - 连环杀手的血色
            false, // isInnocent = 杀手阵营
            true, // canUseKiller = 有杀手能力
            SRERole.MoodType.FAKE,
            Integer.MAX_VALUE,
            true
    ).setRoleData(SerialKillerRoleData::new))
            .setDefaultMax(1)
            .addFlag("spark_link")
            .setAddedVersion("4.5");

    /**
     * 规划大师角色（Spark 联动职业）
     * - 平民阵营（isInnocent = true），没有杀手能力
     * - 真实心情、标准冲刺时间
     * - 被动「预知」：随时知道自身下一个任务的种类与刷新时间（显示在规划大师 HUD，与统一技能 HUD 结合）
     * - 技能「推荐任务」：花费 25 金币，为准星下 32 格内、视线可及的玩家添加一项任务（不会与已有任务重复），
     *   准星下没有人时推荐给自己；平民阵营完成后额外获得 15 金币并额外回复 25% 理智，其它阵营额外获得 5 金币；冷却 35 秒
     * - 专属道具「任务单」（75 金币，手持时不可见）：右键 5 格内指针指向的玩家刷新其全部任务，对着空气右键刷新自己
     * - 职业相关规则全部集中在 PlannerRoleData / PlannerRole 里
     */
    public static SRERole PLANNER = TMMRoles.registerRole(new PlannerRole(
            PLANNER_ID,
            new Color(80, 170, 255).getRGB(), // 规划蓝 - 代表规划与安排
            true, // isInnocent = 平民阵营
            false, // canUseKiller = 没有杀手能力
            SRERole.MoodType.REAL,
            TMMRoles.CIVILIAN.getMaxSprintTime(),
            false // 不隐藏计分板
    ).setRoleData(PlannerRoleData::new))
            .setCanSeeCoin(true)
            .setCanUseInstinctAndNightVision(false)
            .setDefaultMax(1)
            .addFlag("spark_link")
            .setAddedVersion("4.5");


    /**
     * 记录员角色
     * - 中立阵营 (isInnocent = false, canUseKiller = false)
     * - 假心情系统
     * - 标准冲刺时间
     * - 在计分板上隐藏
     * - 目标：使用笔记选择人和对应职业，如果正确人数达到2/5,获得独立胜利
     */
    public static SRERole RECORDER = TMMRoles.registerRole(new NormalRole(
            RECORDER_ID, // 角色 ID
            new Color(95, 158, 160).getRGB(), // 矢车菊蓝
            false, // isInnocent = 非乘客阵营
            false, // canUseKiller = 无杀手能力
            SRERole.MoodType.FAKE, // 假心情
            TMMRoles.CIVILIAN.getMaxSprintTime(), // 标准冲刺时间
            true // 隐藏计分板
    )).setRoleData(RecorderRoleData::new).setCanUseInstinctAndNightVision(true).setNeutrals(true)
            .setDefaultEnableNeededPlayerCount(10);

    /**
     * 故障机器人角色
     * - 乘客阵营 (isInnocent = true)
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 小丑心情 (假心情)
     * - 双倍体力上限
     * - 每局只能有 1 个
     * - 专属商店：夜视仪(150金币)、萤石粉(50金币)
     * - 每1分钟自动获得缓慢10 2秒
     * - 被击倒时生成半径4的缓慢2效果云，持续5秒
     */
    public static SRERole GLITCH_ROBOT = TMMRoles.registerRole(new NormalRole(
            GLITCH_ROBOT_ID, // 角色 ID
            new Color(211, 196, 250).getRGB(), // 灰色 - 代表机器人
            true, // isInnocent = 乘客阵营
            false, // canUseKiller = 无杀手能力
            SRERole.MoodType.FAKE, // 小丑心情（假心情）
            Integer.MAX_VALUE, // 双倍体力上限
            false // 不隐藏计分板
    ), "slay_the_spire").setRoleData(GlitchRobotRoleData::new).setCanSeeCoin(true)
            .setCanBePoisoned(false)
            .setDefaultMax(1);

    /**
     * 年兽角色 - 中立阵营
     * - 中立阵营 (isInnocent = false, canUseKiller = false)
     * - 真实心情
     * - 1.5倍体力
     * - 在杀手视角为好人
     * - 被动：完成任务维持san值
     * - 黑暗环境获得护盾试剂和速度二（一局一次）
     * - 可购买关灯（200金币）
     * - 除岁：所有人获得4个鞭炮，年兽5格内12个鞭炮则年兽死亡
     * - 红包：每2个任务获得1个红包，对他人发放红包可获得100金币
     * - 恭喜发财：剩余5分钟时播放音乐，全场存活玩家获得100金币并回满san
     * - 胜利条件：游戏结束时存活
     */
    public static SRERole NIAN_SHOU = TMMRoles.registerRole(new NianShouRole(
            NIAN_SHOU_ID, // 角色 ID
            new Color(255, 99, 71).getRGB(), // 番茄红 - 代表年兽的喜庆与压迫感
            false, // isInnocent = 非乘客阵营（中立）
            false, // canUseKiller = 无杀手能力（但可以购买关灯）
            SRERole.MoodType.REAL, // 真实心情
            (int) (TMMRoles.CIVILIAN.getMaxSprintTime() * 1.5), // 1.5倍体力
            true // 隐藏计分板
    ).setRoleData(NianShouRoleData::new).setCanSeeCoin(true).setNeutrals(true))
            .setDefaultEnableChance(2000)
            .setCannotAppearInCommandBlockEvent(true);

    /**
     * 小偷角色 - 中立阵营
     * - 中立阵营 (isInnocent = false, canUseKiller = false)
     * - 假心情 (MoodType.FAKE)
     * - 无限冲刺时间
     * - 技能：蹲下按技能键切换偷钱/偷物品模式，按技能键释放技能（冷却30s，偷取失败不进入冷却）
     * - 偷钱：偷取目标100金币（目标必须至少有100金币）
     * - 偷物品：仿照StupidExpress2的小偷机制
     * - 被动：杀一人获得100金币
     * - 独立胜利条件：手持小偷的荣誉（金锭）回房间睡觉则独立胜利
     * - 小偷的荣誉所需金币数 = 游戏开始总人数 * 75
     */
    public static SRERole THIEF = TMMRoles.registerRole(new NormalRole(
            THIEF_ID, // 角色 ID
            new Color(212, 175, 55).getRGB(), // 金棕色 - 代表财富与贪婪
            false, // isInnocent = 非乘客阵营
            false, // canUseKiller = 无杀手能力
            SRERole.MoodType.FAKE, // 假心情
            Integer.MAX_VALUE, // 无限冲刺时间
            true // 隐藏计分板
    ) {
        @Override
        public List<ItemStack> getDefaultItems() {
            ArrayList<ItemStack> itemStacks = new ArrayList<>();
            itemStacks.add(new ItemStack(Items.BUNDLE));
            return itemStacks;
        }
    }).setRoleData(ThiefRoleData::new).setCanSeeCoin(true).setNeutrals(true)
            .setCanSeeTeammateKillerRole(false).setDefaultEnableChance(5000)
            .setDefaultEnableNeededPlayerCount(10).setKillExtraCoinAwards(200);

    /**
     * 雇佣兵角色 - 中立阵营（非独立胜利）
     * - 默认无雇佣任务时发光
     * - 默认无雇佣任务时拥有2层护盾
     * - 仅可击杀雇佣目标或打破其护盾者
     */
    public static SRERole MERCENARY = TMMRoles.registerRole(new NormalRole(
            MERCENARY_ID,
            new Color(176, 128, 96).getRGB(),
            false,
            false,
            SRERole.MoodType.FAKE,
            Integer.MAX_VALUE,
            true)).setRoleData(MercenaryRoleData::new).setCanSeeCoin(true).setNeutrals(true)
            .setCanSeeTeammateKillerRole(false).setCanUseInstinctAndNightVision(false).setDefaultMax(1)
            .setDefaultEnableChance(1000).setDefaultEnableNeededPlayerCount(12)
            .setBeSeenInstinctType(InstinctType.DEFAULT, InstinctType.NONE)
            // 特殊中立
            .setSpecialNeutral(true);

    /**
     * 秉烛人角色 - 中立阵营
     * - 仅在12人及以上对局刷新
     * - 独立胜利条件：完成指定次数的尸体秉烛
     * - 技能：消耗次数隐身18秒（次数来自成功为对应尸体秉烛）
     */
    public static SRERole CANDLE_BEARER = TMMRoles.registerRole(new NormalRole(
            CANDLE_BEARER_ID,
            new Color(255, 210, 120).getRGB(),
            false,
            false,
            SRERole.MoodType.FAKE,
            Integer.MAX_VALUE,
            true)).setRoleData(CandleBearerRoleData::new).setCanSeeCoin(true).setNeutrals(true)
            .setCanSeeTeammateKillerRole(false).setCanUseInstinctAndNightVision(true)
            .setDefaultEnableNeededPlayerCount(12)
            .setBeSeenInstinctType(InstinctType.DEFAULT, InstinctType.NONE);

    /**
     * 逐日者角色 - 独立胜利中立阵营
     * - 使用 teamtype 直接定义（NEUTRAL_INDEPENDENT_WIN 独立胜利中立）
     * - 无限体力、假心情、可见计分板
     * - 仅在12人及以上对局刷新，刷新概率5000/10000
     * - 其他玩家只有处于其20格范围内时才能透视他
     * - 需要完成「开局人数/3」个任务，且时间耗尽（winstate为time）时，代替好人获得独立胜利
     * - 每完成1个任务：局内计时器1秒所需的现实时间减少0.075秒（至多0.6秒，即2.5倍速），并储存20秒逐日时刻（至多120秒）
     * - 技能：消耗所有逐日时刻使局内时间快进对应数值，冷却150秒
     * - 距胜利还剩1个任务时全程发光并播放音效，直至游戏结束；死亡返还所有逐日时刻并恢复正常流速
     * - 商店：200金币购买「跳过任务」
     * - 无法在命令方块事件中出现
     * - 与迪奥（DIO）互斥生成（见 ModRoles#init 的双向互斥声明）
     */
    public static SRERole DAYWALKER = TMMRoles.registerRole(new DaywalkerRole(
            DAYWALKER_ID,
            new Color(255, 156, 0).getRGB(), // 橙金色 - 追逐时间的终点
            NormalRole.RoleType.INDEPENDENT_WIN_NEUTRAL, // 独立胜利中立（teamtype 直接定义）
            SRERole.MoodType.FAKE, // 假心情
            Integer.MAX_VALUE, // 无限体力
            true // 可见计分板
    )).setRoleData(DaywalkerRoleData::new)
            .setCanSeeCoin(true)
            .setNeutrals(true)
            .setCanSeeTeammateKillerRole(false)
            .setCanUseInstinctAndNightVision(false)
            .setDefaultMax(1)
            .setDefaultEnableChance(5000) // 刷新概率 5000/10000
            .setDefaultEnableNeededPlayerCount(12) // 12人时才启用
            .setCannotAppearInCommandBlockEvent(true);
            // 被看直觉保持默认（DEFAULT）：其他玩家可透视逐日者，但仅限20格范围内
            // （距离限制见 RoleInstinctRegister 的 ALIVE_COMMON_BEFORE_EVENT）

    public static SRERole RAVEN = TMMRoles.registerRole(new RavenRole(
            RAVEN_ID,
            new Color(130, 100, 160).getRGB(),
            false,
            false,
            SRERole.MoodType.FAKE,
            Integer.MAX_VALUE,
            true))
            .setRoleData(RavenRoleData::new).setCanSeeCoin(true).setNeutrals(true).setCanBeRandomedByOtherRoles(false)
            .setCanSeeTeammateKillerRole(false).setCanUseInstinctAndNightVision(true)
            .setDefaultEnableNeededPlayerCount(10)
            .setCannotAppearInCommandBlockEvent(true);

    public static SRERole ECHO_LISTENER = TMMRoles.registerRole(new EggRole(
            ECHO_LISTENER_ID, new Color(78, 110, 122).getRGB(), false, false,
            SRERole.MoodType.FAKE, Integer.MAX_VALUE, true) {
        @Override
        public void onFinishQuest(Player player, String quest) {
            super.onFinishQuest(player, quest);
            if (player instanceof ServerPlayer serverPlayer) {
                SREPlayerShopComponent.KEY.get(serverPlayer).addToBalance(50);
            }
        }

        @Override
        public void onDeath(Player victim, boolean spawnBody, @Nullable Player killer, ResourceLocation deathReason,
                boolean forceDeath) {
            if (!forceDeath) {
                DefibrillatorComponent component = ModComponents.DEFIBRILLATOR.get(victim);
                component.triggerDeath(60 * 20, null, victim.position());
            }
        }
    }).setRoleData(EchoListenerRoleData::new)
            .setCanSeeCoin(true)
            .setNeutrals(true)
            .setNeutralForKiller(false)
            .setNeutralForInnocent(true)
            .setDefaultEnableChance(500)
            .setCanUseInstinctAndNightVision(false)
            .setDefaultMax(1);

    public static SRERole REASONER = TMMRoles.registerRole(new NormalRole(
            REASONER_ID,
            new Color(212, 178, 92).getRGB(),
            false,
            false,
            SRERole.MoodType.FAKE,
            Integer.MAX_VALUE,
            true)).setRoleData(ReasonerRoleData::new).setCanSeeCoin(true).setNeutrals(true)
            .setCanSeeTeammateKillerRole(false).setCanUseInstinctAndNightVision(true)
            .setDefaultMax(1).setDefaultEnableNeededPlayerCount(10).setDefaultEnableChance(6500)
            .setCanUseInstinctAndNightVision(true).setInstinctType(InstinctType.NONE, InstinctType.NONE);

    /**
     * 变声怪杰角色 - 杀手方中立阵营
     * - 中立阵营 (isInnocent = false, canUseKiller = true)
     * - 假心情 (MoodType.FAKE)
     * - 无限体力 (Integer.MAX_VALUE 冲刺时间)
     * - 在计分板上隐藏
     * - 不给予初始物品（开局自带 100 金币用于商店）
     * - 本能透视：看所有玩家都显示为自己的颜色 (OBSERVER_ROLE_COLOR)
     * - 商店（见 RoleShopHandler）：100 金币购买开锁器
     * - 技能（见 ModRolesInitialEventRegister 注册）：
     * - 蹲下+技能键(G)：标记准星玩家（冷却20秒）
     * - 技能键(G)：对全部被标记目标施加当前选择的变声效果（持续60秒，冷却60秒）
     * - 技能切换键(Y)：切换变声种类
     * - 蹲下+技能切换键(Y)：切换变声等级
     */
    public static SRERole VOICE_CHANGER = TMMRoles.registerRole(new NormalRole(
            VOICE_CHANGER_ID, // 角色 ID
            new Color(148, 0, 211).getRGB(), // 深紫罗兰 - 代表变声/神秘
            false, // isInnocent = 非乘客阵营（杀手方中立）
            false, // canUseKiller = 有杀手能力
            SRERole.MoodType.FAKE, // 假心情
            Integer.MAX_VALUE, // 无限体力（冲刺时间）
            true // 隐藏计分板
    )).setRoleData(VoiceChangerRoleData::new)
            .setCanUseInstinctAndNightVision(true)
            .setToggledOnInstinctType(InstinctType.OBSERVER_ROLE_COLOR)
            .setNeutrals(true)
            .setNeutralForKiller(true)
            .setDefaultMax(1);
    /**
     * 阿蒙（诡秘之主）—— 中立彩蛋独立胜利角色，核心机制「寄生」。
     * - 中立独立胜利 (setNeutrals(true)，setNeutralForKiller(false) 杀手视角为好人)
     * - 无武器、不开杀手商店、不能捡枪
     * - 直觉仅透视被时之虫标记的宿主
     * - 未终局寄宿不操控宿主；隐秘种下时之虫同化他人，可主动夺舍 / 致命伤时自动夺舍续命
     * - 胜利条件「夺舍并幸存」在 CustomWinnerClass 判定
     */
    public static SRERole AMON = TMMRoles.registerRole(new EggRole(
            AMON_ID,
            new Color(120, 110, 140).getRGB(),
            false,
            false,
            SRERole.MoodType.FAKE,
            TMMRoles.CIVILIAN.getMaxSprintTime() * 2,
            true) {
        @Override
        public List<ItemStack> getDefaultItems() {
            var itemStacks = new ArrayList<ItemStack>();
            itemStacks.add(Items.BUNDLE.getDefaultInstance());
            return itemStacks;
        }
    }, "lord_of_mysteries")
            .setRoleData(AmonRoleData::new)
            .setNeutrals(true).setNeutralForKiller(false)
            .setCanSeeTeammateKillerRole(false).setCanPickUpRevolver(false)
            .setCanUseInstinctAndNightVision(true)
            .setInstinctType(InstinctType.NONE, InstinctType.NONE)
            .setCanSeeCoin(true)
            .setCanBeRandomedByOtherRoles(false)
            .setDefaultMax(1)
            .setDefaultEnableNeededPlayerCount(10)
            .setDefaultEnableChance(2500)
            .setCannotAppearInCommandBlockEvent(true);

    /**
     * 宿命的罪人 —— 中立独立胜利角色。
     * - 中立独立胜利（setNeutrals(true)，杀手视角不视为队友）
     * - 通过以不同死因死去累积胜利进度（人数越多需要越多，区间由
     *   {@code NoellesRolesConfig.doomedSinnerMinReasons / doomedSinnerMaxReasons} 决定）
     * - 每次非彻底死亡后在自己的房间复活，尸体数秒后消失
     * - 同一死因死去 3 次则彻底死亡；退出游戏（掉入后室）与挂机死亡直接彻底死亡且不推进进度
     * - 技能 1「命运的启示」近距离查看目标杀人方式；技能 2「重启」死亡脱离
     * - 本能透视只能看到 30 格内的其他玩家（渲染见 RoleInstinctRegister）
     * - 不计入其它职业的独立胜利人数结算
     * 胜利条件在 CustomWinnerClass 判定，技能在 ModRolesInitialEventRegister 注册。
     */
    public static SRERole DOOMED_SINNER = TMMRoles.registerRole(new EggRole(
            DOOMED_SINNER_ID,
            new Color(126, 36, 84).getRGB(), // 暗紫红 - 宿命与罪
            false,
            false,
            SRERole.MoodType.FAKE,
            Integer.MAX_VALUE,
            true) {
        @Override
        public boolean onUseGun(Player player) {
            return false;
        }

        @Override
        public boolean onUseDerringer(Player player) {
            return false;
        }

        @Override
        public boolean onUseKnife(Player player) {
            return false;
        }
    }, "lord_of_mysteries")
            .setRoleData(DoomedSinnerRoleData::new)
            .setNeutrals(true).setCanSeeTeammateKillerRole(false)
            .setCanUseInstinctAndNightVision(true)
            .setCanSeeCoin(true)
            .setNotCountedInOtherRoleVictory(true)
            .setDefaultMax(1)
            .setDefaultEnableNeededPlayerCount(12)
            .setDefaultEnableChance(5000);

    /**
     * 林家子弟 —— 中立独立胜利角色。
     * - 中立独立胜利（setNeutrals(true)，杀手视角不视为队友）
     * - 仅在 12 人及以上对局刷新，与小偷互斥生成
     * - 开局获得人数 × 250 金币，花光全部金币即获胜
     * - 可丢弃钥匙以外的物品（信封也可丢弃）；商店购买一层护盾；售货机购买有冷却
     * - 被动透视未持械平民/杀手；无法杀人，攻击会金钱禁锢，被攻击获得隐身
     * - 技能见 ModRolesInitialEventRegister
     */
    public static SRERole LIN_FAMILY = TMMRoles.registerRole(new EggRole(
            LIN_FAMILY_ID,
            new Color(196, 148, 39).getRGB(),
            false,
            false,
            SRERole.MoodType.FAKE,
            Integer.MAX_VALUE,
            true) {
        @Override
        public List<ItemStack> getDefaultItems() {
            var list = new ArrayList<ItemStack>();
            list.add(Items.BUNDLE.getDefaultInstance().copy());
            return list;
        }
    })
            .setRoleData(LinFamilyRoleData::new)
            .setNeutrals(true)
            .setCanSeeTeammateKillerRole(false)
            .setCanUseInstinctAndNightVision(true)
            .setCanSeeCoin(true)
            .setCanPickUpRevolver(false)
            .setCanAutoAddMoney(true)
            .setCanBeRandomedByOtherRoles(false)
            .setCanHavePassiveIncome(false)
            .setToggledOnInstinctType(
                    InstinctType.customWithFunction((self, target, selfRole, targetRole) -> {
                        if (target == null) {
                            return InstinctType.NONE;
                        }
                        LinFamilyRoleData data = RoleData.getNullable(LinFamilyRoleData.class,
                                self);
                        if (data != null && data.isXrayTarget(target.getUUID())) {
                            return InstinctType.custom(selfRole.color());
                        }
                        return InstinctType.NONE;
                    }))
            .setBeSeenInstinctType(InstinctType.DEFAULT,
                    InstinctType.custom(new Color(196, 148, 39).getRGB()))
            .setDefaultMax(1)
            .setDefaultEnableNeededPlayerCount(12)
            .setDefaultEnableChance(1000);

    /**
     * 魔术师角色 - 好人阵营（从模仿者移植）
     * - 好人阵营 (isInnocent = true)，胜利结算按平民阵营
     * - 隐藏身份为杀手团队 (setHiddenTeam(RoleTeam.Team.KILLER))：指挥官频道、葬仪死亡报幕、
     * 杀手透视红框、杀手同伙列表等「阵营判定」全部按杀手团队处理，但真实阵营仍是平民
     * - 能捡枪 (setCanPickUpRevolver(true))
     * - 假心情 (MoodType.FAKE)：理智恒为满，无需恢复理智
     * - 与鬼祟修饰符互斥（见 TraitorAndModifiers#init）
     * - 被动——伪装大师：开局伪装成任意「非多狼位 / 非地图特色职业 / 无绑定生成关系 /
     * 非迷失杀手」的杀手职业，且不与场上已有的杀手重复（见 MagicianDisguiseHelper）。
     * 获得伪装职业的初始物品、初始药水效果（无敌除外）与该职业的商店（价格 +20%），
     * 但不获得该职业的技能（见 MagicianRole / MagicianShop / MagicianShopEntry）
     * - 无法使用除左轮手枪以外的手段击杀玩家（强制死亡除外），可以正常使用道具
     * （见 GameUtilityRoleHooks#magicianKillRestriction）
     * - 如果指挥官在场，加入指挥官频道
     * - 小脑：魔术师<b>可以被小脑</b>（误杀平民时自己会因误杀平民而亡），
     * 但<b>不能小脑别人</b>（好人误杀魔术师时，凶手不会因误杀平民而亡）
     */
    public static SRERole MAGICIAN = TMMRoles.registerRole(new MagicianRole(
            MAGICIAN_ID, // 角色 ID
            new Color(255, 165, 0).getRGB(), // 橙色 - 代表魔术师的魅力
            true, // isInnocent = 好人阵营
            false, // canUseKiller = 无杀手能力
            SRERole.MoodType.FAKE, // 假心情：无需恢复理智
            TMMRoles.CIVILIAN.getMaxSprintTime(), // 标准冲刺时间
            false // 不显示计分板
    )).setCanPickUpRevolver(true).setCanSeeCoin(true)
            // 假心情条用魔术师自己的颜色（参考大妖精 setMoodColor），不沿用假心情默认的红条
            .setMoodColor((role) -> new Color(role.getColor()))
            // 隐藏自己的身份为杀手团队：判定层（频道/报幕/透视/同伙）按杀手处理，胜利结算仍是平民。
            // 不要改用 setNeutralForKiller(true)：那会真的把魔术师归入中立/杀手方，影响小脑等真实阵营判定。
            .setHiddenTeam(RoleTeam.Team.KILLER)
            .setCanSeeTeammateKillerRole(false).setNeutrals(false)
            // 小脑（误杀）：true = 豁免，false = 不豁免（语义见 SRERole#canBeXiaonao / #canXiaonao）。
            // - 不能小脑别人：好人误杀魔术师时凶手不受小脑惩罚（不把别人拖下水）。
            // - 可以被小脑：魔术师误杀平民时同样会因误杀平民而亡。
            .setCanBeXiaonao(true).setCanXiaonao(false)
            .setKillerTeammateScreenVisibility(true, true) // 其它职业的 screen 能看到魔术师的杀手同伙
            .setCanBeRandomedByOtherRoles(false)
            .setDefaultEnableChance(2500)
            .setDefaultEnableNeededPlayerCount(16)
            .setHiddenForRoleRotation(true)
            .setRoleData(MagicianRoleData::new)
            .setCannotAppearInCommandBlockEvent(true);

    /**
     * 钟表匠角色 - 好人阵营
     * - 好人阵营 (isInnocent = true)
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 真实心情系统
     * - 标准冲刺时间
     * - 在计分板上显示
     * - 特殊能力：
     * - 能看到游戏时间
     * - 按下技能键花费125金币，减少游戏时间45秒
     * - 世界时间加快2000tick
     * - 游戏时间最多减少至1分30秒
     */
    public static SRERole CLOCKMAKER = TMMRoles.registerRole(new NormalRole(
            CLOCKMAKER_ID, // 角色 ID
            new Color(218, 165, 32).getRGB(), // 金色 - 代表钟表与时间
            true, // isInnocent = 好人阵营
            false, // canUseKiller = 无杀手能力
            SRERole.MoodType.REAL, // 真实心情
            TMMRoles.CIVILIAN.getMaxSprintTime(), // 标准冲刺时间
            true // 不显示计分板
    )).setRoleData(ClockmakerRoleData::new).setCanSeeTime(true).setCanSeeCoin(true)
            .setDefaultEnableNeededPlayerCount(12);

    /**
     * 神父：平民阵营，由持有神的使命的钟表匠转变而来，随平民获胜。
     * 不参与自然刷新，也不能被其他角色随机到。
     */
    public static SRERole PRIEST = TMMRoles.registerRole(new PriestRole(
            PRIEST_ID,
            new Color(244, 232, 192).getRGB(),
            RoleType.CIVILIAN,
            SRERole.MoodType.REAL,
            Integer.MAX_VALUE,
            true
    )).setRoleData(PriestRoleData::new)
            .setCanSeeTime(true)
            .setCanSeeCoin(true)
            .setCanUseInstinctAndNightVision(true)
            .setDefaultMax(0)
            .setCanBeRandomedByOtherRoles(false)
            .setCanSetSpawnInfoInConfig(false)
            .setHiddenForRoleRotation(true)
            .setAddedVersion("4.4");

    /**
     * 强盗角色 - 杀手阵营
     * - 杀手阵营 (isInnocent = false, canUseKiller = true)
     * - 假心情系统
     * - 无限冲刺时间
     * - 在计分板上隐藏
     * - 杀手直觉：只能透视半径10格内的玩家，透视杀手队友无距离限制
     * - 开局自带一把匪徒手枪，一把撬棍
     * - 被动技能：杀人之后可以盗取被杀者一半的钱，被杀害的玩家会减少一半的钱
     * - 专属商店：
     * - 刀 (200金币)
     * - 匪徒手枪 (175金币)
     * - 手榴弹 (600金币)
     * - 关灯 (150金币)
     * - 无疯狂模式、无开锁器和撬棍
     */
    public static SRERole // 强盗角色 - 杀手阵营
    BANDIT = TMMRoles.registerRole(new NormalRole(
            BANDIT_ID, // 角色 ID
            new Color(139, 69, 19).getRGB(), // 棕色 - 代表强盗的粗糙感
            false, // isInnocent = 非乘客阵营
            true, // canUseKiller = 有杀手能力
            SRERole.MoodType.FAKE, // 假心情
            Integer.MAX_VALUE, // 无限冲刺时间
            true // 隐藏计分板
    )).setRoleData(BanditRoleData::new);

    /**
     * 悍匪角色
     * - 属于杀手阵营 (isInnocent = false)
     * - 可以使用杀手能力 (canUseKiller = true)
     * - 假心情系统
     * - 无限体力 (Integer.MAX_VALUE)
     * - 隐藏计分板
     * - 与钳工绑定生成
     * - 初始物品：1个C4炸药 + 1个C4引爆器
     * - 专属商店：短管霰弹枪(185金币)、C4炸药(300金币)、撬棍(25金币)、开锁器(80金币)、关灯(100金币)
     */
    public static SRERole GANGSTERS = TMMRoles.registerRole(new NormalRole(
            GANGSTERS_ID,
            new Color(60, 60, 60).getRGB(),
            false,
            true,
            SRERole.MoodType.FAKE,
            Integer.MAX_VALUE,
            true)).setCanSeeCoin(true).setDefaultMax(1).setDefaultEnableNeededPlayerCount(12)
            .setDefaultEnableChance(7500);

    /**
     * 钳工角色
     * - 属于平民阵营 (isInnocent = true)
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 真实心情系统
     * - 标准冲刺时间
     * - 在计分板上显示
     * - 初始物品：拆弹钳（无限次使用，拆C4必定成功）
     * - 专属商店：开灯(175金币)、监控恢复(75金币)
     * - 死亡后拆弹钳传递给附近平民
     */
    public static SRERole FITTER = TMMRoles.registerRole(new NormalRole(
            FITTER_ID,
            new Color(70, 130, 180).getRGB(),
            true,
            false,
            SRERole.MoodType.REAL,
            TMMRoles.CIVILIAN.getMaxSprintTime(),
            false)).setCanSeeCoin(true).setDefaultMax(0);

    public static SRERole SCATTERER = TMMRoles.registerRole(
            new org.agmas.noellesroles.game.roles.killer.scatterer.ScattererRole(SCATTERER_ID))
            .setRoleData(ScattererRoleData::new).setCanSeeCoin(true).setDefaultMax(1)
            .setDefaultEnableNeededPlayerCount(18)
            .setDefaultEnableChance(4000);

    public static SRERole NAVIGATOR = TMMRoles.registerRole(
            new org.agmas.noellesroles.game.roles.killer.navigator.NavigatorRole(NAVIGATOR_ID))
            .setCanBeRandomedByOtherRoles(false)
            .setDefaultEnableNeededPlayerCount(18)
            .setDefaultEnableChance(3000)
            .setDefaultMax(1)
            .setAddedVersion("4.5")
            .addFlag("player_voted")
            // 迷航者开局是潜伏的船长，选角界面上一律完全按船长展示（名字/颜色/阵营/简介都与普通船长一致）
            .setDisplayAliasRole(CONDUCTOR)
            // 兜底：万一有界面没走展示替身，也只显示成「随机 / 隐藏职业」，不会泄漏迷航者真名；
            // 职业池、杀手名额、互斥绑定等逻辑仍按迷航者本身（杀手阵营）走。
            .setHiddenForRoleRotation(true);

    public static SRERole BLOOD_FEUDIST = TMMRoles.registerRole(new NormalRole(
            BLOOD_FEUDIST_ID, // 角色 ID
            new Color(178, 34, 34).getRGB(), // 暗红色 - 代表复仇与愤怒
            false, // isInnocent = 非乘客阵营
            true, // canUseKiller = 有杀手能力
            SRERole.MoodType.FAKE, // 假心情
            Integer.MAX_VALUE, // 无限冲刺时间
            true // 隐藏计分板
    )).setRoleData(BloodFeudistRoleData::new).setCanSeeCoin(true)
            .setDefaultEnableNeededPlayerCount(12);
    public static SRERole WATCHER = TMMRoles.registerRole(new WatcherRole(
            WATCHER_ID,
            new Color(52, 73, 94).getRGB(),
            false,
            true,
            SRERole.MoodType.FAKE,
            Integer.MAX_VALUE,
            true), "slay_the_spire").setRoleData(WatcherRoleData::new).setCanSeeCoin(true);

    // 幽露 - 杀手角色：锚点传送（不请自来）/ 穿墙烟雾（遮天闭目）/ 自由摄像机球烟（G键）
    public static SRERole YOULU = TMMRoles.registerRole(new EggRole(
            YOULU_ID,
            new Color(126, 148, 168).getRGB(), // 雾青灰 - 幽幽薄雾
            false, // isInnocent = 非乘客阵营
            true, // canUseKiller = 有杀手能力
            SRERole.MoodType.FAKE, // 假心情
            Integer.MAX_VALUE, // 无限冲刺时间
            true // 隐藏计分板
    )).setRoleData(YouluRoleData::new).setCanSeeCoin(true).setDefaultEnableChance(5000);

    /**
     * 自然精灵：杀手阵营。技能键伪装成脚下方块并对齐格子；商店有竹枪/竹子/范围关灯/开锁器。
     */
    public static SRERole NATURE_SPIRIT = TMMRoles.registerRole(new NatureSpiritRole(
            NATURE_SPIRIT_ID,
            new Color(46, 160, 87).getRGB(),
            false,
            true,
            SRERole.MoodType.FAKE,
            Integer.MAX_VALUE,
            true
    )).setCanSeeCoin(true).setDefaultMax(1).setDefaultEnableChance(5000).setCanBeRandomedByOtherRoles(false);

    // 模仿者 - 杀手角色，右键尸体吃掉获得永久能力
    public static SRERole IMITATOR = TMMRoles.registerRole(new NormalRole(
            IMITATOR_ID,
            new Color(100, 0, 0).getRGB(),
            false,
            true,
            SRERole.MoodType.FAKE,
            Integer.MAX_VALUE,
            true) {
        @Override
        public InteractionResult rightClickEntity(Player player, Entity target) {
            if (!io.wifi.starrailexpress.game.GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(player))
                return InteractionResult.PASS;
            if (!(player instanceof net.minecraft.server.level.ServerPlayer sp))
                return InteractionResult.PASS;
            if (target instanceof io.wifi.starrailexpress.content.entity.PlayerBodyEntity body) {
                var comp = RoleData.getNullable(ImitatorRoleData.class, sp);
                if (comp != null && !comp.isCharging) {
                    comp.startCharging(body.getUUID());
                    return InteractionResult.SUCCESS;
                }
            }
            return InteractionResult.PASS;
        }
    }).setRoleData(ImitatorRoleData::new).setCanSeeCoin(true);

    /**
     * 愚者角色 - 好人阵营
     * - 属于乘客阵营 (isInnocent = true)
     * - 不能使用杀手能力 (canUseKiller = false)
     * - 真实心情系统
     * - 标准冲刺时间
     * - 不隐藏计分板
     * - 核心机制：尊名纸条、塔罗会、处刑者手枪
     * - 商店：尊名纸条(50金币)、灵性斗篷(200金币)
     */
    public static SRERole THE_FOOL = TMMRoles
            .registerRole(new org.agmas.noellesroles.game.roles.innocence.fool.FoolRole(
                    THE_FOOL_ID, // 角色 ID
                    new Color(180, 160, 220).getRGB(), // 淡紫色 - 代表神秘与命运
                    true, // isInnocent = 好人阵营
                    false, // canUseKiller = 无杀手能力
                    SRERole.MoodType.REAL, // 真实心情
                    TMMRoles.CIVILIAN.getMaxSprintTime(), // 标准冲刺时间
                    false // 不隐藏计分板
            ), "lord_of_mysteries")
            .setRoleData(FoolRoleData::new)
            .setCanSeeCoin(true)
            .setCanPickUpRevolver(true)
            .setCanUseSkillWhileSpectator(true)
            .setDefaultMax(1)
            .setCanBeRandomedByOtherRoles(false)
            .setSpecialVigilante(true)
            // 划分到警长阵营（isVigilanteTeam 为权威的警长归属判定）
            .setVigilanteTeam(true)
            // 出现概率下调一半（3000 -> 1500）
            .setDefaultEnableChance(1500).setDefaultEnableNeededPlayerCount(12);

    /**
     * 黑白角色 - 中立阵营（伪装义警）
     * - 中立阵营 (isInnocent = false, canUseKiller = false)
     * - 对外伪装为义警
     * - 假心情系统
     * - 标准冲刺时间
     * - 三阶段机制：伪装义警 → 狂暴前奏 → 黑白熊
     * - 黑白熊形态无敌+光环效果
     * - 获胜条件：游戏结束时6格内最近玩家的阵营
     */
    public static final SRERole MONOKUMA = TMMRoles.registerRole(new MonokumaRole())
            .setNeutralForKiller(false) // 杀手视角为好人
            .setCanSeeTeammateKillerRole(false)
            .setCanPickUpRevolver(false) // 伪装义警可以捡枪
            .setNeutrals(true)
            .setCanSeeCoin(true)
            .setRoleData(MonokumaRoleData::new)
            .setCanUseInstinctAndNightVision(true)
            .setInstinctType(InstinctType.DEFAULT, InstinctType.NONE)
            .setDefaultMax(0)
            .setCanBeRandomedByOtherRoles(false).addBothRelatedModifier(SEModifiers.BLACK_WHITE)
            .setAllBeSeenInstinctType(InstinctType.NONE)
            // 特殊中立
            .setSpecialNeutral(true);

    // ─────────────────────── 信使 Courier ───────────────────────
    public static final ResourceLocation COURIER_ID = Noellesroles.id("courier");
    public static SRERole COURIER = TMMRoles.registerRole(new NormalRole(
            COURIER_ID,
            new Color(210, 180, 140).getRGB(), // 淡棕色 — 信封色
            true, // isInnocent = 平民
            false, // 不能使用杀手能力
            SRERole.MoodType.REAL, // 真实心情
            TMMRoles.CIVILIAN.getMaxSprintTime(), // 冲刺时间
            false // 不能看时间
    )).setDefaultMax(1).setCanSeeCoin(true);
    // 观者投稿：静默猎手
    public static SRERole SILENT_KILLER = TMMRoles.registerRole(new NormalRole(
            id("silent_killer"),
            new Color(206, 206, 175).getRGB(),
            RoleType.KILLER,
            MoodType.FAKE,
            Integer.MAX_VALUE,
            true), "slay_the_spire")
            .setAddedVersion("4.4")
            .setDefaultEnableNeededPlayerCount(18)
            .setDefaultEnableChance(3000);
    // mobai 投稿：达达利亚（原神） tartaglia
    public static SRERole TARTAGLIA = TMMRoles
            .registerRole(new TartagliaRole(
                    id("tartaglia"),
                    new Color(222, 152, 70).getRGB(),
                    RoleType.KILLER,
                    MoodType.FAKE,
                    Integer.MAX_VALUE,
                    true))
            .setAddedVersion("4.4")
            .setDefaultEnableNeededPlayerCount(18)
            .setDefaultEnableChance(3000)
            // 能用弓/弩和箭杀人（含毒箭）：判定入口在 ArrowMixin，死因与冷却走其专属分支
            .setCanKillWithBowAndCrossbow(true)
            .setHiddenForRoleRotation(true);

    // ==================== 其他变量定义 ====================
    public static ArrayList<SRERole> SHOW_MONEY_ROLES = new ArrayList<>();
    public static HashMap<SRERole, RoleAnnouncementTexts.RoleAnnouncementText> roleRoleAnnouncementTextHashMap = new HashMap<>();

    // ==================== 咒术师 ====================
    public static SRERole WARLOCK = TMMRoles.registerRole(new NormalRole(
            WARLOCK_ID, new java.awt.Color(139, 0, 139).getRGB(), false,
            true, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true)
            .setRoleData(WarlockRoleData::new))
            .setCanUseKiller(true).setCanSeeTeammateKillerRole(true).setCanBeRandomedByOtherRoles(false)
            .setDefaultMax(1)
            .setCanUseInstinctAndNightVision(true).setCanSeeCoin(true);

    // ==================== Dream（Dream）====================
    // "噢，皮革噶的，i want to 和你蹦蹦蹦。"
    public static SRERole DREAM = TMMRoles.registerRole(new EggRole(
            DREAM_ID, new Color(0, 168, 107).getRGB(), false,
            true, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true) {
        @Override
        public boolean onPsychoGiveItem(net.minecraft.world.entity.player.Player player,
                io.wifi.starrailexpress.cca.SREPlayerPsychoComponent psychoComponent) {
            // 巨幕面具狂暴走 Psycho 逻辑，但不发球棒/面具到手上
            return true;
        }

        @Override
        public void onDrink(Player player, ItemStack stack) {
            player.addEffect(ModEffects.of(ModEffects.USED_BANED, 10 * 20, 1, false, false, true));
        }

        @Override
        public net.minecraft.world.item.Item getPsychoItem() {
            // 疯魔结束时的清理目标：面具从不入包，等于什么都不清理（避免误清球棒）
            return org.agmas.noellesroles.init.ModItems.DREAM_MASK;
        }
    }).setRoleData(DreamRoleData::new)
            .setCanUseKiller(true)
            .setCanSeeTeammateKillerRole(true)
            .setCanBeRandomedByOtherRoles(false)
            .setDefaultMax(1)
            .setCanUseInstinctAndNightVision(true)
            .setCanSeeCoin(true)
            .addFlag("Command_Role")
            .setCanUseSpVanillaWeapon(true);

    // ==================== 嬉命人（Embalmer）====================
    public static SRERole EMBALMER = TMMRoles.registerRole(new NormalRole(
            EMBALMER_ID, new java.awt.Color(255, 140, 140).getRGB(), false,
            false, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true)
            .setRoleData(EmbalmerRoleData::new))
            .setNeutralForKiller(true).setCanSeeTeammateKillerRole(true)
            .setCanUseInstinctAndNightVision(true).setCanSeeCoin(true).setDefaultEnableChance(4500);

    // ==================== 窃皮者 ====================
    public static SRERole SKINCRAWLER = TMMRoles.registerRole(new NormalRole(
            SKINCRAWLER_ID, new java.awt.Color(204, 68, 68).getRGB(), false,
            true, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true)
            .setRoleData(SkincrawlerRoleData::new))
            .setCanUseKiller(true).setCanSeeTeammateKillerRole(true)
            .setCanUseInstinctAndNightVision(true).setCanSeeCoin(true);

    /**
     * 幻音师角色 (Musician Phantom)
     * - 杀手方中立阵营 (isInnocent = false, canUseKiller = false)
     * - 假心情系统
     * - 无限冲刺时间
     * - 在计分板上隐藏
     *
     * 被动：每30秒获得50金币
     *
     * 商店音效（图标为音符盒，购买时播放音效）：
     * - 出刀的声音 (50金币, 冷却30秒)
     * - 左轮手枪开火的声音 (75金币, 冷却30秒)
     * - 潜行者觉醒的声音 (100金币, 冷却120秒, MASTER类型全场播放)
     * - 疯狂模式的声音 (450金币, 冷却5分钟)
     * - 撬棍撬门的声音 (75金币, 冷却1分钟)
     * - 随机播放音效 (100金币, 冷却40秒, 图标为音乐唱片)
     *
     * 技能：花费100金币传送到30格外随机一人的身边，冷却120秒
     */
    public static SRERole PHANTOM_MUSICIAN = TMMRoles
            .registerRole(new NormalRole(PHANTOM_MUSICIAN_ID, new java.awt.Color(180, 120, 220).getRGB(),
                    false,
                    false, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true)
                    .setRoleData(PhantomMusicianRoleData::new))
            .setNeutralForKiller(true)
            .setNeutrals(true)
            .setCanUseInstinctAndNightVision(true)
            .setCanSeeCoin(true)
            .setDefaultMax(1)
            .setToggledOnInstinctType(InstinctType.OBSERVER_ROLE_COLOR);

    /** 老鹰：仅在带激光轰击装置的地图刷新，85%概率，最多1人，商店100金币出售开锁器，4.5版本新增。 */
    public static final ResourceLocation EAGLE_ID = Noellesroles.id("eagle");
    public static final SRERole EAGLE = TMMRoles.registerRole(
            new org.agmas.noellesroles.game.roles.neutral.eagle.EagleRole(EAGLE_ID))
            .setDefaultEnableChance(8500)
            .setCanBeRandomedByOtherRoles(false)
            .setDefaultMax(1)
            .setSpecialMapRole(MapSpecialFeatures.LASER)
            .setAddedVersion("4.5");

    /** 代号47：独立胜利中立，仅18人及以上对局刷新，4.5版本新增，玩家投票入选职业。 */
    public static final ResourceLocation AGENT47_ID = Noellesroles.id("agent47");
    public static final SRERole AGENT47 = TMMRoles.registerRole(
            new org.agmas.noellesroles.game.roles.neutral.agent47.Agent47Role(AGENT47_ID))
            .setCanBeRandomedByOtherRoles(false)
            .setDefaultEnableNeededPlayerCount(18)
            .setDefaultMax(1)
            .setDefaultEnableChance(3500)
            .setAddedVersion("4.5")
            .addFlag("player_voted");

    /** 投资人：特殊中立，初始300金币，35%概率，最多1人，与放贷人互斥，4.5版本新增。 */
    public static final ResourceLocation INVESTOR_ID = Noellesroles.id("investor");
    public static final SRERole INVESTOR = TMMRoles.registerRole(
            new org.agmas.noellesroles.game.roles.neutral.investor.InvestorRole(
                    INVESTOR_ID, new Color(70, 130, 180).getRGB(), RoleType.NEUTRALS,
                    SRERole.MoodType.FAKE, Integer.MAX_VALUE, true))
            .setCanSeeCoin(true)
            .setCanUseInstinctAndNightVision(false)
            .setInitialCoinCount(300)
            .setDefaultMax(1)
            .setDefaultEnableChance(3500)
            .setSpecialNeutral(true)
            .setAddedVersion("4.5");

    /**
     * 初始化并注册所有角色
     * 在模组初始化时调用
     */
    public static final ResourceLocation ROULETTE_DEVIL_ID = Noellesroles.id("roulette_devil");
    public static final SRERole ROULETTE_DEVIL = TMMRoles.registerRole(
            new org.agmas.noellesroles.game.roles.neutral.roulette_devil.RouletteDevilRole(ROULETTE_DEVIL_ID))
            .setDefaultEnableChance(3000)
            .setAddedVersion("4.5");

    /** 对立双刀：固定成对生成的特殊中立宿敌职业 */
    public static final ResourceLocation RIVAL_BLADES_ID = Noellesroles.id("rival_blades");
    /**
     * 对立双刀：固定成对生成的特殊中立宿敌职业。
     *
     * <p>{@code setMaxSprintTime(Integer.MAX_VALUE)} 即「体力无限」——项目内所有体力判定
     * （体力条上限、滑索消耗、冲刺消耗）都以 {@code role.getMaxSprintTime(player)}
     * 是否等于 {@code Integer.MAX_VALUE} 作为无限标志，因此这里不需要额外拦截消耗逻辑。</p>
     */
    public static final SRERole RIVAL_BLADES = TMMRoles.registerRole(
                    new org.agmas.noellesroles.game.roles.neutral.rival_blades.RivalBladesRole(RIVAL_BLADES_ID))
            .setMaxSprintTime(Integer.MAX_VALUE);

    /** 新宿决战：宿傩与五条悟分别占一个杀手位和警长位；宿傩仅 18 人及以上对局以 20% 概率成对刷新。4.5 版本新增。 */
    public static final ResourceLocation SUKUNA_ID = Noellesroles.id("sukuna");
    public static final ResourceLocation GOJO_ID = Noellesroles.id("gojo");
    public static final SRERole SUKUNA = TMMRoles.registerRole(new SukunaRole(SUKUNA_ID))
            .setDefaultEnableChance(2000) // 刷新概率 20%
            .setAddedVersion("4.5");
    public static final SRERole GOJO = TMMRoles.registerRole(new GojoRole(GOJO_ID))
            .setAddedVersion("4.5");

    /**
     * 导演：独立胜利中立，仅18人及以上对局刷新，最大生成1，4.5版本新增，玩家投票入选职业。
     * - 主题色：青蓝 #2C96AC（与主演同族，稍深一点便于区分）；假心情；体力无限
     * - 三个技能：构想（无敌隐身）、预演（收集胶片入预演名单）、开幕（指定主演并限时演出）
     * - 专属旗帜 mood_director.png，走 setCustomMoodFlag
     */
    public static final ResourceLocation DIRECTOR_ID = Noellesroles.id("director");
    public static final SRERole DIRECTOR = TMMRoles.registerRole(
            new org.agmas.noellesroles.game.roles.neutral.director.DirectorRole(
                    DIRECTOR_ID,
                    // 主题色与主演同族青蓝（主演 #2FA4B8），略深一点以便两者在 HUD 上可区分
                    new Color(44, 150, 172).getRGB(),
                    false,
                    false,
                    SRERole.MoodType.FAKE,
                    Integer.MAX_VALUE,
                    true)
                    .setRoleData(org.agmas.noellesroles.role_data.neutral.DirectorRoleData::new))
            .setNeutrals(true)
            .setCanSeeCoin(true)
            .setCanUseInstinctAndNightVision(true)
            .setCanPickUpRevolver(false)
            .setCanBeRandomedByOtherRoles(false)
            .setDefaultMax(1)
            .setDefaultEnableNeededPlayerCount(18)
            .setDefaultEnableChance(3000)
            .setAddedVersion("4.5")
            .addFlag("player_voted")
            .setCustomMoodFlag("noellesroles:hud/mood_director");

    /** 主演：独立胜利中立，仅由导演指定而来，4.5版本新增。 */
    public static final ResourceLocation LEAD_ACTOR_ID = Noellesroles.id("lead_actor");
    public static final SRERole LEAD_ACTOR = TMMRoles.registerRole(
            new org.agmas.noellesroles.game.roles.neutral.director.LeadActorRole(
                    LEAD_ACTOR_ID,
                    new Color(47, 164, 184).getRGB(),
                    false,
                    false,
                    SRERole.MoodType.FAKE,
                    Integer.MAX_VALUE,
                    true)
                    .setRoleData(org.agmas.noellesroles.role_data.neutral.LeadActorRoleData::new))
            .setNeutrals(true)
            .setCanSeeCoin(true)
            .setCanUseInstinctAndNightVision(true)
            .setCanBeRandomedByOtherRoles(false)
            .setDefaultMax(0)
            .setAddedVersion("4.5")
            .setCustomMoodFlag("noellesroles:hud/mood_lead_actor");

    public static void init() {
        BounsRoles.init();
        org.agmas.noellesroles.game.christmas.role.SantaRole.register();
        org.agmas.noellesroles.game.christmas.role.GoblinRole.register();
        org.agmas.noellesroles.game.christmas.role.ReindeerRole.register();
        org.agmas.noellesroles.game.roles.neutral.eagle.EagleRole.register();
        org.agmas.noellesroles.game.roles.neutral.agent47.Agent47Role.register();
        org.agmas.noellesroles.game.roles.neutral.investor.InvestorRole.register();
        INVESTOR.addTwoWayOpposingRole(LENDER);
        org.agmas.noellesroles.game.roles.neutral.roulette_devil.RouletteDevilRole.register();
        org.agmas.noellesroles.game.roles.vigilante.returnvigilante.ReturnVigilanteRole.register();
        io.wifi.starrailexpress.api.ExtendedPlayerSight.register(SWAST_ID);
        StrikerRole.register();
        org.agmas.noellesroles.game.roles.neutral.rival_blades.RivalBladesRole.register();
        // 「对立双刃锦标赛」模式注册（SREGameModes 自身标注禁止修改，故在此处登记）
        io.wifi.starrailexpress.api.SREGameModes.registerGameMode(
                new org.agmas.noellesroles.game.modes.rival_blades_tournament.RivalBladesTournamentGameMode());
        ModRoles.RIVAL_BLADES.addOccupationRole(ModRoles.RIVAL_BLADES);
        SUKUNA.addOccupationRoleOnce(GOJO);
        GOJO.addOccupationRoleOnce(SUKUNA);
        SUKUNA.addTwoWayOpposingRole(RIVAL_BLADES);
        GOJO.addTwoWayOpposingRole(RIVAL_BLADES);
        org.agmas.harpymodloader.modded_murder.ShinjukuPair.register();
        ShinjukuWeapons.register();
        ShinjukuDuel.register();
        SREPlayerPoisonComponent.canSyncedRolePaths.add(ModRoles.POISONER_ID.getPath());
        SREPlayerPoisonComponent.canSyncedRolePaths.add(ModRoles.BARTENDER_ID.getPath());
        // 酒保透视护盾：不区分阵营，是否可见由护盾层自身的「可被酒保透视」标记决定
        SREArmorPlayerComponent.canSynced.add((entry) -> RoleUtils.compareRole(entry.getKey(), ModRoles.BARTENDER));
        // 弱效护盾没有「可被酒保透视」标记，沿用原有规则：只透视好人阵营的弱效护盾
        SREWeakArmorPlayerComponent.canSynced.add((entry) -> {
            if (RoleUtils.compareRole(entry.getKey(), ModRoles.BARTENDER)) {
                return SREGameWorldComponent.isInnocentRoleStatic(entry.getValue());
            }
            return false;
        });
        SREPlayerMoodComponent.canSyncedRolePaths.add(ModRoles.MA_CHEN_XU_ID.getPath());
        SREPlayerMoodComponent.canSyncedRolePaths.add(ModRoles.WRAITH_ASSASSIN_ID.getPath());
        SREPlayerPoisonComponent.canSyncedRolePaths.add(ModRoles.INFECTED_ID.getPath());

        // 设置疫使与毒师互斥
        ModRoles.INFECTED.addTwoWayOpposingRole(ModRoles.POISONER);

        // 设置迷失杀手与魔术师互斥
        ModRoles.LOST_KILLER.addTwoWayOpposingRole(ModRoles.MAGICIAN);

        // 设置皮猪与阴谋家互斥生成
        ModRoles.LEATHER_PIG.addTwoWayOpposingRole(ModRoles.CONSPIRATOR);
        // 设置幻灵与阴谋家互斥生成
        ModRoles.PHANTOM_SPIRIT.addTwoWayOpposingRole(ModRoles.CONSPIRATOR);

        // 设置爱慕者与秃鹫互斥生成
        ModRoles.ADMIRER.addTwoWayOpposingRole(ModRoles.VULTURE);

        // 设置鹈鹕与纵火犯互斥
        ModRoles.PELICAN.addTwoWayOpposingRole(SERoles.ARSONIST);
        // 纵火犯与消防员绑定生成（消防员最大生成数量为 0，只能靠这条绑定出现）
        SERoles.ARSONIST.addOccupationRole(ModRoles.FIREFIGHTER);
        // 设置鹈鹕与秉烛人互斥
        ModRoles.PELICAN.addTwoWayOpposingRole(ModRoles.CANDLE_BEARER);
        ModRoles.PELICAN.addTwoWayOpposingRole(SERoles.INITIATE);

        // 设置教父与初学者互斥
        ModRoles.GODFATHER.addTwoWayOpposingRole(SERoles.INITIATE);
        // 设置鹈鹕与教父互斥
        ModRoles.PELICAN.addTwoWayOpposingRole(ModRoles.GODFATHER);
        // 设置鹈鹕与傀儡师互斥
        ModRoles.PELICAN.addTwoWayOpposingRole(ModRoles.PUPPETEER);
        // 设置鹈鹕与渡鸦互斥
        ModRoles.PELICAN.addTwoWayOpposingRole(ModRoles.RAVEN);

        // 设置林家子弟与小偷互斥
        ModRoles.LIN_FAMILY.addTwoWayOpposingRole(ModRoles.THIEF);
        ModRoles.LIN_FAMILY.addTwoWayOpposingRole(ModRoles.GODFATHER);

        // 无我与无妄绑定生成（无我场上必定有无妄）
        ModRoles.ANATMAN.addOccupationRole(ModRoles.ASATYA);
        // 无我与年兽互斥生成
        ModRoles.ANATMAN.addTwoWayOpposingRole(ModRoles.NIAN_SHOU);

        // 祈月者与摘星者绑定生成（摘星者最大生成数量为 0，只能靠这条绑定出现）
        ModRoles.POOLER.addOccupationRole(ModRoles.STAR_GATHERER);
        // 祈月者与水鬼、愚者互斥生成
        ModRoles.POOLER.addTwoWayOpposingRole(ModRoles.WATER_GHOST);
        ModRoles.POOLER.addTwoWayOpposingRole(ModRoles.THE_FOOL);

        // 对立双刃与阴谋家、独裁者、鹈鹕、教父、阿蒙互斥生成
        ModRoles.RIVAL_BLADES.addTwoWayOpposingRole(ModRoles.CONSPIRATOR);
        ModRoles.RIVAL_BLADES.addTwoWayOpposingRole(ModRoles.DICTATOR);
        ModRoles.RIVAL_BLADES.addTwoWayOpposingRole(ModRoles.PELICAN);
        ModRoles.RIVAL_BLADES.addTwoWayOpposingRole(ModRoles.GODFATHER);
        ModRoles.RIVAL_BLADES.addTwoWayOpposingRole(ModRoles.AMON);

        // 迷航者与船长单向互斥（移除自然生成的船长）且绑定生成一个船长
        ModRoles.NAVIGATOR.addOpposingRole(ModRoles.CONDUCTOR);
        ModRoles.NAVIGATOR.addOccupationRole(ModRoles.CONDUCTOR);
        // 迪奥与逐日者互斥生成
        ModRoles.DIO.addTwoWayOpposingRole(ModRoles.DAYWALKER);

        // 粉笔大师不与其他职业互斥生成：可以与画家、记者、作家、厨师等同时出现在一局。

        RoleSkill.register(ModRoles.THE_FOOL, FoolRoleData::useSkill);

        // 初始化叛徒职业和新修饰符
        TraitorAndModifiers.init();
        ModifierEffects.init();
    }

    public static ArrayList<SRERole> getAllMafiaRoles() {
        return TMMRoles.CACHE.MAFIA_ROLES;
    }

    static {
        PILOT.setAddedVersion("4.2");
        SHADOW_FALCON.setAddedVersion("4.2");
        MEATBALL.setAddedVersion("4.2");
        STRIKER.setAddedVersion("4.5");
        MORTICIAN.setAddedVersion("4.2");
        GREAT_DETECTIVE.setAddedVersion("4.3");
        MEDIUM.setAddedVersion("4.4");
        BUILDER.setAddedVersion("4.2");
        JADE_GENERAL.setAddedVersion("4.3");
        WIZARD.setAddedVersion("4.3");
        MAGIC_APPRENTICE.setAddedVersion("4.4");
        UNDEAD_LORD.setAddedVersion("4.3");
        GUEST_GHOST.setAddedVersion("4.0");
        MA_CHEN_XU.setAddedVersion("4.0");
        DIO.setAddedVersion("3.3");
        JOJO.setAddedVersion("3.3");
        EXAMPLER.setAddedVersion("3.3");
        LOCKSMITH.setAddedVersion("3.4");
        OLDMAN.setAddedVersion("3.2");
        FORTUNETELLER.setAddedVersion("3.2");
        DIVINER.setAddedVersion("4.3");
        SALTED_FISH.setAddedVersion("4.3");
        RETURN_TRAVELER.setAddedVersion("4.4");
        RIFT_WALKER.setAddedVersion("4.4");
        DISABLED_PATIENT.setAddedVersion("4.4");
        LEATHER_PIG.setAddedVersion("4.3");
        BARBARIAN.setAddedVersion("4.4");
        NIAOSHOU_SHOU.setAddedVersion("4.4");
        NINJA.setAddedVersion("4.1");
        NOSTALGIST.setAddedVersion("4.3");
        WRAITH_ASSASSIN.setAddedVersion("4.3");
        DELAYER.setAddedVersion("4.2");
        ELF.setAddedVersion("3.1");
        GUARD.setAddedVersion("4.2");
        SHERIFF.setAddedVersion("4.1");
        GHOST_EYE.setAddedVersion("4.3");
        WIND_YAOSE.setAddedVersion("3.2");
        CHEF.setAddedVersion("3.2");
        WAITER.setAddedVersion("4.4");
        MUSHROOM_SCHOLAR.setAddedVersion("4.4");
        CAKE_MAKER.setAddedVersion("4.3");
        ADVENTURER.setAddedVersion("4.3");
        WAYFARER.setAddedVersion("3.2");
        CUCKOO.setAddedVersion("4.2");
        JESTER.setAddedVersion("2.x");
        CONDUCTOR.setAddedVersion("2.x");
        BARTENDER.setAddedVersion("2.x");
        NOISEMAKER.setAddedVersion("2.x");
        AWESOME_BINGLUS.setAddedVersion("2.x");
        VOODOO.setAddedVersion("2.x");
        RECALLER.setAddedVersion("2.x");
        BETTER_VIGILANTE.setAddedVersion("2.x");
        BROADCASTER.setAddedVersion("2.x");
        GHOST.setAddedVersion("2.x");
        DOCTOR.setAddedVersion("2.x");
        ATTENDANT.setAddedVersion("2.x");
        PATROLLER.setAddedVersion("3.1");
        LEON.setAddedVersion("4.3");
        RESCUER.setAddedVersion("3.3");
        FIREFIGHTER.setAddedVersion("3.3");
        ACCOUNTANT.setAddedVersion("3.3");
        TOMATO_HEAD.setAddedVersion("4.4");
        ZHANG_ANGEL.setAddedVersion("4.4");
        NET_COP.setAddedVersion("4.4");
        LENDER.setAddedVersion("4.4");
        INSURANCE.setAddedVersion("4.4");
        ECHO_LISTENER.setAddedVersion("4.4");
        ALCHEMIST.setAddedVersion("3.3");
        DIVER.setAddedVersion("4.0");
        SWAST.setAddedVersion("3.3");
        MARTIAL_ARTS_INSTRUCTOR.setAddedVersion("3.3");
        SEA_KING.setAddedVersion("4.0");
        WATER_GHOST.setAddedVersion("4.0");
        CLEANER.setAddedVersion("3.2");
        MORPHLING.setAddedVersion("2.x");
        SILENCER.setAddedVersion("4.2");
        PARTY_KILLER.setAddedVersion("4.1");
        MANIPULATOR.setAddedVersion("2.x");
        PHANTOM.setAddedVersion("2.x");
        SWAPPER.setAddedVersion("2.x");
        EXECUTIONER.setAddedVersion("2.x");
        GAMBLER.setAddedVersion("2.x");
        LEADER.setAddedVersion("4.4");
        TAMER.setAddedVersion("4.3");
        HUNTER.setAddedVersion("4.3");
        POISONER.setAddedVersion("2.x");
        INFECTED.setAddedVersion("4.2");
        MORTICIAN_BODYMAKER.setAddedVersion("4.2");
        CUPID.setAddedVersion("4.3");
        SPELLBREAKER.setAddedVersion("4.2");
        INSANE_KILLER.setAddedVersion("2.x");
        COMMANDER.setAddedVersion("3.2");
        VULTURE.setAddedVersion("2.x");
        PELICAN.setAddedVersion("4.3");
        GODFATHER.setAddedVersion("4.3");
        MAFIOSO.setAddedVersion("4.3");
        JANITOR.setAddedVersion("4.3");
        NUTRITIONIST.setAddedVersion("4.3");
        PARASOL.setAddedVersion("4.3");
        CORONER.setAddedVersion("2.x");
        AVENGER.setAddedVersion("2.x");
        PRANKSTER.setAddedVersion("2.x");
        ENGINEER.setAddedVersion("2.x");
        FIGHTER.setAddedVersion("2.x");
        AGENT.setAddedVersion("2.x");
        ATHLETE.setAddedVersion("2.x");
        SUPERSTAR.setAddedVersion("2.x");
        VETERAN.setAddedVersion("2.x");
        SINGER.setAddedVersion("2.x");
        PSYCHOLOGIST.setAddedVersion("2.x");
        PHOTOGRAPHER.setAddedVersion("3.1");
        PAINTER.setAddedVersion("4.2");
        CONSPIRATOR.setAddedVersion("2.x");
        TRAPPER.setAddedVersion("2.x");
        BOMBER.setAddedVersion("3.1");
        LOST_KILLER.setAddedVersion("4.2");
        STALKER.setAddedVersion("2.x");
        ADMIRER.setAddedVersion("2.x");
        PUPPETEER.setAddedVersion("2.x");
        MONITOR.setAddedVersion("3.1");
        RECORDER.setAddedVersion("3.0");
        GLITCH_ROBOT.setAddedVersion("3.1");
        NIAN_SHOU.setAddedVersion("3.0");
        THIEF.setAddedVersion("3.2");
        MERCENARY.setAddedVersion("4.1");
        CANDLE_BEARER.setAddedVersion("4.0");
        DAYWALKER.setAddedVersion("4.5");
        RAVEN.setAddedVersion("4.3");
        NATURE_SPIRIT.setAddedVersion("4.4");
        REASONER.setAddedVersion("4.3");
        VOICE_CHANGER.setAddedVersion("4.4");
        AMON.setAddedVersion("4.3");
        DOOMED_SINNER.setAddedVersion("4.3");
        LIN_FAMILY.setAddedVersion("4.4");
        MAGICIAN.setAddedVersion("3.2");
        CLOCKMAKER.setAddedVersion("3.2");
        BANDIT.setAddedVersion("3.2");
        GANGSTERS.setAddedVersion("4.3");
        FITTER.setAddedVersion("4.3");
        BLOOD_FEUDIST.setAddedVersion("3.2");
        WATCHER.setAddedVersion("4.0");
        YOULU.setAddedVersion("4.4");
        IMITATOR.setAddedVersion("4.1");
        THE_FOOL.setAddedVersion("4.1");
        MONOKUMA.setAddedVersion("4.1");
        COURIER.setAddedVersion("2.x");
        WARLOCK.setAddedVersion("4.3");
        DREAM.setAddedVersion("4.3");
        EMBALMER.setAddedVersion("4.3");
        SKINCRAWLER.setAddedVersion("4.3");
        SCATTERER.setAddedVersion("4.5");
        PHANTOM_MUSICIAN.setAddedVersion("4.3");
        CHALK_MASTER.setAddedVersion("4.5");
    }
}
