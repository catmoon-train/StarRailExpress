package io.wifi.starrailexpress.game.modes.doors;
import io.wifi.utils.SreI18n;

import io.wifi.starrailexpress.cca.SREArmorPlayerComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerMoodComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.event.AllowPlayerDeath;
import io.wifi.starrailexpress.event.AllowPlayerDeathWithKiller;
import io.wifi.starrailexpress.event.AllowPlayerPunching;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.modes.doors.item.DoorItems;
import io.wifi.starrailexpress.game.modes.doors.killer.DoorKillerRoles;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * Door 模式混合承伤与杀手多重灵核管理：
 * - 好人：20 HP 血条承担环境/Void/技能伤害；杀手正面处决走 GameUtils.killPlayer（兼容酒保护盾与十字架）
 * - 特殊杀手：暗影导演态免疫一切伤害；实体降临态受致命攻击或驱魔射击时碎裂 1 颗灵核并打回冷却
 * - 强制死亡（驱魔处决 / 十字架反杀）不受暗影导演态免伤与碎核无敌帧拦截，杀手不会被保护成打不死状态
 */
public final class DoorCombatManager {
    private static final ResourceLocation EXORCISM_REASON = ResourceLocation.fromNamespaceAndPath("starrailexpress", "door_exorcism");

    private DoorCombatManager() {
    }

    public static void registerEvents() {
        AllowPlayerDeath.EVENT.register((player, deathReason) -> handleDeathCheck(player, null, deathReason));
        AllowPlayerDeathWithKiller.EVENT.register(DoorCombatManager::handleDeathCheck);
        AllowPlayerPunching.EVENT.register(player -> {
            SREGameWorldComponent game = SREGameWorldComponent.KEY.maybeGet(player.level()).orElse(null);
            if (game == null || !game.isRunning() || !(game.getGameMode() instanceof SREDoorGameMode doorMode)) {
                // 这是放行事件，返回 true 会绕过其他模式的默认近战限制。
                return false;
            }
            if (DoorKillerRoles.isDoorKiller(game.getRole(player))) {
                return doorMode.getKillerDirector().isManifested(player.getUUID());
            }
            return true;
        });
    }

    private static boolean handleDeathCheck(Player victim, @Nullable Player killer, ResourceLocation deathReason) {
        if (victim == null || victim.level().isClientSide) {
            return true;
        }
        SREGameWorldComponent game = SREGameWorldComponent.KEY.maybeGet(victim.level()).orElse(null);
        if (game == null || !game.isRunning() || !(game.getGameMode() instanceof SREDoorGameMode doorMode)) {
            return true;
        }
        if (!(victim instanceof ServerPlayer spVictim)) {
            return true;
        }

        // 1. 特殊杀手承伤拦截（暗影导演态免伤；碎核刚触发后的无敌帧免连发碎核；实体态碎裂灵核）
        if (DoorKillerRoles.isDoorKiller(game.getRole(spVictim))) {
            var director = doorMode.getKillerDirector();
            // 强制死亡（驱魔处决 / 十字架反杀）必须落地：
            // 暗影导演态免伤与碎核无敌帧都不得再拦截，否则杀手会变成打不死的状态。
            if (GameUtils.isForcedDeathInProgress()) {
                return true;
            }
            // 灵核已全部碎尽（已判定终死）的杀手必须完成死亡结算，不得被暗影态免伤二次拦截。
            if (director.isFinalDeathMarked(spVictim.getUUID())) {
                return true;
            }
            if (!director.isManifested(spVictim.getUUID())
                    || director.isInCoreBreakGrace(spVictim.serverLevel(), doorMode, spVictim.getUUID())) {
                return false;
            }
            int remain = director.getCores(spVictim.getUUID());
            if (remain > 1) {
                ServerPlayer spKiller = killer instanceof ServerPlayer sk ? sk : null;
                director.breakOneCore(spVictim.serverLevel(), spVictim, spKiller);
                return false;
            }
            director.markFinalDeath(spVictim.serverLevel(), spVictim.getUUID());
            return true;
        }

        // 2. 好人持有十字架自动拦截致命伤害（并反震击杀源灵核）
        // 强制死亡不消耗十字架：直接放行，避免十字架被白白消耗掉人却还是死了
        if (!GameUtils.isForcedDeathInProgress() && consumeCrucifixIfHeld(spVictim)) {
            spVictim.setHealth(Math.max(8.0f, spVictim.getHealth()));
            if (killer instanceof ServerPlayer spKiller && DoorKillerRoles.isDoorKiller(game.getRole(spKiller))) {
                doorMode.getKillerDirector().crucifixBanish(spVictim.serverLevel(), spKiller, spVictim);
            }
            return false;
        }
        return true;
    }

    /**
     * 对存活好人造成固定 HP 伤害（Void、Screech、Eyes、Dupe、Snare、久躲衣柜等）。
     */
    public static void damageSurvivor(SREDoorGameMode mode, ServerPlayer victim, float damage,
                                      @Nullable ServerPlayer killer, ResourceLocation reason) {
        if (victim == null || !GameUtils.isPlayerAliveAndSurvival(victim)) {
            return;
        }
        if (killer != null && SREDoorGameMode.activeMapManager() != null) {
            mode.getKillerDirector().onSurvivorDamagedOrExecuted(
                    victim.serverLevel(), SREDoorGameMode.activeMapManager(), killer, victim);
        }
        if (victim.getHealth() - damage <= 0.0f) {
            if (consumeCrucifixIfHeld(victim)) {
                victim.setHealth(8.0f);
                if (killer != null) {
                    mode.getKillerDirector().crucifixBanish(victim.serverLevel(), killer, victim);
                }
                return;
            }
            GameUtils.killPlayer(victim, true, killer, reason);
            if (GameUtils.isPlayerAliveAndSurvival(victim)) {
                // 被酒保护盾或其它免死机制拦截时，回填安全血量防止下一次微伤连死
                victim.setHealth(6.0f);
            }
            return;
        }

        victim.setHealth(Math.max(0.5f, victim.getHealth() - damage));
        victim.hurtMarked = true;
        victim.serverLevel().playSound(null, victim.blockPosition(), SoundEvents.PLAYER_HURT,
                SoundSource.PLAYERS, 0.9F, 0.95F);
    }

    /**
     * 杀手正面致命处决好人（兼容酒保护盾与十字架）。
     */
    public static void executeSurvivor(SREDoorGameMode mode, ServerPlayer victim, ServerPlayer killer,
                                       ResourceLocation reason) {
        if (victim == null || !GameUtils.isPlayerAliveAndSurvival(victim)) {
            return;
        }
        if (consumeCrucifixIfHeld(victim)) {
            victim.setHealth(Math.max(8.0f, victim.getHealth()));
            if (killer != null) {
                mode.getKillerDirector().crucifixBanish(victim.serverLevel(), killer, victim);
            }
            return;
        }
        if (killer != null && SREDoorGameMode.activeMapManager() != null) {
            mode.getKillerDirector().onSurvivorDamagedOrExecuted(
                    victim.serverLevel(), SREDoorGameMode.activeMapManager(), killer, victim);
        }
        SREArmorPlayerComponent armor = SREArmorPlayerComponent.KEY.get(victim);
        boolean hadArmor = armor != null && armor.hasArmor(1);
        GameUtils.killPlayer(victim, true, killer, reason);
        if (hadArmor && GameUtils.isPlayerAliveAndSurvival(victim)) {
            victim.setHealth(Math.max(8.0f, victim.getHealth()));
            victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 60, 1, false, true, false));
        }
    }

    /**
     * 驱魔圣光左轮命中特殊杀手。
     */
    public static void onExorcistShotHitKiller(SREDoorGameMode mode, ServerPlayer shooter, ServerPlayer killer) {
        var director = mode.getKillerDirector();
        if (!director.isManifested(killer.getUUID())) {
            shooter.displayClientMessage(Component.translatable("message.sre.door_mode.shot_immune_shadow")
                    .withStyle(ChatFormatting.GRAY), true);
            return;
        }
        if (director.isInCoreBreakGrace(killer.serverLevel(), mode, killer.getUUID())) {
            shooter.displayClientMessage(Component.translatable("message.sre.door_mode.shot_core_grace")
                    .withStyle(ChatFormatting.YELLOW), true);
            return;
        }
        int remain = director.getCores(killer.getUUID());
        if (remain > 1) {
            director.breakOneCore(killer.serverLevel(), killer, shooter);
        } else {
            director.markFinalDeath(killer.serverLevel(), killer.getUUID());
            // 驱魔处决属于强制死亡：无视酒保护盾 / 免死职业 / 护盾事件直接结算死亡
            GameUtils.forceKillPlayer(killer, true, shooter, EXORCISM_REASON);
        }
    }

    public static void rewardCoreBreaker(ServerLevel level, @Nullable ServerPlayer attacker, ServerPlayer killer, int remain) {
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(level);
        if (attacker != null && GameUtils.isPlayerAliveAndSurvival(attacker)) {
            SREPlayerShopComponent.KEY.get(attacker).addToBalance(40);
            SREPlayerMoodComponent.KEY.get(attacker).addMood(0.20f);
            SREPlayerMoodComponent.KEY.get(attacker).sync();
            // 驱魔高光时刻：鼓舞 14 格内目睹战斗的好人队友恢复 +10% SAN
            for (ServerPlayer ally : level.players()) {
                if (ally != attacker && GameUtils.isPlayerAliveAndSurvival(ally)
                        && !DoorKillerRoles.isDoorKiller(game.getRole(ally))
                        && ally.distanceToSqr(attacker) <= 14.0 * 14.0) {
                    SREPlayerMoodComponent.KEY.get(ally).addMood(0.10f);
                    SREPlayerMoodComponent.KEY.get(ally).sync();
                }
            }
        }
        String attackerName = attacker != null ? attacker.getName().getString() : SreI18n.tr("sre.auto.cdb66b35d449");
        Component notice = Component.translatable("message.sre.door_mode.core_broken",
                attackerName, killer.getName(), remain).withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD);
        for (ServerPlayer p : level.players()) {
            p.sendSystemMessage(notice);
            p.displayClientMessage(notice, true);
        }
    }

    private static boolean consumeCrucifixIfHeld(ServerPlayer player) {
        for (InteractionHand hand : InteractionHand.values()) {
            ItemStack stack = player.getItemInHand(hand);
            if (stack.is(DoorItems.DOOR_CRUCIFIX)) {
                if (!player.isCreative()) {
                    stack.shrink(1);
                }
                ServerLevel level = player.serverLevel();
                level.playSound(null, player.blockPosition(), SoundEvents.TOTEM_USE, SoundSource.PLAYERS, 1.0F, 1.15F);
                level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME,
                        player.getX(), player.getY() + 1.0, player.getZ(),
                        28, 0.7, 0.8, 0.7, 0.05);
                player.displayClientMessage(Component.translatable("message.sre.door_mode.crucifix_saved")
                        .withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD), true);
                return true;
            }
        }
        return false;
    }
}
