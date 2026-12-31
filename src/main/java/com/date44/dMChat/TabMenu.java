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
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Renders the configurable player-list header and footer. The vanilla player
 * list stays untouched between them.
 */
final class TabMenu implements Listener {
    private static final LegacyComponentSerializer LEGACY_SERIALIZER =
            LegacyComponentSerializer.legacyAmpersand();
    private static final String CONFIG_PATH = "tab-menu";
    private static final int DEFAULT_UPDATE_INTERVAL_TICKS = 20;
    private static final Pattern PLACEHOLDER_PATTERN = Pattern.compile("\\{([a-z_]+)}");

    private static final List<String> DEFAULT_HEADER = List.of(
            "&7You are playing on &b&lPIRATMC");
    private static final List<String> DEFAULT_FOOTER = List.of(
            "&8&m                                        ",
            "&7Have a good game!");

    private final DMChat plugin;

    private TabMenuSettings settings = TabMenuSettings.disabled();
    private BukkitTask updateTask;
    private boolean active;
    private boolean showingHeaderFooter;

    TabMenu(DMChat plugin) {
        this.plugin = plugin;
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
        plugin.count("tab_menu.updates");
        for (Player viewer : Bukkit.getOnlinePlayers()) {
            applyHeaderAndFooter(viewer);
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

    private void applyHeaderAndFooter(Player viewer) {
        Component header = renderLines(settings.header(), viewer);
        Component footer = renderLines(settings.footer(), viewer);
        showingHeaderFooter = true;
        viewer.sendPlayerListHeaderAndFooter(header, footer);
    }

    private Component renderLines(List<String> lines, Player viewer) {
        if (lines.isEmpty()) {
            return Component.empty();
        }
        Component result = Component.empty();
        for (int index = 0; index < lines.size(); index++) {
            if (index > 0) {
                result = result.append(Component.newline());
            }
            result = result.append(render(lines.get(index), viewer));
        }
        return result;
    }

    private Component render(String template, Player player) {
        return LEGACY_SERIALIZER.deserialize(fillPlaceholders(template, player));
    }

    private String fillPlaceholders(String template, Player player) {
        Map<String, String> values = placeholderValues(player);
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

    private Map<String, String> placeholderValues(Player player) {
        Map<String, String> values = new LinkedHashMap<>();
        values.put("{player}", player.getName());
        values.put("{online}", Integer.toString(Bukkit.getOnlinePlayers().size()));
        values.put("{max}", Integer.toString(Bukkit.getMaxPlayers()));
        return values;
    }

    private TabMenuSettings readSettings(FileConfiguration config) {
        boolean enabled = config.getBoolean(CONFIG_PATH + ".enabled", true);
        int updateIntervalTicks = readUpdateInterval(config);
        List<String> header = readLines(config, CONFIG_PATH + ".header", DEFAULT_HEADER);
        List<String> footer = readLines(config, CONFIG_PATH + ".footer", DEFAULT_FOOTER);
        return new TabMenuSettings(enabled, updateIntervalTicks, header, footer);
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
            List<String> footer) {

        static TabMenuSettings disabled() {
            return new TabMenuSettings(
                    false,
                    DEFAULT_UPDATE_INTERVAL_TICKS,
                    List.of(),
                    List.of());
        }
    }
}
