package org.agmas.noellesroles.content.entity;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 枪械打掉亡灵不消耗枪械冷却：任何来源（含亡灵之主召唤）的亡灵被枪打掉，
 * 通用枪械冷却、JOJO 双倍、黄油手随机冷却与各枪械自己的射击冷却都必须跳过。
 */
class UndeadGunCooldownTest {

    private static final Path MAIN_GUN = Path.of(
            "src/main/java/io/wifi/starrailexpress/network/original/GunShootPayload.java");
    private static final Path SNIPER = Path.of(
            "src/main/java/io/wifi/starrailexpress/network/original/SniperShootPayload.java");
    private static final Path BANDIT = Path.of(
            "src/main/java/org/agmas/noellesroles/packet/BanditRevolverShootPayload.java");
    private static final Path CUSTOM = Path.of(
            "src/main/java/io/wifi/starrailexpress/customitem/CustomItemRuntime.java");
    private static final Path EXECUTIONER = Path.of(
            "src/main/java/org/agmas/noellesroles/game/roles/innocence/fool/FoolExecutionerGunShootC2SPacket.java");
    private static final Path ZERO_ONE_FIVE = Path.of(
            "src/main/java/org/agmas/noellesroles/content/item/ZeroOneFiveShootPayload.java");
    private static final Path ENTITY = Path.of(
            "src/main/java/org/agmas/noellesroles/content/entity/UndeadEntity.java");
    private static final Path COMBAT_EVENTS = Path.of(
            "src/main/java/org/agmas/noellesroles/init/events/NRCombatEvents.java");
    private static final Path EXECUTIONER_DATA = Path.of(
            "src/main/java/org/agmas/noellesroles/role_data/killer/ExecutionerRoleData.java");
    private static final Path OLD_MIXIN = Path.of(
            "src/main/java/org/agmas/noellesroles/mixin/roles/undead_lord/UndeadGunPayloadMixin.java");

    @Test void undeadEntityExposesSharedGunKillEntry() throws Exception {
        String source = Files.readString(ENTITY);
        assertTrue(source.contains("public boolean shotByGun(ServerPlayer shooter)"), "shotByGun 需要返回是否真的消散");
        assertTrue(source.contains(
                "public static boolean destroyByGun(Entity target, ServerPlayer shooter, double maxRange)"),
                "缺少统一的枪械命中入口");
    }

    @Test void undeadKillNeverWritesGunCooldown() throws Exception {
        String source = Files.readString(ENTITY);
        assertFalse(source.contains("LORD_SHOT_COOLDOWN_TICKS"), "打掉亡灵不应再写入领主专属冷却");
        assertFalse(source.contains("addCooldown"), "亡灵实体本身不应写入任何枪械冷却");
        assertTrue(source.contains("markUndeadGunKill(shooter);"), "枪械命中去需要标记这一枪打掉了亡灵");
        assertTrue(source.contains("public static boolean wasUndeadGunKill(ServerPlayer shooter)"),
                "缺少同一刻内的冷却豁免查询入口");
    }

    @Test void universalGunCooldownSkipsUndeadKills() throws Exception {
        String source = Files.readString(COMBAT_EVENTS);
        assertTrue(source.contains("if (!UndeadEntity.wasUndeadGunKill(player)) {"),
                "打掉亡灵的这一枪仍会写入通用枪械冷却");
        int guard = source.indexOf("wasUndeadGunKill");
        assertTrue(guard < source.indexOf("handleUniversalGunCooldown(player);"),
                "通用枪械冷却必须晚于亡灵豁免判断");
        assertTrue(guard < source.indexOf("handleJojoDoubleCooldown(player);"), "JOJO 双倍冷却必须跳过");
        assertTrue(guard < source.indexOf("handleButterFingersCooldown(player);"), "黄油手随机冷却必须跳过");

        String executionerData = Files.readString(EXECUTIONER_DATA);
        assertTrue(executionerData.contains(
                "mainHandStack.is(TMMItemTags.GUNS) && !UndeadEntity.wasUndeadGunKill(player)"),
                "处刑者狂暴半冷却也必须跳过打掉亡灵的枪");
    }

    @Test void mainGunSkipsCooldownWhenUndeadWasKilled() throws Exception {
        String source = Files.readString(MAIN_GUN);
        assertTrue(source.contains("boolean killedUndead = UndeadEntity.destroyByGun(hitEntity, player,"),
                "主枪械应以实际消散结果决定是否跳过冷却");
        assertTrue(source.contains(
                "if (!killedUndead && !player.isCreative() && mainHandStack.is(TMMItemTags.COOLDOWN_GUNS))"),
                "打掉亡灵时仍会写入枪械冷却");
        assertTrue(source.indexOf("destroyByGun") < source.indexOf("TMMItemTags.COOLDOWN_GUNS"),
                "命中判定必须早于冷却写入");
    }

    @Test void otherGunEntriesAlsoSkipCooldown() throws Exception {
        String sniper = Files.readString(SNIPER);
        assertTrue(sniper.contains("boolean killedUndead = UndeadEntity.destroyByGun(hitEntity, player,"));
        assertTrue(sniper.contains("if (killedUndead) {"));
        assertTrue(sniper.contains("player.getCooldowns().removeCooldown(mainHandStack.getItem());"),
                "狙击枪需要清掉客户端自己的冷却光圈");
        assertFalse(sniper.contains("isLordSummoned"), "领主亡灵不应再被特殊对待");

        String bandit = Files.readString(BANDIT);
        assertTrue(bandit.contains("killedUndead = undead.shotByGun(player);"));
        assertTrue(bandit.contains("if (!killedUndead && !player.isCreative())"));

        String custom = Files.readString(CUSTOM);
        // 自定义枪械：亡灵真的被消散时就跳过该发的冷却写入
        assertTrue(custom.contains("if (undead.shotByCustomGun()) {"));
        assertTrue(custom.contains("killedUndead = true;"));
        assertTrue(custom.replaceAll("\\s+", " ").contains("if (!autoMode && !killedUndead && !finalTriggered) { "
                + "applyCooldown(shooter, stack, data.shotCooldownTicks);"),
                "击杀亡灵或触发最终效果后，不应再写入单发射击冷却");
        assertFalse(custom.contains("killedLordUndead"), "自定义枪械不应再给领主亡灵额外写入冷却");

        String executioner = Files.readString(EXECUTIONER);
        assertFalse(executioner.contains("isLordSummoned"), "处刑枪打领主亡灵同样免冷却");
        assertTrue(executioner.contains("if (undead.shotByGun(shooter)) {"));
        assertTrue(executioner.contains("shooter.getCooldowns().removeCooldown(mainHandStack.getItem());"));

        String zeroOneFive = Files.readString(ZERO_ONE_FIVE);
        assertFalse(zeroOneFive.contains("isLordSummoned"), "015 打领主亡灵同样免冷却");
        assertTrue(zeroOneFive.contains("if (undead.shotByGun(player)) {"));
        assertTrue(zeroOneFive.contains("player.getCooldowns().removeCooldown(mainHandStack.getItem());"));
    }

    @Test void oldUndeadMixinIsRemoved() throws Exception {
        assertFalse(Files.exists(OLD_MIXIN), "亡灵命中逻辑已并入射击入口，混注入点应删除");
        var mixins = JsonParser.parseString(
                Files.readString(Path.of("src/main/resources/noellesroles.mixins.json"))).getAsJsonObject();
        for (String section : List.of("mixins", "client")) {
            for (var entry : mixins.getAsJsonArray(section)) {
                assertFalse(entry.getAsString().contains("UndeadGunPayloadMixin"), entry.getAsString());
            }
        }
    }
}
