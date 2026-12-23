package net.mysterria.stuff.domain.cosmetic.listener;

import lombok.RequiredArgsConstructor;
import net.mysterria.stuff.domain.cosmetic.menu.WardrobeMenu;
import net.mysterria.stuff.domain.cosmetic.service.Showcase;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;

@RequiredArgsConstructor
public class ShowcaseListener implements Listener {

    private final Showcase showcase;
    private final WardrobeMenu menu;

    /** A right-click on a copy puts on what it wears. */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onClick(PlayerInteractEntityEvent event) {
        String id = showcase.wornBy(event.getRightClicked());
        if (id == null) {
            return;
        }
        event.setCancelled(true);
        Player player = event.getPlayer();
        if (event.getHand() == EquipmentSlot.HAND && menu.use(player, id)) {
            player.playSound(player, Sound.ITEM_ARMOR_EQUIP_LEATHER, 1, 1);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        showcase.close(event.getPlayer().getUniqueId());
    }
}
