package org.agmas.noellesroles.game.halloween;

import org.junit.jupiter.api.Test;
import java.nio.file.Files;
import java.nio.file.Path;
import static org.junit.jupiter.api.Assertions.*;

class HalloweenGunBalanceTest {
    @Test void gunCooldownClampsOldConfigurationsButPreservesLongerDelays() {
        int minimum = HalloweenRewardRules.GUN_COOLDOWN_TICKS;
        assertTrue(minimum >= 0);
        assertTrue(HalloweenRewardRules.GUN_USES > 0);
        assertEquals(minimum, HalloweenRewardRules.gunCooldown(minimum - 1));
        assertEquals(minimum, HalloweenRewardRules.gunCooldown(minimum));
        assertEquals(minimum + 1, HalloweenRewardRules.gunCooldown(minimum + 1));
    }
    @Test void exhaustedOldGunIsRejectedBeforeEffectsAndCooldownUsesEffectiveValue() throws Exception {
        String source = Files.readString(Path.of("src/main/java/org/agmas/noellesroles/game/halloween/HalloweenCombat.java"));
        assertTrue(source.contains("GUN_USES = HalloweenRewardRules.GUN_USES;"));
        String fire = source.substring(source.indexOf("public static boolean fireGun("), source.indexOf("private static InteractionResult attack("));
        int exhausted = fire.indexOf("getInt(\"HalloweenCombatUses\") >= GUN_USES");
        int rejected = fire.indexOf("return false;", exhausted);
        assertTrue(exhausted >= 0 && rejected > exhausted && rejected < fire.indexOf('}', exhausted),
                "已耗尽的旧枪必须拒绝开火");
        assertTrue(rejected < fire.indexOf("gunFx("));
        assertTrue(rejected < fire.indexOf("shot.damage("));
        assertTrue(fire.contains("HalloweenRewardRules.gunCooldown(HalloweenConfig.get().gunCooldownTicks)"));
        assertTrue(fire.contains("r.state.now() + cooldown"));
        assertTrue(fire.contains("addCooldown(HalloweenItems.FRIGHT_GUN, cooldown)"));
        assertTrue(fire.contains("spendUse(p, stack, GUN_USES)"));
    }
}
