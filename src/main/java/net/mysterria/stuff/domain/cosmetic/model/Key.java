package net.mysterria.stuff.domain.cosmetic.model;

import org.joml.Vector3f;

/** Where a layer is at one tick of its scene. The client glides from one to the next. */
public record Key(int tick, Vector3f at, Vector3f scale, Vector3f rotate) {
}
