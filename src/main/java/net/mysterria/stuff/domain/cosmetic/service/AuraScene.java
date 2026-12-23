package net.mysterria.stuff.domain.cosmetic.service;

import lombok.Getter;
import net.mysterria.stuff.domain.cosmetic.model.Cosmetic;
import org.bukkit.Location;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

/** Rides the player, see {@link PassengerMounts}. */
@Getter
class AuraScene extends Scene {

    private static final double DRIFT = 4;
    private static final float YAW_STEP = 3;

    private final Cosmetic cosmetic;
    private final boolean withHat;

    AuraScene(Plugin plugin, Player owner, Cosmetic cosmetic, boolean withHat, int range) {
        // a hat takes the place of whatever the aura puts on the head
        super(plugin, owner, cosmetic.getLayers().stream().filter(layer -> !withHat || !layer.isOnHead()).toList(),
                seat(owner), height(owner), scale(owner), false, Integer.MAX_VALUE, range);
        this.cosmetic = cosmetic;
        this.withHat = withHat;
    }

    @Override
    protected void follow() {
        Player owner = getOwner();
        if (height(owner) != mount || scale(owner) != size) {
            mount = height(owner);
            size = scale(owner);
            repose();
        }
        Location now = seat(owner);
        if (now.getWorld() != base.getWorld()) {
            return;
        }
        // riders stay on the player by themselves: the server only keeps them in the same chunks and turns them
        boolean moved = now.distanceSquared(base) > DRIFT * DRIFT;
        boolean turned = Math.abs(Math.IEEEremainder(now.getYaw() - base.getYaw(), 360)) >= YAW_STEP;
        if (moved || turned) {
            base = now;
            place(!moved);
        }
    }

    /** A rider sits on top of the player's box, which is lower when sneaking and grows with the player. */
    private static Location seat(Player owner) {
        Location seat = owner.getLocation().add(0, height(owner), 0);
        seat.setYaw(owner.getBodyYaw());
        seat.setPitch(0);
        return seat;
    }

    private static float height(Player owner) {
        return (float) owner.getHeight();
    }

    static float scale(Player owner) {
        return (float) owner.getAttribute(Attribute.SCALE).getValue();
    }
}
