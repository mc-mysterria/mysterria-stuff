package net.mysterria.stuff.domain.chat.listener;

import io.papermc.paper.event.player.AsyncChatEvent;
import lombok.RequiredArgsConstructor;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import net.mysterria.stuff.domain.chat.service.ChatShortcutService;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

/**
 * ZelChat would count {@code !msg} as a chat message, and then refuse the real {@code /msg} because of its
 * cooldown between two messages.
 */
@RequiredArgsConstructor
public class EarlyShortcutListener implements Listener {

    private final ChatShortcutService shortcuts;

    // ZelChat listens at HIGHEST
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onChat(AsyncChatEvent event) {
        if (shortcuts.runBeforeZelChat(event.getPlayer(), PlainTextComponentSerializer.plainText().serialize(event.message()))) {
            event.setCancelled(true);
        }
    }
}
