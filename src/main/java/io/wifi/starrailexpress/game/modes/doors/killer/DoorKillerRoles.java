package io.wifi.starrailexpress.game.modes.doors.killer;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;

import java.util.List;

/**
 * 8 个 Door 模式特殊杀手职业注册表。
 */
public final class DoorKillerRoles {
    public static final AbstractDoorKillerRole DOOR_RUSH = register(DoorKillerType.RUSH);
    public static final AbstractDoorKillerRole DOOR_SEEK = register(DoorKillerType.SEEK);
    public static final AbstractDoorKillerRole DOOR_FIGURE = register(DoorKillerType.FIGURE);
    public static final AbstractDoorKillerRole DOOR_SCREECH = register(DoorKillerType.SCREECH);
    public static final AbstractDoorKillerRole DOOR_EYES = register(DoorKillerType.EYES);
    public static final AbstractDoorKillerRole DOOR_DUPE = register(DoorKillerType.DUPE);
    public static final AbstractDoorKillerRole DOOR_HALT = register(DoorKillerType.HALT);
    public static final AbstractDoorKillerRole DOOR_HIDE = register(DoorKillerType.HIDE);

    public static final List<AbstractDoorKillerRole> ALL_DOOR_KILLERS = List.of(
            DOOR_RUSH,
            DOOR_SEEK,
            DOOR_FIGURE,
            DOOR_SCREECH,
            DOOR_EYES,
            DOOR_DUPE,
            DOOR_HALT,
            DOOR_HIDE
    );

    private DoorKillerRoles() {
    }

    private static AbstractDoorKillerRole register(DoorKillerType type) {
        AbstractDoorKillerRole role = new AbstractDoorKillerRole(SRE.canyueId(type.path), type);
        TMMRoles.registerRole(role, "inner.other_gamemode");
        role.setOtherModeRole(true)
                .setCanBeRandomedByOtherRoles(false)
                .setDefaultMax(0)
                .setCanSeeCoin(true)
                .setCanUseInstinctAndNightVision(true)
                .setCanAutoAddMoney(false)
                .setExclusiveModes("door_mode");
        return role;
    }

    public static void init() {
        // 触发静态字段注册
    }

    public static boolean isDoorKiller(SRERole role) {
        return role instanceof AbstractDoorKillerRole;
    }
}
