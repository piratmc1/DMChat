package com.date44.dMChat;

import com.date44.mCore.Localization;
import com.date44.mCore.MCore;
import com.date44.mCore.PluginMessages;
import com.github.retrooper.packetevents.PacketEvents;
import io.github.retrooper.packetevents.factory.spigot.SpigotPacketEventsBuilder;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.jspecify.annotations.NonNull;

import java.sql.SQLException;
import java.util.Arrays;
import java.util.Locale;
import java.util.UUID;
import java.util.logging.Level;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class DMChat extends JavaPlugin {
    private static final String ADMIN_PERMISSION = "dmchat.admin";
    private static final String MUTE_PERMISSION = "dmchat.mute";
    private static final String MUTE_BYPASS_PERMISSION = "dmchat.mute.bypass";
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
    private TabMenu tabMenu;
    private boolean packetEventsLoaded;
    private boolean packetEventsInitialized;

    @Override
    public void onLoad() {
        try {
            SpigotPacketEventsBuilder.clearBuildCache();
            PacketEvents.setAPI(SpigotPacketEventsBuilder.build(this));
            PacketEvents.getAPI().getSettings()
                    .reEncodeByDefault(false)
                    .checkForUpdates(false);
            PacketEvents.getAPI().load();
            packetEventsLoaded = true;
        } catch (Throwable throwable) {
            packetEventsLoaded = false;
            getLogger().log(
                    Level.SEVERE,
                    "Could not load PacketEvents; the virtual tab menu is disabled.",
                    throwable);
        }
    }

    @Override
    public void onEnable() {
        if (!(getServer().getPluginManager().getPlugin("MCore") instanceof MCore mCore)) {
            getLogger().severe("MCore is required for DMChat.");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        core = mCore;
        messages = core.localization().forPlugin("dmchat");
        core.permissions().register(this, ADMIN_PERMISSION, MUTE_PERMISSION, MUTE_BYPASS_PERMISSION);
        try {
            muteManager = new PlayerMuteManager(core);
        } catch (SQLException exception) {
            getLogger().severe("Could not initialize MCore storage: " + exception.getMessage());
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        startPacketEvents();
        saveDefaultConfig();
        VirtualTabList virtualTabList = packetEventsInitialized ? new VirtualTabList() : null;
        tabMenu = new TabMenu(this, createClassProfiles(), virtualTabList);
        getServer().getPluginManager().registerEvents(tabMenu, this);
        tabMenu.reload();
        getServer().getPluginManager().registerEvents(new ChatListener(this), this);
        getServer().getPluginManager().registerEvents(new ConnectionListener(this), this);
        startDiscordBridge();
    }

    @Override
    public void onDisable() {
        if (tabMenu != null) {
            tabMenu.stop();
            tabMenu = null;
        }
        stopPacketEvents();
        stopDiscordBridge();
        core = null;
    }

    private void startPacketEvents() {
        if (!packetEventsLoaded) {
            return;
        }
        try {
            PacketEvents.getAPI().init();
            packetEventsInitialized = true;
        } catch (Throwable throwable) {
            packetEventsInitialized = false;
            getLogger().log(
                    Level.SEVERE,
                    "Could not start PacketEvents; the virtual tab menu is disabled.",
                    throwable);
        }
    }

    private void stopPacketEvents() {
        if (!packetEventsLoaded) {
            return;
        }
        packetEventsLoaded = false;
        packetEventsInitialized = false;
        try {
            PacketEvents.getAPI().terminate();
        } catch (Throwable throwable) {
            getLogger().log(Level.WARNING, "Could not stop PacketEvents cleanly.", throwable);
        }
        try {
            SpigotPacketEventsBuilder.clearBuildCache();
        } catch (Throwable ignored) {
            // Nothing else to clean up when the API is already terminated.
        }
    }

    private ClassProfileProvider createClassProfiles() {
        if (getServer().getPluginManager().isPluginEnabled("SMClass")) {
            return SmClassProfileProvider.create();
        }
        return player -> SmClassProfile.EMPTY;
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
        if (tabMenu != null) {
            tabMenu.reload();
        }
        messages.send(sender, "reloaded");
        return true;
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
            getLogger().log(Level.SEVERE, "Could not save player mute.", exception);
            messages.send(sender, "mute-save-failed");
            return true;
        }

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
            getLogger().log(Level.SEVERE, "Could not remove player mute.", exception);
            messages.send(sender, "unmute-save-failed");
            return true;
        }

        if (!removed) {
            messages.send(sender, "not-muted", "%player%", target.name());
            return true;
        }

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
            getLogger().log(Level.SEVERE, "Could not start the Discord bot.", exception);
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
