package io.wifi.starrailexpress.training;

import org.junit.jupiter.api.Test;
import java.nio.file.Files;
import java.nio.file.Path;
import static org.junit.jupiter.api.Assertions.*;

/** 领域与地图/训练边界的接线回归，不替代真实服务器传送和画面验收。 */
class TrainingDomainIntegrationTest {
    private String source(String path) throws Exception {
        return Files.readString(Path.of("src/main/java", path));
    }

    @Test void environmentExemptsDomainMembersBeforeCoordinateAndHazardChecks() throws Exception {
        String world = source("io/wifi/starrailexpress/cca/SREGameWorldComponent.java");
        String detection = world.substring(world.indexOf("public static void playerEnvironmentDetection("),
                world.indexOf("public static boolean isInDarkness("));
        int domain = detection.indexOf("if (ModEffects.isInAnyDomain(player) || RivalBladesArena.protectsFighter(player)");
        int end = detection.indexOf('}', domain);
        assertTrue(domain >= 0 && end > domain, "缺少领域与决斗保护分支");
        assertTrue(end < detection.indexOf("player.getZ()"));
        assertTrue(end < detection.indexOf("checkPlayerIsOutOfAreas(player, areas)"));
        assertTrue(end < detection.indexOf("checkPlayerBannedBlocks("));
        assertTrue(end < detection.indexOf("checkPlayerDarkness("));
        String exempt = detection.substring(domain, end);
        assertTrue(exempt.contains("playerBannedBlockTime.remove(player.getUUID())"));
        assertTrue(exempt.contains("perPlayerDarknessTime.remove(player.getUUID())"));
        assertTrue(exempt.contains("return;"));
        assertFalse(detection.contains("TarotAssemblyManager.havingMeeting"));
        assertTrue(detection.contains("GameUtils.forceKillPlayer"));
    }

    @Test void spectatorMapClampUsesOnlyCurrentDomainAndLevel() throws Exception {
        String hooks = source("org/agmas/noellesroles/init/events/GameUtilityRoleHooks.java");
        assertTrue(hooks.contains("AllowSpectatorPlayerInAreas.EVENT.register"));
        assertTrue(hooks.contains("!spectator.isSpectator()"));
        assertTrue(hooks.contains("camera.level() == level"));
        assertTrue(hooks.contains("level.getEntity(camera.getId()) == camera"));
        for (String venue : new String[]{"RivalBladesArena.contains(level, pos)",
                "RouletteDevilSessions.containsActiveRoom(level, pos)", "WarlockDomainManager.containsActiveDomain(level, pos)",
                "TarotAssemblyManager.containsActiveMeeting(level, pos)", "ShinjukuDuel.containsActive(level, pos)"}) {
            assertTrue(hooks.contains(venue), venue);
        }
    }

    @Test void membershipCoversMarkAndAuthoritativeDomainRecords() throws Exception {
        String effects = source("org/agmas/noellesroles/init/ModEffects.java");
        String membership = effects.substring(effects.indexOf("public static boolean isInAnyDomain("),
                effects.indexOf("public static boolean isInBackworldOrWraithDimension("));
        assertTrue(membership.contains("entity.hasEffect(DOMAIN_MARK)"));
        assertTrue(membership.contains("entity instanceof ServerPlayer player"));
        assertTrue(membership.contains("WarlockDomainManager.isInDomain(uuid)"));
        assertTrue(membership.contains("PoolerDomainManager.isInDomain(uuid)"));
        assertTrue(membership.contains("GroselleJourneyManager.isBanished(uuid)"));
        assertTrue(membership.contains("fool.inMeeting && fool.meetingOriginalPositions.containsKey(uuid)"));
        assertFalse(membership.contains("havingMeeting"));
    }

    /**
     * 对立双刃竞技场必须作为一个独立领域接入：占用一个未被其它领域使用的新等级，
     * 在场内挂标记、离场清除，并且通用领域判定 {@code isInAnyDomain} 能认出它。
     */
    @Test void rivalBladesArenaUsesOwnDomainMarkLevel() throws Exception {
        String arena = source("org/agmas/noellesroles/game/roles/neutral/rival_blades/RivalBladesArena.java");
        assertTrue(arena.contains("DOMAIN_MARK_LEVEL = 6"));
        assertTrue(arena.contains("player.addEffect(new MobEffectInstance(ModEffects.DOMAIN_MARK, -1, DOMAIN_MARK_LEVEL,"));
        assertTrue(arena.contains("player.removeEffect(ModEffects.DOMAIN_MARK)"));
        String effects = source("org/agmas/noellesroles/init/ModEffects.java");
        String membership = effects.substring(effects.indexOf("public static boolean isInAnyDomain("),
                effects.indexOf("public static boolean isInBackworldOrWraithDimension("));
        assertTrue(membership.contains("RivalBladesArena.inDomain(uuid)"));
    }

    /**
     * 新宿决战场必须作为独立领域接入：用 8 级（9 级）领域标记、进入挂标记 / 离场只清自己那一级，
     * 通用领域判定与观战钳制的场地名单都能认出它，域内尸体按愚者开会区那套坐标清尸口径自动清除，
     * 落点也必须走程序化地图规范。
     */
    @Test void shinjukuDuelUsesOwnDomainMarkLevelAndCorpseZone() throws Exception {
        String duel = source("org/agmas/noellesroles/game/roles/shinjuku/ShinjukuDuel.java");
        assertTrue(duel.contains("private static final int MARK = 8"));
        assertTrue(duel.contains("new MobEffectInstance(ModEffects.DOMAIN_MARK, -1, MARK,"));
        assertTrue(duel.contains("ModEffects.getDomainMarkLevel(p) == MARK) p.removeEffect(ModEffects.DOMAIN_MARK)"));
        assertTrue(duel.contains("hasDomainSanctuary(a) || ModEffects.hasDomainSanctuary(b)"));
        assertTrue(duel.contains("public static boolean containsActive(ServerLevel level, Vec3 pos)"));
        assertTrue(duel.contains("arena.covers(body.position())"));
        String arena = source("org/agmas/noellesroles/game/roles/shinjuku/ShinjukuArena.java");
        assertTrue(arena.contains("public static boolean inCorpseCleanupZone(double x, double z)"));
        assertTrue(arena.contains("ProceduralMapPlacement.requireValidBox(corner, EXTENT * 2 + 1, EXTENT * 2 + 1, \"新宿决战场\")"));
        assertTrue(arena.contains("arena.clearLeftovers();"));
        String effects = source("org/agmas/noellesroles/init/ModEffects.java");
        String membership = effects.substring(effects.indexOf("public static boolean isInAnyDomain("),
                effects.indexOf("public static boolean isInBackworldOrWraithDimension("));
        assertTrue(membership.contains("ShinjukuDuel.locked(player)"));
        String hooks = source("org/agmas/noellesroles/init/events/GameUtilityRoleHooks.java");
        assertTrue(hooks.contains("ShinjukuDuel.containsActive(level, pos)"));
        String zones = source("org/agmas/noellesroles/utils/BodyCleanupZones.java");
        assertTrue(zones.contains("ShinjukuArena.inCorpseCleanupZone(x, z)"));
        String body = source("io/wifi/starrailexpress/content/entity/PlayerBodyEntity.java");
        assertTrue(body.contains("ShinjukuArena.inCorpseCleanupZone(this.getX(), this.getZ())"));
    }

    @Test void trainingDoesNotReclaimDomainPositionOrReviveParticipants() throws Exception {
        String session = source("io/wifi/starrailexpress/training/TrainingSession.java");
        assertTrue(session.contains("owner.serverLevel() == level() && org.agmas.noellesroles.init.ModEffects.isInAnyDomain(owner)"));
        assertTrue(session.contains("if (!inDomain && (owner.serverLevel() != level()"));
        assertTrue(session.contains("if (!inDomain && !TrainingRules.isAlive(owner))"));
        String bots = source("io/wifi/starrailexpress/training/CarpetTrainingBots.java");
        int domain = bots.indexOf("org.agmas.noellesroles.init.ModEffects.isInAnyDomain(bot)");
        int alive = bots.indexOf("boolean alive = bot != null");
        assertTrue(domain >= 0 && domain < alive);
        String deferred = bots.substring(domain, alive);
        String controller = source("io/wifi/starrailexpress/training/TrainingBotController.java");
        assertTrue(controller.contains("ModEffects.isInAnyDomain(bot)"));
        assertTrue(controller.contains("ModEffects.isInAnyDomain(owner)"));
        assertTrue(deferred.contains("stop(entry)"));
        assertTrue(deferred.contains("entry.deadAt = -1"));
        assertTrue(deferred.contains("continue;"));
    }

    @Test void warlockUsesSameKillerLabelAndLayoutAsSwapper() throws Exception {
        String warlock = source("org/agmas/noellesroles/client/widget/WarlockDomainWidget.java");
        String swapper = source("org/agmas/noellesroles/client/widget/SwapperPlayerWidget.java");
        for (String shared : new String[]{"isVisibleKillerTeammate(", "hud.general.killer_friend",
                "ChatFormatting.GOLD", "0x80000000"}) {
            assertTrue(warlock.contains(shared), shared);
            assertTrue(swapper.contains(shared), shared);
        }
        assertTrue(warlock.contains("getRole(targetPlayer.getProfile().getId())"));
        assertTrue(warlock.contains("font.split(text, 50)"));
        assertTrue(warlock.contains("getY() + getHeight() + 4"));
    }
}
