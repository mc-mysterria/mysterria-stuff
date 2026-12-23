package net.mysterria.stuff.domain.cosmetic.service;

import lombok.Getter;
import net.mysterria.stuff.domain.cosmetic.model.Effect;
import net.mysterria.stuff.domain.cosmetic.model.Layer;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Transformation;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** One cosmetic drawn in the world, an item display per layer. Only its viewers are sent the displays. */
class Scene {

    static final int GLIDE_TICKS = 3;
    private static final int LEAVE_TICKS = 10;
    private static final double BLOCKS_PER_RANGE = 64;

    /** Null for a scene that belongs to a place. */
    @Getter
    private final Player owner;
    private final Plugin plugin;
    private final List<Layer> layers;
    private final List<ItemDisplay> displays = new ArrayList<>();
    private final int[] nextPose;
    @Getter
    private final Set<Player> viewers = new HashSet<>();
    protected final boolean facing;
    protected Location base;
    protected float mount;
    protected float size;
    protected int age;
    private boolean moving;
    private int leaveAt;
    private List<Effect> effects = List.of();
    private boolean sound;

    /**
     * @param facing every layer turns with the scene, not just those with turns: true
     * @param ticks  how long it plays, leaving included
     */
    Scene(Plugin plugin, Player owner, List<Layer> layers, Location base, float mount, float size, boolean facing, int ticks, int range) {
        this.plugin = plugin;
        this.owner = owner;
        this.layers = layers;
        this.base = base;
        this.mount = mount;
        this.size = size;
        this.facing = facing;
        leaveAt = ticks - LEAVE_TICKS;
        nextPose = new int[layers.size()];
        for (Layer layer : layers) {
            displays.add(base.getWorld().spawn(at(layer), ItemDisplay.class, display -> {
                display.setPersistent(false);
                display.setVisibleByDefault(false);
                display.setItemStack(stack(layer.frame(0)));
                display.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
                // a creature in the dark stays dark, or it would show where its owner is
                display.setBrightness(facing ? null : new Display.Brightness(15, 15));
                display.setViewRange((float) (range / BLOCKS_PER_RANGE));
                display.setTeleportDuration(GLIDE_TICKS);
                display.setTransformation(layer.pose(0, size, mount, false));
            }));
        }
    }

    Location location() {
        return base;
    }

    boolean isOver() {
        return age >= leaveAt + LEAVE_TICKS || displays.stream().anyMatch(display -> !display.isValid())
                || owner != null && owner.getWorld() != base.getWorld();
    }

    /** The sounds and particles that go with it. */
    Scene with(List<Effect> effects, boolean sound) {
        this.effects = effects;
        this.sound = sound;
        return this;
    }

    void leave() {
        leaveAt = Math.min(leaveAt, age + 1);
    }

    int[] displayIds() {
        return displays.stream().mapToInt(ItemDisplay::getEntityId).toArray();
    }

    final void tick() {
        age++;
        effects.forEach(effect -> effect.play(age, base, viewers, sound));
        boolean leaving = age >= leaveAt;
        if (age == leaveAt) {
            each((layer, i) -> {
                if (!layer.isKeyed()) {
                    glide(i, layer.gone(age, size, mount), LEAVE_TICKS);
                }
            });
        }
        if (!leaving) {
            follow();
        }
        each((layer, i) -> {
            if (leaving && !layer.isKeyed()) {
                return;
            }
            if (layer.getFrames().size() > 1 && age % layer.getFrameTicks() == 0) {
                displays.get(i).setItemStack(stack(layer.frame(age)));
            }
            if (age >= nextPose[i]) {
                int step = layer.step(age, moving);
                nextPose[i] = step == 0 ? Integer.MAX_VALUE : age + step;
                if (step > 0) {
                    glide(i, layer.pose(age + step, size, mount, moving), step);
                }
            }
        });
    }

    void show(Set<Player> wanted) {
        for (Player viewer : List.copyOf(viewers)) {
            if (!wanted.contains(viewer)) {
                viewers.remove(viewer);
                displays.forEach(display -> viewer.hideEntity(plugin, display));
            }
        }
        for (Player viewer : wanted) {
            if (viewers.add(viewer)) {
                displays.forEach(display -> viewer.showEntity(plugin, display));
            }
        }
    }

    void remove() {
        displays.forEach(ItemDisplay::remove);
        viewers.clear();
    }

    /** Keeps the scene where it belongs, once a tick. */
    protected void follow() {
    }

    protected void setMoving(boolean moving) {
        if (this.moving == moving) {
            return;
        }
        this.moving = moving;
        each((layer, i) -> {
            if (layer.isWhileMoving()) {
                glide(i, layer.pose(age + GLIDE_TICKS, size, mount, moving), GLIDE_TICKS);
                nextPose[i] = age + GLIDE_TICKS;
            }
        });
    }

    protected void repose() {
        each((layer, i) -> {
            glide(i, layer.pose(age + GLIDE_TICKS, size, mount, moving), GLIDE_TICKS);
            nextPose[i] = age + GLIDE_TICKS;
        });
    }

    protected void place(boolean onlyTurned) {
        each((layer, i) -> {
            if (!onlyTurned || facing || layer.isTurns()) {
                displays.get(i).teleport(at(layer));
            }
        });
    }

    private Location at(Layer layer) {
        Location at = base.clone();
        if (!facing && !layer.isTurns()) {
            at.setYaw(0);
        }
        return at;
    }

    private void glide(int i, Transformation pose, int ticks) {
        ItemDisplay display = displays.get(i);
        display.setInterpolationDelay(0);
        display.setInterpolationDuration(ticks);
        display.setTransformation(pose);
    }

    private void each(LayerAction action) {
        for (int i = 0; i < displays.size(); i++) {
            action.accept(layers.get(i), i);
        }
    }

    private static ItemStack stack(NamespacedKey model) {
        ItemStack stack = new ItemStack(Material.PAPER);
        stack.editMeta(meta -> meta.setItemModel(model));
        return stack;
    }

    private interface LayerAction {
        void accept(Layer layer, int index);
    }
}
