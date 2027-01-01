package net.mysterria.stuff.domain.audit.listener;

import io.papermc.paper.event.player.AsyncChatEvent;
import lombok.RequiredArgsConstructor;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import net.mysterria.stuff.domain.audit.service.HawkeyeLog;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.plugin.Plugin;

import java.util.function.Predicate;

/** Staff chat that was switched on or typed with its prefix. ZelChat cancels the chat event, so Hawkeye never sees it. */
@RequiredArgsConstructor
public class StaffChatListener implements Listener {

    private static final String PERMISSION = "zelchat.command.staffchat";
    private static final String SWITCHED_ON = "zelchat:staffchat";
    private static final String PREFIX = "#";

    private final Plugin plugin;
    private final Predicate<String> shortcut;

    // ZelChat decides at HIGHEST
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onChat(AsyncChatEvent event) {
        Player player = event.getPlayer();
        String text = PlainTextComponentSerializer.plainText().serialize(event.message());
        if (!player.hasPermission(PERMISSION) || shortcut.test(text)) return;
        if (player.hasMetadata(SWITCHED_ON) || text.startsWith(PREFIX)) {
            Bukkit.getScheduler().runTask(plugin, () -> HawkeyeLog.command(player, "/staffchat " + text));
        }
    }
}
