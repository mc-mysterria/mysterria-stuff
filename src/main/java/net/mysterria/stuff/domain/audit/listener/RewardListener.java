package net.mysterria.stuff.domain.audit.listener;

import dev.ua.ikeepcalm.coi.api.event.RewardGrantEvent;
import dev.ua.ikeepcalm.coi.api.event.RewardGrantEvent.Kind;
import net.mysterria.stuff.domain.audit.service.HawkeyeLog;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

/** Items, money and Pathways that Circle of Imagination hands out. Registered only when it and Hawkeye are there. */
public class RewardListener implements Listener {

    @EventHandler(priority = EventPriority.MONITOR)
    public void onReward(RewardGrantEvent event) {
        // meters move all the time and Circle of Imagination keeps their totals
        if (event.getKind() == Kind.METER) return;
        Player player = Bukkit.getPlayer(event.getPlayer());
        if (player == null) return;
        HawkeyeLog.command(player, line(event));
    }

    static String line(RewardGrantEvent event) {
        double amount = event.getAmount();
        String count = amount == Math.rint(amount) ? String.valueOf((long) amount) : String.valueOf(amount);
        return "[reward] " + count + "x " + event.getWhat() + " from " + event.getSourceId();
    }
}
