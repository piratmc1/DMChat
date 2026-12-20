package com.date44.dMChat;

/**
 * Class statistics of one player. An empty profile is used when the player
 * has no class or SMClass is not installed.
 */
record SmClassProfile(
        String classId,
        String displayName,
        double health,
        double defense,
        double damage,
        double speed,
        double range,
        boolean ranged) {

    static final SmClassProfile EMPTY =
            new SmClassProfile("", "", 0.0, 0.0, 0.0, 0.0, 0.0, false);

    boolean hasClass() {
        return !classId.isEmpty();
    }
}
