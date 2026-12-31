package io.wifi.starrailexpress.game.modes.funny.nianshou;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;

/** 开局只抽一次。UUID 用于规则与结算，参赛权限另绑定当时的玩家实例，不能由重连继承。 */
final class NianLineup<P> {
    enum Stage { OUT, WAITING, PLAYING }

    final NianShouRules rules;
    private final Map<UUID, P> players = new HashMap<>();
    private final Function<P, UUID> uuid;
    private boolean deployed;

    NianLineup(List<P> ready, Function<P, UUID> uuid, NianSettings settings, Random random) {
        this.uuid = uuid;
        var draw = new ArrayList<UUID>(ready.size());
        for (P player : ready) {
            UUID id = uuid.apply(player);
            players.put(id, player);
            draw.add(id);
        }
        Collections.shuffle(draw, random);
        rules = new NianShouRules(draw, settings);
    }

    Stage stage(P player) {
        if (player == null) return Stage.OUT;
        UUID id = uuid.apply(player);
        if (players.get(id) != player || !rules.active(id)) return Stage.OUT;
        return !deployed && rules.isBeast(id) ? Stage.WAITING : Stage.PLAYING;
    }

    P original(UUID id) { return players.get(id); }

    void retire(UUID id) {
        players.remove(id);
        rules.retire(id);
    }

    boolean deployed() { return deployed; }

    /** 只接收整组部署结果；选点、落位中途与失败都不能把任何年兽放进战斗名单。 */
    boolean tryDeploy(Predicate<List<P>> place) {
        if (deployed) return false;
        var group = rules.beasts.stream().filter(rules::active).map(this::original).toList();
        if (group.isEmpty() || !place.test(group)) return false;
        deployed = true;
        return true;
    }
}
