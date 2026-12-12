package io.wifi.starrailexpress.game.modes.doors.killer;

import io.wifi.starrailexpress.api.NormalRole;
import io.wifi.starrailexpress.api.RoleTeam;
import io.wifi.starrailexpress.game.modes.doors.item.DoorItems;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * Door 模式特殊杀手基类：仅在 Door 模式生成，默认发放 4 件暗影导演工具。
 */
public class AbstractDoorKillerRole extends NormalRole {
    private final DoorKillerType killerType;

    public AbstractDoorKillerRole(ResourceLocation identifier, DoorKillerType killerType) {
        super(identifier, killerType.color, RoleTeam.KILLER, MoodType.NONE, Integer.MAX_VALUE, true);
        this.killerType = killerType;
        setPassiveIncome(false);
    }

    public DoorKillerType getKillerType() {
        return killerType;
    }

    @Override
    public List<ItemStack> getDefaultItems() {
        return List.of(
                new ItemStack(DoorItems.DOOR_DIRECTOR_BLACKOUT),
                new ItemStack(DoorItems.DOOR_DIRECTOR_LOCK),
                new ItemStack(DoorItems.DOOR_DIRECTOR_EVENT),
                new ItemStack(DoorItems.DOOR_DIRECTOR_MANIFEST)
        );
    }
}
