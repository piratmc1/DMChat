package com.date44.dMChat;

import com.date44.mCore.MCore;
import com.date44.qDnpc.QuestAvailability;
import com.date44.qDnpc.QuestJournal;
import com.date44.qDnpc.QuestJournalEntry;
import com.date44.qDnpc.QuestJournalObjective;
import com.date44.qDnpc.QuestJournalReward;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

/**
 * Reads quest journal snapshots from the QDnpc service registered in MCore.
 * This class is loaded only when QDnpc is enabled, so DMChat keeps working
 * without QDnpc installed.
 */
final class QDnpcQuestJournalProvider implements QuestJournalProvider {
    private final MCore core;

    private QDnpcQuestJournalProvider(MCore core) {
        this.core = core;
    }

    static QuestJournalProvider create(MCore core) {
        // Resolve the contract now so an outdated QDnpc jar is detected at startup.
        core.services().get(QuestJournal.class);
        return new QDnpcQuestJournalProvider(core);
    }

    @Override
    public List<QuestJournalView> quests(Player player) {
        QuestJournal journal = core.services().get(QuestJournal.class).orElse(null);
        if (journal == null) {
            return List.of();
        }
        List<QuestJournalView> quests = new ArrayList<>();
        for (QuestJournalEntry entry : journal.entries(player)) {
            quests.add(toView(entry));
        }
        return List.copyOf(quests);
    }

    private QuestJournalView toView(QuestJournalEntry entry) {
        return new QuestJournalView(
                entry.id(),
                entry.name(),
                entry.description(),
                entry.icon(),
                toStatus(entry.availability()),
                entry.remainingCooldownSeconds(),
                objectives(entry.objectives()),
                entry.prerequisites(),
                entry.repeatable(),
                entry.cooldownSeconds(),
                entry.completions(),
                rewards(entry.rewards()));
    }

    private QuestJournalStatus toStatus(QuestAvailability availability) {
        return switch (availability) {
            case LOCKED -> QuestJournalStatus.LOCKED;
            case AVAILABLE -> QuestJournalStatus.AVAILABLE;
            case ACTIVE -> QuestJournalStatus.ACTIVE;
            case READY -> QuestJournalStatus.READY;
            case COMPLETED -> QuestJournalStatus.COMPLETED;
            case COOLDOWN -> QuestJournalStatus.COOLDOWN;
        };
    }

    private List<QuestJournalView.Objective> objectives(List<QuestJournalObjective> objectives) {
        List<QuestJournalView.Objective> views = new ArrayList<>(objectives.size());
        for (QuestJournalObjective objective : objectives) {
            views.add(new QuestJournalView.Objective(
                    objective.label(),
                    objective.progress(),
                    objective.amount()));
        }
        return List.copyOf(views);
    }

    private List<QuestJournalView.Reward> rewards(List<QuestJournalReward> rewards) {
        List<QuestJournalView.Reward> views = new ArrayList<>(rewards.size());
        for (QuestJournalReward reward : rewards) {
            views.add(switch (reward) {
                case QuestJournalReward.Experience experience ->
                        new QuestJournalView.Reward.Experience(experience.amount());
                case QuestJournalReward.Item item ->
                        new QuestJournalView.Reward.Item(item.itemName(), item.amount());
                case QuestJournalReward.Command ignored ->
                        new QuestJournalView.Reward.Command();
                case QuestJournalReward.Reputation reputation ->
                        new QuestJournalView.Reward.Reputation(
                                reputation.trackId(),
                                reputation.amount());
            });
        }
        return List.copyOf(views);
    }
}
