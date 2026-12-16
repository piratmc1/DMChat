package com.date44.dMChat;

import com.date44.mCore.MCore;

import java.sql.SQLException;

public final class ChatMuteManager {
    private static final String CREATE_TABLE_SQL =
            "CREATE TABLE IF NOT EXISTS dmchat_settings (key TEXT PRIMARY KEY, value TEXT NOT NULL)";
    private static final String SELECT_MUTE_SQL =
            "SELECT value FROM dmchat_settings WHERE key = ?";
    private static final String UPSERT_MUTE_SQL =
            "INSERT INTO dmchat_settings (key, value) VALUES (?, ?) "
                    + "ON CONFLICT(key) DO UPDATE SET value = excluded.value";
    private static final String MUTE_KEY = "chat_muted";

    private final MCore core;
    private volatile boolean muted;

    public ChatMuteManager(MCore core) throws SQLException {
        this.core = core;
        core.database().execute(CREATE_TABLE_SQL);
        this.muted = loadMuted();
    }

    public boolean isMuted() {
        return muted;
    }

    public void setMuted(boolean muted) throws SQLException {
        core.database().update(UPSERT_MUTE_SQL, statement -> {
            statement.setString(1, MUTE_KEY);
            statement.setString(2, Boolean.toString(muted));
        });
        this.muted = muted;
    }

    private boolean loadMuted() throws SQLException {
        boolean[] stored = {false};
        core.database().query(SELECT_MUTE_SQL, statement -> statement.setString(1, MUTE_KEY),
                results -> {
                    if (results.next()) {
                        stored[0] = Boolean.parseBoolean(results.getString("value"));
                    }
                });
        return stored[0];
    }
}
