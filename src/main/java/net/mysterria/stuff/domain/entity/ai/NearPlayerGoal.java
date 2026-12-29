package net.mysterria.stuff.domain.entity.ai;

import com.destroystokyo.paper.entity.ai.Goal;
import lombok.RequiredArgsConstructor;
import lombok.experimental.Delegate;
import org.bukkit.entity.Mob;

import java.util.function.BooleanSupplier;

/** The vanilla goal with another way to find its player: vanilla tests every player of the world. */
@RequiredArgsConstructor
public class NearPlayerGoal<T extends Mob> implements Goal<T> {

    private interface Asked {
        boolean shouldActivate();
    }

    @Delegate(excludes = Asked.class)
    private final Goal<T> vanilla;
    private final BooleanSupplier search;

    @Override
    public boolean shouldActivate() {
        return search.getAsBoolean();
    }
}
