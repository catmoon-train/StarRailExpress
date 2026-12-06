package org.agmas.noellesroles.wheelchair.client;

import net.minecraft.world.item.*;
import org.agmas.noellesroles.mixin.ChairCreativeTabAccessor;

/** Implemented only by the creative picker's catalog slots. */
public interface CreativeModuleSlot {
    static boolean isCatalogTab() {
        var type=ChairCreativeTabAccessor.chairSelectedTab().getType();
        return type==CreativeModeTab.Type.CATEGORY || type==CreativeModeTab.Type.SEARCH;
    }
}
