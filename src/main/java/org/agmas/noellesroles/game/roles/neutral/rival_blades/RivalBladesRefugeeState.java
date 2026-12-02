package org.agmas.noellesroles.game.roles.neutral.rival_blades;

/**
 * 难民亡命徒期间「对立双刀」的临时旁观压制状态机；
 * 亡命徒失败后回到冒险模式与原位，不触发宿敌死亡结算。
 */
public final class RivalBladesRefugeeState {
    public enum Action { NONE, SUSPEND, RESUME }

    private boolean pending;
    private int returnGameType = 2;

    public boolean pending() {
        return pending;
    }

    public int returnGameType() {
        return returnGameType;
    }

    public Action update(boolean running, boolean refugeeActive, boolean alive, boolean spectator, int gameType) {
        if (!running) {
            reset();
            return Action.NONE;
        }
        if (refugeeActive) {
            if (spectator || (!alive && !pending)) {
                return Action.NONE;
            }
            if (!pending) {
                returnGameType = Math.clamp(gameType, 0, 2);
                pending = true;
            }
            return Action.SUSPEND;
        }
        if (!pending) {
            return Action.NONE;
        }
        pending = false;
        return spectator ? Action.RESUME : Action.NONE;
    }

    public void load(boolean pending, int gameType) {
        this.pending = pending;
        this.returnGameType = Math.clamp(gameType, 0, 2);
    }

    public void reset() {
        this.pending = false;
        this.returnGameType = 2;
    }
}
