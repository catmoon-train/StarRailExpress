package org.agmas.noellesroles.game.modes.echo.cards;
import io.wifi.utils.SreI18n;

import java.util.UUID;

/** 本人授权的最小投影；方向信号不携带玩家UUID或位置。 */
public record EchoSignalView(String kind,UUID target,int sector,long until) {
    public EchoSignalView {
        if(kind==null || kind.length()>32 || sector<0 || sector>7 || until<0) throw new IllegalArgumentException(SreI18n.tr("sre.auto.0c5916352a50"));
        if(directionOnly(kind) && target!=null) throw new IllegalArgumentException(SreI18n.tr("sre.auto.72a807785004"));
    }
    /** 方向信号只给扇区；中继信号也是方向-only，避免泄露中继者的队友身份。
     *  定身提示不作为信号下发，它由 {@code EchoRoleData} 的战斗快照携带。 */
    public static boolean directionOnly(String kind) { return "key_contract".equals(kind) || "salvage".equals(kind) || "cargo_pulse".equals(kind) || "key_pulse".equals(kind) || "fault_pulse".equals(kind) || "relay".equals(kind); }
}
