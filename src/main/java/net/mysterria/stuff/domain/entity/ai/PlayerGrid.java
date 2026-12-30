package net.mysterria.stuff.domain.entity.ai;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

public class PlayerGrid<P> {

    private static final int CELL = 32;
    // an enderman's follow range
    private static final int LARGEST_RANGE = 64;

    private final Long2ObjectMap<List<P>> cells = new Long2ObjectOpenHashMap<>();
    private final List<P> all = new ArrayList<>();

    public void clear() {
        cells.clear();
        all.clear();
    }

    public void add(P player, double x, double z) {
        cells.computeIfAbsent(key((int) Math.floor(x / CELL), (int) Math.floor(z / CELL)), cell -> new ArrayList<>(2)).add(player);
        all.add(player);
    }

    /** Asks about everybody who may be in range, and some who are not, until one passes. */
    public boolean any(int blockX, int blockZ, double range, Predicate<P> test) {
        int span = (int) Math.ceil(range);
        if (span > LARGEST_RANGE) {
            return any(all, test);
        }
        // the asker stands anywhere inside its block, hence one more on the far side
        for (int x = Math.floorDiv(blockX - span, CELL); x <= Math.floorDiv(blockX + span + 1, CELL); x++) {
            for (int z = Math.floorDiv(blockZ - span, CELL); z <= Math.floorDiv(blockZ + span + 1, CELL); z++) {
                List<P> here = cells.get(key(x, z));
                if (here != null && any(here, test)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static <P> boolean any(List<P> players, Predicate<P> test) {
        for (P player : players) {
            if (test.test(player)) {
                return true;
            }
        }
        return false;
    }

    private static long key(int cellX, int cellZ) {
        return (long) cellX << 32 | cellZ & 0xFFFFFFFFL;
    }
}
