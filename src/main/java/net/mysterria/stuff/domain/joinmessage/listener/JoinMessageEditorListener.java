package net.mysterria.stuff.domain.joinmessage.listener;

import lombok.RequiredArgsConstructor;
import net.mysterria.stuff.domain.joinmessage.service.JoinMessageEditor;
import net.mysterria.stuff.util.item.TokenItem;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;

@RequiredArgsConstructor
public class JoinMessageEditorListener implements Listener {

    private final TokenItem token;
    private final JoinMessageEditor editor;

    @EventHandler
    public void onPlayerInteract(PlayerInteractEvent event) {
        if (!event.getAction().isRightClick() || event.getHand() != EquipmentSlot.HAND
                || !token.matches(event.getPlayer().getInventory().getItemInMainHand())) {
            return;
        }
        event.setCancelled(true);
        editor.open(event.getPlayer());
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        editor.joined(event.getPlayer());
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        editor.discard(event.getPlayer());
    }
}
