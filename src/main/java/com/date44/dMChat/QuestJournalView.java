package com.date44.dMChat;

import org.bukkit.Material;

import java.util.List;

/**
 * Player-specific quest snapshot rendered by the DMChat quest journal menu.
 */
record QuestJournalView(
        String id,
        String name,
        List<String> description,
        Material icon,
        QuestJournalStatus status,
        long remainingCooldownSeconds,
        List<Objective> objectives,
        List<String> prerequisites,
        boolean repeatable,
        long cooldownSeconds,
        int completions,
        List<Reward> rewards) {

    QuestJournalView {
        description = description == null ? List.of() : List.copyOf(description);
        icon = icon == null || icon.isAir() || !icon.isItem() ? Material.BOOK : icon;
        objectives = objectives == null ? List.of() : List.copyOf(objectives);
        prerequisites = prerequisites == null ? List.of() : List.copyOf(prerequisites);
        rewards = rewards == null ? List.of() : List.copyOf(rewards);
    }

    record Objective(String label, int progress, int amount) {
    }

    sealed interface Reward permits Reward.Experience, Reward.Item, Reward.Command {
        record Experience(int amount) implements Reward {
        }

        record Item(String itemName, int amount) implements Reward {
        }

        record Command() implements Reward {
        }
    }
}
