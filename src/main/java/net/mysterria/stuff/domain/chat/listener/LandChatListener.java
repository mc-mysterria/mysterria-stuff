package net.mysterria.stuff.domain.chat.listener;

import lombok.RequiredArgsConstructor;
import me.angeschossen.lands.api.events.LandChatEvent;
import me.angeschossen.lands.api.memberholder.HolderType;
import net.mysterria.stuff.domain.chat.model.source.ChatShortcut;
import net.mysterria.stuff.domain.chat.service.ChatLog;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

/** Town and nation chat that was switched on. */
@RequiredArgsConstructor
public class LandChatListener implements Listener {

    private final ChatLog log;

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onLandChat(LandChatEvent event) {
        // a message sent with a command comes on the main thread
        if (!event.isAsynchronous() || event.getSource() != LandChatEvent.MessageSource.MINECRAFT) return;
        ChatShortcut channel = event.getMemberHolder().getType() == HolderType.NATION ? ChatShortcut.NATIONS : ChatShortcut.LANDS;
        log.write(event.getPlayerUUID(), channel.getRouteId(), event.getMessage().strip());
    }
}
