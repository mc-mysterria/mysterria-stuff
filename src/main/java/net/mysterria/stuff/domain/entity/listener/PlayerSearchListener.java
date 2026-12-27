package net.mysterria.stuff.domain.entity.listener;

import com.destroystokyo.paper.entity.ai.PaperCustomGoal;
import com.destroystokyo.paper.event.entity.EntityAddToWorldEvent;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.entity.ai.goal.TemptGoal;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.player.Player;
import net.mysterria.stuff.domain.entity.ai.NearPlayerGoal;
import net.mysterria.stuff.domain.entity.ai.PlayerGrid;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.craftbukkit.entity.CraftMob;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class PlayerSearchListener implements Listener {

    private static final VarHandle TARGET_TYPE = targetType();

    private final Map<World, PlayerGrid> grids = new HashMap<>();
    private int gridTick = -1;

    @EventHandler(priority = EventPriority.MONITOR)
    public void onAddToWorld(EntityAddToWorldEvent event) {
        if (event.getEntity() instanceof CraftMob mob) {
            narrow(mob.getHandle(), mob.getHandle().getGoalSelector());
            narrow(mob.getHandle(), mob.getHandle().targetSelector);
        }
    }

    private void narrow(Mob mob, GoalSelector selector) {
        if (selector.getAvailableGoals().stream().noneMatch(wrapped -> range(wrapped.getGoal()) != null)) {
            return;
        }
        // goals of the same priority win in the order they were added, so all of them go back in that order
        List<WrappedGoal> goals = List.copyOf(selector.getAvailableGoals());
        selector.getAvailableGoals().clear();
        for (WrappedGoal wrapped : goals) {
            Holder<Attribute> range = range(wrapped.getGoal());
            selector.getAvailableGoals().add(range == null ? wrapped
                    : new WrappedGoal(wrapped.getPriority(), narrowed(mob, wrapped.getGoal(), range)));
        }
    }

    private Goal narrowed(Mob mob, Goal goal, Holder<Attribute> range) {
        return new PaperCustomGoal<>(new NearPlayerGoal<>(goal.asPaperGoal(), () -> playerNear(mob, range)));
    }

    private Holder<Attribute> range(Goal goal) {
        if (goal instanceof TemptGoal) {
            return Attributes.TEMPT_RANGE;
        }
        return goal instanceof NearestAttackableTargetGoal<?> && TARGET_TYPE.get(goal) == Player.class ? Attributes.FOLLOW_RANGE : null;
    }

    private boolean playerNear(Mob mob, Holder<Attribute> range) {
        if (gridTick != Bukkit.getCurrentTick()) {
            gridTick = Bukkit.getCurrentTick();
            grids.values().forEach(PlayerGrid::clear);
            Bukkit.getOnlinePlayers().forEach(player ->
                    grids.computeIfAbsent(player.getWorld(), world -> new PlayerGrid()).add(player.getX(), player.getZ()));
        }
        PlayerGrid grid = grids.get(mob.level().getWorld());
        return grid != null && grid.near(mob.getBlockX(), mob.getBlockZ(), mob.getAttributeValue(range));
    }

    private static VarHandle targetType() {
        try {
            return MethodHandles.privateLookupIn(NearestAttackableTargetGoal.class, MethodHandles.lookup())
                    .findVarHandle(NearestAttackableTargetGoal.class, "targetType", Class.class);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }
}
