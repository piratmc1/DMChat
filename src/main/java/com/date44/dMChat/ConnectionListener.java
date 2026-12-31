package com.date44.dMChat;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.function.Consumer;

public final class ConnectionListener implements Listener {
    private static final LegacyComponentSerializer LEGACY_SERIALIZER =
            LegacyComponentSerializer.legacyAmpersand();
    private static final String MINECRAFT_SUFFIX = "-minecraft";
    private static final String DISCORD_SUFFIX = "-discord";
    private static final String CONFIG_PATH = "join-leave.";

    private final DMChat plugin;

    public ConnectionListener(DMChat plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        if (!plugin.canBypassMute(event.getPlayer())) {
            plugin.sendMuteNotice(event.getPlayer());
        }
        handleConnectionMessage(event.getPlayer(), "join", event::joinMessage);
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        handleConnectionMessage(event.getPlayer(), "leave", event::quitMessage);
    }

    private void handleConnectionMessage(
            Player player,
            String eventName,
            Consumer<Component> minecraftMessageSetter) {
        if (plugin.getConfig().getBoolean("join-leave.to-minecraft", true)) {
            handleMinecraftMessage(player, eventName, minecraftMessageSetter);
        }
        if (plugin.getConfig().getBoolean("join-leave.to-discord", true)) {
            handleDiscordMessage(player, eventName);
        }
    }

    private void handleMinecraftMessage(
            Player player,
            String eventName,
            Consumer<Component> minecraftMessageSetter) {
        plugin.count("join_leave.minecraft");
        String configured = plugin.getConfig().getString(
                CONFIG_PATH + eventName + ".minecraft", "");
        if (configured != null && !configured.isBlank()) {
            minecraftMessageSetter.accept(LEGACY_SERIALIZER.deserialize(
                    configured.replace("{player}", player.getName())));
            return;
        }
        minecraftMessageSetter.accept(null);
        broadcastLocalizedMessage(eventName + MINECRAFT_SUFFIX, player);
    }

    private void handleDiscordMessage(Player player, String eventName) {
        String configured = plugin.getConfig().getString(
                CONFIG_PATH + eventName + ".discord", "");
        String message;
        if (configured == null || configured.isBlank()) {
            message = plugin.localization().text(
                    plugin.localization().defaultLanguage(),
                    "dmchat",
                    eventName + DISCORD_SUFFIX,
                    "%player%", player.getName());
        } else {
            message = configured.replace("{player}", player.getName());
        }
        if (!message.isBlank()) {
            plugin.count("join_leave.discord");
            plugin.forwardEventToDiscord(message);
        }
    }

    private void broadcastLocalizedMessage(String key, Player subject) {
        for (Player receiver : plugin.getServer().getOnlinePlayers()) {
            receiver.sendMessage(plugin.messages().get(
                    receiver,
                    key,
                    "%player%", subject.getName()));
        }
    }
}
