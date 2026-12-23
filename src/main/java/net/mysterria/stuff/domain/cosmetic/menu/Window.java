package net.mysterria.stuff.domain.cosmetic.menu;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

import java.util.HashMap;
import java.util.Map;

/** A chest window that only takes clicks. Bukkit opens it, so its title keeps the font it is drawn in. */
public class Window implements InventoryHolder {

    private final Map<Integer, ItemStack> items = new HashMap<>();
    private final Map<Integer, Runnable> clicks = new HashMap<>();
    private Inventory inventory;

    void put(int slot, ItemStack item, Runnable click) {
        items.put(slot, item);
        clicks.put(slot, click);
    }

    void open(Player player, int rows, Component title) {
        inventory = Bukkit.createInventory(this, rows * 9, title);
        items.forEach(inventory::setItem);
        player.openInventory(inventory);
    }

    public Runnable at(int slot) {
        return clicks.get(slot);
    }

    @Override
    public @NotNull Inventory getInventory() {
        return inventory;
    }
}
