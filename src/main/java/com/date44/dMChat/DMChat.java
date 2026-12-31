package com.date44.dMChat;

import com.date44.mCore.Localization;
import com.date44.mCore.MCore;
import com.date44.mCore.Metrics;
import com.date44.mCore.PluginMessages;
import com.date44.mCore.Reputation;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.jspecify.annotations.NonNull;

import java.sql.SQLException;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class DMChat extends JavaPlugin {
    private static final String ADMIN_PERMISSION = "dmchat.admin";
    private static final String MUTE_PERMISSION = "dmchat.mute";
    private static final String MUTE_BYPASS_PERMISSION = "dmchat.mute.bypass";
    private static final String MENU_PERMISSION = "dmchat.menu";
    private static final String RELOAD_SUBCOMMAND = "reload";
    private static final String TOKEN_PLACEHOLDER = "YOUR_BOT_TOKEN_HERE";
    private static final String CHANNEL_ID_PATTERN = "\\d{17,20}";
    private static final Pattern DURATION_PATTERN = Pattern.compile("(?i)^(\\d+)([smhd])$");
    private static final long SECOND_MILLIS = 1000L;
    private static final long MINUTE_MILLIS = 60L * SECOND_MILLIS;
    private static final long HOUR_MILLIS = 60L * MINUTE_MILLIS;
    private static final long DAY_MILLIS = 24L * HOUR_MILLIS;

    private MCore core;
    private PluginMessages messages;
    private PlayerMuteManager muteManager;
    private DiscordBridge discordBridge;
    private ChannelTopicUpdater channelTopic;
    private TabMenu tabMenu;
    private PlayerMenu playerMenu;
    private QuestJournalProvider questJournalProvider;

    @Override
    public void onEnable() {
        if (!(getServer().getPluginManager().getPlugin("MCore") instanceof MCore mCore)) {
            getLogger().severe("MCore is required for DMChat.");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        core = mCore;
        messages = core.localization().forPlugin("dmchat");
        core.permissions().register(
                this,
                ADMIN_PERMISSION,
                MUTE_PERMISSION,
                MUTE_BYPASS_PERMISSION,
                MENU_PERMISSION);
        try {
            muteManager = new PlayerMuteManager(core);
        } catch (SQLException exception) {
            core.metrics().increment(this, "errors.storage");
            getLogger().severe("Could not initialize MCore storage: " + exception.getMessage());
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        saveDefaultConfig();
        tabMenu = new TabMenu(this);
        getServer().getPluginManager().registerEvents(tabMenu, this);
        tabMenu.reload();
        questJournalProvider = createQuestJournalProvider();
        playerMenu = new PlayerMenu(this, createClassProfiles(), questJournalProvider);
        getServer().getPluginManager().registerEvents(playerMenu, this);
        getServer().getPluginManager().registerEvents(new ChatListener(this), this);
        getServer().getPluginManager().registerEvents(new ConnectionListener(this), this);
        startDiscordBridge();
        channelTopic = new ChannelTopicUpdater(this);
        channelTopic.reload();
        registerMetricsGauges();
    }

    private void registerMetricsGauges() {
        core.metrics().clearGauges(this);
        core.metrics().registerGauge(
                this,
                "mutes.active",
                () -> muteManager == null ? 0 : muteManager.activeCount());
        core.metrics().registerGauge(
                this,
                "discord.connected",
                () -> discordBridge != null && discordBridge.isConnected() ? 1 : 0);
    }

    @Override
    public void onDisable() {
        if (playerMenu != null) {
            playerMenu.closeAll();
            playerMenu = null;
        }
        questJournalProvider = null;
        if (tabMenu != null) {
            tabMenu.stop();
            tabMenu = null;
        }
        if (channelTopic != null) {
            channelTopic.stop();
            channelTopic = null;
        }
        stopDiscordBridge();
        if (core != null) {
            core.metrics().clear(this);
        }
        core = null;
    }

    private ClassProfileProvider createClassProfiles() {
        if (getServer().getPluginManager().isPluginEnabled("SMClass")) {
            return SmClassProfileProvider.create();
        }
        return player -> SmClassProfile.EMPTY;
    }

    private QuestJournalProvider createQuestJournalProvider() {
        if (!getServer().getPluginManager().isPluginEnabled("QDnpc")) {
            return player -> List.of();
        }
        try {
            return QDnpcQuestJournalProvider.create(core);
        } catch (LinkageError error) {
            count("errors.quest_api");
            getLogger().warning("QDnpc quest journal API is not compatible: " + error.getMessage());
            return player -> List.of();
        }
    }

    @Override
    public boolean onCommand(
            @NonNull CommandSender sender,
            @NonNull Command command,
            @NonNull String label,
            @NonNull String @NonNull [] args) {
        return switch (command.getName().toLowerCase(Locale.ROOT)) {
            case "dmchat" -> handleAdminCommand(sender, args);
            case "mute" -> handleMuteCommand(sender, args);
            case "unmute" -> handleUnmuteCommand(sender, args);
            case "menu" -> handleMenuCommand(sender, args, label);
            default -> false;
        };
    }

    private boolean handleAdminCommand(CommandSender sender, String[] args) {
        if (!sender.hasPermission(ADMIN_PERMISSION)) {
            messages.send(sender, "no-permission");
            return true;
        }

        if (args.length != 1 || !args[0].equalsIgnoreCase(RELOAD_SUBCOMMAND)) {
            messages.send(sender, "usage");
            return true;
        }

        reloadConfig();
        restartDiscordBridge();
        if (channelTopic != null) {
            channelTopic.reload();
        }
        if (tabMenu != null) {
            tabMenu.reload();
        }
        if (playerMenu != null) {
            playerMenu.closeAll();
        }
        messages.send(sender, "reloaded");
        return true;
    }

    private boolean handleMenuCommand(CommandSender sender, String[] args, String label) {
        if (!(sender instanceof Player player)) {
            messages.send(sender, "player-only");
            return true;
        }
        if (!player.hasPermission(MENU_PERMISSION)) {
            messages.send(player, "no-permission");
            return true;
        }
        if (!getConfig().getBoolean("menu.enabled", true)) {
            messages.send(player, "menu-disabled");
            return true;
        }
        if (label.equalsIgnoreCase("compass")) {
            giveMenuCompass(player);
            return true;
        }
        if (args.length > 1) {
            messages.send(player, "menu-usage");
            return true;
        }
        String subcommand = args.length == 0 ? "open" : args[0].toLowerCase(Locale.ROOT);
        switch (subcommand) {
            case "open" -> {
                if (!playerMenu.hasCompass(player)) {
                    giveMenuCompass(player);
                }
                playerMenu.openMain(player);
            }
            case "give" -> giveMenuCompass(player);
            default -> messages.send(player, "menu-usage");
        }
        return true;
    }

    private void giveMenuCompass(Player player) {
        if (playerMenu == null) {
            return;
        }
        switch (playerMenu.giveCompass(player)) {
            case GIVEN -> messages.send(player, "menu-compass-given");
            case DROPPED -> messages.send(player, "menu-compass-dropped");
            case ALREADY_PRESENT -> messages.send(player, "menu-compass-already");
        }
    }

    private boolean handleMuteCommand(CommandSender sender, String[] args) {
        if (!hasMutePermission(sender)) {
            return true;
        }
        if (muteManager == null) {
            messages.send(sender, "storage-unavailable");
            return true;
        }
        if (args.length < 1) {
            messages.send(sender, "mute-usage");
            return true;
        }

        TargetPlayer target = resolveTarget(args[0]);
        if (target == null) {
            messages.send(sender, "player-not-found", "%player%", args[0]);
            return true;
        }

        MuteRequest request = parseMuteRequest(sender, args);
        if (request == null) {
            return true;
        }

        long expiresAt = request.durationMillis() > 0
                ? System.currentTimeMillis() + request.durationMillis()
                : 0;
        try {
            muteManager.mute(
                    target.playerId(),
                    target.name(),
                    expiresAt,
                    request.reason(),
                    sender.getName());
        } catch (SQLException exception) {
            count("errors.storage");
            getLogger().log(Level.SEVERE, "Could not save player mute.", exception);
            messages.send(sender, "mute-save-failed");
            return true;
        }
        count("mutes.created");

        if (request.durationMillis() > 0) {
            messages.send(
                    sender,
                    "muted-temporary",
                    "%player%", target.name(),
                    "%duration%", PlayerMuteManager.formatDuration(request.durationMillis()),
                    "%reason%", request.reason());
        } else {
            messages.send(
                    sender,
                    "muted-permanent",
                    "%player%", target.name(),
                    "%reason%", request.reason());
        }
        if (target.onlinePlayer() != null) {
            sendMuteNotice(target.onlinePlayer());
        }
        return true;
    }

    private MuteRequest parseMuteRequest(CommandSender sender, String[] args) {
        long durationMillis = 0;
        int reasonStartIndex = 1;
        if (args.length >= 2) {
            String durationToken = args[1];
            if (durationToken.equalsIgnoreCase("perm")
                    || durationToken.equalsIgnoreCase("permanent")) {
                reasonStartIndex = 2;
            } else if (DURATION_PATTERN.matcher(durationToken).matches()) {
                durationMillis = parseDuration(durationToken);
                if (durationMillis <= 0) {
                    messages.send(sender, "invalid-duration");
                    return null;
                }
                reasonStartIndex = 2;
            }
        }
        return new MuteRequest(durationMillis, joinReason(sender, args, reasonStartIndex));
    }

    private boolean handleUnmuteCommand(CommandSender sender, String[] args) {
        if (!hasMutePermission(sender)) {
            return true;
        }
        if (muteManager == null) {
            messages.send(sender, "storage-unavailable");
            return true;
        }
        if (args.length != 1) {
            messages.send(sender, "unmute-usage");
            return true;
        }

        TargetPlayer target = resolveTarget(args[0]);
        if (target == null) {
            messages.send(sender, "player-not-found", "%player%", args[0]);
            return true;
        }

        boolean removed;
        try {
            removed = muteManager.unmute(target.playerId());
        } catch (SQLException exception) {
            count("errors.storage");
            getLogger().log(Level.SEVERE, "Could not remove player mute.", exception);
            messages.send(sender, "unmute-save-failed");
            return true;
        }

        if (!removed) {
            messages.send(sender, "not-muted", "%player%", target.name());
            return true;
        }
        count("mutes.removed");
        messages.send(sender, "unmuted", "%player%", target.name());
        if (target.onlinePlayer() != null) {
            messages.send(target.onlinePlayer(), "unmuted-notice");
        }
        return true;
    }

    private boolean hasMutePermission(CommandSender sender) {
        if (!sender.hasPermission(MUTE_PERMISSION)) {
            messages.send(sender, "no-permission");
            return false;
        }
        return true;
    }

    private TargetPlayer resolveTarget(String name) {
        Player onlinePlayer = getServer().getPlayerExact(name);
        if (onlinePlayer != null) {
            return new TargetPlayer(
                    onlinePlayer.getUniqueId(), onlinePlayer.getName(), onlinePlayer);
        }
        OfflinePlayer offlinePlayer = getServer().getOfflinePlayer(name);
        if (!offlinePlayer.hasPlayedBefore()) {
            return null;
        }
        String resolvedName = offlinePlayer.getName() == null ? name : offlinePlayer.getName();
        return new TargetPlayer(offlinePlayer.getUniqueId(), resolvedName, null);
    }

    private String joinReason(CommandSender sender, String[] args, int startIndex) {
        String defaultReason = messages.text(sender, "default-mute-reason");
        if (startIndex >= args.length) {
            return defaultReason;
        }
        String reason = String.join(" ", Arrays.copyOfRange(args, startIndex, args.length)).trim();
        return reason.isEmpty() ? defaultReason : reason;
    }

    private long parseDuration(String token) {
        Matcher matcher = DURATION_PATTERN.matcher(token);
        if (!matcher.matches()) {
            return -1;
        }
        long amount;
        try {
            amount = Long.parseLong(matcher.group(1));
        } catch (NumberFormatException exception) {
            return -1;
        }
        long unitMillis = switch (matcher.group(2).toLowerCase(Locale.ROOT)) {
            case "s" -> SECOND_MILLIS;
            case "m" -> MINUTE_MILLIS;
            case "h" -> HOUR_MILLIS;
            case "d" -> DAY_MILLIS;
            default -> 0;
        };
        if (amount <= 0 || unitMillis <= 0) {
            return -1;
        }
        try {
            return Math.multiplyExact(amount, unitMillis);
        } catch (ArithmeticException exception) {
            return -1;
        }
    }

    PlayerMuteManager.MuteEntry getMuteEntry(UUID playerId) {
        return muteManager == null ? null : muteManager.getMute(playerId);
    }

    PluginMessages messages() {
        return messages;
    }

    Localization localization() {
        return core.localization();
    }

    int reputation(UUID playerId) {
        if (core == null) {
            return 0;
        }
        return reputation(playerId, core.reputation().defaultTrack());
    }

    int reputation(UUID playerId, Reputation.Track track) {
        if (core == null) {
            return track.defaultValue();
        }
        try {
            return core.reputation().get(playerId, track.id());
        } catch (SQLException exception) {
            count("errors.reputation");
            getLogger().log(Level.WARNING, "Could not read player reputation.", exception);
            return track.defaultValue();
        }
    }

    List<Reputation.Track> reputationTracks() {
        return core == null ? List.of() : core.reputation().tracks();
    }

    String defaultReputationTrackId() {
        return core == null ? "" : core.reputation().defaultTrack().id();
    }

    String reputationDisplayName(String trackId) {
        if (core == null) {
            return trackId == null ? "" : trackId;
        }
        try {
            return core.reputation().resolveTrack(trackId).displayName();
        } catch (IllegalArgumentException exception) {
            return trackId == null ? "" : trackId;
        }
    }

    boolean isPlayerMuted(UUID playerId) {
        return muteManager != null && muteManager.isMuted(playerId);
    }

    boolean canBypassMute(Player player) {
        return player.hasPermission(MUTE_BYPASS_PERMISSION);
    }

    void sendMuteNotice(Player player) {
        PlayerMuteManager.MuteEntry entry = getMuteEntry(player.getUniqueId());
        if (entry == null) {
            return;
        }
        if (entry.isPermanent()) {
            messages.send(player, "mute-notice-permanent", "%reason%", entry.reason());
            return;
        }
        messages.send(
                player,
                "mute-notice-temporary",
                "%duration%", PlayerMuteManager.formatDuration(
                        entry.remainingMillis(System.currentTimeMillis())),
                "%reason%", entry.reason());
    }

    DiscordBridge discordBridge() {
        return discordBridge;
    }

    void onDiscordChannelReady() {
        if (channelTopic != null) {
            channelTopic.onChannelReady();
        }
    }

    Map<String, Metrics.PluginMetrics> metricsSnapshot() {
        if (core == null) {
            return Map.of();
        }
        return core.metrics().snapshot();
    }

    void forwardToDiscord(String playerName, String message) {
        if (discordBridge != null && getConfig().getBoolean("chat.minecraft-to-discord", true)) {
            discordBridge.sendMinecraftMessage(playerName, message);
        }
    }

    void forwardEventToDiscord(String message) {
        if (discordBridge != null) {
            discordBridge.sendRawMessage(message);
        }
    }

    private void restartDiscordBridge() {
        stopDiscordBridge();
        startDiscordBridge();
    }

    private void startDiscordBridge() {
        if (!getConfig().getBoolean("discord.enabled", true)) {
            getLogger().info("Discord bridge is disabled in the configuration.");
            return;
        }

        String token = getConfig().getString("discord.token", "").trim();
        String channelId = getConfig().getString("discord.channel-id", "").trim();
        if (token.isEmpty() || token.equals(TOKEN_PLACEHOLDER)) {
            getLogger().warning("Discord token is not configured. Set discord.token in config.yml.");
            return;
        }
        if (!channelId.matches(CHANNEL_ID_PATTERN)) {
            getLogger().warning(
                    "Invalid Discord channel ID. Set the text channel ID in config.yml.");
            return;
        }

        try {
            discordBridge = new DiscordBridge(this, token, channelId);
            discordBridge.start();
        } catch (RuntimeException exception) {
            discordBridge = null;
            count("errors.discord_start");
            getLogger().log(Level.SEVERE, "Could not start the Discord bot.", exception);
        }
    }

    void count(String metric) {
        if (core != null) {
            core.metrics().increment(this, metric);
        }
    }

    void count(String metric, long delta) {
        if (core != null && delta != 0) {
            core.metrics().add(this, metric, delta);
        }
    }

    private void stopDiscordBridge() {
        if (discordBridge != null) {
            discordBridge.stop();
            discordBridge = null;
        }
    }

    private record TargetPlayer(UUID playerId, String name, Player onlinePlayer) {
    }

    private record MuteRequest(long durationMillis, String reason) {
    }
}
