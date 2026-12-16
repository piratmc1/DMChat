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

    private static final String DEFAULT_JOIN_MINECRAFT =
            "&8[&a+&8] &f{player} &7joined the server";
    private static final String DEFAULT_JOIN_DISCORD =
            "**{player}** joined the server";
    private static final String DEFAULT_LEAVE_MINECRAFT =
            "&8[&c-&8] &f{player} &7left the server";
    private static final String DEFAULT_LEAVE_DISCORD =
            "**{player}** left the server";

    private final DMChat plugin;

    public ConnectionListener(DMChat plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        if (!plugin.canBypassMute(event.getPlayer())) {
            plugin.sendMuteNotice(event.getPlayer());
        }
        handleConnectionMessage(
                event.getPlayer(),
                "join",
                DEFAULT_JOIN_MINECRAFT,
                DEFAULT_JOIN_DISCORD,
                event::joinMessage);
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        handleConnectionMessage(
                event.getPlayer(),
                "leave",
                DEFAULT_LEAVE_MINECRAFT,
                DEFAULT_LEAVE_DISCORD,
                event::quitMessage);
    }

    private void handleConnectionMessage(
            Player player,
            String eventName,
            String defaultMinecraftFormat,
            String defaultDiscordFormat,
            Consumer<Component> minecraftMessageSetter) {
        String playerName = player.getName();

        if (plugin.getConfig().getBoolean("join-leave.to-minecraft", true)) {
            String format = plugin.getConfig().getString(
                    "join-leave." + eventName + ".minecraft",
                    defaultMinecraftFormat);
            if (format != null && !format.isBlank()) {
                Component message = LEGACY_SERIALIZER.deserialize(
                        format.replace("{player}", playerName));
                minecraftMessageSetter.accept(message);
            }
        }

        if (plugin.getConfig().getBoolean("join-leave.to-discord", true)) {
            String format = plugin.getConfig().getString(
                    "join-leave." + eventName + ".discord",
                    defaultDiscordFormat);
            if (format != null && !format.isBlank()) {
                plugin.forwardEventToDiscord(format.replace("{player}", playerName));
            }
        }
    }
}
