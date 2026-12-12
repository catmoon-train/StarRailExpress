package io.wifi.starrailexpress.game.modes.doors.killer;

/**
 * 8 个 Door 模式特殊杀手原型。
 */
public enum DoorKillerType {
    RUSH("door_rush", 0xFF8888AA, 40, 140, 50, 440),
    SEEK("door_seek", 0xFFCC2222, 40, 240, 50, 480),
    FIGURE("door_figure", 0xFF993311, 45, 280, 50, 500),
    SCREECH("door_screech", 0xFF442266, 35, 160, 20, 340),
    EYES("door_eyes", 0xFF8833FF, 40, 180, 30, 380),
    DUPE("door_dupe", 0xFFAA4444, 45, 200, 40, 420),
    HALT("door_halt", 0xFF3399FF, 40, 240, 40, 440),
    HIDE("door_hide", 0xFFAA2244, 40, 200, 40, 420);

    public final String path;
    public final int color;
    public final int eventCost;
    public final int manifestDurationTicks;
    public final int warningTicks;
    public final int manifestCooldownTicks;

    DoorKillerType(String path, int color, int eventCost, int manifestDurationTicks,
                   int warningTicks, int manifestCooldownTicks) {
        this.path = path;
        this.color = color;
        this.eventCost = eventCost;
        this.manifestDurationTicks = manifestDurationTicks;
        this.warningTicks = warningTicks;
        this.manifestCooldownTicks = manifestCooldownTicks;
    }
}
