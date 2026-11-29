package io.wifi.starrailexpress.content.vote;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import net.minecraft.network.chat.Component;

/**
 * 「不限制参与者」的投票必须广播给所有人。
 *
 * <p>
 * 回归点：{@link VoteSession#getTargetPlayers()} 在未指定目标玩家时返回的是<b>空集合</b>而不是
 * {@code null}，所以任何用 {@code targets == null || targets.contains(...)} 做的广播判断都会
 * 把所有人都挡掉（职业池投票 / 模式投票正好都不指定参与者）→ 客户端收不到同步包，
 * 界面一闪就关、投票列表空白。广播应统一走 {@link VoteSession#isAllowedToVote(UUID)}。
 */
class VoteSessionAudienceTest {

    private static VoteSession session(Set<UUID> targets) {
        return new VoteSession(Component.literal("t"), List.of(VoteOption.text(Component.literal("a"))),
                true, 20, 20 * 10, null, false, targets, 1, "role_pool");
    }

    @Test
    void unrestrictedVoteReportsAnEmptyTargetSetButAllowsEveryone() {
        UUID anyone = UUID.randomUUID();
        VoteSession open = session(null);

        // 约定：这里返回空集合（不是 null），因此不能用它判断「是否广播」。
        assertTrue(open.getTargetPlayers().isEmpty(), "无参与者限制时应返回空集合");
        assertTrue(open.isAllowedToVote(anyone), "无参与者限制时所有人都能投票 / 收到同步包");
    }

    @Test
    void restrictedVoteOnlyAllowsItsTargets() {
        UUID target = UUID.randomUUID();
        UUID outsider = UUID.randomUUID();
        VoteSession restricted = session(Set.of(target));

        assertTrue(restricted.isAllowedToVote(target));
        assertFalse(restricted.isAllowedToVote(outsider), "指定参与者的投票不应把包发给无关玩家");
    }

    @Test
    void typeIdIsPreservedForStageRouting() {
        // 客户端靠 typeId 区分「职业池」/「模式」/通用投票界面，广播修复不能丢掉它。
        assertEquals(RolePoolVote.TYPE_ID, session(null).getTypeId());
    }
}
