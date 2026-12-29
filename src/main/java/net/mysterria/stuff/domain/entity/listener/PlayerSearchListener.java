package net.mysterria.stuff.domain.entity.listener;

import com.destroystokyo.paper.entity.ai.PaperCustomGoal;
import com.destroystokyo.paper.event.entity.EntityAddToWorldEvent;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.mysterria.stuff.domain.entity.ai.NearPlayerGoal;
import net.mysterria.stuff.domain.entity.ai.PlayerSearch;
import org.bukkit.craftbukkit.entity.CraftMob;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

import java.util.List;
import java.util.function.BooleanSupplier;

public class PlayerSearchListener implements Listener {

    private final PlayerSearch players = new PlayerSearch();

    @EventHandler(priority = EventPriority.MONITOR)
    public void onAddToWorld(EntityAddToWorldEvent event) {
        if (event.getEntity() instanceof CraftMob mob) {
            narrow(mob.getHandle(), mob.getHandle().getGoalSelector());
            narrow(mob.getHandle(), mob.getHandle().targetSelector);
        }
    }

    private void narrow(Mob mob, GoalSelector selector) {
        if (selector.getAvailableGoals().stream().noneMatch(wrapped -> players.of(mob, wrapped.getGoal()) != null)) {
            return;
        }
        // goals of the same priority win in the order they were added, so all of them go back in that order
        List<WrappedGoal> goals = List.copyOf(selector.getAvailableGoals());
        selector.getAvailableGoals().clear();
        for (WrappedGoal wrapped : goals) {
            BooleanSupplier search = players.of(mob, wrapped.getGoal());
            selector.getAvailableGoals().add(search == null ? wrapped : new WrappedGoal(wrapped.getPriority(),
                    new PaperCustomGoal<>(new NearPlayerGoal<>(wrapped.getGoal().asPaperGoal(), search))));
        }
    }
}
