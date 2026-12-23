package net.mysterria.stuff.domain.cosmetic.service;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ResolvableProfile;
import lombok.RequiredArgsConstructor;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.mysterria.stuff.domain.cosmetic.model.Cosmetic;
import net.mysterria.stuff.domain.cosmetic.model.Slots;
import net.mysterria.stuff.util.log.PrettyLogger;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Copies of a player side by side, each wearing one thing. Other plugins add theirs (emotes, blades, guns) by
 * registering a Function in the services manager that answers {"showcase": "list"} with maps of "id", "group" and
 * "name", and {"showcase": id, "on": the copy, "skin": the player} with what takes it off again, or null.
 */
@RequiredArgsConstructor
public class Showcase {

    private static final Map<String, String> GROUPS = groups();
    private static final String ASK = "showcase";
    private static final String GUNS = "guns";
    /** The samples of docs/CUSTOM_COSMETICS.md (mysterria-resources), which nobody buys. */
    private static final String SAMPLE = "example-";
    private static final int PER_ROW = 8;
    private static final double AHEAD = 5;
    private static final double SPACING = 3.2;
    private static final double ROW_SPACING = 4.5;
    private static final double LABEL_HEIGHT = 2.35;
    private static final double PLATE_HEIGHT = 2.05;
    private static final int MOST_TICKS = 20 * 60 * 15;
    private static final int REFRESH_TICKS = 10;
    private static final int PAUSE_TICKS = 30;
    private static final int RIG_OFF_TICKS = 5;
    private static final double LEFT_BEHIND = 80;
    private static final double FILM_AHEAD = 3.5;
    private static final int FILM_READY_TICKS = 20 * 6;
    private static final int FILM_TICKS = 20 * 8;
    private static final int CARD_TICKS = 30;
    private static final double CARD_HEIGHT = 1.5;
    private static final double FLOOR_ABOVE = 3;
    private static final double FLOOR_BELOW = 8;

    private final Plugin plugin;
    private final CosmeticCatalog catalog;
    private final Map<UUID, Stage> stages = new HashMap<>();
    private BukkitTask task;

    private static Map<String, String> groups() {
        Map<String, String> groups = new LinkedHashMap<>();
        groups.put("auras", Slots.AURA);
        groups.put("arrivals", Slots.ARRIVAL);
        groups.put("names", Slots.NAMEPLATE);
        groups.put("hats", Slots.HAT);
        groups.put("companions", Slots.COMPANION);
        groups.put("couriers", Slots.COURIER);
        return groups;
    }

    /** What can be asked for: every group with something in it. */
    public List<String> choices() {
        List<String> choices = new ArrayList<>(List.of("all"));
        entries(null).stream().map(Entry::group).distinct().forEach(choices::add);
        return choices;
    }

    /** @return how many copies stand there now */
    public int open(Player player, String group) {
        close(player.getUniqueId());
        List<List<Entry>> rows = new ArrayList<>();
        Map<String, List<Entry>> byGroup = new LinkedHashMap<>();
        for (Entry entry : entries(player, group)) {
            byGroup.computeIfAbsent(entry.group(), ignored -> new ArrayList<>()).add(entry);
        }
        for (List<Entry> entries : byGroup.values()) {
            for (int from = 0; from < entries.size(); from += PER_ROW) {
                rows.add(entries.subList(from, Math.min(entries.size(), from + PER_ROW)));
            }
        }
        if (rows.isEmpty()) {
            return 0;
        }
        Location start = player.getLocation();
        start.setPitch(0);
        Stage stage = stage(player, start, List.of());
        Vector ahead = start.getDirection();
        Vector right = new Vector(-ahead.getZ(), 0, ahead.getX());
        for (int row = 0; row < rows.size(); row++) {
            List<Entry> entries = rows.get(row);
            for (int i = 0; i < entries.size(); i++) {
                Location at = start.clone().add(ahead.clone().multiply(AHEAD + row * ROW_SPACING))
                        .add(right.clone().multiply((i - (entries.size() - 1) / 2.0) * SPACING));
                at.setY(floor(at));
                at.setYaw(start.getYaw() + 180);
                Figure figure = new Figure(player, entries.get(i), at);
                figure.label();
                stage.figures.add(figure);
            }
        }
        return stage.figures.size();
    }

    /**
     * One copy after another on the same spot, for a screen recording: a card with the name, then the look without it.
     *
     * @return how many seconds it takes, 0 when there is nothing to show
     */
    public int film(Player player, String group) {
        close(player.getUniqueId());
        List<Entry> reel = entries(player, group);
        if (reel.isEmpty()) {
            return 0;
        }
        Location at = player.getLocation();
        at.setPitch(0);
        at.add(at.getDirection().multiply(FILM_AHEAD));
        at.setY(floor(at));
        at.setYaw(at.getYaw() + 180);
        stage(player, at, reel).nextAt = FILM_READY_TICKS;
        return (FILM_READY_TICKS + reel.size() * (CARD_TICKS + FILM_TICKS) + CARD_TICKS) / 20;
    }

    private Stage stage(Player player, Location at, List<Entry> reel) {
        Stage stage = new Stage(player, at, reel);
        stages.put(player.getUniqueId(), stage);
        if (task == null) {
            task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1, 1);
        }
        return stage;
    }

    public boolean close(UUID owner) {
        Stage stage = stages.remove(owner);
        if (stage == null) {
            return false;
        }
        stage.clear();
        return true;
    }

    public void closeAll() {
        List.copyOf(stages.keySet()).forEach(this::close);
        if (task != null) {
            task.cancel();
            task = null;
        }
    }

    /** The id of what this copy wears, or null when it is not one of ours. */
    public String wornBy(Entity entity) {
        return stages.values().stream().flatMap(stage -> stage.figures.stream())
                .filter(figure -> figure.body.equals(entity)).map(figure -> figure.entry.id()).findFirst().orElse(null);
    }

    private void tick() {
        for (Map.Entry<UUID, Stage> entry : List.copyOf(stages.entrySet())) {
            Stage stage = entry.getValue();
            Player owner = stage.owner;
            stage.age++;
            if (!owner.isOnline() || owner.getWorld() != stage.at.getWorld() || stage.reel.isEmpty() && stage.age > MOST_TICKS
                    || owner.getLocation().distanceSquared(stage.at) > LEFT_BEHIND * LEFT_BEHIND || isFilmOver(stage)) {
                close(entry.getKey());
                continue;
            }
            stage.figures.forEach(Figure::tick);
        }
        if (stages.isEmpty()) {
            task.cancel();
            task = null;
        }
    }

    /** Turns the film's page when it is time: card, look, card, look, and a last card. */
    private boolean isFilmOver(Stage stage) {
        if (stage.reel.isEmpty() || stage.age < stage.nextAt) {
            return false;
        }
        boolean ended = stage.shown == stage.reel.size();
        if (stage.card == null) {
            stage.clear();
            stage.card = text(stage.at, CARD_HEIGHT, ended ? Component.text("The end") : stage.reel.get(stage.shown).name());
            stage.nextAt = stage.age + CARD_TICKS;
            return false;
        }
        if (ended) {
            return true;
        }
        stage.clear();
        Figure figure = new Figure(stage.owner, stage.reel.get(stage.shown++), stage.at);
        stage.figures.add(figure);
        // an arrival is filmed once, up to where it would start again
        stage.nextAt = stage.age + Math.min(FILM_TICKS, figure.replayEvery - 1);
        return false;
    }

    private List<Entry> entries(Player viewer, String group) {
        return entries(viewer).stream().filter(entry -> group.equals("all") || group.equals(entry.group())).toList();
    }

    private List<Entry> entries(Player viewer) {
        List<Entry> entries = new ArrayList<>();
        GROUPS.forEach((group, slot) -> catalog.all().stream().filter(cosmetic -> slot.equals(cosmetic.getSlot()) && !cosmetic.getId().startsWith(SAMPLE))
                .filter(cosmetic -> !cosmetic.getLayers().isEmpty() || cosmetic.getPlate() != null || cosmetic.getModel() != null)
                .forEach(cosmetic -> entries.add(new Entry(cosmetic.getId(), group,
                        viewer == null ? Component.empty() : Component.text(catalog.name(cosmetic, viewer)), figure -> dress(figure, cosmetic)))));
        List<Entry> others = new ArrayList<>();
        for (RegisteredServiceProvider<Function> service : Bukkit.getServicesManager().getRegistrations(Function.class)) {
            if (service.getPlugin() != plugin) {
                others.addAll(othersOf(service, viewer));
            }
        }
        // the guns are the longest list, so they go last
        others.stream().filter(entry -> !entry.group().equals(GUNS)).forEach(entries::add);
        others.stream().filter(entry -> entry.group().equals(GUNS)).forEach(entries::add);
        return entries;
    }

    @SuppressWarnings("unchecked")
    private List<Entry> othersOf(RegisteredServiceProvider<Function> service, Player viewer) {
        Function<Map<String, Object>, Object> provider = service.getProvider();
        List<Entry> entries = new ArrayList<>();
        try {
            Map<String, Object> asked = new HashMap<>(Map.of(ASK, "list"));
            asked.put("viewer", viewer);
            if (provider.apply(asked) instanceof List<?> list) {
                for (Map<String, Object> one : (List<Map<String, Object>>) list) {
                    String id = (String) one.get("id");
                    entries.add(new Entry(id, (String) one.get("group"), (Component) one.get("name"), figure ->
                            figure.end = (Runnable) provider.apply(Map.of(ASK, id, "on", figure.body, "skin", figure.owner))));
                }
            }
        } catch (RuntimeException e) {
            PrettyLogger.warn(service.getPlugin().getName() + " could not answer the showcase: " + e);
        }
        return entries;
    }

    private void dress(Figure figure, Cosmetic cosmetic) {
        switch (cosmetic.getSlot()) {
            case Slots.NAMEPLATE -> figure.text(PLATE_HEIGHT, MiniMessage.miniMessage().deserialize(cosmetic.getPlate().overhead(figure.owner.getName())));
            case Slots.HAT -> {
                ItemStack hat = new ItemStack(Material.PAPER);
                hat.setData(DataComponentTypes.ITEM_MODEL, Key.key(cosmetic.getModel() + "_worn"));
                figure.body.getEquipment().setItem(EquipmentSlot.HEAD, hat);
            }
            case Slots.ARRIVAL -> {
                figure.replayEvery = cosmetic.getTicks() + PAUSE_TICKS;
                figure.play = () -> figure.scene(cosmetic, figure.at, false, cosmetic.getTicks());
            }
            case Slots.COMPANION, Slots.COURIER -> {
                Vector ahead = figure.at.getDirection();
                figure.play = () -> figure.scene(cosmetic, figure.at.clone().add(ahead.multiply(0.4)).add(new Vector(ahead.getZ(), 0, -ahead.getX()).normalize().multiply(1.1)),
                        true, Integer.MAX_VALUE);
            }
            default -> figure.play = () -> figure.scene(cosmetic, figure.at, false, Integer.MAX_VALUE);
        }
    }

    private static double floor(Location at) {
        Location from = at.clone().add(0, FLOOR_ABOVE, 0);
        while (from.getY() > at.getY() && !from.getBlock().isPassable()) {
            from.subtract(0, 1, 0);
        }
        RayTraceResult floor = at.getWorld().rayTraceBlocks(from, new Vector(0, -1, 0), FLOOR_BELOW, FluidCollisionMode.NEVER, true);
        return floor == null ? at.getY() : floor.getHitPosition().getY();
    }

    private static TextDisplay text(Location at, double height, Component text) {
        return at.getWorld().spawn(at.clone().add(0, height, 0), TextDisplay.class, display -> {
            display.setPersistent(false);
            display.text(text);
            display.setBillboard(Display.Billboard.CENTER);
            display.setBackgroundColor(Color.fromARGB(0));
            display.setLineWidth(1000);
            display.setBrightness(new Display.Brightness(15, 15));
        });
    }

    private record Entry(String id, String group, Component name, Consumer<Figure> dress) {
    }

    @RequiredArgsConstructor
    private static class Stage {
        private final Player owner;
        private final Location at;
        /** What a film still shows, from {@code shown} on. Empty when everything stands there at once. */
        private final List<Entry> reel;
        private final List<Figure> figures = new ArrayList<>();
        private int age;
        private int shown;
        private int nextAt;
        private TextDisplay card;

        private void clear() {
            figures.forEach(Figure::remove);
            figures.clear();
            if (card != null) {
                card.remove();
                card = null;
            }
        }
    }

    private class Figure {
        private final Player owner;
        private final Entry entry;
        private final Location at;
        private final LivingEntity body;
        private final List<Entity> texts = new ArrayList<>();
        private Scene scene;
        private Runnable play;
        private Runnable end;
        private int replayEvery = Integer.MAX_VALUE;
        private int age;

        private Figure(Player owner, Entry entry, Location at) {
            this.owner = owner;
            this.entry = entry;
            this.at = at;
            body = at.getWorld().spawn(at, Mannequin.class, copy -> {
                copy.setPersistent(false);
                copy.setProfile(ResolvableProfile.resolvableProfile(owner.getPlayerProfile()));
                copy.setImmovable(true);
                copy.setInvulnerable(true);
                copy.setDescription(null);
            });
            try {
                entry.dress().accept(this);
            } catch (RuntimeException e) {
                PrettyLogger.warn("The showcase could not dress a copy in " + entry.id() + ": " + e);
            }
        }

        private void label() {
            text(entry.group().equals("names") ? LABEL_HEIGHT + 1.1 : LABEL_HEIGHT, entry.name());
        }

        private void text(double height, Component text) {
            texts.add(Showcase.text(at, height, text));
        }

        private void scene(Cosmetic cosmetic, Location base, boolean facing, int ticks) {
            if (scene != null) {
                scene.remove();
            }
            scene = new Scene(plugin, null, cosmetic.getLayers(), base, 0, 1, facing, ticks, catalog.getRange()).with(cosmetic.getEffects(), false);
            scene.show(audience());
        }

        private void tick() {
            age++;
            if (play != null && (scene == null || age % replayEvery == 0)) {
                play.run();
            }
            if (scene != null && !scene.isOver()) {
                scene.tick();
                if (age % REFRESH_TICKS == 0) {
                    scene.show(audience());
                }
            }
        }

        private Set<Player> audience() {
            Set<Player> audience = new HashSet<>(at.getNearbyPlayers(catalog.getRange()));
            audience.removeIf(Concealment::isBedrock);
            return audience;
        }

        private void remove() {
            if (scene != null) {
                scene.remove();
            }
            if (end != null) {
                end.run();
            }
            texts.forEach(Entity::remove);
            if (end == null || !plugin.isEnabled()) {
                body.remove();
                return;
            }
            // Model Engine shows the body again a moment after its rig is off. One removed before that stays on the viewer's screen
            Bukkit.getScheduler().runTaskLater(plugin, body::remove, RIG_OFF_TICKS);
        }
    }
}
