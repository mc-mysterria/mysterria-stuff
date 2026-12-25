package net.mysterria.stuff.domain.booster.service;

import com.google.gson.Gson;
import com.google.gson.JsonSyntaxException;
import dev.ua.ikeepcalm.coi.api.CircleOfImaginationApi;
import net.kyori.adventure.text.Component;
import net.mysterria.stuff.config.models.BoosterSettings;
import net.mysterria.stuff.util.file.FileQueue;
import net.mysterria.stuff.util.log.PrettyLogger;
import net.mysterria.stuff.util.text.Feedback;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;
import net.mysterria.stuff.util.text.ChatKind;

public class BoosterPatriarchService {

    private static final String CHAT_LABEL = "Booster";
    private static final String PATRIARCH = "patriarch";
    private static final String GRANT_SOURCE = "mysterria-stuff:discord-boost";
    private static final String BYPASS_PERMISSION = "mysterriastuff.patriarch.bypass";

    private final Plugin plugin;
    private final CircleOfImaginationApi coi;
    private final BoosterSettings settings;
    private final FileQueue files;
    private final HttpClient httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private final Gson gson = new Gson();
    private volatile Set<String> boosters;
    private final BukkitTask refreshTask;
    // Sequence a suspended booster had, kept so restoring does not start them again at 9
    private final File snapshotFile;
    private final Map<UUID, Integer> pendingSequences = new ConcurrentHashMap<>();
    // When a booster was first missing from the list, so one bad response cannot take their boon away
    private final Map<UUID, Long> missingSince = new ConcurrentHashMap<>();

    public BoosterPatriarchService(Plugin plugin, CircleOfImaginationApi coi, BoosterSettings settings, FileQueue files) {
        this.plugin = plugin;
        this.coi = coi;
        this.settings = settings;
        this.files = files;
        this.snapshotFile = new File(plugin.getDataFolder(), "patriarch_snapshots.yml");
        loadSnapshots();
        long intervalTicks = settings.getUpdateIntervalSeconds() * 20L;
        this.refreshTask = Bukkit.getScheduler().runTaskTimerAsynchronously(plugin, this::fetchBoosters, 0L, intervalTicks);
    }

    public Set<String> getBoosters() {
        return boosters == null ? Set.of() : boosters;
    }

    public void refresh() {
        Bukkit.getScheduler().runTaskAsynchronously(plugin, this::fetchBoosters);
    }

    public void shutdown() {
        refreshTask.cancel();
    }

    public void sync(Player player) {
        if (boosters == null) {
            return;
        }
        UUID playerId = player.getUniqueId();

        if (boosters.contains(player.getName().toLowerCase(Locale.ROOT))) {
            // A valid list containing the player clears any earlier absence
            missingSince.remove(playerId);
            if (holdsTooManyBoons(player)) {
                suspend(player, "it can only be held alongside your main pathway");
            } else if (denyReason(player) == null) {
                grant(player);
            }
            return;
        }

        if (!hasPatriarch(player)) {
            missingSince.remove(playerId);
            return;
        }

        // Booster loss is only trusted once the player has been missing for a whole update interval
        long missingFor = System.currentTimeMillis() - missingSince.computeIfAbsent(playerId, id -> System.currentTimeMillis());
        if (missingFor < settings.getUpdateIntervalSeconds() * 1000L) {
            return;
        }
        missingSince.remove(playerId);
        suspend(player, "your server boost has ended");
    }

    public void forceGrant(Player player, CommandSender reporter) {
        if (grant(player)) {
            Feedback.success(reporter, "Granted Patriarch to " + player.getName() + ".");
            PrettyLogger.info(reporter.getName() + " force-granted Patriarch to " + player.getName());
        } else {
            Feedback.error(reporter, "CircleOfImagination refused to grant Patriarch to " + player.getName() + ".");
        }
    }

    public void forceRevoke(Player player, CommandSender reporter) {
        if (revoke(player, "it was removed by staff")) {
            Feedback.success(reporter, "Removed Patriarch from " + player.getName() + ".");
        } else {
            Feedback.error(reporter, "Removing Patriarch from " + player.getName() + " failed, check console.");
        }
    }

    public void sendDiagnostics(Player player, CommandSender reporter) {
        Map<String, Integer> pathways = pathways(player);
        String denyReason = denyReason(player);

        Feedback.info(reporter, "Booster Patriarch: " + player.getName());
        Feedback.flag(reporter, "In booster list", getBoosters().contains(player.getName().toLowerCase(Locale.ROOT)));
        Feedback.flag(reporter, "Beyonder", coi.beyonders().isBeyonder(player.getUniqueId()));
        Feedback.flag(reporter, "Has Patriarch", hasPatriarch(player));
        Feedback.field(reporter, "Pathways", pathways.toString());
        Feedback.field(reporter, "Would grant", denyReason == null ? "yes" : "no, " + denyReason);
        Feedback.flag(reporter, "Would remove (too many boons)", holdsTooManyBoons(player));
    }

    private void fetchBoosters() {
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(settings.getApiUrl()))
                    .timeout(Duration.ofSeconds(10))
                    .GET()
                    .build();
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                PrettyLogger.warn("Booster API returned HTTP " + response.statusCode());
                return;
            }
            String[] names = gson.fromJson(response.body(), String[].class);
            boosters = Arrays.stream(names).map(name -> name.toLowerCase(Locale.ROOT)).collect(Collectors.toUnmodifiableSet());
            PrettyLogger.debug("Fetched " + names.length + " boosters");
            Bukkit.getScheduler().runTask(plugin, () -> Bukkit.getOnlinePlayers().forEach(this::sync));
        } catch (IOException | JsonSyntaxException e) {
            PrettyLogger.warn("Could not fetch boosters: " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private boolean grant(Player player) {
        // Restore the sequence they had when the boon was suspended instead of starting over at 9
        Integer saved = pendingSequences.get(player.getUniqueId());
        boolean granted = coi.progression().addPathway(player.getUniqueId(), PATRIARCH, saved == null ? 9 : saved, GRANT_SOURCE);
        if (!granted) {
            PrettyLogger.warn("CircleOfImagination refused to grant Patriarch to " + player.getName());
            return false;
        }
        if (saved != null) {
            pendingSequences.remove(player.getUniqueId());
            saveSnapshots();
            ChatKind.FATE.send(player, CHAT_LABEL, Component.text("Your Patriarch boon is back at Sequence " + saved + "."));
        } else {
            ChatKind.FATE.send(player, CHAT_LABEL, Component.text("Thank you for boosting! You now have the Patriarch boon at Sequence 9."));
        }
        return true;
    }

    /** Removes the boon but remembers where they were, so restoring does not lose their progression. */
    private boolean suspend(Player player, String reason) {
        Integer sequence = patriarchSequence(player);
        if (revoke(player, reason) && sequence != null) {
            pendingSequences.put(player.getUniqueId(), sequence);
            saveSnapshots();
        }
        return true;
    }

    private Integer patriarchSequence(Player player) {
        return pathways(player).get(PATRIARCH);
    }

    private void loadSnapshots() {
        YamlConfiguration data = YamlConfiguration.loadConfiguration(snapshotFile);
        for (String key : data.getKeys(false)) {
            try {
                pendingSequences.put(UUID.fromString(key), data.getInt(key));
            } catch (IllegalArgumentException e) {
                PrettyLogger.warn("Skipping invalid UUID in patriarch_snapshots.yml: " + key);
            }
        }
    }

    private void saveSnapshots() {
        YamlConfiguration data = new YamlConfiguration();
        pendingSequences.forEach((id, sequence) -> data.set(id.toString(), sequence));
        files.save(snapshotFile, data);
    }

    private boolean revoke(Player player, String reason) {
        boolean removed = coi.progression().removePathway(player.getUniqueId(), PATRIARCH, GRANT_SOURCE);
        if (removed) {
            ChatKind.WARNING.send(player, CHAT_LABEL, Component.text("Your Patriarch boon was removed: " + reason + "."));
        } else {
            PrettyLogger.warn("Could not remove Patriarch from " + player.getName());
        }
        return removed;
    }

    private boolean hasPatriarch(Player player) {
        Map<String, Integer> pathways = pathways(player);
        return pathways.containsKey(PATRIARCH);
    }

    private String denyReason(Player player) {
        if (!coi.beyonders().isBeyonder(player.getUniqueId())) {
            return "not a Beyonder";
        }
        Map<String, Integer> pathways = pathways(player);
        if (pathways.isEmpty()) {
            return "no pathways";
        }
        if (pathways.containsKey(PATRIARCH)) {
            return "already has Patriarch";
        }
        if (pathways.size() != 1) {
            return "has " + pathways.size() + " pathways " + pathways.keySet() + ", needs exactly the main one";
        }
        return null;
    }

    private boolean holdsTooManyBoons(Player player) {
        if (player.hasPermission(BYPASS_PERMISSION) || !coi.beyonders().isBeyonder(player.getUniqueId())) {
            return false;
        }
        Map<String, Integer> pathways = pathways(player);
        return pathways.containsKey(PATRIARCH) && pathways.size() > 2;
    }

    private Map<String, Integer> pathways(Player player) {
        Map<String, Integer> pathways = new HashMap<>();
        coi.beyonders().find(player.getUniqueId()).ifPresent(view ->
                view.getOwnedPathways().forEach(pathway -> pathways.put(pathway.getKey(), pathway.getSequence())));
        return pathways;
    }
}
