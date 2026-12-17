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

package io.wifi.starrailexpress.client.gui.screen.ingame;

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.client.SREClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import pro.fazeclan.river.stupid_express.client.modifier.split_personality.SplitPersonalityControlClient;

import java.awt.Point;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * 角色背包界面辅助类：处理角色专用选人列表的通用逻辑——角色激活判断、分页、
 * 玩家名搜索与排序，内部使用 {@link PlayerPaginationHelper}。
 *
 * <p>
 * 配合
 * {@link io.wifi.starrailexpress.api.SRERole#setInventoryScreenExtensionFactory}
 * 与
 * {@link RoleInventoryScreenExtension} 接口，在客户端注册使用。
 */
public class RoleScreenHelper<T> {
    private final PlayerPaginationHelper<T> paginationHelper;
    private final BiConsumer<GuiGraphics, Point> extraDrawer;
    private final Supplier<List<T>> entriesSupplier;
    private final Predicate<LocalPlayer> isActivePredicate;
    private final LocalPlayer player;
    private List<T> lastVisibleEntries = List.of();
    /** 最近一次从 entriesSupplier 拉取到的条目，供扩展判断候选集合是否变化。 */
    private List<T> lastEntries = List.of();

    /**
     * 共享头像候选门禁；非玩家条目与暂未加载的玩家资料保持原有行为。
     * 不再无条件剔除自己：能否选中自己由各职业自己的候选列表与服务端校验决定。
     */
    public boolean isSkillTargetEntry(T entry) {
        Player body = SplitPersonalityControlClient.resolveBodyPlayer(player);
        UUID id = entryUuid(entry);
        var target = id == null ? null : body.level().getPlayerByUUID(id);
        return target == null || io.wifi.starrailexpress.event.TargetingEvents.ALLOW_SKILL_TARGET
                .invoker().allow(body, target);
    }

    /**
     * 从条目解析出对应的玩家 UUID；非玩家条目返回 {@code null}。
     *
     * @param entry 选人列表条目（{@link UUID} / {@link PlayerInfo} / {@link Player}）
     */
    public static UUID entryUuid(Object entry) {
        return entry instanceof UUID uuid ? uuid
                : entry instanceof PlayerInfo info ? info.getProfile().getId()
                : entry instanceof Player target ? target.getUUID() : null;
    }

    /**
     * 条目的"身份 + 当前存活状态"签名。候选集合或其中任一玩家的游戏模式发生变化时签名即改变，
     * 扩展据此重建头像控件（这样界面开着时死亡/复活的玩家能被及时剔除或刷新"已死亡"标签）。
     */
    public static String entrySignature(Object entry) {
        UUID id = entryUuid(entry);
        GameType mode = null;
        if (entry instanceof PlayerInfo info) {
            mode = info.getGameMode();
        } else if (entry instanceof Player target) {
            mode = target.isSpectator() ? GameType.SPECTATOR : GameType.ADVENTURE;
        } else if (id != null) {
            var connection = Minecraft.getInstance().getConnection();
            PlayerInfo info = connection == null ? null : connection.getPlayerInfo(id);
            mode = info == null ? null : info.getGameMode();
        }
        String identity = id != null ? id.toString() : "obj#";
        return identity + "@" + (mode == null ? -1 : mode.getId());
    }

    /**
     * @param player          客户端玩家实体
     * @param role            职业(需要为此职业也才能渲染)
     * @param widgetCreator   用于创建玩家小部件的回调
     * @param textProvider    分页文本提供器
     * @param extraDrawer     额外绘制逻辑（接收绘制上下文和屏幕中心点）
     * @param entriesSupplier 提供玩家条目列表的 Supplier
     */
    public RoleScreenHelper(LocalPlayer player,
            SRERole role,
            PlayerPaginationHelper.PlayerWidgetCreator<T> widgetCreator,
            PlayerPaginationHelper.PaginationTextProvider textProvider,
            BiConsumer<GuiGraphics, Point> extraDrawer,
            Supplier<List<T>> entriesSupplier) {
        this(player, widgetCreator, textProvider, extraDrawer, entriesSupplier,
                (p) -> SREClient.gameComponent != null
                        && SREClient.gameComponent.isRole(SplitPersonalityControlClient.resolveBodyPlayer(p), role));
    }

    /**
     * @param player            客户端玩家实体
     * @param widgetCreator     用于创建玩家小部件的回调
     * @param textProvider      分页文本提供器
     * @param extraDrawer       额外绘制逻辑（接收绘制上下文和屏幕中心点）
     * @param entriesSupplier   提供玩家条目列表的 Supplier
     * @param isActivePredicate 判断是否渲染的条件
     */
    public RoleScreenHelper(LocalPlayer player,
            PlayerPaginationHelper.PlayerWidgetCreator<T> widgetCreator,
            PlayerPaginationHelper.PaginationTextProvider textProvider,
            BiConsumer<GuiGraphics, Point> extraDrawer,
            Supplier<List<T>> entriesSupplier, Predicate<LocalPlayer> isActivePredicate) {
        this.player = player;
        this.paginationHelper = new PlayerPaginationHelper<>(widgetCreator, textProvider);
        this.paginationHelper.setEntryFilter(this::isSkillTargetEntry);
        this.extraDrawer = extraDrawer;
        this.entriesSupplier = entriesSupplier;
        this.isActivePredicate = isActivePredicate;
    }

    /**
     * @param player          客户端玩家实体
     * @param widgetCreator   用于创建玩家小部件的回调
     * @param textProvider    分页文本提供器
     * @param extraDrawer     额外绘制逻辑（接收绘制上下文和屏幕中心点）
     * @param entriesSupplier 提供玩家条目列表的 Supplier
     */
    public RoleScreenHelper(LocalPlayer player,
            PlayerPaginationHelper.PlayerWidgetCreator<T> widgetCreator,
            PlayerPaginationHelper.PaginationTextProvider textProvider,
            BiConsumer<GuiGraphics, Point> extraDrawer,
            Supplier<List<T>> entriesSupplier) {
        this(player, widgetCreator, textProvider, extraDrawer, entriesSupplier, (a) -> true);
    }

    /**
     * 检查当前玩家是否拥有该角色。
     */
    public boolean isRoleActive() {
        return isActivePredicate.test(player);
    }

    /**
     * 渲染时调用：绘制角色特定内容与分页信息。
     */
    public void onRender(GuiGraphics context, LimitedInventoryScreen screen) {
        if (!isRoleActive()) {
            return;
        }
        // 同一背包打开期间效果也可能改变，重建本扩展控件而非整个背包。
        List<T> visible = paginationHelper.getVisibleEntries();
        if (!visible.equals(lastVisibleEntries)) {
            lastVisibleEntries = List.copyOf(visible);
            paginationHelper.refreshPage(screen);
        }
        int y = (screen.height - 32) / 2;
        int x = screen.width / 2;
        if (extraDrawer != null) {
            extraDrawer.accept(context, new Point(x, y));
        }
        paginationHelper.drawPagination(context, screen, y);
    }

    /**
     * 初始化时调用：清除旧控件、填充条目并添加当前页控件。
     */
    public void onInit(LimitedInventoryScreen screen) {
        if (!isRoleActive()) {
            return;
        }
        paginationHelper.clearManagedWidgets(screen);
        List<T> entries = entriesSupplier.get();
        setLastEntries(entries);
        paginationHelper.setPlayerEntries(entries);
        lastVisibleEntries = List.copyOf(paginationHelper.getVisibleEntries());
        paginationHelper.addPageWidgets(screen);
    }

    /** 最近一次拉取到的条目（未经过搜索/门禁过滤的原始候选集）。 */
    public List<T> getLastEntries() {
        return lastEntries;
    }

    /** 向候选集供应商拉取当前条目，供扩展比较签名使用（不改变界面状态）。 */
    public List<T> fetchEntries() {
        return entriesSupplier.get();
    }

    /**
     * 用给定的新候选集重建当前页控件，并尽量保留原页码与搜索内容。
     * 用于界面打开期间有人死亡/复活/离场时刷新头像列表。
     */
    public void applyEntries(LimitedInventoryScreen screen, List<T> entries) {
        if (!isRoleActive()) {
            return;
        }
        int page = paginationHelper.getCurrentPage();
        setLastEntries(entries);
        paginationHelper.setPlayerEntries(entries);
        lastVisibleEntries = List.copyOf(paginationHelper.getVisibleEntries());
        paginationHelper.refreshPage(screen);
        paginationHelper.jumpToPage(screen, page);
    }

    private void setLastEntries(List<T> entries) {
        lastEntries = List.copyOf(new ArrayList<>(entries));
    }

    /**
     * 获取分页助手，用于直接操作（例如翻页/刷新）。
     */
    public PlayerPaginationHelper<T> getPaginationHelper() {
        return paginationHelper;
    }

    // ===== 便捷方法（轮椅） =====

    /** 启用按玩家名搜索与按名排序（忽略大小写）。 */
    public RoleScreenHelper<T> setNameExtractor(Function<T, String> nameExtractor) {
        paginationHelper.setNameExtractor(nameExtractor);
        return this;
    }

    /** 自定义排序（覆盖默认的按名排序）。 */
    public RoleScreenHelper<T> setSort(Comparator<T> sortComparator) {
        paginationHelper.setSort(sortComparator);
        return this;
    }

    /** 便捷：挂载玩家名搜索框（默认位置：列表上方居中）。 */
    public EditBox attachSearchBox(LimitedInventoryScreen screen) {
        return paginationHelper.attachSearchBox(screen);
    }

    /** 便捷：在指定位置挂载玩家名搜索框。 */
    public EditBox attachSearchBox(LimitedInventoryScreen screen, int x, int y, int width, int height) {
        return paginationHelper.attachSearchBox(screen, x, y, width, height);
    }
}
