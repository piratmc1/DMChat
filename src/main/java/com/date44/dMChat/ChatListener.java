package com.date44.dMChat;

import io.papermc.paper.event.player.AsyncChatEvent;
import io.papermc.paper.chat.ChatRenderer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class ChatListener implements Listener {
    private static final String DEFAULT_CHAT_FORMAT = "&8[&f{player}&8] &7» &f{message}";
    private static final Pattern FORMAT_PLACEHOLDER = Pattern.compile("\\{(player|message)}");
    private static final LegacyComponentSerializer LEGACY_SERIALIZER =
            LegacyComponentSerializer.legacyAmpersand();

    private final DMChat plugin;

    public ChatListener(DMChat plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onChat(AsyncChatEvent event) {
        if (!plugin.canBypassMute(event.getPlayer())
                && plugin.isPlayerMuted(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
            plugin.count("chat.muted");
            plugin.sendMuteNotice(event.getPlayer());
            return;
        }

        String chatFormat = plugin.getConfig().getString(
                "format.minecraft-chat",
                DEFAULT_CHAT_FORMAT);
        event.renderer(ChatRenderer.viewerUnaware(
                (player, displayName, message) -> renderMessage(chatFormat, displayName, message)));

        String plainMessage = PlainTextComponentSerializer.plainText().serialize(event.message());
        plugin.forwardToDiscord(event.getPlayer().getName(), plainMessage);
    }

    private Component renderMessage(String format, Component displayName, Component message) {
        Matcher matcher = FORMAT_PLACEHOLDER.matcher(format);
        TextComponent.Builder rendered = Component.text();
        int previousEnd = 0;

        while (matcher.find()) {
            String literalPart = format.substring(previousEnd, matcher.start());
            rendered.append(LEGACY_SERIALIZER.deserialize(literalPart));

            boolean isPlayerPlaceholder = "player".equals(matcher.group(1));
            rendered.append(isPlayerPlaceholder ? displayName : message);
            previousEnd = matcher.end();
        }

        rendered.append(LEGACY_SERIALIZER.deserialize(format.substring(previousEnd)));
        return rendered.build();
    }
}
