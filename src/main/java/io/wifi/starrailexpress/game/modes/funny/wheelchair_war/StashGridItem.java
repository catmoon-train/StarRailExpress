package io.wifi.starrailexpress.game.modes.funny.wheelchair_war;

/**
 * 战备网格中的单个物品条目，记录其物品标识、序列化组件、网格位置与 m*n 占格尺寸。
 */
public record StashGridItem(
        String entryId,
        String itemId,
        int count,
        String stackJson,
        int x,
        int y,
        int width,
        int height
) {
    public StashGridItem withPosition(int newX, int newY, int newWidth, int newHeight) {
        return new StashGridItem(entryId, itemId, count, stackJson, newX, newY, newWidth, newHeight);
    }
}
