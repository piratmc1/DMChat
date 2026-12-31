package com.date44.dMChat;

import com.date44.mCore.Metrics;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.scheduler.BukkitTask;

import java.lang.management.ManagementFactory;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Periodically renders the configured Discord channel topic from server and
 * MCore metrics and asks the Discord bridge to apply it.
 */
final class ChannelTopicUpdater {
    static final String CONFIG_PATH = "channel-topic";
    static final String DEFAULT_TEMPLATE =
            "Online: {online}/{max} | TPS: {tps} | MSPT: {mspt} | Uptime: {uptime}";
    static final int DEFAULT_UPDATE_INTERVAL_SECONDS = 300;
    static final int MIN_UPDATE_INTERVAL_SECONDS = 60;
    private static final int TICKS_PER_SECOND = 20;
    private static final String METRIC_PREFIX = "metric:";
    private static final Pattern PLACEHOLDER_PATTERN = Pattern.compile("\\{([^{}]+)}");

    private final DMChat plugin;

    private BukkitTask updateTask;
    private boolean active;
    private String template;

    ChannelTopicUpdater(DMChat plugin) {
        this.plugin = plugin;
    }

    void reload() {
        stop();
        FileConfiguration config = plugin.getConfig();
        if (!config.getBoolean(CONFIG_PATH + ".enabled", true)) {
            return;
        }
        String configuredTemplate = config.getString(CONFIG_PATH + ".template", DEFAULT_TEMPLATE);
        if (configuredTemplate == null || configuredTemplate.isBlank()) {
            plugin.getLogger().warning(
                    "channel-topic.template is empty; Discord channel topic updates are disabled.");
            return;
        }
        template = configuredTemplate;
        int intervalSeconds = readIntervalSeconds(config);
        long intervalTicks = intervalSeconds * (long) TICKS_PER_SECOND;
        active = true;
        updateNow();
        updateTask = Bukkit.getScheduler().runTaskTimer(
                plugin, this::updateNow, intervalTicks, intervalTicks);
    }

    void stop() {
        if (updateTask != null) {
            updateTask.cancel();
            updateTask = null;
        }
        active = false;
        template = null;
    }

    /**
     * Called from the JDA thread once the configured channel is resolved.
     */
    void onChannelReady() {
        if (active) {
            Bukkit.getScheduler().runTask(plugin, this::updateNow);
        }
    }

    private void updateNow() {
        if (!active || template == null) {
            return;
        }
        DiscordBridge bridge = plugin.discordBridge();
        if (bridge == null) {
            return;
        }
        bridge.updateChannelTopic(render(template));
    }

    private String render(String currentTemplate) {
        Map<String, String> values = placeholderValues(currentTemplate);
        Matcher matcher = PLACEHOLDER_PATTERN.matcher(currentTemplate);
        StringBuilder result = new StringBuilder();
        while (matcher.find()) {
            String placeholder = matcher.group();
            String replacement = values.getOrDefault(placeholder, placeholder);
            matcher.appendReplacement(result, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(result);
        return result.toString();
    }

    private Map<String, String> placeholderValues(String currentTemplate) {
        Map<String, String> values = new LinkedHashMap<>();
        double[] tps = Bukkit.getTPS();
        values.put("{online}", Integer.toString(Bukkit.getOnlinePlayers().size()));
        values.put("{max}", Integer.toString(Bukkit.getMaxPlayers()));
        values.put("{tps}", formatDecimal(valueAt(tps, 0)));
        values.put("{tps_5m}", formatDecimal(valueAt(tps, 1)));
        values.put("{tps_15m}", formatDecimal(valueAt(tps, 2)));
        values.put("{mspt}", formatDecimal(Bukkit.getAverageTickTime()));
        values.put(
                "{uptime}",
                formatUptime(ManagementFactory.getRuntimeMXBean().getUptime()));

        if (!currentTemplate.contains("{metric:")) {
            return values;
        }
        Map<String, Metrics.PluginMetrics> snapshot = plugin.metricsSnapshot();
        for (Map.Entry<String, Metrics.PluginMetrics> pluginEntry : snapshot.entrySet()) {
            String prefix = "{" + METRIC_PREFIX + pluginEntry.getKey() + ".";
            for (Map.Entry<String, Long> counter : pluginEntry.getValue().counters().entrySet()) {
                values.put(prefix + counter.getKey() + "}", Long.toString(counter.getValue()));
            }
            for (Map.Entry<String, Double> gauge : pluginEntry.getValue().gauges().entrySet()) {
                values.put(prefix + gauge.getKey() + "}", formatMetric(gauge.getValue()));
            }
        }
        return values;
    }

    private int readIntervalSeconds(FileConfiguration config) {
        int interval = config.getInt(
                CONFIG_PATH + ".update-interval-seconds",
                DEFAULT_UPDATE_INTERVAL_SECONDS);
        if (interval >= MIN_UPDATE_INTERVAL_SECONDS) {
            return interval;
        }
        plugin.getLogger().warning(
                "channel-topic.update-interval-seconds must be at least "
                        + MIN_UPDATE_INTERVAL_SECONDS + " seconds; using "
                        + DEFAULT_UPDATE_INTERVAL_SECONDS + ".");
        return DEFAULT_UPDATE_INTERVAL_SECONDS;
    }

    private static double valueAt(double[] values, int index) {
        if (values == null || index < 0 || index >= values.length) {
            return 0.0;
        }
        double value = values[index];
        return Double.isFinite(value) ? value : 0.0;
    }

    private static String formatDecimal(double value) {
        if (!Double.isFinite(value)) {
            return "0.0";
        }
        return String.format(Locale.ROOT, "%.1f", value);
    }

    private static String formatMetric(double value) {
        if (!Double.isFinite(value)) {
            return "0";
        }
        if (value == Math.rint(value) && Math.abs(value) < 1.0e15) {
            return Long.toString((long) value);
        }
        String formatted = String.format(Locale.ROOT, "%.2f", value);
        int end = formatted.length();
        while (end > 0 && formatted.charAt(end - 1) == '0') {
            end--;
        }
        if (end > 0 && formatted.charAt(end - 1) == '.') {
            end--;
        }
        return formatted.substring(0, end);
    }

    private static String formatUptime(long uptimeMillis) {
        long totalSeconds = Math.max(0L, uptimeMillis / 1000L);
        long days = totalSeconds / 86400L;
        long hours = (totalSeconds % 86400L) / 3600L;
        long minutes = (totalSeconds % 3600L) / 60L;
        long seconds = totalSeconds % 60L;
        if (days > 0) {
            return days + "d " + hours + "h";
        }
        if (hours > 0) {
            return hours + "h " + minutes + "m";
        }
        if (minutes > 0) {
            return minutes + "m " + seconds + "s";
        }
        return seconds + "s";
    }
}
