package com.date44.dMChat;

import com.date44.mCore.Reputation;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Server menu opened by the compass item. The main menu exposes the statistics
 * screen built from the viewer's SMClass profile and the quest journal built
 * from the optional QDnpc quest journal API.
 */
final class PlayerMenu implements Listener {
    private static final int MENU_SIZE = 27;
    private static final int JOURNAL_SIZE = 54;
    private static final int JOURNAL_PAGE_SIZE = 45;
    private static final int CENTER_SLOT = 13;
    private static final int QUESTS_SLOT = 11;
    private static final int BACK_SLOT = 22;
    private static final int CLOSE_SLOT = 26;
    private static final int JOURNAL_BACK_SLOT = 45;
    private static final int JOURNAL_PREVIOUS_SLOT = 48;
    private static final int JOURNAL_NEXT_SLOT = 50;
    private static final int JOURNAL_CLOSE_SLOT = 53;
    private static final int JOURNAL_EMPTY_SLOT = 22;
    private static final int MAX_LIST_DESCRIPTION_LINES = 2;
    private static final long SECONDS_PER_DAY = 86400L;
    private static final long SECONDS_PER_HOUR = 3600L;
    private static final long SECONDS_PER_MINUTE = 60L;
    private static final String ACTION_STATS = "stats";
    private static final String ACTION_QUESTS = "quests";
    private static final String ACTION_BACK = "back";
    private static final String ACTION_CLOSE = "close";
    private static final String ACTION_QUEST_PAGE_PREFIX = "quest-page:";
    private static final String ACTION_QUEST_LIST_BACK_PREFIX = "quest-list-back:";
    private static final String ACTION_QUEST_OPEN_PREFIX = "quest-open:";
    private static final String MENU_ENABLED_PATH = "menu.enabled";
    private static final String GIVE_ON_FIRST_JOIN_PATH = "menu.give-on-first-join";
    private static final String MENU_PERMISSION = "dmchat.menu";
    private static final byte MARKER = 1;
    private static final LegacyComponentSerializer LEGACY_SERIALIZER =
            LegacyComponentSerializer.legacyAmpersand();

    private final DMChat plugin;
    private final ClassProfileProvider classProfiles;
    private final QuestJournalProvider questJournal;
    private final NamespacedKey actionKey;
    private final NamespacedKey compassKey;
    private final NamespacedKey receivedKey;

    PlayerMenu(DMChat plugin, ClassProfileProvider classProfiles, QuestJournalProvider questJournal) {
        this.plugin = plugin;
        this.classProfiles = classProfiles;
        this.questJournal = questJournal;
        this.actionKey = new NamespacedKey(plugin, "menu-action");
        this.compassKey = new NamespacedKey(plugin, "menu-compass");
        this.receivedKey = new NamespacedKey(plugin, "menu-compass-received");
    }

    enum GiveResult {
        GIVEN,
        DROPPED,
        ALREADY_PRESENT
    }

    boolean isEnabled() {
        return plugin.getConfig().getBoolean(MENU_ENABLED_PATH, true);
    }

    GiveResult giveCompass(Player player) {
        if (hasCompass(player)) {
            return GiveResult.ALREADY_PRESENT;
        }
        Map<Integer, ItemStack> leftovers = player.getInventory().addItem(createCompass(player));
        if (leftovers.isEmpty()) {
            return GiveResult.GIVEN;
        }
        for (ItemStack leftover : leftovers.values()) {
            player.getWorld().dropItemNaturally(player.getLocation(), leftover);
        }
        return GiveResult.DROPPED;
    }

    void openMain(Player viewer) {
        if (!isEnabled()) {
            plugin.messages().send(viewer, "menu-disabled");
            return;
        }
        plugin.count("menu.opens");
        MenuHolder holder = new MenuHolder();
        Inventory inventory = Bukkit.createInventory(
                holder,
                MENU_SIZE,
                plugin.messages().get(viewer, "menu-title"));
        holder.setInventory(inventory);
        fillBackground(inventory);
        inventory.setItem(QUESTS_SLOT, createButton(
                Material.WRITABLE_BOOK,
                plugin.messages().get(viewer, "menu-quests-name"),
                plugin.messages().getList(viewer, "menu-quests-lore"),
                ACTION_QUESTS));
        inventory.setItem(CENTER_SLOT, createButton(
                Material.NETHER_STAR,
                plugin.messages().get(viewer, "menu-stats-name"),
                plugin.messages().getList(viewer, "menu-stats-lore"),
                ACTION_STATS));
        inventory.setItem(CLOSE_SLOT, createButton(
                Material.BARRIER,
                plugin.messages().get(viewer, "menu-close-name"),
                plugin.messages().getList(viewer, "menu-close-lore"),
                ACTION_CLOSE));
        viewer.openInventory(inventory);
    }

    void closeAll() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.getOpenInventory().getTopInventory().getHolder() instanceof MenuHolder) {
                player.closeInventory();
            }
        }
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        if (!isEnabled() || !plugin.getConfig().getBoolean(GIVE_ON_FIRST_JOIN_PATH, true)) {
            return;
        }
        if (!player.hasPermission(MENU_PERMISSION)) {
            return;
        }
        if (player.getPersistentDataContainer().has(receivedKey, PersistentDataType.BYTE)) {
            return;
        }
        giveCompass(player);
        player.getPersistentDataContainer().set(receivedKey, PersistentDataType.BYTE, MARKER);
    }

    @EventHandler
    public void onPlayerInteract(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_AIR
                && event.getAction() != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        Player player = event.getPlayer();
        if (!isCompass(player.getInventory().getItemInMainHand())
                && !isCompass(player.getInventory().getItemInOffHand())) {
            return;
        }
        event.setCancelled(true);
        if (!isEnabled()) {
            plugin.messages().send(player, "menu-disabled");
            return;
        }
        if (!player.hasPermission(MENU_PERMISSION)) {
            plugin.messages().send(player, "no-permission");
            return;
        }
        openMain(player);
    }

    @EventHandler
    public void onPlayerDropItem(PlayerDropItemEvent event) {
        if (isCompass(event.getItemDrop().getItemStack())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof MenuHolder)) {
            return;
        }
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player viewer)) {
            return;
        }
        if (event.getClickedInventory() == null
                || !event.getClickedInventory().equals(event.getInventory())) {
            return;
        }
        String action = actionOf(event.getCurrentItem());
        if (action == null || action.isBlank()) {
            return;
        }
        if (handleQuestAction(viewer, action)) {
            return;
        }
        switch (action) {
            case ACTION_STATS -> openStats(viewer);
            case ACTION_QUESTS -> openQuestList(viewer, 0);
            case ACTION_BACK -> openMain(viewer);
            case ACTION_CLOSE -> viewer.closeInventory();
            default -> {
                // Unknown menu action; the click stays cancelled.
            }
        }
    }

    @EventHandler
    public void onInventoryDrag(InventoryDragEvent event) {
        if (event.getInventory().getHolder() instanceof MenuHolder) {
            event.setCancelled(true);
        }
    }

    private boolean handleQuestAction(Player viewer, String action) {
        if (action.startsWith(ACTION_QUEST_PAGE_PREFIX)) {
            openQuestList(viewer, parsePage(action.substring(ACTION_QUEST_PAGE_PREFIX.length())));
            return true;
        }
        if (action.startsWith(ACTION_QUEST_LIST_BACK_PREFIX)) {
            openQuestList(
                    viewer,
                    parsePage(action.substring(ACTION_QUEST_LIST_BACK_PREFIX.length())));
            return true;
        }
        if (action.startsWith(ACTION_QUEST_OPEN_PREFIX)) {
            openQuestFromAction(viewer, action.substring(ACTION_QUEST_OPEN_PREFIX.length()));
            return true;
        }
        return false;
    }

    private void openQuestFromAction(Player viewer, String encoded) {
        int separator = encoded.indexOf(':');
        if (separator <= 0 || separator >= encoded.length() - 1) {
            return;
        }
        int page = parsePage(encoded.substring(0, separator));
        String questId = encoded.substring(separator + 1);
        openQuestDetail(viewer, questId, page);
    }

    private void openStats(Player viewer) {
        plugin.count("menu.stats_opened");
        SmClassProfile profile = classProfiles.profileFor(viewer);
        MenuHolder holder = new MenuHolder();
        Inventory inventory = Bukkit.createInventory(
                holder,
                MENU_SIZE,
                plugin.messages().get(
                        viewer,
                        "menu-stats-title",
                        "%player%", viewer.getName()));
        holder.setInventory(inventory);
        fillBackground(inventory);
        inventory.setItem(CENTER_SLOT, createStatsHead(viewer, profile));
        inventory.setItem(BACK_SLOT, createButton(
                Material.ARROW,
                plugin.messages().get(viewer, "menu-back-name"),
                plugin.messages().getList(viewer, "menu-back-lore"),
                ACTION_BACK));
        inventory.setItem(CLOSE_SLOT, createButton(
                Material.BARRIER,
                plugin.messages().get(viewer, "menu-close-name"),
                plugin.messages().getList(viewer, "menu-close-lore"),
                ACTION_CLOSE));
        viewer.openInventory(inventory);
    }

    private void openQuestList(Player viewer, int page) {
        plugin.count("menu.quests_opened");
        List<QuestJournalView> quests = questJournal.quests(viewer);
        int totalPages = Math.max(1, (quests.size() + JOURNAL_PAGE_SIZE - 1) / JOURNAL_PAGE_SIZE);
        int safePage = Math.max(0, Math.min(page, totalPages - 1));
        MenuHolder holder = new MenuHolder();
        Inventory inventory = Bukkit.createInventory(
                holder,
                JOURNAL_SIZE,
                plugin.messages().get(viewer, "quest-journal-title"));
        holder.setInventory(inventory);
        fillBackground(inventory);

        int start = safePage * JOURNAL_PAGE_SIZE;
        int end = Math.min(quests.size(), start + JOURNAL_PAGE_SIZE);
        for (int index = start; index < end; index++) {
            QuestJournalView quest = quests.get(index);
            int slot = index - start;
            inventory.setItem(slot, createQuestItem(viewer, quest, safePage, false));
        }
        if (quests.isEmpty()) {
            inventory.setItem(JOURNAL_EMPTY_SLOT, createButton(
                    Material.BOOK,
                    plugin.messages().get(viewer, "quest-journal-empty"),
                    List.of(),
                    null));
        }
        if (safePage > 0) {
            inventory.setItem(JOURNAL_PREVIOUS_SLOT, createButton(
                    Material.ARROW,
                    plugin.messages().get(viewer, "menu-previous-name"),
                    plugin.messages().getList(viewer, "menu-previous-lore"),
                    ACTION_QUEST_PAGE_PREFIX + (safePage - 1)));
        }
        if (safePage + 1 < totalPages) {
            inventory.setItem(JOURNAL_NEXT_SLOT, createButton(
                    Material.ARROW,
                    plugin.messages().get(viewer, "menu-next-name"),
                    plugin.messages().getList(viewer, "menu-next-lore"),
                    ACTION_QUEST_PAGE_PREFIX + (safePage + 1)));
        }
        inventory.setItem(JOURNAL_BACK_SLOT, createButton(
                Material.ARROW,
                plugin.messages().get(viewer, "menu-back-name"),
                plugin.messages().getList(viewer, "menu-back-lore"),
                ACTION_BACK));
        inventory.setItem(JOURNAL_CLOSE_SLOT, createButton(
                Material.BARRIER,
                plugin.messages().get(viewer, "menu-close-name"),
                plugin.messages().getList(viewer, "menu-close-lore"),
                ACTION_CLOSE));
        viewer.openInventory(inventory);
    }

    private void openQuestDetail(Player viewer, String questId, int page) {
        plugin.count("menu.quest_detail_opened");
        Optional<QuestJournalView> optional = questJournal.quests(viewer).stream()
                .filter(quest -> quest.id().equalsIgnoreCase(questId))
                .findFirst();
        if (optional.isEmpty()) {
            openQuestList(viewer, page);
            return;
        }
        QuestJournalView quest = optional.get();
        MenuHolder holder = new MenuHolder();
        Inventory inventory = Bukkit.createInventory(
                holder,
                MENU_SIZE,
                plugin.messages().get(
                        viewer,
                        "quest-journal-detail-title",
                        "%quest%", quest.name()));
        holder.setInventory(inventory);
        fillBackground(inventory);
        inventory.setItem(CENTER_SLOT, createQuestItem(viewer, quest, page, true));
        inventory.setItem(BACK_SLOT, createButton(
                Material.ARROW,
                plugin.messages().get(viewer, "menu-back-name"),
                plugin.messages().getList(viewer, "menu-back-lore"),
                ACTION_QUEST_LIST_BACK_PREFIX + page));
        inventory.setItem(CLOSE_SLOT, createButton(
                Material.BARRIER,
                plugin.messages().get(viewer, "menu-close-name"),
                plugin.messages().getList(viewer, "menu-close-lore"),
                ACTION_CLOSE));
        viewer.openInventory(inventory);
    }

    private ItemStack createQuestItem(
            Player viewer,
            QuestJournalView quest,
            int page,
            boolean detailed) {
        String action = detailed
                ? null
                : ACTION_QUEST_OPEN_PREFIX + page + ":" + quest.id();
        return createButton(
                quest.icon(),
                plugin.messages().get(
                        viewer,
                        "quest-journal-name",
                        "%quest%", quest.name(),
                        "%status%", statusText(viewer, quest.status())),
                questLore(viewer, quest, detailed),
                action);
    }

    private List<Component> questLore(Player viewer, QuestJournalView quest, boolean detailed) {
        List<Component> lore = new ArrayList<>();
        appendDescription(lore, quest, detailed);
        if (!lore.isEmpty()) {
            lore.add(Component.empty());
        }
        lore.add(plugin.messages().get(
                viewer,
                "quest-journal-status",
                "%status%", statusText(viewer, quest.status())));
        if (quest.status() == QuestJournalStatus.COOLDOWN) {
            lore.add(plugin.messages().get(
                    viewer,
                    "quest-journal-cooldown-remaining",
                    "%time%", formatCooldown(viewer, quest.remainingCooldownSeconds())));
        }
        if (quest.status() == QuestJournalStatus.READY) {
            lore.add(plugin.messages().get(viewer, "quest-journal-ready"));
        }
        if (detailed && quest.completions() > 0) {
            lore.add(plugin.messages().get(
                    viewer,
                    "quest-journal-completions",
                    "%count%", String.valueOf(quest.completions())));
        }
        appendObjectives(lore, viewer, quest);
        appendRequirements(lore, viewer, quest);
        if (detailed) {
            appendRewards(lore, viewer, quest);
        } else {
            lore.add(Component.empty());
            lore.add(plugin.messages().get(viewer, "quest-journal-click-details"));
        }
        return lore;
    }

    private void appendDescription(List<Component> lore, QuestJournalView quest, boolean detailed) {
        int limit = detailed ? quest.description().size()
                : Math.min(MAX_LIST_DESCRIPTION_LINES, quest.description().size());
        for (int index = 0; index < limit; index++) {
            lore.add(LEGACY_SERIALIZER.deserialize(quest.description().get(index)));
        }
    }

    private void appendObjectives(List<Component> lore, Player viewer, QuestJournalView quest) {
        if (quest.objectives().isEmpty()) {
            return;
        }
        lore.add(Component.empty());
        lore.add(plugin.messages().get(viewer, "quest-journal-progress"));
        for (QuestJournalView.Objective objective : quest.objectives()) {
            lore.add(plugin.messages().get(
                    viewer,
                    "quest-journal-objective",
                    "%label%", objective.label(),
                    "%progress%", String.valueOf(objective.progress()),
                    "%amount%", String.valueOf(objective.amount())));
        }
    }

    private void appendRequirements(List<Component> lore, Player viewer, QuestJournalView quest) {
        List<Component> requirements = new ArrayList<>();
        if (!quest.prerequisites().isEmpty()) {
            requirements.add(plugin.messages().get(
                    viewer,
                    "quest-journal-prerequisites",
                    "%quests%", String.join(", ", quest.prerequisites())));
        }
        if (quest.repeatable()) {
            requirements.add(plugin.messages().get(viewer, "quest-journal-repeatable"));
        }
        if (quest.cooldownSeconds() > 0L) {
            requirements.add(plugin.messages().get(
                    viewer,
                    "quest-journal-cooldown",
                    "%time%", formatCooldown(viewer, quest.cooldownSeconds())));
        }
        if (requirements.isEmpty()) {
            return;
        }
        lore.add(Component.empty());
        lore.addAll(requirements);
    }

    private void appendRewards(List<Component> lore, Player viewer, QuestJournalView quest) {
        if (quest.rewards().isEmpty()) {
            return;
        }
        lore.add(Component.empty());
        lore.add(plugin.messages().get(viewer, "quest-journal-rewards"));
        for (QuestJournalView.Reward reward : quest.rewards()) {
            lore.add(questRewardLine(viewer, reward));
        }
    }

    private Component questRewardLine(Player viewer, QuestJournalView.Reward reward) {
        return switch (reward) {
            case QuestJournalView.Reward.Experience experience -> plugin.messages().get(
                    viewer,
                    "quest-journal-reward-experience",
                    "%amount%", String.valueOf(experience.amount()));
            case QuestJournalView.Reward.Item item -> plugin.messages().get(
                    viewer,
                    "quest-journal-reward-item",
                    "%item%", item.itemName(),
                    "%amount%", String.valueOf(item.amount()));
            case QuestJournalView.Reward.Command ignored ->
                    plugin.messages().get(viewer, "quest-journal-reward-command");
            case QuestJournalView.Reward.Reputation reputation -> plugin.messages().get(
                    viewer,
                    "quest-journal-reward-reputation",
                    "%amount%", formatSigned(reputation.amount()),
                    "%reputation%", plugin.reputationDisplayName(reputation.trackId()));
        };
    }

    private static String formatSigned(int value) {
        return value > 0 ? "+" + value : String.valueOf(value);
    }

    private String statusText(Player viewer, QuestJournalStatus status) {
        return plugin.messages().text(
                viewer,
                "quest-journal-status-" + status.name().toLowerCase(Locale.ROOT));
    }

    private String formatCooldown(Player viewer, long seconds) {
        long remaining = Math.max(1L, seconds);
        long days = remaining / SECONDS_PER_DAY;
        remaining %= SECONDS_PER_DAY;
        long hours = remaining / SECONDS_PER_HOUR;
        remaining %= SECONDS_PER_HOUR;
        long minutes = remaining / SECONDS_PER_MINUTE;
        long secs = remaining % SECONDS_PER_MINUTE;
        List<String> parts = new ArrayList<>();
        if (days > 0L) {
            parts.add(plugin.messages().text(
                    viewer, "quest-journal-duration-days", "%value%", String.valueOf(days)));
        }
        if (hours > 0L) {
            parts.add(plugin.messages().text(
                    viewer, "quest-journal-duration-hours", "%value%", String.valueOf(hours)));
        }
        if (minutes > 0L) {
            parts.add(plugin.messages().text(
                    viewer, "quest-journal-duration-minutes", "%value%", String.valueOf(minutes)));
        }
        if (secs > 0L || parts.isEmpty()) {
            parts.add(plugin.messages().text(
                    viewer, "quest-journal-duration-seconds", "%value%", String.valueOf(secs)));
        }
        return String.join(" ", parts);
    }

    private int parsePage(String raw) {
        try {
            return Math.max(0, Integer.parseInt(raw.trim()));
        } catch (NumberFormatException exception) {
            return 0;
        }
    }

    private ItemStack createStatsHead(Player viewer, SmClassProfile profile) {
        ItemStack item = new ItemStack(Material.PLAYER_HEAD);
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return item;
        }
        if (meta instanceof SkullMeta skullMeta) {
            skullMeta.setOwningPlayer(viewer);
        }
        meta.displayName(plugin.messages().get(
                viewer,
                "menu-stats-header-name",
                "%player%", viewer.getName()));
        List<Reputation.Track> reputationTracks = plugin.reputationTracks();
        List<String> reputationValues = new ArrayList<>(reputationTracks.size());
        String defaultReputation = "0";
        String defaultTrackId = plugin.defaultReputationTrackId();
        for (Reputation.Track track : reputationTracks) {
            String value = Integer.toString(plugin.reputation(viewer.getUniqueId(), track));
            reputationValues.add(value);
            if (track.id().equals(defaultTrackId)) {
                defaultReputation = value;
            }
        }
        List<Component> lore = new ArrayList<>(plugin.messages().getList(
                viewer,
                "menu-stats-header-lore",
                statsPlaceholders(viewer, profile, defaultReputation)));
        for (int index = 0; index < reputationTracks.size(); index++) {
            Reputation.Track track = reputationTracks.get(index);
            lore.add(plugin.messages().get(
                    viewer,
                    "menu-stats-reputation-line",
                    "%name%", track.displayName(),
                    "%value%", reputationValues.get(index)));
        }
        meta.lore(lore);
        item.setItemMeta(meta);
        return item;
    }

    private String[] statsPlaceholders(Player viewer, SmClassProfile profile, String reputation) {
        boolean hasClass = profile.hasClass();
        return new String[] {
                "%player%", viewer.getName(),
                "%class%", ProfileText.classText(plugin, viewer, profile),
                "%class_id%", hasClass
                        ? profile.classId()
                        : plugin.messages().text(viewer, "menu-empty"),
                "%combat%", hasClass
                        ? ProfileText.combatText(plugin, viewer, profile)
                        : plugin.messages().text(viewer, "menu-no-combat"),
                "%ranged%", hasClass
                        ? plugin.messages().text(
                                viewer,
                                profile.ranged() ? "menu-ranged-yes" : "menu-ranged-no")
                        : plugin.messages().text(viewer, "menu-empty"),
                "%health%", ProfileText.formatNumber(profile.health()),
                "%defense%", ProfileText.formatNumber(profile.defense()),
                "%damage%", ProfileText.formatNumber(profile.damage()),
                "%speed%", ProfileText.formatNumber(profile.speed()),
                "%range%", ProfileText.formatNumber(profile.range()),
                "%reputation%", reputation,
                "%online%", Integer.toString(Bukkit.getOnlinePlayers().size()),
                "%max%", Integer.toString(Bukkit.getMaxPlayers()),
                "%stats%", ProfileText.statsText(profile),
                "%class_symbol%", ProfileText.classSymbol(profile)
        };
    }

    private ItemStack createCompass(Player viewer) {
        ItemStack item = new ItemStack(Material.COMPASS);
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return item;
        }
        meta.displayName(plugin.messages().get(viewer, "menu-compass-name"));
        meta.lore(plugin.messages().getList(viewer, "menu-compass-lore"));
        meta.getPersistentDataContainer().set(compassKey, PersistentDataType.BYTE, MARKER);
        item.setItemMeta(meta);
        return item;
    }

    boolean hasCompass(Player player) {
        for (ItemStack item : player.getInventory().getContents()) {
            if (isCompass(item)) {
                return true;
            }
        }
        return false;
    }

    private boolean isCompass(ItemStack item) {
        if (item == null || item.getType() != Material.COMPASS || !item.hasItemMeta()) {
            return false;
        }
        return item.getItemMeta().getPersistentDataContainer()
                .has(compassKey, PersistentDataType.BYTE);
    }

    private ItemStack createButton(
            Material material,
            Component name,
            List<Component> lore,
            String action) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return item;
        }
        meta.displayName(name);
        meta.lore(lore);
        if (action != null) {
            meta.getPersistentDataContainer().set(actionKey, PersistentDataType.STRING, action);
        }
        item.setItemMeta(meta);
        return item;
    }

    private String actionOf(ItemStack item) {
        if (item == null || !item.hasItemMeta()) {
            return null;
        }
        return item.getItemMeta().getPersistentDataContainer()
                .get(actionKey, PersistentDataType.STRING);
    }

    private void fillBackground(Inventory inventory) {
        ItemStack filler = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
        ItemMeta meta = filler.getItemMeta();
        if (meta != null) {
            meta.displayName(Component.empty());
            filler.setItemMeta(meta);
        }
        for (int slot = 0; slot < inventory.getSize(); slot++) {
            inventory.setItem(slot, filler.clone());
        }
    }

    private static final class MenuHolder implements InventoryHolder {
        private Inventory inventory;

        @Override
        public Inventory getInventory() {
            return inventory;
        }

        private void setInventory(Inventory inventory) {
            this.inventory = inventory;
        }
    }
}
