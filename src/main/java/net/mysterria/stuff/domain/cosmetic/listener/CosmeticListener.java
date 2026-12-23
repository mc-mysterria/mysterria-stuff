package net.mysterria.stuff.domain.cosmetic.listener;

import io.papermc.paper.event.player.PlayerTrackEntityEvent;
import lombok.RequiredArgsConstructor;
import net.mysterria.stuff.domain.cosmetic.service.ArrivalService;
import net.mysterria.stuff.domain.cosmetic.service.CosmeticOwnership;
import net.mysterria.stuff.domain.cosmetic.service.SceneService;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerResourcePackStatusEvent;
import org.bukkit.event.player.PlayerTeleportEvent;

@RequiredArgsConstructor
public class CosmeticListener implements Listener {

    private static final double FAR = 16;

    private final SceneService scenes;
    private final ArrivalService arrivals;
    private final CosmeticOwnership ownership;

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        scenes.joined(event.getPlayer());
        arrivals.joined(event.getPlayer());
        ownership.joined(event.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        arrivals.left(event.getPlayer());
        scenes.left(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDeath(PlayerDeathEvent event) {
        scenes.interrupt(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        if (event.getFrom().getWorld() != event.getTo().getWorld() || event.getFrom().distanceSquared(event.getTo()) > FAR * FAR) {
            scenes.interrupt(event.getPlayer());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTrack(PlayerTrackEntityEvent event) {
        if (event.getEntity() instanceof Player owner) {
            scenes.seen(event.getPlayer(), owner);
        }
    }

    @EventHandler
    public void onPackStatus(PlayerResourcePackStatusEvent event) {
        arrivals.packChanged(event.getPlayer());
    }
}
