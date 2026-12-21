package io.wifi.starrailexpress.api;

import net.minecraft.resources.ResourceLocation;

import java.util.HashSet;
import java.util.Objects;
import java.util.Set;

/**
 * 注册职业的常驻玩家视距加成。仅扩大普通视野，不授予直觉、夜视或穿墙能力。
 * 在双端共用的初始化阶段调用一次，例如 {@code ExtendedPlayerSight.register(ModRoles.SWAST_ID)}。
 * 服务端按当前职业、全局视距配置和实际遮挡判定，不按职业实例或玩家永久授权。
 */
public final class ExtendedPlayerSight {
    private static final Set<ResourceLocation> ROLES = new HashSet<>();

    private ExtendedPlayerSight() {}

    public static void register(ResourceLocation roleId) {
        ROLES.add(Objects.requireNonNull(roleId, "roleId"));
    }

    /** 仅查询职业是否注册，不代替玩家状态和视线检查。 */
    public static boolean isRegistered(ResourceLocation roleId) {
        return ROLES.contains(roleId);
    }
}
