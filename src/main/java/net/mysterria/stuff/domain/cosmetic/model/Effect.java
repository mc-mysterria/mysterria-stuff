package net.mysterria.stuff.domain.cosmetic.model;

import lombok.AllArgsConstructor;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;
import org.joml.Vector3f;

import java.util.Collection;

/** A sound or particles that go with a scene, once at {@code from} or every {@code every} ticks until {@code until}. */
@AllArgsConstructor
public class Effect {

    private final int from;
    private final int until;
    private final int every;
    private final String sound;
    private final float volume;
    private final float pitch;
    private final Particle particle;
    private final BlockData block;
    private final int count;
    private final Vector3f at;
    private final Vector3f spread;
    private final float speed;

    /** @param base where the scene stands and which way it faces */
    public void play(int age, Location base, Collection<Player> viewers, boolean withSound) {
        if (age < from || age > until || (age - from) % every != 0) {
            return;
        }
        Vector ahead = base.getDirection();
        Location place = base.clone().add(ahead.clone().multiply(at.z)).add(new Vector(ahead.getZ(), 0, -ahead.getX()).multiply(at.x)).add(0, at.y, 0);
        for (Player viewer : viewers) {
            if (sound != null && withSound) {
                viewer.playSound(place, sound, volume, pitch);
            }
            if (particle != null) {
                viewer.spawnParticle(particle, place, count, spread.x, spread.y, spread.z, speed, block);
            }
        }
    }
}
