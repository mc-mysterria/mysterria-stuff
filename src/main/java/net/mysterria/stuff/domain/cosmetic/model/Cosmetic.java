package net.mysterria.stuff.domain.cosmetic.model;

import lombok.AllArgsConstructor;
import lombok.Getter;
import org.bukkit.Material;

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
    private final int ticks;
    private final List<Layer> layers;
    private final Plate plate;

    public String permission() {
        return PERMISSION + id;
    }
}
