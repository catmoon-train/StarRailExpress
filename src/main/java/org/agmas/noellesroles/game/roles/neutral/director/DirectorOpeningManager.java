package org.agmas.noellesroles.game.roles.neutral.director;

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.cca.SREArmorPlayerComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.GameUtils.WinStatus;
import io.wifi.starrailexpress.index.TMMItems;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.game.fake_steve.FakeSteveDirector;
import org.agmas.noellesroles.game.moment.MomentManager;
import org.agmas.noellesroles.game.moment.MomentType;
import org.agmas.noellesroles.game.roles.neutral.leader.LeaderFollowerEffects;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role_data.neutral.DirectorRoleData;
import org.agmas.noellesroles.role_data.neutral.LeadActorRoleData;
import org.agmas.noellesroles.utils.RoleUtils;
import org.agmas.noellesroles.utils.ReplayEventLog;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.UUID;

/**
 * 导演「开幕时刻」全流程控制器：主演身份转换与恢复、武器分配、演绎推进、超时结算与亡命徒暂停联动。
 */
public final class DirectorOpeningManager {

    public static final int OPENING_DURATION_TICKS = 210 * 20; // 3分30秒
    public static final int ACT_INTERVAL_TICKS = 10 * 20;      // 10秒演绎间隔
    public static final int ACT_GLOW_TICKS = 5 * 20;           // 完成后发光5秒
    public static final int HIT_CONTROL_TICKS = 10 * 20;       // 命中后控制10秒
    public static final ResourceLocation PERFORMANCE_FAILED_DEATH = Noellesroles.id("performance_failed");

    private static final Map<ServerLevel, OpeningSession> SESSIONS = new IdentityHashMap<>();

    private static final class OpeningSession {
        final UUID directorUuid;
        final String directorName;
        final UUID leadActorUuid;
        final SRERole originalRole;
        final List<ItemStack> savedMain;
        final List<ItemStack> savedArmor;
        final List<ItemStack> savedOffhand;
        final List<DirectorWeaponType> rehearsalList;
        int currentIndex = 0;
        int intervalTicks = 0;
        /** 上一次推进演绎的世界时间（tick），用于保证同一次命中只算一次演绎。 */
        long lastActGameTime = Long.MIN_VALUE;
        boolean pausedForDesperado = false;
        boolean leaderSpeedBoost = false;
        boolean ending = false;

        OpeningSession(UUID directorUuid, String directorName, UUID leadActorUuid,
                SRERole originalRole, Inventory inv, List<DirectorWeaponType> rehearsalList) {
            this.directorUuid = directorUuid;
            this.directorName = directorName;
            this.leadActorUuid = leadActorUuid;
            this.originalRole = originalRole;
            this.savedMain = copyList(inv.items);
            this.savedArmor = copyList(inv.armor);
            this.savedOffhand = copyList(inv.offhand);
            this.rehearsalList = new ArrayList<>(rehearsalList);
        }

        private static List<ItemStack> copyList(List<ItemStack> src) {
            List<ItemStack> copy = new ArrayList<>(src.size());
            for (ItemStack s : src) {
                copy.add(s == null || s.isEmpty() ? ItemStack.EMPTY : s.copy());
            }
            return copy;
        }
    }

    private DirectorOpeningManager() {
    }

    /** 是否因亡命徒插队而暂停：统一走时刻管理器的暂停判定，不在本类另写一套。 */
    public static boolean isDesperadoPaused(ServerLevel level) {
        return MomentManager.isPaused(level, MomentType.DIRECTOR_OPENING);
    }

    public static boolean startOpening(ServerPlayer director, DirectorRoleData data) {
        if (director == null || data == null || !(director.level() instanceof ServerLevel level)) {
            return false;
        }
        if (data.openingUsed) {
            director.displayClientMessage(
                    Component.translatable("message.noellesroles.director.opening_already_used")
                            .withStyle(ChatFormatting.RED),
                    true);
            return false;
        }
        // 统一时刻「一局一次」：本局已经播过开幕（例如导演中途被重新赋予职业、openingUsed 被重置）时不再重开，
        // 否则 MomentManager.trigger 会失败而进度永远停在 0，开幕既不倒计时也不会超时结算。
        if (!MomentManager.canTrigger(level, MomentType.DIRECTOR_OPENING)) {
            director.displayClientMessage(
                    Component.translatable("message.noellesroles.director.opening_already_used")
                            .withStyle(ChatFormatting.RED),
                    true);
            return false;
        }
        if (SESSIONS.containsKey(level)) {
            return false;
        }
        if (isDesperadoPaused(level)) {
            director.displayClientMessage(
                    Component.translatable("message.noellesroles.director.opening_paused_by_desperado")
                            .withStyle(ChatFormatting.RED),
                    true);
            return false;
        }
        if (data.selectedActorUuid == null) {
            director.displayClientMessage(
                    Component.translatable("message.noellesroles.director.no_actor_selected")
                            .withStyle(ChatFormatting.RED),
                    true);
            return false;
        }
        int required = Math.max(1, DirectorRole.resolveRequiredFilmCount(director));
        data.requiredFilmCount = required;
        if (data.rehearsalList.size() < required) {
            director.displayClientMessage(
                    Component.translatable("message.noellesroles.director.not_enough_films",
                            data.rehearsalList.size(), required)
                            .withStyle(ChatFormatting.RED),
                    true);
            return false;
        }

        ServerPlayer target = level.getServer().getPlayerList().getPlayer(data.selectedActorUuid);
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(level);
        if (target == null || target.level() != level || target.equals(director)
                || !GameUtils.isPlayerAliveAndSurvival(target)
                || FakeSteveDirector.isReplaced(target)) {
            director.displayClientMessage(
                    Component.translatable("message.noellesroles.director.actor_unavailable")
                            .withStyle(ChatFormatting.RED),
                    true);
            return false;
        }
        SRERole prevRole = game.getRole(target);
        if (prevRole == null || !prevRole.canBeRandomedDefination()) {
            director.displayClientMessage(
                    Component.translatable("message.noellesroles.director.actor_excluded")
                            .withStyle(ChatFormatting.RED),
                    true);
            return false;
        }

        data.openingUsed = true;
        OpeningSession session = new OpeningSession(
                director.getUUID(), director.getScoreboardName(), target.getUUID(),
                prevRole, target.getInventory(), data.rehearsalList);
        SESSIONS.put(level, session);

        // 保留钥匙与信件，清除其余物品
        clearExceptKeysAndLetters(target);

        // 转职为主演并发送报幕
        RoleUtils.changeRole(target, ModRoles.LEAD_ACTOR, true, false, false, false, true);
        RoleUtils.sendWelcomeAnnouncement(target, ModRoles.LEAD_ACTOR);

        // 给予主演 2 层护盾
        SREArmorPlayerComponent.KEY.get(target).addArmor(2);
        LeadActorRoleData actorData = RoleData.getNullable(LeadActorRoleData.class, target);
        if (actorData != null) {
            actorData.grantedShieldLayers = 2;
        }

        // 若导演是领袖的追随者，为其召唤的主演赋予永久速度 1
        if (LeaderFollowerEffects.isFollowerOfLeader(director)) {
            applyLeaderSpeedToActor(target, actorData, session);
        }

        // 触发统一时刻（上面已按「一局一次」预检，此处必定成功）
        MomentManager.trigger(level, MomentType.DIRECTOR_OPENING);

        // 回放记录：导演开幕时刻触发
        ReplayEventLog.record("replay.event.moment.director_opening", ReplayEventLog.player(director));

        // 全服广播：让所有玩家知道剧作正式开演（不暴露主演身份）
        level.getServer().getPlayerList().broadcastSystemMessage(
                Component.translatable("message.noellesroles.director.opening_broadcast")
                        .withStyle(ChatFormatting.GOLD),
                false);

        // 发放第一段演绎的武器
        DirectorWeaponType firstWeapon = session.rehearsalList.get(0);
        giveWeaponToActor(target, firstWeapon);

        syncSessionToBoth(level, session, director, target);

        director.displayClientMessage(
                Component.translatable("message.noellesroles.director.opening_started", target.getName())
                        .withStyle(ChatFormatting.GOLD),
                true);
        target.displayClientMessage(
                Component.translatable("message.noellesroles.lead_actor.assigned_weapon", firstWeapon.displayName())
                        .withStyle(ChatFormatting.AQUA),
                true);
        return true;
    }

    public static void tickWorld(ServerLevel level) {
        OpeningSession session = SESSIONS.get(level);
        if (session == null || session.ending) {
            return;
        }
        boolean desperado = isDesperadoPaused(level);
        if (desperado) {
            if (!session.pausedForDesperado) {
                session.pausedForDesperado = true;
                syncSessionToBoth(level, session, null, null);
            }
            return;
        }
        if (session.pausedForDesperado) {
            session.pausedForDesperado = false;
            syncSessionToBoth(level, session, null, null);
        }

        // 倒计时统一取时刻管理器的进度：亡命徒插队期间由管理器冻结，不在此另算。
        int remaining = remainingTicks(level);
        if (remaining <= 0) {
            handleTimeout(level, session);
            return;
        }

        boolean urgentSync = false;
        if (session.intervalTicks > 0) {
            session.intervalTicks--;
            if (session.intervalTicks == 0 && session.currentIndex < session.rehearsalList.size()) {
                ServerPlayer actor = resolvePlayer(level, session.leadActorUuid);
                DirectorWeaponType next = session.rehearsalList.get(session.currentIndex);
                if (actor != null && GameUtils.isPlayerAliveAndSurvival(actor)) {
                    giveWeaponToActor(actor, next);
                    actor.displayClientMessage(
                            Component.translatable("message.noellesroles.lead_actor.assigned_weapon",
                                    next.displayName()).withStyle(ChatFormatting.AQUA),
                            true);
                }
                urgentSync = true;
            }
        }

        if (urgentSync || remaining % 20 == 0) {
            syncSessionToBoth(level, session, null, null);
        }
    }

    /** 剩余时长（tick）：由统一时刻管理器的进度推导，避免在会话里另存一份倒计时。 */
    private static int remainingTicks(ServerLevel level) {
        return Math.max(0, OPENING_DURATION_TICKS - MomentManager.progress(level, MomentType.DIRECTOR_OPENING));
    }

    /**
     * 主演命中拦截：主演无法击杀任何玩家（强制死亡除外），命中时施加 10 秒控制，并在匹配当前演绎武器时推进进度。
     */
    public static boolean onAllowPlayerDeathWithKiller(Player victim, Player killer, ResourceLocation deathReason) {
        if (!(victim instanceof ServerPlayer target) || !(killer instanceof ServerPlayer actor)) {
            return true;
        }
        if (GameConstants.DeathReasons.FELL_OUT_OF_TRAIN.equals(deathReason)) {
            return true;
        }
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(actor.level());
        if (!game.isRunning() || !game.isRole(actor, ModRoles.LEAD_ACTOR)) {
            return true;
        }

        if (actor.level() instanceof ServerLevel level) {
            OpeningSession session = SESSIONS.get(level);
            if (session != null && target.getUUID().equals(session.directorUuid)) {
                actor.displayClientMessage(
                        Component.translatable("message.noellesroles.lead_actor.cannot_hit_director")
                                .withStyle(ChatFormatting.RED),
                        true);
                return false;
            }

            // 命中除导演外玩家：对方存活并获得 10 秒控制效果
            applyControlEffects(target);

            if (session != null && !session.ending && session.leadActorUuid.equals(actor.getUUID())
                    && !session.pausedForDesperado && !isDesperadoPaused(level)
                    && session.intervalTicks <= 0
                    // 同一次命中（例如手榴弹一次爆炸同时命中多名玩家）只算一次演绎
                    && level.getGameTime() != session.lastActGameTime
                    && session.currentIndex < session.rehearsalList.size()) {
                DirectorWeaponType expected = session.rehearsalList.get(session.currentIndex);
                if (expected.matchesDeathReason(deathReason)) {
                    advanceAct(level, session, actor, expected);
                } else {
                    actor.displayClientMessage(
                            Component.translatable("message.noellesroles.lead_actor.wrong_weapon",
                                    expected.displayName()).withStyle(ChatFormatting.YELLOW),
                            true);
                }
            }
        }
        return false;
    }

    private static void advanceAct(ServerLevel level, OpeningSession session, ServerPlayer actor,
            DirectorWeaponType completedWeapon) {
        session.lastActGameTime = level.getGameTime();
        clearWeaponType(actor, completedWeapon);
        actor.addEffect(new MobEffectInstance(MobEffects.GLOWING, ACT_GLOW_TICKS, 0, false, false, true));
        actor.playNotifySound(SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 1.0F, 1.2F);
        // 回放记录：主演完成一次演绎（须在结算改变职业前记录，保证显示为主演）
        ReplayEventLog.record("replay.event.lead_actor.act_completed",
                ReplayEventLog.player(actor), completedWeapon.displayName());

        session.currentIndex++;
        if (session.currentIndex >= session.rehearsalList.size()) {
            // 完成全部演绎：导演与主演共同取得独立胜利
            session.ending = true;
            SESSIONS.remove(level);
            MomentManager.end(level, MomentType.DIRECTOR_OPENING);
            syncSessionEnded(level, session);
            RoleUtils.customWinnerWin(level, WinStatus.CUSTOM, ModRoles.DIRECTOR_ID.getPath(),
                    OptionalInt.of(ModRoles.DIRECTOR.color()));
            return;
        }

        session.intervalTicks = ACT_INTERVAL_TICKS;
        syncSessionToBoth(level, session, null, actor);
        actor.displayClientMessage(
                Component.translatable("message.noellesroles.lead_actor.act_completed",
                        completedWeapon.displayName(), session.currentIndex, session.rehearsalList.size())
                        .withStyle(ChatFormatting.GREEN),
                true);
        ServerPlayer director = resolvePlayer(level, session.directorUuid);
        if (director != null) {
            director.displayClientMessage(
                    Component.translatable("message.noellesroles.director.act_completed",
                            completedWeapon.displayName(), session.currentIndex, session.rehearsalList.size())
                            .withStyle(ChatFormatting.GREEN),
                    true);
        }
    }

    public static void onPlayerDeath(Player victim) {
        if (!(victim instanceof ServerPlayer sp) || !(sp.level() instanceof ServerLevel level)) {
            return;
        }
        OpeningSession session = SESSIONS.get(level);
        if (session == null || session.ending) {
            return;
        }
        // 亡命徒时刻期间，即使导演/主演死亡也不变更职业、不结束开幕时刻
        if (isDesperadoPaused(level) || session.pausedForDesperado) {
            return;
        }

        UUID deadId = sp.getUUID();
        if (deadId.equals(session.directorUuid)) {
            session.ending = true;
            SESSIONS.remove(level);
            MomentManager.end(level, MomentType.DIRECTOR_OPENING);
            restoreLeadActor(level, session);
            syncSessionEnded(level, session);
        } else if (deadId.equals(session.leadActorUuid)) {
            session.ending = true;
            SESSIONS.remove(level);
            MomentManager.end(level, MomentType.DIRECTOR_OPENING);
            restoreLeadActor(level, session);
            syncSessionEnded(level, session);
            ServerPlayer director = resolvePlayer(level, session.directorUuid);
            if (director != null && GameUtils.isPlayerAliveAndSurvival(director)) {
                GameUtils.killPlayer(director, true, null, PERFORMANCE_FAILED_DEATH, true);
            }
        }
    }

    private static void handleTimeout(ServerLevel level, OpeningSession session) {
        session.ending = true;
        SESSIONS.remove(level);
        MomentManager.end(level, MomentType.DIRECTOR_OPENING);

        ServerPlayer director = resolvePlayer(level, session.directorUuid);
        ServerPlayer actor = resolvePlayer(level, session.leadActorUuid);
        syncSessionEnded(level, session);

        if (director != null && GameUtils.isPlayerAliveAndSurvival(director)) {
            GameUtils.killPlayer(director, true, null, GameConstants.DeathReasons.TIMEOUT, true);
        }
        if (actor != null && GameUtils.isPlayerAliveAndSurvival(actor)) {
            GameUtils.killPlayer(actor, true, null, GameConstants.DeathReasons.TIMEOUT, true);
        }
    }

    private static void restoreLeadActor(ServerLevel level, OpeningSession session) {
        ServerPlayer actor = resolvePlayer(level, session.leadActorUuid);
        if (actor == null) {
            return;
        }
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(level);
        if (!game.isRole(actor, ModRoles.LEAD_ACTOR)) {
            return;
        }

        cleanupLeadActorEffects(actor);
        if (session.originalRole != null) {
            RoleUtils.changeRole(actor, session.originalRole, true, false, false, false, true);
        }
        restoreInventory(actor, session);
        actor.displayClientMessage(
                Component.translatable("message.noellesroles.lead_actor.restored")
                        .withStyle(ChatFormatting.YELLOW),
                true);
    }

    public static void cleanupLeadActorEffects(ServerPlayer actor) {
        if (actor == null) {
            return;
        }
        LeadActorRoleData data = RoleData.getNullable(LeadActorRoleData.class, actor);
        if (data != null) {
            if (data.grantedShieldLayers > 0) {
                SREArmorPlayerComponent armor = SREArmorPlayerComponent.KEY.get(actor);
                int remove = Math.min(data.grantedShieldLayers, armor.getNormalArmor());
                if (remove > 0) {
                    armor.addArmor(-remove);
                }
                data.grantedShieldLayers = 0;
            }
            if (data.hasLeaderSpeedBoost) {
                actor.removeEffect(MobEffects.MOVEMENT_SPEED);
                data.hasLeaderSpeedBoost = false;
            }
            data.sync();
        }
    }

    public static void onLeadActorShieldBroken(ServerPlayer actor) {
        if (actor == null) {
            return;
        }
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(actor.level());
        if (!game.isRole(actor, ModRoles.LEAD_ACTOR)) {
            return;
        }
        LeadActorRoleData data = RoleData.getNullable(LeadActorRoleData.class, actor);
        if (data != null && data.grantedShieldLayers > 0) {
            data.grantedShieldLayers--;
            data.sync();
        }
    }

    /** 领袖招募导演后，若其已开幕且主演仍存活，为当前主演立即补充永久速度 1。 */
    public static void onDirectorBecameFollower(ServerPlayer director) {
        if (director == null || !(director.level() instanceof ServerLevel level)) {
            return;
        }
        OpeningSession session = SESSIONS.get(level);
        if (session == null || !session.directorUuid.equals(director.getUUID())) {
            return;
        }
        ServerPlayer actor = resolvePlayer(level, session.leadActorUuid);
        if (actor == null || !GameUtils.isPlayerAliveAndSurvival(actor)) {
            return;
        }
        if (SREGameWorldComponent.KEY.get(level).isRole(actor, ModRoles.LEAD_ACTOR)) {
            LeadActorRoleData actorData = RoleData.getNullable(LeadActorRoleData.class, actor);
            applyLeaderSpeedToActor(actor, actorData, session);
            if (actorData != null) {
                actorData.sync();
            }
        }
    }

    @Nullable
    public static ServerPlayer getDirectorForActor(ServerPlayer actor) {
        if (actor == null || !(actor.level() instanceof ServerLevel level)) {
            return null;
        }
        OpeningSession session = SESSIONS.get(level);
        if (session != null && session.leadActorUuid.equals(actor.getUUID())) {
            return resolvePlayer(level, session.directorUuid);
        }
        LeadActorRoleData data = RoleData.getNullable(LeadActorRoleData.class, actor);
        if (data != null && data.directorUuid != null) {
            return resolvePlayer(level, data.directorUuid);
        }
        return null;
    }

    private static void applyLeaderSpeedToActor(ServerPlayer actor, @Nullable LeadActorRoleData actorData,
            OpeningSession session) {
        actor.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, -1, 0, true, false, false));
        session.leaderSpeedBoost = true;
        if (actorData != null) {
            actorData.hasLeaderSpeedBoost = true;
        }
    }

    private static void applyControlEffects(ServerPlayer target) {
        target.addEffect(new MobEffectInstance(ModEffects.MOVE_BANED, HIT_CONTROL_TICKS, 0, false, false, true));
        target.addEffect(new MobEffectInstance(ModEffects.TURN_BANED, HIT_CONTROL_TICKS, 0, false, false, true));
        target.addEffect(new MobEffectInstance(ModEffects.USED_BANED, HIT_CONTROL_TICKS, 0, false, false, true));
    }

    private static void clearExceptKeysAndLetters(ServerPlayer player) {
        Inventory inv = player.getInventory();
        for (int i = 0; i < inv.items.size(); i++) {
            if (!isPreservedItem(inv.items.get(i))) {
                inv.items.set(i, ItemStack.EMPTY);
            }
        }
        for (int i = 0; i < inv.armor.size(); i++) {
            if (!isPreservedItem(inv.armor.get(i))) {
                inv.armor.set(i, ItemStack.EMPTY);
            }
        }
        for (int i = 0; i < inv.offhand.size(); i++) {
            if (!isPreservedItem(inv.offhand.get(i))) {
                inv.offhand.set(i, ItemStack.EMPTY);
            }
        }
    }

    private static boolean isPreservedItem(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        return stack.is(TMMItems.KEY)
                || stack.is(TMMItems.LETTER)
                || stack.is(ModItems.LETTER_ITEM);
    }

    private static void restoreInventory(ServerPlayer player, OpeningSession session) {
        Inventory inv = player.getInventory();
        for (int i = 0; i < inv.items.size() && i < session.savedMain.size(); i++) {
            inv.items.set(i, session.savedMain.get(i).copy());
        }
        for (int i = 0; i < inv.armor.size() && i < session.savedArmor.size(); i++) {
            inv.armor.set(i, session.savedArmor.get(i).copy());
        }
        for (int i = 0; i < inv.offhand.size() && i < session.savedOffhand.size(); i++) {
            inv.offhand.set(i, session.savedOffhand.get(i).copy());
        }
        player.inventoryMenu.broadcastChanges();
    }

    private static void giveWeaponToActor(ServerPlayer actor, DirectorWeaponType weapon) {
        ItemStack stack = weapon.createWeaponStack();
        if (!RoleUtils.insertStackInFreeSlot(actor, stack)) {
            actor.drop(stack, false);
        }
    }

    private static void clearWeaponType(ServerPlayer actor, DirectorWeaponType weapon) {
        Inventory inv = actor.getInventory();
        for (var list : inv.compartments) {
            for (int i = 0; i < list.size(); i++) {
                if (weapon.matchesItem(list.get(i))) {
                    list.set(i, ItemStack.EMPTY);
                }
            }
        }
    }

    private static void syncSessionToBoth(ServerLevel level, OpeningSession session,
            @Nullable ServerPlayer directorOpt, @Nullable ServerPlayer actorOpt) {
        ServerPlayer director = directorOpt != null ? directorOpt : resolvePlayer(level, session.directorUuid);
        ServerPlayer actor = actorOpt != null ? actorOpt : resolvePlayer(level, session.leadActorUuid);

        int weaponOrd = (session.intervalTicks <= 0 && session.currentIndex < session.rehearsalList.size())
                ? session.rehearsalList.get(session.currentIndex).ordinal()
                : -1;
        int remaining = remainingTicks(level);

        if (director != null) {
            DirectorRoleData dData = RoleData.getNullable(DirectorRoleData.class, director);
            if (dData != null) {
                dData.openingActive = true;
                dData.openingPaused = session.pausedForDesperado;
                dData.currentActIndex = session.currentIndex;
                dData.remainingOpeningTicks = remaining;
                dData.intervalTicks = session.intervalTicks;
                dData.sync();
            }
        }
        if (actor != null) {
            LeadActorRoleData aData = RoleData.getNullable(LeadActorRoleData.class, actor);
            if (aData != null) {
                aData.directorUuid = session.directorUuid;
                aData.directorName = session.directorName;
                aData.currentWeaponOrdinal = weaponOrd;
                aData.completedCount = session.currentIndex;
                aData.totalCount = session.rehearsalList.size();
                aData.intervalTicks = session.intervalTicks;
                aData.remainingOpeningTicks = remaining;
                aData.pausedForDesperado = session.pausedForDesperado;
                aData.hasLeaderSpeedBoost = session.leaderSpeedBoost;
                aData.sync();
            }
        }
    }

    private static void syncSessionEnded(ServerLevel level, OpeningSession session) {
        ServerPlayer director = resolvePlayer(level, session.directorUuid);
        if (director != null) {
            DirectorRoleData dData = RoleData.getNullable(DirectorRoleData.class, director);
            if (dData != null) {
                dData.openingActive = false;
                dData.openingPaused = false;
                dData.remainingOpeningTicks = 0;
                dData.intervalTicks = 0;
                dData.sync();
            }
        }
        ServerPlayer actor = resolvePlayer(level, session.leadActorUuid);
        if (actor != null) {
            LeadActorRoleData aData = RoleData.getNullable(LeadActorRoleData.class, actor);
            if (aData != null) {
                aData.currentWeaponOrdinal = -1;
                aData.intervalTicks = 0;
                aData.remainingOpeningTicks = 0;
                aData.pausedForDesperado = false;
                aData.sync();
            }
        }
    }

    @Nullable
    private static ServerPlayer resolvePlayer(ServerLevel level, @Nullable UUID uuid) {
        if (level == null || uuid == null) {
            return null;
        }
        return level.getServer().getPlayerList().getPlayer(uuid);
    }

    public static void clear(ServerLevel level) {
        if (level != null && SESSIONS.remove(level) != null) {
            // 清理路径也要出栈，避免统一管理器里残留活动时刻导致音乐不停止。
            MomentManager.end(level, MomentType.DIRECTOR_OPENING);
        }
    }

    public static void clearAll(MinecraftServer server) {
        if (server == null) {
            clearAllMaps();
            return;
        }
        for (ServerLevel level : server.getAllLevels()) {
            clear(level);
        }
    }

    public static void clearAllMaps() {
        for (ServerLevel level : new ArrayList<>(SESSIONS.keySet())) {
            MomentManager.end(level, MomentType.DIRECTOR_OPENING);
        }
        SESSIONS.clear();
    }
}
