package net.mysterria.stuff.domain.cosmetic.service;

import lombok.Getter;
import net.mysterria.stuff.domain.cosmetic.model.Cosmetic;
import net.mysterria.stuff.domain.cosmetic.model.Layer;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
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

/** One cosmetic drawn around a player, an item display per layer. Only its viewers are sent the displays. */
class Scene {

    private static final int LEAVE_TICKS = 10;
    private static final int GLIDE_TICKS = 3;
    private static final double DRIFT = 4;
    private static final float YAW_STEP = 3;
    private static final double BLOCKS_PER_RANGE = 64;

    @Getter
    private final Player owner;
    @Getter
    private final Cosmetic cosmetic;
    private final Plugin plugin;
    private final boolean riding;
    private final List<ItemDisplay> displays = new ArrayList<>();
    private final int[] nextPose;
    @Getter
    private final Set<Player> viewers = new HashSet<>();
    private Location base;
    private float mount;
    private float size;
    private int age;

    /** @param riding stays on the player, else it plays where the player stands now */
    Scene(Plugin plugin, Player owner, Cosmetic cosmetic, boolean riding, int range) {
        this.plugin = plugin;
        this.owner = owner;
        this.cosmetic = cosmetic;
        this.riding = riding;
        nextPose = new int[cosmetic.getLayers().size()];
        measure();
        base = place();
        for (Layer layer : cosmetic.getLayers()) {
            displays.add(base.getWorld().spawn(at(layer), ItemDisplay.class, display -> {
                display.setPersistent(false);
                display.setVisibleByDefault(false);
                display.setItemStack(stack(layer.frame(0)));
                display.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
                display.setBrightness(new Display.Brightness(15, 15));
                display.setViewRange((float) (range / BLOCKS_PER_RANGE));
                display.setTeleportDuration(GLIDE_TICKS);
                display.setTransformation(layer.pose(0, size, mount));
            }));
        }
    }

    boolean isOver() {
        return !riding && age >= cosmetic.getTicks() || displays.stream().anyMatch(display -> !display.isValid())
                || owner.getWorld() != base.getWorld();
    }

    int[] displayIds() {
        return displays.stream().mapToInt(ItemDisplay::getEntityId).toArray();
    }

    void tick() {
        age++;
        if (riding) {
            follow();
        } else if (age >= cosmetic.getTicks() - LEAVE_TICKS) {
            if (age == cosmetic.getTicks() - LEAVE_TICKS) {
                each((layer, i) -> glide(i, layer.gone(age, size, mount), LEAVE_TICKS));
            }
            return;
        }
        each((layer, i) -> {
            if (layer.getFrames().size() > 1 && age % layer.getFrameTicks() == 0) {
                displays.get(i).setItemStack(stack(layer.frame(age)));
            }
            if (age >= nextPose[i]) {
                int step = layer.step(age);
                nextPose[i] = step == 0 ? Integer.MAX_VALUE : age + step;
                if (step > 0) {
                    glide(i, layer.pose(age + step, size, mount), step);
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

    private void follow() {
        if (measure()) {
            each((layer, i) -> {
                glide(i, layer.pose(age + GLIDE_TICKS, size, mount), GLIDE_TICKS);
                nextPose[i] = age + GLIDE_TICKS;
            });
        }
        Location now = place();
        if (now.getWorld() != base.getWorld()) {
            return;
        }
        // riders stay on the player by themselves: the server only keeps them in the same chunks and turns them
        boolean moved = now.distanceSquared(base) > DRIFT * DRIFT;
        boolean turned = Math.abs(Math.IEEEremainder(now.getYaw() - base.getYaw(), 360)) >= YAW_STEP;
        if (!moved && !turned) {
            return;
        }
        base = now;
        each((layer, i) -> {
            if (moved || layer.isTurns()) {
                displays.get(i).teleport(at(layer));
            }
        });
    }

    /** A rider sits on top of the player's box, which is lower when sneaking and grows with the player. */
    private boolean measure() {
        float height = riding ? (float) owner.getHeight() : 0;
        float scale = (float) owner.getAttribute(Attribute.SCALE).getValue();
        if (height == mount && scale == size) {
            return false;
        }
        mount = height;
        size = scale;
        return true;
    }

    private Location place() {
        Location place = owner.getLocation().add(0, mount, 0);
        place.setYaw(owner.getBodyYaw());
        place.setPitch(0);
        return place;
    }

    private Location at(Layer layer) {
        Location at = base.clone();
        if (!layer.isTurns()) {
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
            action.accept(cosmetic.getLayers().get(i), i);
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
