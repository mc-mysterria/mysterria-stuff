package net.mysterria.stuff.domain.cosmetic.service;

import lombok.Getter;
import net.mysterria.stuff.domain.cosmetic.model.Cosmetic;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

/** Glides after its owner in a straight line, and stays put until they walk off. It has no body, so nothing is in its way. */
@Getter
class CompanionScene extends Scene {

    private static final double START = 1.6;
    private static final double ARRIVED = 0.3;
    private static final double LOST = 16;
    private static final double PACE = 0.35;
    private static final double SLOWEST = 0.15;
    private static final double LOOK_UP = 1.5;
    private static final double LOOK_DOWN = 6;

    private final Cosmetic cosmetic;
    private boolean walking;

    CompanionScene(Plugin plugin, Player owner, Cosmetic cosmetic, int range) {
        super(plugin, owner, cosmetic.getLayers(), beside(owner, cosmetic), 0, 1, true, Integer.MAX_VALUE, range);
        this.cosmetic = cosmetic;
    }

    @Override
    protected void follow() {
        if (age % GLIDE_TICKS != 0 || getOwner().getWorld() != base.getWorld()) {
            return;
        }
        if (base.distanceSquared(getOwner().getLocation()) > LOST * LOST) {
            base = beside(getOwner(), cosmetic);
            place(false);
            return;
        }
        Location goal = goal(getOwner(), cosmetic);
        Vector way = goal.toVector().subtract(base.toVector());
        if (!cosmetic.isFlies()) {
            way.setY(0);
        }
        double left = way.length();
        if (left < (walking ? ARRIVED : START)) {
            walking = false;
            setMoving(false);
            return;
        }
        walking = true;
        base.add(way.multiply(Math.min(1, Math.max(SLOWEST, left * PACE) / left)));
        base.setYaw((float) Math.toDegrees(Math.atan2(-way.getX(), way.getZ())));
        settle(base, getOwner(), cosmetic);
        place(false);
        setMoving(true);
    }

    private static Location beside(Player owner, Cosmetic cosmetic) {
        Location place = goal(owner, cosmetic);
        settle(place, owner, cosmetic);
        return place;
    }

    private static Location goal(Player owner, Cosmetic cosmetic) {
        Location goal = owner.getLocation();
        goal.setYaw(owner.getBodyYaw());
        goal.setPitch(0);
        Vector ahead = goal.getDirection();
        Vector left = new Vector(ahead.getZ(), 0, -ahead.getX());
        return goal.add(ahead.multiply(cosmetic.getPlace().z)).add(left.multiply(cosmetic.getPlace().x)).add(0, cosmetic.getPlace().y, 0);
    }

    private static void settle(Location place, Player owner, Cosmetic cosmetic) {
        if (cosmetic.isFlies()) {
            return;
        }
        Location from = place.clone();
        from.setY(owner.getY() + LOOK_UP);
        RayTraceResult floor = from.getBlock().isPassable()
                ? from.getWorld().rayTraceBlocks(from, new Vector(0, -1, 0), LOOK_DOWN, FluidCollisionMode.NEVER, true) : null;
        place.setY((floor == null ? owner.getY() : floor.getHitPosition().getY()) + cosmetic.getPlace().y);
    }
}
