package net.mysterria.stuff.domain.audit.listener;

import lombok.RequiredArgsConstructor;
import me.angeschossen.lands.api.events.LandChatEvent;
import me.angeschossen.lands.api.memberholder.HolderType;
import net.mysterria.stuff.domain.audit.service.HawkeyeLog;
import org.bukkit.Bukkit;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.plugin.Plugin;

/** Town and nation chat that was switched on. Lands cancels the chat event, so Hawkeye never sees these messages. */
@RequiredArgsConstructor
public class LandChatListener implements Listener {

    private final Plugin plugin;

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onLandChat(LandChatEvent event) {
        // a message sent with a command comes on the main thread, and is logged as that command
        if (!event.isAsynchronous() || event.getSource() != LandChatEvent.MessageSource.MINECRAFT) return;
        String command = event.getMemberHolder().getType() == HolderType.NATION ? "/nations chat " : "/lands chat ";
        Bukkit.getScheduler().runTask(plugin, () ->
                HawkeyeLog.command(Bukkit.getOfflinePlayer(event.getPlayerUUID()), command + event.getMessage()));
    }
}
