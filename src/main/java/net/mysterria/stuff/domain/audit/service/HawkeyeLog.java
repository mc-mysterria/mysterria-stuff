package net.mysterria.stuff.domain.audit.service;

import gg.moonrise.hawkeye.api.HawkeyeApi;
import gg.moonrise.hawkeye.entity.action.Action;
import gg.moonrise.hawkeye.entity.actor.Actor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.OfflinePlayer;

/** Puts what Hawkeye cannot see by itself into its log, as a command of the player. */
public class HawkeyeLog {

    private HawkeyeLog() {
    }

    public static void command(OfflinePlayer player, String text) {
        if (!Bukkit.getPluginManager().isPluginEnabled("Hawkeye")) return;
        HawkeyeApi api = Bukkit.getServicesManager().load(HawkeyeApi.class);
        if (api == null) return;
        Location where = player.getPlayer() == null ? Bukkit.getWorlds().getFirst().getSpawnLocation() : player.getPlayer().getLocation();
        String name = player.getName() == null ? player.getUniqueId().toString() : player.getName();
        api.logMessage(Action.COMMAND, Actor.player(player.getUniqueId(), name), where, text);
    }
}
