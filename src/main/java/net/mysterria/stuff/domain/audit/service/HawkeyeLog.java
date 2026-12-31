package net.mysterria.stuff.domain.audit.service;

import gg.moonrise.hawkeye.api.HawkeyeApi;
import gg.moonrise.hawkeye.entity.action.Action;
import gg.moonrise.hawkeye.entity.actor.Actor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

/** Puts what Hawkeye cannot see by itself into its log, as a command of the player. */
public class HawkeyeLog {

    private HawkeyeLog() {
    }

    public static void command(Player player, String text) {
        if (!Bukkit.getPluginManager().isPluginEnabled("Hawkeye")) return;
        HawkeyeApi api = Bukkit.getServicesManager().load(HawkeyeApi.class);
        if (api == null) return;
        api.logMessage(Action.COMMAND, Actor.player(player.getUniqueId(), player.getName()), player.getLocation(), text);
    }
}
