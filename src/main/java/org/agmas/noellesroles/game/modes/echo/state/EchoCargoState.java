package org.agmas.noellesroles.game.modes.echo.state;
import io.wifi.utils.SreI18n;

import java.util.*;

/** 会话持有的货槽；清除或替换职业投影不能删除资源归属。 */
public final class EchoCargoState {
    private final List<UUID> items=new ArrayList<>();
    public List<UUID> items() { return List.copyOf(items); }
    public void add(UUID instance,int capacity) {
        Objects.requireNonNull(instance);
        if(items.size()>=capacity || items.contains(instance)) throw new IllegalStateException(SreI18n.tr("sre.auto.8deb82ee1da2"));
        items.add(instance);
    }
    public void remove(UUID instance) {
        if(!items.remove(instance)) throw new IllegalStateException(SreI18n.tr("sre.auto.2c8eaa51f0d9"));
    }
}
