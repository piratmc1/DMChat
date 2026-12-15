# DMChat

A plugin that bridges a Paper Minecraft server chat with a Discord text channel. Player messages are sent to Discord, and messages from the selected Discord channel are shown in-game.

## Features

- Two-way message forwarding between Minecraft and Discord.
- Configurable join and leave notifications in both Minecraft and Discord.
- Configurable message formats and independent toggles for each direction in `config.yml`.
- Reload settings and reconnect the Discord bot with `/dmchat reload`.
- JDA and its libraries are provided by [MCore](https://github.com/piratmc1/MCore), so they are not bundled in the DMChat JAR.

## Requirements

- Paper compatible with Paper API `26.3`.
- Java 25.
- [MCore](https://github.com/piratmc1/MCore), installed **before DMChat**. Use an MCore build that includes JDA.
- A Discord bot with access to your server and the selected text channel.

DMChat does not require a database.

## Installation and setup

1. Put `MCore-*.jar` and `DMChat-*.jar` in the server's `plugins` folder, then start the server.
2. Open `plugins/DMChat/config.yml`.
3. Set your Discord bot token and text channel ID:

   ```yaml
   discord:
     enabled: true
     token: "YOUR_BOT_TOKEN"
     channel-id: "YOUR_TEXT_CHANNEL_ID"
   ```

4. Enable **Message Content Intent** for the bot in the Discord Developer Portal. Make sure the bot can view and send messages in the selected channel.
5. Restart the server or run `/dmchat reload`.

To copy a channel ID, enable **Developer Mode** in Discord settings, right-click the channel, and select **Copy Channel ID**.

**Security:** Never publish your bot token or commit it to Git. If it is exposed, reset it in the Discord Developer Portal and update your config.

## Configuration

```yaml
discord:
  enabled: true
  token: "YOUR_BOT_TOKEN_HERE"
  channel-id: ""

chat:
  minecraft-to-discord: true
  discord-to-minecraft: true

join-leave:
  to-minecraft: true
  to-discord: true
  join:
    minecraft: "&8[&a+&8] &f{player} &7присоединился к серверу"
    discord: "**{player}** присоединился к серверу"
  leave:
    minecraft: "&8[&c-&8] &f{player} &7покинул сервер"
    discord: "**{player}** покинул сервер"

format:
  minecraft-chat: "&8[&f{player}&8] &7» &f{message}"
  minecraft-to-discord: "**{player}**: {message}"
  discord-to-minecraft: "&8[&9Discord&8] &f{user}&7: &f{message}"
```

The in-game chat format (`minecraft-chat`) and Minecraft-to-Discord format support `{player}` and `{message}`. The Discord-to-Minecraft format supports `{user}` and `{message}`. Join and leave formats support `{player}`. Minecraft color codes using `&` are supported in in-game formats. If you already have a config file, add the `join-leave` section (and `minecraft-chat` under `format`) to customize the messages. Set `to-minecraft` or `to-discord` to `false` to disable custom join/leave notifications on the corresponding side. An empty format also skips that notification; in Minecraft, the default join/leave message is left unchanged.

## Command and permission

| Command | Description | Permission |
|---|---|---|
| `/dmchat reload` | Reload the config and reconnect the Discord bot | `dmchat.admin` |

The `dmchat.admin` permission is granted to server operators by default.

## Purpose

DMChat was created for the PiratMC server to connect its Minecraft chat with Discord and keep both communities in sync.

## Compatibility

DMChat is developed primarily for the Minecraft and Paper version used by PiratMC. Compatibility with other server versions is not guaranteed.

## Build

Java 25 and Gradle are required. MCore is a separate repository; clone both projects side by side and build MCore first, then DMChat:

```bash
git clone https://github.com/piratmc1/MCore.git
git clone <DMChat-repository-URL>

cd MCore
gradle build

cd ../DMChat
gradle build
```

The DMChat JAR is created in `build/libs/`. Install both the MCore JAR built with JDA and the DMChat JAR on your server.

## License

See the repository's license file for usage and distribution terms.

Created and maintained by Date44.

Copyright (c) 2026 Date44.

Licensed under the GNU General Public License v3.0.
See [LICENSE](LICENSE) for details.
