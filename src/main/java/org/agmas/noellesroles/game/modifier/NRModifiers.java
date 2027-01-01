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

package org.agmas.noellesroles.game.modifier;

import io.wifi.starrailexpress.api.RoleTeam;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.harpymodloader.events.ModifierAssigned;
import org.agmas.harpymodloader.events.ModifierRemoved;
import org.agmas.harpymodloader.events.ResetPlayerEvent;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.harpymodloader.modifiers.HMLModifiers;
import org.agmas.harpymodloader.modifiers.ModifierType;
import org.agmas.harpymodloader.modifiers.SREModifier;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.content.effects.TrueDreamPolicy;
import org.agmas.noellesroles.game.modifier.expedition.ExpeditionComponent;
import org.agmas.noellesroles.game.modifier.fatskinny.FatSkinnyModifier;
import org.agmas.noellesroles.game.modifier.coward.CowardModifier;
import org.agmas.noellesroles.game.modifier.cowardice.CowardiceModifier;
import org.agmas.noellesroles.game.modifier.hoarse.HoarseModifier;
import org.agmas.noellesroles.game.modifier.rage.RageModifier;
import org.agmas.noellesroles.game.modifier.introverted.IntrovertedModifier;
import org.agmas.noellesroles.game.modifier.taxed.TaxedModifier;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role.touhou.THLostForestRoles;
import org.agmas.noellesroles.role.touhou.THMiscRoles;
import pro.fazeclan.river.stupid_express.constants.SEModifiers;

import java.awt.*;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * NoellesRoles 修饰符注册类
 */
public class NRModifiers {
    /** 克隆博士的固有身份，禁止进入任何随机修饰符池。 */
    public static final SREModifier CLONED_PERSON = HMLModifiers.registerModifier(new SREModifier(
            Noellesroles.id("cloned_person"), 0x69C6A1, null, null, false, false) {
        @Override
        public int getRoundMaxCount(net.minecraft.server.level.ServerLevel level,
                SREGameWorldComponent game, List<ServerPlayer> players, String mapName) {
            return 0;
        }
    }).setModifierType(ModifierType.MARKER).setCanSetSpawnInfoInConfig(false).setDefaultEnableChance(0).setDefaultMax(0)
            .setAddedVersion("4.5");

    /** 体弱修饰符。拥有此修饰符的无需完成跑步任务：它会自动完成。 */
    public static final SREModifier FRAIL = HMLModifiers.registerModifier(new SREModifier(
            Noellesroles.id("frail"),
            0x303030,
            null,
            null,
            false,
            false).setModifierType(ModifierType.NEGATIVE))
            .setCanSetSpawnInfoInConfig(true)
            .setDefaultEnableChance(1000)
            .setDefaultMax(1)
            .setAddedVersion("4.4");
    /** Runtime-only marker for a player cosplayed as a Rabbit. */
    public static final SREModifier RABBIT_SHAPE = HMLModifiers.registerModifier(new SREModifier(
            Noellesroles.id("rabbit_shape"),
            0x303030,
            null,
            null,
            false,
            false).setModifierType(ModifierType.MARKER))
            .setCanSetSpawnInfoInConfig(false)
            .setDefaultEnableChance(0)
            .setDefaultMax(0)
            .setAddedVersion("4.4");
    /** Runtime-only marker for a player body controlled by Fake Steve. */
    public static final SREModifier FAKE_STEVE_REPLACED = HMLModifiers.registerModifier(new SREModifier(
            Noellesroles.id("fake_steve_replaced"),
            0x303030,
            null,
            null,
            false,
            false).setModifierType(ModifierType.MARKER))
            .setCanSetSpawnInfoInConfig(false)
            .setDefaultEnableChance(0)
            .setDefaultMax(0)
            .setAddedVersion("4.4");

    /**
     * 迷途修饰符：仅分配给船长（隐藏修饰符），标记其属于杀手阵营。
     *
     * <p>
     * 阵营归属由修饰符自带的「阵营修饰符标记」声明（{@link SREModifier#setCampMark(RoleTeam)}）：
     * 拥有本修饰符的玩家在所有权威阵营判定里都会被纳入杀手阵营，能力职业仍是船长。
     */
    public static final SREModifier LOST_WAY = HMLModifiers.registerModifier(new SREModifier(
            Noellesroles.id("lost_way"),
            0x4A6FA5,
            null,
            null,
            false,
            false) {
        @Override
        public int getRoundMaxCount(net.minecraft.server.level.ServerLevel level,
                SREGameWorldComponent game, List<ServerPlayer> players, String mapName) {
            return 0;
        }
    }).setModifierType(ModifierType.MARKER).setHidden(true)
            // 阵营修饰符标记：拥有「迷途」的玩家被纳入杀手阵营（能力职业仍是船长）
            .setCampMark(RoleTeam.KILLER)
            .setCanSetSpawnInfoInConfig(false)
            .setDefaultEnableChance(0)
            .setDefaultMax(0)
            .setAddedVersion("4.5");

    /** 远征队修饰符 */
    public static SREModifier EXPEDITION = HMLModifiers.registerModifier(new SREModifier(
            Noellesroles.id("expedition"),
            new Color(210, 180, 140).getRGB(), // 棕色 - 代表远征
            null,
            null,
            false,
            false).setModifierType(ModifierType.ROLE_CHANGE))
            .setAddedVersion("3.2")
            .setDefaultEnableChance(5000);

    /** 内向修饰符 */
    public static SREModifier INTROVERTED = HMLModifiers.registerModifier(new SREModifier(
            Noellesroles.id("introverted"),
            0x9B7FD4, // 紫色
            null,
            null,
            false,
            false).setModifierType(ModifierType.POSITIVE))
            .setServerGameTickEvent((p) -> IntrovertedModifier.serverTick(p))
            .setDefaultMax(2)
            .setDefaultEnableChance(5000);

    /** 纳税修饰符 */
    public static SREModifier TAXED = HMLModifiers.registerModifier(new SREModifier(
            Noellesroles.id("taxed"),
            0xFC8E26, // 橙色
            null,
            null,
            false,
            false).setModifierType(ModifierType.NEGATIVE))
            .setDefaultMax(1)
            .setDefaultEnableChance(2000);

    /** 饥渴修饰符：可从食物盘和饮料盘各拿取至多2份食物和2份饮料 */
    public static SREModifier HUNGRY = HMLModifiers.registerModifier(new SREModifier(
            Noellesroles.id("hungry"),
            0xE05A47, // 红橙色 - 代表食欲
            null,
            null,
            false,
            false).setModifierType(ModifierType.POSITIVE))
            .setDefaultMax(2)
            .setDefaultEnableChance(5000);

    /** 封印遗物：开局获得一件封印物 */
    public static SREModifier SEALED_RELICS = HMLModifiers.registerModifier(new SREModifier(
            Noellesroles.id("sealed_relics"),
            0x6B3FA0,
            null,
            null,
            false,
            false).setModifierType(ModifierType.NEUTRAL))
            .setDefaultMax(2)
            .setDefaultEnableChance(1500)
            .setAddedVersion("4.4"); // versiontag 4.4

    /** 沙哑修饰符：嗓音十分低沉 */
    public static SREModifier HOARSE = HMLModifiers.registerModifier(new SREModifier(
            Noellesroles.id("hoarse"),
            0x8B7355, // 棕灰色 - 代表沙哑
            null,
            null,
            false,
            false).setModifierType(ModifierType.NEGATIVE))
            .setServerGameTickEvent((p) -> HoarseModifier.serverTick(p))
            .setDefaultMax(2)
            .setDefaultEnableChance(5000);

    /** 胆小鬼修饰符：仅平民可获得；持续获得胆小鬼药水，面前有人死亡时坐下并发抖（触发后有 120 秒冷却） */
    public static SREModifier COWARD = HMLModifiers.registerModifier(new SREModifier(
            Noellesroles.id("coward"),
            0x6B8E6B,
            null,
            null,
            false,
            false).setModifierType(ModifierType.NEGATIVE))
            .setServerGameTickEvent(CowardModifier::serverTick)
            .setDefaultMax(2)
            .setDefaultEnableChance(4000)
            .setAddedVersion("4.4");

    /** 暴怒修饰符：持续获得暴怒药水，附近有人死亡时红屏加速并锁定最近玩家 */
    public static SREModifier RAGE = HMLModifiers.registerModifier(new SREModifier(
            Noellesroles.id("rage"),
            0xC41E1E,
            null,
            null,
            false,
            false).setModifierType(ModifierType.NEGATIVE))
            .setServerGameTickEvent(RageModifier::serverTick)
            .setDefaultMax(2)
            .setDefaultEnableChance(2200)
            .setAddedVersion("4.4");

    /** 怯懦修饰符：持续获得怯懦药水，附近有人死亡后一次性失控跑走 */
    public static SREModifier COWARDICE = HMLModifiers.registerModifier(new SREModifier(
            Noellesroles.id("cowardice"),
            0x8A7A4A,
            null,
            null,
            false,
            false).setModifierType(ModifierType.NEGATIVE))
            .setServerGameTickEvent(CowardiceModifier::serverTick)
            .setDefaultMax(2)
            .setDefaultEnableChance(4000)
            .setAddedVersion("4.4");

    /** 胖子修饰符：模型左右拉伸变胖，并推动周围玩家 */
    public static SREModifier FAT = HMLModifiers.registerModifier(new SREModifier(
            Noellesroles.id("fat"),
            0xE09A5A,
            Set.of(THMiscRoles.IBUKI_SUIKA),
            null,
            false,
            false).setModifierType(ModifierType.NEGATIVE))
            .setServerGameTickEvent(FatSkinnyModifier::serverTickFat)
            .setDefaultMax(2)
            .setDefaultEnableChance(1000)
            .setAddedVersion("4.4");

    /** 神的使命：仅钟表匠，30% 刷新；场上只剩一名平民时钟表匠转变为神父（神父不自然刷新） */
    public static SREModifier GODS_MISSION = HMLModifiers.registerModifier(new SREModifier(
            Noellesroles.id("gods_mission"),
            0xF4E4A6,
            null,
            null,
            false,
            false).setModifierType(ModifierType.ROLE_CHANGE))
            .setHidden(true)
            .setDefaultMax(1)
            .setDefaultEnableChance(3000)
            .setDefaultEnableNeededPlayerCount(12)
            .setAddedVersion("4.4");

    /** 命令方块标记的异常。开局可见，不参与自然刷新。 */
    public static SREModifier ABNORMAL = HMLModifiers.registerModifier(new SREModifier(
            Noellesroles.id("abnormal"),
            0xB45ADC,
            null,
            null,
            false,
            false).setModifierType(ModifierType.MARKER))
            .setDefaultMax(0)
            .setDefaultEnableChance(0)
            .setAddedVersion("4.5");

    /** 瘦子修饰符：模型左右压扁变瘦，并被周围玩家挤压移动 */
    public static SREModifier SKINNY = HMLModifiers.registerModifier(new SREModifier(
            Noellesroles.id("skinny"),
            0x8EB4D4,
            Set.of(THMiscRoles.IBUKI_SUIKA),
            null,
            false,
            false).setModifierType(ModifierType.POSITIVE))
            .setServerGameTickEvent(FatSkinnyModifier::serverTickSkinny)
            .setDefaultMax(2)
            .setDefaultEnableChance(1000)
            .setAddedVersion("4.4");

    /** 梦者修饰符：仅平民 5% 概率获得，睡觉任务权重提升 75%，睡觉有概率进入梦乡，醒来瞬间有概率坠入真实梦境 */
    public static final SREModifier DREAMER = HMLModifiers.registerModifier(new SREModifier(
            Noellesroles.id("dreamer"),
            0x9E86FF,
            null,
            null,
            false,
            false).setModifierType(ModifierType.NEUTRAL))
            .setDefaultMax(1)
            .setDefaultEnableChance(TrueDreamPolicy.DREAMER_MODIFIER_CHANCE)
            .setAddedVersion("4.5");

    /**
     * 初始化修饰符系统
     */
    public static void init() {
        FAKE_STEVE_REPLACED.addBothRelatedRole(ModRoles.FAKE_STEVE);
        EXPEDITION.civilianOnly = true;
        // 藤原妹红与远征队互斥（职业互斥 = 这个修饰符不会分配给她，与恋人等其它修饰符无关）。
        // 职业互斥在 SREModifier#isApplicableTo 里先于 civilianOnly 判定；
        // 另外妹红 isNeutrals = true（结算中立），通用的「仅限平民阵营」判定
        // RoleTeam#isCivilianOnlyEligible 也已把她排除，这里只是把互斥关系显式写出来。
        EXPEDITION.cannotBeAppliedTo = new HashSet<>(
                List.of(ModRoles.GHOST, ModRoles.RETURN_VIGILANTE, THLostForestRoles.MOKOU));
        INTROVERTED.civilianOnly = true;
        // 胆小鬼只出现在平民身上（平民：好人阵营且不属于警长阵营，见 RoleTeam.CIVILIAN）
        COWARD.setCanOnlyBeAppliedToTeam(RoleTeam.CIVILIAN);
        DREAMER.setCanOnlyBeAppliedToTeam(RoleTeam.CIVILIAN);
        // 胖子与瘦子互斥：同一名玩家身上不会共存（生成时排除 + 运行时兜底），
        // 介绍页也会显示在「互斥修饰符」分组（原 addBothRelatedModifier 的关联展示已被其取代）
        FAT.addTwoWayOpposingModifier(SKINNY);
        // 远征队与神的使命互斥：两者都是好人方的任务型修饰符（远征队做好人任务，神的使命让时钟表匠转神父），
        // 同一名玩家身上同时挂两套任务逻辑会互相干扰，故声明为双向互斥（生成时排除 + 运行时兜底）。
        EXPEDITION.addTwoWayOpposingModifier(GODS_MISSION);
        GODS_MISSION.canOnlyBeAppliedTo = new HashSet<>(List.of(ModRoles.CLOCKMAKER));
        // 只关联钟表匠：神父由转职产生，不能进关联扩展/名单刷新
        GODS_MISSION.addBothRelatedRole(ModRoles.CLOCKMAKER);
        ModRoles.PRIEST.addRelatedModifier(GODS_MISSION);
        LOST_WAY.canOnlyBeAppliedTo = new HashSet<>(List.of(ModRoles.CONDUCTOR));
        LOST_WAY.addBothRelatedRole(ModRoles.CONDUCTOR);
        LOST_WAY.addBothRelatedRole(ModRoles.NAVIGATOR);
        // 迷途与双生之子 / 双重人格互斥：迷途是强制修饰符，统一应用阶段排在最后（applyPriority = 3），
        // 冲突时被顶掉的一定是双生之子 / 双重人格，不会是迷途本身；生成阶段也由强制分支先把它们剔除。
        LOST_WAY.addTwoWayOpposingModifier(SEModifiers.TWIN_CHILDREN, SEModifiers.SPLIT_PERSONALITY);
        excludeLeonFromAllModifiers();
        assignModifierComponents();
        TaxedModifier.init();
    }

    /**
     * 里昂不与远征队等任何修饰符共存于一人身上。
     *
     * <p>
     * 由于本模组（Noellesroles）入口先于其它模组（如 stupid_express）的修饰符注册执行，
     * 此处在服务器启动时（所有模组修饰符均已注册到 {@link HMLModifiers#MODIFIERS}）统一把里昂
     * 加入每个修饰符的 {@code cannotBeAppliedTo} 排除名单。
     */
    private static void excludeLeonFromAllModifiers() {
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SERVER_STARTING.register(server -> {
            for (SREModifier modifier : HMLModifiers.MODIFIERS) {
                if (modifier.cannotBeAppliedTo == null) {
                    modifier.cannotBeAppliedTo = new HashSet<>();
                }
                modifier.cannotBeAppliedTo.add(ModRoles.LEON);
            }
        });
    }

    /**
     * 分配修饰符组件
     */
    public static void assignModifierComponents() {
        ModifierAssigned.EVENT.register((player, modifier) -> {
            if (!modifier.equals(RABBIT_SHAPE)) {
                return;
            }
            if (player instanceof ServerPlayer sp)
                GameUtils.refreshPlayerDimension(sp);
        });
        ModifierRemoved.EVENT.register((player, modifier) -> {
            if (!modifier.equals(RABBIT_SHAPE)) {
                return;
            }
            if (player instanceof ServerPlayer sp)
                GameUtils.refreshPlayerDimension(sp);
        });
        // 远征队修饰符分配事件
        ModifierAssigned.EVENT.register((player, modifier) -> {
            if (!modifier.equals(EXPEDITION)) {
                return;
            }
            if (!(player instanceof ServerPlayer serverPlayer)) {
                return;
            }

            var level = serverPlayer.serverLevel();
            var gameWorld = SREGameWorldComponent.KEY.get(level);

            // 只有平民阵营才生效：判定统一走 EXPEDITION.isApplicableTo ——
            // 职业互斥（cannotBeAppliedTo：小透明、返魂义警、藤原妹红）优先于平民专属筛选，
            // 互斥职业一律不发，平民专属则挡住杀手与中立阵营。
            SRERole role = gameWorld.getRole(player);
            boolean eligible = role != null && EXPEDITION.isApplicableTo(role)
                    && role.isInnocent() && !role.canUseKiller() && !role.isNeutrals();
            var expeditionComponent = ExpeditionComponent.KEY.get(player);
            if (eligible) {
                // 给玩家分配远征队组件
                if (expeditionComponent != null) {
                    expeditionComponent.sync();
                }

                Noellesroles.LOGGER.info("Expedition modifier assigned to player: " + player.getName().getString());
            } else {
                // 互斥职业（如藤原妹红）被强行授符（指令方块 / 强制修饰符）时立刻剥掉，
                // 否则远征队会挂在职业面板上，看起来像「互斥失效」。
                if (expeditionComponent != null) {
                    expeditionComponent.clear();
                    expeditionComponent.sync();
                }
                WorldModifierComponent.KEY.get(level).removeModifier(player.getUUID(), EXPEDITION);
                Noellesroles.LOGGER
                        .info("Expedition modifier removed from ineligible player: " + player.getName().getString());
            }
        });

        // 远征队修饰符移除事件
        ModifierRemoved.EVENT.register((player, modifier) -> {
            if (modifier.equals(EXPEDITION)) {
                var expeditionComponent = ExpeditionComponent.KEY.get(player);
                if (expeditionComponent != null) {
                    expeditionComponent.clear();
                    expeditionComponent.sync();
                }
            }
        });

        // 玩家重置事件 - 清理远征队修饰符组件
        ResetPlayerEvent.EVENT.register(player -> {
            try {
                var expeditionComponent = ExpeditionComponent.KEY.get(player);
                if (expeditionComponent != null) {
                    expeditionComponent.clear();
                    expeditionComponent.sync();
                }
            } catch (Exception e) {
                // 玩家可能没有 expedition 组件，忽略错误
            }
        });
    }

    static {
        INTROVERTED.setAddedVersion("4.0");
        TAXED.setAddedVersion("4.0");
        HUNGRY.setAddedVersion("4.3");
        HOARSE.setAddedVersion("4.3");
    }
}
