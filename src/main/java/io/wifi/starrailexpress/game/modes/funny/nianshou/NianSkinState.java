package io.wifi.starrailexpress.game.modes.funny.nianshou;

import io.wifi.starrailexpress.content.entity.NianBeastEntity.Skin;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.BooleanSupplier;

/** 每个服务端世界独立的临时预选。窗口按在线玩家实例绑定，不能凭同一账号重连后再提交。 */
final class NianSkinState<P> {
    static final int WINDOW_TICKS = 120 * 20;
    private record Window(UUID token, UUID round, long openedAt) {}

    private final Map<P, Window> windows = new IdentityHashMap<>();
    private Skin pending = Skin.CLASSIC;
    private UUID preparing;
    private Skin prepared;

    Skin pending() { return pending; }
    Skin prepared(UUID round) { return round.equals(preparing) ? prepared : null; }

    enum Submission { APPLIED, EXPIRED, FAILED }

    UUID open(P player, UUID round, long now) {
        UUID token = UUID.randomUUID();
        windows.put(player, new Window(token, round, now));
        return token;
    }

    void close(P player) { windows.remove(player); }

    boolean submit(P player, UUID round, String token, Skin choice, long now) {
        return submit(player, round, token, choice, now, () -> true) == Submission.APPLIED;
    }

    Submission submit(P player, UUID round, String token, Skin choice, long now, BooleanSupplier applyLive) {
        Window window = windows.get(player);
        // 只接受原样返回的完整 UUID；局外窗口的 round 为 null，绝不能变成局内操作。
        if (window == null || !window.token.toString().equals(token) || !Objects.equals(window.round, round)
                || now < window.openedAt || now - window.openedAt >= WINDOW_TICKS) return Submission.EXPIRED;
        // 安全期只改本次出战的副本；落点或伪装失败时保留大厅的原选择。
        if (round == null) pending = choice;
        else if (round.equals(preparing)) prepared = choice;
        else if (!applyLive.getAsBoolean()) return Submission.FAILED;
        // 所有人编辑同一个外观，成功提交后其他管理员看到的旧快照也失效。
        windows.clear();
        return Submission.APPLIED;
    }

    /** 取消开局、切换模式或结束对局只废弃窗口和本次部署资格，保留未兑现的预选。 */
    void resetRound() {
        windows.clear();
        preparing = null;
        prepared = null;
    }

    Skin prepare(UUID round) {
        windows.clear();
        preparing = round;
        prepared = pending;
        return prepared;
    }

    void deployed(UUID round) {
        if (!round.equals(preparing)) return;
        pending = Skin.CLASSIC;
        preparing = null;
        prepared = null;
    }
}
