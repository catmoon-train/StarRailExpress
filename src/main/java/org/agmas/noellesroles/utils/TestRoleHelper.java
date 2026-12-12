package org.agmas.noellesroles.utils;

import io.wifi.starrailexpress.api.SREAbstractInfoClass;
import io.wifi.starrailexpress.api.SRERole;
import org.jetbrains.annotations.Nullable;

/**
 * 「测试中职业」标记工具。
 *
 * <p><b>所有新加入的职业均应当使用此方法将其标记为测试中职业</b>：在职业类的构造器里写一句
 * {@code TestRoleHelper.markAsTestRole(this);} 即可。</p>
 *
 * <p>标记之后会自动获得两处表现：</p>
 * <ul>
 *   <li>挂上「测试中职业」标签（{@link #TEST_ROLE_FLAG}），U 键职业介绍页的分类筛选可以按它过滤，
 *       职业简介页的「标签」栏里也会列出它；</li>
 *   <li>U 键职业介绍页顶部（选中职业后显示职业名的那一行）的职业名左侧自动显示红色的「(测试中职业)」，
 *       鼠标悬停在它上面会显示提醒文案（翻译键 {@code screen.roleintroduce.test_role.tip}）。</li>
 * </ul>
 */
public final class TestRoleHelper {

    /**
     * 「测试中职业」标签名。
     *
     * <p>显示名走翻译键 {@code screen.roleintroduce.flag.test_role}。</p>
     */
    public static final String TEST_ROLE_FLAG = "test_role";

    private TestRoleHelper() {
    }

    /**
     * 把职业标记为「测试中职业」，并自动挂上对应标签。
     *
     * @param role 目标职业（为 {@code null} 时直接返回）
     * @return 传入的职业，方便链式写法
     */
    public static SRERole markAsTestRole(@Nullable SRERole role) {
        if (role == null) {
            return null;
        }
        role.addFlag(TEST_ROLE_FLAG);
        return role;
    }

    /**
     * 该对象是否为「测试中职业」。
     *
     * @param info 职业 / 修饰符等介绍页条目（为 {@code null} 时返回 {@code false}）
     * @return 是否带「测试中职业」标签
     */
    public static boolean isTestRole(@Nullable SREAbstractInfoClass info) {
        return info != null && info.getFlags().contains(TEST_ROLE_FLAG);
    }
}
