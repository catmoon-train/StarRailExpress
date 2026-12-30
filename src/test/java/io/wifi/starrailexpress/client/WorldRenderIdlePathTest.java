package io.wifi.starrailexpress.client;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/** Structural guards for client render hooks, which require the live game to execute. */
class WorldRenderIdlePathTest {
    private static String source(String path) throws Exception {
        return Files.readString(Path.of("src/main/java", path));
    }

    private static void before(String source, String cheap, String expensive) {
        int first = source.indexOf(cheap);
        int second = source.indexOf(expensive);
        assertTrue(first >= 0 && second > first, cheap + " must precede " + expensive);
    }

    @Test void inactiveRelicAndFormSkipComponentQueries() throws Exception {
        String client = source("org/agmas/noellesroles/client/SackGhostClient.java");
        String reveal = client.substring(client.indexOf("public static boolean shouldReveal("), client.indexOf("public static boolean hasActiveRealm("));
        before(reveal, "!eligibleCarrier || REALMS.isEmpty()", "Minecraft.getInstance()");
        before(reveal, "SackGhostRules.relicCanReveal", "GameUtils.isPlayerAliveAndSurvival");
        String form = client.substring(client.indexOf("public static int formFlags("), client.indexOf("public static void register("));
        before(form, "FORMS.isEmpty()", "Minecraft.getInstance()");
        before(form, "view != null", "GameUtils.isPlayerAliveAndSurvival");
    }

    @Test void colorHooksUseCurrentRenderArgumentNotThreadLocal() throws Exception {
        for (String path : new String[]{
                "org/agmas/noellesroles/mixin/client/EmbalmerPalettePlayerRenderMixin.java",
                "io/wifi/starrailexpress/mixin/client/anniversary/AnniversaryCandyPlayerRenderMixin.java"}) {
            String mixin = source(path);
            assertTrue(mixin.contains("@Local(argsOnly = true) LivingEntity entity"));
            assertFalse(mixin.contains("ThreadLocal"));
            assertTrue(mixin.contains("original.call(instance, poseStack, buffer,"));
        }
    }

    @Test void ordinaryItemsAvoidKnifeContextAndFakeKnifeAvoidsRoleLookup() throws Exception {
        String context = source("org/agmas/noellesroles/client/KnifeGlintContext.java");
        int foilStart = context.indexOf("public static Boolean foil(");
        String render = context.substring(context.indexOf("public static void render("), foilStart);
        before(render, "stack.getItem() instanceof KnifeItem || stack.getItem() instanceof FakeKnifeItem", "new Held(player, stack)");
        before(render, "else if (previous == null)", "finally");
        assertTrue(render.contains("else CURRENT.set(previous)"));
        before(context.substring(foilStart), "if (fake) return Boolean.FALSE", "SREGameWorldComponent.KEY.get");
    }

    @Test void waypointCallbackFlushesOnlyAfterSubmittingBeam() throws Exception {
        String hud = source("io/wifi/starrailexpress/client/gui/screen/WaypointHUD.java");
        String beacons = hud.substring(hud.indexOf("public static boolean renderWorldBeaconsIfVisible("), hud.indexOf("private static void renderBeaconBeam("));
        before(beacons, "waypoints.isEmpty()", "SREClientConfig.instance()");
        before(beacons, "BeaconRenderer.renderBeaconBeam", "rendered = true");
        before(beacons, "rendered = true", "return rendered");
        String client = source("io/wifi/starrailexpress/client/SREClient.java");
        assertTrue(client.contains("if (WaypointHUD.renderWorldBeaconsIfVisible("));
        before(client, "if (WaypointHUD.renderWorldBeaconsIfVisible(", "buffers.endBatch(WaypointHUD.BEAM_RENDER_TYPE)");
    }
}
