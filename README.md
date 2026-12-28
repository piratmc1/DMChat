# DMChat

**DMChat** is a plugin that bridges a Paper Minecraft server chat with a Discord text channel. Player messages are sent to Discord, messages from the selected Discord channel are shown in-game, and player join/leave notifications can be sent to both sides.

## Features

- **Two-Way Chat Bridging** — Forwards Minecraft chat to Discord and Discord messages to Minecraft.
- **Join and Leave Notifications** — Configurable notifications in Minecraft and Discord.
- **Configurable Formats** — Customize chat and join/leave message formats in `config.yml`.
- **Configurable Tab Header and Footer** — Customize the player-list header and footer in `config.yml`. The vanilla player list stays untouched between them.
- **Compass Menu** — On first join players receive a menu compass; right-clicking it opens a menu with a **Statistics** button showing the player's SMClass class statistics (class, health, defense, damage, speed, range, combat type and online count) and a **Quests** button. Players can also get the compass with `/menu give` or the `/compass` alias.
- **Quest Journal Screen** — When QDnpc is installed and enabled, the **Quests** button opens a paginated, read-only quest journal with each quest's name, short description, status (unavailable, available, active, ready to turn in, turned in or cooldown), current objective progress, prerequisites, repeatability and cooldown; clicking a quest opens a detail screen with the full description, conditions, progress and rewards. The journal is built from player-specific snapshots through MCore services, so DMChat does not depend on QDnpc internals and still works without QDnpc.
- **Config Reload** — Reload settings, the tab menu and reconnect the Discord bot with `/dmchat reload`.
- **Player Chat Mute** — Temporarily or permanently mute individual players with `/mute` and `/unmute`. Mutes are persisted in the shared MCore database and survive restarts.
- **Localized Messages** — Command responses, menu names, mute notices and default join/leave messages follow each player's language chosen with `/language` and come from the shared MCore language files (`plugins/MCore/lang/<code>.yml`, section `dmchat`).
- **Shared Libraries via MCore** — JDA and its dependencies, as well as database access, are provided by [MCore](https://github.com/piratmc1/MCore), so they are not bundled in the DMChat JAR.

## Requirements

- Paper server compatible with plugin API `26.3`.
- Java 25.
- MCore installed and enabled before DMChat. Use an MCore build that includes JDA.
- SMClass is optional; when installed and enabled, its class statistics are shown in the compass statistics screen.
- QDnpc is optional; when installed and enabled, the quest journal in the compass menu shows the player's quests through QDnpc's public journal API registered in MCore. Without QDnpc, the journal is empty.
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
| `dmchat.menu` | Allows using `/menu`, the `/compass` alias and the menu compass. Granted to all players by default. |

## Commands

| Command | Description | Permission |
|---|---|---|
| `/dmchat reload` | Reloads the config and reconnects the Discord bot. | `dmchat.admin` |
| `/mute <player> [duration] [reason]` | Mutes a player's chat. Duration examples: `30s`, `30m`, `2h`, `7d`; omit or use `permanent` (also `perm`) for a permanent mute. | `dmchat.mute` |
| `/unmute <player>` | Removes a player's chat mute. | `dmchat.mute` |
| `/menu [open\|give]` | Opens the server menu and ensures the menu compass is in the inventory (`open`, default), or gives the compass (`give`). | `dmchat.menu` |
| `/compass` | Alias of `/menu` that gives the menu compass. | `dmchat.menu` |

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
    - "&7Have a good game!"

menu:
  enabled: true
  give-on-first-join: true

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
- `tab-menu.enabled` — enables or disables the player list header and footer.
- `tab-menu.update-interval` — refresh interval in ticks (20 ticks = 1 second, minimum `1`).
- `tab-menu.header` and `tab-menu.footer` — lines above and below the vanilla player list. Each can be a YAML list or a single string with `&` color codes. Available placeholders: `{player}`, `{online}`, `{max}`.
- `menu.enabled` — enables or disables the compass menu and `/menu`.
- `menu.give-on-first-join` — gives the menu compass to a player when they join for the first time.
- `format.minecraft-chat` — in-game chat format. Available placeholders: `{player}`, `{message}`.
- `format.minecraft-to-discord` — Minecraft-to-Discord chat format. Available placeholders: `{player}`, `{message}`.
- `format.discord-to-minecraft` — Discord-to-Minecraft format. Available placeholders: `{user}`, `{message}`.

Minecraft color codes using `&` are supported in in-game formats and the tab menu. Set `join-leave.to-minecraft` or `join-leave.to-discord` to `false` to disable join/leave notifications on the corresponding side. Empty formats fall back to the localized messages from the shared MCore language files; older configs without the `join-leave` section also use those localized messages. Command responses, menu item names and mute notices are always localized and do not need config entries. Changes to `format.discord-to-minecraft`, `tab-menu` and `menu` apply after `/dmchat reload`, which reconnects the Discord bot and restarts the tab menu task. The tab menu only renders the header and footer; the player list between them stays vanilla.

The menu compass is bound to the player and cannot be dropped. Right-clicking it opens the menu. The **Statistics** button opens a screen with the player's SMClass class, class ID, combat type, ranged flag, health, defense, damage, speed, range, online count and compact stats summary. Without SMClass or a selected class, the screen shows the localized no-class and empty values. The **Quests** button opens the quest journal screen: up to 45 quests are shown per page with navigation buttons, and selecting a quest opens a read-only detail screen. With QDnpc installed, the screens show the player's current status, objective progress, prerequisites, repeatability, cooldown, completion count and rewards; without QDnpc, the list shows the localized empty message. The first-join compass is given once per player; `/menu`, `/menu give` or `/compass` gives it again if it was lost.

Muted players cannot send Minecraft chat (their messages are cancelled and not forwarded to Discord) unless they have `dmchat.mute.bypass`. Muted players receive a notice with the remaining duration and reason when they try to chat and when they join the server. Mute entries are stored in `plugins/MCore/mcore.db` (table `dmchat_mutes`) through MCore, so they survive restarts and reloads.

## Compatibility

- Minecraft server software: Paper
- Platform: Bukkit / Paper plugin API (Adventure)
- Storage: shared MCore SQLite database (`plugins/MCore/mcore.db`)
- Optional integrations: `SMClass` (class statistics) and `QDnpc` (read-only quest journal via MCore services), both declared as `softdepend`
- Developed primarily for the Minecraft and Paper version used by the PiratMC server. Compatibility with other versions is not guaranteed.

## Purpose

DMChat was created for the PiratMC server to connect its Minecraft chat with Discord, keep both communities in sync, and announce player joins and leaves in both places.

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

The DMChat JAR is created in `build/libs/`. Install the MCore JAR and the DMChat JAR on your server. The SMClass and QDnpc JARs are optional at runtime; install them as well to show class statistics and the quest journal in the compass menu. DMChat compiles against the SMClass and QDnpc JARs as `compileOnly`, so both must be built before DMChat.

## License

See the repository's license file for usage and distribution terms.

Created and maintained by Date44.

Copyright (c) 2026 Date44.

Licensed under the GNU General Public License v3.0.
See [LICENSE](LICENSE) for details.
