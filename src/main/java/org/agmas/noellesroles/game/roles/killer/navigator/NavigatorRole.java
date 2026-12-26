package org.agmas.noellesroles.game.roles.killer.navigator;

import io.wifi.starrailexpress.api.NormalRole;
import io.wifi.starrailexpress.api.RoleSkill;
import io.wifi.starrailexpress.api.RoleSkill.RoleSkillContext;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.cca.SREWorldBlackoutComponent;
import io.wifi.starrailexpress.event.AllowGameEnd;
import io.wifi.starrailexpress.event.AllowPlayerWin;
import io.wifi.starrailexpress.event.RoleAllegianceEvents;
import io.wifi.starrailexpress.event.GameplayExtensionEvents;
import io.wifi.starrailexpress.event.SurvivingCountEvents;
import io.wifi.starrailexpress.event.OnKillPlayerTriggered;
import io.wifi.starrailexpress.event.OnPlayerDeathWithKiller;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.GameUtils.WinStatus;
import io.wifi.starrailexpress.game.RoundOverrides;
import io.wifi.starrailexpress.game.ShopContent;
import io.wifi.starrailexpress.game.utils.RoleInstance;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.index.TMMSounds;
import io.wifi.starrailexpress.util.ParticleFx;
import io.wifi.starrailexpress.util.SRENetworkMessageUtils;
import io.wifi.starrailexpress.util.ShopEntry;
import io.wifi.starrailexpress.util.TrueFalseResult;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import org.agmas.harpymodloader.Harpymodloader;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.harpymodloader.events.OnGamePlayerRolesConfirm;
import org.agmas.harpymodloader.modded_murder.RoleAssignmentPool;
import org.agmas.harpymodloader.modifiers.SREModifier;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.content.item.NavigatorLanternItem;
import org.agmas.noellesroles.game.modifier.NRModifiers;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.ReplayEventLog;
import org.agmas.noellesroles.utils.RoleUtils;
import org.agmas.noellesroles.utils.TestRoleHelper;
import org.jetbrains.annotations.NotNull;
import pro.fazeclan.river.stupid_express.StupidExpress;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;

/**
 * 迷航者（Navigator）- 杀手阵营。
 * <p>
 * 开局时会隐藏为带有隐藏修饰符「迷途」的船长，同时绑定生成一名真正的船长。
 * 当场上存活杀手数 ≤ 2 或普通船长击杀迷途船长时转变觉醒为「迷航者」。
 */
public class NavigatorRole extends NormalRole {
    public static final ResourceLocation SKILL_ID = Noellesroles.id("navigator_lost");
    public static final double SKILL_HALF_RANGE = 9.0;
    public static final int SKILL_DURATION_TICKS = 7 * 20;
    public static final int SKILL_COOLDOWN_SECONDS = 80;
    public static final int LANTERN_PRICE = 120;
    public static final int TRANSFORM_KILLER_THRESHOLD = 2;
    /** 迷途船长觉醒为迷航者时的金币下限：不足此数一律补足。 */
    public static final int AWAKEN_MIN_BALANCE = 130;

    private static boolean eventsRegistered = false;

    public NavigatorRole(ResourceLocation identifier) {
        super(identifier, new Color(43, 76, 126).getRGB(), false, true, MoodType.FAKE, Integer.MAX_VALUE, true);
        // 迷航者是新加入的职业，标记为测试中职业
        TestRoleHelper.markAsTestRole(this);
    }

    @Override
    public boolean canUseInstinct(Player player) {
        if (player == null) {
            return super.canUseInstinct();
        }
        if (isBlackoutActive(player.level()) && !hasLanternInHotbar(player)) {
            return false;
        }
        return super.canUseInstinct(player);
    }

    @Override
    public boolean haveInstinctNightVision(Player player) {
        if (player == null) {
            return super.haveInstinctNightVision();
        }
        if (isBlackoutActive(player.level()) && !hasLanternInHotbar(player)) {
            return false;
        }
        return super.haveInstinctNightVision(player);
    }

    @Override
    public List<ShopEntry> getShopEntries() {
        List<ShopEntry> shop = ShopContent.getDefaultKnifeEntries();
        shop.removeIf(entry -> entry.stack().is(TMMItems.PSYCHO_MODE));
        shop.add(createLanternShopEntry());
        return shop;
    }

    private static ShopEntry createLanternShopEntry() {
        return new ShopEntry(ModItems.NAVIGATOR_LANTERN.getDefaultInstance(), LANTERN_PRICE, ShopEntry.Type.TOOL) {
            @Override
            public boolean onBuy(@NotNull Player player) {
                ItemStack timedLantern = NavigatorLanternItem.createTimedStack(player.level());
                return RoleUtils.insertStackInFreeSlot(player, timedLantern);
            }
        };
    }

    public static boolean isBlackoutActive(Level level) {
        if (level == null) {
            return false;
        }
        return SREWorldBlackoutComponent.KEY.maybeGet(level)
                .map(SREWorldBlackoutComponent::isBlackoutActive)
                .orElse(false);
    }

    public static int findLanternHotbarSlot(Player player) {
        if (player == null) {
            return -1;
        }
        Level level = player.level();
        for (int i = 0; i < 9; i++) {
            ItemStack stack = player.getInventory().getItem(i);
            if (stack.is(ModItems.NAVIGATOR_LANTERN) && !NavigatorLanternItem.isExpired(stack, level)) {
                return i;
            }
        }
        return -1;
    }

    public static boolean hasLanternInHotbar(Player player) {
        return findLanternHotbarSlot(player) >= 0;
    }

    public static boolean hasAnyLantern(Player player) {
        if (player == null) {
            return false;
        }
        Level level = player.level();
        for (ItemStack stack : player.getInventory().items) {
            if (stack.is(ModItems.NAVIGATOR_LANTERN) && !NavigatorLanternItem.isExpired(stack, level)) {
                return true;
            }
        }
        for (ItemStack stack : player.getInventory().offhand) {
            if (stack.is(ModItems.NAVIGATOR_LANTERN) && !NavigatorLanternItem.isExpired(stack, level)) {
                return true;
            }
        }
        return false;
    }

    public static boolean isLostWayConductor(Player player) {
        if (player == null) {
            return false;
        }
        return isLostWayConductor(player.level(), player.getUUID());
    }

    /** 与 {@link #isLostWayConductor(Player)} 相同，但只按世界 + UUID 判定（离线 / 阵营判定入口用）。 */
    public static boolean isLostWayConductor(Level level, UUID playerId) {
        if (level == null || playerId == null) {
            return false;
        }
        SREGameWorldComponent game = SREGameWorldComponent.KEY.maybeGet(level).orElse(null);
        WorldModifierComponent modifiers = WorldModifierComponent.KEY.maybeGet(level).orElse(null);
        if (game == null || modifiers == null || !game.isRole(playerId, ModRoles.CONDUCTOR)) {
            return false;
        }
        return modifiers.isModifier(playerId, NRModifiers.LOST_WAY) || hasPendingLostWay(playerId);
    }

    /**
     * 本局开局分配期间「还没落到组件里」的迷途（登记在 {@code Harpymodloader.FORCED_MODDED_MODIFIER}）。
     *
     * <p>随机分配 / 绑定补发 / 连锁配对判定阵营时，迷途还没被应用进 {@code WorldModifierComponent}，
     * 只看组件会把迷途船长当成平民，于是把平民专属的修饰符（远征队等）发给他。
     * 强制修饰符列表在分配结束后立刻清空（{@code SREMurderGameMode}），所以运行时不会误判。
     */
    private static boolean hasPendingLostWay(UUID playerId) {
        List<SREModifier> pending = Harpymodloader.FORCED_MODDED_MODIFIER.get(playerId);
        if (pending == null || pending.isEmpty()) {
            return false;
        }
        for (SREModifier modifier : pending) {
            if (modifier == NRModifiers.LOST_WAY) {
                return true;
            }
        }
        return false;
    }

    /**
     * 迷途船长（潜伏中的迷航者）不能获得的修饰符：平民专属、杀手专属、以及带阵营白 / 黑名单的修饰符。
     *
     * <p>迷航者比较特殊：船长阶段在阵营判定里按<b>杀手阵营</b>登记（所以平民专属的远征队等已被挡掉），
     * 但他终究是潜伏者，不是真杀手 —— 杀手专属的修饰符同样不发；只有按<b>职业</b>划分的限制继续生效
     * （职业白 / 黑名单仍按船长的能力职业判）。
     *
     * <p>在随机分配、绑定职业补发、连锁配对、绑定修饰符补发这些「发修饰符」的入口调用。
     *
     * @param player   目标玩家
     * @param modifier 待发放的修饰符
     */
    public static boolean blocksTeamScopedModifier(Player player, SREModifier modifier) {
        if (player == null) {
            return false;
        }
        return blocksTeamScopedModifier(player.level(), player.getUUID(), modifier);
    }

    /** 与 {@link #blocksTeamScopedModifier(Player, SREModifier)} 相同，只按世界 + UUID 判定。 */
    public static boolean blocksTeamScopedModifier(Level level, UUID playerId, SREModifier modifier) {
        if (modifier == null) {
            return false;
        }
        return isLostWayConductor(level, playerId) && modifier.isTeamScoped();
    }

    /** 主动技能「迷失」：使自身周围 18x18 非杀手阵营玩家键位颠倒、黑暗、失明 7 秒。 */
    public static boolean triggerLostSkill(RoleSkillContext ctx) {
        ServerPlayer caster = ctx.player();
        if (caster == null || !GameUtils.isPlayerAliveAndSurvival(caster)) {
            return false;
        }
        ServerLevel level = caster.serverLevel();
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(level);
        WorldModifierComponent modifiers = WorldModifierComponent.KEY.get(level);

        AABB area = new AABB(
                caster.getX() - SKILL_HALF_RANGE,
                caster.getY() - SKILL_HALF_RANGE,
                caster.getZ() - SKILL_HALF_RANGE,
                caster.getX() + SKILL_HALF_RANGE,
                caster.getY() + SKILL_HALF_RANGE,
                caster.getZ() + SKILL_HALF_RANGE);

        int affected = 0;
        for (ServerPlayer target : level.getPlayers(GameUtils::isPlayerAliveAndSurvival)) {
            if (target.getUUID().equals(caster.getUUID())) {
                continue;
            }
            if (!area.contains(target.getX(), target.getY(), target.getZ())) {
                continue;
            }
            if (game.isKillerTeam(target) || modifiers.isModifier(target, NRModifiers.LOST_WAY)) {
                continue;
            }
            target.addEffect(ModEffects.of(ModEffects.MOVE_UPSIDE_DOWN, SKILL_DURATION_TICKS, 0, false, false, true));
            target.addEffect(new MobEffectInstance(MobEffects.DARKNESS, SKILL_DURATION_TICKS, 0, false, false, true));
            target.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, SKILL_DURATION_TICKS, 0, false, false, true));
            affected++;
        }

        level.playSound(null, caster.blockPosition(), SoundEvents.ELDER_GUARDIAN_CURSE, SoundSource.PLAYERS, 0.7F, 1.2F);
        ParticleFx.burst(level, ParticleTypes.SQUID_INK,
                caster.getX(), caster.getY() + 1.0, caster.getZ(),
                30, 3.0, 1.0, 3.0, 0.05);
        caster.displayClientMessage(Component.translatable("message.noellesroles.navigator.skill_cast",
                String.valueOf(affected)).withStyle(ChatFormatting.AQUA), true);
        return true;
    }

    public static void registerEvents() {
        if (eventsRegistered) {
            return;
        }
        eventsRegistered = true;

        RoleSkill.register(ModRoles.NAVIGATOR,
                RoleSkill.skill(SKILL_ID, "skill.noellesroles.navigator.lost", NavigatorRole::triggerLostSkill)
                        .cooldownSeconds(SKILL_COOLDOWN_SECONDS)
                        .showOnHud(true)
                        .recordReplay()
                        .announceToSelf()
                        .build());

        // 确保抽取职业池内出现迷航者时，仅保留一个绑定船长，剔除自然船长
        GameplayExtensionEvents.ROLE_POOL_RESULT.register(NavigatorRole::ensureSingleConductorWithNavigator);

        // 职业分配确定前：把抽取到的迷航者替换为船长，并强制附加「迷途」修饰符
        OnGamePlayerRolesConfirm.EVENT.register((serverWorld, roleAssignments) -> {
            if (roleAssignments == null || roleAssignments.isEmpty()) {
                return;
            }
            applyLostWayDisguiseForPlayers(roleAssignments);
        });

        // 迷途修饰符的阵营判断：潜伏中的迷途船长一律按杀手阵营判定（能力职业仍是船长），
        // 于是所有走 {@code getAllegianceRole} 的阵营判断（杀手本能同伙、报幕、频道、误杀结算等）
        // 都会把这个修饰符持有者当成杀手同伙。
        RoleAllegianceEvents.OVERRIDE.register((level, playerId) ->
                isLostWayConductor(level, playerId) ? ModRoles.NAVIGATOR : null);

        // 迷途修饰符：阻止随平民/时间获胜，随杀手一同获胜
        AllowPlayerWin.EVENT.register((world, player, playerRole, winStatus, roundEnd, gameComponent) -> {
            WorldModifierComponent modifiers = WorldModifierComponent.KEY.maybeGet(world).orElse(null);
            if (modifiers == null || !modifiers.isModifier(player, NRModifiers.LOST_WAY)) {
                return TrueFalseResult.PASS;
            }
            if (winStatus == WinStatus.PASSENGERS || winStatus == WinStatus.TIME) {
                return TrueFalseResult.FALSE;
            }
            if (winStatus == WinStatus.KILLERS) {
                return TrueFalseResult.TRUE;
            }
            return TrueFalseResult.PASS;
        });

        // 迷途修饰符：存活人数结算时一律计入杀手一侧，不计入好人一侧
        // （否则迷途船长会被当成最后一名好人，既判不出杀手胜、又拦下平民/时间胜，直接锁局）
        SurvivingCountEvents.SURVIVING_COUNT.register((player, team) -> {
            WorldModifierComponent modifiers = WorldModifierComponent.KEY.maybeGet(player.level()).orElse(null);
            if (modifiers == null || !modifiers.isModifier(player, NRModifiers.LOST_WAY)) {
                return null;
            }
            return switch (team) {
                case INNOCENT -> Boolean.FALSE;
                case KILLER -> Boolean.TRUE;
                default -> null;
            };
        });

        // 防止最后一名杀手阵亡时迷途船长还没来得及转职就被直接判负
        AllowGameEnd.EVENT_START.register((level, winStatus, looseEnds) -> {
            if (winStatus == WinStatus.PASSENGERS && tryTransformLostWayConductors(level)) {
                return WinStatus.NONE;
            }
            return WinStatus.NOT_MODIFY;
        });

        // 船长击杀迷途船长时，击杀者船长转变为迷航者；同时触发转化人数检查
        OnPlayerDeathWithKiller.EVENT.register((victim, killer, deathReason) -> {
            if (!(victim instanceof ServerPlayer serverVictim)) {
                return;
            }
            ServerLevel level = serverVictim.serverLevel();
            SREGameWorldComponent game = SREGameWorldComponent.KEY.get(level);
            if (!game.isRunning()) {
                return;
            }
            if (killer instanceof ServerPlayer serverKiller
                    && GameUtils.isPlayerAliveAndSurvival(serverKiller)
                    && game.isRole(serverKiller, ModRoles.CONDUCTOR)
                    && isLostWayConductor(serverVictim)) {
                transformConductorKillLostWay(serverKiller, serverVictim);
            }
            tryTransformLostWayConductors(level);
        });

        // 周期检查场上存活杀手数 ≤ 2 转化条件
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            ServerLevel level = server.overworld();
            if (level == null || level.getGameTime() % 20L != 11L) {
                return;
            }
            if (GameUtils.getTicksFromGameStart(level) < 20) {
                return;
            }
            SREGameWorldComponent game = SREGameWorldComponent.KEY.maybeGet(level).orElse(null);
            if (game == null || !game.isRunning()) {
                return;
            }
            tryTransformLostWayConductors(level);
        });

        // 迷航者持有迷航灯期间无法对其他玩家造成击杀
        GameplayExtensionEvents.ALLOW_KILL_AFTER_ATTRIBUTION.register((victim, spawnBody, killer, reason, forced) -> {
            if (forced || killer == null || victim == null || killer.getUUID().equals(victim.getUUID())) {
                return true;
            }
            SREGameWorldComponent game = SREGameWorldComponent.KEY.maybeGet(killer.level()).orElse(null);
            if (game != null && game.isRole(killer, ModRoles.NAVIGATOR) && hasAnyLantern(killer)) {
                killer.displayClientMessage(Component.translatable("message.noellesroles.navigator.lantern_no_kill")
                        .withStyle(ChatFormatting.RED), true);
                return false;
            }
            return true;
        });

        // 迷航者快捷栏持有迷航灯时抵挡一次非 forceKill 伤害并立即消失
        OnKillPlayerTriggered.EVENT.register((victim, spawnBody, killer, deathReason, forceKill) -> {
            if (forceKill || !(victim instanceof ServerPlayer serverVictim)) {
                return TrueFalseResult.PASS;
            }
            if (!GameUtils.isPlayerAliveAndSurvival(serverVictim)) {
                return TrueFalseResult.PASS;
            }
            SREGameWorldComponent game = SREGameWorldComponent.KEY.maybeGet(serverVictim.level()).orElse(null);
            if (game == null || !game.isRole(serverVictim, ModRoles.NAVIGATOR)) {
                return TrueFalseResult.PASS;
            }
            int slot = findLanternHotbarSlot(serverVictim);
            if (slot < 0) {
                return TrueFalseResult.PASS;
            }
            serverVictim.getInventory().setItem(slot, ItemStack.EMPTY);
            serverVictim.containerMenu.broadcastChanges();
            serverVictim.level().playSound(null, serverVictim.blockPosition(),
                    TMMSounds.ITEM_PSYCHO_ARMOUR, SoundSource.PLAYERS, 1.0F, 1.2F);
            serverVictim.displayClientMessage(Component.translatable("message.noellesroles.navigator.lantern_blocked")
                    .withStyle(ChatFormatting.AQUA), true);
            ReplayEventLog.record("replay.event.navigator.lantern_blocked", ReplayEventLog.player(serverVictim));
            return TrueFalseResult.FALSE;
        });
    }

    // ────────────────────────────── 迷航者的潜伏落位 ──────────────────────────────

    /**
     * 单个玩家的迷航者落位：把「迷航者」换成潜伏船长，并为其登记强制的「迷途」修饰符。
     *
     * <p>随机模式在 {@code OnGamePlayerRolesConfirm} 事件里统一处理；自选 / 轮选 / 海选这类不走该事件的
     * 选角模式（它们直接把玩家选择的职业发下去）要在发职业之前逐个调用本方法，否则选到迷航者的玩家
     * 会直接以迷航者本体开局，跳过潜伏与觉醒流程。
     *
     * @param role     玩家选到的职业
     * @param playerId 该玩家的 UUID
     * @return 应当真正发放的职业（迷航者 → 船长，其余原样返回）
     */
    public static SRERole resolveLostWayDisguise(SRERole role, UUID playerId) {
        if (!ModRoles.NAVIGATOR.equals(role)) {
            return role;
        }
        queueLostWayModifier(playerId);
        return ModRoles.CONDUCTOR;
    }

    /**
     * 把分配结果里的迷航者落成「潜伏船长 + 迷途修饰符」。
     *
     * <p>「迷途」修饰符登记进 {@code Harpymodloader.FORCED_MODDED_MODIFIER}，由随后的
     * {@code assignModifiers} 像随机模式一样强制发放。
     *
     * @param roleAssignments 玩家 UUID → 职业，会被就地修改（迷航者 → 船长）
     * @return 是否发生了替换
     */
    public static boolean applyLostWayDisguise(Map<UUID, SRERole> roleAssignments) {
        return applyLostWayDisguise(roleAssignments, id -> id);
    }

    /**
     * 与 {@link #applyLostWayDisguise(Map)} 相同，键为 {@code Player}（供 {@code OnGamePlayerRolesConfirm} 使用）。
     */
    public static boolean applyLostWayDisguiseForPlayers(Map<Player, SRERole> roleAssignments) {
        return applyLostWayDisguise(roleAssignments, player -> player == null ? null : player.getUUID());
    }

    private static <K> boolean applyLostWayDisguise(Map<K, SRERole> roleAssignments, Function<K, UUID> idOf) {
        if (roleAssignments == null || roleAssignments.isEmpty()) {
            return false;
        }
        boolean changed = false;
        for (var entry : roleAssignments.entrySet()) {
            SRERole original = entry.getValue();
            SRERole replaced = resolveLostWayDisguise(original, idOf.apply(entry.getKey()));
            if (replaced != original) {
                entry.setValue(replaced);
                changed = true;
            }
        }
        return changed;
    }

    /** 为指定玩家登记强制的「迷途」修饰符。 */
    private static void queueLostWayModifier(UUID playerId) {
        if (playerId == null) {
            return;
        }
        Harpymodloader.FORCED_MODDED_MODIFIER
                .computeIfAbsent(playerId, k -> new ArrayList<>())
                .add(NRModifiers.LOST_WAY);
    }

    private static List<RoleInstance> ensureSingleConductorWithNavigator(List<RoleInstance> original) {
        if (original == null || original.isEmpty()) {
            return original;
        }
        boolean hasNavigator = false;
        int conductorCount = 0;
        for (RoleInstance instance : original) {
            if (instance == null || instance.role() == null) {
                continue;
            }
            if (ModRoles.NAVIGATOR.equals(instance.role())) {
                hasNavigator = true;
            } else if (ModRoles.CONDUCTOR.equals(instance.role())) {
                conductorCount++;
            }
        }
        if (!hasNavigator || conductorCount <= 1) {
            return original;
        }

        List<SRERole> enabledCivilians = new ArrayList<>(StupidExpress.getEnableRoles());
        enabledCivilians.removeIf(role -> role == null
                || role == TMMRoles.CIVILIAN
                || role == ModRoles.CONDUCTOR
                || !role.isInnocent()
                || role.isVigilanteTeam()
                || role.canUseKiller()
                || role.isNeutrals()
                || role.isOtherModeRole());
        RoleAssignmentPool replacementPool = RoleAssignmentPool.create("NavigatorExtraConductor", enabledCivilians::contains);
        RoleAssignmentPool repeatPool = RoleAssignmentPool.createUnlimited("NavigatorExtraConductorFallback",
                enabledCivilians::contains);
        for (RoleInstance instance : original) {
            if (instance != null && enabledCivilians.contains(instance.role())) {
                replacementPool.removeRoleCount(instance.role(), 1);
            }
        }

        List<RoleInstance> result = new ArrayList<>(original.size());
        int keptConductor = 0;
        for (RoleInstance instance : original) {
            if (instance != null && ModRoles.CONDUCTOR.equals(instance.role())) {
                if (keptConductor == 0) {
                    result.add(instance);
                    keptConductor++;
                } else {
                    SRERole replacement = replacementPool.selectRole();
                    if (replacement == null) {
                        replacement = repeatPool.selectRole();
                    }
                    result.add(new RoleInstance(UUID.randomUUID(),
                            replacement != null ? replacement : TMMRoles.CIVILIAN));
                }
            } else {
                result.add(instance);
            }
        }
        return result;
    }

    public static boolean tryTransformLostWayConductors(ServerLevel level) {
        if (level == null) {
            return false;
        }
        SREGameWorldComponent game = SREGameWorldComponent.KEY.maybeGet(level).orElse(null);
        if (game == null || !game.isRunning()) {
            return false;
        }
        List<ServerPlayer> candidates = new ArrayList<>();
        int aliveKillers = 0;
        // 觉醒判定的「存活杀手数」按真实杀手口径统计：迷途船长在结算中已计为杀手（见存活人数覆盖），
        // 这里若把他们也算进去，觉醒门槛会平白抬高一名杀手，故显式排除迷途修饰符持有者。
        WorldModifierComponent modifiers = WorldModifierComponent.KEY.maybeGet(level).orElse(null);
        for (ServerPlayer sp : level.getPlayers(GameUtils::isPlayerAliveAndSurvival)) {
            boolean lostWay = modifiers != null && modifiers.isModifier(sp, NRModifiers.LOST_WAY);
            if (!lostWay && game.canIncreaseSurvivingKillers(sp)) {
                aliveKillers++;
            }
            if (isLostWayConductor(sp)) {
                candidates.add(sp);
            }
        }
        if (candidates.isEmpty() || aliveKillers > TRANSFORM_KILLER_THRESHOLD) {
            return false;
        }
        for (ServerPlayer sp : candidates) {
            transformToNavigator(sp, true);
        }
        return true;
    }

    private static void transformToNavigator(ServerPlayer player, boolean sendTitleAndReplay) {
        WorldModifierComponent modifiers = WorldModifierComponent.KEY.get(player.level());
        modifiers.removeModifier(player.getUUID(), NRModifiers.LOST_WAY, true);
        RoleUtils.changeRole(player, ModRoles.NAVIGATOR, true, true, false, false, true);
        ensureKillerStartingBalance(player);
        if (sendTitleAndReplay) {
            SRENetworkMessageUtils.sendTitleTime(player, 10, 60, 20);
            SRENetworkMessageUtils.sendTitle(player, Component.translatable("message.noellesroles.navigator.awakened.title")
                    .withStyle(ChatFormatting.DARK_AQUA, ChatFormatting.BOLD));
            SRENetworkMessageUtils.sendSubtitle(player,
                    Component.translatable("message.noellesroles.navigator.awakened.subtitle")
                            .withStyle(ChatFormatting.AQUA));
            player.level().playSound(null, player.blockPosition(), SoundEvents.BEACON_ACTIVATE,
                    SoundSource.PLAYERS, 0.8F, 0.9F);
            ReplayEventLog.record("replay.event.navigator.transformed", ReplayEventLog.player(player));
        }
    }

    private static void transformConductorKillLostWay(ServerPlayer killerConductor, ServerPlayer lostWayVictim) {
        WorldModifierComponent modifiers = WorldModifierComponent.KEY.get(killerConductor.level());
        modifiers.removeModifier(killerConductor.getUUID(), NRModifiers.LOST_WAY, true);
        RoleUtils.changeRole(killerConductor, ModRoles.NAVIGATOR, true, true, false, false, true);
        ensureKillerStartingBalance(killerConductor);
        SRENetworkMessageUtils.sendTitleTime(killerConductor, 10, 60, 20);
        SRENetworkMessageUtils.sendTitle(killerConductor,
                Component.translatable("message.noellesroles.navigator.awakened.title")
                        .withStyle(ChatFormatting.DARK_AQUA, ChatFormatting.BOLD));
        SRENetworkMessageUtils.sendSubtitle(killerConductor,
                Component.translatable("message.noellesroles.navigator.conductor_killed_lost_way")
                        .withStyle(ChatFormatting.AQUA));
        killerConductor.level().playSound(null, killerConductor.blockPosition(), SoundEvents.BEACON_ACTIVATE,
                SoundSource.PLAYERS, 0.8F, 0.9F);
        ReplayEventLog.record("replay.event.navigator.conductor_killed_lost_way",
                ReplayEventLog.player(killerConductor), ReplayEventLog.player(lostWayVictim));
    }

    /** 觉醒为迷航者时补足金币：不足 130 金币补到 130，配置的初始金币更高时依旧补到初始金币。 */
    private static void ensureKillerStartingBalance(ServerPlayer player) {
        SREPlayerShopComponent shop = SREPlayerShopComponent.KEY.get(player);
        int target = Math.max(RoundOverrides.startingMoney(), AWAKEN_MIN_BALANCE);
        if (shop.balance < target) {
            shop.setBalance(target);
        }
    }
}
