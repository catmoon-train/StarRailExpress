package org.agmas.noellesroles.wheelchair;

import net.minecraft.world.item.Item;
import org.agmas.noellesroles.init.ModItems;

/** 车架类型随整车物品、世界实体和装配界面传递，不依赖可编辑的挂点名称。 */
public enum ChairFrame {
    STANDARD, FOUR_WHEEL, BICYCLE;

    public static ChairFrame parse(String id) {
        return switch (id) {
            case "BICYCLE" -> BICYCLE;
            case "FOUR_WHEEL" -> FOUR_WHEEL;
            default -> STANDARD;
        };
    }

    public Item item() {
        return switch (this) {
            case STANDARD -> ModItems.MODULAR_CHAIR;
            case FOUR_WHEEL -> ModItems.FOUR_WHEEL_CHASSIS;
            case BICYCLE -> ModItems.BICYCLE_FRAME;
        };
    }

    ChairData.WheelchairAssembly template() {
        var catalog = ChairCatalog.INSTANCE;
        return switch (this) {
            case STANDARD -> catalog.chassis;
            case FOUR_WHEEL -> catalog.fourWheel;
            case BICYCLE -> catalog.bicycle;
        };
    }
}
