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

package pro.fazeclan.river.stupid_express.constants;

import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.api.RoleTeam;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.DynamicShopComponent;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerMinigameTaskComponent;
import io.wifi.starrailexpress.cca.SREPlayerMoodComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.cca.SREPlayerTaskComponent;
import io.wifi.starrailexpress.cca.SRERoleDataPlayerComponent;
import io.wifi.starrailexpress.event.OnGameEnd;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.rules.CollisionRules;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.harpymodloader.events.GameInitializeEvent;
import org.agmas.harpymodloader.events.ModifierAssigned;
import org.agmas.harpymodloader.events.ModifierRemoved;
import org.agmas.harpymodloader.events.ModdedRoleAssigned;
import org.agmas.harpymodloader.events.ResetPlayerEvent;
import org.agmas.harpymodloader.modifiers.HMLModifiers;
import org.agmas.harpymodloader.modifiers.ModifierType;
import org.agmas.harpymodloader.modifiers.SREModifier;
import org.agmas.noellesroles.game.roles.killer.manipulator.InControlCCA;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role.touhou.THLostForestRoles;
import org.agmas.noellesroles.role.touhou.THMiscRoles;
import org.agmas.noellesroles.utils.RoleUtils;

import pro.fazeclan.river.stupid_express.StupidExpress;
import pro.fazeclan.river.stupid_express.modifier.lovers.cca.LoversComponent;
import pro.fazeclan.river.stupid_express.modifier.refugee.cca.RefugeeComponent;
import pro.fazeclan.river.stupid_express.modifier.split_personality.cca.SkinSplitPersonalityComponent;
import pro.fazeclan.river.stupid_express.modifier.split_personality.cca.SplitPersonalityComponent;
import pro.fazeclan.river.stupid_express.modifier.twin_children.TwinChildrenHandler;

import java.awt.*;
import java.util.*;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

public class SEModifiers {

    // Attribute modifier for tiny players
    public static AttributeModifier TINY_MODIFIER = new AttributeModifier(
            StupidExpress.id("tiny_modifier"), -0.15, AttributeModifier.Operation.ADD_VALUE);

    // Attribute modifier for tall players
    public static AttributeModifier TALL_MODIFIER = new AttributeModifier(
            StupidExpress.id("tall_modifier"), 0.0763, AttributeModifier.Operation.ADD_VALUE);

    public static SREModifier LOVERS = HMLModifiers.registerModifier(new SREModifier(
            StupidExpress.id("lovers"),
            0xf38aff,
            Set.of(THLostForestRoles.KAGUYA, THLostForestRoles.MOKOU),
            null,
            false,
            false).setModifierType(ModifierType.NEUTRAL)).setCanSetSpawnInfoInConfig(false);

    public static SREModifier REFUGEE = HMLModifiers.registerModifier(new SREModifier(
            StupidExpress.id("refugee"),
            0x55ff55,
            null,
            null,
            false,
            false).setModifierType(ModifierType.ROLE_CHANGE))
            .setDefaultEnableChance(1000)
            .setDefaultEnableNeededPlayerCount(16)
            .setHidden(true)
            .addBothRelatedRole(TMMRoles.LOOSE_END);

    public static SREModifier TINY = HMLModifiers.registerModifier(new SREModifier(
            StupidExpress.id("tiny"),
            new Color(255, 166, 0).getRGB(),
            Set.of(THMiscRoles.IBUKI_SUIKA),
            null,
            false,
            false).setModifierType(ModifierType.POSITIVE)).setCanSetSpawnInfoInConfig(false);

    public static SREModifier TALL = HMLModifiers.registerModifier(new SREModifier(
            StupidExpress.id("tall"),
            new Color(0, 255, 0).getRGB(),
            Set.of(THMiscRoles.IBUKI_SUIKA),
            null,
            false,
            false).setModifierType(ModifierType.NEGATIVE)).setCanSetSpawnInfoInConfig(false);

    public static SREModifier FEATHER = HMLModifiers.registerModifier(new SREModifier(
            StupidExpress.id("feather"),
            new Color(255, 236, 161).getRGB(),
            null,
            null,
            false,
            false).setModifierType(ModifierType.POSITIVE)).setCanSetSpawnInfoInConfig(false);

    public static SREModifier MAGNATE = HMLModifiers.registerModifier(new SREModifier(
            StupidExpress.id("magnate"),
            new Color(255, 255, 0).getRGB(),
            null,
            null,
            false,
            false).setModifierType(ModifierType.POSITIVE))
            .setDefaultEnableChance(5000).setDefaultMax(2);

    /**
     * 富二代：仅平民阵营刷新（10% 概率）；开局 2 分钟后按开局人数一次性获得金币
     * （每 10 人 200 金币，10 人 200 / 20 人 400 / 30 人 600 / 40 人 800 / 50 人 1000），
     * 完成任务不会使该笔奖励增长。
     */
    public static SREModifier RICH_HEIR = HMLModifiers.registerModifier(new SREModifier(
            StupidExpress.id("rich_heir"),
            new Color(255, 179, 0).getRGB(),
            null,
            null,
            false,
            false).setModifierType(ModifierType.POSITIVE))
            .setDefaultEnableChance(1000).setDefaultMax(1)
            .setServerGameTickEvent(
                    pro.fazeclan.river.stupid_express.modifier.rich_heir.RichHeirHandler::serverTick);

    public static SREModifier TASKMASTER = HMLModifiers.registerModifier(new SREModifier(
            StupidExpress.id("taskmaster"),
            new Color(255, 51, 153).getRGB(),
            null,
            null,
            false,
            false).setModifierType(ModifierType.POSITIVE)).setCanSetSpawnInfoInConfig(false);

    public static SREModifier JEB_ = HMLModifiers.registerModifier(new SREModifier(
            StupidExpress.id("jeb_"),
            new Color(64, 224, 208).getRGB(),
            List.of(ModRoles.MORPHLING),
            null,
            false,
            false).setModifierType(ModifierType.NEGATIVE))
            .setDefaultMax(1)
            .setDefaultEnableChance(3000);

    public static SREModifier DINNERBONE = HMLModifiers.registerModifier(new SREModifier(
            StupidExpress.id("dinnerbone"),
            new Color(64, 224, 208).getRGB(),
            null,
            null,
            false,
            false).setModifierType(ModifierType.NEUTRAL))
            .setDefaultMax(1)
            .setDefaultEnableChance(4000);
    public static SREModifier ALLERGIST = HMLModifiers.registerModifier(new SREModifier(
            StupidExpress.id("allergist"),
            new Color(112, 255, 162).getRGB(),
            null,
            null,
            false,
            false).setModifierType(ModifierType.NEGATIVE))
            .setDefaultEnableChance(2000).setDefaultMax(1);

    public static SREModifier CURSED = HMLModifiers.registerModifier(new SREModifier(
            StupidExpress.id("cursed"),
            new Color(75, 0, 130).getRGB(),
            null,
            null,
            false,
            false).setModifierType(ModifierType.NEGATIVE))
            .setDefaultEnableChance(3000)
            .setDefaultEnableNeededPlayerCount(12).setDefaultMax(1);

    public static SREModifier SECRETIVE = HMLModifiers.registerModifier(new SREModifier(
            StupidExpress.id("secretive"),
            new Color(50, 50, 50).getRGB(),
            null,
            null,
            false,
            false).setModifierType(ModifierType.POSITIVE))
            .setCanSetSpawnInfoInConfig(false);

    public static SREModifier KNIGHT = HMLModifiers.registerModifier(new SREModifier(
            StupidExpress.id("knight"),
            new Color(192, 192, 192).getRGB(),
            null,
            null,
            false,
            false).setModifierType(ModifierType.POSITIVE))
            .setDefaultEnableChance(1000)
            .setDefaultEnableNeededPlayerCount(12).setDefaultMax(1);

    public static SREModifier SPLIT_PERSONALITY = HMLModifiers.registerModifier(new SREModifier(
            StupidExpress.id("split_personality"),
            new Color(138, 43, 226).getRGB(),
            null,
            null,
            false,
            true).setModifierType(ModifierType.NEUTRAL))
            .setDefaultEnableChance(600)
            .setDefaultEnableNeededPlayerCount(12)
            .setDefaultMax(1);

    // 新增修饰符：矫健（体力上限更多、恢复更快）
    public static SREModifier VIGOROUS = HMLModifiers.registerModifier(new SREModifier(
            StupidExpress.id("vigorous"),
            new Color(80, 200, 120).getRGB(),
            null,
            null,
            false,
            false).setModifierType(ModifierType.POSITIVE))
            .setDefaultEnableChance(8000).setDefaultMax(2);

    // 新增修饰符：不屈（一次性免疫被平民误杀；对杀手阵营攻击免疫）
    public static SREModifier UNYIELDING = HMLModifiers.registerModifier(new SREModifier(
            StupidExpress.id("unyielding"),
            new Color(200, 80, 80).getRGB(),
            null,
            null,
            false,
            false).setModifierType(ModifierType.POSITIVE))
            .setDefaultEnableChance(8000).setDefaultMax(2).setHidden(true);

    public static SREModifier BLACK_WHITE = HMLModifiers.registerModifier(new SREModifier(
            StupidExpress.id("black_white"),
            Color.BLACK.getRGB(),
            null,
            new HashSet<>(List.of(ModRoles.SHERIFF, TMMRoles.VIGILANTE)),
            false,
            true).setModifierType(ModifierType.ROLE_CHANGE))
            .setDefaultMax(1)
            .setDefaultEnableChance(1000)
            .setDefaultEnableNeededPlayerCount(10).setHidden(true);

    // 标记不屈的一次性免疫是否已被消耗（基于 UUID 的运行时集合）
    public static Set<UUID> UNYIELDING_IMMUNITY_USED = ConcurrentHashMap.newKeySet();

    // 新增修饰符：偏执（占位，移植外部代码以实现声音/客户端效果）
    public static SREModifier PARANOID = HMLModifiers.registerModifier(new SREModifier(
            StupidExpress.id("paranoid"),
            new Color(180, 160, 220).getRGB(),
            null,
            null,
            false,
            false).setModifierType(ModifierType.NEGATIVE))
            .setDefaultEnableChance(1000).setDefaultMax(1);

    /** 双生之子：两名同阵营玩家以半身大小叠在一起行动；任一方完成任务时同伴当前任务一并完成。 */
    public static SREModifier TWIN_CHILDREN = HMLModifiers.registerModifier(new SREModifier(
            StupidExpress.id("twin_children"),
            new Color(255, 183, 197).getRGB(),
            Set.of(THLostForestRoles.MOKOU),
            null,
            false,
            true).setModifierType(ModifierType.NEUTRAL))
            // 一次自然分配会由处理器补齐第二名玩家，因此 max=1 表示一对。
            .setDefaultEnableChance(3000).setDefaultMax(1)
            .setServerGameTickEvent(TwinChildrenHandler::serverTick)
            .setClientGameTickEvent(TwinChildrenHandler::clientTick)
            .setAddedVersion("4.4");

    public static void init() {
        // 一局最多出现 1 对双重人格
        SPLIT_PERSONALITY.setDefaultMax(1);
        // 返魂义警以旁观状态开局，与复活、配对类修饰符互斥。
        excludeReturnVigilante(REFUGEE);
        excludeReturnVigilante(LOVERS);
        excludeReturnVigilante(TWIN_CHILDREN);
        excludeReturnVigilante(SPLIT_PERSONALITY);
        // 灵界行者灵魂离体时本体是原地留下的玩家傀儡，与配对、双身体类修饰符互斥
        // （与返魂义警同一套写法：写进修饰符的 cannotBeAppliedTo，分配与换职清理共用这一份名单）。
        excludeSpiritWalker(TWIN_CHILDREN);
        excludeSpiritWalker(SPLIT_PERSONALITY);
        // 依附杀手或好人的中立职业也可获得不屈；其余延续职业数据的特殊职业仍排除。
        if (UNYIELDING.cannotBeAppliedTo == null) {
            UNYIELDING.cannotBeAppliedTo = new HashSet<>();
        }
        for (SRERole role : TMMRoles.ROLES.values()) {
            if (role != null && !role.isAutoReset()
                    && !RoleTeam.NEUTRAL_KILLER.matches(role) && !RoleTeam.NEUTRAL_INNOCENT.matches(role)) {
                UNYIELDING.cannotBeAppliedTo.add(role);
            }
        }
        SPLIT_PERSONALITY.civilianOnly = true;
        VIGOROUS.civilianOnly = true;
        // 富二代：仅平民阵营（不含警长阵营与好人方中立）刷新，10% 概率；开局 2 分钟后一次性发放金币，
        // 除这次自身奖励外，持有者不会通过任何渠道获得正向金币增长（见 RichHeirHandler#registerEvents）。
        RICH_HEIR.setCanOnlyBeAppliedToTeam(RoleTeam.CIVILIAN);
        // 双生之子：不会出现在杀手阵营身上（杀手与杀手方中立都不分配）。
        // 一次自然分配会由 TwinChildrenHandler 补齐同阵营的第二名玩家，故这里只需挡住第一名。
        TWIN_CHILDREN.setCannotAppliedToTeam(RoleTeam.KILLER, RoleTeam.NEUTRAL_KILLER);

        // 体型类修饰符互斥声明（与互斥职业同一套写法：SREModifier#addTwoWayOpposingModifier）。
        // 生成时由 SREMurderGameMode#canAssignModifierToPlayer 排除，运行时由 ModifierOpposingHelper 兜底移除，
        // TWIN_CHILDREN 与 DWARF 的互斥分别在 TwinChildrenHandler 的配对逻辑与 TraitorAndModifiers#init 中声明。
        TINY.addTwoWayOpposingModifier(TALL, TWIN_CHILDREN);
        TALL.addTwoWayOpposingModifier(TWIN_CHILDREN);

        assignModifierComponents();
        TwinChildrenHandler.init();
        pro.fazeclan.river.stupid_express.modifier.magnate.MagnatePassiveIncomeHandler.init();
        pro.fazeclan.river.stupid_express.modifier.rich_heir.RichHeirHandler.registerEvents();
        pro.fazeclan.river.stupid_express.modifier.cursed.CursedHandler.init();
        pro.fazeclan.river.stupid_express.modifier.knight.KnightHandler.init();
        pro.fazeclan.river.stupid_express.modifier.split_personality.SplitPersonalityHandler.init();
        // 初始化偏执处理器（播放周围虚假声音）
        pro.fazeclan.river.stupid_express.modifier.paranoid.ParanoidHandler.init();

        ResetPlayerEvent.EVENT.register(player -> {
            pro.fazeclan.river.stupid_express.modifier.rich_heir.RichHeirHandler
                    .resetPlayer(player.getUUID());
            InControlCCA.KEY.get(player).stopSplitPersonalityControl();
            if (player instanceof ServerPlayer sp && sp.isSpectator()) {
                sp.setCamera(sp);
            }
            var splitPersonalityComponent2 = pro.fazeclan.river.stupid_express.modifier.split_personality.cca.SplitPersonalityComponent.KEY
                    .get(player);
            splitPersonalityComponent2.init();
            SkinSplitPersonalityComponent skinSplitPersonalityComponent2 = SkinSplitPersonalityComponent.KEY
                    .get(player);
            skinSplitPersonalityComponent2.clear();
        });
        CollisionRules.cantCollide.add(p -> {
            var modifiers = WorldModifierComponent.KEY.get(p.level());
            if (modifiers.isModifier(p.getUUID(), FEATHER)) {
                return true;
            }
            return false;
        });
    }

    /** 阻止指定修饰符出现在给定职业身上，同时保留其已有的其他职业黑名单。 */
    private static void excludeRole(SREModifier modifier, SRERole role) {
        if (modifier == null || role == null) {
            return;
        }
        if (modifier.cannotBeAppliedTo == null) {
            modifier.cannotBeAppliedTo = new HashSet<>();
        }
        modifier.cannotBeAppliedTo.add(role);
    }

    /** 阻止指定修饰符出现在返魂义警身上（返魂义警以旁观状态开局，与复活、配对类修饰符互斥）。 */
    private static void excludeReturnVigilante(SREModifier modifier) {
        excludeRole(modifier, ModRoles.RETURN_VIGILANTE);
    }

    /** 阻止指定修饰符出现在灵界行者身上（灵魂离体时本体是原地留下的玩家傀儡，与配对、双身体类修饰符互斥）。 */
    private static void excludeSpiritWalker(SREModifier modifier) {
        excludeRole(modifier, ModRoles.SPIRIT_WALKER);
    }

    public static void assignModifierComponents() {
        ModifierRemoved.EVENT.register((player, modifier) -> {
            if (modifier.equals(SPLIT_PERSONALITY)) {
                InControlCCA.KEY.get(player).stopSplitPersonalityControl();
                var a = SplitPersonalityComponent.KEY.get(player);
                if (a != null) {
                    if (player instanceof ServerPlayer sp && a.isSecondPersonality()) {
                        sp.setCamera(sp);
                    }
                    a.init();
                }
                var b = SkinSplitPersonalityComponent.KEY.get(player);
                if (b != null) {
                    b.clear();
                    b.sync();
                }
            }
            // 体型缩放回滚：互斥替换（例如 TINY 顶掉 TALL）后不能残留旧的 AttributeModifier
            if (modifier.equals(TINY)) {
                player.getAttribute(Attributes.SCALE).removeModifier(TINY_MODIFIER);
            }
            if (modifier.equals(TALL)) {
                player.getAttribute(Attributes.SCALE).removeModifier(TALL_MODIFIER);
            }
        });
        /// LOVERS
        ModifierAssigned.EVENT.register(((player, modifier) -> {
            if (!modifier.equals(LOVERS)) {
                return;
            }
            if (!(player instanceof ServerPlayer lover)) {
                return;
            }

            var level = lover.serverLevel();
            // 强制分配等绕过随机分配层的路径也必须遵守职业互斥（返魂义警不能拿恋人）。
            if (!RoleUtils.isModifierApplicable(LOVERS, RoleUtils.getPlayerRole(lover))) {
                RoleUtils.removeModifier(lover, LOVERS);
                return;
            }

            // choose second lover
            ServerPlayer loverTwo = null;
            var arrs = new ArrayList<>(level.players());
            Collections.shuffle(arrs);
            WorldModifierComponent modifierCca = WorldModifierComponent.KEY.get(level);
            var loverComponentOne = LoversComponent.KEY.get(lover);
            if (!SREConfig.instance().enableNoLimitLoversInLoverMode) {
                if (loverComponentOne.isLover()) {
                    // 忽略被绑定的
                    // 已有恋人~
                    return;
                }
            }
            for (var can_i_love : arrs) {
                if (GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(can_i_love)) {
                    var can_i_love_role = RoleUtils.getPlayerRole(can_i_love);
                    // 第二人也必须满足职业互斥，例如返魂义警不能成为恋人。
                    if (!RoleUtils.isModifierApplicable(LOVERS, can_i_love_role)) {
                        continue;
                    }
                    if (!SREConfig.instance().enableNoLimitLoversInLoverMode) {
                        // 检查候选人是否已有恋人，防止重复绑定
                        var candidateLoverComp = LoversComponent.KEY.get(can_i_love);
                        if (candidateLoverComp != null && candidateLoverComp.isLover()) {
                            continue;
                        }
                        if (modifierCca.isModifier(can_i_love, SEModifiers.LOVERS)) {
                            // 忽略被绑定的
                            continue;
                        }
                    }
                    if (!lover.equals(can_i_love)) {
                        loverTwo = can_i_love;
                        break;
                    }
                }
            }
            if (loverTwo == null) {
                // 没有就不分配啦！
                RoleUtils.removeModifier(lover, modifier);
                StupidExpress.LOGGER.info("{} couldn't find it's lover, remove it's modifier.",
                        player.getScoreboardName());
                return;
            }
            // assign both lovers

            loverComponentOne.setLover(loverTwo.getUUID());
            loverComponentOne.sync();

            var loverComponentTwo = LoversComponent.KEY.get(loverTwo);

            loverComponentTwo.setLover(lover.getUUID());
            loverComponentTwo.sync();

            var worldModifierComponent = WorldModifierComponent.KEY.get(level);
            worldModifierComponent.addModifier(loverTwo.getUUID(), LOVERS); // visually show lovers on the other player
        }));
        // 转成返魂义警等不适用职业时，整对恋人都要解散。
        ModdedRoleAssigned.EVENT.register((player, role) -> {
            if (player == null || RoleUtils.isModifierApplicable(LOVERS, role)) {
                return;
            }
            if (WorldModifierComponent.KEY.get(player.serverLevel()).isModifier(player, LOVERS)) {
                removeLoversPair(player);
            }
        });
        /// SPLIT_PERSONALITY
        ModifierAssigned.EVENT.register(((player, modifier) -> {
            if (!modifier.equals(SPLIT_PERSONALITY)) {
                return;
            }
            if (!(player instanceof ServerPlayer person)) {
                return;
            }

            var existingComp = SplitPersonalityComponent.KEY.get(person);
            if (existingComp.getMainPersonality() != null) {
                return;
            }

            var level = person.serverLevel();
            var gameComponent = SREGameWorldComponent.KEY.get(level);
            var worldModifierComponent = WorldModifierComponent.KEY.get(level);

            // 选择另一个同阵营作为第二人格
            var fatherRole = gameComponent.getRole(player);
            // 强制分配等绕过随机分配层的路径也必须遵守职业互斥（返魂义警不能拿双重人格）。
            if (!RoleUtils.isModifierApplicable(SPLIT_PERSONALITY, fatherRole)) {
                RoleUtils.removeModifier(person, SPLIT_PERSONALITY);
                return;
            }
            /**
             * 0:平民,
             * 1:中立
             * 2:杀手
             * 3:偏狼中立
             */
            int fatherRoleType = 0;
            if (fatherRole != null) {
                // 阵营归类统一按「真实阵营」（RoleTeam，不看隐藏身份）
                if (RoleTeam.isInnocentCamp(fatherRole)) {
                    fatherRoleType = 0;
                } else if (RoleTeam.NEUTRAL_KILLER.matches(fatherRole)) {
                    fatherRoleType = 3;
                } else if (RoleTeam.isKillerTeamReal(fatherRole)) {
                    fatherRoleType = 2;
                } else {
                    fatherRoleType = 1;
                }
            }
            ServerPlayer secondPersonality = null;
            var arrs = new ArrayList<>(level.players());
            Collections.shuffle(arrs);
            for (var candidate : arrs) {
                if (GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(candidate)) {
                    if (!person.equals(candidate)
                            && !worldModifierComponent.isModifier(candidate, SPLIT_PERSONALITY)
                            && SplitPersonalityComponent.KEY.get(candidate).getMainPersonality() == null) {
                        if (gameComponent != null) {
                            var role = gameComponent.getRole(candidate);
                            // 第二人格也必须满足职业互斥，例如返魂义警虽是好人阵营但不能拿到双重人格。
                            if (role != null && RoleUtils.isModifierApplicable(SPLIT_PERSONALITY, role)) {
                                if (fatherRoleType == 0) {
                                    if (RoleTeam.CIVILIAN.matches(role)) {
                                        secondPersonality = candidate;
                                        break;
                                    }
                                } else if (fatherRoleType == 1) {
                                    if (RoleTeam.NEUTRAL.matches(role)
                                            && !RoleTeam.NEUTRAL_KILLER.matches(role)) {
                                        secondPersonality = candidate;
                                        break;
                                    }
                                } else if (fatherRoleType == 3) {
                                    if (RoleTeam.NEUTRAL_KILLER.matches(role)) {
                                        secondPersonality = candidate;
                                        break;
                                    }
                                } else {
                                    if (RoleTeam.isKiller(role)) {
                                        secondPersonality = candidate;
                                        break;
                                    }
                                }

                            }
                        }
                    }
                }
            }
            if (secondPersonality == null) {
                // 没有就不分配啦！
                RoleUtils.removeModifier(person, modifier);
                StupidExpress.LOGGER.info("{} couldn't find it's split personality, remove it's modifier.",
                        player.getScoreboardName());
                return;
            }
            SRERole secondOriginalRole = gameComponent.getRole(secondPersonality);
            ResourceLocation secondOriginalRoleId = secondOriginalRole != null ? secondOriginalRole.identifier() : null;

            // 先写入两个人格组件再给第二人格附加修饰符，避免重入 ModifierAssigned
            var componentOne = SplitPersonalityComponent.KEY.get(person);
            componentOne.setMainPersonality(person.getUUID());
            componentOne.setSecondPersonality(secondPersonality.getUUID());
            componentOne.setCurrentActivePerson(person.getUUID()); // 第一人格作为主体且默认掌控身体
            componentOne.setMainPersonalityChoice(SplitPersonalityComponent.ChoiceType.SACRIFICE);
            componentOne.setSecondPersonalityChoice(SplitPersonalityComponent.ChoiceType.SACRIFICE);
            componentOne.setSecondOriginalRoleId(secondOriginalRoleId);
            componentOne.sync();

            var componentTwo = SplitPersonalityComponent.KEY.get(secondPersonality);
            componentTwo.setMainPersonality(person.getUUID());
            componentTwo.setSecondPersonality(secondPersonality.getUUID());
            componentTwo.setMainPersonalityChoice(SplitPersonalityComponent.ChoiceType.SACRIFICE);
            componentTwo.setSecondPersonalityChoice(SplitPersonalityComponent.ChoiceType.SACRIFICE);
            componentTwo.setCurrentActivePerson(person.getUUID());
            componentTwo.setSecondOriginalRoleId(secondOriginalRoleId);
            componentTwo.sync();

            worldModifierComponent.addModifier(secondPersonality.getUUID(), SPLIT_PERSONALITY);

            // 合并副人格初始背包物品与金币到第一人格共用身体，防止两份资产割裂
            mergeInitialAssetsToMain(person, secondPersonality);

            // 确保第一人格保持实体主体，第二人格立即进入旁观并附着视角
            InControlCCA.KEY.get(person).stopSplitPersonalityControl();
            if (person.gameMode.getGameModeForPlayer() == GameType.SPECTATOR) {
                person.setGameMode(GameType.ADVENTURE);
            }
            person.setCamera(person);

            secondPersonality.stopRiding();
            secondPersonality.setGameMode(GameType.SPECTATOR);
            secondPersonality.teleportTo(level, person.getX(), person.getY(), person.getZ(),
                    person.getYRot(), person.getXRot());
            secondPersonality.setCamera(person);

            // 不再伪装第二人格皮肤（合体期间第二人格始终为旁观态，仅主体玩家显形）
            SkinSplitPersonalityComponent.KEY.get(secondPersonality).clear();
            SkinSplitPersonalityComponent.KEY.get(secondPersonality).sync();

            // 立即将主人格身体核心组件与完整背包/冷却同步给第二人格客户端
            SREPlayerShopComponent.KEY.syncWith(secondPersonality, person.asComponentProvider());
            SREPlayerMoodComponent.KEY.syncWith(secondPersonality, person.asComponentProvider());
            SREPlayerTaskComponent.KEY.syncWith(secondPersonality, person.asComponentProvider());
            SREPlayerMinigameTaskComponent.KEY.syncWith(secondPersonality, person.asComponentProvider());
            SREAbilityPlayerComponent.KEY.syncWith(secondPersonality, person.asComponentProvider());
            DynamicShopComponent.KEY.syncWith(secondPersonality, person.asComponentProvider());
            SRERoleDataPlayerComponent.KEY.get(person).syncFullToPartner(secondPersonality);
            componentOne.sendInventoryAndCooldownsToSecond(person, secondPersonality, true);
        }));

        /// TINY & TALL & FEATHER & ALLERGIST & CURSED & SECRETIVE & KNIGHT &
        /// SPLIT_PERSONALITY TINY & FEATHER & ALLERGIST & CURSED & SECRETIVE & KNIGHT &
        ModifierAssigned.EVENT.register(((player, modifier) -> {
            // TINY / TALL / DWARF / TWIN_CHILDREN 之间的互斥由 ModifierOpposingHelper 统一处理
            // （声明见 SEModifiers#init 与 TraitorAndModifiers#init），这里只负责应用自己的缩放
            if (modifier.equals(TINY)) {
                player.getAttribute(Attributes.SCALE).removeModifier(TINY_MODIFIER);
                player.getAttribute(Attributes.SCALE).addPermanentModifier(TINY_MODIFIER);
            }
            if (modifier.equals(TALL)) {
                player.getAttribute(Attributes.SCALE).removeModifier(TALL_MODIFIER);
                player.getAttribute(Attributes.SCALE).addPermanentModifier(TALL_MODIFIER);
            }

            if (modifier.equals(VIGOROUS)) {
                if (player instanceof ServerPlayer sp) {
                    // 给玩家长期的体力提升/恢复效果（通过已有 ModEffects）
                    sp.addEffect(new MobEffectInstance(ModEffects.STAMINA_BOOST, 10000000, 0, false, false, false));
                    sp.addEffect(new MobEffectInstance(ModEffects.STAMINA_RECOVERY, 10000000, 0, false, false, false));
                }
            }
            if (modifier.equals(UNYIELDING)) {
                // 分配时重置一次性免疫标记（允许新一轮免疫）
                UNYIELDING_IMMUNITY_USED.remove(player.getUUID());
                // 如果玩家当前为中立阵营，则给予二级体力提升效果
                if (player instanceof ServerPlayer sp) {
                    var gameComponent = SREGameWorldComponent.KEY.get(sp.serverLevel());
                    if (gameComponent != null) {
                        var role = gameComponent.getRole(player);
                        if (RoleTeam.NEUTRAL.matches(role)) {
                            sp.addEffect(
                                    new MobEffectInstance(ModEffects.STAMINA_BOOST, 10000000, 1, false, false, false));
                        }
                    }
                }
            }

        }));
        GameInitializeEvent.EVENT.register((level, gameWorldComponent, readyPlayerList) -> {
            // Reset refugee component
            var refugeeC = RefugeeComponent.KEY.get(level);
            if (refugeeC != null) {
                refugeeC.reset();
            }
            UNYIELDING_IMMUNITY_USED.clear();

        });
        OnGameEnd.EVENT.register((level, gameWorldComponent) -> {

            // Reset refugee component
            var refugeeC = RefugeeComponent.KEY.get(level);
            if (refugeeC != null) {
                refugeeC.reset();
            }
            UNYIELDING_IMMUNITY_USED.clear();

        });
        ResetPlayerEvent.EVENT.register(player -> {

            // Reset lovers component
            var component = LoversComponent.KEY.get(player);
            component.reset();
            component.sync();
            // Reset split personality component
            var splitPersonalityComponent = pro.fazeclan.river.stupid_express.modifier.split_personality.cca.SplitPersonalityComponent.KEY
                    .get(player);
            // 清理库存数据
            splitPersonalityComponent.init();
            SkinSplitPersonalityComponent skinSplitPersonalityComponent = SkinSplitPersonalityComponent.KEY.get(player);
            skinSplitPersonalityComponent.clear();
            splitPersonalityComponent.sync();
        });

    }

    /** 合体开局时将第二人格初始物品与金币合并到第一人格身体中。 */
    private static void mergeInitialAssetsToMain(ServerPlayer mainPlayer, ServerPlayer secondPlayer) {
        var mainInv = mainPlayer.getInventory();
        var secondInv = secondPlayer.getInventory();

        for (int i = 0; i < secondInv.items.size(); i++) {
            mergeSingleInitialStack(mainInv, secondInv.items.get(i));
        }
        for (int i = 0; i < secondInv.armor.size(); i++) {
            ItemStack armor = secondInv.armor.get(i);
            if (!armor.isEmpty() && mainInv.armor.get(i).isEmpty()) {
                mainInv.armor.set(i, armor.copy());
            } else {
                mergeSingleInitialStack(mainInv, armor);
            }
        }
        for (int i = 0; i < secondInv.offhand.size(); i++) {
            ItemStack off = secondInv.offhand.get(i);
            if (!off.isEmpty() && mainInv.offhand.get(i).isEmpty()) {
                mainInv.offhand.set(i, off.copy());
            } else {
                mergeSingleInitialStack(mainInv, off);
            }
        }
        secondInv.clearContent();
        mainPlayer.inventoryMenu.broadcastChanges();
        secondPlayer.inventoryMenu.broadcastChanges();

        var secondShop = SREPlayerShopComponent.KEY.get(secondPlayer);
        if (secondShop != null && secondShop.balance > 0) {
            var mainShop = SREPlayerShopComponent.KEY.get(mainPlayer);
            if (mainShop != null) {
                mainShop.addToBalance(secondShop.balance);
            }
            secondShop.setBalance(0);
        }
    }

    private static void mergeSingleInitialStack(net.minecraft.world.entity.player.Inventory mainInv, ItemStack raw) {
        if (raw == null || raw.isEmpty()) {
            return;
        }
        ItemStack stack = raw.copy();
        if (stack.getMaxStackSize() == 1) {
            for (int i = 0; i < mainInv.getContainerSize(); i++) {
                if (ItemStack.isSameItemSameComponents(mainInv.getItem(i), stack)) {
                    return;
                }
            }
        }
        if (mainInv.add(stack) || stack.isEmpty()) {
            return;
        }
        for (int i = 9; i < 36; i++) {
            if (mainInv.getItem(i).isEmpty()) {
                mainInv.setItem(i, stack);
                return;
            }
        }
        for (int i = 0; i < 9; i++) {
            if (mainInv.getItem(i).isEmpty()) {
                mainInv.setItem(i, stack);
                return;
            }
        }
    }

    /** 解散整对恋人；先记下对方再移除，避免绑定清空后取不到 UUID。 */
    private static void removeLoversPair(ServerPlayer player) {
        var component = LoversComponent.KEY.get(player);
        UUID otherUuid = component == null ? null : component.getLover();
        RoleUtils.removeModifier(player, LOVERS);
        if (component != null) {
            component.reset();
        }
        if (otherUuid == null || player.getServer() == null) {
            return;
        }
        ServerPlayer other = player.getServer().getPlayerList().getPlayer(otherUuid);
        if (other == null || !WorldModifierComponent.KEY.get(other.serverLevel()).isModifier(other, LOVERS)) {
            return;
        }
        RoleUtils.removeModifier(other, LOVERS);
        var otherComponent = LoversComponent.KEY.get(other);
        if (otherComponent != null) {
            otherComponent.reset();
        }
    }

    static {
        LOVERS.setAddedVersion("2.x");
        REFUGEE.setAddedVersion("3.1");
        TINY.setAddedVersion("3.1");
        TALL.setAddedVersion("3.1");
        FEATHER.setAddedVersion("3.1");
        MAGNATE.setAddedVersion("3.1");
        RICH_HEIR.setAddedVersion("4.5");
        TASKMASTER.setAddedVersion("3.1");
        JEB_.setAddedVersion("4.0");
        DINNERBONE.setAddedVersion("4.4");
        ALLERGIST.setAddedVersion("3.1");
        CURSED.setAddedVersion("3.1");
        SECRETIVE.setAddedVersion("3.1");
        KNIGHT.setAddedVersion("3.1");
        SPLIT_PERSONALITY.setAddedVersion("3.1");
        VIGOROUS.setAddedVersion("4.1");
        UNYIELDING.setAddedVersion("4.1");
        BLACK_WHITE.setAddedVersion("4.1");
        PARANOID.setAddedVersion("4.1");
    }
}
