package com.date44.dMChat;

import org.bukkit.entity.Player;

import java.util.Locale;

/**
 * Formats SMClass profile values for tab-menu placeholders and the player menu.
 */
final class ProfileText {
    private ProfileText() {
    }

    static String classText(DMChat plugin, Player player, SmClassProfile profile) {
        if (profile.hasClass()) {
            return profile.displayName();
        }
        return plugin.messages().text(player, "tab-no-class");
    }

    static String combatText(DMChat plugin, Player player, SmClassProfile profile) {
        if (!profile.hasClass()) {
            return "";
        }
        return plugin.localization().text(
                player, "smclass", profile.ranged() ? "ranged" : "melee");
    }

    static String statsText(SmClassProfile profile) {
        return "&8[&c❤" + formatNumber(profile.health())
                + "&9❈" + formatNumber(profile.defense())
                + "&6⚔" + formatNumber(profile.damage())
                + "&a➤" + formatNumber(profile.speed())
                + "&d◎" + formatNumber(profile.range())
                + "&8]";
    }

    static String classSymbol(SmClassProfile profile) {
        if (!profile.hasClass()) {
            return "&7•";
        }
        return profile.ranged() ? "&b✦" : "&c⚔";
    }

    static String formatNumber(double value) {
        if (value == Math.rint(value)) {
            return String.valueOf((long) value);
        }
        return String.format(Locale.ROOT, "%.1f", value);
    }
}
