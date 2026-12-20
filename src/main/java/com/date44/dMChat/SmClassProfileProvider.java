package com.date44.dMChat;

import com.date44.sMClass.PlayerClass;
import com.date44.sMClass.SMClass;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

/**
 * Reads class statistics through the public SMClass API. This class is only
 * loaded when SMClass is enabled, so DMChat can run without it.
 */
final class SmClassProfileProvider implements ClassProfileProvider {
    private final SMClass smClass;

    private SmClassProfileProvider(SMClass smClass) {
        this.smClass = smClass;
    }

    static ClassProfileProvider create() {
        Plugin plugin = Bukkit.getPluginManager().getPlugin("SMClass");
        if (plugin instanceof SMClass smClass) {
            return new SmClassProfileProvider(smClass);
        }
        return player -> SmClassProfile.EMPTY;
    }

    @Override
    public SmClassProfile profileFor(Player player) {
        PlayerClass playerClass = smClass.classes().get(smClass.storage().get(player));
        if (playerClass == null) {
            return SmClassProfile.EMPTY;
        }
        return new SmClassProfile(
                playerClass.id(),
                playerClass.displayName(),
                playerClass.health(),
                playerClass.defense(),
                playerClass.damage(),
                playerClass.speed(),
                playerClass.range(),
                playerClass.ranged());
    }
}
