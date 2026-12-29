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

package org.agmas.noellesroles.game.roles.neutral.leader;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.api.replay.GameReplayUtils;
import io.wifi.starrailexpress.cca.SREArmorPlayerComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMItems;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import org.agmas.noellesroles.game.modifier.NRModifiers;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.content.item.FilmItem;
import org.agmas.noellesroles.game.roles.neutral.agent47.Agent47Role;
import org.agmas.noellesroles.game.roles.neutral.director.DirectorOpeningManager;
import org.agmas.noellesroles.game.roles.neutral.director.DirectorRole;
import org.agmas.noellesroles.game.roles.neutral.director.DirectorWeaponType;
import org.agmas.noellesroles.role_data.neutral.CandleBearerRoleData;
import org.agmas.noellesroles.api.visual.SouthernCockroachVisualState;
import org.agmas.noellesroles.role_data.neutral.CockroachRoleData;
import org.agmas.noellesroles.role_data.neutral.CuckooRoleData;
import org.agmas.noellesroles.game.roles.neutral.eagle.EagleRole;
import org.agmas.noellesroles.role_data.neutral.DaywalkerRoleData;
import org.agmas.noellesroles.role_data.neutral.GodfatherRoleData;
import org.agmas.noellesroles.role_data.neutral.InvestorRoleData;
import org.agmas.noellesroles.role_data.neutral.MercenaryRoleData;
import org.agmas.noellesroles.role_data.neutral.MonokumaRoleData;
import org.agmas.noellesroles.role_data.neutral.NianShouRoleData;
import org.agmas.noellesroles.game.roles.neutral.lender.LenderRoleHandler;
import org.agmas.noellesroles.game.fake_steve.FakeSteveDirector;
import org.agmas.noellesroles.game.roles.neutral.panda.PandaState;
import org.agmas.noellesroles.game.roles.special.variant_loose_end.VariantLooseEndRole;
import org.agmas.noellesroles.role_data.neutral.PelicanRoleData;
import org.agmas.noellesroles.role_data.neutral.RavenRoleData;
import org.agmas.noellesroles.role_data.neutral.ReasonerRoleData;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.packet.BroadcastMessageS2CPacket;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role.ModMeetingRoles;
import org.agmas.noellesroles.role.touhou.THMountainRoles;
import org.agmas.noellesroles.role.touhou.THHumanVillageRoles;
import org.agmas.noellesroles.role_data.neutral.LeaderRoleData;
import org.agmas.noellesroles.role_data.neutral.AnatmanRoleData;
import org.agmas.noellesroles.role_data.neutral.AsatyaRoleData;
import org.agmas.noellesroles.role.bouns.roles.BeeFamilyRole;
import org.agmas.noellesroles.handler.utils.BeeFamilyManager;
import org.agmas.noellesroles.utils.MoneyUtils;
import org.agmas.noellesroles.utils.RoleUtils;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * 领袖（Leader）追随者效果统一处理文件。
 *
 * <p>所有「追随者效果」集中在此处按目标职业分发，逻辑不分散到各职业文件中。
 * 追随者效果在成为追随者时触发一次；持续类效果（如永久速度、永久夜视）在释放时
 * 直接施加无限时长效果，由 {@link #serverTick(ServerPlayer)} 兜底维持。</p>
 *
 * <p>特殊的持续联动（阿蒙代死、小偷/赌徒死亡时领袖陪葬、初学者联动、雇佣兵解锁、
 * 记录员免疫等）在 {@link LeaderEventHandler} 中通过事件处理。</p>
 */
public final class LeaderFollowerEffects {

    private LeaderFollowerEffects() {
    }

    /** 雇佣兵「帮助任意一方结束游戏」解锁状态 */
    private static final Set<UUID> MERCENARY_HELP_UNLOCKED = new HashSet<>();

    /** 失忆患者被领袖转型为杀手后获得的金币数 */
    private static final int AMNESIAC_KILLER_COINS = 130;

    /** 追随者放贷人立即获得的金币数 */
    private static final int LENDER_FOLLOWER_COINS = 300;

    /** 追随者逐日者立即获得的金币数 */
    private static final int DAYWALKER_FOLLOWER_COINS = 50;

    /** 追随者南方大蟑螂立即获得的金币数 */
    private static final int COCKROACH_FOLLOWER_COINS = 50;

    /** 森近霖之助 / 河城荷取（金币依附角色） */
    public static boolean isCoinDependentRole(SRERole role) {
        return role != null && (role.identifier().equals(THHumanVillageRoles.RINNOSUKE.identifier())
                || role.identifier().equals(THMountainRoles.NITORI_ID));
    }

    /** 该玩家是否已被领袖招募为追随者（通过其领袖的 RoleData 查询） */
    public static boolean isFollowerOfLeader(ServerPlayer player) {
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(player.level());
        if (!game.isRunning()) {
            return false;
        }
        for (ServerPlayer p : player.serverLevel().getServer().getPlayerList().getPlayers()) {
            LeaderRoleData data = RoleData.getNullable(LeaderRoleData.class, p);
            if (data != null && data.isFollower(player.getUUID())) {
                return true;
            }
        }
        return false;
    }

    /** 获取玩家所属的领袖（若无返回 null） */
    @Nullable
    public static ServerPlayer getLeaderOf(ServerPlayer player) {
        for (ServerPlayer p : player.serverLevel().getServer().getPlayerList().getPlayers()) {
            LeaderRoleData data = RoleData.getNullable(LeaderRoleData.class, p);
            if (data != null && data.isFollower(player.getUUID())) {
                return p;
            }
        }
        return null;
    }

    /** 雇佣兵是否已解锁「帮助任意一方结束游戏」 */
    public static boolean isMercenaryHelpUnlocked(ServerPlayer mercenary) {
        return MERCENARY_HELP_UNLOCKED.contains(mercenary.getUUID());
    }

    /**
     * 每局开始时清理「雇佣兵已解锁帮助任意一方」标记。
     *
     * <p>该标记是静态集合，不会随对局重置；行为判定另有 {@link #isFollowerOfLeader} 兜底，
     * 但不清仍会让旧 UUID 一直残留并参与判定。</p>
     */
    public static void resetMercenaryUnlock() {
        MERCENARY_HELP_UNLOCKED.clear();
    }

    /**
     * 追随者雇佣兵解锁「帮助任意一方」后，场上（除雇佣兵与领袖外）≤4 人时可击杀除领袖外的任何人。
     */
    public static boolean mercenaryCanKillAnyone(ServerPlayer mercenary, net.minecraft.world.entity.player.Player target) {
        if (!MERCENARY_HELP_UNLOCKED.contains(mercenary.getUUID())
                || !isFollowerOfLeader(mercenary)) {
            return false;
        }
        ServerPlayer leader = getLeaderOf(mercenary);
        if (leader != null && target.getUUID().equals(leader.getUUID())) {
            return false;
        }
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(mercenary.level());
        return (game.getPlayerCount() - 2) <= 4;
    }

    /**
     * 释放技能：对目标职业施加追随者效果。
     *
     * @param leader   领袖
     * @param follower 目标（已成为追随者）
     */
    public static void applyEffect(ServerPlayer leader, ServerPlayer follower) {
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(leader.level());
        SRERole followerRole = game.getRole(follower);
        if (followerRole == null) {
            return;
        }
        String path = followerRole.identifier().getPath();

        // 禁止释放（不应走到这里，仅防御）
        if (path.equals("loose_end") || VariantLooseEndRole.isVariant(followerRole)
                || path.equals("leader") || path.equals("lead_actor")) {
            return;
        }

        switch (path) {
            case "bee_queen" -> applyBeeQueen(leader, follower);
            case "dummy_bird" -> applyDummyBird(leader, follower);
            case "amon" -> applyAmon(leader, follower);
            case "candlebearer" -> applyCandleBearer(leader, follower);
            case "cuckoo" -> applyCuckoo(leader, follower);
            case "gambler" -> applyGambler(leader, follower);
            case "raven" -> applyRaven(leader, follower);
            case "mercenary" -> applyMercenary(leader, follower);
            case "monokuma" -> applyMonokuma(leader, follower);
            case "wayfarer" -> applyWayfarer(leader, follower);
            case "recorder" -> applyRecorder(leader, follower);
            case "godfather" -> applyGodfather(leader, follower);
            case "nianshou" -> applyNianShou(leader, follower);
            case "doomed_sinner" -> applyDoomedSinner(leader, follower);
            case "reasoner" -> applyReasoner(leader, follower);
            case "thief" -> applyThief(leader, follower);
            case "pelican" -> applyPelican(leader, follower);
            case "initiate" -> applyInitiate(leader, follower);
            case "amnesiac" -> applyAmnesiac(leader, follower);
            case "arsonist" -> applyArsonist(leader, follower);
            case "morichika_rinnosuke", "kawashiro_nitori" -> applyCoinDependent(leader, follower);
            case "furandoru" -> applyFurandoru(leader, follower);
            case "lin_family" -> applyLinFamily(leader, follower);
            case "saigyouji_yuyuko" -> applySaigyoujiYuyuko(leader, follower);
            case "rabbit_wansui" -> applyRabbitWansui(leader, follower);
            case "licensed_villain" -> applyLicensedVillain(leader, follower);
            case "anatman", "asatya" -> applyAnatmanAsatya(leader, follower);
            case "lender" -> applyLender(leader, follower);
            case "investor" -> applyInvestor(leader, follower);
            case "eagle" -> applyEagle(leader, follower);
            case "daywalker" -> applyDaywalker(leader, follower);

            case "rival_blades" -> applyRivalBlades(leader, follower);
            case "director" -> applyDirector(leader, follower);
            case "southern_cockroach" -> applySouthernCockroach(leader, follower);
            case "agent47" -> applyAgent47(leader, follower);
            default -> applyGeneric(leader, follower);
        }
    }

    /**
     * 蜂后：领袖对蜂后释放技能后：
     * - 场上所有蜜蜂家族职业释放技能后，中毒致死时间减半（全局标记）；
     * - 蜂后立即获得 200 金币；
     * - 领袖获得一把刀。
     */
    private static void applyBeeQueen(ServerPlayer leader, ServerPlayer follower) {
        // 全局效果：所有蜜蜂家族中毒致死时间减半
        BeeFamilyManager.setQueenLeaderBonus(true);

        // 蜂后立即获得 200 金币
        SREPlayerShopComponent.KEY.get(follower).addToBalance(200);

        // 领袖获得一把刀
        giveItem(leader, TMMItems.KNIFE.getDefaultInstance());

        follower.sendSystemMessage(
                Component.translatable("message.noellesroles.leader.bee_queen_bonus_follower"));
        leader.sendSystemMessage(
                Component.translatable("message.noellesroles.leader.bee_queen_bonus"));
    }

    // ==================== 具体效果 ====================

    /** 对立双刃：仅被点名的追随者 +1 层护盾与永久速度1；领袖获得一把刀和永久速度1 */
    private static void applyRivalBlades(ServerPlayer leader, ServerPlayer follower) {
        SREArmorPlayerComponent.KEY.get(follower).addArmor();
        permanentEffect(follower, MobEffects.MOVEMENT_SPEED, 0);
        giveItem(leader, TMMItems.KNIFE.getDefaultInstance());
        permanentEffect(leader, MobEffects.MOVEMENT_SPEED, 0);
    }

    /** 呆呆鸟：领袖投票权重 ×2.5、领袖得刀；追随者呆呆鸟 +1 层护盾 */
    private static void applyDummyBird(ServerPlayer leader, ServerPlayer follower) {
        if (followerRoleIs(follower, ModMeetingRoles.DUMMY_BIRD_ID)) {
            SREArmorPlayerComponent.KEY.get(follower).addArmor();
        }
        giveItem(leader, TMMItems.KNIFE.getDefaultInstance());
        // 投票权重 ×2.5（仅会议模式生效）
        net.exmo.sre.meeting.MeetingManager.setVoteWeight(leader,
                (int) Math.round(net.exmo.sre.meeting.MeetingManager.getVoteWeight(leader) * 2.5));
    }

    /** 阿蒙：无即时物品，代死逻辑在 LeaderEventHandler 处理 */
    private static void applyAmon(ServerPlayer leader, ServerPlayer follower) {
        // 无即时效果；死亡代替由 LeaderEventHandler 监听
    }

    /** 秉烛人：+1 隐身次数、永久速度1；领袖得刀 */
    private static void applyCandleBearer(ServerPlayer leader, ServerPlayer follower) {
        CandleBearerRoleData comp = RoleData.getNullable(CandleBearerRoleData.class, follower);
        if (comp != null) {
            comp.invisibilityCharges++;
            comp.sync();
        }
        permanentEffect(follower, MobEffects.MOVEMENT_SPEED, 0);
        giveItem(leader, TMMItems.KNIFE.getDefaultInstance());
    }

    /** 布谷鸟：撬棍；下一颗蛋隐身 */
    private static void applyCuckoo(ServerPlayer leader, ServerPlayer follower) {
        giveItem(follower, TMMItems.CROWBAR.getDefaultInstance());
        // 下一颗蛋隐身：标记记在布谷鸟自己的职业数据上，随职业数据生命周期管理
        CuckooRoleData comp = RoleData.getNullable(CuckooRoleData.class, follower);
        if (comp != null) {
            comp.markNextEggInvisible();
        }
    }

    /** 赌徒：独立胜利 1%→2%、死亡必变杀手/警长（49/49/2）、领袖一次性手枪 */
    private static void applyGambler(ServerPlayer leader, ServerPlayer follower) {
        giveItem(leader, ModItems.ONCE_REVOLVER.getDefaultInstance());
        // 转职/死亡概率见 GamblerHandler（追随者赌徒 49/49/2）、转职联动见 LeaderEventHandler
    }

    /** 渡鸦：+1 充能、永久速度1；领袖假刀假枪 */
    private static void applyRaven(ServerPlayer leader, ServerPlayer follower) {
        RavenRoleData comp = RoleData.getNullable(RavenRoleData.class, follower);
        if (comp != null) {
            comp.charges = Math.min(RavenRoleData.MAX_CHARGES, comp.charges + 1);
            comp.sync();
        }
        permanentEffect(follower, MobEffects.MOVEMENT_SPEED, 0);
        giveItem(leader, ModItems.FAKE_KNIFE.getDefaultInstance());
        giveItem(leader, ModItems.FAKE_REVOLVER.getDefaultInstance());
        // 狩猎期额外一次性手枪：LeaderEventHandler 中在渡鸦进入狩猎时发放
        LeaderEventHandler.markRavenHuntGun(follower.getUUID());
    }

    /** 雇佣兵：领袖不可成为通缉目标+从契约消失；≤4人时解锁帮助任意一方；全服广播 */
    private static void applyMercenary(ServerPlayer leader, ServerPlayer follower) {
        MercenaryRoleData comp = RoleData.getNullable(MercenaryRoleData.class, follower);
        if (comp == null) {
            return;
        }
        if (comp.contractTargetUuid != null && comp.contractTargetUuid.equals(leader.getUUID())) {
            comp.contractTargetUuid = null;
            comp.contractTargetName = "";
            comp.contractActive = false;
        }
        if (comp.forcedTargetUuid != null && comp.forcedTargetUuid.equals(leader.getUUID())) {
            comp.forcedTargetUuid = null;
            comp.forcedTargetName = "";
        }
        if (comp.employerUuid != null && comp.employerUuid.equals(leader.getUUID())) {
            comp.employerUuid = null;
            comp.employerName = "";
        }
        comp.sync();
        MERCENARY_HELP_UNLOCKED.add(follower.getUUID());
        // 全服广播
        Component message = Component.translatable("message.noellesroles.leader.mercenary_unlocked");
        BroadcastMessageS2CPacket packet = new BroadcastMessageS2CPacket(message);
        for (ServerPlayer p : leader.serverLevel().getServer().getPlayerList().getPlayers()) {
            ServerPlayNetworking.send(p, packet);
        }
    }

    /** 黑白：领袖变熊猫形态（含药水效果）；黑白获胜时领袖获胜（didPlayerWin） */
    private static void applyMonokuma(ServerPlayer leader, ServerPlayer follower) {
        PandaState.setPanda(leader, true);
        MonokumaRoleData monokuma = RoleData.getNullable(MonokumaRoleData.class, follower);
        if (monokuma != null) {
            monokuma.phase = 3;
            monokuma.sync();
        }
        // 与黑白熊猫形态一致，没有无敌：+ 隐身（隐藏气泡）
        permanentEffect(leader, MobEffects.INVISIBILITY, 0);
        // 清除领袖背包中所有武器/道具（与黑白一致）
        for (int i = 0; i < leader.getInventory().getContainerSize(); i++) {
            leader.getInventory().setItem(i, net.minecraft.world.item.ItemStack.EMPTY);
        }
        // 熊猫领袖金币光环（见 LeaderEventHandler.serverTick）
        LeaderEventHandler.markPandaLeader(leader.getUUID());
    }

    /** 红尘客：追随者 +1 限时 20 秒护盾；领袖一次性手枪 */
    private static void applyWayfarer(ServerPlayer leader, ServerPlayer follower) {
        SREArmorPlayerComponent.KEY.get(follower).addTimedArmor(1, 20 * 20, true);
        giveItem(leader, ModItems.ONCE_REVOLVER.getDefaultInstance());
    }

    /** 记录员：免疫记录错误死 + 开锁器；领袖开锁器 */
    private static void applyRecorder(ServerPlayer leader, ServerPlayer follower) {
        giveItem(follower, TMMItems.LOCKPICK.getDefaultInstance());
        giveItem(leader, TMMItems.LOCKPICK.getDefaultInstance());
        permanentEffect(follower, MobEffects.MOVEMENT_SPEED, 0);
    }

    /** 教父：追随者一次性手枪、领袖制式左轮；领袖家族色；互不可伤 */
    private static void applyGodfather(ServerPlayer leader, ServerPlayer follower) {
        giveItem(follower, ModItems.ONCE_REVOLVER.getDefaultInstance());
        giveItem(leader, TMMItems.STANDARD_REVOLVER.getDefaultInstance());
        // 加入家族成员（家族透视显示家族色 + 互不可伤）
        GodfatherRoleData comp = RoleData.getNullable(GodfatherRoleData.class, follower);
        if (comp != null) {
            comp.familyMembers.add(leader.getUUID());
            comp.sync();
        }
        // 领袖此刻起算 mafia 家族成员：isMafiaTeam() 生效、教父独立胜利能把领袖计入人数
        org.agmas.noellesroles.game.roles.neutral.mafia.MafiaManager
                .markLeaderAsGodfatherFamilyMember(leader, follower);
    }

    /** 年兽：追随者 +1 护盾试剂、永久夜视 */
    private static void applyNianShou(ServerPlayer leader, ServerPlayer follower) {
        RoleData.getOptional(NianShouRoleData.class, follower)
                .ifPresent(NianShouRoleData::addRedPacket);
        permanentEffect(follower, MobEffects.NIGHT_VISION, 0);
    }

    /** 宿命的罪人：随机死因立即死；领袖刀+一次性手枪，只能伤害罪人 */
    private static void applyDoomedSinner(ServerPlayer leader, ServerPlayer follower) {
        giveItem(leader, TMMItems.KNIFE.getDefaultInstance());
        giveItem(leader, ModItems.ONCE_REVOLVER.getDefaultInstance());
        LeaderEventHandler.markOnlyTargetKill(leader.getUUID(), follower.getUUID());
        // 随机死因立即死亡（交由 LeaderEventHandler 下一 tick 执行，避免死亡事件递归）
        LeaderEventHandler.scheduleDoomedSinnerKill(follower);
    }

    /** 推理师：立即获得罗盘（视作已拥有，不再重复发放），并解决一条随机问题 */
    private static void applyReasoner(ServerPlayer leader, ServerPlayer follower) {
        ReasonerRoleData comp = RoleData.getNullable(ReasonerRoleData.class, follower);
        if (comp != null) {
            comp.forceGiveCompassAndSolveOne();
        }
    }

    /** 小偷：开锁器、领袖制式左轮；领袖每杀 1 人给小偷 100 金币；小偷死→领袖 GUN_SHOT 死 */
    private static void applyThief(ServerPlayer leader, ServerPlayer follower) {
        giveItem(follower, TMMItems.LOCKPICK.getDefaultInstance());
        giveItem(leader, TMMItems.STANDARD_REVOLVER.getDefaultInstance());
        // 击杀金币 / 小偷死亡联动见 LeaderEventHandler
    }

    /** 鹈鹕：技能 40% 不进入冷却；游戏 <2 分钟全服发光至结束 */
    private static void applyPelican(ServerPlayer leader, ServerPlayer follower) {
        // 40% 不冷却 + 全服发光见 LeaderEventHandler
        PelicanRoleData comp = RoleData.getNullable(PelicanRoleData.class, follower);
        if (comp != null) {
            comp.sync();
        }
    }

    /** 初学者：其它初学者也自动成为追随者（由技能释放逻辑处理）；不再考核失败死；转型→领袖死；领袖得刀 */
    private static void applyInitiate(ServerPlayer leader, ServerPlayer follower) {
        giveItem(leader, TMMItems.KNIFE.getDefaultInstance());
        // 其它联动逻辑见 LeaderEventHandler / 技能释放处（其它初学者加入追随者）
    }

    /** 失忆患者：随机变成一名杀手（berandomedbyotherroles 职业除外）并获得 130 金币；领袖得刀；领袖随杀手获胜 */
    private static void applyAmnesiac(ServerPlayer leader, ServerPlayer follower) {
        ArrayList<SRERole> killerRoles = new ArrayList<>(Noellesroles.getEnableKillerRoles());
        if (killerRoles.isEmpty()) {
            killerRoles.add(TMMRoles.KILLER);
        }
        Collections.shuffle(killerRoles);
        RoleUtils.changeRole(follower, killerRoles.getFirst());
        RoleUtils.sendWelcomeAnnouncement(follower);
        // 转型为杀手后获得 130 金币
        MoneyUtils.addToBalance(follower, AMNESIAC_KILLER_COINS);
        follower.displayClientMessage(
                Component.translatable("message.noellesroles.leader.amnesiac_coins", AMNESIAC_KILLER_COINS),
                true);
        giveItem(leader, TMMItems.KNIFE.getDefaultInstance());
    }

    private static final int ARSONIST_COINS = 100;

    /** 纵火犯：追随者立即获得100金币；领袖获得100金币与一把火枪。 */
    private static void applyArsonist(ServerPlayer leader, ServerPlayer follower) {
        MoneyUtils.addToBalance(follower, ARSONIST_COINS);
        MoneyUtils.addToBalance(leader, ARSONIST_COINS);
        giveItem(leader, pro.fazeclan.river.stupid_express.constants.SEItems.FIRE_GUN.getDefaultInstance());
    }

    /** 森近霖之助 / 河城荷取：金币依附（无即时效果，didPlayerWin 判定） */
    private static void applyCoinDependent(ServerPlayer leader, ServerPlayer follower) {
        // 无即时效果
    }

    /** 芙兰朵露：追随者制式左轮、领袖得刀 */
    private static void applyFurandoru(ServerPlayer leader, ServerPlayer follower) {
        giveItem(follower, TMMItems.STANDARD_REVOLVER.getDefaultInstance());
        giveItem(leader, TMMItems.KNIFE.getDefaultInstance());
    }

    /** 林家子弟：追随者获得 3 本存折（存折堆叠数为 1，逐本发放），领袖获得一层护盾 */
    private static void applyLinFamily(ServerPlayer leader, ServerPlayer follower) {
        for (int i = 0; i < 3; i++) {
            ItemStack passbook = ModItems.PASSBOOK.getDefaultInstance();
            if (!RoleUtils.insertStackInFreeSlot(follower, passbook)) {
                spawnAtFeet(follower, passbook);
            }
        }
        SREArmorPlayerComponent.KEY.get(leader).addArmor();
        follower.displayClientMessage(
                Component.translatable("message.noellesroles.leader.lin_family_passbook"), true);
        leader.displayClientMessage(
                Component.translatable("message.noellesroles.leader.lin_family_shield"), true);
    }

    // 追随者：西行寺幽幽子
    private static void applySaigyoujiYuyuko(ServerPlayer leader, ServerPlayer follower) {
        // 追随者获得永久夜视与速度 I（无图标、无粒子）
        permanentEffect(follower, MobEffects.NIGHT_VISION, 0);
        permanentEffect(follower, MobEffects.MOVEMENT_SPEED, 0);
        // 领袖获得一把刀
        giveItem(leader, TMMItems.KNIFE.getDefaultInstance());
    }

    // 追随者：兔兔万岁
    private static void applyRabbitWansui(ServerPlayer leader, ServerPlayer follower) {
        // 追随者立即获得 500 金币
        SREPlayerShopComponent.KEY.get(follower).addToBalance(500);
        // 领袖获得 rabbit_shape 修饰符
        RoleUtils.addModifier(leader, NRModifiers.RABBIT_SHAPE);
    }

    // 追随者：黑警
    private static void applyLicensedVillain(ServerPlayer leader, ServerPlayer follower) {
        // 追随者立即获得撬棍与 50 金币
        SREPlayerShopComponent.KEY.get(follower).addToBalance(50);
        giveItem(follower, TMMItems.CROWBAR.getDefaultInstance());
        // 领袖获得制式手枪
        giveItem(leader, TMMItems.STANDARD_REVOLVER.getDefaultInstance());
    }

    /**
     * 追随者：无我 / 无妄（领袖对其中一人释放技能时，两人都会成为追随者并分别触发本效果）。
     * <ul>
     * <li>追随者无我：获得一层护盾</li>
     * <li>追随者无妄：获得一把刀</li>
     * <li>领袖奖励（开锁器+撬棍）在 {@link #tryRecruit} 的无我/无妄联动处只发放一次</li>
     * </ul>
     */
    private static void applyAnatmanAsatya(ServerPlayer leader, ServerPlayer follower) {
        String path = SREGameWorldComponent.KEY.get(follower.level()).getRole(follower).identifier().getPath();
        if (path.equals("anatman")) {
            // 追随者无我获得一层护盾
            SREArmorPlayerComponent.KEY.get(follower).addArmor(1);
            follower.displayClientMessage(
                    Component.translatable("message.noellesroles.leader.anatman_shield"), false);
        } else if (path.equals("asatya")) {
            // 追随者无妄获得一把刀
            giveItem(follower, TMMItems.KNIFE.getDefaultInstance());
            follower.displayClientMessage(
                    Component.translatable("message.noellesroles.leader.asatya_knife"), false);
        }
    }

    /**
     * 追随者：放贷人
     * <ul>
     * <li>追随者放贷人立即获得 {@value #LENDER_FOLLOWER_COINS} 金币</li>
     * <li>追随者放贷人的可借贷上限提升至 {@value LenderRoleHandler#FOLLOWER_MAX_PRINCIPAL} 金币</li>
     * <li>领袖获得一个护盾试剂</li>
     * </ul>
     */
    private static void applyLender(ServerPlayer leader, ServerPlayer follower) {
        SREPlayerShopComponent.KEY.get(follower).addToBalance(LENDER_FOLLOWER_COINS);
        giveItem(leader, TMMItems.DEFENSE_VIAL.getDefaultInstance());
        follower.displayClientMessage(
                Component.translatable("message.noellesroles.leader.lender_bonus_follower",
                        LENDER_FOLLOWER_COINS, LenderRoleHandler.FOLLOWER_MAX_PRINCIPAL), false);
        leader.displayClientMessage(
                Component.translatable("message.noellesroles.leader.lender_bonus"), false);
    }

    /** 追随者：投资人——放宽股票上限，领袖共享商店与投掷权限由角色判定自动生效。 */
    private static void applyInvestor(ServerPlayer leader, ServerPlayer follower) {
        MoneyUtils.addToBalance(follower, 100);
        InvestorRoleData data = InvestorRoleData.get(follower);
        if (data != null) {
            data.applyLeaderBoost();
            data.sync();
        }
        follower.displayClientMessage(Component.translatable("message.noellesroles.leader.investor_bonus_follower"),
                false);
        leader.displayClientMessage(Component.translatable("message.noellesroles.leader.investor_bonus"), false);
    }

    /** 追随者：老鹰——补一次充能，领袖拿刀、老鹰拿撬棍。 */
    private static void applyEagle(ServerPlayer leader, ServerPlayer follower) {
        EagleRole.addCharge(follower, 1);
        giveItem(follower, TMMItems.CROWBAR.getDefaultInstance());
        giveItem(leader, TMMItems.KNIFE.getDefaultInstance());
        follower.displayClientMessage(Component.translatable("message.noellesroles.leader.eagle_bonus_follower"), false);
        leader.displayClientMessage(Component.translatable("message.noellesroles.leader.eagle_bonus"), false);
    }

    /**
     * 追随者：逐日者
     * <ul>
     * <li>「追随者」逐日者立即获得 {@value #DAYWALKER_FOLLOWER_COINS} 金币</li>
     * <li>逐日者每次完成任务使当局时间每秒快进 0.09 秒（至多 0.85 秒）</li>
     * <li>「逐日时刻」储存上限变为 150 秒</li>
     * <li>领袖获得一把开锁器</li>
     * <li>领袖每完成 4 个任务，为「追随者」逐日者计入 1 个任务（见 LeaderRole#onFinishQuest）</li>
     * </ul>
     */
    private static void applyDaywalker(ServerPlayer leader, ServerPlayer follower) {
        SREPlayerShopComponent.KEY.get(follower).addToBalance(DAYWALKER_FOLLOWER_COINS);
        giveItem(leader, TMMItems.LOCKPICK.getDefaultInstance());
        DaywalkerRoleData comp = RoleData.getNullable(DaywalkerRoleData.class, follower);
        if (comp != null) {
            comp.enableLeaderBoost();
        }
        follower.displayClientMessage(
                Component.translatable("message.noellesroles.daywalker.leader_bonus",
                        DAYWALKER_FOLLOWER_COINS,
                        DaywalkerRoleData.FAST_FORWARD_PER_TASK_LEADER,
                        DaywalkerRoleData.FAST_FORWARD_CAP_LEADER,
                        DaywalkerRoleData.MAX_MOMENTS_WITH_LEADER),
                false);
        leader.displayClientMessage(
                Component.translatable("message.noellesroles.leader.daywalker_bonus"), false);
    }

    /**
     * 追随者：南方大蟑螂——蟑螂立即获得 50 金币、永久速度 2 与体积翻倍；领袖则伪装成大蟑螂（体积不变）。
     */
    private static void applySouthernCockroach(ServerPlayer leader, ServerPlayer follower) {
        // 蟑螂：立即获得 50 金币
        MoneyUtils.addToBalance(follower, COCKROACH_FOLLOWER_COINS);
        // 蟑螂：永久速度 2（amplifier = 1 即速度 II），持续至游戏结束
        permanentEffect(follower, MobEffects.MOVEMENT_SPEED, 1);
        // 蟑螂：体积翻倍（走蟑螂自身的体型路线：体型步数翻倍 + SCALE_ID 修饰符刷新）
        if (RoleData.getNullable(follower) instanceof CockroachRoleData cockroach) {
            cockroach.doubleSizeByLeader(follower);
        }

        // 领袖：伪装成大蟑螂（仅外观，体积不变）
        SouthernCockroachVisualState.setRoleEnabled(leader, true);

        follower.displayClientMessage(
                Component.translatable("message.noellesroles.leader.cockroach_bonus_follower",
                        COCKROACH_FOLLOWER_COINS),
                false);
        leader.displayClientMessage(
                Component.translatable("message.noellesroles.leader.cockroach_bonus"),
                false);
    }

    /** 追随者：导演——导演获得 100 金币与 (目标数/3，至少 1) 个随机胶片，其主演永久速度 1；领袖获刀与一次性手枪。 */
    private static void applyDirector(ServerPlayer leader, ServerPlayer follower) {
        MoneyUtils.addToBalance(follower, 100);
        int required = DirectorRole.resolveRequiredFilmCount(follower);
        int filmCount = Math.max(1, required / 3);
        DirectorWeaponType[] types = DirectorWeaponType.values();
        for (int i = 0; i < filmCount; i++) {
            DirectorWeaponType chosen = types[follower.getRandom().nextInt(types.length)];
            ItemStack film = FilmItem.createFor(chosen);
            if (!RoleUtils.insertStackInFreeSlot(follower, film)) {
                spawnAtFeet(follower, film);
            }
        }
        DirectorOpeningManager.onDirectorBecameFollower(follower);
        giveItem(leader, TMMItems.KNIFE.getDefaultInstance());
        giveItem(leader, ModItems.ONCE_REVOLVER.getDefaultInstance());
        follower.displayClientMessage(
                Component.translatable("message.noellesroles.leader.director_bonus_follower", 100, filmCount),
                false);
        leader.displayClientMessage(
                Component.translatable("message.noellesroles.leader.director_bonus"),
                false);
    }

    /** 追随者：代号47——代号47的一个随机隐藏目标立即转为明确目标，领袖与追随者各获得一把刀。 */
    private static void applyAgent47(ServerPlayer leader, ServerPlayer follower) {
        UUID revealed = Agent47Role.revealRandomHiddenTarget(follower);
        giveKnife(leader);
        giveKnife(follower);
        if (revealed != null) {
            ServerPlayer revealedPlayer = follower.serverLevel().getServer().getPlayerList().getPlayer(revealed);
            Component targetName = revealedPlayer != null
                    ? revealedPlayer.getName()
                    : Component.literal(revealed.toString());
            follower.displayClientMessage(
                    Component.translatable("message.noellesroles.leader.agent47_target_revealed", targetName),
                    false);
        } else {
            follower.displayClientMessage(
                    Component.translatable("message.noellesroles.leader.agent47_no_hidden_target"),
                    false);
        }
        follower.displayClientMessage(
                Component.translatable("message.noellesroles.leader.agent47_bonus_follower"),
                false);
        leader.displayClientMessage(
                Component.translatable("message.noellesroles.leader.agent47_bonus"),
                false);
    }

    /** 发一把刀：背包满时掉在脚下 */
    private static void giveKnife(ServerPlayer player) {
        ItemStack knife = TMMItems.KNIFE.getDefaultInstance();
        if (!RoleUtils.insertStackInFreeSlot(player, knife)) {
            spawnAtFeet(player, knife);
        }
    }

    /** 在玩家脚下生成物品（背包满时的兜底） */
    private static void spawnAtFeet(ServerPlayer player, ItemStack stack) {
        net.minecraft.world.entity.item.ItemEntity entity = new net.minecraft.world.entity.item.ItemEntity(
                player.level(), player.getX(), player.getY() + 0.2D, player.getZ(), stack.copy());
        entity.setPickUpDelay(5);
        player.level().addFreshEntity(entity);
    }

    /** 其它非杀手方中立：追随者永久速度 1；双方各得 150 金币 */
    private static void applyGeneric(ServerPlayer leader, ServerPlayer follower) {
        permanentEffect(follower, MobEffects.MOVEMENT_SPEED, 0);
        SREPlayerShopComponent.KEY.get(leader).addToBalance(150);
        SREPlayerShopComponent.KEY.get(follower).addToBalance(150);
    }

    // ==================== 工具方法 ====================

    private static boolean followerRoleIs(ServerPlayer follower, String path) {
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(follower.level());
        SRERole role = game.getRole(follower);
        return role != null && role.identifier().getPath().equals(path);
    }

    private static void giveItem(ServerPlayer player, ItemStack stack) {
        RoleUtils.insertStackInFreeSlot(player, stack);
    }

    /** 永久效果（隐藏气泡） */
    private static void permanentEffect(ServerPlayer player, Holder<MobEffect> effect, int amp) {
        player.addEffect(new MobEffectInstance(effect, -1, amp, true, false, false));
    }

    /** 该领袖名下的纵火犯追随者；火枪浇上的汽油会记到这位纵火犯名下。 */
    @Nullable
    public static ServerPlayer getArsonistFollowerOf(ServerPlayer leader) {
        LeaderRoleData data = RoleData.getNullable(LeaderRoleData.class, leader);
        if (data == null) return null;
        for (UUID id : data.followers) {
            ServerPlayer player = leader.server.getPlayerList().getPlayer(id);
            if (player != null && followerRoleIs(player, "arsonist")) return player;
        }
        return null;
    }

    /**
     * 判断该职业能否被领袖招募为追随者（纯职业态判定，不涉及具体玩家）。
     *
     * <p>
     * 规则与 {@link #tryRecruit} 的技能释放筛选完全一致，同时被生成期的「领袖特判」共用，
     * 避免出现「抽到了领袖却没有任何可招募对象、领袖必然空放技能」的情况：
     * <ul>
     * <li>教父：仅可对 {@code isMafiaTeam()} 为 true 的教父释放；</li>
     * <li>其余目标：必须是非杀手方中立（{@code isNeutrals()} 且 {@code !isNeutralForKiller()}），
     * 并排除 {@code isInnocent()} 与 {@code canUseKiller()} 的职业；</li>
     * <li>好人方中立（{@code isNeutralForInnocent()}）：仅失忆患者(amnesiac)与初学者(initiate)例外可招募；</li>
     * <li>蜜蜂家族：仅蜂后(bee_queen)可招募；</li>
     * <li>禁止：亡命徒 / 超级亡命徒 / 领袖自身 / 假史蒂夫。</li>
     * </ul>
     *
     * <p>名单里的职业若自带技能目标免疫（如轮盘恶魔），选人阶段由
     * {@link #pierceSkillTargetImmunity} 放行，否则这里判定可招募、实际却永远选不中。
     *
     * @param role 目标职业
     * @return 是否可被领袖招募
     */
    public static boolean isRecruitableRole(SRERole role) {
        if (role == null) {
            return false;
        }
        String path = role.identifier().getPath();

        // 禁止：亡命徒 / 超级亡命徒 / 领袖自身 / 主演
        if (path.equals("loose_end") || VariantLooseEndRole.isVariant(role)
                || path.equals("leader") || path.equals("lead_actor")) {
            return false;
        }

        // 禁止：假史蒂夫（fake_steve）
        if (path.equals("fake_steve")) {
            return false;
        }

        // 教父：仅可对 isMafiaTeam 为 true 的教父释放
        if (role.isMafiaTeam()) {
            return path.equals("godfather");
        }

        // 中立目标：额外排除无辜者（isInnocent）与可使用杀手能力的目标（canUseKiller）
        if (!role.isNeutrals() || role.isNeutralForKiller()
                || role.isInnocent() || role.canUseKiller()) {
            return false;
        }
        // 好人方中立（isNeutralForInnocent）：除失忆患者(amnesiac)与初学者(initiate)外不可招募
        if (role.isNeutralForInnocent()
                && !path.equals("amnesiac") && !path.equals("initiate")) {
            return false;
        }
        // 蜜蜂家族：仅可对蜂后释放，其余蜜蜂家族职业（工蜂、胡蜂等）禁止
        return !(role instanceof BeeFamilyRole) || path.equals("bee_queen");
    }

    /**
     * 技能目标免疫（{@code skill_target_immunity}）的唯一例外：领袖的招募不是敌对行为。
     *
     * <p>自带技能目标免疫的职业（当前为轮盘恶魔）会在 {@code TargetingEvents.ALLOW_SKILL_TARGET}
     * 的双端选人阶段被直接过滤掉，于是 {@link #isRecruitableRole} 判定它「可招募」、实际却永远
     * 选不中——领袖唯一的招募技能只能空放。这里按纯职业态放行：出招者是领袖，且目标职业在可招募名单内。
     *
     * <p>客户端同样同步了全场职业，双端判定结果一致；一方职业查不到时保守返回 {@code false}，
     * 维持原有的免疫拦截。
     */
    public static boolean pierceSkillTargetImmunity(net.minecraft.world.entity.player.Player actor,
            net.minecraft.world.entity.Entity target) {
        if (actor == null || !(target instanceof net.minecraft.world.entity.player.Player targetPlayer)
                || actor == targetPlayer) {
            return false;
        }
        if (!SREGameWorldComponent.KEY.get(actor.level()).isRole(actor, ModRoles.LEADER)) {
            return false;
        }
        SRERole targetRole = SREGameWorldComponent.KEY.get(targetPlayer.level()).getRole(targetPlayer);
        return isRecruitableRole(targetRole);
    }

    /**
     * 领袖技能释放：将目标招募为追随者。
     *
     * @param leader 领袖
     * @param target 目标（RoleSkill 准星目标）
     * @return 是否释放成功
     */
    public static boolean tryRecruit(ServerPlayer leader, ServerPlayer target) {
        LeaderRoleData data = RoleData.getNullable(LeaderRoleData.class, leader);
        if (data == null || data.skillUsed) {
            return false;
        }
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(leader.level());
        if (!game.isRunning() || target == null || target.equals(leader)
                || !GameUtils.isPlayerAliveAndSurvival(target)) {
            return false;
        }
        SRERole targetRole = game.getRole(target);
        if (targetRole == null) {
            return false;
        }
        String path = targetRole.identifier().getPath();

        // 禁止：被假史蒂夫替换（fake_steve_replaced）的玩家
        if (FakeSteveDirector.isReplaced(target)) {
            return false;
        }

        // 职业筛选：与生成期「领袖特判」共用 isRecruitableRole，
        // 保证「能刷出领袖」等价于「场上至少存在一个领袖可招募的对象」
        if (!isRecruitableRole(targetRole)) {
            return false;
        }

        // 释放成功：标记技能已用
        data.markSkillUsed();

        // 回放记录：领袖将某玩家变成追随者
        SRE.REPLAY_MANAGER.recordCustomEvent(
                Component.translatable("replay.event.leader.recruit_follower",
                        GameReplayUtils.getReplayPlayerDisplayText(leader, true),
                        GameReplayUtils.getReplayPlayerDisplayText(target, true)));

        // 全场播放音效（MASTER 类型）
        for (ServerPlayer p : leader.serverLevel().getServer().getPlayerList().getPlayers()) {
            p.playNotifySound(SoundEvents.TRIAL_SPAWNER_DETECT_PLAYER, SoundSource.MASTER, 1.0F, 1.0F);
        }

        // 招募目标为追随者
        data.addFollower(target, path);
        notifyFollower(leader, target);

        // 初学者联动：场上其它初学者也自动成为追随者
        if (path.equals("initiate")) {
            for (ServerPlayer p : leader.serverLevel().getServer().getPlayerList().getPlayers()) {
                if (p.equals(target)) {
                    continue;
                }
                SRERole r = game.getRole(p);
                if (r != null && r.identifier().getPath().equals("initiate")
                        && GameUtils.isPlayerAliveAndSurvival(p)) {
                    data.addFollower(p, "initiate");
                    notifyFollower(leader, p);
                }
            }
        }

        // 施加追随者效果
        applyEffect(leader, target);

        // 无我/无妄联动：对其中一人释放技能，两人都成为追随者，效果对两人分别生效（领袖奖励只发一次）
        if (path.equals("anatman") || path.equals("asatya")) {
            ServerPlayer partner = path.equals("anatman") ? AnatmanRoleData.findPartner(target)
                    : AsatyaRoleData.findPartner(target);
            if (partner != null && !partner.equals(leader)
                    && GameUtils.isPlayerAliveAndSurvival(partner)) {
                data.addFollower(partner, path.equals("anatman") ? "asatya" : "anatman");
                notifyFollower(leader, partner);
                applyEffect(leader, partner);
            }
            // 领袖获得一把开锁器和一把撬棍
            giveItem(leader, TMMItems.LOCKPICK.getDefaultInstance());
            giveItem(leader, TMMItems.CROWBAR.getDefaultInstance());
            leader.displayClientMessage(
                    Component.translatable("message.noellesroles.leader.anatman_asatya_leader_bonus"), false);
        }
        return true;
    }

    /** 通知追随者：<职业名><玩家id>已成为你的追随者 */
    private static void notifyFollower(ServerPlayer leader, ServerPlayer follower) {
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(follower.level());
        SRERole fr = game.getRole(follower);
        Component roleName = fr != null ? RoleUtils.getRoleName(fr) : Component.literal("?");
        Component msg = Component.translatable("message.noellesroles.leader.follower_joined", roleName,
                follower.getScoreboardName());
        ServerPlayNetworking.send(follower, new BroadcastMessageS2CPacket(msg));
    }

    /** 是否存在鹈鹕追随者（全服发光联动） */
    public static boolean hasPelicanFollower(ServerPlayer any) {
        for (ServerPlayer p : any.serverLevel().getServer().getPlayerList().getPlayers()) {
            LeaderRoleData data = RoleData.getNullable(LeaderRoleData.class, p);
            if (data == null) {
                continue;
            }
            for (UUID fid : data.followers) {
                ServerPlayer follower = any.serverLevel().getServer().getPlayerList().getPlayer(fid);
                if (follower != null && SREGameWorldComponent.KEY.get(any.level()).isRole(follower, ModRoles.PELICAN)) {
                    return true;
                }
            }
        }
        return false;
    }
}
