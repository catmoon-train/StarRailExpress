package io.wifi.starrailexpress.skybox;

import io.wifi.starrailexpress.api.AreasSettings;
import io.wifi.starrailexpress.mapsystem.MapPackageManifest;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 光影（Iris）下的天空盒兼容契约。
 *
 * <p>背景：SRE 深度雾（{@code shader_pack_fog.fsh}）会把「深度 = 1（天空）」的像素整片涂成雾色。
 * 光影路径如果先画天空盒再画雾，这层雾就会把地图天空盒（例如「银河」）整片盖住，
 * 表现就是「这个天空盒不支持光影」；原版路径的天空盒球面不吃雾，两者行为必须一致。
 */
class SkyboxShaderPackCompatTest {

    private static final Path JAVA = Path.of("src/main/java");
    private static final Path SHADERS = Path.of("src/main/resources/assets/starrailexpress/shaders/core");

    @Test
    void irisPathDrawsFogBeforeSkybox() throws Exception {
        String mixin = Files.readString(JAVA.resolve(
                "io/wifi/starrailexpress/mixin/compat/iris/IrisShaderPackFogMixin.java"));
        int fog = mixin.indexOf("ShaderPackFog.render(");
        int skybox = mixin.indexOf("ShaderPackSkybox.render(");
        assertTrue(fog > 0, "光影路径必须补画 SRE 深度雾");
        assertTrue(skybox > 0, "光影路径必须补画天空盒");
        assertTrue(fog < skybox,
                "光影路径必须先画雾、再画天空盒：深度雾会把天空整片涂成雾色，先画天空盒会被盖住");
    }

    @Test
    void depthFogFullyCoversSkyPixels() throws Exception {
        String fog = Files.readString(SHADERS.resolve("shader_pack_fog.fsh"));
        assertTrue(fog.contains("float amount = 1.0;"),
                "深度雾在天空（depth >= 1）处必须是整片雾色，天空盒只能画在它之后");
    }

    @Test
    void everySkyboxTypeIsServedByTheShaderPackPipeline() throws Exception {
        String pipeline = Files.readString(JAVA.resolve(
                "io/wifi/starrailexpress/skybox/ShaderPackSkybox.java"));
        assertTrue(pipeline.contains("currentActiveTypeIgnoringIris()"),
                "光影路径必须复用地图当前天空盒类型，否则「银河」这类地图天空盒在光影下不会出现");
        assertTrue(pipeline.contains("applyStyleUniforms"),
                "光影路径必须复用与原版路径相同的程序化天空参数");
    }

    @Test
    void everySkyboxTypeHasProceduralStyle() {
        for (SkyboxType type : SkyboxType.values()) {
            if (type == SkyboxType.NONE) {
                assertTrue(type.getStyle() == null, "NONE 不应有天空参数");
                continue;
            }
            SkyboxType.Style style = type.getStyle();
            assertNotNull(style, type + " 缺少程序化天空参数，原版与光影路径都会画不出来");
            assertTrue(style.mode() >= 0.0F && style.mode() <= 6.0F, type + " 的渲染模式超出着色器支持范围");
        }
        // 用户报障的类型：银河
        assertNotNull(SkyboxType.GALAXY.getStyle(), "银河必须有程序化天空参数");
    }

    @Test
    void qingxiSkyDoesNotEnableWorldFilter() {
        var manifest = MapPackageManifest.fromJson("""
                {"settings":{"skyboxEnabled":true,"skyboxType":"QINGXI_RED_SUN"}}
                """);
        var settings = manifest.copy().settings;
        assertTrue(settings.skyboxEnabled);
        assertEquals(SkyboxType.QINGXI_RED_SUN, settings.skyboxType);
        assertEquals(6.0F, settings.skyboxType.getStyle().mode());
        assertEquals(AreasSettings.WorldShaderPreset.NONE, settings.worldShaderPreset);
    }

    @Test
    void qingxiFilterDoesNotPaintSky() throws Exception {
        String filter = Files.readString(SHADERS.resolve("qingxi_red_sun.fsh"));
        assertFalse(filter.contains("qxRsScroll("));
        assertFalse(filter.contains("qxRsSky("));
        assertTrue(filter.contains("depth > 0.0 && depth < 1.0"), "无场景深度时应保留原始画面");
    }

    @Test
    void bothShaderPathsImplementEverySkyboxMode() throws Exception {
        String vanilla = Files.readString(SHADERS.resolve("station_sky.fsh"));
        String iris = Files.readString(SHADERS.resolve("iris_skybox.fsh"));
        for (String source : new String[]{vanilla, iris}) {
            assertTrue(source.contains("SreMode"), "着色器必须按模式分支渲染");
            assertTrue(source.contains("#moj_import <sre_qingxi_sky.glsl>"));
            assertTrue(source.contains("qxRsSky(dir)"), "原版和光影应使用同一幅青溪红日画卷");
            assertTrue(source.contains("SreTaiji"), "着色器必须支持太极图案");
            assertTrue(source.contains("starLayer"), "着色器必须支持程序化星点");
            assertTrue(source.contains("fbm"), "着色器必须支持程序化星云");
        }
    }

    @Test
    void jiangnanVisualsAreNotBoundToASpecificMap() throws Exception {
        String area = Files.readString(JAVA.resolve(
                "io/wifi/starrailexpress/jiangnan/client/JiangnanRenderArea.java"));
        String skybox = Files.readString(JAVA.resolve(
                "io/wifi/starrailexpress/skybox/SkyboxRenderer.java"));
        assertFalse(area.contains("MAP_ID"), "江南视觉效果不能按地图 ID 拦截，只能按地图设置生效");
        assertFalse(area.contains("mapName"), "江南视觉效果不能按地图 ID 拦截，只能按地图设置生效");
        assertFalse(skybox.contains("MAP_ID"), "江南水墨天空盒必须是通用天空盒，不绑定任何地图 ID");
    }

    @Test
    void inkSkyboxFallsBackToGenericRules() throws Exception {
        String skybox = Files.readString(JAVA.resolve(
                "io/wifi/starrailexpress/skybox/SkyboxRenderer.java"));
        int inkBranch = skybox.indexOf("type == SkyboxType.JIANGNAN_SHANSHUI");
        int genericReturn = skybox.indexOf("return started && type != SkyboxType.NONE ? type : null;");
        assertTrue(inkBranch > 0 && genericReturn > 0, "水墨天空应保留江南特例并回落到通用判定");
        assertTrue(inkBranch < genericReturn, "江南特例必须写在通用判定之前，否则永远走不到");
        assertFalse(skybox.contains("JiangnanRenderArea.activeAreas(mc.level, camera) != null ? type : null"),
                "水墨天空盒不能因为镜头不在江南可玩区域就整块不生效");
    }
}
