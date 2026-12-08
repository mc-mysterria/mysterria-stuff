package net.mysterria.stuff.domain.joinmessage.listener;

import lombok.RequiredArgsConstructor;
import net.mysterria.stuff.domain.joinmessage.service.JoinMessageStore;
import net.mysterria.stuff.util.text.AdventureUtil;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

@RequiredArgsConstructor
public class JoinQuitMessageListener implements Listener {

    private final JoinMessageStore store;

    @EventHandler(priority = EventPriority.HIGH)
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        String firstJoin = store.firstJoinMessageFor(player);
        if (!player.hasPlayedBefore() && firstJoin != null) {
            // Everyone but the newcomer: their screen is the cold open, and chat draws over it.
            Component welcome = AdventureUtil.parseUniversal(firstJoin);
            event.joinMessage(null);
            Bukkit.getConsoleSender().sendMessage(welcome);
            Bukkit.getOnlinePlayers().stream().filter(other -> !other.equals(player)).forEach(other -> other.sendMessage(welcome));
            return;
        }
        String message = store.resolveJoinMessage(player);
        event.joinMessage(message == null ? null : AdventureUtil.parsePlayerText(message));
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPlayerQuit(PlayerQuitEvent event) {
        String message = store.resolveQuitMessage(event.getPlayer());
        event.quitMessage(message == null ? null : AdventureUtil.parsePlayerText(message));
    }
}
