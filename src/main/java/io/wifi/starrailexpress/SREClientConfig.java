/*
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package io.wifi.starrailexpress;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;

import io.wifi.ConfigCompact.ConfigClassHandler;
import me.shedaniel.autoconfig.ConfigData;
import me.shedaniel.autoconfig.annotation.Config;
import me.shedaniel.autoconfig.annotation.ConfigEntry;
import me.shedaniel.autoconfig.annotation.ConfigEntry.Category;

/**
 * 写翻译键 at config_translations/lang/zh_cn.json
 * key为text.autoconfig.(Config.name).option.项
 * 如text.autoconfig.starrailexpress-client.option.ultraPerfMode
 */
@Config(name = "starrailexpress-client")
public class SREClientConfig implements ConfigData {

    // 存储默认配置值 - 在静态初始化块中设置
    public static ConfigClassHandler<SREClientConfig> HANDLER = new ConfigClassHandler<>(
            SREClientConfig.class);
    // 客户端专用配置 - 仅在客户端环境生效

    @ConfigEntry.Gui.Tooltip
    public boolean ultraPerfMode = false;
    @ConfigEntry.Gui.Tooltip
    public boolean enhancedChatHud = true;
    @ConfigEntry.Gui.Excluded
    public boolean chatOpacityMigrated = false;
    public boolean bgsoundForSpectator = false;

    @Category("bioAudio")
    @ConfigEntry.BoundedDiscrete(min = 0, max = 100)
    public int bioSelfShotVolume = 45;
    @Category("bioAudio")
    @ConfigEntry.BoundedDiscrete(min = 0, max = 100)
    public int bioOtherShotVolume = 35;
    @Category("bioAudio")
    @ConfigEntry.BoundedDiscrete(min = 0, max = 100)
    public int bioHitVolume = 55;
    @Category("bioAudio")
    @ConfigEntry.BoundedDiscrete(min = 0, max = 100)
    public int bioHurtVolume = 40;
    @Category("bioAudio")
    @ConfigEntry.BoundedDiscrete(min = 0, max = 100)
    public int bioHandlingVolume = 60;

    @Category("sreAudio")
    @ConfigEntry.BoundedDiscrete(min = 0, max = 100)
    public int momentMusicVolume = 100;
    @Category("sreAudio")
    @ConfigEntry.BoundedDiscrete(min = 0, max = 100)
    public int roleMusicVolume = 100;
    @Category("sreAudio")
    @ConfigEntry.BoundedDiscrete(min = 0, max = 100)
    public int speakerMusicVolume = 100;
    @Category("sreAudio")
    @ConfigEntry.BoundedDiscrete(min = 0, max = 100)
    public int mapAmbientVolume = 100;
    @Category("sreAudio")
    @ConfigEntry.BoundedDiscrete(min = 0, max = 100)
    public int eventAmbientVolume = 100;
    @Category("sreAudio")
    @ConfigEntry.BoundedDiscrete(min = 0, max = 100)
    public int openingMusicVolume = 100;

    @ConfigEntry.Gui.Excluded
    public HashMap<Integer, Boolean> taskStatus = new LinkedHashMap<>();

    // Skills configuration
    /**
     * Broadcaster - Broadcast message display duration in seconds
     */
    public enum StaminaStyle {
        DEFAULT,
        OLD_STYLE,
        SPLIT_STYLE,
        MINECRAFT_STYLE,
        NONE
    }

    // 样式
    @Category("style")
    public StaminaStyle staminaStyle = StaminaStyle.DEFAULT;
    @Category("style")
    public int moodTopOffset = 0;
    @Category("style")
    public int moodLeftOffset = 0;
    @Category("style")
    public float playerHudScale = 0.6f;
    @Category("style")
    public float bodyHudScale = 0.6f;

    @Category("style")
    public int minWinCenterColumns = 3;
    @Category("style")
    public int maxWinCenterColumns = 8;
    @Category("style")
    public int winCenterColumnsDiv = 3;

    @Category("style")
    public int minWinSideColumns = 1;
    @Category("style")
    public int maxWinSideColumns = 5;
    @Category("style")
    public int winSideColumnsDiv = 2;

    @Category("style")
    @ConfigEntry.Gui.Tooltip
    public boolean showInfoLinesInInventory = true; // 打开物品栏界面时显示金币下方的完整信息行（HUD 上默认折叠）

    @Category("style")
    @ConfigEntry.Gui.Tooltip
    public boolean showInfoLinesInHud = true; // 显示在HUD上

    @Category("style")
    @ConfigEntry.Gui.Tooltip
    public boolean showDisguiseHud = true; // 伪装时在左上角信息行下方显示「当前伪装：xxx」

    @Category("style")
    @ConfigEntry.Gui.Tooltip
    public boolean showItemPickupHud = true; // 拾取物品时在左下角显示图标 + 名字 + 数量（同名折叠）

    @Category("style")
    @ConfigEntry.Gui.Tooltip
    public boolean useLegacyMapSelector = false; // 使用旧版地图投票界面（卡片墙）

    @ConfigEntry.Gui.Excluded
    public String voteStyle = "spring"; // 在投票界面切换，仅影响本客户端
    @ConfigEntry.Gui.Excluded
    public boolean springVoteStyleMigrated = false;

    @Category("style")
    @ConfigEntry.Gui.Tooltip
    public boolean disableCockroachPounceFace = false; // 关闭蟑螂突脸：被南方大蟑螂突脸时不再显示蟑螂模型

    @Category("style")
    @ConfigEntry.Gui.Tooltip
    public boolean newspaperOpenAnimation = true; // 报纸界面打开时的自下而上入场动画

    @Category("style")
    public boolean showItemCooldownOverlayNum = false; // 物品栏物品上显示冷却数字
    @Category("style")
    public boolean showHotbarCooldown = true; // 快捷栏上方显示冷却时间
    @Category("style")
    public boolean showMainhandCooldown = true; // 主手物品冷却
    // 通用
    public int broadcasterMessageDuration = 10;
    public boolean disableTitleScreenSound = false;
    public boolean disableTitleScreenVideoBackground = false;
    public boolean disableCustomTitleScreen = false;
    public boolean disableCustomLoadingScreen = false;
    public boolean disableScreenShake = false;
    /** 防止晕 3D：开启后所有纯装饰性的屏幕晃动 / 镜头抖动都完全归零（不影响视角操作与瞄准）。 */
    @ConfigEntry.Gui.Tooltip
    public boolean preventMotionSickness = false;
    /** 取消转向时晃动视角：开启后转动视角不再让画面轻微侧倾（横移侧倾等其余镜头表现不变）。 */
    @ConfigEntry.Gui.Tooltip
    public boolean disableTurnViewSway = false;
    public boolean disableWaypoints = false;
    public boolean creativeNoFog = true;
    @ConfigEntry.Gui.Tooltip
    public boolean enableMovingScenes = true;
    // VT主播随机内置皮肤（可资源包自定义，player_skins.json）
    public boolean enableRandomSkinForStreaming = false;

    public boolean disableStaminaBarSmoothing = false;

    // ==================== 状态条 / 手持物品提示 ====================
    @Category("style")
    @ConfigEntry.Gui.Tooltip
    public boolean statusBarIconsOnShiftOnly = true; // 状态条默认只显示 bar，按住 Shift 才补上图标

    @Category("style")
    @ConfigEntry.Gui.Tooltip
    public boolean heldItemTooltip = true; // 快捷栏上方显示手持物品名称与多行说明

    @Category("style")
    @ConfigEntry.Gui.Tooltip
    @ConfigEntry.BoundedDiscrete(min = 0, max = 400)
    public int heldItemTooltipTicks = 40; // 手持物品提示停留 tick 数，0 = 只要手持就一直显示

    @Category("style")
    @ConfigEntry.Gui.Tooltip
    @ConfigEntry.BoundedDiscrete(min = 1, max = 12)
    public int heldItemTooltipMaxLines = 4; // 手持物品提示最多显示几行

    @Category("style")
    @ConfigEntry.Gui.Tooltip
    @ConfigEntry.BoundedDiscrete(min = 1, max = 200)
    public int heldItemTooltipUpdateInterval = 4; // 手持物品提示重建间隔（tick）

    @Category("style")
    @ConfigEntry.Gui.Tooltip
    public boolean heldItemTooltipMoreLinesHint = true; // 行数不够时用「还有 N 行」占末行

    @Category("style")
    @ConfigEntry.Gui.Tooltip
    public boolean blockInteractionHint = true; // 准心右侧显示本模组可交互方块的右键提示

    @Category("style")
    @ConfigEntry.Gui.Tooltip
    public boolean cinematicFeel = true; // Phase 1 全局电影感表现增强（落地缓冲/顿帧/暗角/绝杀推镜）

    @Category("style")
    @ConfigEntry.Gui.Tooltip
    public boolean enableMapSkybox = true; // 启用地图天空盒效果；关闭后即使地图配置了特殊天空盒也只画原版天空

    // ==================== 天气：雪 / 沙尘 ====================
    @Category("weather")
    @ConfigEntry.Gui.Tooltip
    @ConfigEntry.BoundedDiscrete(min = 0, max = 200)
    public int snowParticlesPerTick = 50; // 室外（能看到天空）每 tick 生成的雪花数

    @Category("weather")
    @ConfigEntry.Gui.Tooltip
    @ConfigEntry.BoundedDiscrete(min = 0, max = 200)
    public int snowParticlesPerTickIndoor = 8; // 室内（看不到天空）每 tick 生成的雪花数

    @Category("weather")
    @ConfigEntry.Gui.Tooltip
    @ConfigEntry.BoundedDiscrete(min = 0, max = 300)
    public int sandParticlesPerTick = 160; // 室外每 tick 生成的沙尘数

    @Category("weather")
    @ConfigEntry.Gui.Tooltip
    @ConfigEntry.BoundedDiscrete(min = 0, max = 300)
    public int sandParticlesPerTickIndoor = 0; // 室内每 tick 生成的沙尘数

    @Category("weather")
    @ConfigEntry.Gui.Tooltip
    @ConfigEntry.BoundedDiscrete(min = 1, max = 100)
    public int weatherBlendTicks = 20; // 室内/室外强度的过渡时长（tick）

    @Category("weather")
    @ConfigEntry.Gui.Tooltip
    public boolean enableMapWeather = true; // 启用地图天气效果（雪花/沙尘暴粒子与飘带幕布）

    @Category("weather")
    @ConfigEntry.Gui.Tooltip
    public boolean weatherRibbons = true; // 雪天的 2D 飘带层（用几何体补足体积感）

    @Category("weather")
    @ConfigEntry.Gui.Tooltip
    @ConfigEntry.BoundedDiscrete(min = 0, max = 100)
    public int weatherRibbonOpacityPercent = 65; // 飘带层不透明度（百分比）

    @Category("weather")
    @ConfigEntry.Gui.Tooltip
    @ConfigEntry.BoundedDiscrete(min = 0, max = 400)
    public int weatherRibbonSpeedPercent = 30; // 飘带层横向流动速度（百分比），默认很慢

    @Category("weather")
    @ConfigEntry.Gui.Tooltip
    public boolean emissiveWeatherRibbons = false; // 飘带层自发光（不受场景光照影响）

    public static final class CrosshairStudioLauncher {
    }

    @Category("crosshair")
    public CrosshairStudioLauncher crosshairStudio = new CrosshairStudioLauncher();

    @ConfigEntry.Gui.Excluded
    public io.wifi.starrailexpress.client.gui.crosshair.CrosshairConfigData crosshair =
            new io.wifi.starrailexpress.client.gui.crosshair.CrosshairConfigData();

    public io.wifi.starrailexpress.client.gui.crosshair.CrosshairConfigData crosshairConfig() {
        if (this.crosshair == null) {
            this.crosshair = new io.wifi.starrailexpress.client.gui.crosshair.CrosshairConfigData();
        }
        this.crosshair.sanitize();
        return this.crosshair;
    }

    public boolean enableSecurityCameraHUD = true; // 启用安全摄像头HUD显示
    public boolean welcome_voice = false;

    @ConfigEntry.Gui.Excluded
    public boolean gameDisclaimerAccepted = false; // 已阅读并同意开局免责声明，确认后不再弹出

    public boolean autoSortVotes = false;

    @ConfigEntry.Gui.Tooltip
    public boolean roleRotationAutoScroll = true; // 职业轮选界面：玩家列表自动滚动跟随当前选择玩家

    /** 志愿海选的本地收藏。保留完整职业 ID，不随当前服务器的职业列表增删。 */
    @ConfigEntry.Gui.Excluded
    public LinkedHashSet<String> volunteerFavoriteRoleIds = new LinkedHashSet<>();

    public boolean isVolunteerRoleFavorite(String roleId) {
        return volunteerFavoriteRoleIds != null && volunteerFavoriteRoleIds.contains(roleId);
    }

    public void toggleVolunteerRoleFavorite(String roleId) {
        if (volunteerFavoriteRoleIds == null) {
            volunteerFavoriteRoleIds = new LinkedHashSet<>();
        }
        if (!volunteerFavoriteRoleIds.remove(roleId)) {
            volunteerFavoriteRoleIds.add(roleId);
        }
        save();
    }

    @Category("skin")
    @ConfigEntry.Gui.Tooltip
    public boolean hideAllHats = false; // 不显示所有人的帽子

    @Category("skin")
    @ConfigEntry.Gui.Tooltip
    public boolean showOwnHatOnly = false; // 只显示自己的帽子

    @Category("skin")
    @ConfigEntry.Gui.Tooltip
    public boolean hideAllPets = false; // 不显示任何随从（包括自己的）

    @Category("skin")
    @ConfigEntry.Gui.Tooltip
    public boolean showOwnPetOnly = false; // 只显示自己的随从，忽略他人勾选「展示给其他玩家」

    /**
     * 「隐藏指定皮肤」：这里列出的皮肤<b>类别</b>（{@link io.wifi.starrailexpress.util.ItemSkinManager.SkinTypes}
     * 里的类型名，如 {@code knife} / {@code revolver} / {@code hat} / {@code backpack} / {@code pet}）
     * 对其他玩家不再展示，一律回退到默认外观；<b>自己的皮肤不受影响</b>。
     * <p>
     * 音乐盒、称号、MVP 结算动画不参与此过滤（它们不影响他人身上的渲染）。
     * 用 {@code List} 而非 {@code Set} 是为了让 autoconfig 的 GSON 序列化结果稳定可读。
     */
    @Category("skin")
    @ConfigEntry.Gui.Excluded
    public java.util.List<String> hiddenSkinTypes = new java.util.ArrayList<>();

    /** 该皮肤类别是否被本地配置隐藏（不区分对象）。 */
    public boolean isSkinTypeHidden(String skinType) {
        return skinType != null && hiddenSkinTypes != null && hiddenSkinTypes.contains(skinType);
    }

    /** 设置某皮肤类别的隐藏状态；变更后立即写回本地配置文件。 */
    public void setSkinTypeHidden(String skinType, boolean hidden) {
        if (skinType == null || skinType.isBlank()) {
            return;
        }
        if (hiddenSkinTypes == null) {
            hiddenSkinTypes = new java.util.ArrayList<>();
        }
        boolean changed = hidden
                ? !hiddenSkinTypes.contains(skinType) && hiddenSkinTypes.add(skinType)
                : hiddenSkinTypes.remove(skinType);
        if (changed) {
            save();
        }
    }
    public boolean isUltraPerfMode() {
        return ultraPerfMode;
    }

    @Override
    public void validatePostLoad() {
        if (springVoteStyleMigrated) return;
        // 旧版卡片墙没有风格菜单。首次更新统一使用新春，此后保留玩家自己的选择。
        voteStyle = "spring";
        useLegacyMapSelector = false;
        springVoteStyleMigrated = true;
    }

    /** 将当前客户端设置写入本地文件，不重新读取或替换内存中的配置。 */
    public void save() {
        HANDLER.save();
    }

    /**
     * 重新加载配置文件
     * 服务端：只从文件读取，不修改
     * 客户端：可以通过UI修改
     */
    public void reload() {
        HANDLER.load();
    }

    /**
     * 重置配置为默认值
     * 通过精确修改配置文件内容来实现，不删除文件
     */
    public void reset() {
        HANDLER.reset();
    }

    /**
     * 接口不需要了
     */
    public void init() {
    }

    /**
     * 是否应抑制装饰性的屏幕晃动。
     *
     * <p>「禁用屏幕抖动」与「防止晕 3D」任一开启都返回 true：前者是原有的抖动量调节，
     * 后者要求所有屏幕晃动完全消失，所以统一从这里判定，避免各处漏接。
     */
    public static boolean screenShakeDisabled() {
        SREClientConfig cfg = instance();
        return cfg != null && (cfg.disableScreenShake || cfg.preventMotionSickness);
    }

    /** 「取消转向时晃动视角」是否开启：只取消由转头速度驱动的那部分镜头侧倾。 */
    public static boolean turnViewSwayDisabled() {
        SREClientConfig cfg = instance();
        return cfg != null && cfg.disableTurnViewSway;
    }

    /** 「防止晕 3D」是否开启；用于需要把晃动直接归零而不是减弱的位置。 */
    public static boolean preventMotionSicknessEnabled() {
        SREClientConfig cfg = instance();
        return cfg != null && cfg.preventMotionSickness;
    }

    public static SREClientConfig instance() {
        return HANDLER.instance();
    }
}
