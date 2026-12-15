package org.agmas.noellesroles.game.modes.breach;

import de.maxhenkel.voicechat.api.Group;
import de.maxhenkel.voicechat.api.VoicechatConnection;
import io.wifi.starrailexpress.compat.TrainVoicePlugin;
import io.wifi.starrailexpress.game.PendingDeathVoiceManager;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** 每局两个隔离组。语音线程只读取 UUID 路由，不访问比赛对象。 */
public final class BreachVoice {
    private static final Map<UUID,UUID> ROUTES = new ConcurrentHashMap<>();
    private final UUID[] groups = {UUID.randomUUID(), UUID.randomUUID()};
    private final Map<UUID,UUID> previous = new HashMap<>();

    public static boolean member(UUID id) { return ROUTES.containsKey(id); }
    public static boolean blocked(UUID sender, UUID receiver) {
        return !Objects.equals(ROUTES.get(sender), ROUTES.get(receiver));
    }
    public static boolean ready(VoicechatConnection connection) {
        UUID group = ROUTES.get(connection.getPlayer().getUuid());
        return group == null || connection.getGroup() != null && group.equals(connection.getGroup().getId());
    }
    void join(UUID id, int team) {
        var api = TrainVoicePlugin.SERVER_API;
        if (api == null) return;
        UUID groupId = groups[team];
        ROUTES.put(id, groupId);
        var connection = api.getConnectionOf(id);
        if (connection == null || ready(connection)) return;
        PendingDeathVoiceManager.cancel(id);
        Group old = connection.getGroup();
        if (!previous.containsKey(id)) previous.put(id, old == null || old.getId().equals(TrainVoicePlugin.GROUP_ID) ? null : old.getId());
        Group group = api.getGroup(groupId);
        if (group == null) group = api.groupBuilder().setId(groupId).setName("Prism " + (team+1))
                .setType(Group.Type.ISOLATED).setPassword(UUID.randomUUID().toString()).setHidden(true).setPersistent(false).build();
        if (group != null) connection.setGroup(group);
    }
    void leave(UUID id) {
        var api = TrainVoicePlugin.SERVER_API;
        UUID own = ROUTES.remove(id), old = previous.remove(id);
        if (api == null || own == null) return;
        var connection = api.getConnectionOf(id);
        if (connection != null && connection.getGroup() != null && own.equals(connection.getGroup().getId()))
            connection.setGroup(old == null ? null : api.getGroup(old));
    }
    void close(Set<UUID> roster) {
        roster.forEach(this::leave);
        var api = TrainVoicePlugin.SERVER_API;
        if (api != null) for (var group : groups) if (api.getGroup(group) != null) api.removeGroup(group);
    }
}
