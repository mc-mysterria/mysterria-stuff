package net.mysterria.stuff.domain.joinmessage.listener;

import lombok.RequiredArgsConstructor;
import net.mysterria.stuff.domain.joinmessage.service.JoinMessageStore;
import net.mysterria.stuff.domain.joinmessage.service.JoinSoundService;
import net.mysterria.stuff.util.text.AdventureUtil;
import net.mysterria.stuff.util.text.ChatKind;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.metadata.MetadataValue;

@RequiredArgsConstructor
public class JoinQuitMessageListener implements Listener {

    private final JoinMessageStore store;
    private final JoinSoundService sounds;

    @EventHandler(priority = EventPriority.HIGH)
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        if (isVanished(player)) {
            event.joinMessage(null);
            return;
        }
        String firstJoin = store.firstJoinMessageFor(player);
        if (!player.hasPlayedBefore() && firstJoin != null) {
            // Everyone but the newcomer: their screen is the cold open, and chat draws over it.
            Component welcome = ChatKind.FATE.line("Newcomer", AdventureUtil.parseUniversal(firstJoin));
            event.joinMessage(null);
            Bukkit.getConsoleSender().sendMessage(welcome);
            Bukkit.getOnlinePlayers().stream().filter(other -> !other.equals(player)).forEach(other -> other.sendMessage(welcome));
            return;
        }
        String message = store.resolveJoinMessage(player);
        event.joinMessage(message == null ? null : ChatKind.INFO.line("Players", AdventureUtil.parsePlayerText(message)));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoinAnnounced(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        // vanish and server switches take the message away before this, and the sound must stay silent with it
        if (event.joinMessage() != null && player.hasPlayedBefore() && !isVanished(player)) {
            sounds.announce(player, store.joinSoundOf(player));
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPlayerQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        String message = isVanished(player) ? null : store.resolveQuitMessage(player);
        event.quitMessage(message == null ? null : ChatKind.INFO.line("Players", AdventureUtil.parsePlayerText(message)));
    }

    private static boolean isVanished(Player player) {
        return player.getMetadata("vanished").stream().anyMatch(MetadataValue::asBoolean);
    }
}
