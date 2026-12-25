package net.mysterria.stuff.domain.drunk.listener;

import com.dre.brewery.BPlayer;
import com.dre.brewery.api.events.PlayerChatDistortEvent;
import com.dre.brewery.api.events.PlayerPukeEvent;
import com.dre.brewery.api.events.brew.BrewDrinkEvent;
import com.google.gson.Gson;
import lombok.RequiredArgsConstructor;
import net.mysterria.stuff.util.file.FileQueue;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

import java.io.File;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * BreweryX only knows how drunk somebody is right now, so what the end-of-epoch recap needs is written here: one JSON
 * line per drink, garbled message and puke in {@code drunk-log/<yyyy-mm-dd>.jsonl}. A message is logged by its time and
 * how much was changed, never by its text, because it may be a private one.
 */
@RequiredArgsConstructor
public class DrunkLogListener implements Listener {

    private static final Gson GSON = new Gson();
    private static final double COMPANY_RADIUS = 16;

    private final File folder;
    private final FileQueue files;

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDrink(BrewDrinkEvent event) {
        Player player = event.getPlayer();
        List<UUID> company = player.getLocation().getNearbyPlayers(COMPANY_RADIUS, near -> !near.equals(player) && drunk(near)).stream()
                .map(Player::getUniqueId).toList();
        write("drink", player, Map.of("alcohol", event.getAddedAlcohol(), "quality", event.getQuality(),
                "before", BPlayer.hasPlayer(player) ? BPlayer.get(player).getDrunkeness() : 0, "with", company));
    }

    // Runs on the chat thread for chat, on the main thread for a private message.
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDistort(PlayerChatDistortEvent event) {
        write("message", event.getPlayer(), Map.of("chat", event.isAsynchronous(), "drunk", event.getDrunkeness(),
                "length", event.getWrittenMessage().length(), "changed", changed(event.getWrittenMessage(), event.getDistortedMessage())));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPuke(PlayerPukeEvent event) {
        write("puke", event.getPlayer(), Map.of());
    }

    private static boolean drunk(Player player) {
        return BPlayer.hasPlayer(player) && BPlayer.get(player).getDrunkeness() > 0;
    }

    private void write(String event, Player player, Map<String, Object> fields) {
        long now = System.currentTimeMillis();
        Map<String, Object> line = new LinkedHashMap<>();
        line.put("t", now);
        line.put("e", event);
        line.put("p", player.getUniqueId());
        line.putAll(fields);
        LocalDate day = Instant.ofEpochMilli(now).atZone(ZoneOffset.UTC).toLocalDate();
        files.append(new File(folder, day + ".jsonl"), GSON.toJson(line));
    }

    /** How many letters it takes to turn one text into the other. */
    static int changed(String from, String to) {
        int[] row = new int[to.length() + 1];
        for (int j = 0; j < row.length; j++) row[j] = j;
        for (int i = 1; i <= from.length(); i++) {
            int corner = row[0];
            row[0] = i;
            for (int j = 1; j < row.length; j++) {
                int swap = corner + (from.charAt(i - 1) == to.charAt(j - 1) ? 0 : 1);
                corner = row[j];
                row[j] = Math.min(swap, Math.min(row[j], row[j - 1]) + 1);
            }
        }
        return row[to.length()];
    }
}
