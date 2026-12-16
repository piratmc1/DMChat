package com.date44.dMChat;

import com.date44.mCore.MCore;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.plugin.java.JavaPlugin;
import org.jspecify.annotations.NonNull;

import java.sql.SQLException;
import java.util.Locale;
import java.util.logging.Level;

public final class DMChat extends JavaPlugin {
    private static final String ADMIN_PERMISSION = "dmchat.admin";
    private static final String MUTE_PERMISSION = "dmchat.mute";
    private static final String MUTE_BYPASS_PERMISSION = "dmchat.mute.bypass";
    private static final String RELOAD_SUBCOMMAND = "reload";
    private static final String TOKEN_PLACEHOLDER = "YOUR_BOT_TOKEN_HERE";
    private static final String CHANNEL_ID_PATTERN = "\\d{17,20}";
    private static final Component COMMAND_PREFIX =
            Component.text(">>>>> ", NamedTextColor.GRAY);
    private static final LegacyComponentSerializer LEGACY_SERIALIZER =
            LegacyComponentSerializer.legacyAmpersand();

    private MCore core;
    private ChatMuteManager muteManager;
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
            muteManager = new ChatMuteManager(core);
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
        if (command.getName().equalsIgnoreCase("dmchat")) {
            return handleAdminCommand(sender, args);
        }
        if (command.getName().equalsIgnoreCase("mutechat")) {
            return handleMuteCommand(sender, args);
        }
        return false;
    }

    private boolean handleAdminCommand(CommandSender sender, String[] args) {
        if (!sender.hasPermission(ADMIN_PERMISSION)) {
            sender.sendMessage(COMMAND_PREFIX.append(Component.text(
                    "You do not have permission to use this command.",
                    NamedTextColor.RED)));
            return true;
        }

        if (args.length != 1 || !args[0].equalsIgnoreCase(RELOAD_SUBCOMMAND)) {
            sender.sendMessage(COMMAND_PREFIX.append(Component.text(
                    "Usage: /dmchat reload",
                    NamedTextColor.YELLOW)));
            return true;
        }

        reloadConfig();
        restartDiscordBridge();
        sender.sendMessage(COMMAND_PREFIX.append(Component.text(
                "DMChat configuration reloaded.",
                NamedTextColor.GREEN)));
        return true;
    }

    private boolean handleMuteCommand(CommandSender sender, String[] args) {
        if (!sender.hasPermission(MUTE_PERMISSION)) {
            sender.sendMessage(COMMAND_PREFIX.append(Component.text(
                    "You do not have permission to use this command.",
                    NamedTextColor.RED)));
            return true;
        }
        if (muteManager == null) {
            sender.sendMessage(COMMAND_PREFIX.append(Component.text(
                    "Chat mute is unavailable because MCore storage is not initialized.",
                    NamedTextColor.RED)));
            return true;
        }

        if (args.length == 0 || args[0].equalsIgnoreCase("status")) {
            sender.sendMessage(COMMAND_PREFIX.append(Component.text(
                    "Global chat is currently " + (muteManager.isMuted() ? "muted." : "unmuted."),
                    NamedTextColor.YELLOW)));
            return true;
        }
        if (args.length != 1) {
            sender.sendMessage(COMMAND_PREFIX.append(Component.text(
                    "Usage: /mutechat <on|off|toggle|status>",
                    NamedTextColor.YELLOW)));
            return true;
        }

        boolean target;
        String option = args[0].toLowerCase(Locale.ROOT);
        switch (option) {
            case "on" -> target = true;
            case "off" -> target = false;
            case "toggle" -> target = !muteManager.isMuted();
            default -> {
                sender.sendMessage(COMMAND_PREFIX.append(Component.text(
                        "Usage: /mutechat <on|off|toggle|status>",
                        NamedTextColor.YELLOW)));
                return true;
            }
        }

        if (target == muteManager.isMuted()) {
            sender.sendMessage(COMMAND_PREFIX.append(Component.text(
                    "Global chat is already " + (target ? "muted." : "unmuted."),
                    NamedTextColor.YELLOW)));
            return true;
        }

        try {
            muteManager.setMuted(target);
        } catch (SQLException exception) {
            getLogger().log(Level.SEVERE, "Could not update chat mute state.", exception);
            sender.sendMessage(COMMAND_PREFIX.append(Component.text(
                    "Could not update chat mute state. Check the server console.",
                    NamedTextColor.RED)));
            return true;
        }

        String broadcast = target
                ? "&cGlobal chat has been muted."
                : "&aGlobal chat has been unmuted.";
        getServer().broadcast(LEGACY_SERIALIZER.deserialize(broadcast));
        sender.sendMessage(COMMAND_PREFIX.append(Component.text(
                "Global chat mute " + (target ? "enabled." : "disabled."),
                NamedTextColor.GREEN)));
        forwardEventToDiscord(target
                ? "**Global chat has been muted.**"
                : "**Global chat has been unmuted.**");
        return true;
    }

    boolean isChatMuted() {
        return muteManager != null && muteManager.isMuted();
    }

    boolean canBypassMute(org.bukkit.entity.Player player) {
        return player.hasPermission(MUTE_BYPASS_PERMISSION);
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
}
