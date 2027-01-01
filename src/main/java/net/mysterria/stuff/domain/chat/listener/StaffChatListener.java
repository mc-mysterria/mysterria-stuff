package net.mysterria.stuff.domain.chat.listener;

import io.papermc.paper.event.player.AsyncChatEvent;
import lombok.RequiredArgsConstructor;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import net.mysterria.stuff.domain.chat.model.source.ChatShortcut;
import net.mysterria.stuff.domain.chat.service.ChatLog;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

import java.util.function.Predicate;

/** Staff chat that was switched on or typed with its prefix. */
@RequiredArgsConstructor
public class StaffChatListener implements Listener {

    private static final String PERMISSION = "zelchat.command.staffchat";
    private static final String SWITCHED_ON = "zelchat:staffchat";
    private static final String PREFIX = "#";

    private final ChatLog log;
    private final Predicate<String> shortcut;

    // ZelChat decides at HIGHEST
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onChat(AsyncChatEvent event) {
        Player player = event.getPlayer();
        String text = PlainTextComponentSerializer.plainText().serialize(event.message());
        if (!player.hasPermission(PERMISSION) || shortcut.test(text)) return;
        if (player.hasMetadata(SWITCHED_ON) || text.startsWith(PREFIX)) {
            log.write(player.getUniqueId(), ChatShortcut.STAFF.getRouteId(), text);
        }
    }
}
