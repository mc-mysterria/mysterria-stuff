package net.mysterria.stuff.domain.joinmessage.service;

import lombok.Getter;
import net.mysterria.stuff.domain.joinmessage.model.LegacyMessages;
import net.mysterria.stuff.domain.joinmessage.model.MessageEntry;
import net.mysterria.stuff.domain.joinmessage.model.MessagePair;
import net.mysterria.stuff.domain.joinmessage.model.source.SetResult;
import net.mysterria.stuff.util.log.PrettyLogger;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.Statistic;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.File;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

public class JoinMessageStore {

    public static final String PLACEHOLDER = "%player%";
    private static final String STORED_PLACEHOLDER = "{player}";

    private final File directory;
    private final File file;
    private final LegacyJoinMessageImporter importer = new LegacyJoinMessageImporter();
    private final Map<UUID, MessageEntry> byUuid = new HashMap<>();
    private final Map<String, MessageEntry> pendingByName = new HashMap<>();
    private final Map<UUID, Integer> shownPair = new HashMap<>();

    @Getter
    private String defaultJoinMessage;
    @Getter
    private String defaultQuitMessage;
    @Getter
    private String firstJoinMessage;

    public JoinMessageStore(File dataFolder) {
        this.directory = new File(dataFolder, "messages");
        this.file = new File(directory, "join-quit-messages.yml");
        load();
    }

    public void load() {
        byUuid.clear();
        pendingByName.clear();
        defaultJoinMessage = null;
        defaultQuitMessage = null;
        firstJoinMessage = null;

        if (file.exists()) {
            read(YamlConfiguration.loadConfiguration(file));
        } else {
            migrateLegacyFiles();
        }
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

    public boolean replaceMessages(Player player, List<MessagePair> pairs, String sound, boolean freeChange) {
        UUID uuid = player.getUniqueId();
        MessageEntry previous = resolveEntry(player);
        MessageEntry entry = new MessageEntry(uuid, player.getName(), null, null);
        entry.setPairs(pairs.stream()
                .map(pair -> new MessagePair(clean(pair.getJoin()), clean(pair.getQuit())))
                .collect(Collectors.toCollection(ArrayList::new)));
        entry.setSound(sound);
        if (freeChange) {
            entry.setLastFreeChange(System.currentTimeMillis());
        } else if (previous != null) {
            entry.setLastFreeChange(previous.getLastFreeChange());
        }
        byUuid.put(uuid, entry);
        if (save()) {
            return true;
        }
        if (previous == null) {
            byUuid.remove(uuid);
        } else {
            byUuid.put(uuid, previous);
        }
        return false;
    }

    public boolean resetFreeChange(MessageEntry entry) {
        entry.setLastFreeChange(0);
        return save();
    }

    public SetResult setPlayerMessages(OfflinePlayer target, String join, String quit) {
        SetResult invalid = validate(join, quit);
        if (invalid != null) {
            return invalid;
        }
        MessageEntry entry = byUuid.computeIfAbsent(target.getUniqueId(), uuid -> new MessageEntry(uuid, uuid.toString(), null, null));
        if (target.getName() != null) {
            entry.setName(target.getName());
        }
        pendingByName.remove(nameKey(entry.getName()));
        apply(entry, join, quit);
        return save() ? SetResult.OK : SetResult.WRITE_ERROR;
    }

    public SetResult setPendingMessages(String name, String join, String quit) {
        SetResult invalid = validate(join, quit);
        if (invalid != null) {
            return invalid;
        }
        MessageEntry entry = pendingByName.computeIfAbsent(nameKey(name), key -> new MessageEntry(null, name, null, null));
        entry.setName(name);
        apply(entry, join, quit);
        return save() ? SetResult.OK : SetResult.WRITE_ERROR;
    }

    public boolean removeMessages(OfflinePlayer target, String name, boolean join, boolean quit) {
        boolean changed = false;
        if (target != null) {
            changed = clear(byUuid, target.getUniqueId(), join, quit);
            name = target.getName();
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

    public boolean setDefaultJoinMessage(String message) {
        defaultJoinMessage = toStored(message);
        return save();
    }

    public boolean setDefaultQuitMessage(String message) {
        defaultQuitMessage = toStored(message);
        return save();
    }

    public boolean setFirstJoinMessage(String message) {
        firstJoinMessage = toStored(message);
        return save();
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
            raw.put("extra", entry.getPairs().stream().skip(1).map(this::writePair).toList());
        }
        if (entry.getSound() != null) {
            raw.put("sound", entry.getSound());
        }
        if (entry.getLastFreeChange() != 0) {
            raw.put("last-free-change", entry.getLastFreeChange());
        }
        return raw;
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

    private boolean save() {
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
        return write(yaml);
    }

    private boolean write(YamlConfiguration yaml) {
        File temp = new File(directory, file.getName() + ".tmp");
        try {
            Files.createDirectories(directory.toPath());
            yaml.save(temp);
            if (file.exists()) {
                Files.copy(file.toPath(), new File(directory, file.getName() + ".bak").toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
            try {
                Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
            return true;
        } catch (IOException e) {
            PrettyLogger.error("Could not save join/quit messages: " + e.getMessage());
            return false;
        }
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
        save();
        markMigrated(join);
        markMigrated(quit);
        PrettyLogger.info("Migrated " + legacy.names().size() + " legacy join/quit messages; .rs files renamed to .rs.migrated");
    }

    private void markMigrated(File legacyFile) {
        if (legacyFile.exists() && !legacyFile.renameTo(new File(directory, legacyFile.getName() + ".migrated"))) {
            PrettyLogger.warn("Could not rename " + legacyFile.getName() + " after migration");
        }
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

    private String clean(String message) {
        return toStored(sanitize(message));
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
