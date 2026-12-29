package net.mysterria.stuff.domain.entity.ai;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

public class PlayerGrid<P> {

    private static final int CHUNK = 16;
    private static final int LARGEST_REACH = 2;

    private final Long2ObjectMap<List<P>> chunks = new Long2ObjectOpenHashMap<>();
    private final List<P> all = new ArrayList<>();

    public void clear() {
        chunks.clear();
        all.clear();
    }

    public void add(P player, double x, double z) {
        chunks.computeIfAbsent(key((int) Math.floor(x / CHUNK), (int) Math.floor(z / CHUNK)), chunk -> new ArrayList<>(2)).add(player);
        all.add(player);
    }

    /** Asks about everybody who may be in range, and some who are not, until one passes. */
    public boolean any(int blockX, int blockZ, double range, Predicate<P> test) {
        int reach = (int) Math.ceil(range / CHUNK);
        if (reach > LARGEST_REACH) {
            return any(all, test);
        }
        for (int x = (blockX >> 4) - reach; x <= (blockX >> 4) + reach; x++) {
            for (int z = (blockZ >> 4) - reach; z <= (blockZ >> 4) + reach; z++) {
                List<P> here = chunks.get(key(x, z));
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

    private static long key(int chunkX, int chunkZ) {
        return (long) chunkX << 32 | chunkZ & 0xFFFFFFFFL;
    }
}
