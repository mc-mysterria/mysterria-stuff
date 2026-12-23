package net.mysterria.stuff.domain.cosmetic.model;

import java.util.List;

public class Slots {

    public static final String AURA = "aura";
    public static final String ARRIVAL = "arrival";
    public static final String NAMEPLATE = "nameplate";
    public static final String HAT = "hat";
    public static final String COMPANION = "companion";
    public static final String COURIER = "courier";

    /** The order of the menu. */
    public static final List<String> ALL = List.of(AURA, ARRIVAL, NAMEPLATE, HAT, COMPANION, COURIER, "ship",
            "look/giant_fireball", "look/travelers_door", "look/nine_suns", "look/star_rain");
}
