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

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Renders a configurable player list (tab menu). Header and footer are
 * rendered for each viewer; player cells include SMClass class statistics
 * when SMClass is available. When PacketEvents is available and columns are
 * configured, the player list is rendered with per-viewer virtual entries.
 */
final class TabMenu implements Listener {
    private static final LegacyComponentSerializer LEGACY_SERIALIZER =
            LegacyComponentSerializer.legacyAmpersand();
    private static final String CONFIG_PATH = "tab-menu";
    private static final int DEFAULT_UPDATE_INTERVAL_TICKS = 20;
    private static final int DEFAULT_ROWS = 20;
    private static final int MAX_ROWS = 20;
    private static final Pattern PLACEHOLDER_PATTERN = Pattern.compile("\\{([a-z_]+)}");

    private static final String DEFAULT_PLAYER_FORMAT =
            "{stats} &f{player} &e{class_symbol} &r{class}";
    private static final List<String> DEFAULT_HEADER = List.of(
            "&7You are playing on &b&lPIRATMC");
    private static final List<String> DEFAULT_FOOTER = List.of(
            "&8&m                                        ",
            "&7Profile: &f{player} &8| &7Class: &r{class} &8| &7Combat: &f{combat} &e{class_symbol}");
    private static final List<List<String>> DEFAULT_COLUMNS = List.of(
            List.of(
                    "&a&lPlayers &f({online})",
                    "{players}"),
            List.of(
                    "&a&lProfile &f({player})",
                    "&7Class: &r{class}",
                    "&7Combat: &f{combat}",
                    "&7Symbol: &r{class_symbol}",
                    "",
                    "&a&lStats",
                    "&7HP: &c{health}",
                    "&7DEF: &9{defense}",
                    "&7DMG: &6{damage}",
                    "&7SPD: &a{speed}",
                    "&7RNG: &d{range}"),
            List.of(
                    "&a&lInfo",
                    "&7Server: &bPiratMC",
                    "&7Online: &f{online}&7/&f{max}",
                    "&7Your class: &r{class}",
                    "&7Class ID: &f{class_id}"),
            List.of(
                    "&a&lOverview",
                    "&7Stats: &r{stats}",
                    "&7Ranged: &f{ranged}",
                    "",
                    "&7You are playing on",
                    "&b&lPIRATMC"));

    private final DMChat plugin;
    private final ClassProfileProvider classProfiles;
    private final VirtualTabList virtualTabList;

    private TabMenuSettings settings = TabMenuSettings.disabled();
    private BukkitTask updateTask;
    private boolean active;
    private boolean showingHeaderFooter;
    private boolean showingPlayerNames;

    TabMenu(DMChat plugin, ClassProfileProvider classProfiles, VirtualTabList virtualTabList) {
        this.plugin = plugin;
        this.classProfiles = classProfiles;
        this.virtualTabList = virtualTabList;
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
        if (virtualTabList != null) {
            virtualTabList.restoreAll();
        }
        restorePlayerNames();
        restoreHeaderAndFooter();
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        scheduleUpdate();
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        if (virtualTabList != null) {
            virtualTabList.forget(event.getPlayer().getUniqueId());
        }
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
        if (virtualTabList != null && !settings.columns().isEmpty()) {
            for (Player viewer : onlinePlayers) {
                virtualTabList.send(viewer, buildVirtualCells(viewer, onlinePlayers));
                applyHeaderAndFooter(viewer);
            }
            return;
        }
        for (Player player : onlinePlayers) {
            applyPlayerListName(player);
        }
        for (Player viewer : onlinePlayers) {
            applyHeaderAndFooter(viewer);
        }
    }

    private List<VirtualTabList.Cell> buildVirtualCells(Player viewer, List<Player> onlinePlayers) {
        int columnCount = settings.columns().size();
        int rows = effectiveRows(columnCount, settings.rows());
        SmClassProfile viewerProfile = classProfiles.profileFor(viewer);
        List<Player> sortedPlayers = onlinePlayers.stream()
                .sorted(Comparator.comparing(Player::getName, String.CASE_INSENSITIVE_ORDER))
                .toList();
        List<VirtualTabList.Cell> cells = new ArrayList<>(columnCount * rows);
        for (List<String> column : settings.columns()) {
            List<VirtualTabList.Cell> columnCells = new ArrayList<>(rows);
            for (String line : column) {
                if (isPlayersPlaceholder(line)) {
                    for (Player target : sortedPlayers) {
                        columnCells.add(VirtualTabList.Cell.player(
                                renderPlayerCell(target), target.getUniqueId()));
                    }
                } else if (line == null || line.isBlank()) {
                    columnCells.add(VirtualTabList.Cell.blank());
                } else {
                    columnCells.add(VirtualTabList.Cell.text(render(line, viewer, viewerProfile)));
                }
            }
            if (columnCells.size() > rows) {
                columnCells = new ArrayList<>(columnCells.subList(0, rows));
            }
            while (columnCells.size() < rows) {
                columnCells.add(VirtualTabList.Cell.blank());
            }
            cells.addAll(columnCells);
        }
        return cells;
    }

    private Component renderPlayerCell(Player target) {
        String format = settings.playerFormat();
        if (format.isBlank()) {
            return Component.text(target.getName());
        }
        return render(format, target, classProfiles.profileFor(target));
    }

    private static boolean isPlayersPlaceholder(String line) {
        return line != null && line.trim().equals("{players}");
    }

    private static int effectiveRows(int columnCount, int requestedRows) {
        int rows = Math.max(1, Math.min(MAX_ROWS, requestedRows));
        while (rows < MAX_ROWS && renderedColumns(columnCount * rows) != columnCount) {
            rows++;
        }
        return rows;
    }

    private static int renderedColumns(int entryCount) {
        if (entryCount <= 0) {
            return 0;
        }
        int columns = 1;
        int rows = entryCount;
        while (rows > MAX_ROWS) {
            columns++;
            rows = (entryCount + columns - 1) / columns;
        }
        return columns;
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
        List<List<String>> columns = readColumns(config);
        int rows = readRows(config);
        return new TabMenuSettings(
                enabled,
                updateIntervalTicks,
                header,
                footer,
                playerFormat == null ? "" : playerFormat,
                columns,
                rows);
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

    private int readRows(FileConfiguration config) {
        String path = CONFIG_PATH + ".rows";
        int rows = config.getInt(path, DEFAULT_ROWS);
        if (rows < 1) {
            plugin.getLogger().warning("tab-menu.rows must be at least 1; using "
                    + DEFAULT_ROWS + ".");
            return DEFAULT_ROWS;
        }
        if (rows > MAX_ROWS) {
            plugin.getLogger().warning("tab-menu.rows cannot exceed " + MAX_ROWS
                    + "; using " + MAX_ROWS + ".");
            return MAX_ROWS;
        }
        return rows;
    }

    private List<List<String>> readColumns(FileConfiguration config) {
        String path = CONFIG_PATH + ".columns";
        if (!config.contains(path)) {
            return DEFAULT_COLUMNS;
        }
        List<?> rawColumns = config.getList(path);
        if (rawColumns == null) {
            return DEFAULT_COLUMNS;
        }
        if (rawColumns.isEmpty()) {
            return List.of();
        }
        List<List<String>> columns = new ArrayList<>();
        for (Object rawColumn : rawColumns) {
            if (rawColumn instanceof List<?> rawLines) {
                List<String> lines = new ArrayList<>(rawLines.size());
                for (Object rawLine : rawLines) {
                    lines.add(rawLine == null ? "" : String.valueOf(rawLine));
                }
                columns.add(List.copyOf(lines));
            } else if (rawColumn instanceof String line) {
                columns.add(List.of(line));
            }
        }
        if (columns.isEmpty()) {
            plugin.getLogger().warning("tab-menu.columns is malformed; using defaults.");
            return DEFAULT_COLUMNS;
        }
        return List.copyOf(columns);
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
            String playerFormat,
            List<List<String>> columns,
            int rows) {

        static TabMenuSettings disabled() {
            return new TabMenuSettings(
                    false,
                    DEFAULT_UPDATE_INTERVAL_TICKS,
                    List.of(),
                    List.of(),
                    "",
                    List.of(),
                    DEFAULT_ROWS);
        }
    }
}
