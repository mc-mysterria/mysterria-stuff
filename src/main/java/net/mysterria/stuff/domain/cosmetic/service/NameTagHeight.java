package net.mysterria.stuff.domain.cosmetic.service;

import lombok.RequiredArgsConstructor;
import net.mysterria.stuff.domain.cosmetic.model.Cosmetic;
import org.alexdev.unlimitednametags.api.UNTAPI;
import org.alexdev.unlimitednametags.hook.hat.HatHook;

import java.util.UUID;
import java.util.function.Function;

/** Lifts the name over a tall hat. */
@RequiredArgsConstructor
class NameTagHeight implements HatHook {

    /** UnlimitedNameTags lifts a name by a quarter block for every 14 units, a model has 16 pixels to a block. */
    private static final double UNITS_PER_PIXEL = 3.5;
    /** Pixels between the head and the bottom of a nameplate. */
    private static final int FREE = 3;

    private final Function<UUID, Cosmetic> hats;

    @Override
    public double getHigh(UUID player) {
        Cosmetic hat = hats.apply(player);
        return hat == null ? 0 : Math.max(0, hat.getHeight() - FREE) * UNITS_PER_PIXEL;
    }

    void open() {
        UNTAPI.getInstance().addHatHook(this);
    }

    void close() {
        UNTAPI.getInstance().removeHatHook(this);
    }

    static void refresh(UUID player) {
        UNTAPI.getInstance().forceRefresh(player);
    }
}
