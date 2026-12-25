package org.agmas.noellesroles.game.motion;

/** 仅传表现类型，不传职业、技能、目标和位置。协议编号按顺序追加，禁止重排。 */
public enum Gesture {
    SHOUT, FLYING_KICK, FRONT_KICK, DASH, LEAP, DODGE, SPRINT, SLASH, SLAM, STUN,
    GUARD, BRACE, SHOVE, PULL, THROW, GRAB, DEVOUR, PLANT, BUILD, BREW, OFFER,
    MARK, SCAN, SIGNAL, CHANT, SING, BELL, VEIL, WARP, RISE, TRANSFORM, SUMMON,
    LIGHTNING, STOP_TIME, CURSE, WARD, HEAL, WAVE, PULSE, STRING, ROAR, AIM;

    private static final Gesture[] VALUES = values();

    public static Gesture decode(int id) {
        return id >= 0 && id < VALUES.length ? VALUES[id] : null;
    }
}
