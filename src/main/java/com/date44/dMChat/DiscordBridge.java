package com.date44.dMChat;

import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.JDABuilder;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;
import net.dv8tion.jda.api.requests.GatewayIntent;

import java.util.EnumSet;

public final class DiscordBridge {
    private final DMChat plugin;
    private final String token;
    private final String channelId;
    private final String minecraftMessageFormat;
    private volatile TextChannel channel;
    private JDA jda;

    public DiscordBridge(DMChat plugin, String token, String channelId) {
        this.plugin = plugin;
        this.token = token;
        this.channelId = channelId;
        this.minecraftMessageFormat = plugin.getConfig().getString(
                "format.discord-to-minecraft", "&8[&9Discord&8] &f{user}&7: &f{message}");
    }

    public void start() {
        jda = JDABuilder.createDefault(
                        token,
                        EnumSet.of(GatewayIntent.GUILD_MESSAGES, GatewayIntent.MESSAGE_CONTENT))
                .addEventListeners(new DiscordChatListener(
                        plugin, channelId, minecraftMessageFormat, availableChannel -> channel = availableChannel))
                .build();
    }

    public void sendMinecraftMessage(String playerName, String message) {
        TextChannel target = channel;
        if (target == null) {
            return;
        }

        String format = plugin.getConfig().getString(
                "format.minecraft-to-discord", "**{player}**: {message}");
        String output = format.replace("{player}", playerName).replace("{message}", message)
                .replace("@", "@\u200B");
        if (output.length() > 2000) {
            output = output.substring(0, 1997) + "...";
        }

        target.sendMessage(output).queue(
                ignored -> { },
                error -> plugin.getLogger().warning("Не удалось отправить сообщение в Discord: " + error.getMessage()));
    }

    public void stop() {
        if (jda != null) {
            jda.shutdownNow();
            jda = null;
        }
    }
}
