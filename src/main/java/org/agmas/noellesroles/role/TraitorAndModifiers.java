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

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.RoleTeam;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.api.replay.GameReplayUtils;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.compat.TrainVoicePlugin;
import io.wifi.starrailexpress.event.*;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.game.modifier.vengeful_spirit.VengefulSpiritManager;
import org.agmas.noellesroles.utils.ReplayEventLog;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.harpymodloader.events.GameInitializeEvent;
import org.agmas.harpymodloader.events.ModifierAssigned;
import org.agmas.harpymodloader.events.ModifierRemoved;
import org.agmas.harpymodloader.events.ResetPlayerEvent;
import org.agmas.harpymodloader.modifiers.HMLModifiers;
import org.agmas.harpymodloader.modifiers.ModifierType;
import org.agmas.harpymodloader.modifiers.SREModifier;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.component.DeathPenaltyComponent;
import org.agmas.noellesroles.game.moment.MomentManager;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.packet.BroadcastMessageS2CPacket;
import org.agmas.noellesroles.role.touhou.THLostForestRoles;
import org.agmas.noellesroles.role.touhou.THMiscRoles;
import org.agmas.noellesroles.utils.RoleUtils;
import pro.fazeclan.river.stupid_express.constants.SEModifiers;
import pro.fazeclan.river.stupid_express.modifier.lovers.cca.LoversComponent;

import java.awt.*;
import java.util.*;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 叛徒职业和所有新修饰符的注册与处理
 */
public class TraitorAndModifiers {

    // ==================== 叛徒职业 ID ====================
    public static final ResourceLocation TRAITOR_ID = Noellesroles.id("traitor");

    // ==================== 叛徒职业定义 ====================
    public static SRERole TRAITOR = TMMRoles.registerRole(new SRERole(
            TRAITOR_ID,
            new Color(139, 0, 0).getRGB(), // 深红色 - 代表背叛
            false, // isInnocent = false, 非平民阵营
            true, // canUseKiller = true, 有杀手能力
            SRERole.MoodType.FAKE, // 假心情
            Integer.MAX_VALUE, // 无限体力
            true // 隐藏计分板
    ) {
        @Override
        public List<io.wifi.starrailexpress.util.ShopEntry> getShopEntries() {
            return new ArrayList<>();
        }
    }).setDefaultMax(0).setCanBeRandomedByOtherRoles(false);

    // ==================== 修饰符定义 ====================

    // 鬼祟 - 当距离8格内有玩家时，杀手无法透视看到你
    public static SREModifier SNEAKY = HMLModifiers.registerModifier(new SREModifier(
            Noellesroles.id("sneaky"),
            new Color(75, 0, 130).getRGB(), // 深紫色
            null, null, false, true).setModifierType(ModifierType.POSITIVE))
            .setDefaultEnableChance(800);

    // 黄油手 - 手枪冷却随机变化
    public static SREModifier BUTTER_FINGERS = HMLModifiers.registerModifier(new SREModifier(
            Noellesroles.id("butter_fingers"),
            new Color(255, 215, 0).getRGB(), // 金色
            null, null, false, false).setModifierType(ModifierType.NEUTRAL))
            .setDefaultEnableChance(1500);

    // 强壮 - 35%击退抗性
    private static final AttributeModifier STRONG_KNOCKBACK_RESIST_MODIFIER = new AttributeModifier(
            Noellesroles.id("strong_knockback_resist_modifier"),
            0.35, AttributeModifier.Operation.ADD_VALUE);
    public static SREModifier STRONG = HMLModifiers.registerModifier(new SREModifier(
            Noellesroles.id("strong"),
            new Color(139, 69, 19).getRGB(), // 棕色
            null, null, false, false).setModifierType(ModifierType.POSITIVE))
            .setDefaultEnableChance(8000);

    // 夜猫子 - 免疫黑暗效果
    public static SREModifier NIGHT_OWL = HMLModifiers.registerModifier(new SREModifier(
            Noellesroles.id("night_owl"),
            new Color(25, 25, 112).getRGB(), // 暗蓝色
            null, null, false, true).setModifierType(ModifierType.POSITIVE))
            .setDefaultEnableChance(1500);

    // 慷慨 - 每1.5分钟给予最近玩家25金币
    public static SREModifier GENEROUS = HMLModifiers.registerModifier(new SREModifier(
            Noellesroles.id("generous"),
            new Color(255, 182, 193).getRGB(), // 粉色
            null, null, false, false).setModifierType(ModifierType.POSITIVE))
            .setDefaultEnableChance(1000);

    // 勇敢 - 关灯时恢复50%理智
    public static SREModifier BRAVE = HMLModifiers.registerModifier(new SREModifier(
            Noellesroles.id("brave"),
            new Color(255, 165, 0).getRGB(), // 橙色
            null, null, false, true).setModifierType(ModifierType.POSITIVE))
            .setDefaultEnableChance(1500);

    // 工作狂 - 任务刷新快50%
    public static SREModifier WORKAHOLIC = HMLModifiers.registerModifier(new SREModifier(
            Noellesroles.id("workaholic"),
            new Color(128, 128, 128).getRGB(), // 灰色
            null, null, false, false).setModifierType(ModifierType.POSITIVE))
            .setDefaultEnableChance(2000);

    // 大胃王 - 每1.5分钟获得苹果，吃食物任务恢复75% san和25金币
    public static SREModifier BIG_EATER = HMLModifiers.registerModifier(new SREModifier(
            Noellesroles.id("big_eater"),
            new Color(255, 99, 71).getRGB(), // 番茄红
            null, null, false, true).setModifierType(ModifierType.POSITIVE))
            .setDefaultEnableChance(1000);

    // 狂躁症 - 任务乱码，无法完成，附近完成任务恢复san
    public static SREModifier MANIC = HMLModifiers.registerModifier(new SREModifier(
            Noellesroles.id("manic"),
            new Color(220, 20, 60).getRGB(), // 深红色
            null, null, false, true).setModifierType(ModifierType.NEGATIVE))
            .setDefaultEnableChance(500);

    // 回光返照 - 被击杀时获得3秒特殊效果后死亡
    public static SREModifier LAST_GASP = HMLModifiers.registerModifier(new SREModifier(
            Noellesroles.id("last_gasp"),
            new Color(192, 192, 192).getRGB(), // 银色
            null, null, false, false).setModifierType(ModifierType.POSITIVE))
            .setDefaultEnableChance(500);

    // 起义军 - 被同阵营误杀时变为叛徒
    public static SREModifier REBEL = HMLModifiers.registerModifier(new SREModifier(
            Noellesroles.id("rebel"),
            new Color(0, 100, 0).getRGB(), // 暗绿色
            null, null, false, true).setModifierType(ModifierType.ROLE_CHANGE))
            .setDefaultEnableChance(2500).setHidden(true);

    // 晕血症 - 看到死亡获得缓慢和反胃
    public static SREModifier HEMOPHOBIA = HMLModifiers.registerModifier(new SREModifier(
            Noellesroles.id("hemophobia"),
            new Color(139, 0, 0).getRGB(), // 暗红色
            null, null, false, true).setModifierType(ModifierType.NEGATIVE))
            .setDefaultEnableChance(500);

    // 敛财 - 死后扣除击杀者40%金币
    public static SREModifier MONEY_GRUBBER = HMLModifiers.registerModifier(new SREModifier(
            Noellesroles.id("money_grubber"),
            new Color(184, 134, 11).getRGB(), // 暗金色
            null, null, false, false).setModifierType(ModifierType.POSITIVE))
            .setDefaultEnableChance(500);

    // 素食主义者 - 肉类获得负面效果，其他食物获得正面效果
    public static SREModifier VEGETARIAN = HMLModifiers.registerModifier(new SREModifier(
            Noellesroles.id("vegetarian"),
            new Color(34, 139, 34).getRGB(), // 森林绿
            null, null, false, false).setModifierType(ModifierType.NEUTRAL))
            .setDefaultEnableChance(2000);

    // 侏儒 - 尺寸缩小33%（固定缩放为0.67）
    public static final AttributeModifier DWARF_MODIFIER = new AttributeModifier(
            Noellesroles.id("dwarf_modifier"),
            -0.33, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
    public static SREModifier DWARF = HMLModifiers.registerModifier(new SREModifier(
            Noellesroles.id("dwarf"),
            new Color(205, 133, 63).getRGB(), // 秘鲁色
            Set.of(THMiscRoles.IBUKI_SUIKA), null, false, false).setModifierType(ModifierType.POSITIVE))
            .setDefaultEnableChance(300);

    // 绝境信徒 - 唯一杀手时获得金币和药水效果
    public static SREModifier DESPERATE_FAITH = HMLModifiers.registerModifier(new SREModifier(
            Noellesroles.id("desperate_faith"),
            new Color(128, 0, 128).getRGB(), // 紫色
            null, null, true, false).setModifierType(ModifierType.POSITIVE))
            .setDefaultEnableChance(1800);

    // 吝啬 - 商店购买返还20%金币
    public static SREModifier STINGY = HMLModifiers.registerModifier(new SREModifier(
            Noellesroles.id("stingy"),
            new Color(85, 107, 47).getRGB(), // 暗橄榄绿
            null, null, false, false).setModifierType(ModifierType.POSITIVE))
            .setDefaultEnableChance(1000);

    // 腐化 - 死亡后尸体直接变骷髅
    public static SREModifier CORRUPTED = HMLModifiers.registerModifier(new SREModifier(
            Noellesroles.id("corrupted"),
            new Color(47, 79, 79).getRGB(), // 深石板灰
            null, null, false, false).setModifierType(ModifierType.NEUTRAL))
            .setDefaultEnableChance(1000);

    // 柔韧 - 潜行速度提升40%
    private static final AttributeModifier FLEXIBLE_SNEAK_MODIFIER = new AttributeModifier(
            Noellesroles.id("flexible_sneak_modifier"),
            0.4, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
    public static SREModifier FLEXIBLE = HMLModifiers.registerModifier(new SREModifier(
            Noellesroles.id("flexible"),
            new Color(0, 255, 255).getRGB(), // 青色
            null, null, false, false).setModifierType(ModifierType.POSITIVE))
            .setDefaultEnableChance(4000);

    // 反牛顿 - 重力减少20%
    private static final AttributeModifier ANTI_NEWTON_GRAVITY_MODIFIER = new AttributeModifier(
            Noellesroles.id("anti_newton_gravity_modifier"),
            -0.2, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
    public static SREModifier ANTI_NEWTON = HMLModifiers.registerModifier(new SREModifier(
            Noellesroles.id("anti_newton"),
            new Color(135, 206, 250).getRGB(), // 天蓝色
            null, null, false, false).setModifierType(ModifierType.POSITIVE))
            .setDefaultEnableChance(3000);

    // 饥肠辘辘 - 进食任务刷新概率提高75%
    public static SREModifier STARVING = HMLModifiers.registerModifier(new SREModifier(
            Noellesroles.id("starving"),
            new Color(230, 126, 34).getRGB(), // 橙色
            null, null, false, false).setModifierType(ModifierType.NEUTRAL))
            .setDefaultEnableChance(1000).setDefaultMax(1);

    // 口干舌燥 - 喝东西任务刷新概率提高75%
    public static SREModifier PARCHED = HMLModifiers.registerModifier(new SREModifier(
            Noellesroles.id("parched"),
            new Color(52, 152, 219).getRGB(), // 天蓝
            null, null, false, false).setModifierType(ModifierType.NEUTRAL))
            .setDefaultEnableChance(1000).setDefaultMax(1);

    // 内急难耐 - 上厕所任务刷新概率提高75%
    public static SREModifier NATURE_CALLS = HMLModifiers.registerModifier(new SREModifier(
            Noellesroles.id("nature_calls"),
            new Color(241, 196, 15).getRGB(), // 明黄
            null, null, false, false).setModifierType(ModifierType.NEUTRAL))
            .setDefaultEnableChance(1000).setDefaultMax(1);

    // 汗流浃背 - 锻炼任务刷新概率提高75%
    public static SREModifier SWEATING = HMLModifiers.registerModifier(new SREModifier(
            Noellesroles.id("sweating"),
            new Color(46, 204, 113).getRGB(), // 翠绿
            null, null, false, false).setModifierType(ModifierType.NEUTRAL))
            .setDefaultEnableChance(1000).setDefaultMax(1);

    // 冥思苦想 - 蹲下思考任务刷新概率提高75%
    public static SREModifier DEEP_THOUGHT = HMLModifiers.registerModifier(new SREModifier(
            Noellesroles.id("deep_thought"),
            new Color(155, 89, 182).getRGB(), // 紫晶
            null, null, false, false).setModifierType(ModifierType.NEUTRAL))
            .setDefaultEnableChance(1000).setDefaultMax(1);

    // 昏昏欲睡 - 睡觉任务刷新概率提高75%
    public static SREModifier SLEEPY = HMLModifiers.registerModifier(new SREModifier(
            Noellesroles.id("sleepy"),
            new Color(92, 107, 192).getRGB(), // 靛蓝
            null, null, false, false).setModifierType(ModifierType.NEUTRAL))
            .setDefaultEnableChance(1000).setDefaultMax(1);

    // 怨灵 - 隐藏修饰符：死亡后附身击杀者，语音和聊天仅目标可见，目标死后回归死亡频道，复活脱离
    public static SREModifier VENGEFUL_SPIRIT = HMLModifiers.registerModifier(new SREModifier(
            Noellesroles.id("vengeful_spirit"),
            new Color(110, 45, 145).getRGB(), // 暗紫
            null, null, false, false).setModifierType(ModifierType.POSITIVE))
            .setDefaultEnableChance(800)
            .setHidden(true);

    // 暴食 - 进食速度提高50%
    public static SREModifier GLUTTONY = HMLModifiers.registerModifier(new SREModifier(
            Noellesroles.id("gluttony"),
            new Color(211, 84, 0).getRGB(), // 焦橙
            null, null, false, false).setModifierType(ModifierType.POSITIVE))
            .setDefaultEnableChance(1000);

    // 一步到胃 - 右键瞬间食用食物
    public static SREModifier INSTANT_EAT = HMLModifiers.registerModifier(new SREModifier(
            Noellesroles.id("instant_eat"),
            new Color(231, 76, 60).getRGB(), // 朱红
            null, null, false, false).setModifierType(ModifierType.POSITIVE))
            .setDefaultEnableChance(300);

    // ==================== 运行时数据存储 ====================

    // 回光返照 - 被触发的玩家集合
    public static final Set<UUID> LAST_GASP_TRIGGERED = ConcurrentHashMap.newKeySet();

    // 回光返照 - 触发时的游戏时间（用于3秒游戏时间计时器）
    public static final Map<UUID, Long> LAST_GASP_TRIGGER_GAME_TIME = new ConcurrentHashMap<>();

    // 回光返照 - 保存击杀者UUID
    public static final Map<UUID, UUID> LAST_GASP_KILLER = new ConcurrentHashMap<>();

    // 回光返照 - 保存死亡原因
    public static final Map<UUID, ResourceLocation> LAST_GASP_DEATH_REASON = new ConcurrentHashMap<>();

    // 起义军 - 被触发的玩家集合（每游戏一次）
    public static final Set<UUID> REBEL_TRIGGERED = ConcurrentHashMap.newKeySet();

    // 起义军 - 正在执行惩罚的玩家集合（防止递归StackOverflow）
    public static final Set<UUID> REBEL_PUNISHING = ConcurrentHashMap.newKeySet();

    // 绝境信徒 - 被触发的玩家集合（每游戏一次）
    public static final Set<UUID> DESPERATE_FAITH_ACTIVATED = ConcurrentHashMap.newKeySet();

    // 玩家最后给予金币的时间
    public static final Map<UUID, Long> LAST_GIVE_COIN_TIME = new ConcurrentHashMap<>();

    // 玩家最后获得苹果的时间
    public static final Map<UUID, Long> LAST_APPLE_TIME = new ConcurrentHashMap<>();

    // 腐化 - 标记需要快速下沉的尸体
    public static final Set<UUID> CORRUPTED_BODIES = ConcurrentHashMap.newKeySet();

    // 吝啬 - 记录上次购买返还金币的玩家
    public static final Map<UUID, Long> LAST_STINGY_REFUND_TIME = new ConcurrentHashMap<>();

    // 狂躁症 - 记录最后触发时间
    public static final Map<UUID, Long> LAST_MANIC_TRIGGER_TIME = new ConcurrentHashMap<>();

    public static final Map<UUID, Set<UUID>> MANIC_TASK_COMPLETERS = new ConcurrentHashMap<>();

    // ==================== 初始化方法 ====================
    public static void init() {
        // 起义军修饰符排除巫毒师职业与藤原妹红
        REBEL.cannotBeAppliedTo = new HashSet<>(
                List.of(ModRoles.VOODOO, THLostForestRoles.MOKOU, ModRoles.RETURN_VIGILANTE));

        // 鬼祟与魔术师互斥：魔术师自带假身份（杀手方按伪装身份看待），
        // 再叠一层「靠近即不可被透视」会让伪装语义混乱。互斥关系不写进职业介绍。
        SNEAKY.cannotBeAppliedTo = new HashSet<>(List.of(ModRoles.MAGICIAN));

        // 怨灵不会出现在返魂义警身上（旁观状态下附身流程与其反生机制冲突）。
        if (VENGEFUL_SPIRIT.cannotBeAppliedTo == null) {
            VENGEFUL_SPIRIT.cannotBeAppliedTo = new HashSet<>();
        }
        VENGEFUL_SPIRIT.cannotBeAppliedTo.add(ModRoles.RETURN_VIGILANTE);

        // 任务类修饰符两两互斥，且每局最多各出现一个。
        SREModifier[] taskModifiers = { STARVING, PARCHED, NATURE_CALLS, SWEATING, DEEP_THOUGHT, SLEEPY };
        for (int i = 0; i < taskModifiers.length; i++) {
            for (int j = i + 1; j < taskModifiers.length; j++) {
                taskModifiers[i].addTwoWayOpposingModifier(taskModifiers[j]);
            }
        }
        // 进食速度类互斥。
        GLUTTONY.addTwoWayOpposingModifier(INSTANT_EAT);

        // 侏儒与体型类/双子修饰符互斥（与 TINY/TALL 共用同一套互斥机制）
        DWARF.addTwoWayOpposingModifier(SEModifiers.TINY, SEModifiers.TALL, SEModifiers.TWIN_CHILDREN);
        // 狂躁症与任务大师/工作狂互斥（取代 registerModifierEvents 里逐条 removeModifier 的手写逻辑）
        MANIC.addTwoWayOpposingModifier(SEModifiers.TASKMASTER, WORKAHOLIC);

        registerModifierEvents();
        registerDeathEvents();
        registerGameEvents();
        registerTaskEvents();
        VengefulSpiritManager.registerEvents();
    }

    private static void registerModifierEvents() {
        // 修饰符分配事件
        ModifierAssigned.EVENT.register((player, modifier) -> {
            if (!(player instanceof ServerPlayer))
                return;

            WorldModifierComponent worldModifierComponent = WorldModifierComponent.KEY.get(player.level());

            // 狂躁症与任务大师/工作狂的互斥由 ModifierOpposingHelper 统一处理
            // （声明见 TraitorAndModifiers#init），这里不再逐条判断与移除

            // 强壮 - 添加击退抗性
            if (modifier.equals(STRONG)) {
                player.getAttribute(Attributes.KNOCKBACK_RESISTANCE).removeModifier(STRONG_KNOCKBACK_RESIST_MODIFIER);
                player.getAttribute(Attributes.KNOCKBACK_RESISTANCE)
                        .addPermanentModifier(STRONG_KNOCKBACK_RESIST_MODIFIER);
            }

            // 侏儒 - 缩小50%（同时移除高大/矮小修饰符）
            if (modifier.equals(DWARF)) {
                // 与 TINY / TALL / TWIN_CHILDREN 的互斥由 ModifierOpposingHelper 统一处理
                player.getAttribute(Attributes.SCALE).removeModifier(DWARF_MODIFIER);
                player.getAttribute(Attributes.SCALE).addPermanentModifier(DWARF_MODIFIER);
            }

            // 柔韧 - 潜行速度+40%
            if (modifier.equals(FLEXIBLE)) {
                player.getAttribute(Attributes.SNEAKING_SPEED).removeModifier(FLEXIBLE_SNEAK_MODIFIER);
                player.getAttribute(Attributes.SNEAKING_SPEED).addPermanentModifier(FLEXIBLE_SNEAK_MODIFIER);
            }

            // 反牛顿 - 重力-20%
            if (modifier.equals(ANTI_NEWTON)) {
                player.getAttribute(Attributes.GRAVITY).removeModifier(ANTI_NEWTON_GRAVITY_MODIFIER);
                player.getAttribute(Attributes.GRAVITY).addPermanentModifier(ANTI_NEWTON_GRAVITY_MODIFIER);
            }

            // === 起义军 - 仅在平民阵营时生效，且不给巫毒师与藤原妹红 ===
            if (modifier.equals(REBEL)) {
                SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
                if (gameWorld != null && gameWorld.isRunning()) {
                    // 巫毒师、藤原妹红不获得起义军修饰符；起义军只对平民阵营生效（RoleTeam 权威判定）
                    if (gameWorld.getRole(player) == ModRoles.VOODOO
                            || gameWorld.getRole(player) == THLostForestRoles.MOKOU
                            || !isCivilianTeam(gameWorld, player)) {
                        worldModifierComponent.removeModifier(player.getUUID(), REBEL);
                    }
                }
            }

            // 初始化给予金币/苹果计时器
            LAST_GIVE_COIN_TIME.put(player.getUUID(), System.currentTimeMillis());
            LAST_APPLE_TIME.put(player.getUUID(), System.currentTimeMillis());
        });

        // 修饰符移除事件 - 清理属性修改
        ModifierRemoved.EVENT.register((player, modifier) -> {
            if (modifier.equals(STRONG)) {
                player.getAttribute(Attributes.KNOCKBACK_RESISTANCE).removeModifier(STRONG_KNOCKBACK_RESIST_MODIFIER);
            }
            if (modifier.equals(DWARF)) {
                player.getAttribute(Attributes.SCALE).removeModifier(DWARF_MODIFIER);
            }
            if (modifier.equals(FLEXIBLE)) {
                player.getAttribute(Attributes.SNEAKING_SPEED).removeModifier(FLEXIBLE_SNEAK_MODIFIER);
            }
            if (modifier.equals(ANTI_NEWTON)) {
                player.getAttribute(Attributes.GRAVITY).removeModifier(ANTI_NEWTON_GRAVITY_MODIFIER);
            }
        });

        // 重置玩家事件
        ResetPlayerEvent.EVENT.register(player -> {
            LAST_GASP_TRIGGERED.remove(player.getUUID());
            LAST_GASP_TRIGGER_GAME_TIME.remove(player.getUUID());
            LAST_GASP_KILLER.remove(player.getUUID());
            LAST_GASP_DEATH_REASON.remove(player.getUUID());
            VengefulSpiritManager.removePlayer(player);
            REBEL_TRIGGERED.remove(player.getUUID());
            DESPERATE_FAITH_ACTIVATED.remove(player.getUUID());
            LAST_GIVE_COIN_TIME.remove(player.getUUID());
            LAST_APPLE_TIME.remove(player.getUUID());
            CORRUPTED_BODIES.remove(player.getUUID());
            LAST_STINGY_REFUND_TIME.remove(player.getUUID());
            LAST_MANIC_TRIGGER_TIME.remove(player.getUUID());
            MANIC_TASK_COMPLETERS.remove(player.getUUID());
        });
    }

    private static void registerDeathEvents() {
        OnPlayerDeathWithBody.EVENT.register((victim, killer, deathReason, body) -> {
            // 检查腐化修饰符 - 腐化尸体会直接显示为骷髅
            WorldModifierComponent modifiers = WorldModifierComponent.KEY.get(victim.level());
            if (modifiers.isModifier(victim.getUUID(), TraitorAndModifiers.CORRUPTED)) {
                body.setCorrupted(true);
            }
        });
        // 回光返照避免重复被杀
        AllowPlayerDeath.EVENT.register((victim, deathReason) -> {
            if (LAST_GASP_TRIGGERED.contains(victim.getUUID()))
                return false;
            return true;
        });
        // 回光返照避免受到force影响
        OnPlayerDeathWithKiller.EVENT.register((player, killer, deathReasonId) -> {
            if (!(player instanceof ServerPlayer sp))
                return;
            SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
            if (gameWorld == null || !gameWorld.isRunning())
                return;

            // 检查死亡原因，排除列车碾压和挂机死亡
            ResourceLocation trainDeath = GameConstants.DeathReasons.FELL_OUT_OF_TRAIN;
            if (deathReasonId.getPath().equals("death_afk") || deathReasonId.equals(trainDeath)) {
                return; // 这些死亡原因不触发回光返照
            }
            WorldModifierComponent modifiers = WorldModifierComponent.KEY.get(player.level());
            if (modifiers.isModifier(player.getUUID(), LAST_GASP) && !LAST_GASP_TRIGGERED.contains(player.getUUID())
                    && !org.agmas.noellesroles.game.roles.killer.ma_chen_xu.SackGhostItems.isFinalDeath(player)
                    // 宿傩这类自身待复活的职业优先走自身复活，回光返照不抢跑。
                    && !org.agmas.noellesroles.game.roles.shinjuku.ShinjukuDuel.awaitingSelfRevival(sp)) {
                LAST_GASP_TRIGGERED.add(player.getUUID());
                sp.setGameMode(GameType.ADVENTURE);
                TrainVoicePlugin.resetPlayer(sp.getUUID());
                DeathPenaltyComponent.KEY.get(sp).init();

                // 记录触发时的游戏时间（用于3秒游戏时间计时器）
                long gameTime = player.level().getGameTime();
                LAST_GASP_TRIGGER_GAME_TIME.put(player.getUUID(), gameTime);

                // 保存击杀者和死亡原因
                if (killer != null) {
                    LAST_GASP_KILLER.put(player.getUUID(), killer.getUUID());
                }
                LAST_GASP_DEATH_REASON.put(player.getUUID(), deathReasonId);

                // 使用模组已有的效果：禁止移动、无敌、禁止技能、禁止转向、禁止物品、禁止背包、黑暗
                final boolean testFlag = false;
                sp.addEffect(new MobEffectInstance(ModEffects.MOVE_BANED, 100, 0, false, false, testFlag)); // 禁止移动
                sp.addEffect(new MobEffectInstance(ModEffects.SAFE_TIME, 3 * 20, 0, false, false, testFlag)); // 安全时间
                sp.addEffect(new MobEffectInstance(ModEffects.SKILL_BANED, 100, 0, false, false, testFlag)); // 禁止使用技能
                sp.addEffect(new MobEffectInstance(ModEffects.TURN_BANED, 100, 0, false, false, testFlag)); // 禁止转向
                sp.addEffect(new MobEffectInstance(ModEffects.USED_BANED, 100, 0, false, false, testFlag)); // 禁止使用物品
                sp.addEffect(new MobEffectInstance(ModEffects.INVENTORY_BANED, 100, 0, false, false, testFlag)); // 禁止打开背包
                sp.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 100, 0, false, false, testFlag)); // 黑暗
                sp.addEffect(new MobEffectInstance(ModEffects.INVINCIBLE, 100, 0, false, false, testFlag)); // 无敌

                // 只发送给玩家自己
                sp.displayClientMessage(Component.translatable("modifier.noellesroles.last_gasp.trigger"), true);

                // 播放死亡来临的音效
                sp.playSound(net.minecraft.sounds.SoundEvents.WITHER_DEATH, 0.8f, 0.5f);

                // 播放粒子效果（女巫死亡粒子）
                if (player.level() instanceof net.minecraft.server.level.ServerLevel serverLevel) {
                    serverLevel.sendParticles(net.minecraft.core.particles.ParticleTypes.WITCH,
                            player.getX(), player.getY() + 1.0, player.getZ(),
                            30, 0.8, 1.0, 0.8, 0.05);
                }

                var body = GameUtils.findPlayerBodyEntity(sp);
                if (body != null) {
                    body.discard();
                }
                return;
            }
        });

        // 起义军 - 被同阵营误杀时变为叛徒（只能触发一次）
        AllowPlayerDeathWithKiller.EVENT.register((player, killer, deathReason) -> {
            SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
            if (gameWorld == null || !gameWorld.isRunning())
                return true;
            // 亡命徒时刻期间死亡会在时刻结束时被整局回溯撤销，这里不能触发起义军转职：
            // 否则回溯后职业（叛徒）与快照里的职业（平民）不一致，RoleData 复原会失败，
            // 复活后的玩家会卡在错误的职业状态里。
            if (player.level() instanceof ServerLevel rebelLevel
                    && MomentManager.isDesperadoActive(rebelLevel)) {
                return true;
            }

            if (killer == null)
                return true;

            // 起义军作为攻击者误杀他人后受到的惩罚性死亡（shot_innocent），不触发起义军。
            // 惩罚逻辑会把被误杀的受害者作为 killer 传入，若不排除会被误判为"被平民误杀"。
            if (deathReason != null && deathReason.getPath().equals("shot_innocent"))
                return true;

            // 检查是否已经触发过
            if (REBEL_TRIGGERED.contains(player.getUUID()))
                return true;

            WorldModifierComponent modifiers = WorldModifierComponent.KEY.get(player.level());
            if (modifiers.isModifier(player.getUUID(), REBEL)) {
                // 起义军修饰符仅在平民阵营生效（以 RoleTeam 权威判定，而非宽松的 isInnocent）
                if (!isCivilianTeam(gameWorld, player))
                    return true;
                // 如果是殉情（恋人修饰符），不触发起义军
                if (LoversComponent.KEY.get(player).isLover())
                    return true;

                // 检查杀手是否是平民阵营（误杀）
                if (isCivilianTeam(gameWorld, killer)) {
                    // 标记为已触发
                    REBEL_TRIGGERED.add(player.getUUID());

                    // 确保是 ServerPlayer 和 ServerLevel
                    if (!(player instanceof ServerPlayer sp))
                        return true;
                    if (!(player.level() instanceof net.minecraft.server.level.ServerLevel serverLevel))
                        return true;

                    // 保存触发位置，用于播放音效
                    double triggerX = player.getX();
                    double triggerY = player.getY();
                    double triggerZ = player.getZ();

                    // 传送回房间（训练场假人回自己的初始点位）
                    Vec3 pos = GameUtils.getPlayerRoomSpawnPos(player);
                    if (pos != null) {
                        player.teleportTo(pos.x(), pos.y() + 1, pos.z());
                    }

                    // 变为叛徒
                    RoleUtils.changeRole(player, TraitorAndModifiers.TRAITOR);
                    RoleUtils.sendWelcomeAnnouncement(sp, TraitorAndModifiers.TRAITOR);

                    // 移除起义军修饰符
                    modifiers.removeModifier(player.getUUID(), REBEL);
                    // 回放记录：起义军修饰符被触发
                    ReplayEventLog.record("replay.event.modifier.rebel", ReplayEventLog.player(player));

                    // 向所有玩家发送广播消息
                    for (ServerPlayer targetPlayer : serverLevel.getServer().getPlayerList().getPlayers()) {
                        BroadcastMessageS2CPacket packet = new BroadcastMessageS2CPacket(
                                Component.translatable("modifier.noellesroles.rebel.trigger")
                                        .withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD));
                        ServerPlayNetworking.send(targetPlayer, packet);
                    }

                    // 播放不祥号角：鸣响音效（使用之前的触发位置）
                    serverLevel.playSound(null, triggerX, triggerY, triggerZ,
                            SoundEvents.WARDEN_AGITATED, SoundSource.MASTER, 1.0f, 1.0f);

                    // 初始物品已由 changeRole() → ModdedRoleAssigned.EVENT → RoleInitialItems 自动分发

                    return false; // 取消死亡
                }
            }
            return true;
        });

        // 敛财 - 死后扣除击杀者40%金币，给击杀拥有敛财修饰符的玩家提示
        OnPlayerDeathWithKiller.EVENT.register((victim, killer, deathReason) -> {
            if (victim.level().isClientSide)
                return;

            SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(victim.level());
            if (gameWorld == null || !gameWorld.isRunning())
                return;

            WorldModifierComponent modifiers = WorldModifierComponent.KEY.get(victim.level());
            // 只有当被害者拥有敛财修饰符时才触发效果
            if (modifiers != null && modifiers.isModifier(victim.getUUID(), MONEY_GRUBBER)) {

                if (killer != null) {
                    // 击杀者被扣除40%金币
                    SREPlayerShopComponent killerShop = SREPlayerShopComponent.KEY.get(killer);
                    int killerCurrentCoins = killerShop.balance;
                    int coinsToTake = (int) (killerCurrentCoins * 0.4);

                    if (coinsToTake > 0) {
                        killerShop.setBalance(killerCurrentCoins - coinsToTake);
                        killerShop.sync();

                        // 回放记录：死者敛财了击杀者的金币
                        SRE.REPLAY_MANAGER.recordCustomEvent(
                                Component.translatable("replay.event.money_grubber.take",
                                        GameReplayUtils.getReplayPlayerDisplayText(killer, true),
                                        GameReplayUtils.getReplayPlayerDisplayText(victim, true),
                                        coinsToTake));

                        if (killer instanceof ServerPlayer) {
                            ((ServerPlayer) killer).displayClientMessage(
                                    Component.translatable("modifier.noellesroles.money_grubber.taken",
                                            coinsToTake),
                                    true);
                        }
                    }
                }
            }
        });

        // 腐化 - 尸体直接下沉到完全阶段
        OnPlayerDeathWithKiller.EVENT.register((victim, killer, deathReason) -> {
            WorldModifierComponent modifiers = WorldModifierComponent.KEY.get(victim.level());
            if (modifiers.isModifier(victim.getUUID(), CORRUPTED)) {
                CORRUPTED_BODIES.add(victim.getUUID());
            }
        });

        // 起义军效果 - 当平民玩家击杀起义军玩家时，平民因误杀平民而死亡
        OnPlayerKilledPlayerIdentifier.EVENT.register((victim, killer, reason) -> {
            if (victim.level().isClientSide)
                return;

            // 防止递归惩罚：如果victim正在被起义军逻辑惩罚中，跳过
            if (REBEL_PUNISHING.contains(victim.getUUID()))
                return;

            // 起义军因误杀他人受到惩罚性死亡（shot_innocent）时，惩罚逻辑会把原受害者记为killer，
            // 此时不应反过来处死该无辜"killer"
            if (reason != null && reason.getPath().equals("shot_innocent"))
                return;

            SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(victim.level());
            if (gameWorld == null || !gameWorld.isRunning())
                return;

            // 检查被击杀者是否是起义军玩家
            WorldModifierComponent modifiers = WorldModifierComponent.KEY.get(victim.level());
            if (modifiers != null && modifiers.isModifier(victim.getUUID(), REBEL)) {
                // 起义军修饰符仅在平民阵营生效（以 RoleTeam 权威判定，而非宽松的 isInnocent）
                if (!isCivilianTeam(gameWorld, victim))
                    return;
                // 如果是殉情（恋人修饰符），不起义军惩罚
                if (LoversComponent.KEY.get(victim).isLover())
                    return;

                // 与常规小脑惩罚一致：拥有起义军的玩家职业若豁免被小脑，击杀他的平民不受反伤。
                SRERole victimRole = gameWorld.getRole(victim);
                if (victimRole != null && victimRole.canBeXiaonao(victim, killer, reason))
                    return;

                // 检查击杀者是否是平民阵营
                if (isCivilianTeam(gameWorld, killer)) {
                    // 标记killer正在接受惩罚，防止递归
                    REBEL_PUNISHING.add(killer.getUUID());
                    try {
                        // 使用误杀平民的死亡原因
                        GameUtils.killPlayer(killer, true, victim, Noellesroles.id("shot_innocent"));
                    } finally {
                        REBEL_PUNISHING.remove(killer.getUUID());
                    }
                }
            }
        });
    }

    private static void registerGameEvents() {
        // 游戏初始化时重置
        GameInitializeEvent.EVENT.register((level, gameWorldComponent, readyPlayerList) -> {
            LAST_GASP_TRIGGERED.clear();
            LAST_GASP_TRIGGER_GAME_TIME.clear();
            LAST_GASP_KILLER.clear();
            LAST_GASP_DEATH_REASON.clear();
            REBEL_TRIGGERED.clear();
            REBEL_PUNISHING.clear();
            DESPERATE_FAITH_ACTIVATED.clear();
            LAST_GIVE_COIN_TIME.clear();
            LAST_APPLE_TIME.clear();
            CORRUPTED_BODIES.clear();
            LAST_STINGY_REFUND_TIME.clear();
            LAST_MANIC_TRIGGER_TIME.clear();
            MANIC_TASK_COMPLETERS.clear();
            VengefulSpiritManager.clearAll(level.getServer());
        });

        // 游戏结束时重置
        OnGameEnd.EVENT.register((level, gameWorldComponent) -> {
            LAST_GASP_TRIGGERED.clear();
            DESPERATE_FAITH_ACTIVATED.clear();
            LAST_MANIC_TRIGGER_TIME.clear();
            MANIC_TASK_COMPLETERS.clear();
        });
    }

    private static void registerTaskEvents() {
        // 注册工作狂修饰符的任务刷新加速效果
        // 工作狂的效果将在 ModifierEffects 中通过修改 refreshInterval 实现
    }

    // ==================== 工具方法 ====================

    /**
     * 起义军逻辑专用的「平民阵营」判定：以权威阵营枚举 {@link RoleTeam} 为准，
     * 平民阵营 = {@link RoleTeam#CIVILIAN}（平民）+ {@link RoleTeam#SHERIFF}（警长）。
     * <p>
     * 不能改用宽松的 {@code isInnocent()}：玩家中途转变职业后，其当前职业可能仍满足
     * {@code isInnocent()} 但已不属于平民阵营，此时不应再触发起义军效果
     * （变为叛徒 / 惩罚击杀者）。
     * <p>
     * 判定对象是玩家的<b>实际阵营</b>（{@code getAllegianceRole}）：克隆博士复制平民职业、
     * 船长带「迷途」修饰符时能力职业是平民，但实际阵营是杀手，不能算作平民误杀。
     */
    private static boolean isCivilianTeam(SREGameWorldComponent gameWorld, Player player) {
        if (gameWorld == null || player == null)
            return false;
        // 必须用「实际阵营」而不是能力职业：克隆博士复制平民职业后能力职业是平民（isInnocent = true），
        // 带「迷途」修饰符的船长能力职业也是平民，但两者的真实阵营都是杀手。
        // 只看 getRole() 会把这两个杀手当成平民误杀，导致被他们杀死的起义军平民莫名变成叛徒。
        var role = gameWorld.getAllegianceRole(player);
        return role != null && (RoleTeam.CIVILIAN.matches(role) || RoleTeam.SHERIFF.matches(role));
    }

    /**
     * 检查食物是否为肉类
     */
    public static boolean isMeat(ItemStack stack) {
        if (stack.isEmpty())
            return false;
        var item = stack.getItem();
        // 生肉
        if (item == net.minecraft.world.item.Items.BEEF || item == net.minecraft.world.item.Items.PORKCHOP ||
                item == net.minecraft.world.item.Items.CHICKEN || item == net.minecraft.world.item.Items.RABBIT ||
                item == net.minecraft.world.item.Items.MUTTON || item == net.minecraft.world.item.Items.COD ||
                item == net.minecraft.world.item.Items.SALMON || item == net.minecraft.world.item.Items.TROPICAL_FISH ||
                item == net.minecraft.world.item.Items.PUFFERFISH) {
            return true;
        }
        // 熟肉
        if (item == net.minecraft.world.item.Items.COOKED_BEEF || item == net.minecraft.world.item.Items.COOKED_PORKCHOP
                ||
                item == net.minecraft.world.item.Items.COOKED_CHICKEN
                || item == net.minecraft.world.item.Items.COOKED_RABBIT ||
                item == net.minecraft.world.item.Items.COOKED_MUTTON
                || item == net.minecraft.world.item.Items.COOKED_COD ||
                item == net.minecraft.world.item.Items.COOKED_SALMON) {
            return true;
        }
        // 腐肉和蜘蛛眼
        if (item == net.minecraft.world.item.Items.ROTTEN_FLESH || item == net.minecraft.world.item.Items.SPIDER_EYE) {
            return true;
        }
        // 兔肉煲
        if (item == net.minecraft.world.item.Items.RABBIT_STEW) {
            return true;
        }
        return false;
    }

    /**
     * 检查尸体是否应该快速下沉（腐化修饰符）
     */
    public static boolean isBodyCorrupted(UUID victimUUID) {
        return CORRUPTED_BODIES.contains(victimUUID);
    }

    /**
     * 获取吝啬返还的金币数量
     */
    public static int calculateStingyRefund(int originalPrice) {
        return (int) (originalPrice * 0.2);
    }
    static {
        TRAITOR.setAddedVersion("4.2");
        SNEAKY.setAddedVersion("4.2");
        BUTTER_FINGERS.setAddedVersion("4.2");
        STRONG.setAddedVersion("4.2");
        NIGHT_OWL.setAddedVersion("4.2");
        GENEROUS.setAddedVersion("4.2");
        BRAVE.setAddedVersion("4.2");
        WORKAHOLIC.setAddedVersion("4.2");
        BIG_EATER.setAddedVersion("4.2");
        MANIC.setAddedVersion("4.2");
        LAST_GASP.setAddedVersion("4.2");
        REBEL.setAddedVersion("4.2");
        HEMOPHOBIA.setAddedVersion("4.2");
        MONEY_GRUBBER.setAddedVersion("4.2");
        VEGETARIAN.setAddedVersion("4.2");
        DWARF.setAddedVersion("4.2");
        DESPERATE_FAITH.setAddedVersion("4.2");
        STINGY.setAddedVersion("4.2");
        CORRUPTED.setAddedVersion("4.2");
        FLEXIBLE.setAddedVersion("4.2");
        ANTI_NEWTON.setAddedVersion("4.2");
        STARVING.setAddedVersion("4.5");
        PARCHED.setAddedVersion("4.5");
        NATURE_CALLS.setAddedVersion("4.5");
        SWEATING.setAddedVersion("4.5");
        DEEP_THOUGHT.setAddedVersion("4.5");
        SLEEPY.setAddedVersion("4.5");
        VENGEFUL_SPIRIT.setAddedVersion("4.5");
        GLUTTONY.setAddedVersion("4.5");
        INSTANT_EAT.setAddedVersion("4.5");
    }
}
