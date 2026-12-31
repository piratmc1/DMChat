package com.date44.dMChat;

import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.JDABuilder;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;
import net.dv8tion.jda.api.requests.GatewayIntent;

import java.util.EnumSet;

public final class DiscordBridge {
    private static final String DEFAULT_DISCORD_TO_MINECRAFT_FORMAT =
            "&8[&9Discord&8] &f{user}&7: &f{message}";
    private static final String DEFAULT_MINECRAFT_TO_DISCORD_FORMAT =
            "**{player}**: {message}";
    private static final int DISCORD_MESSAGE_LIMIT = 2000;
    private static final int TRUNCATED_MESSAGE_LIMIT = DISCORD_MESSAGE_LIMIT - 3;
    private static final int DISCORD_TOPIC_LIMIT = 1024;
    private static final int TRUNCATED_TOPIC_LIMIT = DISCORD_TOPIC_LIMIT - 3;
    private static final String ZERO_WIDTH_SPACE = "\u200B";

    private final DMChat plugin;
    private final String token;
    private final String channelId;
    private final String minecraftMessageFormat;
    private volatile TextChannel channel;
    private volatile String lastRequestedTopic;
    private JDA jda;

    public DiscordBridge(DMChat plugin, String token, String channelId) {
        this.plugin = plugin;
        this.token = token;
        this.channelId = channelId;
        this.minecraftMessageFormat = plugin.getConfig().getString(
                "format.discord-to-minecraft",
                DEFAULT_DISCORD_TO_MINECRAFT_FORMAT);
    }

    public void start() {
        jda = JDABuilder.createDefault(
                        token,
                        EnumSet.of(GatewayIntent.GUILD_MESSAGES, GatewayIntent.MESSAGE_CONTENT))
                .addEventListeners(new DiscordChatListener(
                        plugin,
                        channelId,
                        minecraftMessageFormat,
                        readyChannel -> {
                            channel = readyChannel;
                            if (readyChannel != null) {
                                plugin.onDiscordChannelReady();
                            }
                        }))
                .build();
    }

    public void sendMinecraftMessage(String playerName, String message) {
        TextChannel target = channel;
        if (target == null) {
            return;
        }

        String format = plugin.getConfig().getString(
                "format.minecraft-to-discord",
                DEFAULT_MINECRAFT_TO_DISCORD_FORMAT);
        String output = format
                .replace("{player}", playerName)
                .replace("{message}", message);
        plugin.count("chat.minecraft_to_discord");
        sendToChannel(target, output);
    }

    public void sendRawMessage(String content) {
        TextChannel target = channel;
        if (target == null) {
            return;
        }
        plugin.count("discord.events_sent");
        sendToChannel(target, content);
    }

    public boolean isConnected() {
        return jda != null && jda.getStatus() == JDA.Status.CONNECTED;
    }

    /**
     * Updates the channel topic when the rendered text changed since the last
     * request. The bot needs the Manage Channels permission in the channel.
     */
    public void updateChannelTopic(String topic) {
        TextChannel target = channel;
        if (target == null || topic == null) {
            return;
        }
        String output = topic;
        if (output.length() > DISCORD_TOPIC_LIMIT) {
            output = output.substring(0, TRUNCATED_TOPIC_LIMIT) + "...";
        }
        if (output.equals(lastRequestedTopic)) {
            return;
        }
        lastRequestedTopic = output;
        target.getManager().setTopic(output).queue(
                ignored -> plugin.count("discord.topic_updates"),
                error -> {
                    lastRequestedTopic = null;
                    plugin.count("errors.discord_topic");
                    plugin.getLogger().warning(
                            "Could not update Discord channel topic: " + error.getMessage());
                });
    }

    private void sendToChannel(TextChannel target, String content) {
        // Escape the @ symbol so messages do not create mentions in Discord.
        String output = content.replace("@", "@" + ZERO_WIDTH_SPACE);
        if (output.length() > DISCORD_MESSAGE_LIMIT) {
            output = output.substring(0, TRUNCATED_MESSAGE_LIMIT) + "...";
        }

        target.sendMessage(output).queue(
                ignored -> { },
                error -> {
                    plugin.count("errors.discord_send");
                    plugin.getLogger().warning(
                            "Could not send message to Discord: " + error.getMessage());
                });
    }

    public void stop() {
        if (jda != null) {
            jda.shutdownNow();
            jda = null;
        }
    }
}
