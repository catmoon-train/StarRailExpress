package org.agmas.noellesroles.game.roles.neutral.director;

/**
 * 鸭子接口：标记由导演放置的 Exposure 相机架及其暴露状态。
 */
public interface SreDirectorCameraStand {
    boolean sre$isDirectorCameraStand();

    void sre$setDirectorCameraStand(boolean value);

    boolean sre$isDirectorCameraRevealed();

    void sre$setDirectorCameraRevealed(boolean value);
}
