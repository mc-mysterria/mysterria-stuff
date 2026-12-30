package net.mysterria.stuff.domain.entity.ai;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertTrue;

class NearPlayerGoalTest {

    @Test
    void aPlayerInRangeIsNeverMissed() {
        Random random = new Random(7);
        for (int i = 0; i < 200_000; i++) {
            PlayerGrid<String> grid = new PlayerGrid<>();
            double range = random.nextDouble(1, 100);
            double x = random.nextDouble(-500, 500);
            double z = random.nextDouble(-500, 500);
            double angle = random.nextDouble(Math.TAU);
            double distance = random.nextDouble(range);
            grid.add("near", x + Math.cos(angle) * distance, z + Math.sin(angle) * distance);
            assertTrue(grid.any((int) Math.floor(x), (int) Math.floor(z), range, "near"::equals));
        }
    }

    @Test
    void anEndermanDoesNotAskTheWholeServer() {
        PlayerGrid<Integer> grid = new PlayerGrid<>();
        for (int player = 0; player < 200; player++) {
            grid.add(player, player * 100, 0);
        }
        Set<Integer> asked = new HashSet<>();
        grid.any(1000, 0, 64, player -> {
            asked.add(player);
            return false;
        });
        assertTrue(asked.equals(Set.of(10)), asked.toString());
    }

    @Test
    void anAnimalAsksOnlyThePlayersAroundIt() {
        PlayerGrid<Integer> grid = new PlayerGrid<>();
        for (int player = 0; player < 200; player++) {
            grid.add(player, player * 100, 0);
        }
        Set<Integer> asked = new HashSet<>();
        grid.any(1000, 0, 10, player -> {
            asked.add(player);
            return false;
        });
        assertTrue(asked.equals(Set.of(10)), asked.toString());
    }
}
