package net.mysterria.stuff.domain.joinmessage.service;

import lombok.Getter;
import net.mysterria.stuff.domain.joinmessage.model.LegacyMessages;
import net.mysterria.stuff.domain.joinmessage.model.MessageEntry;
import net.mysterria.stuff.domain.joinmessage.model.MessagePair;
import net.mysterria.stuff.domain.joinmessage.model.source.SetResult;
import net.mysterria.stuff.util.file.FileQueue;
import net.mysterria.stuff.util.log.PrettyLogger;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.Statistic;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;

public class JoinMessageStore {

    public static final String PLACEHOLDER = "%player%";
    private static final String STORED_PLACEHOLDER = "{player}";

    private final Plugin plugin;
    private final FileQueue files;
    private final File directory;
    private final File file;
    private final LegacyJoinMessageImporter importer = new LegacyJoinMessageImporter();
    private final Map<UUID, MessageEntry> byUuid = new HashMap<>();
    private final Map<String, MessageEntry> pendingByName = new HashMap<>();
    private final Map<UUID, Integer> shownPair = new HashMap<>();
    private int saves;

    @Getter
    private String defaultJoinMessage;
    @Getter
    private String defaultQuitMessage;
    @Getter
    private String firstJoinMessage;

    public JoinMessageStore(Plugin plugin, FileQueue files) {
        this.plugin = plugin;
        this.files = files;
        this.directory = new File(plugin.getDataFolder(), "messages");
        this.file = new File(directory, "join-quit-messages.yml");
        if (file.exists()) {
            read(YamlConfiguration.loadConfiguration(file));
        } else {
            migrateLegacyFiles();
        }
        logLoaded();
    }

    /** Reads the file off the main thread and swaps it in on the main thread, where the answer comes too. */
    public CompletableFuture<Void> reload() {
        int before = saves;
        return files.load(file).thenComposeAsync(yaml -> {
            // a message changed meanwhile is not in what was read, so read again
            if (saves != before) {
                return reload();
            }
            byUuid.clear();
            pendingByName.clear();
            read(yaml);
            logLoaded();
            return CompletableFuture.completedFuture(null);
        }, Bukkit.getScheduler().getMainThreadExecutor(plugin));
    }

    private void logLoaded() {
        PrettyLogger.info("Loaded " + byUuid.size() + " join/quit messages, " + pendingByName.size() + " pending a name match");
    }

    public String resolveJoinMessage(Player player) {
        MessageEntry entry = resolveEntry(player);
        int visits = player.getStatistic(Statistic.LEAVE_GAME);
        shownPair.put(player.getUniqueId(), visits);
        String join = entry == null ? null : pairFor(entry, visits).getJoin();
        return withName(hasText(join) ? join : defaultJoinMessage, player);
    }

    public String resolveQuitMessage(Player player) {
        MessageEntry entry = resolveEntry(player);
        Integer shown = shownPair.remove(player.getUniqueId());
        String quit = entry == null ? null : pairFor(entry, shown == null ? 0 : shown).getQuit();
        return withName(hasText(quit) ? quit : defaultQuitMessage, player);
    }

    public String joinSoundOf(Player player) {
        MessageEntry entry = byUuid.get(player.getUniqueId());
        return entry == null ? null : entry.getSound();
    }

    /** The answer comes on the main thread, once the file is written. */
    public CompletableFuture<Boolean> replaceMessages(Player player, List<MessagePair> pairs, String sound, boolean freeChange) {
        UUID uuid = player.getUniqueId();
        MessageEntry stored = resolveEntry(player);
        MessageEntry previous = stored != null ? stored : new MessageEntry(uuid, player.getName(), null, null);
        MessageEntry entry = new MessageEntry(uuid, player.getName(), null, null);
        entry.setPairs(pairs.stream()
                .map(pair -> new MessagePair(clean(pair.getJoin()), clean(pair.getQuit())))
                .collect(Collectors.toCollection(ArrayList::new)));
        entry.setSound(sound);
        long lastFreeChange = freeChange ? System.currentTimeMillis() : previous.getLastFreeChange();
        entry.setLastFreeChange(lastFreeChange);
        byUuid.put(uuid, entry);
        List<Map<String, Object>> written = writePairs(entry);
        return saved().thenApply(saved -> {
            if (!saved) {
                // into the same entry: a newer change that fails as well goes back to this one
                if (writePairs(entry).equals(written)) {
                    entry.setPairs(previous.getPairs());
                    entry.setSound(previous.getSound());
                }
                // a newer change took over the date of this one
                for (MessageEntry dated : List.of(entry, byUuid.getOrDefault(uuid, entry))) {
                    if (dated.getLastFreeChange() == lastFreeChange) {
                        dated.setLastFreeChange(previous.getLastFreeChange());
                    }
                }
                if (entry.isEmpty()) {
                    byUuid.remove(uuid, entry);
                }
                // somebody else's save may have written the failed change meanwhile
                save();
            }
            return saved;
        });
    }

    public CompletableFuture<Boolean> resetFreeChange(MessageEntry entry) {
        entry.setLastFreeChange(0);
        return saved();
    }

    /** The answer comes on the main thread, once the file is written. */
    public CompletableFuture<SetResult> setPlayerMessages(OfflinePlayer target, String join, String quit) {
        SetResult invalid = validate(join, quit);
        if (invalid != null) {
            return CompletableFuture.completedFuture(invalid);
        }
        MessageEntry entry = byUuid.computeIfAbsent(target.getUniqueId(), uuid -> new MessageEntry(uuid, nameOf(target), null, null));
        pendingByName.remove(nameKey(entry.getName()));
        apply(entry, join, quit);
        return saved().thenApply(saved -> saved ? SetResult.OK : SetResult.WRITE_ERROR);
    }

    public CompletableFuture<SetResult> setPendingMessages(String name, String join, String quit) {
        SetResult invalid = validate(join, quit);
        if (invalid != null) {
            return CompletableFuture.completedFuture(invalid);
        }
        MessageEntry entry = pendingByName.computeIfAbsent(nameKey(name), key -> new MessageEntry(null, name, null, null));
        entry.setName(name);
        apply(entry, join, quit);
        return saved().thenApply(saved -> saved ? SetResult.OK : SetResult.WRITE_ERROR);
    }

    public boolean removeMessages(OfflinePlayer target, String name, boolean join, boolean quit) {
        boolean changed = false;
        if (target != null) {
            name = nameOf(target);
            changed = clear(byUuid, target.getUniqueId(), join, quit);
        }
        if (name != null) {
            changed |= clear(pendingByName, nameKey(name), join, quit);
        }
        if (changed) {
            save();
        }
        return changed;
    }

    public MessageEntry findEntry(OfflinePlayer target, String name) {
        if (target != null && byUuid.containsKey(target.getUniqueId())) {
            return byUuid.get(target.getUniqueId());
        }
        String lookup = target != null && target.getName() != null ? target.getName() : name;
        return lookup == null ? null : pendingByName.get(nameKey(lookup));
    }

    public List<MessageEntry> listEntries() {
        List<MessageEntry> all = new ArrayList<>(byUuid.values());
        all.addAll(pendingByName.values());
        return all;
    }

    public CompletableFuture<Boolean> setDefaultJoinMessage(String message) {
        defaultJoinMessage = toStored(message);
        return saved();
    }

    public CompletableFuture<Boolean> setDefaultQuitMessage(String message) {
        defaultQuitMessage = toStored(message);
        return saved();
    }

    public CompletableFuture<Boolean> setFirstJoinMessage(String message) {
        firstJoinMessage = toStored(message);
        return saved();
    }

    public String firstJoinMessageFor(Player player) {
        return withName(firstJoinMessage, player);
    }

    public OfflinePlayer resolveTarget(String nameOrUuid) {
        try {
            return Bukkit.getOfflinePlayer(UUID.fromString(nameOrUuid));
        } catch (IllegalArgumentException notUuid) {
            Player online = Bukkit.getPlayerExact(nameOrUuid);
            if (online != null) {
                return online;
            }
            return byUuid.values().stream()
                    .filter(entry -> entry.getName().equalsIgnoreCase(nameOrUuid))
                    .findFirst()
                    .<OfflinePlayer>map(entry -> Bukkit.getOfflinePlayer(entry.getUuid()))
                    .orElseGet(() -> Bukkit.getOfflinePlayerIfCached(nameOrUuid));
        }
    }

    public int repairFromLegacyBackups() {
        File join = new File(directory, "join.rs.migrated");
        File quit = new File(directory, "quit.rs.migrated");
        if (!join.exists() && !quit.exists()) {
            return -1;
        }

        LegacyMessages legacy = importer.read(join, quit);
        int recovered = 0;
        for (String name : legacy.names()) {
            String legacyJoin = legacy.getJoinByName().get(name);
            String legacyQuit = legacy.getQuitByName().get(name);
            MessageEntry existing = findByName(name);
            if (existing == null) {
                pendingByName.put(nameKey(name), new MessageEntry(null, name, legacyJoin, legacyQuit));
                recovered++;
                continue;
            }
            boolean filled = false;
            if (existing.first().getJoin() == null && legacyJoin != null) {
                existing.first().setJoin(legacyJoin);
                filled = true;
            }
            if (existing.first().getQuit() == null && legacyQuit != null) {
                existing.first().setQuit(legacyQuit);
                filled = true;
            }
            if (filled) {
                recovered++;
            }
        }
        if (recovered > 0) {
            save();
        }
        return recovered;
    }

    public MessageEntry resolveEntry(Player player) {
        MessageEntry entry = byUuid.get(player.getUniqueId());
        MessageEntry legacyMatch = pendingByName.remove(nameKey(player.getName()));
        if (legacyMatch != null) {
            if (entry == null) {
                entry = legacyMatch;
                entry.setUuid(player.getUniqueId());
                entry.setName(player.getName());
                byUuid.put(player.getUniqueId(), entry);
            }
            save();
        } else if (entry != null && !player.getName().equals(entry.getName())) {
            entry.setName(player.getName());
            save();
        }
        return entry;
    }

    private MessagePair pairFor(MessageEntry entry, int visits) {
        return entry.getPairs().get(visits % entry.getPairs().size());
    }

    private void read(YamlConfiguration yaml) {
        defaultJoinMessage = yaml.getString("default.join");
        defaultQuitMessage = yaml.getString("default.quit");
        firstJoinMessage = yaml.getString("first-join");

        ConfigurationSection players = yaml.getConfigurationSection("players");
        if (players != null) {
            for (String key : players.getKeys(false)) {
                try {
                    UUID uuid = UUID.fromString(key);
                    ConfigurationSection player = players.getConfigurationSection(key);
                    if (player == null) {
                        PrettyLogger.warn("Skipping empty entry in join/quit store: " + key);
                        continue;
                    }
                    byUuid.put(uuid, readEntry(uuid, player.getString("name", key), player.getValues(false)));
                } catch (IllegalArgumentException e) {
                    PrettyLogger.warn("Skipping invalid UUID in join/quit store: " + key);
                }
            }
        }

        // pending entries are a list: Bedrock names can start with '.', which breaks YAML section paths
        for (Map<?, ?> raw : yaml.getMapList("pending")) {
            Object name = raw.get("name");
            if (name != null) {
                pendingByName.put(nameKey(name.toString()), readEntry(null, name.toString(), raw));
            }
        }
    }

    private MessageEntry readEntry(UUID uuid, String name, Map<?, ?> raw) {
        MessageEntry entry = new MessageEntry(uuid, name, stringOrNull(raw.get("join")), stringOrNull(raw.get("quit")));
        if (raw.get("extra") instanceof List<?> extra) {
            for (Object pair : extra) {
                if (pair instanceof Map<?, ?> map) {
                    entry.getPairs().add(new MessagePair(stringOrNull(map.get("join")), stringOrNull(map.get("quit"))));
                }
            }
        }
        entry.setSound(stringOrNull(raw.get("sound")));
        if (raw.get("last-free-change") instanceof Number millis) {
            entry.setLastFreeChange(millis.longValue());
        }
        return entry;
    }

    private Map<String, Object> writeEntry(MessageEntry entry) {
        Map<String, Object> raw = new LinkedHashMap<>();
        raw.put("name", entry.getName());
        raw.putAll(writePair(entry.first()));
        if (entry.getPairs().size() > 1) {
            raw.put("extra", writePairs(entry).stream().skip(1).toList());
        }
        if (entry.getSound() != null) {
            raw.put("sound", entry.getSound());
        }
        if (entry.getLastFreeChange() != 0) {
            raw.put("last-free-change", entry.getLastFreeChange());
        }
        return raw;
    }

    private List<Map<String, Object>> writePairs(MessageEntry entry) {
        return entry.getPairs().stream().map(this::writePair).toList();
    }

    private Map<String, Object> writePair(MessagePair pair) {
        Map<String, Object> raw = new LinkedHashMap<>();
        if (pair.getJoin() != null) {
            raw.put("join", pair.getJoin());
        }
        if (pair.getQuit() != null) {
            raw.put("quit", pair.getQuit());
        }
        return raw;
    }

    private CompletableFuture<Boolean> saved() {
        return save().thenApplyAsync(saved -> saved, Bukkit.getScheduler().getMainThreadExecutor(plugin));
    }

    private CompletableFuture<Boolean> save() {
        saves++;
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("default.join", defaultJoinMessage);
        yaml.set("default.quit", defaultQuitMessage);
        yaml.set("first-join", firstJoinMessage);
        for (MessageEntry entry : byUuid.values()) {
            yaml.createSection("players." + entry.getUuid(), writeEntry(entry));
        }
        if (!pendingByName.isEmpty()) {
            yaml.set("pending", pendingByName.values().stream().map(this::writeEntry).toList());
        }
        return files.save(file, yaml);
    }

    private void migrateLegacyFiles() {
        File join = new File(directory, "join.rs");
        File quit = new File(directory, "quit.rs");
        if (!join.exists() && !quit.exists()) {
            return;
        }

        LegacyMessages legacy = importer.read(join, quit);
        defaultJoinMessage = legacy.getDefaultJoin();
        defaultQuitMessage = legacy.getDefaultQuit();
        firstJoinMessage = legacy.getFirstJoin();
        for (String name : legacy.names()) {
            pendingByName.put(nameKey(name), new MessageEntry(null, name,
                    legacy.getJoinByName().get(name), legacy.getQuitByName().get(name)));
        }
        save().join();
        markMigrated(join);
        markMigrated(quit);
        PrettyLogger.info("Migrated " + legacy.names().size() + " legacy join/quit messages; .rs files renamed to .rs.migrated");
    }

    private void markMigrated(File legacyFile) {
        if (legacyFile.exists() && !legacyFile.renameTo(new File(directory, legacyFile.getName() + ".migrated"))) {
            PrettyLogger.warn("Could not rename " + legacyFile.getName() + " after migration");
        }
    }

    /** The name of an offline player nobody has stored yet comes from their player file, so it is asked for last. */
    private String nameOf(OfflinePlayer target) {
        MessageEntry known = byUuid.get(target.getUniqueId());
        if (known != null) {
            return known.getName();
        }
        String name = target.getName();
        return name != null ? name : target.getUniqueId().toString();
    }

    private MessageEntry findByName(String name) {
        return byUuid.values().stream()
                .filter(entry -> entry.getName().equalsIgnoreCase(name))
                .findFirst()
                .orElse(pendingByName.get(nameKey(name)));
    }

    private boolean clear(Map<?, MessageEntry> entries, Object key, boolean join, boolean quit) {
        MessageEntry entry = entries.get(key);
        if (entry == null || entry.getPairs().stream()
                .noneMatch(pair -> join && pair.getJoin() != null || quit && pair.getQuit() != null)) {
            return false;
        }
        for (MessagePair pair : entry.getPairs()) {
            if (join) {
                pair.setJoin(null);
            }
            if (quit) {
                pair.setQuit(null);
            }
        }
        entry.getPairs().removeIf(MessagePair::isEmpty);
        if (entry.isEmpty()) {
            entries.remove(key);
        }
        return true;
    }

    private SetResult validate(String join, String quit) {
        if (join != null && !join.contains(PLACEHOLDER)) {
            return SetResult.MISSING_PLACEHOLDER_JOIN;
        }
        if (quit != null && !quit.contains(PLACEHOLDER)) {
            return SetResult.MISSING_PLACEHOLDER_QUIT;
        }
        return null;
    }

    private void apply(MessageEntry entry, String join, String quit) {
        if (join != null) {
            entry.first().setJoin(clean(join));
        }
        if (quit != null) {
            entry.first().setQuit(clean(quit));
        }
    }

    public String toTyped(String message) {
        return message == null ? null : message.replace(STORED_PLACEHOLDER, PLACEHOLDER);
    }

    private String clean(String message) {
        return message == null ? null : toStored(sanitize(message));
    }

    private String toStored(String message) {
        return message.replace(PLACEHOLDER, STORED_PLACEHOLDER);
    }

    private String withName(String template, Player player) {
        return hasText(template) ? template.replace(STORED_PLACEHOLDER, player.getName()) : null;
    }

    private String sanitize(String message) {
        return message.replace("\0", "").replace("\r", "").replace("\n", " ")
                .replace("`", "").replace("$(", "").replace("${", "");
    }

    private boolean hasText(String value) {
        return value != null && !value.isEmpty();
    }

    private String stringOrNull(Object value) {
        return value == null ? null : value.toString();
    }

    private String nameKey(String name) {
        return name.toLowerCase(Locale.ROOT);
    }
}
