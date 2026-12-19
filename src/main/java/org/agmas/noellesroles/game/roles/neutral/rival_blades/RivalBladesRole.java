package org.agmas.noellesroles.game.roles.neutral.rival_blades;

import io.wifi.starrailexpress.api.CustomWinnerRole;
import io.wifi.starrailexpress.api.RoleSkill;
import io.wifi.starrailexpress.api.RoleTeam;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.cca.SREArmorPlayerComponent;
import io.wifi.starrailexpress.cca.SREGameRoundEndComponent;
import io.wifi.starrailexpress.cca.SREGameTimeComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.event.AllowShootRevolverDrop;
import io.wifi.starrailexpress.event.GameUtilityEvents;
import io.wifi.starrailexpress.event.GameplayExtensionEvents;
import io.wifi.starrailexpress.event.OnGameEnd;
import io.wifi.starrailexpress.event.OnGameStarted;
import io.wifi.starrailexpress.event.OnGameTrueStarted;
import io.wifi.starrailexpress.event.OnPlayerDeath;
import io.wifi.starrailexpress.event.OnPlayerDeathWithKiller;
import io.wifi.starrailexpress.event.OnShieldBroken;
import io.wifi.starrailexpress.event.TargetingEvents;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.ShopContent;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.index.TMMSounds;
import io.wifi.starrailexpress.network.BreakArmorPayload;
import io.wifi.starrailexpress.util.ShopEntry;
import io.wifi.starrailexpress.util.TrueFalseResult;
import net.exmo.sre.camera.AdvancedCameraNode;
import net.exmo.sre.camera.AdvancedCameraPayload;
import net.exmo.sre.camera.AdvancedCameraSequence;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.commands.BroadcastCommand;
import org.agmas.noellesroles.content.item.RivalDuelWeaponItem;
import org.agmas.noellesroles.content.item.RivalLongbladeItem;
import org.agmas.noellesroles.game.modes.rival_blades_tournament.RivalBladesTournamentGameMode;
import org.agmas.noellesroles.init.RoleInitialItems;
import org.agmas.noellesroles.game.roles.killer.dream.DreamHealthComponent;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.packet.RivalBladeCombatFxS2CPacket;
import org.agmas.noellesroles.packet.RivalBladesOpenFactionS2CPacket;
import org.agmas.noellesroles.packet.RivalBladesSyncS2CPacket;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role_data.neutral.RivalBladesRoleData;
import org.agmas.noellesroles.utils.MCItemsUtils;
import org.jetbrains.annotations.Nullable;
import pro.fazeclan.river.stupid_express.modifier.refugee.cca.RefugeeComponent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 「对立双刀」——「我们的战争，是改变世界的旋律」
 *
 * <p>固定由两名玩家成对生成，互为宿敌；全程穿戴双刀披风且对全场发光、可穿透门、
 * 免疫强制致死并可在坠落列车后扣盾回到房间。击败宿敌后清空技能与道具，
 * 仅保留白板长刀，解锁「角争」，并可从平民 / 杀手 / 中立中抉择最终胜利归属；
 * 只有选择杀手阵营才会解锁杀手直觉。</p>
 */
public class RivalBladesRole extends CustomWinnerRole {
    private static final ResourceLocation ATTACK_SPEED_MODIFIER_ID =
            Noellesroles.id("rival_blades_attack_speed");
    private static final Map<ResourceLocation, Long> LAST_WORLD_TICK = new HashMap<>();
    private static boolean registered = false;

    /** 自带无碰撞效果的常驻时长（tick）：足够长，配合每 tick 兜底就不会中途失效。 */
    public static final int NO_COLLIDE_DURATION_TICKS = 20 * 60 * 60;
    /** 剩余时长低于该值时续期，避免每 tick 重复施加导致效果图标闪烁。 */
    private static final int NO_COLLIDE_REFRESH_THRESHOLD = 20 * 30;

    public RivalBladesRole(ResourceLocation identifier) {
        super(identifier, 0xE63946, RoleTeam.NEUTRAL_SPECIAL, MoodType.FAKE, 600, true);
        setRoleData(RivalBladesRoleData::new);
        setNeutrals(true);
        setSpecialNeutral(true);
        setCanUseKiller(false);
        setInnocent(false);
        setCanSeeCoin(true);
        setCanUseSpVanillaWeapon(true);
        setCanUseInstinctAndNightVision(true);
        setCanBeRandomedByOtherRoles(false);
        setCannotAppearInCommandBlockEvent(true);
        setNotCountedInOtherRoleVictory(true);
        setDefaultMax(1);
        setDefaultEnableChance(3500);
        setDefaultEnableNeededPlayerCount(12);
        setAddedVersion("4.5");
    }

    /**
     * 本能能力按胜负跟随方解锁：决斗期间一律禁用，胜出后只有选择杀手阵营才解锁。
     */
    @Override
    public boolean canUseInstinct(Player player) {
        return canUseInstinctForChosenFaction(player) && super.canUseInstinct(player);
    }

    @Override
    public boolean haveInstinctNightVision(Player player) {
        return canUseInstinctForChosenFaction(player) && super.haveInstinctNightVision(player);
    }

    private static boolean canUseInstinctForChosenFaction(Player player) {
        RivalBladesRoleData data = RoleData.getNullable(RivalBladesRoleData.class, player);
        if (data == null || data.phase == RivalBladesRoleData.Phase.DUELING) {
            return false;
        }
        return data.chosenFaction == RivalBladesRoleData.ChosenFaction.KILLER;
    }

    /**
     * 角色级每秒 tick：维持自带的无碰撞效果。
     *
     * <p>放在这里而不是只靠 RoleData 的 tick，是因为重连 / 效果被清除时本方法也一定会跑到，
     * 可以稳定把 {@link ModEffects#NO_COLLIDE} 补回来。</p>
     */
    @Override
    public void serverTick(ServerPlayer player) {
        super.serverTick(player);
        if (player != null && !player.level().isClientSide && isRivalBlade(player)
                && GameUtils.isPlayerAliveAndSurvival(player)) {
            ensureNoCollide(player);
        }
    }

    @Override
    public List<ShopEntry> getShopEntries(@Nullable Player player) {
        if (player == null) {
            return List.of();
        }
        RivalBladesRoleData data = RoleData.getNullable(RivalBladesRoleData.class, player);
        if (data != null && data.phase == RivalBladesRoleData.Phase.WON_DECIDED
                && data.chosenFaction == RivalBladesRoleData.ChosenFaction.KILLER) {
            return ShopContent.getDefaultKnifeEntries();
        }
        return List.of();
    }

    @Override
    public boolean onGunHit(Player shooter, Player target) {
        // 只限制“打别人”：只要目标是自己当前的宿敌就一律放行（不要求自己也在对决中，
        // 否则锦标赛补配瞬间、或宿敌先进入对决时序错位时会误判成“不可以打”，表现为枪打不掉血）。
        if (isDueling(shooter) && !canHitRival(shooter, target)) {
            if (shooter instanceof ServerPlayer sp) {
                sp.displayClientMessage(
                        Component.translatable("message.noellesroles.rival_blades.only_rival")
                                .withStyle(ChatFormatting.RED), true);
            }
            return false;
        }
        return super.onGunHit(shooter, target);
    }

    /** 目标是否是射击者当前的宿敌（只看射击者一侧的 rivalUuid，不要求对方也在对决中）。 */
    public static boolean canHitRival(@Nullable Player shooter, @Nullable Player target) {
        if (shooter == null || target == null || shooter == target) {
            return false;
        }
        RivalBladesRoleData data = RoleData.getNullable(RivalBladesRoleData.class, shooter);
        return data != null && data.rivalUuid != null && target.getUUID().equals(data.rivalUuid);
    }

    @Override
    public boolean didPlayerWin(ServerPlayer player, boolean original, GameUtils.WinStatus winStatus) {
        RivalBladesRoleData data = RoleData.getNullable(RivalBladesRoleData.class, player);
        if (data == null || data.phase == RivalBladesRoleData.Phase.DUELING) {
            return false;
        }
        // 锦标赛的胜负只由模式统一判定（最后剩下的人获胜），不接受阵营抉择的结果
        if (data.tournament) {
            return false;
        }

        SREGameRoundEndComponent roundEnd = SREGameRoundEndComponent.KEY.get(player.level());
        String customWinnerId = roundEnd != null ? roundEnd.CustomWinnerID : null;
        return switch (data.chosenFaction) {
            case CIVILIAN -> winStatus == GameUtils.WinStatus.PASSENGERS
                    || winStatus == GameUtils.WinStatus.TIME;
            case KILLER -> winStatus == GameUtils.WinStatus.KILLERS;
            case NEUTRAL -> RivalBladesRules.isIndependentNeutralVictory(winStatus, customWinnerId);
            case NONE -> false;
        };
    }

    @Override
    public boolean canBeXiaonao(Player victim, Player killer, ResourceLocation deathReason) {
        var data = RoleData.getNullable(RivalBladesRoleData.class, victim);
        return data == null || data.phase != RivalBladesRoleData.Phase.WON_DECIDED
                || data.chosenFaction != RivalBladesRoleData.ChosenFaction.CIVILIAN;
    }

    /**
     * 抉择「平民」阵营后不再享有误杀豁免：击杀平民也会和普通平民一样被小脑惩罚。
     * <p>其余阶段（仍在对决、未抉择、选择杀手 / 中立）维持中立职业默认豁免。</p>
     */
    @Override
    public boolean canXiaonao(Player victim, Player killer, ResourceLocation deathReason) {
        if (killer == null) {
            return true;
        }
        var data = RoleData.getNullable(RivalBladesRoleData.class, killer);
        return data == null || data.phase != RivalBladesRoleData.Phase.WON_DECIDED
                || data.chosenFaction != RivalBladesRoleData.ChosenFaction.CIVILIAN;
    }

    public static boolean isRivalBlade(@Nullable Player player) {
        if (player == null) {
            return false;
        }
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(player.level());
        return game != null && game.isRole(player, ModRoles.RIVAL_BLADES);
    }

    public static boolean isDueling(@Nullable Player player) {
        if (!isRivalBlade(player)) {
            return false;
        }
        RivalBladesRoleData data = RoleData.getNullable(RivalBladesRoleData.class, player);
        return data != null && data.phase == RivalBladesRoleData.Phase.DUELING;
    }

    public static boolean isDuelRival(@Nullable Player a, @Nullable Player b) {
        if (a == null || b == null || a == b || !isDueling(a) || !isDueling(b)) {
            return false;
        }
        RivalBladesRoleData dataA = RoleData.getNullable(RivalBladesRoleData.class, a);
        return dataA != null && b.getUUID().equals(dataA.rivalUuid);
    }

    /** 地面区域（燃烧弹/粘液弹）目标过滤：对立双刀对决期间无法伤害或减速非宿敌玩家。 */
    public static boolean canAreaAffectTarget(ServerLevel level, @Nullable UUID ownerId, ServerPlayer target) {
        if (ownerId == null || target == null) {
            return true;
        }
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(level);
        if (game == null || !game.isRole(ownerId, ModRoles.RIVAL_BLADES)) {
            return true;
        }
        ServerPlayer owner = level.getServer().getPlayerList().getPlayer(ownerId);
        if (owner == null) {
            return false;
        }
        if (owner == target) {
            return false;
        }
        RivalBladesRoleData data = RoleData.getNullable(RivalBladesRoleData.class, owner);
        if (data != null && data.phase == RivalBladesRoleData.Phase.DUELING) {
            return target.getUUID().equals(data.rivalUuid);
        }
        return true;
    }

    public static void register() {
        if (registered) {
            return;
        }
        registered = true;
        RivalBladesArena.register();
        // 左轮手枪的切枪冷却完全由双刃规则接管（穿透原版枪械冷却门禁）
        RivalBladeSwapGuard.register();

        RoleSkill.register(ModRoles.RIVAL_BLADES,
                RoleSkill.skill(Noellesroles.id("rival_blades_dodge"),
                        "skill.noellesroles.rival_blades.dodge", ctx -> {
                            ServerPlayer sp = ctx.player();
                            RivalBladesRoleData d = RoleData.getNullable(RivalBladesRoleData.class, sp);
                            if (d == null || d.phase != RivalBladesRoleData.Phase.DUELING) {
                                sp.displayClientMessage(Component.translatable(
                                        "message.noellesroles.rival_blades.combat_skills_cleared")
                                        .withStyle(ChatFormatting.GRAY), true);
                                return false;
                            }
                            if (d.unlockedTier < 1) {
                                sp.displayClientMessage(Component.translatable(
                                        "message.noellesroles.rival_blades.skill_locked")
                                        .withStyle(ChatFormatting.YELLOW), true);
                                return false;
                            }
                            if (!RivalBladeCombat.executeDodge(sp)) {
                                return false;
                            }
                            ctx.setSkillCooldown(d.unlockedTier >= 5 ? 50 : 80);
                            return true;
                        }).cooldownTicks(0).showOnHud(true).noAnnouncement()
                        .visibleWhen(player -> isCombatSkillUnlocked(player, 1)).build(),

                RoleSkill.skill(Noellesroles.id("rival_blades_heavy"),
                        "skill.noellesroles.rival_blades.heavy", ctx -> {
                            ServerPlayer sp = ctx.player();
                            RivalBladesRoleData d = RoleData.getNullable(RivalBladesRoleData.class, sp);
                            if (d == null || d.phase != RivalBladesRoleData.Phase.DUELING) {
                                sp.displayClientMessage(Component.translatable(
                                        "message.noellesroles.rival_blades.combat_skills_cleared")
                                        .withStyle(ChatFormatting.GRAY), true);
                                return false;
                            }
                            if (d.unlockedTier < 4) {
                                sp.displayClientMessage(Component.translatable(
                                        "message.noellesroles.rival_blades.skill_locked")
                                        .withStyle(ChatFormatting.YELLOW), true);
                                return false;
                            }
                            return RivalBladeCombat.prepareHeavyStrike(sp);
                        }).cooldownSeconds(6).showOnHud(true).noAnnouncement()
                        .visibleWhen(player -> isCombatSkillUnlocked(player, 4)).build(),

                RoleSkill.skill(Noellesroles.id("rival_blades_jiao_zheng"),
                        "skill.noellesroles.rival_blades.jiao_zheng", ctx -> {
                            ServerPlayer sp = ctx.player();
                            RivalBladesRoleData d = RoleData.getNullable(RivalBladesRoleData.class, sp);
                            if (d == null || d.phase == RivalBladesRoleData.Phase.DUELING) {
                                sp.displayClientMessage(Component.translatable(
                                        "message.noellesroles.rival_blades.jiao_zheng_locked")
                                        .withStyle(ChatFormatting.YELLOW), true);
                                return false;
                            }
                            return activateJiaoZheng(sp);
                        }).cooldownSeconds(RivalBladesRules.JIAO_ZHENG_COOLDOWN_SECONDS)
                        .showOnHud(true).announceToSelf()
                        // 「角争」只在击败宿敌之后出现
                        .visibleWhen(player -> {
                            RivalBladesRoleData d = RoleData.getNullable(RivalBladesRoleData.class, player);
                            return d != null && d.phase != RivalBladesRoleData.Phase.DUELING;
                        }).build(),

                RoleSkill.skill(Noellesroles.id("rival_blades_choose_faction"),
                        "skill.noellesroles.rival_blades.choose_faction", ctx -> {
                            ServerPlayer sp = ctx.player();
                            RivalBladesRoleData d = RoleData.getNullable(RivalBladesRoleData.class, sp);
                            if (d == null || d.phase != RivalBladesRoleData.Phase.WON_PENDING_FACTION) {
                                sp.displayClientMessage(Component.translatable(
                                        "message.noellesroles.rival_blades.faction_not_pending")
                                        .withStyle(ChatFormatting.GRAY), true);
                                return false;
                            }
                            sendFactionScreen(sp, true);
                            return true;
                        }).cooldownTicks(0).showOnHud(true).noAnnouncement()
                        // 「阵营抉择」只在宿敌倒下、尚未选择阵营时出现
                        .visibleWhen(player -> {
                            RivalBladesRoleData d = RoleData.getNullable(RivalBladesRoleData.class, player);
                            return d != null && d.phase == RivalBladesRoleData.Phase.WON_PENDING_FACTION;
                        }).build()
        );

        // 对立双刀拥有专属开局运镜，跳过默认俯视运镜
        GameplayExtensionEvents.ALLOW_DEFAULT_INTRO.register(player -> !isRivalBlade(player));

        OnGameStarted.EVENT.register(level -> {
            RivalBladeClashManager.clearAll();
            LAST_WORLD_TICK.remove(level.dimension().location());
            initializeMatchPairs(level, false);
        });

        OnGameTrueStarted.EVENT.register(level -> {
            initializeMatchPairs(level, true);
        });

        // 对局结束时必须主动清场：披风与发光都靠本职业每 tick 维持，
        // 结束后如果不清，双方会一直披着战袍披风并保持全场发光。
        OnGameEnd.EVENT.register((level, game) -> cleanupAfterGame(level));

        // 免疫外部强制致死、非对立双刃玩家的伤害，以及坠落列车扣盾回房复活（宿敌未死前）
        net.fabricmc.fabric.api.event.player.AttackEntityCallback.EVENT.register((actor, world, hand, target, hit) -> {
            if (actor instanceof ServerPlayer sp && target instanceof ServerPlayer other && sp != other
                    && GameUtils.isPlayerAliveAndSurvival(other)) {
                breakStealth(sp);
            }
            return net.minecraft.world.InteractionResult.PASS;
        });
        GameplayExtensionEvents.ALLOW_KILL_ENTRY.register((victim, body, killer, reason, forced) -> {
            if (killer instanceof ServerPlayer attacker && attacker != victim) {
                breakStealth(attacker);
            }
            if (!(victim instanceof ServerPlayer sp) || !isDueling(sp)) {
                return true;
            }
            if (isEnvironmentHazardReason(reason)) {
                rescueFromHazard(sp);
                return false;
            }
            if (killer != null && !(killer instanceof Player kp && isRivalBlade(kp))) {
                return false;
            }
            if (forced || GameUtils.isForcedDeathInProgress()) {
                // 已结算的致死命中只放行一次，枪击也不能再扣一轮虚拟血量。
                RivalBladesRoleData data = RoleData.getNullable(RivalBladesRoleData.class, sp);
                if (data == null || data.pendingKill == null
                        || !data.pendingKill.equals(new RivalBladesRoleData.PendingKill(
                                killer == null ? null : killer.getUUID(), reason))) {
                    return false;
                }
                data.pendingKill = null;
                return true;
            }
            if (RivalBladeCombat.isGunDeathReason(reason)) {
                ServerPlayer shooter = killer instanceof ServerPlayer sk ? sk : null;
                return !RivalBladeCombat.handleGunHit(sp, shooter, reason);
            }
            return true;
        });

        // 禁止对立双刀在对决期间通过通用 killPlayer 流程击杀非宿敌玩家（枪、手雷、燃烧弹等统一拦截）
        GameUtilityEvents.BEFORE_KILL.register((victim, spawnBody, killer, reason, force) -> {
            if (killer instanceof ServerPlayer sk && isDueling(sk)) {
                if (victim != sk && !isDuelRival(sk, victim)) {
                    return false;
                }
            }
            return true;
        });

        // 枪械瞄准门禁 & 不掉落/不误伤惩罚
        TargetingEvents.ALLOW_GUN_TARGET.register((actor, target) -> {
            if (isDueling(actor)) {
                return target instanceof Player tp && canHitRival(actor, tp);
            }
            return true;
        });

        AllowShootRevolverDrop.EVENT.register((shooter, target) -> {
            if (isDueling(shooter)) {
                return TrueFalseResult.FALSE;
            }
            return TrueFalseResult.PASS;
        });

        // 对决中的虚拟血量已经直接包含护盾上限，破盾事件只同步新上限，不再额外回满。
        OnShieldBroken.EVENT.register((victim, killer) -> {
            if (victim instanceof ServerPlayer sp && isRivalBlade(sp)
                    && isDueling(sp) && GameUtils.isPlayerAliveAndSurvival(sp)) {
                RivalBladeCombat.syncShieldVirtualHealth(sp, SREArmorPlayerComponent.KEY.get(sp).getArmor());
            }
        });

        // 宿敌死亡（含环境/他杀/自杀）后立即结算胜者（难民亡命徒压制期间除外）
        OnPlayerDeathWithKiller.EVENT.register((victim, killer, deathReason) -> {
            if (victim instanceof ServerPlayer sp) {
                if (killer instanceof ServerPlayer attacker && isRivalBlade(sp)) {
                    var game = SREGameWorldComponent.KEY.get(sp.level());
                    var role = game.getAllegianceRole(sp);
                    var source = game.getAllegianceRole(attacker);
                    var data = RoleData.getNullable(RivalBladesRoleData.class, sp);
                    // 特殊中立不走普通平民误杀分支，仅补发未由 GameMode 触发的事件。
                    if (role != null && !role.isInnocent() && source != null && source.isInnocent()
                            && data != null && data.phase == RivalBladesRoleData.Phase.WON_DECIDED
                            && data.chosenFaction == RivalBladesRoleData.ChosenFaction.CIVILIAN) {
                        io.wifi.starrailexpress.event.OnTeammateKilledTeammate.EVENT.invoker()
                                .playerKilled(sp, attacker, true, deathReason);
                    }
                }
                handlePossibleRivalDeath(sp, killer instanceof ServerPlayer sk ? sk : null);
            }
        });
        // 白板长刀击杀玩家后进入原版物品冷却；同一事件里结算杀手阵营的击杀赏金
        OnPlayerDeathWithKiller.EVENT.register((victim, killer, deathReason) -> {
            if (victim instanceof ServerPlayer sv && killer instanceof ServerPlayer sk) {
                applyBlankLongbladeKillCooldown(sk);
                rewardKillerChoiceKill(sv, sk);
            }
        });
        // 已抉择「平民」阵营的对立双刀击杀平民：特殊中立不走 GameMode 的平民误杀分支，
        // 这里补发事件，由小脑判定（canXiaonao 返回 false）让击杀者自己受到小脑惩罚。
        OnPlayerDeathWithKiller.EVENT.register((victim, killer, deathReason) -> {
            if (victim instanceof ServerPlayer sv && killer instanceof ServerPlayer sk
                    && sv != sk && isRivalBlade(sk)) {
                var game = SREGameWorldComponent.KEY.get(sv.level());
                var victimRole = game.getAllegianceRole(sv);
                var data = RoleData.getNullable(RivalBladesRoleData.class, sk);
                if (victimRole != null && victimRole.isInnocent() && data != null
                        && data.phase == RivalBladesRoleData.Phase.WON_DECIDED
                        && data.chosenFaction == RivalBladesRoleData.ChosenFaction.CIVILIAN) {
                    io.wifi.starrailexpress.event.OnTeammateKilledTeammate.EVENT.invoker()
                            .playerKilled(sv, sk, true, deathReason);
                }
            }
        });
        OnPlayerDeath.EVENT.register((victim, deathReason) -> {
            if (victim instanceof ServerPlayer sp) {
                handlePossibleRivalDeath(sp, null);
            }
        });

        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            syncToPlayer(handler.player, handler.player.serverLevel());
            // 重连兜底：已抉择阵营的胜者必须拿着白板长刀。背包数据通常会被完整恢复，
            // 但换职业 / 补配等流程可能塞回觉醒形态，这里统一校正一次（幂等）。
            if (isRivalBlade(handler.player)) {
                RivalBladesRoleData data = RoleData.getNullable(RivalBladesRoleData.class, handler.player);
                if (data != null && data.phase == RivalBladesRoleData.Phase.WON_DECIDED) {
                    giveBlankLongblade(handler.player);
                }
            }
        });
    }

    private static boolean isEnvironmentHazardReason(@Nullable ResourceLocation reason) {
        if (reason == null) {
            return false;
        }
        return reason.equals(GameConstants.DeathReasons.FELL_OUT_OF_TRAIN)
                || reason.equals(GameConstants.DeathReasons.FALL_DAMAGE)
                || reason.equals(GameConstants.DeathReasons.CANNOT_SWIM)
                || reason.equals(GameConstants.DeathReasons.LAVA);
    }

    private static void rescueFromHazard(ServerPlayer sp) {
        RivalBladeClashManager.cancelForPlayer(sp);
        sp.stopRiding();
        sp.setDeltaMovement(0.0, 0.0, 0.0);
        sp.fallDistance = 0.0F;
        sp.clearFire();
        if (!RivalBladesArena.returnToDuel(sp, sp.serverLevel())) GameUtils.teleportBackToRoom(sp);
        sp.hurtMarked = true;

        SREArmorPlayerComponent armor = SREArmorPlayerComponent.KEY.get(sp);
        if (armor.getArmor() > 0) {
            armor.consumeArmor();
            sp.playNotifySound(TMMSounds.ITEM_PSYCHO_ARMOUR, SoundSource.MASTER, 4.0F, 1.0F);
            if (io.wifi.starrailexpress.SRE.REPLAY_MANAGER != null) {
                io.wifi.starrailexpress.SRE.REPLAY_MANAGER.breakArmor(sp.getUUID());
            }
            OnShieldBroken.EVENT.invoker().onShieldBroken(sp, null);
        }
        RivalBladeCombat.setShieldsAndVirtualHealth(sp,
                SREArmorPlayerComponent.KEY.get(sp).getArmor(), true);
        sp.displayClientMessage(
                Component.translatable("message.noellesroles.rival_blades.void_rescued")
                        .withStyle(ChatFormatting.AQUA), true);
    }

    /**
     * 对局结束后的清场：熄灭发光、脱掉战袍披风，并清空战斗/拼刀状态。
     *
     * <p>披风由客户端同步表 {@code RivalBladesSyncS2CPacket} 驱动，
     * 发光由 {@code tickDueling} 每 20 tick 续一次 —— 两者都依赖本职业的 tick，
     * 因此游戏结束后必须显式清一次，否则披风和发光会一直留在原地。</p>
     *
     * <p>清完后再广播一次同步包：此时 {@code game.isRunning()} 已不为真，
     * {@link #buildSyncPacket} 会产出空表，客户端据此立刻收起战袍披风。</p>
     *
     * <p>{@code WON_DECIDED} 阶段会保留到结算结束，因为胜负统计在本事件之后执行，
     * 需要根据阵营抉择结果判定该玩家是否获胜；下一局开局由 {@code resetForMatch()} 复位。</p>
     */
    private static void cleanupAfterGame(@Nullable ServerLevel level) {
        if (level == null) {
            return;
        }
        RivalBladesArena.closeRound(level);
        RivalBladeClashManager.clearAll();
        LAST_WORLD_TICK.remove(level.dimension().location());

        for (ServerPlayer sp : level.players()) {
            RivalBladeCombat.clearLungeFor(sp.getUUID());
            if (sp.hasEffect(MobEffects.GLOWING)) {
                sp.removeEffect(MobEffects.GLOWING);
            }
            RivalBladesRoleData data = RoleData.getNullable(RivalBladesRoleData.class, sp);
            if (data == null) {
                continue;
            }
            data.wearingCloak = false;
            data.inClash = false;
            // 结算（recordWinStats）在 OnGameEnd 之后执行，didPlayerWin 需要根据
            // WON_DECIDED + chosenFaction 判断跟随阵营是否获胜，因此必须保留已抉择阵营的胜者阶段。
            // 未抉择的胜者没有阵营归属，仍复位，避免结算后残留阵营选择提示。
            if (data.phase == RivalBladesRoleData.Phase.WON_PENDING_FACTION) {
                data.phase = RivalBladesRoleData.Phase.DUELING;
            }
            data.parryUntil = 0L;
            data.parryPerfectUntil = 0L;
            data.dodgeIFramesUntil = 0L;
            data.staggerUntil = 0L;
            data.clashCooldownUntil = 0L;
            data.sync();
            removeAttackSpeedModifier(sp);
        }
        // 收尾广播：让所有客户端（包括旁观者）立刻清掉该玩家身上的战袍披风。
        syncAll(level);
    }

    private static void initializeMatchPairs(ServerLevel level, boolean playCameraIntro) {
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(level);
        if (game == null || !game.isRunning()) {
            return;
        }
        // 锦标赛模式：配对准由 RivalBladesTournamentGameMode 负责（随机 + 候选轮空），这里只补同步客户端缓存
        if (game.getGameMode() instanceof RivalBladesTournamentGameMode) {
            syncAll(level);
            return;
        }
        List<ServerPlayer> blades = new ArrayList<>();
        for (ServerPlayer sp : level.players()) {
            if (game.isRole(sp, ModRoles.RIVAL_BLADES) && GameUtils.isPlayerAliveAndSurvival(sp)) {
                blades.add(sp);
            }
        }
        if (blades.isEmpty()) {
            return;
        }

        int startingCount = Math.max(1, game.getStartingPlayerCount());
        if (startingCount <= 1) {
            startingCount = Math.max(1, level.players().size());
        }

        for (int i = 0; i < blades.size(); i++) {
            ServerPlayer self = blades.get(i);
            ServerPlayer partner = (i % 2 == 0)
                    ? (i + 1 < blades.size() ? blades.get(i + 1) : null)
                    : blades.get(i - 1);
            RivalBladesRoleData data = RoleData.getNullable(RivalBladesRoleData.class, self);
            if (data == null) {
                continue;
            }
            // 若 OnGameStarted 已经把这名玩家配好（宿敌一致、仍在对决、手里有长刀），
            // 则只补播开场运镜，绝不再重置一次战斗状态。
            // 这里不能用 duelElapsedTicks == 0 判断：OnGameStarted 与 OnGameTrueStarted 之间
            // tick 已经跑过，计时早就不为 0，会导致第二次配对把已开始的对决整盘重置。
            boolean alreadyInit = data.phase == RivalBladesRoleData.Phase.DUELING
                    && partner != null
                    && partner.getUUID().equals(data.rivalUuid)
                    && self.getInventory().contains(RivalDuelWeaponItem::isAwakenedDuelWeapon);
            if (!alreadyInit) {
                data.resetForMatch();
                data.side = i % 2;
                data.rivalUuid = partner != null ? partner.getUUID() : null;
                data.wearingCloak = true;
                data.sync();

                removeAttackSpeedModifier(self);
                // 按盾层设定额外虚拟血量上限后回满。
                RivalBladeCombat.setShieldsAndVirtualHealth(self,
                        RivalBladesRules.initialShields(startingCount), true);
                giveInitialLongblade(self);
            }
        }
        if (playCameraIntro) {
            // 先把双方都送入场，再读取双方的坐标生成镜头。
            for (int i = 0; i + 1 < blades.size(); i += 2) {
                RivalBladesArena.enterPair(blades.get(i), blades.get(i + 1));
            }
            for (int i = 0; i < blades.size(); i++) {
                ServerPlayer self = blades.get(i);
                int partnerIndex = i ^ 1;
                playOpeningCinematic(self, partnerIndex < blades.size() ? blades.get(partnerIndex) : null, i % 2);
            }
        }
        syncAll(level);
    }

    /**
     * 供外部模式复用的「按当前 rivalUuid 播开局运镜」入口。
     *
     * <p>锦标赛等模式自行决定了配对关系，但仍需要和常规模式一致的入场镜头/声光演出，
     * 于是通过这里补播，避免重复实现表演逻辑。</p>
     */
    public static void playOpeningCinematicFor(ServerPlayer self) {
        RivalBladesRoleData data = RoleData.getNullable(RivalBladesRoleData.class, self);
        if (data == null || data.rivalUuid == null) {
            return;
        }
        ServerPlayer partner = self.serverLevel().getServer().getPlayerList()
                .getPlayer(data.rivalUuid);
        playOpeningCinematic(self, partner, data.side);
    }

    /**
     * 开局对决演出：一条连续的运镜。
     *
     * <p>先把镜头压到「玩家A」身上凝视片刻，再切到「玩家B」凝视，随后镜头仰望拔高俯瞰战场；
     * 红字「战 / 斗 / 开 / 始」在拔高过程中逐字弹出，末段震屏并把画面压黑，最后交还本人视角。</p>
     *
     * <p>演出期间双方会被定身无法移动与跳跃，待黑屏淡出、交还本人视角后恢复行动。红字与震屏由客户端
     * {@code RivalBladesFxClient} 按同一条时间轴绘制，服务端只发一次同步信号。</p>
     */
    public static void playOpeningCinematic(
            ServerPlayer self, @Nullable ServerPlayer partner, int side) {
        ServerPlayer playerA = (side == 0 || partner == null) ? self : partner;
        ServerPlayer playerB = (side == 0 && partner != null) ? partner : self;

        Vec3 anchor = self.getEyePosition();
        Vec3 horizSelf = horizontalForward(self);
        Vec3 sideSelf = new Vec3(-horizSelf.z, 0.0D, horizSelf.x);

        Vec3 eyeA = playerA.getEyePosition();
        Vec3 fwdA = horizontalForward(playerA);
        Vec3 sideA = new Vec3(-fwdA.z, 0.0D, fwdA.x);
        Vec3 lookA = eyeA.add(0.0D, -0.10D, 0.0D);
        Vec3 camA = eyeA.add(fwdA.scale(2.3D)).add(sideA.scale(0.55D)).add(0.0D, 0.25D, 0.0D);

        Vec3 eyeB = playerB.getEyePosition();
        Vec3 fwdB = horizontalForward(playerB);
        Vec3 sideB = new Vec3(-fwdB.z, 0.0D, fwdB.x);
        Vec3 lookB = eyeB.add(0.0D, -0.10D, 0.0D);
        Vec3 camB = eyeB.add(fwdB.scale(2.3D)).add(sideB.scale(-0.55D)).add(0.0D, 0.25D, 0.0D);

        // 视野拉高：升到玩家上空俯瞰
        Vec3 lookHigh = anchor.add(0.0D, 0.20D, 0.0D);
        double lift = RivalBladesArena.contains(self.serverLevel(), self.position()) ? 5.5D : 7.6D;
        Vec3 camHigh = anchor.add(sideSelf.scale(-0.55D)).add(0.0D, lift, 0.0D);

        List<AdvancedCameraNode> nodes = List.of(
                new AdvancedCameraNode(0, 16, camA, lookA, null, null, 40.0F),
                new AdvancedCameraNode(6, 4, camA.add(0.0D, 0.12D, 0.0D), lookA, null, null, 32.0F),
                new AdvancedCameraNode(4, 18, camB, lookB, null, null, 36.0F),
                new AdvancedCameraNode(14, 28, camHigh, lookHigh, null, null, 68.0F),
                new AdvancedCameraNode(0, 6, camHigh, lookHigh, null, null, 74.0F));
        AdvancedCameraSequence seq = new AdvancedCameraSequence(nodes, true, true, false);
        ServerPlayNetworking.send(self, AdvancedCameraPayload.play(seq.toJson()));
        RivalBladeFx.introCue(self, 0);

        // 演出期间禁止移动和跳跃
        self.addEffect(new MobEffectInstance(
                MobEffects.MOVEMENT_SLOWDOWN, RivalBladeFx.INTRO_DURATION_TICKS, 255, false, false, false));
        self.addEffect(new MobEffectInstance(
                MobEffects.JUMP, RivalBladeFx.INTRO_DURATION_TICKS, 128, false, false, false));
        self.setDeltaMovement(Vec3.ZERO);
        self.hurtMarked = true;

        int color = side == 1 ? RivalBladesRules.COLOR_AZURE : RivalBladesRules.COLOR_CRIMSON;
        RivalBladeCombat.broadcastCombatFx(self.serverLevel(), self.getUUID(),
                RivalBladeCombatFxS2CPacket.FX_HEAVY, color, anchor, self.getLookAngle(), 0.0F);
        self.playNotifySound(SoundEvents.WITHER_SPAWN, SoundSource.PLAYERS, 0.55F, 1.35F);
        self.playNotifySound(SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.60F, 1.45F);
    }

    /** 获取玩家水平面单位朝向向量（极低/仰角退化时回落到 +Z）。 */
    private static Vec3 horizontalForward(ServerPlayer player) {
        Vec3 look = player.getLookAngle();
        Vec3 horiz = new Vec3(look.x, 0.0D, look.z);
        return horiz.lengthSqr() < 1e-4D ? new Vec3(0.0D, 0.0D, 1.0D) : horiz.normalize();
    }
    /**
     * 指令强制把两名玩家锁成一对宿敌（例如 {@code /changeRole <a> rival_blades <b>}）。
     *
     * <p>与开局自动配对（{@link #initializeMatchPairs}）使用完全相同的初始化流程：重置战斗状态、
     * 记录 {@link RivalBladesRoleData#rivalUuid}、穿上披风、按开局人数发放初始护盾与长刀。
     * 之后所有仇恨判定（伤害、枪械瞄准、地面区域、胜者结算）都只认这条配对关系，
     * 因此这里绑定的两人会一直互相锁定为唯一的仇人。</p>
     *
     * <p>调用前两名玩家必须已经拥有「对立双刀」职业（先 {@code changeRole} 再绑定），
     * 否则重新分配职业会重建 RoleData，把这里写入的配对关系冲掉。</p>
     *
     * @param a    红刃一方，写入 {@code a -> b} 的仇恨
     * @param b    蓝刃一方，写入 {@code b -> a} 的仇恨
     * @param side 第一个参数 {@code a} 的阵营位（0 = 红刃，1 = 蓝刃）
     */
    public static void bindDuelPair(ServerPlayer a, ServerPlayer b, int side) {
        ServerLevel level = a.serverLevel();
        int startingCount = Math.max(1, SREGameWorldComponent.KEY.get(level).getStartingPlayerCount());
        if (startingCount <= 1) {
            startingCount = Math.max(1, level.players().size());
        }
        bindOneSide(a, b, side & 1, startingCount);
        bindOneSide(b, a, (side + 1) & 1, startingCount);
        if (GameUtils.isGameStarted) RivalBladesArena.enterPair(a, b);
        syncAll(level);
    }

    /** 写入单侧的宿敌配对与开局装备（配对双方各调用一次，互为镜像）。 */
    private static void bindOneSide(
            ServerPlayer self, ServerPlayer rival, int side, int startingPlayerCount) {
        RivalBladesRoleData data = RoleData.getNullable(RivalBladesRoleData.class, self);
        if (data == null) {
            return;
        }
        data.resetForMatch();
        data.side = side;
        data.rivalUuid = rival.getUUID();
        data.wearingCloak = true;
        data.sync();

        removeAttackSpeedModifier(self);
        RivalBladeCombat.setShieldsAndVirtualHealth(self,
                RivalBladesRules.initialShields(startingPlayerCount), true);
        giveInitialLongblade(self);
    }

    /** 在原槽替换觉醒武器，不占用额外背包空间。 */
    public static void selectWeapon(ServerPlayer player, int ordinal) {
        var kinds = RivalDuelWeaponItem.Kind.values();
        if (ordinal < 0 || ordinal >= kinds.length || !GameUtils.isGameStarted
                || !GameUtils.isPlayerAliveAndSurvival(player) || !isDueling(player)
                || player.hasEffect(ModEffects.INVENTORY_BANED) || player.isUsingItem()
                || RivalBladeClashManager.isInClash(player.getUUID())) return;
        var data = RoleData.getNullable(RivalBladesRoleData.class, player);
        if (data == null || data.rivalUuid == null || data.tournamentCandidate) return;
        var inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack current = inventory.getItem(i);
            if (!RivalDuelWeaponItem.isAwakenedDuelWeapon(current)) continue;
            if (current.is(kinds[ordinal].item())) return;
            inventory.setItem(i, kinds[ordinal].item().getDefaultInstance());
            RivalBladeCombat.clearLungeFor(player.getUUID());
            player.resetAttackStrengthTicker();
            data.comboStep = 0;
            data.comboResetAt = 0L;
            data.sync();
            player.inventoryMenu.broadcastChanges();
            return;
        }
    }

    /**
     * 发放「对立双刃」的初始长刀。
     *
     * <p>开局、换职业、补配发放的都是「觉醒」长刀（{@code INITIAL_ITEMS_MAP} 登记的默认形态）；
     * 白板长刀只属于击败宿敌之后的状态，由 {@code onRivalDefeated} 单独发放。
     * 若背包里残留白板长刀，这里会把它换回觉醒形态；胜出后的玩家则反向校正为白板长刀。</p>
     */
    private static void giveInitialLongblade(ServerPlayer player) {
        RivalBladesRoleData data = RoleData.getNullable(RivalBladesRoleData.class, player);
        if (data != null && data.phase != RivalBladesRoleData.Phase.DUELING) {
            giveBlankLongblade(player);
            return;
        }
        // 已在背包切换过武器的玩家无需再发一把长刀。
        // 但通用开局流程可能先发了一把白板长刀（白板只属于击败宿敌之后的状态），
        // 这种必须就地换成觉醒形态，否则开局拿到的是白板刀。
        boolean replacedBlank = false;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack stack = player.getInventory().getItem(i);
            if (stack.isEmpty() || !stack.is(ModItems.RIVAL_LONGBLADE) || !RivalLongbladeItem.isBlank(stack)) {
                continue;
            }
            player.getInventory().setItem(i, ModItems.RIVAL_LONGBLADE.getDefaultInstance());
            replacedBlank = true;
            break;
        }
        if (!replacedBlank && player.getInventory().contains(RivalDuelWeaponItem::isAwakenedDuelWeapon)) {
            return;
        }
        if (!replacedBlank) {
            RoleInitialItems.addInitialItemsForRole(player, ModRoles.RIVAL_BLADES);
        }
        player.inventoryMenu.broadcastChanges();
    }

    /**
     * 发放 / 修正「白板长刀」——击败宿敌后（含阵营抉择之后）的专属形态。
     *
     * <p>
     * 唤醒流程只看「背包里有没有长刀」，不区分觉醒 / 白板，所以这里必须保证：
     * <ul>
     * <li>背包里已有的觉醒长刀就地转成白板（而不是再塞一把，避免出现两把刀）；</li>
     * <li>已经拿着白板刀就什么都不做（重复调用安全：决胜结算、重连补发都会走到这里）；</li>
     * <li>一把都没有时按白板形态补发，走通用插入逻辑，背包满了会掉在脚下而不是消失。</li>
     * </ul>
     */
    private static void giveBlankLongblade(ServerPlayer player) {
        boolean found = false;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack stack = player.getInventory().getItem(i);
            if (!(stack.getItem() instanceof RivalLongbladeItem)) {
                continue;
            }
            found = true;
            if (!RivalLongbladeItem.isBlank(stack)) {
                player.getInventory().setItem(i, RivalLongbladeItem.createBlankStack());
            }
        }
        if (!found) {
            ItemStack blank = RivalLongbladeItem.createBlankStack();
            if (!MCItemsUtils.insertStackInFreeSlot(player, blank)) {
                player.drop(blank, false);
            }
        }
        player.inventoryMenu.broadcastChanges();
    }

    /**
     * 清空背包，只保留「白板长刀」以及开局发到的钥匙与信件。
     *
     * <p>
     * 决胜结算与阵营抉择都必须走这里，否则背包里会残留不该有的道具：
     * <ul>
     * <li>胜出到选阵营之间，玩家可能捡到宿敌死亡掉落（粘液弹 / 燃烧弹 / 手雷 / 左轮）；</li>
     * <li>换职业、重连补发、难民压制回位等流程会重跑初始物品，可能塞回别的道具；</li>
     * <li>胜出后不再发放任何战术道具，背包里只应该剩下一把白板长刀。</li>
     * </ul>
     * 钥匙与信件是开局就该带在身上的通行凭证，清包时原样留下（连同钥匙上的房间名 Lore）。
     * </p>
     */
    private static void clearToBlankLongblade(ServerPlayer player) {
        // 先备份要保留的物品：clearContent 之后钥匙上的 Lore 会一起丢失
        List<ItemStack> keep = new ArrayList<>();
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack stack = player.getInventory().getItem(i);
            if (!stack.isEmpty() && isKeptAfterWin(stack)) {
                keep.add(stack.copy());
            }
        }
        player.getInventory().clearContent();
        for (ItemStack stack : keep) {
            if (!MCItemsUtils.insertStackInFreeSlot(player, stack)) {
                player.drop(stack, false);
            }
        }
        // 白板长刀：清包后背包里必然没有长刀，这里按白板形态补发一把
        giveBlankLongblade(player);
        player.inventoryMenu.broadcastChanges();
    }

    /** 胜出清包时需要保留下来的物品：开局钥匙与开局信件。 */
    private static boolean isKeptAfterWin(ItemStack stack) {
        return stack.is(TMMItems.KEY) || stack.is(TMMItems.LETTER);
    }

    /**
     * 战斗技能是否已随对局时间解锁（用于技能可见性/HUD）：仅在决斗阶段按阶位判断。
     * 与各技能 handler 内的 {@code unlockedTier} 门槛保持一致。
     */
    private static boolean isCombatSkillUnlocked(Player player, int requiredTier) {
        RivalBladesRoleData data = RoleData.getNullable(RivalBladesRoleData.class, player);
        if (data == null || data.phase != RivalBladesRoleData.Phase.DUELING) {
            return false;
        }
        return data.unlockedTier >= requiredTier;
    }

    /** 难民亡命徒登场：所有快照保存后将对立双刀切入旁观模式，不触发宿敌死亡结算。 */
    public static void suspendForRefugee(ServerPlayer player) {
        if (!isRivalBlade(player)) {
            return;
        }
        RivalBladesRoleData data = RoleData.getNullable(RivalBladesRoleData.class, player);
        if (data != null) {
            updateRefugee(player, data, true);
        }
    }

    public static boolean refugeeActive(Player player) {
        return RefugeeComponent.KEY.get(player.level()).isAnyRevivals;
    }

    private static boolean updateRefugee(ServerPlayer p, RivalBladesRoleData d, boolean active) {
        boolean pending = d.refugee.pending();
        RivalBladesRefugeeState.Action action = d.refugee.update(
                GameUtils.isGameStarted, active,
                p.isAlive() && GameUtils.isPlayerAliveAndSurvival(p),
                p.isSpectator(),
                p.gameMode.getGameModeForPlayer().getId());
        if (action == RivalBladesRefugeeState.Action.SUSPEND) {
            RivalBladeClashManager.cancelForPlayer(p);
            RivalBladeCombat.clearLungeFor(p.getUUID());
            if (!pending) {
                CompoundTag anchor = d.refugeeReturn;
                anchor.putString("Dimension", p.level().dimension().location().toString());
                anchor.putDouble("X", p.getX());
                anchor.putDouble("Y", p.getY());
                anchor.putDouble("Z", p.getZ());
                anchor.putFloat("Yaw", p.getYRot());
                anchor.putFloat("Pitch", p.getXRot());
            }
            p.closeContainer();
            p.stopUsingItem();
            p.stopRiding();
            p.stopSleeping();
            p.setCamera(p);
            p.setGameMode(GameType.SPECTATOR);
            io.wifi.starrailexpress.compat.TrainVoicePlugin.resetPlayer(p.getUUID());
            p.displayClientMessage(Component.translatable("message.noellesroles.rival_blades.refugee_suspended")
                    .withStyle(ChatFormatting.YELLOW), true);
            d.sync();
            syncAll(p.serverLevel());
        } else if (action == RivalBladesRefugeeState.Action.RESUME) {
            CompoundTag anchor = d.refugeeReturn;
            ResourceLocation dimId = ResourceLocation.tryParse(anchor.getString("Dimension"));
            ServerLevel targetLevel = dimId == null ? null : p.getServer().getLevel(
                    ResourceKey.create(Registries.DIMENSION, dimId));
            p.setCamera(p);
            p.stopRiding();
            p.setDeltaMovement(0.0, 0.0, 0.0);
            p.fallDistance = 0.0F;
            if (!RivalBladesArena.returnToDuel(p, targetLevel != null ? targetLevel : p.serverLevel())) {
                if (targetLevel != null && anchor.contains("X")) {
                    p.teleportTo(targetLevel, anchor.getDouble("X"), anchor.getDouble("Y"), anchor.getDouble("Z"),
                            Set.of(), anchor.getFloat("Yaw"), anchor.getFloat("Pitch"));
                } else {
                    GameUtils.teleportBackToRoom(p);
                }
            }
            p.setGameMode(GameType.byId(d.refugee.returnGameType()));
            d.refugeeReturn = new CompoundTag();
            io.wifi.starrailexpress.compat.TrainVoicePlugin.resetPlayer(p.getUUID());
            p.displayClientMessage(Component.translatable("message.noellesroles.rival_blades.refugee_resumed")
                    .withStyle(ChatFormatting.GREEN), true);
            d.sync();
            syncAll(p.serverLevel());
        } else if (pending != d.refugee.pending()) {
            d.refugeeReturn = new CompoundTag();
            d.sync();
        }
        return active || d.refugee.pending();
    }

    private static void breakStealth(ServerPlayer player) {
        if (!isRivalBlade(player)) return;
        var data = RoleData.getNullable(RivalBladesRoleData.class, player);
        if (data == null || !data.isNeutralWinner()) return;
        stopStealth(player, data);
        data.stealthReadyAt = player.level().getGameTime() + 60 * 20;
        data.sync();
    }

    private static void stopStealth(ServerPlayer player, RivalBladesRoleData data) {
        var effect = player.getEffect(MobEffects.INVISIBILITY);
        if (data.crouchTicks >= 20 && effect != null && effect.getAmplifier() == 0
                && !effect.isInfiniteDuration() && effect.getDuration() <= 3) {
            player.removeEffect(MobEffects.INVISIBILITY);
        }
        data.crouchTicks = 0;
    }

    public static void tick(ServerPlayer player, RivalBladesRoleData data) {
        ServerLevel level = player.serverLevel();
        long gameTime = level.getGameTime();
        Long lastWorldTick = LAST_WORLD_TICK.get(level.dimension().location());
        if (lastWorldTick == null || lastWorldTick != gameTime) {
            LAST_WORLD_TICK.put(level.dimension().location(), gameTime);
            RivalBladeClashManager.tick(level);
            RivalBladeCombat.tickLunges(level);
        }

        if (updateRefugee(player, data, refugeeActive(player))) {
            return;
        }
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(level);
        if (!GameUtils.isGameStarted || game.getGameStatus() != SREGameWorldComponent.GameStatus.ACTIVE
                || !GameUtils.isPlayerAliveAndSurvival(player)) {
            return;
        }

        // 自带无碰撞：由职业常驻维持，重连 / 效果被清除后自动补回
        ensureNoCollide(player);
        if (data.isNeutralWinner()) {
            if (!player.isShiftKeyDown() || gameTime < data.stealthReadyAt || player.hasEffect(ModEffects.SKILL_BANED)) {
                stopStealth(player, data);
            } else if (++data.crouchTicks >= 20) {
                player.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 3, 0, false, false, false));
            }
        }

        if (data.phase == RivalBladesRoleData.Phase.DUELING) {
            tickDueling(player, data, level, game, gameTime);
        } else if (data.phase == RivalBladesRoleData.Phase.WON_PENDING_FACTION) {
            if (gameTime % 20L == 0L) {
                sendFactionScreen(player, false);
            }
        }
    }

    /**
     * 维持「对立双刀」自带的 {@link ModEffects#NO_COLLIDE} 无碰撞效果。
     *
     * <p>剩余时间不足时续期即可，不每 tick 重新施加（避免效果图标闪烁与冗余同步）。</p>
     */
    private static void ensureNoCollide(ServerPlayer player) {
        MobEffectInstance current = player.getEffect(ModEffects.NO_COLLIDE);
        if (current != null && current.getDuration() > NO_COLLIDE_REFRESH_THRESHOLD) {
            return;
        }
        if (current == null) {
            player.addEffect(new MobEffectInstance(ModEffects.NO_COLLIDE,
                    NO_COLLIDE_DURATION_TICKS, 0, false, false, false));
        } else {
            current.update(new MobEffectInstance(ModEffects.NO_COLLIDE,
                    NO_COLLIDE_DURATION_TICKS, 0, false, false, false));
        }
    }

    private static void tickDueling(
            ServerPlayer player, RivalBladesRoleData data, ServerLevel level,
            SREGameWorldComponent game, long gameTime) {
        // 检查宿敌是否已不存在或已阵亡
        if (!checkRivalAliveOrTriggerWin(player, data, level, game)) {
            return;
        }

        // 锦标赛轮空候选不参与对决：不发光、不推进技能计时、不触发脱战惩罚
        if (data.tournament && (data.tournamentCandidate || data.rivalUuid == null)) {
            return;
        }

        // 双方全程发光（锦标赛改由客户端 CommonInstinctEvents 仅高亮各自目标）
        if (!data.tournament && gameTime % 20L == 0L) {
            player.addEffect(new MobEffectInstance(MobEffects.GLOWING, 40, 0, false, false, false));
        }

        boolean paused = SREGameTimeComponent.KEY.get(level).isTimeFrozen()
                || player.hasEffect(ModEffects.SAFE_TIME)
                || !game.isSkillAvailable;
        if (paused) {
            return;
        }

        // 随时间推移解锁各项战斗技能与属性强化
        data.duelElapsedTicks++;
        int newTier = RivalBladesRules.unlockTierForTicks(data.duelElapsedTicks);
        if (newTier > data.unlockedTier) {
            for (int t = data.unlockedTier + 1; t <= newTier; t++) {
                announceTierUnlock(player, t);
            }
            data.unlockedTier = newTier;
            applyAttackSpeedModifier(player, RivalBladesRules.attackSpeedBonusForTier(newTier));
            data.sync();
        }

        // 持续战斗累积解锁战术道具（粘液弹 → 燃烧弹 → 手雷 → 枪 → 循环补给）
        boolean inCombat = data.inClash
                || (data.lastCombatGameTime >= 0L
                        && gameTime - data.lastCombatGameTime <= RivalBladesRules.COMBAT_ENGAGE_WINDOW_TICKS);
        if (inCombat) {
            data.outOfCombatTicks = 0;
            data.combatActiveTicks++;
            tickCombatItemRewards(player, data);
        } else if (data.duelElapsedTicks >= RivalBladesRules.GRACE_TICKS) {
            data.outOfCombatTicks++;
            if (data.outOfCombatTicks == 400) {
                player.displayClientMessage(Component.translatable(
                        "message.noellesroles.rival_blades.decay_soon")
                        .withStyle(ChatFormatting.YELLOW), true);
            }
            if (RivalBladesRules.shouldApplyDecay(data.duelElapsedTicks, data.outOfCombatTicks)) {
                player.displayClientMessage(Component.translatable(
                        "message.noellesroles.rival_blades.decay_triggered")
                        .withStyle(ChatFormatting.DARK_RED), true);
                RivalBladeCombat.applyRivalVirtualDamage(player, null,
                        RivalBladesRules.OUT_OF_COMBAT_DAMAGE, RivalBladeCombat.DEATH_REASON_DECAY);
            }
        }

        if (gameTime % 20L == 0L) {
            data.sync();
        }
    }

    private static boolean checkRivalAliveOrTriggerWin(
            ServerPlayer player, RivalBladesRoleData data, ServerLevel level, SREGameWorldComponent game) {
        // 锦标赛：目标只由模式统一重新分配，这里不判断胜负，也绝不调用对立双刃的获胜结算
        if (data.tournament) {
            return true;
        }
        if (data.rivalUuid == null) {
            // 开局事件可能因为时序（重连、模式切换、角色重分配）错过配对，
            // 这里每次都先尝试补配一次，只有确实找不到任何可配对的宿敌时才进入宽限计时，
            // 避免「普通进游戏就直接判定胜利」。
            if (tryRepairRivalPair(player, data, level, game)) {
                data.soloGraceTicks = 0;
                return true;
            }
            data.soloGraceTicks++;
            if (data.soloGraceTicks >= RivalBladesRules.SOLO_GRACE_TICKS) {
                onRivalDefeated(player, false);
                return false;
            }
            return true;
        }
        ServerPlayer rival = level.getServer().getPlayerList().getPlayer(data.rivalUuid);
        boolean rivalStillValid = rival != null
                && rival.serverLevel() == level
                && game.isRole(rival, ModRoles.RIVAL_BLADES)
                && (GameUtils.isPlayerAliveAndSurvival(rival) || refugeeActive(rival));
        if (!rivalStillValid) {
            // 宿敌掉线 / 被改角色时，如果场上还有另一名尚未成对的对立双刃，就先补配，
            // 不能仅因为「暂时读不到对方实体」就判自己获胜。
            if (rival == null && tryRepairRivalPair(player, data, level, game)) {
                data.soloGraceTicks = 0;
                return true;
            }
            onRivalDefeated(player, false);
            return false;
        }
        return true;
    }

    /**
     * 为尚未成对的对立双刃补找一个宿敌。
     *
     * <p>只在「当前没有有效宿敌」时调用。优先找同样没有宿敌的双刃，其次找宿敌指向自己但自己尚未回填的一方；
     * 找到后沿用 {@link #initializeMatchPairs} 的同一套初始化（护盾、长刀、披风、阵营色），
     * 保证补配后的状态与开局正常配对完全一致。</p>
     *
     * @return {@code true} 表示补配成功（{@code data.rivalUuid} 已写入）
     */
    private static boolean tryRepairRivalPair(
            ServerPlayer self, RivalBladesRoleData data, ServerLevel level, SREGameWorldComponent game) {
        if (self == null || data == null || level == null || game == null
                || data.rivalUuid != null || data.tournament) {
            return false;
        }
        ServerPlayer candidate = null;
        for (ServerPlayer other : level.players()) {
            if (other == self || !game.isRole(other, ModRoles.RIVAL_BLADES)
                    || !GameUtils.isPlayerAliveAndSurvival(other)) {
                continue;
            }
            RivalBladesRoleData otherData = RoleData.getNullable(RivalBladesRoleData.class, other);
            if (otherData == null || otherData.phase != RivalBladesRoleData.Phase.DUELING
                    || otherData.rivalUuid != null || otherData.tournament) {
                continue;
            }
            candidate = other;
            break;
        }
        if (candidate == null) {
            return false;
        }
        RivalBladesRoleData candidateData = RoleData.getNullable(RivalBladesRoleData.class, candidate);
        if (candidateData == null) {
            return false;
        }

        int startingCount = Math.max(1, game.getStartingPlayerCount());
        data.side = 0;
        data.rivalUuid = candidate.getUUID();
        data.wearingCloak = true;
        data.soloGraceTicks = 0;
        data.sync();

        candidateData.side = 1;
        candidateData.rivalUuid = self.getUUID();
        candidateData.wearingCloak = true;
        candidateData.soloGraceTicks = 0;
        candidateData.sync();

        for (ServerPlayer blade : new ServerPlayer[] { self, candidate }) {
            RivalBladeCombat.setShieldsAndVirtualHealth(blade,
                    RivalBladesRules.initialShields(startingCount), true);
            giveInitialLongblade(blade);
        }
        RivalBladesArena.enterPair(self, candidate);

        self.displayClientMessage(
                Component.translatable("message.noellesroles.rival_blades.pair_repaired")
                        .withStyle(ChatFormatting.GOLD), true);
        candidate.displayClientMessage(
                Component.translatable("message.noellesroles.rival_blades.pair_repaired")
                        .withStyle(ChatFormatting.GOLD), true);
        syncAll(level);
        return true;
    }

    private static void tickCombatItemRewards(ServerPlayer player, RivalBladesRoleData data) {
        // 第 1 / 第 2 槽位固定是「粘液弹 → 燃烧弹」，只是两者的先后顺序每局随机决定，
        // 因此每局既能先拿到粘液弹、也能先拿到燃烧弹。
        if (data.itemGrantStage == 0 && data.combatActiveTicks >= RivalBladesRules.ITEM_SLIME_TICKS) {
            data.itemGrantStage = 1;
            boolean slimeFirst = RivalBladesRules.rollSlimeFirst(data.slimeFirst, player.getRandom());
            if (data.slimeFirst == null) {
                data.slimeFirst = slimeFirst;
            }
            grantRandomizedGrenade(player, slimeFirst);
            data.sync();
        } else if (data.itemGrantStage == 1
                && data.combatActiveTicks >= RivalBladesRules.ITEM_INCENDIARY_TICKS) {
            data.itemGrantStage = 2;
            boolean slimeFirst = data.slimeFirst != null
                    ? data.slimeFirst
                    : RivalBladesRules.rollSlimeFirst(data.slimeFirst, player.getRandom());
            grantRandomizedGrenade(player, !slimeFirst);
            data.sync();
        } else if (data.itemGrantStage == 2 && data.combatActiveTicks >= RivalBladesRules.ITEM_GRENADE_TICKS) {
            data.itemGrantStage = 3;
            RivalBladeCombat.grantTacticalItem(player, TMMItems.GRENADE.getDefaultInstance(),
                    "message.noellesroles.rival_blades.grant_grenade");
            data.sync();
        } else if (data.itemGrantStage == 3 && data.combatActiveTicks >= RivalBladesRules.ITEM_GUN_TICKS) {
            data.itemGrantStage = 4;
            RivalBladeCombat.grantTacticalItem(player, TMMItems.REVOLVER.getDefaultInstance(),
                    "message.noellesroles.rival_blades.grant_gun");
            data.sync();
        } else if (data.itemGrantStage >= 4) {
            data.replenishTimerTicks++;
            if (data.replenishTimerTicks >= RivalBladesRules.ITEM_REPLENISH_INTERVAL_TICKS) {
                data.replenishTimerTicks = 0;
                for (ItemStack candidate : RivalBladeCombat.replenishCandidates()) {
                    if (!player.getInventory().contains(s -> s.is(candidate.getItem()))) {
                        RivalBladeCombat.grantTacticalItem(player, candidate,
                                "message.noellesroles.rival_blades.grant_replenish");
                        break;
                    }
                }
            }
        }
    }

    /**
     * 发放随机到的战术手雷（粘液弹 / 燃烧弹中的一种），并给出对应的奖励提示。
     *
     * @param slime {@code true} 发放粘液弹，{@code false} 发放燃烧弹
     */
    private static void grantRandomizedGrenade(ServerPlayer player, boolean slime) {
        ItemStack stack = slime
                ? ModItems.SLIME_GRENADE.getDefaultInstance()
                : ModItems.INCENDIARY_GRENADE.getDefaultInstance();
        String key = slime
                ? "message.noellesroles.rival_blades.grant_slime"
                : "message.noellesroles.rival_blades.grant_incendiary";
        RivalBladeCombat.grantTacticalItem(player, stack, key);
    }

    private static void announceTierUnlock(ServerPlayer player, int tier) {
        String key = switch (tier) {
            case 1 -> "message.noellesroles.rival_blades.unlock_tier_1";
            case 2 -> "message.noellesroles.rival_blades.unlock_tier_2";
            case 3 -> "message.noellesroles.rival_blades.unlock_tier_3";
            case 4 -> "message.noellesroles.rival_blades.unlock_tier_4";
            case 5 -> "message.noellesroles.rival_blades.unlock_tier_5";
            default -> null;
        };
        if (key != null) {
            player.displayClientMessage(Component.translatable(key).withStyle(ChatFormatting.GOLD), true);
            player.playNotifySound(SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.8F, 1.25F);
        }
    }

    private static void handlePossibleRivalDeath(ServerPlayer victim, @Nullable ServerPlayer killer) {
        removeAttackSpeedModifier(victim);
        RivalBladeClashManager.cancelForPlayer(victim);
        RivalBladeCombat.clearLungeFor(victim.getUUID());
        ServerLevel level = victim.serverLevel();
        if (refugeeActive(victim)) {
            return;
        }
        // 锦标赛：击杀与配对完全交给模式处理（补盾、换目标），绝不走对立双刃的获胜结算
        RivalBladesRoleData victimTournamentData = RoleData.getNullable(RivalBladesRoleData.class, victim);
        if (victimTournamentData != null && victimTournamentData.tournament) {
            RivalBladesTournamentGameMode.handleKill(victim, killer);
            return;
        }
        RivalBladesRoleData victimData = RoleData.getNullable(RivalBladesRoleData.class, victim);
        if (victimData == null || victimData.rivalUuid == null) {
            return;
        }
        ServerPlayer rival = level.getServer().getPlayerList().getPlayer(victimData.rivalUuid);
        if (rival != null && rival != victim && GameUtils.isPlayerAliveAndSurvival(rival)) {
            RivalBladesRoleData rivalData = RoleData.getNullable(RivalBladesRoleData.class, rival);
            if (rivalData != null && rivalData.phase == RivalBladesRoleData.Phase.DUELING) {
                boolean directKill = killer != null && killer.getUUID().equals(rival.getUUID());
                // 死者位置要在尸体 / 死亡粒子结算前抓取，用于决胜瞬间的死亡粒子爆发
                Vec3 loserPos = victim.position();
                onRivalDefeated(rival, directKill, loserPos);
            }
        }
        syncAll(level);
    }

    /** 宿敌死亡或不存在时：清空背包与战斗技能，仅留白板长刀，全图播报胜者并弹出阵营抉择界面。 */
    public static void onRivalDefeated(ServerPlayer winner, boolean directKill) {
        onRivalDefeated(winner, directKill, null);
    }

    /**
     * 宿敌死亡或不存在时的结算入口。
     *
     * @param loserPos 宿敌倒下（或消失）时的位置；非空时在该点爆发死亡粒子，并在胜者身边放出礼花
     */
    public static void onRivalDefeated(ServerPlayer winner, boolean directKill, @Nullable Vec3 loserPos) {
        RivalBladesRoleData data = RoleData.getNullable(RivalBladesRoleData.class, winner);
        if (data == null || data.phase != RivalBladesRoleData.Phase.DUELING) {
            return;
        }
        if (data.tournament
                || SREGameWorldComponent.KEY.get(winner.serverLevel()).getGameMode() instanceof RivalBladesTournamentGameMode) {
            return;
        }
        ServerLevel level = winner.serverLevel();
        RivalBladeClashManager.cancelForPlayer(winner);
        RivalBladeCombat.clearLungeFor(winner.getUUID());
        removeAttackSpeedModifier(winner);

        data.phase = RivalBladesRoleData.Phase.WON_PENDING_FACTION;
        data.inClash = false;
        data.parryUntil = 0L;
        data.parryPerfectUntil = 0L;
        data.dodgeIFramesUntil = 0L;
        data.staggerUntil = 0L;
        data.outOfCombatTicks = 0;
        data.unlockedTier = 0;
        data.comboStep = 0;
        data.comboResetAt = 0L;
        data.heavyReadyUntil = 0L;
        RivalBladeCombat.clearLungeFor(winner.getUUID());
        data.clashCooldownUntil = 0L;
        data.parryCooldownUntil = 0L;

        // 清空全部道具与状态，仅保留白板长刀
        // 直接发白板长刀：{@code INITIAL_ITEMS_MAP} 里登记的是觉醒形态，
        // 用它发完再替换会多一步，而且一旦替换漏掉就会出现「胜出后还拿着觉醒刀」。
        clearToBlankLongblade(winner);
        winner.removeEffect(MobEffects.GLOWING);

        // 胜出后不保留护盾，仅把虚拟血量回满到无盾上限
        RivalBladeCombat.setShieldsAndVirtualHealth(winner, 0, true);
        data.sync();
        syncAll(level);

        Component banner = Component.translatable(
                directKill ? "message.noellesroles.rival_blades.winner_broadcast_kill"
                        : "message.noellesroles.rival_blades.winner_broadcast_gone",
                winner.getDisplayName()).withStyle(ChatFormatting.GOLD);
        for (ServerPlayer viewer : level.players()) {
            BroadcastCommand.BroadcastMessage(viewer, banner, 100);
            viewer.sendSystemMessage(banner);
            viewer.playNotifySound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.MASTER, 0.75F, 1.0F);
        }

        // 决胜演出：死者身上爆发死亡粒子，胜者身边放出礼花与光柱，并广播一次全局胜利声光
        int winnerColor = data.side == 1 ? RivalBladesRules.COLOR_AZURE : RivalBladesRules.COLOR_CRIMSON;
        RivalBladeFx.victory(level, winner, loserPos != null ? loserPos : winner.position(), winnerColor);
        RivalBladesArena.leaveWinner(winner);

        sendFactionScreen(winner, true);
    }

    /** 击败宿敌后使用「角争」技能：使场上所有存活玩家发光 5 秒。 */
    public static boolean activateJiaoZheng(ServerPlayer caster) {
        ServerLevel level = caster.serverLevel();
        for (ServerPlayer target : level.players()) {
            if (GameUtils.isPlayerAliveAndSurvival(target)) {
                target.addEffect(new MobEffectInstance(
                        MobEffects.GLOWING, RivalBladesRules.JIAO_ZHENG_GLOW_TICKS, 0, false, false, false));
            }
        }
        level.playSound(null, caster.getX(), caster.getY() + 1.0, caster.getZ(),
                SoundEvents.BELL_RESONATE, SoundSource.PLAYERS, 1.3F, 1.15F);
        caster.displayClientMessage(Component.translatable("message.noellesroles.rival_blades.jiao_zheng_used")
                .withStyle(ChatFormatting.GOLD), true);
        return true;
    }

    public static void sendFactionScreen(ServerPlayer player, boolean openScreen) {
        ServerLevel level = player.serverLevel();
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(level);
        int civCount = 0;
        int killerCount = 0;
        int neutralCount = 0;
        for (ServerPlayer other : level.players()) {
            if (other == player || !GameUtils.isPlayerAliveAndSurvival(other)) {
                continue;
            }
            SRERole role = game.getAllegianceRole(other);
            if (role == null) {
                continue;
            }
            if (role == ModRoles.RIVAL_BLADES) {
                RivalBladesRoleData od = RoleData.getNullable(RivalBladesRoleData.class, other);
                if (od != null && od.phase == RivalBladesRoleData.Phase.WON_DECIDED) {
                    switch (od.chosenFaction) {
                        case CIVILIAN -> civCount++;
                        case KILLER -> killerCount++;
                        case NEUTRAL -> neutralCount++;
                        case NONE -> neutralCount++;
                    }
                } else {
                    neutralCount++;
                }
                continue;
            }
            if (RoleTeam.isKillerTeamReal(role)) {
                killerCount++;
            } else if (RoleTeam.isInnocentCamp(role)) {
                civCount++;
            } else if (RoleTeam.NEUTRAL.matches(role)) {
                neutralCount++;
            }
        }
        ServerPlayNetworking.send(player,
                new RivalBladesOpenFactionS2CPacket(civCount, killerCount, neutralCount, openScreen));
    }

    public static void handleChooseFaction(ServerPlayer player, int factionOrdinal) {
        if (player == null || !isRivalBlade(player) || !GameUtils.isPlayerAliveAndSurvival(player)) {
            return;
        }
        RivalBladesRoleData data = RoleData.getNullable(RivalBladesRoleData.class, player);
        if (data == null || data.phase != RivalBladesRoleData.Phase.WON_PENDING_FACTION) {
            return;
        }
        RivalBladesRoleData.ChosenFaction chosen = switch (factionOrdinal) {
            case 1 -> RivalBladesRoleData.ChosenFaction.CIVILIAN;
            case 2 -> RivalBladesRoleData.ChosenFaction.KILLER;
            case 3 -> RivalBladesRoleData.ChosenFaction.NEUTRAL;
            default -> RivalBladesRoleData.ChosenFaction.NONE;
        };
        if (chosen == RivalBladesRoleData.ChosenFaction.NONE) {
            return;
        }

        data.chosenFaction = chosen;
        if (chosen == RivalBladesRoleData.ChosenFaction.NEUTRAL) {
            SREArmorPlayerComponent.KEY.get(player).addArmor();
        }
        data.phase = RivalBladesRoleData.Phase.WON_DECIDED;
        if (chosen == RivalBladesRoleData.ChosenFaction.KILLER) {
            SREPlayerShopComponent.KEY.get(player).setBalance(RivalBladesRules.KILLER_INITIAL_COINS);
            player.displayClientMessage(Component.translatable("message.noellesroles.rival_blades.chose_killer")
                    .withStyle(ChatFormatting.RED), false);
        } else {
            String key = chosen == RivalBladesRoleData.ChosenFaction.CIVILIAN
                    ? "message.noellesroles.rival_blades.chose_civilian"
                    : "message.noellesroles.rival_blades.chose_neutral";
            player.displayClientMessage(Component.translatable(key).withStyle(ChatFormatting.GREEN), false);
        }
        // 选完阵营后背包只保留白板长刀：
        // 1) 有些流程（换职业、重连补发、难民压制回位）会重跑初始物品，把白板换回觉醒形态；
        // 2) 胜出到选阵营之间玩家可能捡到宿敌死亡掉落；
        // 这里统一清干净，保证「胜出并选完阵营」之后身上只有白板长刀，
        // 也不会再由任何技能 / tick 补发战术道具。
        clearToBlankLongblade(player);
        player.playNotifySound(SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 1.0F, 1.0F);
        data.sync();
        syncAll(player.serverLevel());

        Component faction = Component.translatable("screen.noellesroles.rival_blades.faction_"
                + chosen.name().toLowerCase(Locale.ROOT));
        Component banner = Component.translatable("message.noellesroles.rival_blades.faction_broadcast",
                player.getDisplayName(), faction).withStyle(ChatFormatting.GOLD);
        for (ServerPlayer viewer : player.serverLevel().players()) {
            BroadcastCommand.BroadcastMessage(viewer, banner, 100);
            viewer.sendSystemMessage(banner);
        }
    }

    /** 白板长刀真正击杀玩家后，写入 30 秒原版物品冷却，并同步到客户端。 */
    private static void applyBlankLongbladeKillCooldown(ServerPlayer killer) {
        if (!GameUtils.isPlayerAliveAndSurvival(killer)) {
            return;
        }
        ItemStack weapon = killer.getMainHandItem();
        if (weapon.is(ModItems.RIVAL_LONGBLADE) && RivalLongbladeItem.isBlank(weapon)) {
            killer.getCooldowns().addCooldown(ModItems.RIVAL_LONGBLADE,
                    RivalBladesRules.BLANK_LONGBLADE_KILL_COOLDOWN_TICKS);
        }
    }

    /**
     * 抉择「杀手阵营」之后，击杀玩家结算击杀赏金。
     *
     * <p>
     * 判定口径：
     * <ul>
     * <li>击杀者必须是自己已抉择杀手阵营的对立双刀（{@link RivalBladesRoleData.ChosenFaction#KILLER}），
     * 仍在对决中的双刀不发放——他们只能打宿敌，赏金从抉择之后才开始算；</li>
     * <li>目标必须是真正被这一下判死的存活玩家（{@link GameUtils#isPlayerEliminated} 为真），
     * 死亡被护盾 / 免死拦下的情况根本不会走到这里；自杀不算；</li>
     * <li>锦标赛模式下所有人都是对立双刀，不参与该赏金。</li>
     * </ul>
     *
     * @param victim 被击杀的玩家
     * @param killer 造成击杀的玩家
     */
    private static void rewardKillerChoiceKill(ServerPlayer victim, ServerPlayer killer) {
        if (victim == null || killer == null || victim == killer) {
            return;
        }
        if (!GameUtils.isPlayerEliminated(victim) || !isRivalBlade(killer)) {
            return;
        }
        RivalBladesRoleData data = RoleData.getNullable(RivalBladesRoleData.class, killer);
        if (data == null || data.tournament
                || data.phase != RivalBladesRoleData.Phase.WON_DECIDED
                || data.chosenFaction != RivalBladesRoleData.ChosenFaction.KILLER) {
            return;
        }
        int reward = RivalBladesRules.KILLER_KILL_REWARD_COINS;
        SREPlayerShopComponent.KEY.get(killer).addToBalance(reward);
        killer.displayClientMessage(Component
                .translatable("message.noellesroles.rival_blades.killer_kill_reward", reward)
                .withStyle(ChatFormatting.GOLD), false);
        killer.playNotifySound(SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.9F, 1.4F);
    }

    private static void applyAttackSpeedModifier(ServerPlayer player, double bonus) {
        AttributeInstance attr = player.getAttribute(Attributes.ATTACK_SPEED);
        if (attr == null) {
            return;
        }
        attr.removeModifier(ATTACK_SPEED_MODIFIER_ID);
        if (bonus > 0.0D) {
            attr.addTransientModifier(new AttributeModifier(
                    ATTACK_SPEED_MODIFIER_ID, bonus, AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
        }
    }

    public static void removeAttackSpeedModifier(ServerPlayer player) {
        AttributeInstance attr = player.getAttribute(Attributes.ATTACK_SPEED);
        if (attr != null) {
            attr.removeModifier(ATTACK_SPEED_MODIFIER_ID);
        }
    }

    public static void syncAll(ServerLevel level) {
        if (level == null) {
            return;
        }
        RivalBladesSyncS2CPacket packet = buildSyncPacket(level);
        for (ServerPlayer viewer : level.players()) {
            ServerPlayNetworking.send(viewer, packet);
        }
    }

    public static void syncToPlayer(ServerPlayer viewer, ServerLevel level) {
        if (viewer != null && level != null) {
            ServerPlayNetworking.send(viewer, buildSyncPacket(level));
        }
    }

    private static RivalBladesSyncS2CPacket buildSyncPacket(ServerLevel level) {
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(level);
        List<RivalBladesSyncS2CPacket.Entry> entries = new ArrayList<>();
        if (game != null && game.isRunning()) {
            long now = level.getGameTime();
            for (ServerPlayer sp : level.players()) {
                if (!game.isRole(sp, ModRoles.RIVAL_BLADES) || !GameUtils.isPlayerAliveAndSurvival(sp)) {
                    continue;
                }
                RivalBladesRoleData data = RoleData.getNullable(RivalBladesRoleData.class, sp);
                if (data == null) {
                    continue;
                }
                entries.add(new RivalBladesSyncS2CPacket.Entry(
                        sp.getUUID(),
                        data.side,
                        data.phase.ordinal(),
                        data.chosenFaction.ordinal(),
                        data.wearingCloak,
                        data.inClash,
                        now <= data.parryUntil,
                        RivalBladesRoleData.ordinalOf(data.slimeFirst)));
            }
        }
        return new RivalBladesSyncS2CPacket(entries);
    }
}
