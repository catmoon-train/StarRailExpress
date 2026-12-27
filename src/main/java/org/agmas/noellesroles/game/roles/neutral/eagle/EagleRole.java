package org.agmas.noellesroles.game.roles.neutral.eagle;

import io.wifi.starrailexpress.api.CustomWinnerRole;
import io.wifi.starrailexpress.api.InstinctType;
import io.wifi.starrailexpress.api.NormalRole;
import io.wifi.starrailexpress.api.RoleSkill;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.VictoryExclusionApi;
import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.cca.SREGameRoundEndComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SRERoleWorldComponent;
import io.wifi.starrailexpress.event.GameUtilityEvents;
import io.wifi.starrailexpress.event.GameplayExtensionEvents;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.network.traffic.TrafficOptimization;
import io.wifi.starrailexpress.util.ParticleFx;
import io.wifi.starrailexpress.util.ShopEntry;
import io.wifi.starrailexpress.util.SRENetworkMessageUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.content.block.scene.LaserStrikeCenterBlock;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role_data.neutral.EagleRoleData;
import org.agmas.noellesroles.utils.RoleUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;
import java.util.UUID;

/** 老鹰：激光充能解锁喷火，杀光所有计入独立胜利的玩家后获胜。 */
public final class EagleRole extends CustomWinnerRole {
    public static final ResourceLocation FLAME_FX = Noellesroles.id("eagle_flame");
    private static final ResourceLocation FLAME_SKILL = Noellesroles.id("eagle_flame_breath");

    private static final double FLAME_RANGE = 8.0D;
    private static final double MUZZLE_RADIUS = 0.10D;
    private static final int FIRST_BURN_TICKS = 20;
    private static final int REPEAT_BURN_TICKS = 30;

    private static boolean registered;

    public EagleRole(ResourceLocation id) {
        super(id, 0xE2A23E, NormalRole.RoleType.INDEPENDENT_WIN_NEUTRAL, SRERole.MoodType.FAKE,
                Integer.MAX_VALUE, true);
        setRoleData(EagleRoleData::new);
        setNeutrals(true);
        setCustomMoodFlag("noellesroles:hud/mood_eagle");
        setInstinctType(InstinctType.NONE, InstinctType.OBSERVER_ROLE_COLOR);
    }

    @Override
    public boolean canUseInstinct(Player player) {
        EagleRoleData data = data(player);
        return data != null && data.unlocked;
    }

    @Override
    public List<ShopEntry> getShopEntries() {
        List<ShopEntry> entries = new ArrayList<>();
        entries.add(new ShopEntry(TMMItems.LOCKPICK.getDefaultInstance(), 100, ShopEntry.Type.TOOL));
        return entries;
    }

    public static EagleRoleData data(Player player) {
        return player == null ? null : RoleData.getNullable(EagleRoleData.class, player);
    }

    public static boolean isEagle(Player player) {
        return player != null && player.level() != null
                && SREGameWorldComponent.KEY.get(player.level()).getRole(player) instanceof EagleRole;
    }

    public static void register() {
        if (registered) {
            return;
        }
        registered = true;

        // 老鹰打开任务点透视后即可看到激光轰击装置，无需改渲染代码或新增按键。
        LaserStrikeCenterBlock.specialTaskInstinctViewer = player -> player != null
                && player.level() != null
                && SRERoleWorldComponent.KEY.get(player.level()).isRole(player, ModRoles.EAGLE);

        GameUtilityEvents.BEFORE_KILL.register((victim, spawnBody, killer, reason, force) -> {
            if (!(victim instanceof ServerPlayer eagle) || !isEagle(eagle)) {
                return true;
            }
            if (!GameConstants.DeathReasons.LASER_PENETRATE.equals(reason)) {
                return true;
            }
            onLaserHit(eagle);
            return false;
        });

        RoleSkill.register(ModRoles.EAGLE,
                RoleSkill.skill(FLAME_SKILL, "skill.noellesroles.eagle.flame", EagleRole::toggleFlame)
                        .toggleable(true).noAnnouncement().showOnHud(false).build());

        GameplayExtensionEvents.GAME_END_RESULT.register((level, proposed, result) -> {
            if (!isSettlementLocked(level)) {
                return result;
            }
            ServerPlayer eagle = findUnlockedEagle(level);
            if (eagle == null) {
                return result;
            }
            var roundEnd = SREGameRoundEndComponent.KEY.get(level);
            if (roundEnd != null && ModRoles.EAGLE_ID.getPath().equals(roundEnd.CustomWinnerID)) {
                return GameUtils.WinStatus.CUSTOM;
            }
            if (VictoryExclusionApi.countAliveForIndependentWin(level, ModRoles.EAGLE_ID) <= 1) {
                RoleUtils.customWinnerWin(level, GameUtils.WinStatus.CUSTOM, ModRoles.EAGLE_ID.getPath(),
                        OptionalInt.of(ModRoles.EAGLE.color()));
                return GameUtils.WinStatus.CUSTOM;
            }
            GameUtils.WinStatus effective = result == null || result == GameUtils.WinStatus.NOT_MODIFY
                    ? proposed : result;
            if (isOrdinaryEnding(proposed) || isOrdinaryEnding(effective)) {
                return GameUtils.WinStatus.NONE;
            }
            return result;
        });
    }

    /** 解锁所需充能：当前人数 / 6 - 1，至少 2 次。 */
    private static int requiredCharges(ServerLevel level) {
        int players = SREGameWorldComponent.KEY.get(level).getStartingPlayerCount();
        return Math.max(2, players / 6 - 1);
    }

    /** 激光命中时充能；免疫由 BEFORE_KILL 返回 false 实现。 */
    private static void onLaserHit(ServerPlayer eagle) {
        addCharge(eagle, 1);
    }

    /** 供领袖技能等外部来源充能，解锁广播与音效保持同一套逻辑。 */
    public static void addCharge(ServerPlayer eagle, int amount) {
        if (!GameUtils.isGameStarted || !GameUtils.isPlayerAliveAndSurvival(eagle) || amount <= 0) {
            return;
        }
        EagleRoleData data = data(eagle);
        if (data == null || data.unlocked) {
            return;
        }
        int required = requiredCharges(eagle.serverLevel());
        if (data.requiredCharges != required) {
            data.requiredCharges = required;
        }
        data.charge = Math.min(required, data.charge + amount);
        if (data.charge >= required) {
            data.unlocked = true;
            Component message = Component.translatable("message.noellesroles.eagle.unlocked")
                    .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD);
            for (ServerPlayer viewer : eagle.serverLevel().players()) {
                SRENetworkMessageUtils.sendBroadcast(viewer, message);
            }
            eagle.serverLevel().playSound(null, eagle.blockPosition(), SoundEvents.PHANTOM_BITE,
                    SoundSource.PLAYERS, 1.2F, 1.0F);
        } else {
            eagle.displayClientMessage(
                    Component.translatable("message.noellesroles.eagle.charge", data.charge, required), true);
        }
        data.sync();
    }

    /** 再按一次技能键关闭喷火；解锁前按下只给出提示。 */
    private static boolean toggleFlame(RoleSkill.RoleSkillContext context) {
        ServerPlayer eagle = context.player();
        if (eagle.isSpectator() || !GameUtils.isGameStarted || !isEagle(eagle)
                || !GameUtils.isPlayerAliveAndSurvival(eagle)) {
            return false;
        }
        EagleRoleData data = data(eagle);
        if (data == null) {
            return false;
        }
        if (!data.unlocked) {
            eagle.displayClientMessage(Component.translatable("message.noellesroles.eagle.locked"), true);
            return false;
        }
        data.flaming = !data.flaming;
        if (!data.flaming) {
            data.clearBurn();
        }
        eagle.displayClientMessage(Component.translatable(data.flaming
                ? "message.noellesroles.eagle.flame_start" : "message.noellesroles.eagle.flame_stop"), true);
        data.sync();
        return true;
    }

    /** 每 tick 推送一个自定义形状粒子包，并在同一份锥形判定里结算灼烧。 */
    public static void tick(ServerPlayer eagle, EagleRoleData data) {
        ServerLevel level = eagle.serverLevel();
        int required = requiredCharges(level);
        if (data.requiredCharges != required) {
            data.requiredCharges = required;
            data.sync();
        }
        if (!GameUtils.isGameStarted || !GameUtils.isPlayerAliveAndSurvival(eagle) || !data.flaming
                || !data.unlocked) {
            if (!data.flaming && !data.burnTicksEmpty()) {
                data.clearBurn();
            }
            return;
        }

        Vec3 origin = eagle.getEyePosition();
        Vec3 look = eagle.getLookAngle().normalize();
        // 与场景喷火装置喷火时相同的轰鸣声：每 8 tick 一次，按位置广播给附近玩家。
        if (level.getGameTime() % 8L == 0L) {
            level.playSound(null, eagle.blockPosition(), SoundEvents.FIRE_AMBIENT,
                    SoundSource.PLAYERS, 1.0F, 0.8F);
        }
        // 每 tick 推一个自定义形状粒子包给 64 格内全体玩家，是本职业最大的带宽开销。
        // 「启动流量优化」开启后按配置的频率除数降频；下发时长同步拉长，
        // 客户端按 duration 连续渲染，视觉上不会出现闪断。
        int fxDivisor = Math.max(1, TrafficOptimization.particleFrequencyDivisor());
        if (level.getGameTime() % fxDivisor == 0L) {
            ParticleFx.sendCustom(level, FLAME_FX, origin, fxDivisor,
                    eagle.getYRot(), eagle.getXRot(), (float) FLAME_RANGE);
        }

        for (ServerPlayer target : level.players()) {
            UUID id = target.getUUID();
            if (target == eagle || !GameUtils.isPlayerAliveAndSurvival(target)) {
                data.clearBurn(id);
                continue;
            }
            if (!inFlame(origin, look, target)) {
                data.clearBurn(id);
                continue;
            }
            target.igniteForSeconds(2);
            int ticks = data.addBurnTick(id);
            int hits = data.burnHits(id);
            int threshold = FIRST_BURN_TICKS + hits * REPEAT_BURN_TICKS;
            if (ticks >= threshold) {
                data.registerBurnHit(id);
                GameUtils.killPlayer(target, true, eagle, GameConstants.DeathReasons.FLAMETHROWER_BURNED);
            }
        }
    }

    private static boolean inFlame(Vec3 origin, Vec3 look, ServerPlayer target) {
        Vec3 towards = target.getEyePosition().subtract(origin);
        double along = towards.dot(look);
        if (along <= 0.0D || along > FLAME_RANGE) {
            return false;
        }
        Vec3 sideways = towards.subtract(look.scale(along));
        double radius = MUZZLE_RADIUS + (1.0D - MUZZLE_RADIUS) * (along / FLAME_RANGE);
        // 锥形火焰无视墙体，只按距离与角度判定命中。
        return sideways.length() <= radius;
    }

    /** 解锁且存活的老鹰在场时锁住常规结算，参考纵火犯的锁局方式。 */
    public static boolean isSettlementLocked(ServerLevel level) {
        if (level == null || !GameUtils.isGameStarted) {
            return false;
        }
        var game = SREGameWorldComponent.KEY.get(level);
        if (game.getGameStatus() != SREGameWorldComponent.GameStatus.ACTIVE) {
            return false;
        }
        return findUnlockedEagle(level) != null;
    }

    /** 老鹰要亲自杀光对手，包括时间耗尽在内的常规结局都要拦下。 */
    public static boolean isOrdinaryEnding(GameUtils.WinStatus status) {
        return status == GameUtils.WinStatus.KILLERS || status == GameUtils.WinStatus.PASSENGERS
                || status == GameUtils.WinStatus.TIME;
    }

    private static ServerPlayer findUnlockedEagle(ServerLevel level) {
        for (ServerPlayer player : level.getPlayers(GameUtils::isPlayerAliveAndSurvival)) {
            EagleRoleData data = data(player);
            if (isEagle(player) && data != null && data.unlocked) {
                return player;
            }
        }
        return null;
    }

    @Override
    public GameUtils.WinStatus checkWin(ServerPlayer player, GameUtils.WinStatus original) {
        if (!isEagle(player) || !GameUtils.isPlayerAliveAndSurvival(player)) {
            return GameUtils.WinStatus.NOT_MODIFY;
        }
        EagleRoleData data = data(player);
        if (data == null || !data.unlocked) {
            return GameUtils.WinStatus.NOT_MODIFY;
        }
        // 轮盘恶魔这类不影响独立胜利结算的职业不应算作老鹰的猎杀目标。
        if (VictoryExclusionApi.countAliveForIndependentWin(player.serverLevel(), identifier()) > 1) {
            return GameUtils.WinStatus.NOT_MODIFY;
        }
        return GameUtils.WinStatus.CUSTOM;
    }

    @Override
    public boolean didPlayerWin(ServerPlayer player, boolean original, GameUtils.WinStatus status) {
        if (!isEagle(player)) {
            return original;
        }
        EagleRoleData data = data(player);
        if (data == null || !data.unlocked) {
            return original;
        }
        var roundEnd = SREGameRoundEndComponent.KEY.get(player.level());
        return original || status == GameUtils.WinStatus.CUSTOM && roundEnd != null
                && identifier().getPath().equals(roundEnd.CustomWinnerID);
    }
}
