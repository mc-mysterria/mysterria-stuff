package net.mysterria.stuff.domain.cosmetic.service;

import lombok.RequiredArgsConstructor;
import net.mysterria.stuff.domain.cosmetic.model.Cosmetic;
import net.mysterria.stuff.domain.cosmetic.model.Slots;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerResourcePackStatusEvent.Status;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Plays the arrival once: as a server switch lets the player appear, or on a direct join when their packs are in. */
@RequiredArgsConstructor
public class ArrivalService {

    private static final int CHECK_TICKS = 1;
    private static final int SETTLE_TICKS = 20;
    private static final int NO_PACK_TICKS = 100;
    private static final int GIVE_UP_TICKS = 1200;

    private final Plugin plugin;
    private final Wardrobe wardrobe;
    private final Concealment concealment;
    private final SceneService scenes;
    private final Map<UUID, Wait> waiting = new HashMap<>();

    public void joined(Player player) {
        if (wardrobe.worn(player, Slots.ARRIVAL) != null) {
            waiting.put(player.getUniqueId(), new Wait(player));
        }
    }

    public void left(Player player) {
        Wait wait = waiting.remove(player.getUniqueId());
        if (wait != null) {
            wait.task.cancel();
        }
    }

    public void packChanged(Player player) {
        Wait wait = waiting.get(player.getUniqueId());
        if (wait != null) {
            wait.quiet = 0;
        }
    }

    private class Wait {
        private final Player player;
        private final BukkitTask task;
        /** A server switch keeps the player in spectator until its screen opens. Their client already has the packs. */
        private final boolean switched;
        private int waited;
        private int quiet;

        private Wait(Player player) {
            this.player = player;
            switched = player.getGameMode() == GameMode.SPECTATOR;
            task = Bukkit.getScheduler().runTaskTimer(plugin, this::check, CHECK_TICKS, CHECK_TICKS);
        }

        private void check() {
            waited += CHECK_TICKS;
            quiet += CHECK_TICKS;
            if (player.getGameMode() == GameMode.SPECTATOR || !switched && (!packsLoaded() || quiet < SETTLE_TICKS)) {
                if (waited >= GIVE_UP_TICKS) {
                    left(player);
                }
                return;
            }
            left(player);
            Cosmetic arrival = wardrobe.worn(player, Slots.ARRIVAL);
            if (arrival != null && !concealment.isHidden(player) && !concealment.isInIntro(player) && !concealment.isFighting(player)) {
                scenes.arrive(player, arrival);
            }
        }

        // the proxy answers for a pack the client already has, which arrives here as declined or not at all
        private boolean packsLoaded() {
            Status status = player.getResourcePackStatus();
            return status == Status.SUCCESSFULLY_LOADED || status == Status.DECLINED || status == null && waited >= NO_PACK_TICKS;
        }
    }
}
