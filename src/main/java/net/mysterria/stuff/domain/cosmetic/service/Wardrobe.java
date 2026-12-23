package net.mysterria.stuff.domain.cosmetic.service;

import lombok.RequiredArgsConstructor;
import net.mysterria.stuff.domain.cosmetic.model.Cosmetic;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;

/** What a player has switched on. Other plugins read the same keys, only this class writes them. */
@RequiredArgsConstructor
public class Wardrobe {

    private static final NamespacedKey HIDE_OTHERS = new NamespacedKey("mysterria", "cosmetic/hide_others");
    private static final NamespacedKey SEES_OWN = new NamespacedKey("mysterria", "cosmetic/sees_own_aura");

    private final CosmeticCatalog catalog;

    public Cosmetic worn(Player player, String slot) {
        Cosmetic cosmetic = catalog.find(player.getPersistentDataContainer().get(key(slot), PersistentDataType.STRING));
        return cosmetic != null && slot.equals(cosmetic.getSlot()) && player.hasPermission(cosmetic.permission()) ? cosmetic : null;
    }

    public boolean wears(Player player, Cosmetic cosmetic) {
        return cosmetic.getSlot() != null
                && cosmetic.getId().equals(player.getPersistentDataContainer().get(key(cosmetic.getSlot()), PersistentDataType.STRING));
    }

    public void wear(Player player, Cosmetic cosmetic) {
        player.getPersistentDataContainer().set(key(cosmetic.getSlot()), PersistentDataType.STRING, cosmetic.getId());
    }

    public void takeOff(Player player, Cosmetic cosmetic) {
        if (wears(player, cosmetic)) {
            player.getPersistentDataContainer().remove(key(cosmetic.getSlot()));
        }
    }

    public void wearIfEmpty(Player player, Cosmetic cosmetic) {
        if (cosmetic.getSlot() != null && !player.getPersistentDataContainer().has(key(cosmetic.getSlot()))) {
            wear(player, cosmetic);
        }
    }

    public boolean hidesOthers(Player player) {
        return player.getPersistentDataContainer().has(HIDE_OTHERS);
    }

    public void setHidesOthers(Player player, boolean hidden) {
        if (hidden) {
            player.getPersistentDataContainer().set(HIDE_OTHERS, PersistentDataType.BYTE, (byte) 1);
        } else {
            player.getPersistentDataContainer().remove(HIDE_OTHERS);
        }
    }

    /** An aura stands in its owner's way in first person, so they only see it when they ask to. */
    public boolean seesOwnAura(Player player) {
        return player.getPersistentDataContainer().has(SEES_OWN);
    }

    public void setSeesOwnAura(Player player, boolean sees) {
        if (sees) {
            player.getPersistentDataContainer().set(SEES_OWN, PersistentDataType.BYTE, (byte) 1);
        } else {
            player.getPersistentDataContainer().remove(SEES_OWN);
        }
    }

    public void takeOffAll(Player player) {
        catalog.all().forEach(cosmetic -> {
            if (cosmetic.getSlot() != null) {
                takeOff(player, cosmetic);
            }
        });
    }

    private static NamespacedKey key(String slot) {
        return new NamespacedKey("mysterria", "cosmetic/" + slot);
    }
}
