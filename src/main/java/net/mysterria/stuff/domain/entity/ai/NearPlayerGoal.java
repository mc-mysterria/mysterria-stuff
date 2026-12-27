package net.mysterria.stuff.domain.entity.ai;

import com.destroystokyo.paper.entity.ai.Goal;
import lombok.RequiredArgsConstructor;
import lombok.experimental.Delegate;
import org.bukkit.entity.Mob;

import java.util.function.BooleanSupplier;

/** The vanilla goal, asked only while a player could be in its range: vanilla tests every player of the world instead. */
@RequiredArgsConstructor
public class NearPlayerGoal<T extends Mob> implements Goal<T> {

    private interface Asked {
        boolean shouldActivate();
    }

    @Delegate(excludes = Asked.class)
    private final Goal<T> vanilla;
    private final BooleanSupplier playerNear;

    @Override
    public boolean shouldActivate() {
        return playerNear.getAsBoolean() && vanilla.shouldActivate();
    }
}
