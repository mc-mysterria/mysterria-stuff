package net.mysterria.stuff.domain.cosmetic.listener;

import lombok.RequiredArgsConstructor;
import net.mysterria.stuff.domain.cosmetic.menu.Window;
import org.bukkit.Bukkit;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.plugin.Plugin;

@RequiredArgsConstructor
public class WindowListener implements Listener {

    private final Plugin plugin;

    @EventHandler(priority = EventPriority.LOW)
    public void onClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder(false) instanceof Window window)) {
            return;
        }
        event.setCancelled(true);
        Runnable click = window.at(event.getRawSlot());
        if (click != null) {
            // a window can't be opened from inside the click
            Bukkit.getScheduler().runTask(plugin, click);
        }
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder(false) instanceof Window) {
            event.setCancelled(true);
        }
    }
}
