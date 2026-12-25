package io.wifi.starrailexpress.api;

import net.minecraft.SharedConstants;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link RoleDisplayDisguise} 对「展示替身」职业（迷航者 → 船长）的处理。
 *
 * <p>展示替身只在选角界面上生效：声明了替身的职业，取展示职业时一律返回替身职业，
 * 未声明替身的职业原样返回，逻辑侧拿到的仍是真实职业本身。
 *
 * <p>本测试只用内存里构造的假职业，不依赖服务端运行时与职业注册表。
 */
class RoleDisplayDisguiseTest {

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    /** 造一个测试用职业（不注册进全局职业表）。 */
    private static NormalRole role(String path, RoleTeam team) {
        return new NormalRole(ResourceLocation.fromNamespaceAndPath("sretestdisguise", path), 0xFFFFFF,
                team, SRERole.MoodType.REAL, 200, false);
    }

    @Test
    void declaredAliasIsUsedForDisplayOnly() {
        NormalRole navigator = role("navigator", RoleTeam.KILLER);
        NormalRole conductor = role("conductor", RoleTeam.CIVILIAN);
        navigator.setDisplayAliasRole(conductor);

        assertTrue(RoleDisplayDisguise.isDisguised(navigator));
        assertSame(conductor, RoleDisplayDisguise.display(navigator), "展示时应当完全取船长");
        // 逻辑判定仍用真实职业：杀手阵营不会被替身职业改写成平民
        assertTrue(navigator.isKillerTeam());

        // 没有声明替身的职业原样返回
        assertFalse(RoleDisplayDisguise.isDisguised(conductor));
        assertSame(conductor, RoleDisplayDisguise.display(conductor));
        assertNull(RoleDisplayDisguise.display(null));
    }

    @Test
    void selfAliasMeansNoDisguise() {
        NormalRole conductor = role("conductor_self", RoleTeam.CIVILIAN);
        conductor.setDisplayAliasRole(conductor);

        assertFalse(RoleDisplayDisguise.isDisguised(conductor));
        assertSame(conductor, RoleDisplayDisguise.display(conductor));
    }
}
