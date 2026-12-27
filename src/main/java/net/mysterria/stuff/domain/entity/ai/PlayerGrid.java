package net.mysterria.stuff.domain.entity.ai;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;

public class PlayerGrid {

    private static final int CHUNK = 16;

    private final LongSet chunks = new LongOpenHashSet();

    public void clear() {
        chunks.clear();
    }

    public void add(double x, double z) {
        chunks.add(key((int) Math.floor(x / CHUNK), (int) Math.floor(z / CHUNK)));
    }

    public boolean near(int blockX, int blockZ, double range) {
        int reach = (int) Math.ceil(range / CHUNK);
        for (int x = (blockX >> 4) - reach; x <= (blockX >> 4) + reach; x++) {
            for (int z = (blockZ >> 4) - reach; z <= (blockZ >> 4) + reach; z++) {
                if (chunks.contains(key(x, z))) {
                    return true;
                }
            }
        }
        return false;
    }

    private static long key(int chunkX, int chunkZ) {
        return (long) chunkX << 32 | chunkZ & 0xFFFFFFFFL;
    }
}
