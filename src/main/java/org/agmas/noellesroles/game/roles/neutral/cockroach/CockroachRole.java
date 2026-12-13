package org.agmas.noellesroles.game.roles.neutral.cockroach;

import io.wifi.starrailexpress.api.CustomWinnerRole;
import io.wifi.starrailexpress.api.RoleSkill;
import io.wifi.starrailexpress.api.RoleTeam;
import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.event.GameUtilityEvents;
import io.wifi.starrailexpress.event.ShopEvents;
import io.wifi.starrailexpress.event.TargetingEvents;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.util.ShopEntry;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.phys.EntityHitResult;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.content.item.CockroachFireworkItem;
import org.agmas.noellesroles.game.fake_steve.CowardiceFakeSteveControl;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role_data.neutral.CockroachRoleData;
import org.agmas.noellesroles.utils.TestRoleHelper;

import java.util.List;

/** 南方大蟑螂：仅参与个人结算，不主动结束对局。 */
public final class CockroachRole extends CustomWinnerRole {
    public CockroachRole() {
        // 主题色：棕褐 #7F421D（沿用项目统一的 0xFFRRGGBB 写法）
        super(Noellesroles.id("southern_cockroach"), 0xFF7F421D, RoleTeam.NEUTRAL_SPECIAL,
                MoodType.FAKE, Integer.MAX_VALUE, true);
        setRoleData(CockroachRoleData::new);
        setSpecialNeutral(true);
        setCanIncreaseSurvivingInnocents(false);
        setCanIncreaseSurvivingKillers(false);
        setNotCountedInOtherRoleVictory(true);
        setCanSeeCoin(true);
        setPassiveIncome(false);
        setCanAutoAddMoney(false);
        setInitialCoinCount(0);
        setCanUseInstinctAndNightVision(false);
        // 南方大蟑螂是新加入的职业，标记为测试中职业
        TestRoleHelper.markAsTestRole(this);
    }

    public static CockroachRoleData data(Player player) {
        return player == null ? null : RoleData.getNullable(CockroachRoleData.class, player);
    }

    public static boolean isCockroach(Player player) {
        return SREGameWorldComponent.KEY.get(player.level()).getRole(player) instanceof CockroachRole;
    }

    @Override public List<ShopEntry> getShopEntries() {
        return List.of(new ShopEntry(CockroachFireworkItem.createStack(), CockroachFireworkItem.PRICE,
                ShopEntry.Type.TOOL));
    }

    @Override public void onDeath(Player victim, boolean spawnBody, Player killer, ResourceLocation reason, boolean force) {
        var data = data(victim);
        if (victim instanceof ServerPlayer sp && data != null) {
            data.pounce.clear(sp);
            data.egg.onDeath();
        }
    }

    @Override public boolean didPlayerWin(ServerPlayer player, boolean original, GameUtils.WinStatus status) {
        var data = data(player);
        boolean hasWinner = switch (status) {
            case NONE, NOT_MODIFY, NO_PLAYER -> false;
            default -> true;
        };
        return data != null && data.sharesWin(!player.isSpectator() && GameUtils.isPlayerAliveAndSurvival(player), hasWinner);
    }

    private static CockroachRoleData active(ServerPlayer player) {
        if (player.isSpectator() || !GameUtils.isPlayerAliveAndSurvival(player)
                || SREGameWorldComponent.KEY.get(player.level()).getGameStatus() != SREGameWorldComponent.GameStatus.ACTIVE) return null;
        return data(player);
    }

    private static boolean usePounce(RoleSkill.RoleSkillContext context) {
        ServerPlayer player = context.player();
        var data = active(player);
        if (data == null) return false;
        // 客户端准星只覆盖原版交互距离，服务端补足至六格并校验遮挡。
        var hit = ProjectileUtil.getHitResultOnViewVector(player,
                entity -> entity instanceof ServerPlayer other && other != player && !other.isSpectator(), 6F);
        if (!(hit instanceof EntityHitResult result) || !(result.getEntity() instanceof ServerPlayer target)
                || player.distanceToSqr(target) > 36 || !GameUtils.isPlayerAliveAndSurvival(target)
                || !TargetingEvents.ALLOW_SKILL_TARGET.invoker().allow(player, target)) {
            player.displayClientMessage(Component.translatable("message.noellesroles.cockroach.no_target"), true);
            return false;
        }
        return data.pounce.start(player, target);
    }

    private static boolean useCowardice(ServerPlayer player) {
        var data = active(player);
        if (data == null || !data.canScare()) return false;
        boolean triggered = false;
        for (var target : player.serverLevel().players()) {
            if (target == player || target.isSpectator() || target.distanceToSqr(player) > 36
                    || !GameUtils.isPlayerAliveAndSurvival(target)
                    || CowardiceFakeSteveControl.isControlling(target.getUUID())) continue;
            CowardiceFakeSteveControl.triggerFlee(target, player.blockPosition());
            triggered = true;
        }
        return triggered;
    }

    public static void registerEvents() {
        CockroachInput.register();
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) ->
                !(entity instanceof ServerPlayer sp) || !CockroachPounce.protects(sp, source.getEntity()));
        GameUtilityEvents.BEFORE_KILL.register((victim, body, killer, reason, force) ->
                !CockroachPounce.protects(victim, killer));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            var data = data(handler.player);
            if (data != null) data.clear();
        });
        // 增量入口先剔除正收入。HANDLE_BALANCE 同时接收增量与绝对值，支出均不会超过当前非负余额。
        ShopEvents.MODIFY_INCOME.register((player, amount) ->
                amount > 0 && player instanceof ServerPlayer && isCockroach(player) ? 0 : amount);
        ShopEvents.HANDLE_BALANCE.register((shop, amount) -> amount > shop.balance && amount > 0
                && shop.getPlayer() instanceof ServerPlayer sp && isCockroach(sp));

        RoleSkill.register(ModRoles.SOUTHERN_COCKROACH,
                RoleSkill.skill(Noellesroles.id("cockroach_pounce"), "skill.noellesroles.cockroach.pounce", CockroachRole::usePounce)
                        .withTarget().cooldownSeconds(20).showOnHud(true).recordReplay().announceToSelf().build(),
                RoleSkill.skill(Noellesroles.id("cockroach_cowardice"), "skill.noellesroles.cockroach.cowardice",
                        context -> useCowardice(context.player()))
                        .visibleWhen(player -> data(player) != null && data(player).canScare())
                        .cooldownSeconds(30).showOnHud(true).recordReplay().announceToSelf().build(),
                RoleSkill.skill(Noellesroles.id("cockroach_egg"), "skill.noellesroles.cockroach.egg", context -> {
                    var data = active(context.player());
                    return data != null && data.egg.lay(context.player());
                }).cooldownSeconds(120).initialCooldownSeconds(90).showOnHud(true).recordReplay().build());
    }
}
