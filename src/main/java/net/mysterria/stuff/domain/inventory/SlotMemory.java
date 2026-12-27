package net.mysterria.stuff.domain.inventory;

import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import org.bukkit.Bukkit;
import org.bukkit.craftbukkit.entity.CraftPlayer;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.function.BiPredicate;
import java.util.function.IntFunction;
import java.util.function.UnaryOperator;

/**
 * Each tick the server compares every slot of an open inventory with a copy it keeps. A copy that shares the item's data
 * is equal at a glance, but an item written anew with the same content no longer shares it and is compared in full from
 * then on, on every tick. This renews such copies.
 */
public class SlotMemory implements Runnable {

    private static final int EVERY_TICKS = 100;

    @Override
    public void run() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if ((player.getEntityId() + Bukkit.getCurrentTick()) % EVERY_TICKS == 0) {
                AbstractContainerMenu menu = ((CraftPlayer) player).getHandle().containerMenu;
                renew(menu.lastSlots, slot -> menu.slots.get(slot).getItem(), ItemStack::matches, ItemStack::copy);
            }
        }
    }

    static <T> void renew(List<T> known, IntFunction<T> current, BiPredicate<T, T> same, UnaryOperator<T> copy) {
        for (int slot = 0; slot < known.size(); slot++) {
            T item = current.apply(slot);
            // a real change is left to the server, which has to tell the player and the advancements about it
            if (item != known.get(slot) && same.test(known.get(slot), item)) {
                known.set(slot, copy.apply(item));
            }
        }
    }
}
