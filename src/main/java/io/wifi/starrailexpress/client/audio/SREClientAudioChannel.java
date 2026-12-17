package io.wifi.starrailexpress.client.audio;

/**
 * 客户端额外音量分类通道。
 */
public enum SREClientAudioChannel {
    NONE,
    /** 统一时刻管理系统播放的时刻音乐。 */
    MOMENT_MUSIC,
    /** 歌手 / 唱片师放歌与牢大死亡音乐。 */
    ROLE_MUSIC,
    /** 唱片师商店售卖的音响物品播放的音乐。 */
    SPEAKER_MUSIC,
    /** 地图配置中配置的地图环境音。 */
    MAP_AMBIENT,
    /** 命令方块事件与万圣节事件背景音乐。 */
    EVENT_AMBIENT,
    /** 迪奥、教父等进入游戏时的开场音乐。 */
    OPENING_MUSIC
}
