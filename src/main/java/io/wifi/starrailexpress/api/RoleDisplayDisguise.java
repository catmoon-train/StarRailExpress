package io.wifi.starrailexpress.api;

/**
 * 职业「展示替身」的统一取用入口（只用于选角界面的展示）。
 *
 * <p>
 * 个别职业到手时本身就以另一个职业的身份潜伏，例如迷航者：抽到迷航者的玩家开局先带着「迷途」修饰符
 * 以船长的身份潜伏，直到场上存活杀手不多于 2 人（或被普通船长误杀）才觉醒。这类职业在
 * 「职业轮选 / 单选职业轮选 / 志愿海选 / 志愿模式 / 各类轮抽与暗牌自选」等选角界面里，
 * 必须<b>完全按替身职业展示</b>——职业名、颜色、阵营、简介、悬停提示都取替身职业的，与普通船长无异，
 * 既不能出现自己的职业名，也不能退化成「随机 / 隐藏职业 / ???」。
 *
 * <p>
 * 替身关系由职业自己在定义处声明：{@link SRERole#setDisplayAliasRole(SRERole)}，例如
 * {@code ModRoles.NAVIGATOR.setDisplayAliasRole(ModRoles.CONDUCTOR)}。
 *
 * <p>
 * <b>本类只管展示</b>：职业池构成、杀手 / 平民 / 中立名额、互斥与绑定生成、阵营卡与自定义卡的目标判定、
 * 轮选调整阶段的职业取舍等逻辑，一律继续使用真实职业（迷航者照旧按杀手阵营走），
 * 不要把本类用进逻辑分支或回传给服务端的选角请求里。
 */
public final class RoleDisplayDisguise {

    private RoleDisplayDisguise() {
    }

    /** 该职业在选角界面上是否要按另一个职业展示。 */
    public static boolean isDisguised(SRERole role) {
        return role != null && role.getDisplayAliasRole() != null;
    }

    /**
     * 取该职业在选角界面上应当展示的职业。
     *
     * @param role 真实职业，可为 null
     * @return 展示用职业（声明了替身时返回替身职业，否则原样返回）
     */
    public static SRERole display(SRERole role) {
        if (role == null) {
            return null;
        }
        SRERole alias = role.getDisplayAliasRole();
        return alias != null ? alias : role;
    }
}
