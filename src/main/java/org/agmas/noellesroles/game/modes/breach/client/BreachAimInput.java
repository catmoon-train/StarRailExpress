package org.agmas.noellesroles.game.modes.breach.client;

/** 合并原版单击回调和每刻使用键状态；快速单击不会丢，长按不会反复切换。 */
public final class BreachAimInput {
    private int weapon = -1;
    private boolean clicked, wasDown, requested;

    public void click() { clicked = true; }

    public boolean update(int id, boolean toggle, boolean down, boolean drawing) {
        if (weapon != id) {
            weapon = id;
            requested = false;
        }
        if (toggle) {
            if (!wasDown && (clicked || down)) requested = !requested;
        } else {
            requested = down;
        }
        clicked = false;
        wasDown = down;
        return requested && !drawing;
    }

    public void reset() {
        weapon = -1;
        clicked = wasDown = requested = false;
    }
}
