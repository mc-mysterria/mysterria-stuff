package net.mysterria.stuff.domain.cosmetic.model;

import java.util.List;

public class Slots {

    public static final String AURA = "aura";
    public static final String ARRIVAL = "arrival";
    public static final String NAMEPLATE = "nameplate";

    /** The order of the menu. */
    public static final List<String> ALL = List.of(AURA, ARRIVAL, NAMEPLATE, "hat", "companion", "courier", "ship",
            "look/giant_fireball", "look/travelers_door", "look/nine_suns", "look/star_rain");
}
