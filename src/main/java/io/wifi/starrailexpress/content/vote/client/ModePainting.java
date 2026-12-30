package io.wifi.starrailexpress.content.vote.client;

import java.util.Set;

/** 画卷按玩法标识绑定，不按票数、行号或翻译文本绑定。 */
final class ModePainting {
    static final String DEFAULT = "journey";
    static final Set<String> NAMES = Set.of("murder", "biohazard", "evil_war", "role_rotation", "unlimited_xiaonao",
            "volunteer", "volunteer_open_select", "role_pick", "class_change", "mob_riot", "tnt_tag", "hide_and_seek",
            "lovers", "echo_freight", "thief_mode", "ant_war", "sniper_war", "devil_roulette", "tradition", "discovery",
            "goose_duck", "chair_wheel_race", "refugee", "refugee_lover", "three_way_war", "loose_ends", "fourth_room",
            "gambler", "debug", "dark_role_mode", "dark_role_rotation", "role_rotation_single_select", "ban_pick_draft",
            "pass_the_pack", "white_elephant_draft", "blind_auction_draft", "dual_pocket", "risky_reroll_rotation",
            "wheelchair_war", "three_random", "five_random", "door_mode", "breach", "rival_blades_tournament",
            "training", "nianshou", DEFAULT);

    private ModePainting() {}

    static String forMode(String resultId) {
        String path = VoteModePresentation.path(resultId);
        return switch (path) {
            case "lover" -> "lovers";
            case "dark_role_pick" -> "dark_role_mode";
            default -> NAMES.contains(path) ? path : DEFAULT;
        };
    }

    /** 名册沿用服务端顺序。投票后锁定已投选项，直到改投。 */
    static int displayed(int size, int selected, int focus, int hovered) {
        if (size == 0) return -1;
        if (selected >= 0 && selected < size) return selected;
        return hovered >= 0 && hovered < size ? hovered : Math.clamp(focus, 0, size - 1);
    }
}
