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

package org.agmas.noellesroles.client.rolescreen;

import io.wifi.starrailexpress.client.gui.screen.ingame.LimitedInventoryScreen;
import io.wifi.starrailexpress.client.gui.screen.ingame.PlayerPaginationHelper;
import io.wifi.starrailexpress.client.gui.screen.ingame.RoleInventoryScreenExtension;
import io.wifi.starrailexpress.client.gui.screen.ingame.RoleScreenHelper;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 背包界面"选人列表"扩展基类：持有 {@link RoleScreenHelper}，默认在 init 开头填充列表
 * 并挂载玩家名搜索框（含按名排序，轮椅方法）。
 *
 * <p>通过 {@link io.wifi.starrailexpress.api.SRERole#setInventoryScreenExtensionFactory}
 * 在客户端注册工厂（如 {@code ModRoles.AMON.setInventoryScreenExtensionFactory(AmonRoleScreenExtension::new)}），
 * 每次打开背包创建新的扩展实例。需要 init 末尾（TAIL）执行的子类可覆写
 * {@link #onInventoryScreenInitTail} 并调用 {@link #initPlayerList}。
 */
public abstract class PlayerListRoleScreenExtension<T> implements RoleInventoryScreenExtension {

    protected static final PlayerPaginationHelper.PaginationTextProvider TEXT_PROVIDER = new PlayerPaginationHelper.PaginationTextProvider() {
        @Override
        public String getPageTranslationKey() {
            return "hud.pagination.page";
        }

        @Override
        public String getPrevTranslationKey() {
            return "hud.pagination.prev";
        }

        @Override
        public String getNextTranslationKey() {
            return "hud.pagination.next";
        }
    };

    protected RoleScreenHelper<T> helper;
    /** 上一次记录的候选条目签名（玩家身份 + 游戏模式），用于检测候选集合是否变化。 */
    private List<String> lastEntrySignature = null;

    /** 创建本职业的 RoleScreenHelper（首次惰性创建）。 */
    protected abstract RoleScreenHelper<T> createHelper(LocalPlayer player);

    protected RoleScreenHelper<T> getHelper(LocalPlayer player) {
        if (helper == null) {
            helper = createHelper(player);
        }
        return helper;
    }

    /** 背包界面 {@code init()} 开头调用：填充选人列表并挂载玩家名搜索框。 */
    @Override
    public void onInventoryScreenInit(LimitedInventoryScreen screen) {
        initPlayerList(screen);
    }

    /** 背包界面 {@code render()} 开头调用（每帧）。 */
    @Override
    public void onInventoryScreenRender(LimitedInventoryScreen screen, GuiGraphics graphics, int mouseX, int mouseY,
            float delta) {
        refreshEntriesIfChanged(screen);
        getHelper(screen.player).onRender(graphics, screen);
    }

    /** 填充选人列表并挂载搜索框（默认在 init 开头调用；需要 init 末尾的子类覆写 TAIL 钩子调用它）。 */
    protected void initPlayerList(LimitedInventoryScreen screen) {
        RoleScreenHelper<T> h = getHelper(screen.player);
        h.onInit(screen);
        h.attachSearchBox(screen);
        // 同步签名，避免开包第一帧又因为"集合变了"重建一次列表。
        lastEntrySignature = signatureOf(h.getLastEntries());
    }

    /**
     * 每帧比对候选条目签名：界面打开期间有人死亡/复活/离场或存活状态变化时，重新拉取候选集并重建
     * 头像控件。否则列表会停留在开包那一刻的快照——死者头像继续显示（也不显示"已死亡"），点它却没有反应。
     */
    protected void refreshEntriesIfChanged(LimitedInventoryScreen screen) {
        RoleScreenHelper<T> h = getHelper(screen.player);
        if (!h.isRoleActive()) {
            return;
        }
        List<T> fresh = h.fetchEntries();
        List<String> signature = signatureOf(fresh);
        if (signature.equals(lastEntrySignature)) {
            return;
        }
        lastEntrySignature = signature;
        h.applyEntries(screen, fresh);
        onEntriesRefreshed(screen, fresh);
    }

    /** 候选集发生变化并重建头像列表后的钩子：子类可在此清掉已失效的第一选择等状态。 */
    protected void onEntriesRefreshed(LimitedInventoryScreen screen, List<T> entries) {
    }

    /** 给定的玩家 UUID 是否仍在候选集里（供子类清理失效选择使用）。 */
    protected boolean entriesContain(List<T> entries, UUID playerId) {
        if (playerId == null) {
            return false;
        }
        for (T entry : entries) {
            if (playerId.equals(RoleScreenHelper.entryUuid(entry))) {
                return true;
            }
        }
        return false;
    }

    private static List<String> signatureOf(List<?> entries) {
        List<String> signature = new ArrayList<>(entries.size());
        for (Object entry : entries) {
            signature.add(RoleScreenHelper.entrySignature(entry));
        }
        return signature;
    }
}
