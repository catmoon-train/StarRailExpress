package org.agmas.noellesroles.content.entity;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** 枪械打掉亡灵不消耗枪械冷却：各射击入口都必须跳过冷却写入。 */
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
    private static final Path OLD_MIXIN = Path.of(
            "src/main/java/org/agmas/noellesroles/mixin/roles/undead_lord/UndeadGunPayloadMixin.java");

    @Test void undeadEntityExposesSharedGunKillEntry() throws Exception {
        String source = Files.readString(ENTITY);
        assertTrue(source.contains("public boolean shotByGun(ServerPlayer shooter)"), "shotByGun 需要返回是否真的消散");
        assertTrue(source.contains(
                "public static boolean destroyByGun(Entity target, ServerPlayer shooter, double maxRange)"),
                "缺少统一的枪械命中入口");
    }

    @Test void mainGunSkipsCooldownWhenUndeadWasKilled() throws Exception {
        String source = Files.readString(MAIN_GUN);
        assertTrue(source.contains("UndeadEntity.destroyByGun(hitEntity, player, 30.0D)"), "主枪械入口没有结算亡灵");
        assertTrue(source.contains(
                "if (!killedUndead && !player.isCreative() && mainHandStack.is(TMMItemTags.COOLDOWN_GUNS))"),
                "打掉亡灵时仍会写入枪械冷却");
        assertTrue(source.indexOf("destroyByGun") < source.indexOf("TMMItemTags.COOLDOWN_GUNS"),
                "命中判定必须早于冷却写入");
    }

    @Test void otherGunEntriesAlsoSkipCooldown() throws Exception {
        String sniper = Files.readString(SNIPER);
        assertTrue(sniper.contains("UndeadEntity.destroyByGun(hitEntity, player, 200.0D)"));
        assertTrue(sniper.contains("player.getCooldowns().removeCooldown(mainHandStack.getItem());"),
                "狙击枪需要清掉客户端自己的冷却光圈");

        String bandit = Files.readString(BANDIT);
        assertTrue(bandit.contains("killedUndead = undead.shotByGun(player);"));
        assertTrue(bandit.contains("if (!killedUndead && !player.isCreative())"));

        String custom = Files.readString(CUSTOM);
        // 自定义枪械改走 shotByCustomGun()：亡灵真的被消散时才跳过冷却写入
        assertTrue(custom.contains("if (undead.shotByCustomGun()) {"));
        assertTrue(custom.contains("killedUndead = true;"));
        assertTrue(custom.contains("} else if (!killedUndead) {"));

        String executioner = Files.readString(EXECUTIONER);
        // 领主召唤的亡灵不享受免冷却（只有普通亡灵被枪打掉时才清掉冷却）
        assertTrue(executioner.contains("if (undead.shotByGun(shooter) && !undead.isLordSummoned()) {"));
        assertTrue(executioner.contains("shooter.getCooldowns().removeCooldown(mainHandStack.getItem());"));

        String zeroOneFive = Files.readString(ZERO_ONE_FIVE);
        assertTrue(zeroOneFive.contains("if (undead.shotByGun(player) && !undead.isLordSummoned()) {"));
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
