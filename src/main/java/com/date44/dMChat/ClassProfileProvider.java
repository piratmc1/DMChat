package com.date44.dMChat;

import org.bukkit.entity.Player;

/**
 * Provides SMClass class statistics for a player.
 */
@FunctionalInterface
interface ClassProfileProvider {
    SmClassProfile profileFor(Player player);
}
