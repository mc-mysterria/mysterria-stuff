package net.mysterria.stuff.domain.cosmetic.service;

import lombok.RequiredArgsConstructor;
import net.mysterria.stuff.domain.cosmetic.model.Cosmetic;
import net.mysterria.stuff.domain.cosmetic.model.Slots;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.entity.Pose;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Draws what players wear. Its task only runs while somebody wears something. */
@RequiredArgsConstructor
public class SceneService {

    private static final int REFRESH_TICKS = 10;
    private static final int REMOUNT_TICKS = 100;

    private final Plugin plugin;
    private final CosmeticCatalog catalog;
    private final Wardrobe wardrobe;
    private final Concealment concealment;
    private final ChronicleAuras chronicle;
    private final PassengerMounts mounts = new PassengerMounts();
    private final Set<UUID> wearers = new HashSet<>();
    private final Map<UUID, Scene> auras = new HashMap<>();
    private final Map<UUID, Scene> arrivals = new HashMap<>();
    // read by the name tag and chat threads
    private final Map<UUID, Cosmetic> nameplates = new ConcurrentHashMap<>();
    private BukkitTask task;
    private int clock;

    public void open() {
        mounts.open();
        Bukkit.getOnlinePlayers().forEach(this::joined);
    }

    public void close() {
        List.copyOf(wearers).forEach(this::forget);
        List.copyOf(arrivals.keySet()).forEach(this::endArrival);
        mounts.close();
    }

    public void joined(Player player) {
        mounts.joined(player);
        update(player);
    }

    public void left(Player player) {
        forget(player.getUniqueId());
        endArrival(player.getUniqueId());
        mounts.left(player);
    }

    /** Call after anything about the player's choices changed. */
    public void update(Player player) {
        if (wardrobe.worn(player, Slots.AURA) != null || wardrobe.worn(player, Slots.NAMEPLATE) != null) {
            wearers.add(player.getUniqueId());
        } else {
            forget(player.getUniqueId());
        }
        refresh();
        wake();
    }

    /** Takes everything off the player's surroundings at once; an aura comes back with the next refresh. */
    public void interrupt(Player player) {
        endAura(player.getUniqueId());
        endArrival(player.getUniqueId());
    }

    public void arrive(Player player, Cosmetic arrival) {
        endAura(player.getUniqueId());
        endArrival(player.getUniqueId());
        arrivals.put(player.getUniqueId(), new Scene(plugin, player, arrival, false, catalog.getRange()));
        refresh();
        wake();
    }

    /** The viewer's client just got the owner again, without anything riding them. */
    public void seen(Player viewer, Player owner) {
        Scene aura = auras.get(owner.getUniqueId());
        if (aura != null && aura.getViewers().contains(viewer)) {
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (auras.get(owner.getUniqueId()) == aura && aura.getViewers().contains(viewer)) {
                    mounts.send(viewer, owner);
                }
            });
        }
    }

    public Cosmetic shownNameplate(Player player) {
        return nameplates.get(player.getUniqueId());
    }

    private void wake() {
        if (task == null && !(wearers.isEmpty() && arrivals.isEmpty())) {
            task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1, 1);
        }
    }

    private void tick() {
        if (wearers.isEmpty() && arrivals.isEmpty()) {
            task.cancel();
            task = null;
            return;
        }
        clock++;
        for (Scene arrival : List.copyOf(arrivals.values())) {
            arrival.tick();
            if (arrival.isOver()) {
                endArrival(arrival.getOwner().getUniqueId());
            }
        }
        for (Scene aura : List.copyOf(auras.values())) {
            aura.tick();
            if (aura.isOver()) {
                endAura(aura.getOwner().getUniqueId());
            }
        }
        if (clock % REFRESH_TICKS == 0) {
            refresh();
        }
        if (clock % REMOUNT_TICKS == 0) {
            auras.values().forEach(aura -> aura.getViewers().forEach(viewer -> mounts.send(viewer, aura.getOwner())));
        }
    }

    private void refresh() {
        for (UUID id : List.copyOf(wearers)) {
            Player player = Bukkit.getPlayer(id);
            if (player == null) {
                forget(id);
                continue;
            }
            boolean hidden = concealment.isHidden(player);
            Cosmetic nameplate = hidden ? null : wardrobe.worn(player, Slots.NAMEPLATE);
            if (nameplate == null) {
                nameplates.remove(id);
            } else {
                nameplates.put(id, nameplate);
            }
            Cosmetic aura = hidden || !showsAura(player) ? null : wardrobe.worn(player, Slots.AURA);
            Scene scene = auras.get(id);
            if (scene != null && scene.getCosmetic() != aura) {
                endAura(id);
            }
            if (aura != null && !auras.containsKey(id)) {
                auras.put(id, new Scene(plugin, player, aura, true, catalog.getRange()));
            }
        }
        chooseViewers();
    }

    private boolean showsAura(Player player) {
        return !arrivals.containsKey(player.getUniqueId()) && !concealment.isFighting(player) && !concealment.isInIntro(player)
                && (player.getPose() == Pose.STANDING || player.getPose() == Pose.SNEAKING) && !chronicle.isWorn(player);
    }

    private void chooseViewers() {
        Map<Player, List<Scene>> near = new HashMap<>();
        List<Scene> scenes = new ArrayList<>(arrivals.values());
        scenes.addAll(auras.values());
        for (Scene scene : scenes) {
            Player owner = scene.getOwner();
            Set<Player> audience = new HashSet<>(owner.getTrackedBy());
            audience.add(owner);
            for (Player viewer : audience) {
                if (sees(viewer, owner)) {
                    near.computeIfAbsent(viewer, ignored -> new ArrayList<>()).add(scene);
                }
            }
        }
        Map<Scene, Set<Player>> chosen = new HashMap<>();
        near.forEach((viewer, seen) -> seen.stream()
                .sorted(Comparator.comparingDouble(scene -> scene.getOwner().getLocation().distanceSquared(viewer.getLocation())))
                .limit(catalog.getPerViewer())
                .forEach(scene -> chosen.computeIfAbsent(scene, ignored -> new HashSet<>()).add(viewer)));
        for (Scene scene : scenes) {
            Set<Player> before = Set.copyOf(scene.getViewers());
            scene.show(chosen.getOrDefault(scene, Set.of()));
            if (auras.get(scene.getOwner().getUniqueId()) == scene && !before.equals(scene.getViewers())) {
                mounts.set(scene);
                scene.getViewers().stream().filter(viewer -> !before.contains(viewer)).forEach(viewer -> mounts.send(viewer, scene.getOwner()));
            }
        }
    }

    private boolean sees(Player viewer, Player owner) {
        return !Concealment.isBedrock(viewer) && viewer.getWorld() == owner.getWorld()
                && (viewer.equals(owner) || !wardrobe.hidesOthers(viewer))
                && viewer.getLocation().distanceSquared(owner.getLocation()) <= catalog.getRange() * catalog.getRange();
    }

    private void forget(UUID id) {
        wearers.remove(id);
        nameplates.remove(id);
        endAura(id);
    }

    private void endAura(UUID id) {
        Scene aura = auras.remove(id);
        if (aura != null) {
            mounts.clear(aura.getOwner());
            aura.remove();
        }
    }

    private void endArrival(UUID id) {
        Scene arrival = arrivals.remove(id);
        if (arrival != null) {
            arrival.remove();
        }
    }
}
