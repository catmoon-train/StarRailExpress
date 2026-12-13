package org.agmas.noellesroles.game.christmas.role;

import io.wifi.starrailexpress.api.RoleSkill;
import io.wifi.starrailexpress.api.data.RoleData;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import org.agmas.noellesroles.game.christmas.ChristmasRuntime;

public final class ReindeerHandler {
    private static boolean registered;
    private ReindeerHandler() {}

    public static void register() {
        if (registered) return;
        registered = true;
        RoleSkill.register(ReindeerRole.register(), RoleSkill.skill(
                ResourceLocation.fromNamespaceAndPath("noellesroles", "christmas_reindeer_dash"),
                "skill.noellesroles.christmas_reindeer.dash", ReindeerHandler::dash)
                .showOnHud(true).build());
        UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            if (hand != InteractionHand.MAIN_HAND || !(entity instanceof Player) || !ChristmasRuntime.isEnabled(level)
                    || !ChristmasRoleRules.isRole(player, ReindeerRole.ID)
                    || !player.getMainHandItem().isEmpty()) return InteractionResult.PASS;
            if (level.isClientSide) return InteractionResult.SUCCESS;
            return player instanceof ServerPlayer reindeer && entity instanceof ServerPlayer target && disarm(reindeer, target)
                    ? InteractionResult.CONSUME : InteractionResult.FAIL;
        });
    }

    private static ReindeerData data(ServerPlayer player) {
        if (!ChristmasRoleRules.allowed(player, ReindeerRole.ID)) return null;
        ReindeerData data = RoleData.getNullable(ReindeerData.class, player);
        if (data != null && data.session != ChristmasRuntime.session(player.serverLevel())) {
            data.session = ChristmasRuntime.session(player.serverLevel());
            data.disarmCooldown = 0;
            data.target = null;
            data.clear();
        }
        return data;
    }

    public static void tick(ServerLevel level) {
        for (ServerPlayer player : level.players()) {
            ReindeerData data = data(player);
            if (data == null) continue;
            if (data.disarmCooldown > 0) data.disarmCooldown--;
            if (data.target != null) {
                ServerPlayer target = level.getServer().getPlayerList().getPlayer(data.target);
                if (target == null || !ChristmasRoleRules.reachable(player,target) || !data.session.bombs.has(target)) data.target = null;
                else if (--data.disarmTicks <= 0) {
                    if (data.session.bombs.disarm(target)) {
                        data.disarmCooldown = data.session.tier.reindeerDisarmCooldownTicks;
                        io.wifi.starrailexpress.cca.SREPlayerShopComponent.KEY.get(player).addToBalance(35);
                        ChristmasRuntime.reward(player,10);
                    }
                    data.target = null;
                }
            }
        }
    }

    private static boolean dash(RoleSkill.RoleSkillContext context) {
        ServerPlayer player = context.player();
        ReindeerData data = data(player);
        if (data == null || player.isPassenger() || ReindeerData.isDashing(player)) return false;
        var tier = data.session.tier;
        int duration = tier.reindeerDashDurationTicks;
        if (duration <= 0) return false;
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, duration, 1));
        data.startDash(duration);
        context.setSkillCooldown(tier.reindeerDashCooldownTicks);
        return true;
    }

    /** 礼盒管理器在普通开启之前调用。 */
    public static boolean disarm(ServerPlayer player, BlockPos pos) {
        ReindeerData data = data(player);
        if (data == null || data.disarmCooldown > 0 || player.distanceToSqr(Vec3.atCenterOf(pos)) > 36
                || !data.session.gifts.fakePositions(player).contains(pos) || !data.session.gifts.disarm(pos)) return false;
        data.disarmCooldown = data.session.tier.reindeerDisarmCooldownTicks;
        io.wifi.starrailexpress.cca.SREPlayerShopComponent.KEY.get(player).addToBalance(35);
        ChristmasRuntime.reward(player, 5);
        return true;
    }

    public static boolean disarm(ServerPlayer player, ServerPlayer target) {
        ReindeerData data = data(player);
        if (data == null || data.disarmCooldown > 0 || data.target != null || !ChristmasRoleRules.reachable(player,target) || !data.session.bombs.has(target)) return false;
        data.target = target.getUUID(); data.disarmTicks = 20;
        return true;
    }
}
