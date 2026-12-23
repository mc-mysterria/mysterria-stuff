package net.mysterria.stuff.domain.cosmetic.model;

import lombok.AllArgsConstructor;
import lombok.Getter;
import org.bukkit.NamespacedKey;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.List;

@Getter
@AllArgsConstructor
public class Layer {

    private static final int STEP = 10;
    private static final float FLAT = 0.02f;

    private final List<NamespacedKey> frames;
    private final int frameTicks;
    private final Vector3f at;
    private final Vector3f scale;
    private final Vector3f rotate;
    private final boolean turns;
    private final float spin;
    private final Vector3f swing;
    private final float bobHeight;
    private final int bobTicks;
    private final int growTicks;
    private final Vector3f growFrom;
    private final Vector3f rise;
    /** The axis swing turns about: x, y or z. */
    private final char axis;
    /** Swings and bobs only while its companion is on the move. */
    private final boolean whileMoving;
    /** Left out while the player shows a hat. */
    private final boolean onHead;
    /** Moves through these and nothing else, or empty. Ends the way its last one says. */
    private final List<Key> keys;

    public boolean isKeyed() {
        return !keys.isEmpty();
    }

    /** Ticks the client glides from the pose at {@code age} to the next one; 0 when the layer stands still by then. */
    public int step(int age, boolean moving) {
        if (isKeyed()) {
            return keys.stream().mapToInt(Key::tick).filter(tick -> tick > age).findFirst().orElse(age) - age;
        }
        if (age < growTicks) {
            return growTicks - age;
        }
        if (whileMoving && !moving) {
            return 0;
        }
        if (swing != null) {
            return (int) swing.z;
        }
        return spin != 0 || bobHeight != 0 ? STEP : 0;
    }

    public NamespacedKey frame(int age) {
        return frames.get(age / frameTicks % frames.size());
    }

    /** The pose at {@code age}, for a display {@code mount} blocks above the feet of a body {@code size} times normal. */
    public Transformation pose(int age, float size, float mount, boolean moving) {
        if (isKeyed()) {
            return keyed(age, size, mount);
        }
        boolean still = whileMoving && !moving;
        float grown = growTicks == 0 ? 1 : Math.min(1f, age / (float) growTicks);
        Vector3f place = new Vector3f(at).add(new Vector3f(rise).mul(1 - grown));
        if (bobHeight != 0 && !still) {
            place.y += bobHeight * (float) Math.sin(Math.TAU * age / bobTicks);
        }
        Quaternionf turn = new Quaternionf().rotateY((float) Math.toRadians(spin * age / 20f % 360))
                .rotateZ((float) Math.toRadians(rotate.z)).rotateY((float) Math.toRadians(rotate.y)).rotateX((float) Math.toRadians(rotate.x));
        if (swing != null && !still) {
            boolean back = age < growTicks || (age - growTicks) / (int) swing.z % 2 == 0;
            float angle = (float) Math.toRadians(back ? swing.x : swing.y);
            switch (axis) {
                case 'x' -> turn.rotateX(angle);
                case 'z' -> turn.rotateZ(angle);
                default -> turn.rotateY(angle);
            }
        }
        Vector3f full = new Vector3f(growFrom).lerp(new Vector3f(1), grown).mul(scale).mul(size);
        return new Transformation(place.mul(size).sub(0, mount, 0), turn, full, new Quaternionf());
    }

    private Transformation keyed(int age, float size, float mount) {
        Key before = keys.getFirst();
        Key after = before;
        for (Key key : keys) {
            after = key;
            if (key.tick() >= age) {
                break;
            }
            before = key;
        }
        float way = after.tick() == before.tick() ? 1 : Math.clamp((age - before.tick()) / (float) (after.tick() - before.tick()), 0f, 1f);
        return new Transformation(new Vector3f(before.at()).lerp(after.at(), way).mul(size).sub(0, mount, 0),
                turn(before.rotate()).slerp(turn(after.rotate()), way),
                new Vector3f(before.scale()).lerp(after.scale(), way).mul(size), new Quaternionf());
    }

    private static Quaternionf turn(Vector3f degrees) {
        return new Quaternionf().rotateZ((float) Math.toRadians(degrees.z)).rotateY((float) Math.toRadians(degrees.y)).rotateX((float) Math.toRadians(degrees.x));
    }

    /** Sunk flat into the floor: how a layer leaves. */
    public Transformation gone(int age, float size, float mount) {
        Transformation pose = pose(age, size, mount, false);
        Vector3f flat = new Vector3f(pose.getScale());
        flat.y = FLAT;
        Vector3f floor = new Vector3f(pose.getTranslation());
        floor.y = FLAT - mount;
        return new Transformation(floor, pose.getLeftRotation(), flat, new Quaternionf());
    }
}
