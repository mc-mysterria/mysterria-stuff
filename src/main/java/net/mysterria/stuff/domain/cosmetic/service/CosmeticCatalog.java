package net.mysterria.stuff.domain.cosmetic.service;

import lombok.Getter;
import net.kyori.adventure.text.Component;
import net.mysterria.stuff.domain.cosmetic.model.Cosmetic;
import net.mysterria.stuff.domain.cosmetic.model.Effect;
import net.mysterria.stuff.domain.cosmetic.model.Key;
import net.mysterria.stuff.domain.cosmetic.model.Layer;
import net.mysterria.stuff.domain.cosmetic.model.Plate;
import net.mysterria.stuff.domain.cosmetic.model.Slots;
import net.mysterria.stuff.util.text.AdventureUtil;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Registry;
import org.bukkit.block.data.BlockData;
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
    /** No longer sold: taken out of the server's file too, which keeps every item it once had. */
    private static final List<String> RETIRED = List.of("jellyfish-courier", "incinerated-courier");
    private static final int DEFAULT_TICKS = 80;
    private static final List<Double> DEFAULT_PLACE = List.of(1.1, 0.0, -0.6);
    private static final Set<String> LAYERED = Set.of(Slots.AURA, Slots.ARRIVAL, Slots.COMPANION);
    private static final int DEFAULT_FRAME_TICKS = 3;
    private static final double GOLDEN_ANGLE = Math.PI * (3 - Math.sqrt(5));
    private static final int THROW_STEP = 4;
    private static final float FLOOR = 0.05f;
    private static final float UNSEEN = 0.001f;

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
        RETIRED.forEach(id -> section.set(id, null));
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
            if (layer.get("throw") instanceof Map<?, ?> thrown) {
                layers.addAll(thrown(id, layer, thrown));
            } else {
                layers.add(layer(id, layer, keys(id, layer.get("keys"))));
            }
        }
        List<Effect> effects = new ArrayList<>();
        for (Map<?, ?> effect : item.getMapList("effects")) {
            effects.add(effect(id, effect));
        }
        Plate plate = item.isSet("plate.font") ? new Plate(item.getString("plate.font"), item.getString("plate.ink", "white")) : null;
        NamespacedKey model = item.isSet("model") ? NamespacedKey.fromString(item.getString("model")) : null;
        if (Slots.NAMEPLATE.equals(slot) && plate == null || Slots.HAT.equals(slot) && model == null || slot != null && LAYERED.contains(slot) && layers.isEmpty()) {
            throw invalid(id, "nothing to draw");
        }
        return new Cosmetic(id, slot, english, item.getString("name.uk", english), icon, item.getString("picture"), item.getInt("ticks", DEFAULT_TICKS),
                layers, effects, plate, model, item.getInt("height"), vector(id, Map.of("place", item.getList("place", DEFAULT_PLACE)), "place", 0), item.getBoolean("flies"));
    }

    /** [[tick, [left, up, forward], scale, [x, y, z]], ...] */
    private List<Key> keys(String id, Object written) {
        List<Key> keys = new ArrayList<>();
        if (written instanceof List<?> list) {
            for (Object one : list) {
                if (!(one instanceof List<?> key) || key.size() < 3) {
                    throw invalid(id, "a key is [tick, place, scale, rotation]");
                }
                keys.add(new Key((int) number(id, key.get(0), 0), vector(id, Map.of("place", key.get(1)), "place", 0),
                        vector(id, Map.of("scale", key.get(2)), "scale", 1),
                        key.size() > 3 ? vector(id, Map.of("rotation", key.get(3)), "rotation", 0) : new Vector3f()));
            }
        }
        return keys;
    }

    /** Pieces flung out in every direction that fall back to the floor, a layer each. The same ones every time. */
    private List<Layer> thrown(String id, Map<?, ?> layer, Map<?, ?> thrown) {
        int count = (int) number(id, thrown.get("count"), 12);
        int start = (int) number(id, thrown.get("start"), 0);
        float every = number(id, thrown.get("every"), 0);
        int life = (int) number(id, thrown.get("life"), 24);
        float radius = number(id, thrown.get("radius"), 0.4f);
        float height = number(id, thrown.get("height"), 1);
        float tall = number(id, thrown.get("tall"), 0);
        float out = number(id, thrown.get("out"), 3);
        float up = number(id, thrown.get("up"), 4);
        float gravity = number(id, thrown.get("gravity"), 14);
        float spin = number(id, thrown.get("spin"), 300);
        float size = number(id, layer.get("scale"), 1);
        List<Layer> pieces = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            float some = chance(i * 3 + 1);
            float other = chance(i * 3 + 2);
            float third = chance(i * 3 + 3);
            double angle = i * GOLDEN_ANGLE + some * 0.6;
            int from = start + Math.round(i * every);
            float full = size * (0.65f + 0.7f * other);
            List<Key> keys = new ArrayList<>();
            for (int age = 0; age <= life; age += THROW_STEP) {
                float time = age / 20f;
                float reach = radius + out * (0.6f + 0.8f * other) * time;
                float y = height + tall * (third - 0.5f) + up * (0.6f + 0.8f * third) * time - gravity * time * time / 2;
                Vector3f at = new Vector3f((float) Math.cos(angle) * reach, Math.max(FLOOR, y), (float) Math.sin(angle) * reach);
                Vector3f turned = new Vector3f(spin * time * (some - 0.5f) * 2, spin * time * (other - 0.5f) * 2, spin * time * third);
                if (age == 0) {
                    keys.add(new Key(0, at, new Vector3f(UNSEEN), turned));
                    keys.add(new Key(from, at, new Vector3f(UNSEEN), turned));
                    keys.add(new Key(from + 1, at, new Vector3f(full), turned));
                    continue;
                }
                boolean last = age + THROW_STEP > life || y < FLOOR;
                keys.add(new Key(from + age, at, new Vector3f(last ? UNSEEN : full), turned));
                if (last) {
                    break;
                }
            }
            pieces.add(layer(id, layer, keys));
        }
        return pieces;
    }

    private static float chance(int seed) {
        double wave = Math.sin(seed * 12.9898) * 43758.5453;
        return (float) (wave - Math.floor(wave));
    }

    private Effect effect(String id, Map<?, ?> effect) {
        int from = (int) number(id, effect.get("from"), 0);
        Particle particle = null;
        BlockData block = null;
        if (effect.get("particle") instanceof String name) {
            particle = Registry.PARTICLE_TYPE.get(NamespacedKey.minecraft(name));
            if (particle == null) {
                throw invalid(id, "no such particle: " + name);
            }
            if (effect.get("block") instanceof String of) {
                block = Bukkit.createBlockData(of);
            }
        }
        return new Effect(from, (int) number(id, effect.get("until"), from), Math.max(1, (int) number(id, effect.get("every"), 1)),
                (String) effect.get("sound"), number(id, effect.get("volume"), 1), number(id, effect.get("pitch"), 1), particle, block,
                (int) number(id, effect.get("count"), 1), vector(id, effect, "at", 0), vector(id, effect, "spread", 0), number(id, effect.get("speed"), 0));
    }

    private Layer layer(String id, Map<?, ?> layer, List<Key> keys) {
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
                Boolean.TRUE.equals(layer.get("while-moving")), Boolean.TRUE.equals(layer.get("on-head")), keys);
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
