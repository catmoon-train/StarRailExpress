package org.agmas.noellesroles.client;

import org.junit.jupiter.api.Test;
import java.nio.file.Files;
import java.nio.file.Path;
import static org.junit.jupiter.api.Assertions.*;

class KnifeGlintRulesTest {
    @Test void realKnifeGlowsForCivilianOrNeutralButFakeNeverDoes() {
        assertEquals(Boolean.TRUE, KnifeGlintRules.foil(true, false, true));
        // 杀手等非平民/中立阵营必须覆盖原有光泽，而不是回退到物品默认值。
        assertEquals(Boolean.FALSE, KnifeGlintRules.foil(true, false, false));
        assertNull(KnifeGlintRules.foil(false, false, false));
        assertNull(KnifeGlintRules.foil(false, false, true));
        assertEquals(Boolean.FALSE, KnifeGlintRules.foil(true, true, true));
        assertEquals(Boolean.FALSE, KnifeGlintRules.foil(true, true, false));
    }

    @Test void contextUsesRenderedPlayerAndRestoresNestedStateWithoutMutatingItems() throws Exception {
        Path root = Path.of("src/main/java/org/agmas/noellesroles");
        String context = Files.readString(root.resolve("client/KnifeGlintContext.java"));
        assertTrue(context.contains("held.player.level()"));
        assertTrue(context.contains("held.stack != stack"));
        assertTrue(context.contains("finally"));
        assertTrue(context.contains("CURRENT.remove()"));
        assertFalse(context.contains("ENCHANTMENT_GLINT_OVERRIDE"));
        assertTrue(Files.readString(root.resolve("content/item/NiaoshoushouKnifeItem.java")).contains("extends KnifeItem"));
        String render = Files.readString(root.resolve("mixin/client/KnifeGlintRenderMixin.java"));
        assertTrue(render.contains("KnifeGlintContext.render(entity, stack"));
        assertTrue(render.contains("renderStatic(Lnet/minecraft/world/entity/LivingEntity;"));
    }

    @Test void contextExcludesRolesHidingAsKillerTeam() throws Exception {
        String context = Files.readString(
                Path.of("src/main/java/org/agmas/noellesroles/client/KnifeGlintContext.java"));
        assertTrue(context.contains("!role.isHidingAsKillerTeam()"));
    }

    @Test void substitutedHeldItemsNeverShowFactionGlint() throws Exception {
        // 低心情错乱时手上的物品会被换成随机替身，替身不得带平民刀的阵营光效，
        // 否则观察者能凭光效直接读出对方阵营。
        String context = Files.readString(
                Path.of("src/main/java/org/agmas/noellesroles/client/KnifeGlintContext.java"));
        assertTrue(context.contains("isRealHeldItem"));
        assertTrue(context.contains("stack == player.getMainHandItem()"));
        assertTrue(context.contains("stack == player.getOffhandItem()"));
        assertTrue(context.indexOf("isRealHeldItem(held.player, stack)") < context.indexOf("getRole(held.player)"));
    }

    @Test void syntheticPlayersLikeMorphlingDummyNeverGlow() throws Exception {
        // 变形者假人借用真实玩家 UUID 取皮肤，绝不能继承那名玩家的平民/中立持刀光泽。
        Path root = Path.of("src/main/java/org/agmas/noellesroles");
        String context = Files.readString(root.resolve("client/KnifeGlintContext.java"));
        String guard = "if (isSuppressed()) return Boolean.FALSE;";
        assertTrue(context.contains("renderWithoutFactionGlint(Runnable action)"));
        assertTrue(context.contains(guard));
        assertTrue(context.contains("SUPPRESSED.remove()"));
        assertTrue(context.indexOf(guard) < context.indexOf("getRole(held.player)"));
        String renderer = Files.readString(
                root.resolve("client/renderer/MorphlingKnifeDummyRenderer.java"));
        assertTrue(renderer.contains("KnifeGlintContext.renderWithoutFactionGlint("));
    }
}
