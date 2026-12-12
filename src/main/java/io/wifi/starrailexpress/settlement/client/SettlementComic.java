package io.wifi.starrailexpress.settlement.client;

import io.wifi.starrailexpress.settlement.SettlementSnapshot;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** 28 套列车连环漫画模板、招式纹样归类与高光选优引擎（纯计算层）。 */
public final class SettlementComic {
    private SettlementComic() { }

    public enum PortraitStyle { BLADE, GUN, THROWABLE, ARCANE, HEROIC }

    public enum Motif {
        SLASH_ARC, HEAVY_IMPACT, PIERCE_LANCE, CROSSHAIR_SHOT,
        BLAST_BURST, SHADOW_WEB, ASTRAL_ARCANE, TACTICAL_SEAL
    }

    public enum Template {
        BLADE_AMBUSH("blade_ambush", 0xFFD9384E, 0xFFF2C879, 18, Motif.SLASH_ARC, PortraitStyle.BLADE),
        KATANA_IAI("katana_iai", 0xFFE64860, 0xFF9BE4FF, 28, Motif.SLASH_ARC, PortraitStyle.BLADE),
        HEAVY_CLEAVE("heavy_cleave", 0xFFD94A2B, 0xFFF5B65B, 20, Motif.HEAVY_IMPACT, PortraitStyle.BLADE),
        DUAL_FLURRY("dual_flurry", 0xFFFF5277, 0xFF8BE2F5, 24, Motif.SLASH_ARC, PortraitStyle.BLADE),
        BLUNT_CRUSH("blunt_crush", 0xFFF0963A, 0xFFF7E098, 16, Motif.HEAVY_IMPACT, PortraitStyle.BLADE),
        SPEAR_PIERCE("spear_pierce", 0xFF56C2F0, 0xFFF5E6C8, 22, Motif.PIERCE_LANCE, PortraitStyle.BLADE),
        THROWING_EDGE("throwing_edge", 0xFF8BE2F5, 0xFFD9384E, 21, Motif.PIERCE_LANCE, PortraitStyle.THROWABLE),
        ROPE_SNARE("rope_snare", 0xFFCFA561, 0xFF7FA6C7, 17, Motif.SHADOW_WEB, PortraitStyle.THROWABLE),
        REVOLVER_NOON("revolver_noon", 0xFFF0B44A, 0xFFD9384E, 24, Motif.CROSSHAIR_SHOT, PortraitStyle.GUN),
        DERRINGER_POINTBLANK("derringer_pointblank", 0xFFE65165, 0xFFF2D080, 23, Motif.CROSSHAIR_SHOT, PortraitStyle.GUN),
        SNIPER_CROSSHAIR("sniper_crosshair", 0xFF6CD6FF, 0xFFE84258, 27, Motif.CROSSHAIR_SHOT, PortraitStyle.GUN),
        SHOTGUN_BLAST("shotgun_blast", 0xFFFF7D3B, 0xFFFFE082, 22, Motif.BLAST_BURST, PortraitStyle.GUN),
        BOW_BARRAGE("bow_barrage", 0xFF66D1A8, 0xFFF5D88C, 19, Motif.PIERCE_LANCE, PortraitStyle.GUN),
        FLAME_INFERNO("flame_inferno", 0xFFFF5A28, 0xFFFFCE68, 23, Motif.BLAST_BURST, PortraitStyle.THROWABLE),
        GRENADE_DETONATION("grenade_detonation", 0xFFFF6830, 0xFFFFDC73, 25, Motif.BLAST_BURST, PortraitStyle.THROWABLE),
        VENOM_CHALICE("venom_chalice", 0xFF64CF72, 0xFFC178F0, 17, Motif.SHADOW_WEB, PortraitStyle.THROWABLE),
        TRAP_AMBUSH("trap_ambush", 0xFFE8933A, 0xFFD9384E, 16, Motif.TACTICAL_SEAL, PortraitStyle.THROWABLE),
        TRAIN_ABYSS("train_abyss", 0xFF629EE8, 0xFFCAE8FF, 18, Motif.PIERCE_LANCE, PortraitStyle.HEROIC),
        DARKNESS_TERROR("darkness_terror", 0xFFAD3854, 0xFF8B6BE0, 21, Motif.SHADOW_WEB, PortraitStyle.ARCANE),
        ARCANE_STARFALL("arcane_starfall", 0xFF7AB8FF, 0xFFF4D078, 26, Motif.ASTRAL_ARCANE, PortraitStyle.ARCANE),
        THUNDER_JUDGMENT("thunder_judgment", 0xFF9DE2FF, 0xFFF5D46B, 27, Motif.ASTRAL_ARCANE, PortraitStyle.ARCANE),
        VOID_ANOMALY("void_anomaly", 0xFFC36EFF, 0xFF5CEAD6, 25, Motif.ASTRAL_ARCANE, PortraitStyle.ARCANE),
        PSYCHIC_MADNESS("psychic_madness", 0xFFD9468F, 0xFF9874FF, 22, Motif.SHADOW_WEB, PortraitStyle.ARCANE),
        ARMOR_SHATTER("armor_shatter", 0xFF6DC4E8, 0xFFF2646D, 18, Motif.HEAVY_IMPACT, PortraitStyle.HEROIC),
        BOMB_DEFUSAL("bomb_defusal", 0xFF56E0A8, 0xFFF2C96B, 24, Motif.TACTICAL_SEAL, PortraitStyle.HEROIC),
        AWAKEN_REVIVAL("awaken_revival", 0xFFF5CC68, 0xFF7BE8D6, 20, Motif.ASTRAL_ARCANE, PortraitStyle.HEROIC),
        BREACH_INFILTRATE("breach_infiltrate", 0xFFCFA561, 0xFF7CA4CC, 12, Motif.TACTICAL_SEAL, PortraitStyle.HEROIC),
        EXPRESS_CHRONICLE("express_chronicle", 0xFFD4A656, 0xFF85B8F2, 6, Motif.TACTICAL_SEAL, PortraitStyle.HEROIC);

        public final String id;
        public final int accentRgb;
        public final int subRgb;
        public final int styleBonus;
        public final Motif motif;
        public final PortraitStyle portraitStyle;

        Template(String id, int accentRgb, int subRgb, int styleBonus, Motif motif, PortraitStyle portraitStyle) {
            this.id = id;
            this.accentRgb = accentRgb;
            this.subRgb = subRgb;
            this.styleBonus = styleBonus;
            this.motif = motif;
            this.portraitStyle = portraitStyle;
        }

        public String titleKey() {
            return "settlement.starrailexpress.comic.tpl." + id + ".title";
        }

        public String sfxKey() {
            return "settlement.starrailexpress.comic.tpl." + id + ".sfx";
        }
    }

    public record Beat(int eventIndex, Template template, SettlementSnapshot.Event event, boolean climax) { }

    public record ComicFeature(Template primary, int climaxEventIndex, SettlementSnapshot.Event climaxEvent,
                               List<Beat> beats, int tensionScore) { }

    public static PortraitStyle classifyPortrait(String itemId, boolean killer, boolean neutral) {
        String path = itemPath(itemId);
        if (!path.isEmpty()) {
            Template byItem = matchItemOrReason(path);
            if (byItem != null) return byItem.portraitStyle;
            if (containsAny(path, "revolver", "derringer", "gun", "sniper", "shotgun", "crossbow", "bow", "arrow")) {
                return PortraitStyle.GUN;
            }
            if (containsAny(path, "grenade", "bomb", "c4", "throwing", "shuriken", "needle", "firecracker", "snowball", "bottle", "vial", "poison", "lighter", "flame")) {
                return PortraitStyle.THROWABLE;
            }
            if (containsAny(path, "star", "wand", "staff", "book", "totem", "psych", "mirror", "blackout", "void", "error")) {
                return PortraitStyle.ARCANE;
            }
            if (containsAny(path, "knife", "katana", "sword", "axe", "bat", "crowbar", "spear", "trident", "nunchuck", "scythe", "saw", "dual")) {
                return PortraitStyle.BLADE;
            }
        }
        if (killer) return PortraitStyle.BLADE;
        if (neutral) return PortraitStyle.ARCANE;
        return PortraitStyle.HEROIC;
    }

    public static Template matchTemplate(SettlementSnapshot.Event event, boolean killerMvp, String fallbackHeldItemId) {
        String type = event == null || event.type() == null ? "" : event.type().toUpperCase(Locale.ROOT);
        String path = itemPath(event == null ? null : event.item());
        if (!path.isEmpty()) {
            Template byItem = matchItemOrReason(path);
            if (byItem != null) return byItem;
        }
        Template byType = switch (type) {
            case "PLAYER_KILL" -> {
                String fallback = itemPath(fallbackHeldItemId);
                Template fromHeld = fallback.isEmpty() ? null : matchItemOrReason(fallback);
                yield fromHeld != null ? fromHeld : (killerMvp ? Template.BLADE_AMBUSH : Template.REVOLVER_NOON);
            }
            case "GRENADE_THROWN", "BOMB_DETONATE" -> Template.GRENADE_DETONATION;
            case "PLAYER_POISONED" -> Template.VENOM_CHALICE;
            case "ROPE_PULL" -> Template.ROPE_SNARE;
            case "TRAP_TRIGGERED" -> Template.TRAP_AMBUSH;
            case "BLACKOUT_START" -> Template.DARKNESS_TERROR;
            case "SKILL_RELEASE" -> Template.ARCANE_STARFALL;
            case "ARMOR_BREAK" -> Template.ARMOR_SHATTER;
            case "PSYCHO_STATE_CHANGE", "MOOD_CHANGE" -> Template.PSYCHIC_MADNESS;
            case "BOMB_DEFUSE" -> Template.BOMB_DEFUSAL;
            case "PLAYER_REVIVAL", "CHANGE_ROLE", "DISGUISE" -> Template.AWAKEN_REVIVAL;
            case "DOOR_PRY", "LOCKPICK_ATTEMPT", "DOOR_SEAL", "DOOR_LOCK", "DOOR_UNLOCK", "ITEM_USED" -> Template.BREACH_INFILTRATE;
            default -> null;
        };
        if (byType != null) return byType;
        if (killerMvp && "STORE_BUY".equals(type)) {
            String fallback = itemPath(fallbackHeldItemId);
            Template fromHeld = fallback.isEmpty() ? null : matchItemOrReason(fallback);
            if (fromHeld != null) return fromHeld;
        }
        return Template.EXPRESS_CHRONICLE;
    }

    private static Template matchItemOrReason(String path) {
        if (containsAny(path, "katana", "youmu_sword", "scarlet_perception_sword", "yinyang_sword", "fog_blade")) {
            return Template.KATANA_IAI;
        }
        if (containsAny(path, "dual_blade", "opposite", "nunchuck", "fist", "punch")) {
            return Template.DUAL_FLURRY;
        }
        if (containsAny(path, "fire_axe", "dream_axe", "dream_diamond_sword", "blood_saw", "reaper_scythe", "him_sword")) {
            return Template.HEAVY_CLEAVE;
        }
        if (containsAny(path, "knife_stab", "desperado_knife", "backstab", "ninja_knife") || path.equals("knife")) {
            return Template.BLADE_AMBUSH;
        }
        if (containsAny(path, "bat_hit", "baton_kill", "dream_mace", "suika_rush", "hoan_meirin_attack") || path.equals("bat")) {
            return Template.BLUNT_CRUSH;
        }
        if (containsAny(path, "thunder_spear", "trident", "spear", "stalactite_impale")) {
            return Template.SPEAR_PIERCE;
        }
        if (containsAny(path, "throwing_knife", "throwing_axe", "shuriken", "needle", "paper_cut", "candle_snip")) {
            return Template.THROWING_EDGE;
        }
        if (containsAny(path, "stringer_blade", "angler_catch", "sealed_choke", "rope")) {
            return Template.ROPE_SNARE;
        }
        if (containsAny(path, "sniper_rifle")) {
            return Template.SNIPER_CROSSHAIR;
        }
        if (containsAny(path, "derringer", "desperado_gun", "zero_one_five")) {
            return Template.DERRINGER_POINTBLANK;
        }
        if (containsAny(path, "short_shotgun", "fright_gun", "firework_crossbow", "crossbow", "shotgun")) {
            return Template.SHOTGUN_BLAST;
        }
        if (containsAny(path, "revolver", "gun_shot", "roulette_devil_duel", "shot_innocent")) {
            return Template.REVOLVER_NOON;
        }
        if (containsAny(path, "tartaglia", "danmuku", "fire_arrow", "arrow", "bow")) {
            return Template.BOW_BARRAGE;
        }
        if (containsAny(path, "flamethrower", "arson", "ignited", "lighter", "fire_charge", "sealed_match")) {
            return Template.FLAME_INFERNO;
        }
        if (containsAny(path, "grenade", "bomb_death", "c4_explosion", "self_explosion", "firecracker")) {
            return Template.GRENADE_DETONATION;
        }
        if (containsAny(path, "poison", "infection", "radiation", "allergist")) {
            return Template.VENOM_CHALICE;
        }
        if (containsAny(path, "touch_incorrect", "hot_potato", "boulder_crush", "log_crush", "steel_coil_crush", "snowball_crush", "trap")) {
            return Template.TRAP_AMBUSH;
        }
        if (containsAny(path, "fell_out_of_train", "incinerator_pushed", "fall_damage", "drowned", "swim_in_lava", "frozen", "melt")) {
            return Template.TRAIN_ABYSS;
        }
        if (containsAny(path, "death_in_darkness", "wraith_assault", "ghost_parasite", "machenxu", "entity_303", "soul_link", "pumpkin_spirit", "pelican_eaten", "yuyuko_eaten", "ancient_bite", "blackout")) {
            return Template.DARKNESS_TERROR;
        }
        if (containsAny(path, "wizard_fireball", "him_meteor", "him_fireball", "laser_penetrate", "voodoo", "watcher_calm_kill", "grand_finish") || path.equals("star")) {
            return Template.ARCANE_STARFALL;
        }
        if (containsAny(path, "dictator_judgment", "sealed_lightning", "him_judgment", "god_command", "execute", "voted_out", "backfire")) {
            return Template.THUNDER_JUDGMENT;
        }
        if (containsAny(path, "code_death", "error_void", "error404", "farlands_rift", "entity_null", "amon_usurp", "void_domain", "puppeteer_body_death")) {
            return Template.VOID_ANOMALY;
        }
        if (containsAny(path, "armor")) {
            return Template.ARMOR_SHATTER;
        }
        if (containsAny(path, "psycho")) {
            return Template.PSYCHIC_MADNESS;
        }
        if (containsAny(path, "split_personality")) {
            return Template.AWAKEN_REVIVAL;
        }
        if (containsAny(path, "crowbar", "lockpick")) {
            return Template.BREACH_INFILTRATE;
        }
        return null;
    }

    public static ComicFeature selectFeature(SettlementSnapshot snapshot, String mvpHeldItemId) {
        if (snapshot == null) {
            return new ComicFeature(Template.EXPRESS_CHRONICLE, -1, null, List.of(), 0);
        }
        UUID mvp = snapshot.mvp();
        boolean killerMvp = snapshot.actors() != null && snapshot.actors().stream()
                .anyMatch(a -> a.id().equals(mvp) && a.killer());
        List<SettlementSnapshot.Event> events = snapshot.events() == null ? List.of() : snapshot.events();
        if (events.isEmpty()) {
            Template fallback = matchItemOrReason(itemPath(mvpHeldItemId));
            if (fallback == null) fallback = killerMvp ? Template.BLADE_AMBUSH : Template.EXPRESS_CHRONICLE;
            return new ComicFeature(fallback, -1, null, List.of(), fallback.styleBonus);
        }

        int bestIdx = 0;
        int bestScore = Integer.MIN_VALUE;
        Template bestTpl = Template.EXPRESS_CHRONICLE;
        List<ScoredBeat> scored = new ArrayList<>(events.size());
        int total = events.size();
        for (int i = 0; i < total; i++) {
            SettlementSnapshot.Event ev = events.get(i);
            Template tpl = matchTemplate(ev, killerMvp, mvpHeldItemId);
            int score = baseTypeScore(ev.type()) + tpl.styleBonus;
            if (mvp != null && mvp.equals(ev.source())) score += 35;
            else if (mvp != null && mvp.equals(ev.target())) score += 12;
            if (i >= (total * 3) / 4) score += 20;
            if (ev.item() != null && !ev.item().isBlank()) score += 6;
            scored.add(new ScoredBeat(i, tpl, ev, score));
            // 同分优先保留更靠后的高潮事件。
            if (score >= bestScore) {
                bestScore = score;
                bestIdx = i;
                bestTpl = tpl;
            }
        }

        List<Beat> beats = pickNarrativeBeats(scored, bestIdx);
        return new ComicFeature(bestTpl, bestIdx, events.get(bestIdx), beats, bestScore);
    }

    /** 计算高潮最帅一幅漫画格的展示强度（0..1），快节奏多事件局会在尾段保底定格。 */
    public static double climaxStrength(double time, int durationTicks, int eventTicks, int eventCount, int climaxEventIndex) {
        if (time < SettlementSnapshot.INTRO_TICKS || time >= durationTicks - 80) return 0;
        double strength = 0;
        if (climaxEventIndex >= 0 && climaxEventIndex < eventCount) {
            double start = SettlementSnapshot.INTRO_TICKS + (double) climaxEventIndex * eventTicks;
            double span = Math.max(eventTicks, 20);
            if (time >= start && time <= start + span + 6) {
                double in = SettlementPresentation.smooth((time - start) / 5);
                double out = 1 - SettlementPresentation.smooth((time - (start + span)) / 6);
                strength = Math.max(strength, in * out);
            }
        }
        boolean needsFreezeWindow = eventCount > 0 && (eventTicks < 22 || climaxEventIndex < 0);
        if (needsFreezeWindow && durationTicks - 116 >= SettlementSnapshot.INTRO_TICKS) {
            double fStart = durationTicks - 116;
            double fEnd = durationTicks - 82;
            if (time >= fStart && time <= fEnd) {
                double in = SettlementPresentation.smooth((time - fStart) / 6);
                double out = 1 - SettlementPresentation.smooth((time - (fEnd - 6)) / 6);
                strength = Math.max(strength, in * out);
            }
        }
        return strength;
    }

    private record ScoredBeat(int index, Template template, SettlementSnapshot.Event event, int score) { }

    private static List<Beat> pickNarrativeBeats(List<ScoredBeat> scored, int climaxIndex) {
        if (scored.isEmpty()) return List.of();
        List<ScoredBeat> candidates = new ArrayList<>();
        for (ScoredBeat b : scored) {
            if (b.index != climaxIndex && !"GAME_START".equals(b.event.type())) candidates.add(b);
        }
        candidates.sort(Comparator.comparingInt((ScoredBeat b) -> b.score).reversed()
                .thenComparingInt(b -> b.index));
        List<ScoredBeat> picked = new ArrayList<>(4);
        picked.add(scored.get(climaxIndex));
        for (ScoredBeat c : candidates) {
            if (picked.size() >= 4) break;
            if (picked.stream().noneMatch(p -> p.index == c.index)) picked.add(c);
        }
        picked.sort(Comparator.comparingInt(b -> b.index));
        List<Beat> result = new ArrayList<>(picked.size());
        for (ScoredBeat b : picked) result.add(new Beat(b.index, b.template, b.event, b.index == climaxIndex));
        return List.copyOf(result);
    }

    private static int baseTypeScore(String type) {
        if (type == null) return 10;
        return switch (type.toUpperCase(Locale.ROOT)) {
            case "PLAYER_KILL" -> 110;
            case "BOMB_DETONATE", "BOMB_DEFUSE" -> 96;
            case "PLAYER_REVIVAL" -> 92;
            case "PLAYER_POISONED", "SKILL_RELEASE", "GRENADE_THROWN" -> 86;
            case "CHANGE_ROLE", "TRAP_TRIGGERED", "ROPE_PULL" -> 80;
            case "ARMOR_BREAK", "BLACKOUT_START", "PSYCHO_STATE_CHANGE" -> 74;
            case "DOOR_PRY", "LOCKPICK_ATTEMPT", "DISGUISE" -> 62;
            case "ITEM_USED", "STORE_BUY" -> 50;
            case "TASK_COMPLETE" -> 44;
            case "GAME_END" -> 25;
            case "GAME_START" -> 10;
            default -> 30;
        };
    }

    static String itemPath(String id) {
        if (id == null || id.isBlank()) return "";
        int colon = id.indexOf(':');
        String p = colon >= 0 ? id.substring(colon + 1) : id;
        return p.toLowerCase(Locale.ROOT).trim();
    }

    private static boolean containsAny(String value, String... tokens) {
        for (String token : tokens) {
            if (value.contains(token)) return true;
        }
        return false;
    }
}
