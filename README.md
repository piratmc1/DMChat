# DMChat

**DMChat** is a Paper plugin that bridges the Minecraft server chat with a Discord text channel. Player messages are sent to Discord, messages from the selected Discord channel are shown in-game, and player join/leave notifications can be sent to both sides. It also provides persistent per-player chat mutes, a configurable tab-list header/footer, and a compass menu with optional SMClass class statistics and an optional read-only QDnpc quest journal.

## Features

- **Two-Way Chat Bridging** — Forwards Minecraft chat to Discord and Discord messages to Minecraft.
- **Join and Leave Notifications** — Configurable notifications in Minecraft and Discord, with localized defaults.
- **Live Channel Topic** — Periodically updates the Discord channel topic with server status and metrics (`online/max`, TPS, MSPT, uptime and any `MCore` plugin counter or gauge). The topic is only edited when the rendered text changes.
- **Configurable Formats** — Customize the in-game chat format and both forwarding formats in `config.yml`.
- **Player Chat Mute** — Temporarily or permanently mute individual players with `/mute` and `/unmute`. Mutes are persisted in the shared MCore database and survive restarts.
- **Configurable Tab Header and Footer** — Customize the player-list header and footer in `config.yml`. The vanilla player list stays untouched between them.
- **Compass Menu** — On first join players receive a menu compass; right-clicking it opens a menu with **Statistics**, **Quests** and **Close** buttons. Players can get the compass again with `/menu give` or the `/compass` alias.
- **Class Statistics (optional SMClass)** — The **Statistics** screen shows the player's SMClass class, class ID, combat type, ranged flag, health, defense, damage, speed, range, all configured MCore reputation tracks, online count and a compact stats summary. Without SMClass or a selected class it shows localized empty values.
- **Quest Journal (optional QDnpc)** — The **Quests** screen is a paginated, read-only journal built from player-specific QDnpc snapshots through MCore services: quest status, short/full description, objective progress, prerequisites, repeatability, cooldown, completion count and rewards (including signed reputation changes). Without QDnpc the journal shows a localized empty message; DMChat still works.
- **Config Reload** — `/dmchat reload` reloads configuration, restarts the tab menu and reconnects the Discord bot; open menu screens are closed.
- **Localized Messages** — Command responses, menu names and lore, mute notices and default join/leave messages follow each player's language chosen with `/language` and come from the shared MCore language files (`plugins/MCore/lang/<code>.yml`, section `dmchat`).
- **Shared Libraries via MCore** — JDA and its dependencies, as well as database access, are provided by [MCore](https://github.com/piratmc1/MCore), so they are not bundled in the DMChat JAR.
- **Metrics** — Reports chat, join/leave, mute, menu, tab-menu, Discord channel-topic and error counters, plus `mutes.active` and `discord.connected` gauges, to MCore's metrics endpoint (`GET /metrics`).

## Requirements

- Paper server compatible with plugin API `26.3`.
- Java 25.
- MCore installed and enabled before DMChat. Use an MCore build that includes JDA.
- SMClass is optional; when installed and enabled, its class statistics are shown in the compass statistics screen.
- QDnpc is optional; when installed and enabled, the quest journal in the compass menu shows the player's quests through QDnpc's public journal API registered in MCore. Without QDnpc, the journal is empty.
- A Discord bot with access to your server and the selected text channel, including **Manage Channels** in that channel to update the channel topic (only needed for the Discord bridge).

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

4. Enable **Message Content Intent** for the bot in the Discord Developer Portal. Make sure the bot can view and send messages in the selected channel and has **Manage Channels** there if you want the channel topic to be updated.
5. Restart the server or run `/dmchat reload`.

To copy a channel ID, enable **Developer Mode** in Discord settings, right-click the channel, and select **Copy Channel ID**. The channel ID must consist of 17–20 digits.

**Security:** Never publish your bot token or commit it to Git. If it is exposed, reset it in the Discord Developer Portal and update your config.

## Permissions

| Permission | Description |
|---|---|
| `dmchat.admin` | Allows using `/dmchat reload` to reload configuration and reconnect the Discord bot. Granted to server operators by default. |
| `dmchat.mute` | Allows using `/mute` and `/unmute` to manage player chat mutes. Granted to server operators by default. |
| `dmchat.mute.bypass` | Allows a player to keep chatting even if they are muted. Granted to server operators by default. |
| `dmchat.menu` | Allows using `/menu`, the `/compass` alias and the menu compass. Granted to all players by default. |

## Commands

| Command | Description | Permission |
|---|---|---|
| `/dmchat reload` | Reloads the config, restarts the tab menu and channel-topic updater, closes open menu screens and reconnects the Discord bot. | `dmchat.admin` |
| `/mute <player> [duration] [reason]` | Mutes a player's chat. Duration examples: `30s`, `30m`, `2h`, `7d`; omit it or use `permanent` (also `perm`) for a permanent mute. | `dmchat.mute` |
| `/unmute <player>` | Removes a player's chat mute and notifies the player if they are online. | `dmchat.mute` |
| `/menu [open\|give]` | Opens the server menu and gives the compass if it is missing (`open`, default), or only gives the compass (`give`). | `dmchat.menu` |
| `/compass` | Alias of `/menu` that gives the menu compass. | `dmchat.menu` |

Notes:

- Durations use one number and one unit: seconds (`s`), minutes (`m`), hours (`h`) or days (`d`), for example `30s`, `30m`, `2h` or `7d`. Compound values like `1d2h` are not recognized as durations. Values that match the pattern but are not positive, such as `0s` or an overflowing number, return `invalid-duration` and leave the mute unchanged.
- If the second argument of `/mute` is not `perm`/`permanent` and does not match a duration pattern, it is treated as the first word of the reason and the mute becomes permanent. For example, `/mute Steve spam in chat` permanently mutes Steve with reason `spam in chat`, and `/mute Steve 30x` permanently mutes Steve with reason `30x`.
- `/mute` and `/unmute` work for online players and for offline players who have played on the server before.
- Mutes block Minecraft chat only; DMChat does not link Minecraft accounts to Discord users.
- `/menu` and `/compass` require `menu.enabled: true`; otherwise the player receives the localized `menu-disabled` message.

## Configuration

Default `plugins/DMChat/config.yml`:

```yaml
discord:
  enabled: true
  token: "YOUR_BOT_TOKEN_HERE"
  channel-id: ""

channel-topic:
  enabled: true
  update-interval-seconds: 300
  template: "Online: {online}/{max} | TPS: {tps} | MSPT: {mspt} | Uptime: {uptime}"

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
    - "&7Have a good game!"

menu:
  enabled: true
  give-on-first-join: true

format:
  minecraft-chat: "&8[&f{player}&8] &7» &f{message}"
  minecraft-to-discord: "**{player}** &7» {message}"
  discord-to-minecraft: "&8[&9Discord&8] &f{user}&7 &7» &f{message}"
```

- `discord.enabled` — enables or disables the Discord bridge. When disabled or misconfigured, DMChat logs a warning and the bridge stays off; the rest of the plugin keeps working.
- `discord.token` — Discord bot token. Must not be empty or `YOUR_BOT_TOKEN_HERE`. Never commit the real token.
- `discord.channel-id` — ID of the text channel used for the bridge (17–20 digits).
- `channel-topic.enabled` — enables or disables updating the Discord channel topic with live metrics. When disabled or when the template is empty, no topic updates are sent.
- `channel-topic.update-interval-seconds` — topic refresh interval in seconds, minimum `60` (default `300`; smaller values fall back to `300` with a warning). Discord rate-limits channel edits (about 2 requests per 10 minutes per channel), so keep this at `300` or higher.
- `channel-topic.template` — plain-text channel topic template (Discord limit: 1024 characters; longer values are truncated with `...`). Available placeholders: `{online}`, `{max}`, `{tps}`, `{tps_5m}`, `{tps_15m}`, `{mspt}`, `{uptime}` and `{metric:<Plugin>.<metric>}` for any counter or gauge from MCore's metrics snapshot (for example `{metric:DMChat.mutes.active}`, `{metric:RPGuard.pending_restores}`). Unknown placeholders are left as-is. The topic is edited only when the rendered text changes, and the bot needs the **Manage Channels** permission.
- `chat.minecraft-to-discord` — forwards Minecraft chat to Discord.
- `chat.discord-to-minecraft` — forwards Discord messages from the selected channel to Minecraft.
- `join-leave.to-minecraft` — shows join/leave messages in Minecraft.
- `join-leave.to-discord` — sends join/leave notifications to Discord.
- `join-leave.join.*` and `join-leave.leave.*` — optional custom `minecraft` and `discord` formats for join and leave messages. Available placeholder: `{player}`. Minecraft formats support `&` color codes. Leave a format empty to use the localized message from `plugins/MCore/lang/<code>.yml` (in Minecraft, each viewer sees the message in their own `/language`; in Discord, the MCore default language is used).
- `tab-menu.enabled` — enables or disables the player-list header and footer.
- `tab-menu.update-interval` — refresh interval in ticks (20 ticks = 1 second, minimum `1`; smaller values fall back to `20` with a warning).
- `tab-menu.header` and `tab-menu.footer` — lines above and below the vanilla player list. Each can be a YAML list or a single string (split by line breaks); `&` color codes are supported. Available placeholders: `{player}`, `{online}`, `{max}`; unknown placeholders are left as-is.
- `menu.enabled` — enables or disables the compass menu, `/menu` and `/compass`.
- `menu.give-on-first-join` — gives the menu compass to a player when they join for the first time (once per player, tracked by the PDC flag `dmchat:menu-compass-received`).
- `format.minecraft-chat` — in-game chat format. Available placeholders: `{player}`, `{message}`.
- `format.minecraft-to-discord` — Minecraft-to-Discord chat format (Discord Markdown; `&` color codes are not converted). Available placeholders: `{player}`, `{message}`.
- `format.discord-to-minecraft` — Discord-to-Minecraft format. Available placeholders: `{user}`, `{message}`.

Details and limitations:

- `&` color codes are supported in in-game formats, the tab menu and `join-leave.*.minecraft`. They are not converted for messages sent to Discord.
- If `format.minecraft-to-discord` or `format.discord-to-minecraft` is missing from the config, built-in fallbacks are used: `**{player}**: {message}` and `&8[&9Discord&8] &f{user}&7: &f{message}`.
- Discord messages are escaped (`@` becomes `@` followed by a zero-width space) and truncated to 2000 characters. Messages from bots, webhooks and other channels are ignored; attachments and embeds are not forwarded.
- `/dmchat reload` re-reads `config.yml`, reconnects the Discord bot (so `discord.*` and `format.discord-to-minecraft` are applied again), restarts the channel-topic updater and the tab menu and closes open menu screens. Permissions and the SMClass/QDnpc provider choice are set only when DMChat is enabled; enabling SMClass or QDnpc later requires a server restart.
- Command responses, menu item names/lore, quest-journal texts and mute notices are always localized through MCore and cannot be overridden in `config.yml`. DMChat does not read `messages.*` entries; edit `plugins/MCore/lang/<code>.yml` (section `dmchat`) or add a language file there instead.

The menu compass is bound to the player and dropping it is cancelled. Right-clicking it (in either hand) opens the menu. Open menus cancel all clicks and drags; there is no way to take items out of them. The first-join compass is given once per player; `/menu`, `/menu give` or `/compass` gives it again if it was lost. Without SMClass or a selected class, the statistics screen shows localized empty values; its reputation lines are read from MCore for every track configured in `MCore/config.yml` (the built-in `default` track uses `-1500..1500` with `0` by default). Without QDnpc, the quest journal shows the localized empty message.

Muted players cannot send Minecraft chat (their messages are cancelled and not forwarded to Discord) unless they have `dmchat.mute.bypass`. Muted players receive a notice with the remaining duration and reason when they try to chat and when they join the server; when muted while online, they receive the notice immediately. Mute entries are stored in `plugins/MCore/mcore.db` (table `dmchat_mutes`) through MCore, so they survive restarts and reloads.

## Documentation

Detailed documentation has not been published yet. It is planned to be published on the PiratMC website later.

## Compatibility

- Minecraft server software: Paper
- Platform: Bukkit / Paper plugin API 26.3 (Adventure Components)
- Storage: shared MCore SQLite database (`plugins/MCore/mcore.db`, table `dmchat_mutes`)
- Optional integrations: `SMClass` (class statistics) and `QDnpc` (read-only quest journal via `MCore.services()`), both declared as `softdepend`
- Developed primarily for the Minecraft and Paper version used by the PiratMC server. Compatibility with other versions is not guaranteed.

## Purpose

DMChat was created for the PiratMC server to connect its Minecraft chat with Discord, keep both communities in sync, announce player joins and leaves in both places, and give players an in-game compass menu with their class statistics and quest journal.

## Build

Java 25 and Gradle are required. MCore, SMClass and QDnpc are separate repositories; clone all projects side by side and build MCore first, then SMClass and QDnpc, then DMChat:

```bash
git clone https://github.com/piratmc1/MCore.git
git clone <SMClass-repository-URL>
git clone <QDnpc-repository-URL>
git clone <DMChat-repository-URL>

cd MCore
gradle build

cd ../SMClass
gradle build

cd ../QDnpc
gradle build

cd ../DMChat
gradle build
```

The DMChat JAR is created in `build/libs/`. Install the MCore JAR and the DMChat JAR on your server. The SMClass and QDnpc JARs are optional at runtime; install them as well to show class statistics and the quest journal in the compass menu. DMChat compiles against `MCore-1.0.0.jar`, `SMClass-1.0.0.jar` and `QDnpc-1.0-SNAPSHOT.jar` as `compileOnly`, so all three must be built before DMChat.

## License

See the repository's license file for usage and distribution terms.

Created and maintained by Date44.

Copyright (c) 2026 Date44.

Licensed under the GNU General Public License v3.0.
See [LICENSE](LICENSE) for details.
