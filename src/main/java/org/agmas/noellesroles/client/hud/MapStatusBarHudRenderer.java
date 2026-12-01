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

package org.agmas.noellesroles.client.hud;

import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.StaminaRenderer;
import io.wifi.starrailexpress.client.gui.anim.GuiAnim;
import io.wifi.starrailexpress.game.data.MapStatusBarType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import io.wifi.starrailexpress.client.hud.TrainBottomHudLayout;
import org.agmas.noellesroles.Noellesroles;

public final class MapStatusBarHudRenderer {
    private static final ResourceLocation WARMTH_ICON = Noellesroles.id("stamina/warmth_icon");
    private static final ResourceLocation THIRST_ICON = Noellesroles.id("stamina/thirst_icon");
    private static final ResourceLocation HUNGER_ICON = ResourceLocation.fromNamespaceAndPath("minecraft",
            "hud/food_full");
    private static final ResourceLocation POLLUTION_ICON = Noellesroles.id("stamina/pollution_icon");

    // 条宽 / 条高 / 图标尺寸统一由 TrainBottomHudLayout 提供，保证与体力条同一套尺寸

    /** 低于此比例触发屏幕边框效果（保暖/口渴/饥饿） */
    private static final float LOW_THRESHOLD = 0.35f;
    private static final float LOW_THRESHOLD_1 = 0.3f;
    private static final float LOW_THRESHOLD_2 = 0.25f;
    private static final float LOW_THRESHOLD_3 = 0.2f;
    private static final float LOW_THRESHOLD_4 = 0.15f;
    private static final float LOW_THRESHOLD_5 = 0.1f;
    /** 高于此比例触发屏幕边框效果（污染值） */
    private static final float HIGH_THRESHOLD = 0.65f;
    private static final float HIGH_THRESHOLD_1 = 0.7f;
    private static final float HIGH_THRESHOLD_2 = 0.75f;
    private static final float HIGH_THRESHOLD_3 = 0.8f;
    private static final float HIGH_THRESHOLD_4 = 0.85f;
    private static final float HIGH_THRESHOLD_5 = 0.9f;
    /** 边框颜色：口渴=蓝色、保暖=雪色、饥饿=棕色、污染=灰色 */
    private static final int THIRST_EDGE_COLOR = 0xFF4488FF;
    private static final int WARMTH_EDGE_COLOR = 0xFFFFFAFA;
    private static final int HUNGER_EDGE_COLOR = 0xFFC89632;
    private static final int POLLUTION_EDGE_COLOR = 0xFF888888;
    private static long lastWarnedTime = 0;
    private static boolean warningVisible = false;
    private static MapStatusBarType lastRenderType = MapStatusBarType.NONE;
    private static float displayedValue = -1f;

    private MapStatusBarHudRenderer() {
    }

    /**
     * 本帧地图状态条（污染值等）是否会出现。
     *
     * <p>
     * 排版（{@link TrainBottomHudLayout}）需要先知道这一点，才能决定体力条
     * 和状态条谁占最下面一格、以及文字信息区从哪往上排。
     */
    public static boolean isVisible() {
        return resolveType() != MapStatusBarType.NONE;
    }

    /** 当前地图状态条类型（已考虑区域设置覆盖），无则返回 {@link MapStatusBarType#NONE}。 */
    private static MapStatusBarType resolveType() {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.level == null || client.options.hideGui) {
            return MapStatusBarType.NONE;
        }
        SREGameWorldComponent gameComponent = SREGameWorldComponent.KEY.get(client.player.level());
        if (gameComponent == null || !gameComponent.isRunning()) {
            return MapStatusBarType.NONE;
        }
        // 自由相机/观战状态下不渲染，和体力条一致
        if (!SREClient.isPlayerAliveAndInSurvival()) {
            return MapStatusBarType.NONE;
        }
        return MapStatusBarClientState.effectiveType();
    }

    public static void render(GuiGraphics graphics) {
        Minecraft client = Minecraft.getInstance();
        MapStatusBarType type = resolveType();
        if (type == MapStatusBarType.NONE) {
            return;
        }

        float value = (float) MapStatusBarClientState.value() / MapStatusBarClientState.maxValue();

        // 边框效果：污染值（值越高越危险），其他（值越低越危险）
        boolean critical = false;
        if (type == MapStatusBarType.POLLUTION) {
            if (value >= HIGH_THRESHOLD) {
                critical = true;
                int warnGap = 20;
                float intensity = 0.5f;
                if (value >= HIGH_THRESHOLD_5) {
                    warnGap = 5; intensity = 1f;
                } else if (value >= HIGH_THRESHOLD_4) {
                    warnGap = 10; intensity = 0.9f;
                } else if (value >= HIGH_THRESHOLD_3) {
                    warnGap = 20; intensity = 0.8f;
                } else if (value >= HIGH_THRESHOLD_2) {
                    warnGap = 30; intensity = 0.7f;
                } else if (value >= HIGH_THRESHOLD_1) {
                    warnGap = 40; intensity = 0.6f;
                }
                long nowTime = client.level.getGameTime();
                if (lastWarnedTime <= 0 || nowTime - lastWarnedTime >= warnGap) {
                    // 持续时间覆盖整个 warnGap 间隔，避免效果结束后频繁重触发导致闪烁
                    StaminaRenderer.triggerScreenEdgeEffect(POLLUTION_EDGE_COLOR, Math.max(warnGap * 50L, 200L), intensity);
                    showStatusWarning(client, type);
                    lastWarnedTime = nowTime;
                }
            }
        } else if (value < LOW_THRESHOLD) {
            critical = true;
            int warnGap = 20; // 1s = 20tick
            float intensity = 0.5f;
            if (value < LOW_THRESHOLD_5) {
                warnGap = 5;
                intensity = 1f;
            } else if (value < LOW_THRESHOLD_4) {
                warnGap = 10;
                intensity = 0.9f;
            } else if (value < LOW_THRESHOLD_3) {
                warnGap = 20;
                intensity = 0.8f;
            } else if (value < LOW_THRESHOLD_2) {
                warnGap = 30;
                intensity = 0.7f;
            } else if (value < LOW_THRESHOLD_1) {
                warnGap = 40;
                intensity = 0.6f;
            }
            long nowTime = client.level.getGameTime();
            if (lastWarnedTime <= 0 || nowTime - lastWarnedTime >= warnGap) {
                int edgeColor = switch (type) {
                    case WARMTH -> WARMTH_EDGE_COLOR;
                    case THIRST -> THIRST_EDGE_COLOR;
                    case HUNGER -> HUNGER_EDGE_COLOR;
                    default -> 0xFFFFFFFF;
                };
                // 持续时间覆盖整个 warnGap 间隔，避免效果结束后频繁重触发导致闪烁
                StaminaRenderer.triggerScreenEdgeEffect(edgeColor, Math.max(warnGap * 50L, 200L), intensity);
                showStatusWarning(client, type);
                lastWarnedTime = nowTime;
            }
        }

        // 状态恢复正常：立即清除提示并重置边框节流；处于危险时保持标记
        if (!critical && warningVisible) {
            warningVisible = false;
            lastWarnedTime = 0;
            if (client.player != null) {
                // 直接修改
                client.gui.overlayMessageTime = 0;
            }
        } else if (critical) {
            warningVisible = true;
        }

        // 位置交给统一排版：有体力条时让到上面一格，两根条保持固定间距，不显拥挤
        int slot = TrainBottomHudLayout.statusBarSlot();
        int barX = graphics.guiWidth() / 2 - TrainBottomHudLayout.BAR_WIDTH / 2;
        int barY = TrainBottomHudLayout.barY(graphics, slot);

        // 平滑插值条值，避免服务端同步阶梯跳变
        float clampedValue = Mth.clamp(value, 0f, 1f);
        if (lastRenderType != type || displayedValue < 0f || Math.abs(displayedValue - clampedValue) > 0.5f) {
            displayedValue = clampedValue;
            lastRenderType = type;
        } else {
            displayedValue = GuiAnim.approach(displayedValue, clampedValue, 10f, GuiAnim.frameDeltaSeconds());
        }

        // 绘制图标——默认隐藏，按住 Shift 才显示（与体力条一致）
        if (TrainBottomHudLayout.showBarIcons()) {
            TrainBottomHudLayout.drawBarIconBadge(graphics, icon(type),
                    TrainBottomHudLayout.barIconX(graphics),
                    TrainBottomHudLayout.barIconY(graphics, slot),
                    TrainBottomHudLayout.BAR_ICON_SIZE);
        }

        boolean isDanger = (type == MapStatusBarType.POLLUTION) ? (clampedValue > 0.8f) : (clampedValue < 0.2f);
        int topCol = topColor(type, clampedValue);
        int bottomCol = bottomColor(type, clampedValue);
        TrainBottomHudLayout.drawStyledBar(graphics, barX, barY, TrainBottomHudLayout.BAR_WIDTH,
                TrainBottomHudLayout.BAR_HEIGHT, displayedValue, topCol, bottomCol, isDanger);
    }

    private static ResourceLocation icon(MapStatusBarType type) {
        return switch (type) {
            case WARMTH -> WARMTH_ICON;
            case THIRST -> THIRST_ICON;
            case HUNGER -> HUNGER_ICON;
            case POLLUTION -> POLLUTION_ICON;
            default -> HUNGER_ICON;
        };
    }

    private static int topColor(MapStatusBarType type, float value) {
        if (type == MapStatusBarType.POLLUTION) {
            return value > 0.8f ? 0xFFFF5E5E : 0xFFB8BEC8;
        }
        if (value < 0.2f) {
            return 0xFFFF5E5E;
        }
        return switch (type) {
            case WARMTH -> 0xFFFFAA4C;
            case THIRST -> 0xFF5EC2FF;
            case HUNGER -> 0xFFE2B454;
            default -> 0xFFFFFFFF;
        };
    }

    private static int bottomColor(MapStatusBarType type, float value) {
        if (type == MapStatusBarType.POLLUTION) {
            return value > 0.8f ? 0xFFC92A2A : 0xFF7A808A;
        }
        if (value < 0.2f) {
            return 0xFFC92A2A;
        }
        return switch (type) {
            case WARMTH -> 0xFFE06D1F;
            case THIRST -> 0xFF2B78E4;
            case HUNGER -> 0xFFA87824;
            default -> 0xFFC8C8C8;
        };
    }

    /** 与屏幕边框同时出现的 actionbar 提示 */
    private static void showStatusWarning(Minecraft client, MapStatusBarType type) {
        if (client.player == null) {
            return;
        }
        Component msg = switch (type) {
            case WARMTH -> Component.translatable("status_bar.warn.warmth");
            case THIRST -> Component.translatable("status_bar.warn.thirst");
            case HUNGER -> Component.translatable("status_bar.warn.hunger");
            case POLLUTION -> Component.translatable("status_bar.warn.pollution");
            default -> null;
        };
        if (msg != null) {
            client.player.displayClientMessage(msg, true);
        }
    }
}
