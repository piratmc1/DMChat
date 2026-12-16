package com.date44.dMChat;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.plugin.java.JavaPlugin;
import org.jspecify.annotations.NonNull;

import java.util.logging.Level;

public final class DMChat extends JavaPlugin {
    private static final String ADMIN_PERMISSION = "dmchat.admin";
    private static final String RELOAD_SUBCOMMAND = "reload";
    private static final String TOKEN_PLACEHOLDER = "YOUR_BOT_TOKEN_HERE";
    private static final String CHANNEL_ID_PATTERN = "\\d{17,20}";
    private static final Component COMMAND_PREFIX =
            Component.text(">>>>> ", NamedTextColor.GRAY);

    private DiscordBridge discordBridge;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        getServer().getPluginManager().registerEvents(new ChatListener(this), this);
        getServer().getPluginManager().registerEvents(new ConnectionListener(this), this);
        startDiscordBridge();
    }

    @Override
    public void onDisable() {
        stopDiscordBridge();
    }

    @Override
    public boolean onCommand(
            @NonNull CommandSender sender,
            @NonNull Command command,
            @NonNull String label,
            @NonNull String @NonNull [] args) {
        if (!command.getName().equalsIgnoreCase("dmchat")) {
            return false;
        }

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
