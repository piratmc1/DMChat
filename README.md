# DMChat

**DMChat** is a plugin that bridges a Paper Minecraft server chat with a Discord text channel. Player messages are sent to Discord, messages from the selected Discord channel are shown in-game, and player join/leave notifications can be sent to both sides.

## Features

- **Two-Way Chat Bridging** — Forwards Minecraft chat to Discord and Discord messages to Minecraft.
- **Join and Leave Notifications** — Configurable notifications in Minecraft and Discord.
- **Configurable Formats** — Customize chat and join/leave message formats in `config.yml`.
- **Configurable Tab Menu** — Customize the player list header, footer and player cells in `config.yml`. Player cells can show class statistics from SMClass when it is installed. A virtual multi-column layout with per-viewer entries (like a custom Hypixel-style tab list) is rendered through PacketEvents provided by MCore.
- **Config Reload** — Reload settings, the tab menu and reconnect the Discord bot with `/dmchat reload`.
- **Player Chat Mute** — Temporarily or permanently mute individual players with `/mute` and `/unmute`. Mutes are persisted in the shared MCore database and survive restarts.
- **Localized Messages** — Command responses, mute notices and default join/leave messages follow each player's language chosen with `/language` and come from the shared MCore language files (`plugins/MCore/lang/<code>.yml`, section `dmchat`).
- **Shared Libraries via MCore** — JDA and its dependencies, PacketEvents, as well as database access, are provided by [MCore](https://github.com/piratmc1/MCore), so they are not bundled in the DMChat JAR.

## Requirements

- Paper server compatible with plugin API `26.3`.
- Java 25.
- MCore installed and enabled before DMChat. Use an MCore build that includes JDA and PacketEvents.
- SMClass is optional; when installed and enabled, its class statistics are available in the tab menu.
- No separate PacketEvents plugin is required; DMChat uses the PacketEvents copy provided by MCore.
- A Discord bot with access to your server and the selected text channel.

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

## Permissions

| Permission | Description |
|---|---|
| `dmchat.admin` | Allows using `/dmchat reload` to reload configuration and reconnect the Discord bot. Granted to server operators by default. |
| `dmchat.mute` | Allows using `/mute` and `/unmute` to manage player chat mutes. Granted to server operators by default. |
| `dmchat.mute.bypass` | Allows a player to keep chatting even if they are muted. Granted to server operators by default. |

## Commands

| Command | Description | Permission |
|---|---|---|
| `/dmchat reload` | Reloads the config and reconnects the Discord bot. | `dmchat.admin` |
| `/mute <player> [duration] [reason]` | Mutes a player's chat. Duration examples: `30s`, `30m`, `2h`, `7d`; omit or use `permanent` (also `perm`) for a permanent mute. | `dmchat.mute` |
| `/unmute <player>` | Removes a player's chat mute. | `dmchat.mute` |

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
    minecraft: ""
    discord: ""
  leave:
    minecraft: ""
    discord: ""

tab-menu:
  enabled: true
  update-interval: 20
  header:
    - "&7You are playing on &b&lPIRATMC"
  footer:
    - "&8&m                                        "
    - "&7Profile: &f{player} &8| &7Class: &r{class} &8| &7Combat: &f{combat} &e{class_symbol}"
  player-format: "{stats} &f{player} &e{class_symbol} &r{class}"
  columns:
    - - "&a&lPlayers &f({online})"
      - "{players}"
    - - "&a&lProfile &f({player})"
      - "&7Class: &r{class}"
      - "&7Combat: &f{combat}"
      - "&7Symbol: &r{class_symbol}"
      - ""
      - "&a&lStats"
      - "&7HP: &c{health}"
      - "&7DEF: &9{defense}"
      - "&7DMG: &6{damage}"
      - "&7SPD: &a{speed}"
      - "&7RNG: &d{range}"
    - - "&a&lInfo"
      - "&7Server: &bPiratMC"
      - "&7Online: &f{online}&7/&f{max}"
      - "&7Your class: &r{class}"
      - "&7Class ID: &f{class_id}"
    - - "&a&lOverview"
      - "&7Stats: &r{stats}"
      - "&7Ranged: &f{ranged}"
      - ""
      - "&7You are playing on"
      - "&b&lPIRATMC"
  rows: 20

format:
  minecraft-chat: "&8[&f{player}&8] &7» &f{message}"
  minecraft-to-discord: "**{player}** &7» {message}"
  discord-to-minecraft: "&8[&9Discord&8] &f{user}&7 &7» &f{message}"
```

- `discord.enabled` — enables or disables the Discord bridge.
- `discord.token` — Discord bot token. Never commit the real token.
- `discord.channel-id` — ID of the text channel used for the bridge.
- `chat.minecraft-to-discord` — forwards Minecraft chat to Discord.
- `chat.discord-to-minecraft` — forwards Discord messages to Minecraft.
- `join-leave.to-minecraft` — shows join/leave messages in Minecraft.
- `join-leave.to-discord` — sends join/leave notifications to Discord.
- `join-leave.join.*` and `join-leave.leave.*` — optional custom `minecraft` and `discord` formats for join and leave messages. Available placeholder: `{player}`. Leave a format empty to use the localized message from `plugins/MCore/lang/<code>.yml` (in Minecraft, each viewer sees the message in their own `/language`).
- `tab-menu.enabled` — enables or disables the player list tab menu.
- `tab-menu.update-interval` — refresh interval in ticks (20 ticks = 1 second, minimum `1`).
- `tab-menu.header` and `tab-menu.footer` — lines above and below the player list. Each can be a YAML list or a single string with `&` color codes.
- `tab-menu.player-format` — format of each player cell in the player list. Leave empty to keep vanilla player names (in the virtual layout, empty uses plain names).
- `tab-menu.columns` — list of virtual player-list columns, rendered left to right. Each column is a list of cells filled top to bottom. A cell equal to `{players}` expands into one cell per online player using `player-format`; other cells are rendered for the viewing player. Blank strings create blank rows for alignment. Columns are padded to `rows`. Set `columns: []` to disable virtual columns and fall back to the legacy `player-format` cells.
- `tab-menu.rows` — number of rows per column (`1`–`20`, default `20`). The client arranges virtual entries into columns automatically; DMChat pads cells and adjusts the effective row count so the configured number of columns is preserved. Extra cells beyond `rows` are truncated.
- Tab menu placeholders: `{player}`, `{online}`, `{max}`, `{class}`, `{class_id}`, `{stats}`, `{class_symbol}`, `{health}`, `{defense}`, `{damage}`, `{speed}`, `{range}`, `{combat}`, `{ranged}`. Header and footer placeholders are resolved for each viewer; `player-format` placeholders are resolved for that player. `{stats}` renders the compact Hypixel-style colored bracket `[❤health❈defense⚔damage➤speed◎range]`; `{class_symbol}` renders `✦` for ranged classes, `⚔` for melee classes and `•` without a class. Class placeholders come from SMClass; without SMClass or a selected class, `{class}` shows the localized `No class` text, numbers show `0` and `{combat}` is empty.
- `format.minecraft-chat` — in-game chat format. Available placeholders: `{player}`, `{message}`.
- `format.minecraft-to-discord` — Minecraft-to-Discord chat format. Available placeholders: `{player}`, `{message}`.
- `format.discord-to-minecraft` — Discord-to-Minecraft format. Available placeholders: `{user}`, `{message}`.

Minecraft color codes using `&` are supported in in-game formats and the tab menu. Set `join-leave.to-minecraft` or `join-leave.to-discord` to `false` to disable join/leave notifications on the corresponding side. Empty formats fall back to the localized messages from the shared MCore language files; older configs without the `join-leave` section also use those localized messages. Command responses and mute notices are always localized and do not need config entries. Changes to `format.discord-to-minecraft` and `tab-menu` apply after `/dmchat reload`, which reconnects the Discord bot and restarts the tab menu task. When virtual columns are enabled, real player-list entries are marked unlisted per viewer (so player skins, chat and social features keep working) and replaced with virtual entries: player cells show that player's head, static text cells show a gray placeholder, and blank rows have no head; on plugin disable or by clearing `columns`, the real entries are listed again.

Muted players cannot send Minecraft chat (their messages are cancelled and not forwarded to Discord) unless they have `dmchat.mute.bypass`. Muted players receive a notice with the remaining duration and reason when they try to chat and when they join the server. Mute entries are stored in `plugins/MCore/mcore.db` (table `dmchat_mutes`) through MCore, so they survive restarts and reloads.

## Compatibility

- Minecraft server software: Paper
- Platform: Bukkit / Paper plugin API (Adventure)
- Storage: shared MCore SQLite database (`plugins/MCore/mcore.db`)
- Developed primarily for the Minecraft and Paper version used by the PiratMC server. Compatibility with other versions is not guaranteed.

## Purpose

DMChat was created for the PiratMC server to connect its Minecraft chat with Discord, keep both communities in sync, and announce player joins and leaves in both places.

## Build

Java 25 and Gradle are required. MCore and SMClass are separate repositories; clone all projects side by side and build MCore first, then SMClass, then DMChat:

```bash
git clone https://github.com/piratmc1/MCore.git
git clone <SMClass-repository-URL>
git clone <DMChat-repository-URL>

cd MCore
gradle build

cd ../SMClass
gradle build

cd ../DMChat
gradle build
```

The DMChat JAR is created in `build/libs/`. Install the MCore JAR built with JDA and PacketEvents and the DMChat JAR on your server. The SMClass JAR is optional at runtime; install it as well to show class statistics in the tab menu. DMChat compiles against the SMClass JAR as `compileOnly`, so SMClass must be built before DMChat. PacketEvents is provided by MCore at runtime, so no separate PacketEvents plugin is needed.

## License

See the repository's license file for usage and distribution terms.

Created and maintained by Date44.

Copyright (c) 2026 Date44.

Licensed under the GNU General Public License v3.0.
See [LICENSE](LICENSE) for details.
