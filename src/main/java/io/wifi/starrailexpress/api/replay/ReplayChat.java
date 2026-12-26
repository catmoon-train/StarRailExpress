package io.wifi.starrailexpress.api.replay;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.api.replay.GameReplayData.EventType;
import io.wifi.starrailexpress.api.replay.GameReplayData.ReplayEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.contents.TranslatableContents;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

public final class ReplayChat {
    private ReplayChat() {}

    private static MutableComponent tr(String key, Object... args) {
        return Component.translatable("sre.replay.chat." + key, args);
    }

    static Component event(ReplayEvent event, long elapsed, Component body, boolean live) {
        ReplayTone tone = ReplayTone.forEvent(event);
        long seconds = Math.max(0, elapsed) / 1000;
        String clock = String.format(Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60);
        MutableComponent row = tone.row();
        if (live) row.append(Component.literal("▸ ").withColor(tone.accent));
        row.append(Component.literal(clock).withColor(0xC0CAD9)).append(" ");
        if (event.hidden) row.append(tr("hidden").withColor(0xB4A6C6)).append(" ");
        row.append(tr(tone.sprite == null ? tone.id : "skin." + tone.id).withColor(tone.accent)).append("  ");
        if (event.type == EventType.PLAYER_KILL) return row.append(killBody(tone, body, !event.victimSurvived));
        if (event.type == EventType.PLAYER_REVIVAL && body.getContents() instanceof TranslatableContents text
                && text.getKey().equals("sre.replay.event.player_revival") && text.getArgs().length == 2
                && text.getArgs()[0] instanceof Component player && text.getArgs()[1] instanceof Component role) {
            return row.append(player.plainCopy().setStyle(player.getStyle())).append("  ·  ").append(role);
        }
        return row.append(body);
    }

    static Component killBody(ReplayTone tone, Component original) {
        return killBody(tone, original, true);
    }

    static Component killBody(ReplayTone tone, Component original, boolean strikeVictim) {
        MutableComponent row = tone.row();
        if (original.getContents() instanceof TranslatableContents text) {
            Object[] args = text.getArgs();
            if (text.getKey().equals("sre.replay.event.kill") && args.length == 3
                    && args[0] instanceof Component killer && args[1] instanceof Component cause && args[2] instanceof Component victim) {
                return row.append(killer).append(" ").append(method(tone, cause)).append(" ")
                        .append(killIcon(tone)).append(" ")
                        .append(strikeVictim ? deadName(victim, victim.getStyle()) : victim);
            }
            if (text.getKey().equals("sre.replay.event.kill_no_killer") && args.length == 2
                    && args[0] instanceof Component victim && args[1] instanceof Component cause) {
                return row.append(method(tone, cause)).append(" ").append(killIcon(tone)).append(" ")
                        .append(strikeVictim ? deadName(victim, victim.getStyle()) : victim);
            }
        }
        return row.append(original);
    }

    private static Component method(ReplayTone tone, Component cause) {
        Component name = cause;
        if (cause.getContents() instanceof TranslatableContents t && t.getKey().equals("chat.square_brackets")
                && t.getArgs().length == 1 && t.getArgs()[0] instanceof Component inner) name = inner;
        return Component.literal("[").setStyle(cause.getStyle().withColor(tone.accent))
                .append(name.copy().withColor(tone.accent)).append("]");
    }

    private static Component killIcon(ReplayTone tone) {
        var icon = Component.literal("⚔");
        return tone.sprite == null ? icon.withColor(tone.accent) : icon.withStyle(s -> s.withFont(tone.font).withColor(0xFFFFFF));
    }

    static Component deadName(Component player) {
        return deadName(player, Style.EMPTY.withColor(0xFF6868));
    }

    private static Component deadName(Component player, Style nameStyle) {
        // 玩家名在根组件，职业与初始职业是同级后缀，不能继承删除线。
        var result = Component.empty().setStyle(player.getStyle());
        result.append(player.plainCopy().setStyle(nameStyle.withStrikethrough(true)));
        player.getSiblings().forEach(result::append);
        return result;
    }

    public static Component deathNotice(Component body) {
        ReplayTone tone = ReplayTone.fromRow(body);
        if (tone == null) tone = ReplayTone.DEATH;
        return tone.row().append(tone.label(tr("your_death"))).append(" │ ")
                .append(body == null ? Component.translatable("message.death_reason.null") : body);
    }

    static Component report(GameReplayManager manager, GameReplayData data, boolean includeHidden) {
        ReplayTone gold = ReplayTone.ROUND;
        MutableComponent text = Component.translatableWithFallback("sre.replay.report", "").append(gold.row()
                .append(gold.label(Component.translatable("sre.replay.header"))).append("  ·  ")
                .append(tr("players", data.getPlayerCount())).append("  ·  ")
                .append(Component.translatable("sre.replay.timeline")));
        long start = ReplayDisplayUtils.findGameStartTime(data);
        int shown = 0, deaths = 0, revivals = 0;
        for (ReplayEvent entry : data.getTimeline()) {
            if (entry == null || entry.hidden && !includeHidden) continue;
            try {
                var converted = manager.convertReplayEvent(entry, manager.server == null ? null : manager.server.registryAccess());
                Component body = data.toText(manager, data, converted);
                if (body == null) continue;
                Component row = event(entry, entry.timestamp - start, body, false);
                text.append("\n").append(row);
                shown++;
                if (entry.type == EventType.PLAYER_KILL && !entry.victimSurvived) deaths++;
                if (entry.type == EventType.PLAYER_REVIVAL) revivals++;
            } catch (RuntimeException e) {
                SRE.LOGGER.error("Cannot display replay event {}", entry.type, e);
            }
        }
        // 原版聊天只保留最近若干行，把结算放在末尾，长对局也能看到结果。
        text.append("\n").append(gold.row().append(gold.label(tr("summary"))).append("  ▸  ")
                .append(tr("counts", shown, deaths, revivals)));
        appendRoster(text, manager, data, includeHidden);
        if (data.getWinningTeam() != null) {
            text.append("\n").append(gold.row().append(gold.label(Component.literal("★ ")))
                    .append(Component.translatable("sre.replay.winning_team", gold.label(data.getWinningTitle()))));
        }
        return text;
    }

    static Set<UUID> deadPlayers(List<ReplayEvent> timeline, boolean includeHidden) {
        Set<UUID> dead = new LinkedHashSet<>();
        for (ReplayEvent entry : timeline) {
            if (entry == null || entry.hidden && !includeHidden) continue;
            if (entry.type == EventType.PLAYER_KILL && entry.targetPlayer != null && !entry.victimSurvived)
                dead.add(entry.targetPlayer);
            if (entry.type == EventType.PLAYER_REVIVAL) dead.remove(entry.sourcePlayer);
        }
        return dead;
    }

    private static void appendRoster(MutableComponent text, GameReplayManager manager, GameReplayData data, boolean includeHidden) {
        if (data.getPlayerRoles() == null || data.getPlayerRoles().isEmpty()) return;
        Set<UUID> dead = deadPlayers(data.getTimeline(), includeHidden);
        Team civilians = new Team("civilians", ReplayTone.EVENT);
        Team neutrals = new Team("neutrals", ReplayTone.ROLE);
        Team killers = new Team("killers", ReplayTone.KILL);
        data.getPlayerRoles().forEach((id, roleId) -> {
            if (id == null || roleId == null) return;
            var role = TMMRoles.ROLES.values().stream().filter(r -> r.identifier().toString().equals(roleId)).findFirst();
            if (role.isEmpty()) return;
            Team team = role.get().isInnocent() ? civilians : role.get().canUseKiller() ? killers : neutrals;
            (dead.contains(id) ? team.fallen : team.alive).add(id);
        });
        for (Team team : List.of(civilians, neutrals, killers)) {
            int total = team.alive.size() + team.fallen.size();
            if (total == 0) continue;
            MutableComponent row = team.tone.row().append(team.tone.label(Component.translatable("sre.replay." + team.key)))
                    .append(tr("alive", team.alive.size(), total).withColor(0xCCDEEA)).append("  ");
            for (List<UUID> group : List.of(team.alive, team.fallen)) {
                if (group.isEmpty()) continue;
                if (group == team.fallen && !team.alive.isEmpty()) row.append("  │  ");
                row.append(Component.literal(group == team.alive ? "● " : "✕ ")
                        .withColor(group == team.alive ? 0x87EABE : 0xFF9088));
                row.append(ReplayDisplayUtils.buildTeamPlayerRolesWithDeathStatus(manager, group,
                        data.getPlayerRoles(), "", data, group == team.alive));
            }
            text.append("\n").append(row);
        }
    }

    private record Team(String key, ReplayTone tone, List<UUID> alive, List<UUID> fallen) {
        Team(String key, ReplayTone tone) { this(key, tone, new ArrayList<>(), new ArrayList<>()); }
    }
}
