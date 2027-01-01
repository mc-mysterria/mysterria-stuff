package net.mysterria.stuff.domain.drunk.listener;

import com.dre.brewery.api.events.PlayerChatDistortEvent;
import lombok.RequiredArgsConstructor;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

import java.util.function.Predicate;

/** A garbled {@code !msg} is no shortcut any more, so BreweryX would post a private message in public chat. */
@RequiredArgsConstructor
public class DrunkShortcutListener implements Listener {

    private static final String STAFF_PREFIX = "#";

    private final Predicate<String> shortcut;

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onDistort(PlayerChatDistortEvent event) {
        String written = event.getWrittenMessage();
        if (event.isAsynchronous() && (written.startsWith(STAFF_PREFIX) || shortcut.test(written))) {
            event.setDistortedMessage(written);
        }
    }
}
