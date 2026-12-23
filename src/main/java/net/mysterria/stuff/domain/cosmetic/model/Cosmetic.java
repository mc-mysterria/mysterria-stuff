package net.mysterria.stuff.domain.cosmetic.model;

import lombok.AllArgsConstructor;
import lombok.Getter;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.joml.Vector3f;

import java.util.List;

@Getter
@AllArgsConstructor
public class Cosmetic {

    private static final String PERMISSION = "mysterria.cosmetic.";

    private final String id;
    /** Null for an emote: owning it is enough. */
    private final String slot;
    private final String englishName;
    private final String ukrainianName;
    private final Material icon;
    /** The item model the menu shows in place of the icon, or null. */
    private final String picture;
    private final int ticks;
    private final List<Layer> layers;
    private final List<Effect> effects;
    private final Plate plate;
    /** Hats: the item model, and how many pixels it stands over the head. */
    private final NamespacedKey model;
    private final int height;
    /** Companions: left, up and forward of the player. */
    private final Vector3f place;
    private final boolean flies;

    public String permission() {
        return PERMISSION + id;
    }
}
