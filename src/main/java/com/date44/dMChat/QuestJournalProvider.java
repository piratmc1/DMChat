package com.date44.dMChat;

import org.bukkit.entity.Player;

import java.util.List;

/**
 * Read-only source of player quest snapshots for the menu journal.
 */
@FunctionalInterface
interface QuestJournalProvider {
    List<QuestJournalView> quests(Player player);
}
