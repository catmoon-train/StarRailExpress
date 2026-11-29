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

package io.wifi.starrailexpress.backpack;

import io.wifi.starrailexpress.progression.ProgressionState.FactionCardType;
import net.minecraft.resources.ResourceLocation;

/**
 * 「本局待兑现的阵营卡」的客户端镜像（{@link BackpackManager#CARD_PART} 分区）。
 * <p>
 * 只用来给界面显示「本局已生效 / 分不到会自动退卡」，不参与背包计数、不落库、也不影响判定：
 * 真正的裁决在 {@link FactionCardForcing}。字段用 {@link FactionCardType} 的名字存字符串，
 * 空串表示没有待生效的卡（缺字段的旧包同样按空处理）。
 */
public final class PendingCardState {
    /** 当场消耗的卡（{@link FactionCardType} 名）。 */
    public String card = "";
    /** 目标阵营（{@link FactionCardType} 名）；指定角色卡时为空。 */
    public String target = "";
    /** 指定角色卡的目标职业 ID（如 {@code starrailexpress:doctor}）；阵营卡时为空。 */
    public String targetRole = "";
    /** 数据版本号（客户端按它丢弃旧包）。 */
    public long version;
    /**
     * 今日个人职业池（职业 ID），按日与玩家 UUID 决定，一天一刷新。
     *
     * <p>
     * 与 {@code card}/{@code target} 一起下发：选择界面虽然有同样的算法，但客户端拿不到
     * 服务端的「职业是否启用 / 被轮换关掉」状态，以服务端这份为准。
     */
    public java.util.List<String> dailyPool = java.util.List.of();

    /** 没有待生效卡的快照。 */
    public static PendingCardState none(long version) {
        PendingCardState state = new PendingCardState();
        state.version = version;
        return state;
    }

    /** 阵营卡（或指定角色卡，{@code targetRole} 为空串）的快照。 */
    public static PendingCardState of(FactionCardType card, FactionCardType target, long version) {
        return of(card, target, "", version);
    }

    /**
     * 完整快照。
     *
     * @param targetRole 指定角色卡的目标职业 ID；{@code null} / 空串表示按阵营
     */
    public static PendingCardState of(FactionCardType card, FactionCardType target, String targetRole,
            long version) {
        PendingCardState state = new PendingCardState();
        state.card = card == null ? "" : card.name();
        state.target = target == null ? "" : target.name();
        state.targetRole = targetRole == null ? "" : targetRole;
        state.version = version;
        return state;
    }

    public FactionCardType cardType() {
        return FactionCardType.fromString(card);
    }

    public FactionCardType targetType() {
        return FactionCardType.fromString(target);
    }

    /** 指定角色卡的目标职业 ID；阵营卡或空包时为 {@code null}。 */
    public ResourceLocation targetRoleId() {
        return targetRole == null || targetRole.isBlank()
                ? null
                : ResourceLocation.tryParse(targetRole);
    }

    /**
     * 本局是否有一张已使用、还没出结果的卡。
     *
     * <p>
     * 指定角色卡没有阵营目标（{@code target} 为空），所以必须按 {@code targetRole} 也算一次命中，
     * 否则界面上会显示成「本局还没有使用阵营卡」。
     */
    public boolean active() {
        if (cardType() == FactionCardType.NONE) {
            return false;
        }
        return targetType().isSelectableTarget() || targetRoleId() != null;
    }
}
