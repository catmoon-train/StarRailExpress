package io.wifi.starrailexpress.content.vote.client;

/** 新春名册与画卷装裱共用的图集坐标。四角和轴头独立取样，不随面板长宽拉伸。 */
public enum InkMount {
    LEDGER(0, 0, 496, 792),
    VOTED(504, 0, 512, 76), FOCUS(504, 80, 512, 76), HOVER(504, 160, 512, 76),
    TOP_LEFT(504, 244, 88, 88), TOP_RIGHT(600, 244, 88, 88),
    BOTTOM_LEFT(696, 244, 88, 88), BOTTOM_RIGHT(792, 244, 88, 88),
    PLUM(904, 244, 64, 64), RULE(504, 344, 512, 32),
    LEFT_CAP(504, 396, 140, 64), RIGHT_CAP(652, 396, 140, 64), SEAL(800, 396, 216, 80),
    SILK(504, 488, 22, 300),
    LEFT_SPRIG(536, 496, 224, 52), RIGHT_SPRIG(776, 496, 224, 52),
    DIGITS(540, 576, 240, 40), UNIT(788, 576, 40, 40), STAMP(844, 576, 120, 40),
    ROD(0, 800, 1024, 40), HEM(0, 848, 1024, 32);

    public static final int WIDTH = 1024, HEIGHT = 888;
    public final int u, v, w, h;

    InkMount(int u, int v, int w, int h) {
        this.u = u;
        this.v = v;
        this.w = w;
        this.h = h;
    }
}
