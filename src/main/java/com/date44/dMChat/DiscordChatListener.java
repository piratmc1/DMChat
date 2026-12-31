package com.date44.dMChat;

import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;
import net.dv8tion.jda.api.events.session.ReadyEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;

import java.util.function.Consumer;

public final class DiscordChatListener extends ListenerAdapter {
    private static final LegacyComponentSerializer LEGACY_SERIALIZER =
            LegacyComponentSerializer.legacyAmpersand();

    private final DMChat plugin;
    private final String channelId;
    private final String minecraftMessageFormat;
    private final Consumer<TextChannel> channelReady;

    public DiscordChatListener(
            DMChat plugin,
            String channelId,
            String minecraftMessageFormat,
            Consumer<TextChannel> channelReady) {
        this.plugin = plugin;
        this.channelId = channelId;
        this.minecraftMessageFormat = minecraftMessageFormat;
        this.channelReady = channelReady;
    }

    @Override
    public void onReady(ReadyEvent event) {
        TextChannel channel = event.getJDA().getTextChannelById(channelId);
        channelReady.accept(channel);
        if (channel == null) {
            plugin.count("errors.discord_channel_missing");
            plugin.getLogger().warning(
                    "Discord bot connected, but the configured channel was not found or is unavailable.");
            return;
        }
        plugin.getLogger().info("Discord bot connected. Channel: #" + channel.getName() + ".");
    }

    @Override
    public void onMessageReceived(MessageReceivedEvent event) {
        if (!event.getChannel().getId().equals(channelId)
                || event.getAuthor().isBot()
                || event.getMessage().isWebhookMessage()
                || !plugin.getConfig().getBoolean("chat.discord-to-minecraft", true)) {
            return;
        }

        String message = event.getMessage().getContentRaw();
        if (message.isBlank()) {
            return;
        }

        String username = event.getMember() == null
                ? event.getAuthor().getName()
                : event.getMember().getEffectiveName();
        String formatted = minecraftMessageFormat
                .replace("{user}", username)
                .replace("{message}", message);
        plugin.count("chat.discord_to_minecraft");
        Component component = LEGACY_SERIALIZER.deserialize(formatted);
        plugin.getServer().getScheduler().runTask(
                plugin,
                () -> plugin.getServer().broadcast(component));
    }
}
