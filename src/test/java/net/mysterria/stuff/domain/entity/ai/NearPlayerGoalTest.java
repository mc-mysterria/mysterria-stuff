package net.mysterria.stuff.domain.entity.ai;

import com.destroystokyo.paper.entity.ai.Goal;
import com.destroystokyo.paper.entity.ai.GoalKey;
import com.destroystokyo.paper.entity.ai.GoalType;
import org.bukkit.entity.Mob;
import org.junit.jupiter.api.Test;

import java.util.EnumSet;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NearPlayerGoalTest {

    @Test
    void aPlayerInRangeIsNeverMissed() {
        Random random = new Random(7);
        for (int i = 0; i < 200_000; i++) {
            PlayerGrid grid = new PlayerGrid();
            double range = random.nextDouble(1, 100);
            double x = random.nextDouble(-500, 500);
            double z = random.nextDouble(-500, 500);
            double angle = random.nextDouble(Math.TAU);
            double distance = random.nextDouble(range);
            grid.add(x + Math.cos(angle) * distance, z + Math.sin(angle) * distance);
            assertTrue(grid.near((int) Math.floor(x), (int) Math.floor(z), range));
        }
    }

    @Test
    void aFarPlayerIsNotNear() {
        PlayerGrid grid = new PlayerGrid();
        grid.add(-100, 40);
        assertFalse(grid.near(-60, 40, 10));
        assertFalse(grid.near(-100, -40, 35));
        assertTrue(grid.near(-90, 45, 10));
    }

    @Test
    void vanillaSearchesOnlyWhileAPlayerIsNear() {
        PlayerGrid grid = new PlayerGrid();
        grid.add(1000, 1000);
        Vanilla vanilla = new Vanilla();
        for (int animal = 0; animal < 500; animal++) {
            int x = animal * 4;
            assertEquals(grid.near(x, 1000, 10), new NearPlayerGoal<>(vanilla, () -> grid.near(x, 1000, 10)).shouldActivate());
        }
        assertTrue(vanilla.searches > 0 && vanilla.searches <= 12, vanilla.searches + " searches");
    }

    private static class Vanilla implements Goal<Mob> {

        private int searches;

        @Override
        public boolean shouldActivate() {
            searches++;
            return true;
        }

        @Override
        public GoalKey<Mob> getKey() {
            return null;
        }

        @Override
        public EnumSet<GoalType> getTypes() {
            return EnumSet.of(GoalType.MOVE);
        }
    }
}
