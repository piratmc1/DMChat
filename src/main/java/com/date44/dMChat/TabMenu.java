package com.date44.dMChat;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.scheduler.BukkitTask;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Renders a configurable player list (tab menu). Header and footer are
 * rendered for each viewer; player cells include SMClass class statistics
 * when SMClass is available.
 */
final class TabMenu implements Listener {
    private static final LegacyComponentSerializer LEGACY_SERIALIZER =
            LegacyComponentSerializer.legacyAmpersand();
    private static final String CONFIG_PATH = "tab-menu";
    private static final int DEFAULT_UPDATE_INTERVAL_TICKS = 20;
    private static final Pattern PLACEHOLDER_PATTERN = Pattern.compile("\\{([a-z_]+)}");

    private static final String DEFAULT_PLAYER_FORMAT =
            "{stats} &f{player} &e{class_symbol} &r{class}";
    private static final List<String> DEFAULT_HEADER = List.of(
            "&7You are playing on &b&lPIRATMC",
            "&a&lPlayers &f({online}) &8» &b&lInfo");
    private static final List<String> DEFAULT_FOOTER = List.of(
            "&8&m                                        ",
            "&6&lProfile: &r&f{player}",
            "&7Class: &r{class} &8(&f{class_id}&8) &8| &7Combat: &f{combat} &e{class_symbol}",
            "&7HP: &f{health} &8| &7DEF: &f{defense} &8| &7DMG: &f{damage} &8| &7SPD: &f{speed} &8| &7RNG: &f{range}");

    private final DMChat plugin;
    private final ClassProfileProvider classProfiles;

    private TabMenuSettings settings = TabMenuSettings.disabled();
    private BukkitTask updateTask;
    private boolean active;
    private boolean showingHeaderFooter;
    private boolean showingPlayerNames;

    TabMenu(DMChat plugin, ClassProfileProvider classProfiles) {
        this.plugin = plugin;
        this.classProfiles = classProfiles;
    }

    void reload() {
        stop();
        settings = readSettings(plugin.getConfig());
        if (!settings.enabled()) {
            return;
        }
        active = true;
        updateAll();
        updateTask = Bukkit.getScheduler().runTaskTimer(
                plugin,
                this::updateAll,
                settings.updateIntervalTicks(),
                settings.updateIntervalTicks());
    }

    void stop() {
        if (updateTask != null) {
            updateTask.cancel();
            updateTask = null;
        }
        active = false;
        restorePlayerNames();
        restoreHeaderAndFooter();
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        scheduleUpdate();
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        scheduleUpdate();
    }

    private void scheduleUpdate() {
        if (active) {
            Bukkit.getScheduler().runTask(plugin, this::updateAll);
        }
    }

    private void updateAll() {
        if (!active) {
            return;
        }
        List<Player> onlinePlayers = List.copyOf(Bukkit.getOnlinePlayers());
        for (Player player : onlinePlayers) {
            applyPlayerListName(player);
        }
        for (Player viewer : onlinePlayers) {
            applyHeaderAndFooter(viewer);
        }
    }

    private void restorePlayerNames() {
        if (!showingPlayerNames) {
            return;
        }
        showingPlayerNames = false;
        for (Player player : Bukkit.getOnlinePlayers()) {
            player.playerListName(null);
        }
    }

    private void restoreHeaderAndFooter() {
        if (!showingHeaderFooter) {
            return;
        }
        showingHeaderFooter = false;
        for (Player player : Bukkit.getOnlinePlayers()) {
            player.sendPlayerListHeaderAndFooter(Component.empty(), Component.empty());
        }
    }

    private void applyPlayerListName(Player player) {
        String format = settings.playerFormat();
        if (format.isBlank()) {
            return;
        }
        showingPlayerNames = true;
        player.playerListName(render(format, player, classProfiles.profileFor(player)));
    }

    private void applyHeaderAndFooter(Player viewer) {
        SmClassProfile profile = classProfiles.profileFor(viewer);
        Component header = renderLines(settings.header(), viewer, profile);
        Component footer = renderLines(settings.footer(), viewer, profile);
        showingHeaderFooter = true;
        viewer.sendPlayerListHeaderAndFooter(header, footer);
    }

    private Component renderLines(List<String> lines, Player viewer, SmClassProfile profile) {
        if (lines.isEmpty()) {
            return Component.empty();
        }
        Component result = Component.empty();
        for (int index = 0; index < lines.size(); index++) {
            if (index > 0) {
                result = result.append(Component.newline());
            }
            result = result.append(render(lines.get(index), viewer, profile));
        }
        return result;
    }

    private Component render(String template, Player player, SmClassProfile profile) {
        return LEGACY_SERIALIZER.deserialize(fillPlaceholders(template, player, profile));
    }

    private String fillPlaceholders(String template, Player player, SmClassProfile profile) {
        Map<String, String> values = placeholderValues(player, profile);
        Matcher matcher = PLACEHOLDER_PATTERN.matcher(template);
        StringBuilder result = new StringBuilder();
        while (matcher.find()) {
            String placeholder = matcher.group();
            String replacement = values.getOrDefault(placeholder, placeholder);
            matcher.appendReplacement(result, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(result);
        return result.toString();
    }

    private Map<String, String> placeholderValues(Player player, SmClassProfile profile) {
        Map<String, String> values = new LinkedHashMap<>();
        values.put("{player}", player.getName());
        values.put("{online}", Integer.toString(Bukkit.getOnlinePlayers().size()));
        values.put("{max}", Integer.toString(Bukkit.getMaxPlayers()));
        values.put("{class}", classText(player, profile));
        values.put("{class_id}", profile.classId());
        values.put("{health}", formatNumber(profile.health()));
        values.put("{defense}", formatNumber(profile.defense()));
        values.put("{damage}", formatNumber(profile.damage()));
        values.put("{speed}", formatNumber(profile.speed()));
        values.put("{range}", formatNumber(profile.range()));
        values.put("{combat}", combatText(player, profile));
        values.put("{ranged}", Boolean.toString(profile.ranged()));
        values.put("{stats}", statsText(profile));
        values.put("{class_symbol}", classSymbol(profile));
        return values;
    }

    private static String statsText(SmClassProfile profile) {
        return "&8[&c❤" + formatNumber(profile.health())
                + "&9❈" + formatNumber(profile.defense())
                + "&6⚔" + formatNumber(profile.damage())
                + "&a➤" + formatNumber(profile.speed())
                + "&d◎" + formatNumber(profile.range())
                + "&8]";
    }

    private static String classSymbol(SmClassProfile profile) {
        if (!profile.hasClass()) {
            return "&7•";
        }
        return profile.ranged() ? "&b✦" : "&c⚔";
    }

    private String classText(Player player, SmClassProfile profile) {
        if (profile.hasClass()) {
            return profile.displayName();
        }
        return plugin.localization().text(player, "dmchat", "tab-no-class");
    }

    private String combatText(Player player, SmClassProfile profile) {
        if (!profile.hasClass()) {
            return "";
        }
        return plugin.localization().text(
                player, "smclass", profile.ranged() ? "ranged" : "melee");
    }

    private static String formatNumber(double value) {
        if (value == Math.rint(value)) {
            return String.valueOf((long) value);
        }
        return String.format(Locale.ROOT, "%.1f", value);
    }

    private TabMenuSettings readSettings(FileConfiguration config) {
        boolean enabled = config.getBoolean(CONFIG_PATH + ".enabled", true);
        int updateIntervalTicks = readUpdateInterval(config);
        List<String> header = readLines(config, CONFIG_PATH + ".header", DEFAULT_HEADER);
        List<String> footer = readLines(config, CONFIG_PATH + ".footer", DEFAULT_FOOTER);
        String playerFormat = config.getString(
                CONFIG_PATH + ".player-format", DEFAULT_PLAYER_FORMAT);
        return new TabMenuSettings(
                enabled,
                updateIntervalTicks,
                header,
                footer,
                playerFormat == null ? "" : playerFormat);
    }

    private int readUpdateInterval(FileConfiguration config) {
        String path = CONFIG_PATH + ".update-interval";
        int interval = config.getInt(path, DEFAULT_UPDATE_INTERVAL_TICKS);
        if (interval >= 1) {
            return interval;
        }
        plugin.getLogger().warning("tab-menu.update-interval must be at least 1 tick; using "
                + DEFAULT_UPDATE_INTERVAL_TICKS + ".");
        return DEFAULT_UPDATE_INTERVAL_TICKS;
    }

    private static List<String> readLines(
            FileConfiguration config, String path, List<String> fallback) {
        if (!config.contains(path)) {
            return fallback;
        }
        if (config.isList(path)) {
            return List.copyOf(config.getStringList(path));
        }
        String value = config.getString(path);
        if (value == null || value.isBlank()) {
            return List.of();
        }
        return List.of(value.split("\\R"));
    }

    private record TabMenuSettings(
            boolean enabled,
            int updateIntervalTicks,
            List<String> header,
            List<String> footer,
            String playerFormat) {

        static TabMenuSettings disabled() {
            return new TabMenuSettings(false, DEFAULT_UPDATE_INTERVAL_TICKS, List.of(), List.of(), "");
        }
    }
}
