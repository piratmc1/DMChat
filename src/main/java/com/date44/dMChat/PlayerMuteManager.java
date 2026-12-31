package com.date44.dMChat;

import com.date44.mCore.MCore;

import java.sql.SQLException;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class PlayerMuteManager {
    private static final String CREATE_TABLE_SQL =
            "CREATE TABLE IF NOT EXISTS dmchat_mutes ("
                    + "player_uuid TEXT PRIMARY KEY, "
                    + "player_name TEXT NOT NULL, "
                    + "expires_at INTEGER NOT NULL, "
                    + "reason TEXT NOT NULL, "
                    + "muted_by TEXT NOT NULL, "
                    + "created_at INTEGER NOT NULL)";
    private static final String SELECT_ALL_SQL =
            "SELECT player_uuid, player_name, expires_at, reason, muted_by FROM dmchat_mutes";
    private static final String UPSERT_MUTE_SQL =
            "INSERT INTO dmchat_mutes "
                    + "(player_uuid, player_name, expires_at, reason, muted_by, created_at) "
                    + "VALUES (?, ?, ?, ?, ?, ?) "
                    + "ON CONFLICT(player_uuid) DO UPDATE SET "
                    + "player_name = excluded.player_name, "
                    + "expires_at = excluded.expires_at, "
                    + "reason = excluded.reason, "
                    + "muted_by = excluded.muted_by, "
                    + "created_at = excluded.created_at";
    private static final String DELETE_MUTE_SQL =
            "DELETE FROM dmchat_mutes WHERE player_uuid = ?";
    private static final long SECONDS_PER_MINUTE = 60L;
    private static final long SECONDS_PER_HOUR = 60L * SECONDS_PER_MINUTE;
    private static final long SECONDS_PER_DAY = 24L * SECONDS_PER_HOUR;

    private final MCore core;
    private final ConcurrentHashMap<UUID, MuteEntry> mutes = new ConcurrentHashMap<>();

    public PlayerMuteManager(MCore core) throws SQLException {
        this.core = core;
        core.database().execute(CREATE_TABLE_SQL);
        loadAll();
    }

    public MuteEntry getMute(UUID playerId) {
        MuteEntry entry = mutes.get(playerId);
        if (entry == null) {
            return null;
        }
        if (entry.isExpired(System.currentTimeMillis())) {
            mutes.remove(playerId, entry);
            deleteFromDatabase(playerId);
            return null;
        }
        return entry;
    }

    public boolean isMuted(UUID playerId) {
        return getMute(playerId) != null;
    }

    public int activeCount() {
        long now = System.currentTimeMillis();
        int count = 0;
        for (MuteEntry entry : mutes.values()) {
            if (!entry.isExpired(now)) {
                count++;
            }
        }
        return count;
    }

    public void mute(
            UUID playerId,
            String playerName,
            long expiresAt,
            String reason,
            String mutedBy) throws SQLException {
        long createdAt = System.currentTimeMillis();
        core.database().update(UPSERT_MUTE_SQL, statement -> {
            statement.setString(1, playerId.toString());
            statement.setString(2, playerName);
            statement.setLong(3, expiresAt);
            statement.setString(4, reason);
            statement.setString(5, mutedBy);
            statement.setLong(6, createdAt);
        });
        mutes.put(playerId, new MuteEntry(playerName, expiresAt, reason, mutedBy));
    }

    public boolean unmute(UUID playerId) throws SQLException {
        int removed = core.database().update(
                DELETE_MUTE_SQL, statement -> statement.setString(1, playerId.toString()));
        mutes.remove(playerId);
        return removed > 0;
    }

    private void loadAll() throws SQLException {
        long now = System.currentTimeMillis();
        core.database().query(SELECT_ALL_SQL, statement -> { }, results -> {
            while (results.next()) {
                UUID playerId;
                try {
                    playerId = UUID.fromString(results.getString("player_uuid"));
                } catch (IllegalArgumentException exception) {
                    continue;
                }
                long expiresAt = results.getLong("expires_at");
                if (expiresAt > 0 && expiresAt <= now) {
                    deleteFromDatabase(playerId);
                    continue;
                }
                mutes.put(playerId, new MuteEntry(
                        results.getString("player_name"),
                        expiresAt,
                        results.getString("reason"),
                        results.getString("muted_by")));
            }
        });
    }

    private void deleteFromDatabase(UUID playerId) {
        try {
            core.database().update(
                    DELETE_MUTE_SQL, statement -> statement.setString(1, playerId.toString()));
        } catch (SQLException ignored) {
            // The in-memory entry is already gone; stale rows are cleaned up on next startup.
        }
    }

    public static String formatDuration(long millis) {
        if (millis <= 0) {
            return "permanent";
        }
        long seconds = Math.max(1, millis / 1000);
        long days = seconds / SECONDS_PER_DAY;
        seconds %= SECONDS_PER_DAY;
        long hours = seconds / SECONDS_PER_HOUR;
        seconds %= SECONDS_PER_HOUR;
        long minutes = seconds / SECONDS_PER_MINUTE;
        seconds %= SECONDS_PER_MINUTE;

        StringBuilder builder = new StringBuilder();
        if (days > 0) {
            builder.append(days).append('d');
        }
        if (hours > 0) {
            builder.append(hours).append('h');
        }
        if (minutes > 0) {
            builder.append(minutes).append('m');
        }
        if (seconds > 0 && days == 0 && hours == 0) {
            builder.append(seconds).append('s');
        }
        return builder.toString();
    }

    public static final class MuteEntry {
        private final String playerName;
        private final long expiresAt;
        private final String reason;
        private final String mutedBy;

        public MuteEntry(String playerName, long expiresAt, String reason, String mutedBy) {
            this.playerName = playerName;
            this.expiresAt = expiresAt;
            this.reason = reason;
            this.mutedBy = mutedBy;
        }

        public String playerName() {
            return playerName;
        }

        public long expiresAt() {
            return expiresAt;
        }

        public boolean isPermanent() {
            return expiresAt <= 0;
        }

        public boolean isExpired(long now) {
            return !isPermanent() && now >= expiresAt;
        }

        public long remainingMillis(long now) {
            return isPermanent() ? 0 : Math.max(0, expiresAt - now);
        }

        public String reason() {
            return reason;
        }

        public String mutedBy() {
            return mutedBy;
        }
    }
}
