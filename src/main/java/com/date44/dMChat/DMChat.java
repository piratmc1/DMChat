package com.date44.dMChat;

import com.date44.mCore.MCore;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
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
    private static final String DEFAULT_MUTE_REASON = "No reason specified";
    private static final long SECOND_MILLIS = 1000L;
    private static final long MINUTE_MILLIS = 60L * SECOND_MILLIS;
    private static final long HOUR_MILLIS = 60L * MINUTE_MILLIS;
    private static final long DAY_MILLIS = 24L * HOUR_MILLIS;
    private static final Component COMMAND_PREFIX =
            Component.text(">>>>> ", NamedTextColor.GRAY);
    private static final LegacyComponentSerializer LEGACY_SERIALIZER =
            LegacyComponentSerializer.legacyAmpersand();

    private MCore core;
    private PlayerMuteManager muteManager;
    private DiscordBridge discordBridge;

    @Override
    public void onEnable() {
        if (!(getServer().getPluginManager().getPlugin("MCore") instanceof MCore mCore)) {
            getLogger().severe("MCore is required for DMChat.");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        core = mCore;
        core.permissions().register(this, ADMIN_PERMISSION, MUTE_PERMISSION, MUTE_BYPASS_PERMISSION);
        try {
            muteManager = new PlayerMuteManager(core);
        } catch (SQLException exception) {
            getLogger().severe("Could not initialize MCore storage: " + exception.getMessage());
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        saveDefaultConfig();
        getServer().getPluginManager().registerEvents(new ChatListener(this), this);
        getServer().getPluginManager().registerEvents(new ConnectionListener(this), this);
        startDiscordBridge();
    }

    @Override
    public void onDisable() {
        stopDiscordBridge();
        core = null;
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
            sendPrefixed(sender, "You do not have permission to use this command.", NamedTextColor.RED);
            return true;
        }

        if (args.length != 1 || !args[0].equalsIgnoreCase(RELOAD_SUBCOMMAND)) {
            sendPrefixed(sender, "Usage: /dmchat reload", NamedTextColor.YELLOW);
            return true;
        }

        reloadConfig();
        restartDiscordBridge();
        sendPrefixed(sender, "DMChat configuration reloaded.", NamedTextColor.GREEN);
        return true;
    }

    private boolean handleMuteCommand(CommandSender sender, String[] args) {
        if (!hasMutePermission(sender)) {
            return true;
        }
        if (muteManager == null) {
            sendStorageUnavailable(sender);
            return true;
        }
        if (args.length < 1) {
            sendPrefixed(sender, "Usage: /mute <player> [duration] [reason]", NamedTextColor.YELLOW);
            return true;
        }

        TargetPlayer target = resolveTarget(args[0]);
        if (target == null) {
            sendPrefixed(sender, "Player not found: " + args[0], NamedTextColor.RED);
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
            sendPrefixed(sender, "Could not mute the player. Check the server console.", NamedTextColor.RED);
            return true;
        }

        String durationDescription = request.durationMillis() > 0
                ? " for " + PlayerMuteManager.formatDuration(request.durationMillis())
                : " permanently";
        sendPrefixed(
                sender,
                "Muted " + target.name() + durationDescription + ". Reason: " + request.reason(),
                NamedTextColor.GREEN);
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
                    sendPrefixed(
                            sender,
                            "Invalid duration. Use values like 30m, 2h, 7d or permanent.",
                            NamedTextColor.RED);
                    return null;
                }
                reasonStartIndex = 2;
            }
        }
        return new MuteRequest(durationMillis, joinReason(args, reasonStartIndex));
    }

    private boolean handleUnmuteCommand(CommandSender sender, String[] args) {
        if (!hasMutePermission(sender)) {
            return true;
        }
        if (muteManager == null) {
            sendStorageUnavailable(sender);
            return true;
        }
        if (args.length != 1) {
            sendPrefixed(sender, "Usage: /unmute <player>", NamedTextColor.YELLOW);
            return true;
        }

        TargetPlayer target = resolveTarget(args[0]);
        if (target == null) {
            sendPrefixed(sender, "Player not found: " + args[0], NamedTextColor.RED);
            return true;
        }

        boolean removed;
        try {
            removed = muteManager.unmute(target.playerId());
        } catch (SQLException exception) {
            getLogger().log(Level.SEVERE, "Could not remove player mute.", exception);
            sendPrefixed(sender, "Could not unmute the player. Check the server console.", NamedTextColor.RED);
            return true;
        }

        if (!removed) {
            sendPrefixed(sender, target.name() + " is not muted.", NamedTextColor.YELLOW);
            return true;
        }

        sendPrefixed(sender, "Unmuted " + target.name() + ".", NamedTextColor.GREEN);
        if (target.onlinePlayer() != null) {
            target.onlinePlayer().sendMessage(LEGACY_SERIALIZER.deserialize(
                    "&aYou are no longer muted."));
        }
        return true;
    }

    private boolean hasMutePermission(CommandSender sender) {
        if (!sender.hasPermission(MUTE_PERMISSION)) {
            sendPrefixed(sender, "You do not have permission to use this command.", NamedTextColor.RED);
            return false;
        }
        return true;
    }

    private void sendPrefixed(CommandSender sender, String message, NamedTextColor color) {
        sender.sendMessage(COMMAND_PREFIX.append(Component.text(message, color)));
    }

    private void sendStorageUnavailable(CommandSender sender) {
        sendPrefixed(
                sender,
                "Player mutes are unavailable because MCore storage is not initialized.",
                NamedTextColor.RED);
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

    private String joinReason(String[] args, int startIndex) {
        if (startIndex >= args.length) {
            return DEFAULT_MUTE_REASON;
        }
        String reason = String.join(" ", Arrays.copyOfRange(args, startIndex, args.length)).trim();
        return reason.isEmpty() ? DEFAULT_MUTE_REASON : reason;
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
        String durationText = entry.isPermanent()
                ? "permanently"
                : "for " + PlayerMuteManager.formatDuration(
                        entry.remainingMillis(System.currentTimeMillis()));
        player.sendMessage(LEGACY_SERIALIZER.deserialize(
                "&cYou are muted " + durationText + ". Reason: " + entry.reason()));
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
