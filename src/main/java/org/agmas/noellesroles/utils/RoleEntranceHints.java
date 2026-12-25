package org.agmas.noellesroles.utils;

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.customrole.CustomRoleData;
import io.wifi.starrailexpress.customrole.CustomRoleLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role.bouns.BounsRoles;
import org.jetbrains.annotations.Nullable;
import pro.fazeclan.river.stupid_express.constants.SERoles;

import java.util.List;
import java.util.Set;
import java.util.function.Supplier;

/**
 * 职业「出场提示」登记表。
 *
 * <p>「出场提示」指游戏开始时向全场广播的那一句提示文本（例如布谷鸟的「远处传来布谷鸟声」）。
 * 本类是这些提示的<b>唯一来源</b>，两处都从这里读取：</p>
 * <ul>
 * <li>开局广播：{@code NRGameStateEvents#registerOnGameTrueStarted} 按本表顺序逐条播报；</li>
 * <li>U 键职业介绍页：由 {@link #introHint(SRERole)} 自动生成「出场提示」分类，无需在语言文件里
 * 为每个职业手写文案。</li>
 * </ul>
 *
 * <p>自定义职业（{@code customrole:*}）的出场提示来自其配置项 {@link CustomRoleData#entranceHint}，
 * 同样会被自动展示在介绍页中。</p>
 */
public final class RoleEntranceHints {

    /** 介绍页里出场提示文本的上括号 / 下括号。 */
    public static final String WRAP_OPEN = "「";
    public static final String WRAP_CLOSE = "」";

    /**
     * 一条出场提示规则。
     *
     * @param role    触发本条提示的职业
     * @param partner 需要与 {@code role} 同时在场才触发的第二个职业；单职业提示为 {@code null}
     * @param langKey 出场提示文本的翻译键
     * @param color   广播时使用的颜色
     */
    public record Rule(Supplier<SRERole> role, @Nullable Supplier<SRERole> partner, String langKey,
            ChatFormatting color) {

        /** 本条提示是否触发：所有涉及职业都在场（双职业提示要求两者同时在场）。 */
        public boolean isTriggeredBy(Set<ResourceLocation> presentRoleIds) {
            SRERole main = role.get();
            if (main == null || !presentRoleIds.contains(main.identifier())) {
                return false;
            }
            if (partner == null) {
                return true;
            }
            SRERole other = partner.get();
            return other != null && presentRoleIds.contains(other.identifier());
        }

        /** 该职业的介绍页是否应展示本条提示的文本。 */
        public boolean belongsTo(@Nullable SRERole target) {
            if (target == null || target.identifier() == null) {
                return false;
            }
            SRERole main = role.get();
            if (main != null && target.identifier().equals(main.identifier())) {
                return true;
            }
            SRERole other = partner == null ? null : partner.get();
            return other != null && target.identifier().equals(other.identifier());
        }
    }

    /**
     * 内置职业的出场提示，顺序即开局广播顺序。
     *
     * <p>新增带出场提示的职业时，只在本表补一条即可：开局广播与 U 键介绍页会一起生效。</p>
     */
    private static final List<Rule> BUILT_IN = List.of(
            new Rule(() -> ModRoles.RECORDER, null,
                    "message.noellesroles.recorder.entry", ChatFormatting.YELLOW),
            new Rule(() -> BounsRoles.BEE_QUEEN, null,
                    "message.noellesroles.bee.entry", ChatFormatting.YELLOW),
            new Rule(() -> BounsRoles.LICENSED_VILLAIN, null,
                    "message.noellesroles.licensed_villain.entry", ChatFormatting.YELLOW),
            new Rule(() -> ModRoles.CANDLE_BEARER, null,
                    "message.noellesroles.candlebearer.entry", ChatFormatting.YELLOW),
            new Rule(() -> ModRoles.RAVEN, null,
                    "message.noellesroles.raven.entry", ChatFormatting.YELLOW),
            new Rule(() -> ModRoles.NATURE_SPIRIT, null,
                    "message.noellesroles.nature_spirit.entry", ChatFormatting.RED),
            new Rule(() -> ModRoles.RIVAL_BLADES, null,
                    "message.noellesroles.rival_blades.entry", ChatFormatting.YELLOW),
            new Rule(() -> SERoles.ARSONIST, null,
                    "message.noellesroles.arsonist.entry", ChatFormatting.YELLOW),
            new Rule(() -> ModRoles.CUCKOO, null,
                    "message.noellesroles.cuckoo.entry", ChatFormatting.YELLOW),
            new Rule(() -> ModRoles.DIRECTOR, null,
                    "message.noellesroles.director.entry", ChatFormatting.YELLOW),
            // 无我 + 无妄同时在场才播报
            new Rule(() -> ModRoles.ANATMAN, () -> ModRoles.ASATYA,
                    "message.noellesroles.anatman_asatya.entry", ChatFormatting.YELLOW),
            new Rule(() -> ModRoles.EAGLE, null,
                    "message.noellesroles.eagle.entry", ChatFormatting.YELLOW),
            new Rule(() -> ModRoles.DAYWALKER, null,
                    "message.noellesroles.daywalker.entry", ChatFormatting.YELLOW),
            new Rule(() -> ModRoles.PELICAN, null,
                    "message.noellesroles.pelican.entry", ChatFormatting.YELLOW),
            new Rule(() -> ModRoles.DICTATOR, null,
                    "message.noellesroles.dictator.entry", ChatFormatting.AQUA),
            new Rule(() -> ModRoles.LEADER, null,
                    "message.noellesroles.leader.entry", ChatFormatting.YELLOW),
            // 年兽：开局发放鞭炮时播报（文案与发放逻辑共用同一翻译键）
            new Rule(() -> ModRoles.NIAN_SHOU, null,
                    "message.noellesroles.nianshou.firecrackers_distributed", ChatFormatting.GOLD));

    private RoleEntranceHints() {
    }

    /** 内置职业出场提示规则（开局广播按此顺序播报）。 */
    public static List<Rule> builtInRules() {
        return BUILT_IN;
    }

    /** 内置职业的出场提示翻译键；该职业没有出场提示时返回 {@code null}。 */
    @Nullable
    public static String builtInLangKey(@Nullable SRERole role) {
        if (role == null) {
            return null;
        }
        for (Rule rule : BUILT_IN) {
            if (rule.belongsTo(role)) {
                return rule.langKey();
            }
        }
        return null;
    }

    /**
     * 自定义职业在配置里填写的出场提示原文；非自定义职业或留空时返回 {@code null}。
     */
    @Nullable
    public static String customHintText(@Nullable SRERole role) {
        if (role == null || role.identifier() == null
                || !"customrole".equals(role.identifier().getNamespace())) {
            return null;
        }
        CustomRoleData data = CustomRoleLoader.getCustomRoleData(role.identifier().getPath());
        if (data == null || data.entranceHint == null || data.entranceHint.isBlank()) {
            return null;
        }
        return data.entranceHint;
    }

    /**
     * U 键职业介绍页展示用的出场提示：文本已用上括号 / 下括号包好。
     *
     * <p>内置职业直接引用对应的翻译键，自定义职业展示其配置的提示原文；
     * 该职业没有出场提示时返回 {@code null}（介绍页就不会生成「出场提示」分类）。</p>
     */
    @Nullable
    public static Component introHint(@Nullable SRERole role) {
        if (role == null) {
            return null;
        }
        String langKey = builtInLangKey(role);
        Component body;
        if (langKey != null) {
            body = Component.translatable(langKey);
        } else {
            String customText = customHintText(role);
            if (customText == null) {
                return null;
            }
            body = Component.literal(customText);
        }
        return Component.literal(WRAP_OPEN).append(body).append(Component.literal(WRAP_CLOSE));
    }
}
