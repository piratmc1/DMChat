package com.date44.dMChat;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.plugin.java.JavaPlugin;
import org.jspecify.annotations.NonNull;

import java.util.logging.Level;

public final class DMChat extends JavaPlugin {
    private DiscordBridge discordBridge;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        getServer().getPluginManager().registerEvents(new ChatListener(this), this);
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

        if (!sender.hasPermission("dmchat.admin")) {
            sender.sendMessage(Component.text("У вас нет прав для этой команды.", NamedTextColor.RED));
            return true;
        }

        if (args.length != 1 || !args[0].equalsIgnoreCase("reload")) {
            sender.sendMessage(Component.text("Использование: /dmchat reload", NamedTextColor.YELLOW));
            return true;
        }

        reloadConfig();
        stopDiscordBridge();
        startDiscordBridge();
        sender.sendMessage(Component.text("Конфигурация DMChat перезагружена.", NamedTextColor.GREEN));
        return true;
    }

    void forwardToDiscord(String playerName, String message) {
        if (discordBridge != null && getConfig().getBoolean("chat.minecraft-to-discord", true)) {
            discordBridge.sendMinecraftMessage(playerName, message);
        }
    }

    private void startDiscordBridge() {
        if (!getConfig().getBoolean("discord.enabled", true)) {
            getLogger().info("Связь с Discord отключена в конфигурации.");
            return;
        }

        String token = getConfig().getString("discord.token", "").trim();
        String channelId = getConfig().getString("discord.channel-id", "").trim();
        if (token.isEmpty() || token.equals("YOUR_BOT_TOKEN_HERE")) {
            getLogger().warning("Токен Discord не настроен. Укажите discord.token в config.yml.");
            return;
        }
        if (!channelId.matches("\\d{17,20}")) {
            getLogger().warning("Неверный Discord channel ID. Укажите ID текстового канала в config.yml.");
            return;
        }

        try {
            discordBridge = new DiscordBridge(this, token, channelId);
            discordBridge.start();
        } catch (RuntimeException exception) {
            discordBridge = null;
            getLogger().log(Level.SEVERE, "Не удалось запустить Discord-бота.", exception);
        }
    }

    private void stopDiscordBridge() {
        if (discordBridge != null) {
            discordBridge.stop();
            discordBridge = null;
        }
    }
}
