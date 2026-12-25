package net.mysterria.stuff.domain.cosmetic.service;

import net.mysterria.stuff.domain.cosmetic.model.Cosmetic;
import net.mysterria.stuff.domain.cosmetic.model.Slots;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.entity.Pose;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Stream;

/** Draws what players wear. Its task only runs while there is something to draw. */
public class SceneService {

    private static final int REFRESH_TICKS = 10;
    private static final int REMOUNT_TICKS = 100;
    private static final int PREVIEW_TICKS = 160;
    /** A courier leaves after five minutes, so a longer one was forgotten. */
    private static final int COURIER_TICKS = 20 * 60 * 10;

    private final Plugin plugin;
    private final CosmeticCatalog catalog;
    private final Wardrobe wardrobe;
    private final Concealment concealment;
    private final ChronicleAuras chronicle;
    private final PassengerMounts mounts = new PassengerMounts();
    private final HatPackets hats;
    private final boolean raisesNames = Bukkit.getPluginManager().isPluginEnabled("UnlimitedNameTags");
    private Runnable lowerNames;
    private final Set<UUID> wearers = new HashSet<>();
    private final Map<UUID, AuraScene> auras = new HashMap<>();
    private final Map<UUID, CompanionScene> companions = new HashMap<>();
    private final Map<UUID, Scene> arrivals = new HashMap<>();
    /** With their sender. */
    private final Map<Scene, UUID> couriers = new HashMap<>();
    // read by the name tag and chat threads
    private final Map<UUID, Cosmetic> nameplates = new ConcurrentHashMap<>();
    /** Until when a player sees the aura they just put on. */
    private final Map<UUID, Integer> previews = new HashMap<>();
    private BukkitTask task;
    private int clock;

    public SceneService(Plugin plugin, CosmeticCatalog catalog, Wardrobe wardrobe, Concealment concealment, ChronicleAuras chronicle) {
        this.plugin = plugin;
        this.catalog = catalog;
        this.wardrobe = wardrobe;
        this.concealment = concealment;
        this.chronicle = chronicle;
        hats = new HatPackets(plugin, wardrobe);
    }

    public void open() {
        mounts.open();
        hats.open();
        if (raisesNames) {
            NameTagHeight height = new NameTagHeight(hats::shown);
            height.open();
            lowerNames = height::close;
        }
        // for undead-postmans, in types both plugins have: "hidden" asks whether that player is concealed; "id", "place" and
        // "owner" draw a courier with layers and give back what ends it, or null for none
        Function<Map<String, Object>, Object> answers = asked -> asked.get("hidden") instanceof Player player
                ? (Object) concealment.isHidden(player)
                : drawCourier((String) asked.get("id"), (Location) asked.get("place"), (UUID) asked.get("owner"));
        Bukkit.getServicesManager().register(Function.class, answers, plugin, ServicePriority.Normal);
        Bukkit.getOnlinePlayers().forEach(this::joined);
    }

    public void close() {
        Bukkit.getServicesManager().unregisterAll(plugin);
        List.copyOf(wearers).forEach(this::forget);
        List.copyOf(arrivals.keySet()).forEach(this::endArrival);
        couriers.keySet().forEach(Scene::remove);
        couriers.clear();
        if (lowerNames != null) {
            lowerNames.run();
        }
        hats.close();
        mounts.close();
    }

    public void joined(Player player) {
        mounts.joined(player);
        update(player);
    }

    public void left(Player player) {
        previews.remove(player.getUniqueId());
        hats.left(player);
        forget(player.getUniqueId());
        endArrival(player.getUniqueId());
        mounts.left(player);
    }

    /** Call after anything about the player's choices changed. */
    public void update(Player player) {
        if (Stream.of(Slots.AURA, Slots.NAMEPLATE, Slots.HAT, Slots.COMPANION).anyMatch(slot -> wardrobe.worn(player, slot) != null)) {
            wearers.add(player.getUniqueId());
        } else {
            forget(player.getUniqueId());
        }
        if (wearers.contains(player.getUniqueId())) {
            refresh(player);
        }
        chooseViewers();
        hats.resendAll(player);
        wake();
    }

    /** Lets the player see the aura they are about to put on for a moment. */
    public void preview(Player player) {
        previews.put(player.getUniqueId(), clock + PREVIEW_TICKS);
    }

    /** Takes everything off the player's surroundings at once; it comes back with the next refresh. */
    public void interrupt(Player player) {
        endAura(player.getUniqueId());
        endCompanion(player.getUniqueId());
        endArrival(player.getUniqueId());
    }

    public void arrive(Player player, Cosmetic arrival) {
        endAura(player.getUniqueId());
        endArrival(player.getUniqueId());
        Location place = player.getLocation();
        place.setYaw(player.getBodyYaw());
        place.setPitch(0);
        arrivals.put(player.getUniqueId(), new Scene(plugin, player, arrival.getLayers(), place, 0, AuraScene.scale(player), false,
                arrival.getTicks(), catalog.getRange()).with(arrival.getEffects(), true));
        refresh();
        wake();
    }

    /** The viewer's client just got the owner again, bareheaded and without anything riding them. */
    public void seen(Player viewer, Player owner) {
        AuraScene aura = auras.get(owner.getUniqueId());
        boolean remount = aura != null && aura.getViewers().contains(viewer);
        if (!remount && hats.shown(owner.getUniqueId()) == null) {
            return;
        }
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (remount && auras.get(owner.getUniqueId()) == aura && aura.getViewers().contains(viewer)) {
                mounts.send(viewer, owner);
            }
            if (hats.shown(owner.getUniqueId()) != null) {
                hats.send(viewer, owner);
            }
        });
    }

    public Cosmetic shownNameplate(Player player) {
        return nameplates.get(player.getUniqueId());
    }

    private Runnable drawCourier(String id, Location place, UUID sender) {
        Cosmetic courier = catalog.find(id);
        if (courier == null || !Slots.COURIER.equals(courier.getSlot()) || courier.getLayers().isEmpty()) {
            return null;
        }
        Scene scene = new Scene(plugin, null, courier.getLayers(), place.clone(), 0, 1, true, COURIER_TICKS, catalog.getRange());
        couriers.put(scene, sender);
        scene.show(courierViewers(scene));
        wake();
        return scene::leave;
    }

    private boolean isIdle() {
        return wearers.isEmpty() && arrivals.isEmpty() && couriers.isEmpty();
    }

    private void wake() {
        if (task == null && !isIdle()) {
            task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1, 1);
        }
    }

    private void tick() {
        if (isIdle()) {
            task.cancel();
            task = null;
            return;
        }
        clock++;
        play(arrivals, this::endArrival);
        play(auras, this::endAura);
        play(companions, this::endCompanion);
        for (Scene courier : List.copyOf(couriers.keySet())) {
            courier.tick();
            if (courier.isOver()) {
                couriers.remove(courier);
                courier.remove();
            }
        }
        if (clock % REFRESH_TICKS == 0) {
            refresh();
        }
        if (clock % REMOUNT_TICKS == 0) {
            auras.values().forEach(aura -> aura.getViewers().forEach(viewer -> mounts.send(viewer, aura.getOwner())));
        }
    }

    private static <S extends Scene> void play(Map<UUID, S> scenes, Consumer<UUID> end) {
        for (Map.Entry<UUID, S> entry : List.copyOf(scenes.entrySet())) {
            entry.getValue().tick();
            if (entry.getValue().isOver()) {
                end.accept(entry.getKey());
            }
        }
    }

    private void refresh() {
        for (UUID id : List.copyOf(wearers)) {
            Player player = Bukkit.getPlayer(id);
            if (player == null) {
                forget(id);
                continue;
            }
            refresh(player);
        }
        chooseViewers();
    }

    private void refresh(Player player) {
        UUID id = player.getUniqueId();
        boolean hidden = concealment.isHidden(player);
        Cosmetic nameplate = hidden ? null : wardrobe.worn(player, Slots.NAMEPLATE);
        if (nameplate == null) {
            nameplates.remove(id);
        } else {
            nameplates.put(id, nameplate);
        }
        // in a fight opponents get to see the real helmet
        boolean inForm = concealment.isInForm(player);
        refreshHat(player, hidden || inForm || concealment.isFighting(player) ? null : wardrobe.worn(player, Slots.HAT));
        boolean bare = hidden || !hasRoom(player);
        refreshAura(player, bare || inForm || arrivals.containsKey(id) || chronicle.isWorn(player) ? null : wardrobe.worn(player, Slots.AURA));
        refreshCompanion(player, bare ? null : wardrobe.worn(player, Slots.COMPANION));
    }

    private void refreshHat(Player player, Cosmetic hat) {
        Cosmetic before = hats.shown(player.getUniqueId());
        hats.wear(player, hat);
        if (raisesNames && before != hat) {
            NameTagHeight.refresh(player.getUniqueId());
        }
    }

    private void refreshAura(Player player, Cosmetic aura) {
        UUID id = player.getUniqueId();
        boolean withHat = hats.shown(id) != null;
        AuraScene scene = auras.get(id);
        if (scene != null && (scene.getCosmetic() != aura || scene.isWithHat() != withHat)) {
            endAura(id);
        }
        if (aura != null && !auras.containsKey(id)) {
            auras.put(id, new AuraScene(plugin, player, aura, withHat, catalog.getRange()));
        }
    }

    private void refreshCompanion(Player player, Cosmetic companion) {
        UUID id = player.getUniqueId();
        CompanionScene scene = companions.get(id);
        if (scene != null && scene.getCosmetic() != companion) {
            endCompanion(id);
        }
        if (companion != null && !companions.containsKey(id)) {
            companions.put(id, new CompanionScene(plugin, player, companion, catalog.getRange()));
        }
    }

    private boolean hasRoom(Player player) {
        return !concealment.isFighting(player) && !concealment.isInIntro(player)
                && (player.getPose() == Pose.STANDING || player.getPose() == Pose.SNEAKING);
    }

    private void chooseViewers() {
        List<Scene> scenes = new ArrayList<>(arrivals.values());
        scenes.addAll(auras.values());
        Map<Scene, Set<Player>> chosen = nearest(scenes, catalog.getPerViewer());
        chosen.putAll(nearest(companions.values(), catalog.getCompanionsPerViewer()));
        arrivals.values().forEach(arrival -> arrival.show(chosen.getOrDefault(arrival, Set.of())));
        companions.values().forEach(companion -> companion.show(chosen.getOrDefault(companion, Set.of())));
        couriers.keySet().forEach(courier -> courier.show(courierViewers(courier)));
        for (AuraScene aura : auras.values()) {
            Set<Player> before = Set.copyOf(aura.getViewers());
            aura.show(chosen.getOrDefault(aura, Set.of()));
            if (!before.equals(aura.getViewers())) {
                mounts.set(aura);
                aura.getViewers().stream().filter(viewer -> !before.contains(viewer)).forEach(viewer -> mounts.send(viewer, aura.getOwner()));
            }
        }
    }

    /** Who sees which scene, when nobody sees more than {@code limit} of them. */
    private Map<Scene, Set<Player>> nearest(Collection<? extends Scene> scenes, int limit) {
        Map<Player, List<Map.Entry<Scene, Double>>> near = new HashMap<>();
        Map<Player, Location> places = new HashMap<>();
        double range = catalog.getRange() * catalog.getRange();
        for (Scene scene : scenes) {
            Player owner = scene.getOwner();
            Set<Player> audience = new HashSet<>(owner.getTrackedBy());
            if (!(scene instanceof AuraScene) || wardrobe.seesOwnAura(owner) || previews.getOrDefault(owner.getUniqueId(), 0) > clock) {
                audience.add(owner);
            }
            Location place = owner.getLocation();
            for (Player viewer : audience) {
                if (!sees(viewer, owner)) {
                    continue;
                }
                double distance = places.computeIfAbsent(viewer, Player::getLocation).distanceSquared(place);
                if (distance <= range) {
                    near.computeIfAbsent(viewer, ignored -> new ArrayList<>()).add(Map.entry(scene, distance));
                }
            }
        }
        Map<Scene, Set<Player>> chosen = new HashMap<>();
        near.forEach((viewer, seen) -> seen.stream()
                .sorted(Map.Entry.comparingByValue())
                .limit(limit)
                .forEach(scene -> chosen.computeIfAbsent(scene.getKey(), ignored -> new HashSet<>()).add(viewer)));
        return chosen;
    }

    private boolean sees(Player viewer, Player owner) {
        return !Concealment.isBedrock(viewer) && viewer.getWorld() == owner.getWorld()
                && (viewer.equals(owner) || !wardrobe.hidesOthers(viewer));
    }

    /** Everybody else gets the normal courier from undead-postmans, which follows the same rule. */
    private Set<Player> courierViewers(Scene courier) {
        Set<Player> viewers = new HashSet<>(courier.location().getNearbyPlayers(catalog.getRange()));
        viewers.removeIf(viewer -> Concealment.isBedrock(viewer)
                || wardrobe.hidesOthers(viewer) && !viewer.getUniqueId().equals(couriers.get(courier)));
        return viewers;
    }

    private void forget(UUID id) {
        wearers.remove(id);
        nameplates.remove(id);
        Player player = Bukkit.getPlayer(id);
        if (player != null) {
            refreshHat(player, null);
        }
        endAura(id);
        endCompanion(id);
    }

    private void endAura(UUID id) {
        AuraScene aura = auras.remove(id);
        if (aura != null) {
            mounts.clear(aura.getOwner());
            aura.remove();
        }
    }

    private void endCompanion(UUID id) {
        CompanionScene companion = companions.remove(id);
        if (companion != null) {
            companion.remove();
        }
    }

    private void endArrival(UUID id) {
        Scene arrival = arrivals.remove(id);
        if (arrival != null) {
            arrival.remove();
        }
    }
}
