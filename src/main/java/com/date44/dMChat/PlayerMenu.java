package com.date44.dMChat;

import net.kyori.adventure.text.Component;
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

import java.util.List;
import java.util.Map;

/**
 * Server menu opened by the compass item. The main menu exposes the statistics
 * screen built from the viewer's SMClass profile.
 */
final class PlayerMenu implements Listener {
    private static final int MENU_SIZE = 27;
    private static final int CENTER_SLOT = 13;
    private static final int BACK_SLOT = 22;
    private static final int CLOSE_SLOT = 26;
    private static final String ACTION_STATS = "stats";
    private static final String ACTION_BACK = "back";
    private static final String ACTION_CLOSE = "close";
    private static final String MENU_ENABLED_PATH = "menu.enabled";
    private static final String GIVE_ON_FIRST_JOIN_PATH = "menu.give-on-first-join";
    private static final String MENU_PERMISSION = "dmchat.menu";
    private static final byte MARKER = 1;

    private final DMChat plugin;
    private final ClassProfileProvider classProfiles;
    private final NamespacedKey actionKey;
    private final NamespacedKey compassKey;
    private final NamespacedKey receivedKey;

    PlayerMenu(DMChat plugin, ClassProfileProvider classProfiles) {
        this.plugin = plugin;
        this.classProfiles = classProfiles;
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
        MenuHolder holder = new MenuHolder();
        Inventory inventory = Bukkit.createInventory(
                holder,
                MENU_SIZE,
                plugin.messages().get(viewer, "menu-title"));
        holder.setInventory(inventory);
        fillBackground(inventory);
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
        if (action == null) {
            return;
        }
        switch (action) {
            case ACTION_STATS -> openStats(viewer);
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

    private void openStats(Player viewer) {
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
        meta.lore(plugin.messages().getList(
                viewer,
                "menu-stats-header-lore",
                statsPlaceholders(viewer, profile)));
        item.setItemMeta(meta);
        return item;
    }

    private String[] statsPlaceholders(Player viewer, SmClassProfile profile) {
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
        meta.getPersistentDataContainer().set(actionKey, PersistentDataType.STRING, action);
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
