package net.mysterria.stuff.domain.cosmetic.service;

import lombok.Getter;
import net.kyori.adventure.text.Component;
import net.mysterria.stuff.domain.cosmetic.model.Cosmetic;
import net.mysterria.stuff.domain.cosmetic.model.Layer;
import net.mysterria.stuff.domain.cosmetic.model.Plate;
import net.mysterria.stuff.domain.cosmetic.model.Slots;
import net.mysterria.stuff.util.text.AdventureUtil;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.joml.Vector3f;

import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class CosmeticCatalog {

    private static final String FILE = "cosmetics.yml";
    private static final String ID = "[a-z0-9]+(-[a-z0-9]+)*";
    private static final int DEFAULT_TICKS = 80;
    private static final List<Double> DEFAULT_PLACE = List.of(1.1, 0.0, -0.6);
    private static final Set<String> LAYERED = Set.of(Slots.AURA, Slots.ARRIVAL, Slots.COMPANION);
    private static final int DEFAULT_FRAME_TICKS = 3;

    private final JavaPlugin plugin;
    private Map<String, Cosmetic> items = Map.of();
    private ConfigurationSection messages;
    @Getter
    private int range;
    @Getter
    private int perViewer;
    @Getter
    private int companionsPerViewer;
    @Getter
    private String plainName;

    public CosmeticCatalog(JavaPlugin plugin) {
        this.plugin = plugin;
        load();
    }

    /** Keeps the items already loaded when the file has a mistake. */
    public void load() {
        File file = new File(plugin.getDataFolder(), FILE);
        if (!file.exists()) {
            plugin.saveResource(FILE, false);
        }
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.options().copyDefaults(true);
        try (InputStreamReader bundled = new InputStreamReader(plugin.getResource(FILE), StandardCharsets.UTF_8)) {
            yaml.load(file);
            yaml.setDefaults(YamlConfiguration.loadConfiguration(bundled));
        } catch (IOException | InvalidConfigurationException e) {
            throw new IllegalStateException(FILE + " could not be read", e);
        }
        Map<String, Cosmetic> loaded = new LinkedHashMap<>();
        ConfigurationSection section = yaml.getConfigurationSection("items");
        for (String id : section.getKeys(false)) {
            loaded.put(id, read(id, section.getConfigurationSection(id)));
        }
        items = loaded;
        messages = yaml.getConfigurationSection("messages");
        range = yaml.getInt("limits.range");
        perViewer = yaml.getInt("limits.per-viewer");
        companionsPerViewer = yaml.getInt("limits.companions-per-viewer");
        plainName = yaml.getString("nameplate.plain");
        saveNewDefaults(yaml, file);
    }

    private void saveNewDefaults(YamlConfiguration yaml, File file) {
        try {
            yaml.save(file);
        } catch (IOException e) {
            throw new IllegalStateException(FILE + " could not be saved", e);
        }
    }

    public Cosmetic find(String id) {
        return id == null ? null : items.get(id);
    }

    public Collection<Cosmetic> all() {
        return items.values();
    }

    public String name(Cosmetic cosmetic, Player viewer) {
        return ukrainian(viewer) ? cosmetic.getUkrainianName() : cosmetic.getEnglishName();
    }

    public Component message(Player viewer, String key) {
        return AdventureUtil.parseItemText(messages.getString((ukrainian(viewer) ? "uk." : "en.") + key));
    }

    private static boolean ukrainian(Player viewer) {
        return viewer.locale().getLanguage().equals("uk");
    }

    private Cosmetic read(String id, ConfigurationSection item) {
        if (item == null || !id.matches(ID)) {
            throw invalid(id, "an id is lowercase words joined by hyphens, with settings under it");
        }
        String slot = item.getString("slot");
        if (slot != null && !Slots.ALL.contains(slot)) {
            throw invalid(id, "unknown slot " + slot);
        }
        String english = item.getString("name.en");
        if (english == null) {
            throw invalid(id, "name.en is missing");
        }
        Material icon = Material.matchMaterial(item.getString("icon", "NAME_TAG"));
        if (icon == null || !icon.isItem()) {
            throw invalid(id, "unknown icon " + item.getString("icon"));
        }
        List<Layer> layers = new ArrayList<>();
        for (Map<?, ?> layer : item.getMapList("layers")) {
            layers.add(layer(id, layer));
        }
        Plate plate = item.isSet("plate.font") ? new Plate(item.getString("plate.font"), item.getString("plate.ink", "white")) : null;
        NamespacedKey model = item.isSet("model") ? NamespacedKey.fromString(item.getString("model")) : null;
        if (Slots.NAMEPLATE.equals(slot) && plate == null || Slots.HAT.equals(slot) && model == null || slot != null && LAYERED.contains(slot) && layers.isEmpty()) {
            throw invalid(id, "nothing to draw");
        }
        return new Cosmetic(id, slot, english, item.getString("name.uk", english), icon, item.getString("picture"), item.getInt("ticks", DEFAULT_TICKS),
                layers, plate, model, item.getInt("height"), vector(id, Map.of("place", item.getList("place", DEFAULT_PLACE)), "place", 0), item.getBoolean("flies"));
    }

    private Layer layer(String id, Map<?, ?> layer) {
        List<NamespacedKey> frames = new ArrayList<>();
        for (Object model : layer.get("frames") instanceof List<?> several ? several : List.of(String.valueOf(layer.get("model")))) {
            NamespacedKey key = NamespacedKey.fromString(String.valueOf(model));
            if (key == null || layer.get("model") == null && layer.get("frames") == null) {
                throw invalid(id, "a layer needs a model");
            }
            frames.add(key);
        }
        Vector3f swing = layer.containsKey("swing") ? vector(id, layer, "swing", 0) : null;
        List<?> bob = layer.get("bob") instanceof List<?> list && list.size() == 2 ? list : List.of(0, 1);
        int frameTicks = (int) number(id, layer.get("frame-ticks"), DEFAULT_FRAME_TICKS);
        int bobTicks = (int) number(id, bob.get(1), 1);
        if (frameTicks < 1 || bobTicks < 1 || swing != null && swing.z < 1) {
            throw invalid(id, "a time in ticks must be at least 1");
        }
        String axis = layer.containsKey("axis") ? String.valueOf(layer.get("axis")) : "y";
        if (!axis.matches("[xyz]")) {
            throw invalid(id, "axis is x, y or z");
        }
        return new Layer(frames, frameTicks, vector(id, layer, "at", 0), vector(id, layer, "scale", 1), vector(id, layer, "rotate", 0),
                Boolean.TRUE.equals(layer.get("turns")), number(id, layer.get("spin"), 0), swing, number(id, bob.get(0), 0), bobTicks,
                (int) number(id, layer.get("grow"), 0), vector(id, layer, "from", 1), vector(id, layer, "rise", 0), axis.charAt(0),
                Boolean.TRUE.equals(layer.get("while-moving")), Boolean.TRUE.equals(layer.get("on-head")));
    }

    private Vector3f vector(String id, Map<?, ?> layer, String key, float missing) {
        if (layer.get(key) instanceof List<?> list) {
            if (list.size() != 3) {
                throw invalid(id, key + " needs three numbers");
            }
            return new Vector3f(number(id, list.get(0), 0), number(id, list.get(1), 0), number(id, list.get(2), 0));
        }
        return new Vector3f(number(id, layer.get(key), missing));
    }

    private float number(String id, Object value, float missing) {
        if (value == null) {
            return missing;
        }
        if (value instanceof Number number) {
            return number.floatValue();
        }
        throw invalid(id, value + " is not a number");
    }

    private IllegalStateException invalid(String id, String reason) {
        return new IllegalStateException(FILE + ": " + id + ": " + reason);
    }
}
