package org.agmas.noellesroles.wheelchair;

/** Maps the incoming steering command onto one output branch of an axle. */
enum AxleTransmission {
    RIGID {
        @Override float output(float incoming, double localX) { return incoming; }
    },
    DIFFERENTIAL {
        @Override float output(float incoming, double localX) { return (float)Math.signum(localX); }
    };

    abstract float output(float incoming, double localX);

    static AxleTransmission forBehavior(String behavior) {
        return "differential_bearing".equals(behavior) ? DIFFERENTIAL : RIGID;
    }
}
