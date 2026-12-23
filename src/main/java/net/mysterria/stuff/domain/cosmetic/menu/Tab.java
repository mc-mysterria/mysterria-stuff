package net.mysterria.stuff.domain.cosmetic.menu;

import lombok.Getter;
import net.mysterria.stuff.domain.cosmetic.model.Cosmetic;
import net.mysterria.stuff.domain.cosmetic.model.Slots;
import org.bukkit.Material;

@Getter
enum Tab {

    AURAS(Material.PAPER, "mysterria:cosmetic/sigil_fool", Slots.AURA),
    ARRIVALS(Material.PAPER, "mysterria:cosmetic/moon_disc", Slots.ARRIVAL),
    NAMES(Material.NAME_TAG, null, Slots.NAMEPLATE),
    COMPANY(Material.PAPER, "mysterria:cosmetic/example_top_hat", Slots.HAT, Slots.COMPANION, Slots.COURIER),
    SHIPS(Material.OAK_BOAT, null, "ship"),
    LOOKS(Material.FIRE_CHARGE, null, "look/"),
    EMOTES(Material.JUKEBOX, null);

    private final Material icon;
    private final String model;
    private final String[] slots;

    Tab(Material icon, String model, String... slots) {
        this.icon = icon;
        this.model = model;
        this.slots = slots;
    }

    /** Emotes are worn nowhere, so they have no slot. */
    boolean holds(Cosmetic cosmetic) {
        if (cosmetic.getSlot() == null) {
            return this == EMOTES;
        }
        for (String slot : slots) {
            if (cosmetic.getSlot().equals(slot) || slot.endsWith("/") && cosmetic.getSlot().startsWith(slot)) {
                return true;
            }
        }
        return false;
    }

    String key() {
        return "tab-" + name().toLowerCase();
    }
}
