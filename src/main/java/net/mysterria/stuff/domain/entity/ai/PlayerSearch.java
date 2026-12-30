package net.mysterria.stuff.domain.entity.ai;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.TemptGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.craftbukkit.entity.CraftPlayer;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import java.util.HashMap;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;

/** What the vanilla goals ask when they look for a player, asked only of the players around the mob. */
public class PlayerSearch {

    private static final double SHORTEST_RANGE = 2;
    private static final String ENDERMAN_GOAL = "net.minecraft.world.entity.monster.Enderman$EndermanLookForPlayerGoal";

    private static final VarHandle TARGET_TYPE = field(NearestAttackableTargetGoal.class, "targetType", Class.class);
    private static final VarHandle INTERVAL = field(NearestAttackableTargetGoal.class, "randomInterval", int.class);
    private static final VarHandle CONDITIONS = field(NearestAttackableTargetGoal.class, "targetConditions", TargetingConditions.class);
    private static final VarHandle CALM_DOWN = field(TemptGoal.class, "calmDown", int.class);
    private static final VarHandle TEMPTING = field(TemptGoal.class, "items", Predicate.class);
    private static final Class<?> ENDERMAN = type(ENDERMAN_GOAL);
    private static final VarHandle STARED = field(ENDERMAN, "startAggroTargetConditions", TargetingConditions.class);
    private static final VarHandle PENDING = field(ENDERMAN, "pendingTarget", Player.class);

    private final Map<World, PlayerGrid<ServerPlayer>> grids = new HashMap<>();
    private int gridTick = -1;

    /** The search that replaces {@code goal.canUse()}, or null for a goal that looks for no player. */
    public BooleanSupplier of(Mob mob, Goal goal) {
        if (goal instanceof TemptGoal tempt) {
            // the instance is read live and spares the attribute map lookup on every check
            AttributeInstance range = mob.getAttribute(Attributes.TEMPT_RANGE);
            // the id spreads mobs loaded together over different ticks
            int[] asked = {mob.getId() >> 1};
            return () -> tempted(mob, tempt, range, asked);
        }
        if (!(goal instanceof NearestAttackableTargetGoal<?> attack) || TARGET_TYPE.get(attack) != Player.class) {
            return null;
        }
        AttributeInstance range = mob.getAttribute(Attributes.FOLLOW_RANGE);
        if (attack.getClass() == NearestAttackableTargetGoal.class) {
            return () -> attacks(mob, attack, range);
        }
        if (attack.getClass() == ENDERMAN) {
            return () -> stared(mob, attack, range);
        }
        return () -> inRange(mob, range.getValue(), player -> true) && attack.canUse();
    }

    // canUse also counts down the pause after the last treat
    private boolean tempted(Mob mob, TemptGoal goal, AttributeInstance range, int[] asked) {
        if ((int) CALM_DOWN.get(goal) > 0) {
            return goal.canUse();
        }
        // the server asks every other tick; a held treat noticed two ticks later looks the same
        if ((asked[0]++ & 1) != 0) {
            return false;
        }
        @SuppressWarnings("unchecked")
        Predicate<ItemStack> tempting = (Predicate<ItemStack>) TEMPTING.get(goal);
        return inRange(mob, range.getValue(),
                player -> tempting.test(player.getMainHandItem()) || tempting.test(player.getOffhandItem())) && goal.canUse();
    }

    private boolean attacks(Mob mob, NearestAttackableTargetGoal<?> goal, AttributeInstance range) {
        int interval = (int) INTERVAL.get(goal);
        if (interval > 0 && mob.getRandom().nextInt(interval) != 0) {
            return false;
        }
        LivingEntity target = nearest(mob, (TargetingConditions) CONDITIONS.get(goal), mob.getEyeY(), range.getValue());
        goal.setTarget(target);
        return target != null;
    }

    private boolean stared(Mob mob, NearestAttackableTargetGoal<?> goal, AttributeInstance range) {
        Player target = nearest(mob, (TargetingConditions) STARED.get(goal), mob.getY(), range.getValue());
        PENDING.set(goal, target);
        return target != null;
    }

    private ServerPlayer nearest(Mob mob, TargetingConditions conditions, double y, double range) {
        conditions.range(range);
        ServerLevel level = (ServerLevel) mob.level();
        ServerPlayer[] best = new ServerPlayer[1];
        double[] closest = {Double.MAX_VALUE};
        inRange(mob, range, player -> {
            // the distance first: the targeting test casts a ray
            double distance = player.distanceToSqr(mob.getX(), y, mob.getZ());
            if (distance < closest[0] && conditions.test(level, mob, player)) {
                best[0] = player;
                closest[0] = distance;
            }
            return false;
        });
        return best[0];
    }

    private boolean inRange(Mob mob, double range, Predicate<ServerPlayer> test) {
        PlayerGrid<ServerPlayer> grid = grid(mob);
        double reach = Math.max(range, SHORTEST_RANGE);
        return grid != null && grid.any(mob.getBlockX(), mob.getBlockZ(), reach,
                player -> mob.distanceToSqr(player.getX(), player.getY(), player.getZ()) <= reach * reach && test.test(player));
    }

    private PlayerGrid<ServerPlayer> grid(Mob mob) {
        if (gridTick != Bukkit.getCurrentTick()) {
            gridTick = Bukkit.getCurrentTick();
            grids.values().forEach(PlayerGrid::clear);
            Bukkit.getOnlinePlayers().forEach(player -> grids.computeIfAbsent(player.getWorld(), world -> new PlayerGrid<>())
                    .add(((CraftPlayer) player).getHandle(), player.getX(), player.getZ()));
        }
        return grids.get(mob.level().getWorld());
    }

    private static Class<?> type(String name) {
        try {
            return Class.forName(name);
        } catch (ClassNotFoundException e) {
            throw new IllegalStateException(e);
        }
    }

    private static VarHandle field(Class<?> owner, String name, Class<?> type) {
        try {
            return MethodHandles.privateLookupIn(owner, MethodHandles.lookup()).findVarHandle(owner, name, type);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }
}
