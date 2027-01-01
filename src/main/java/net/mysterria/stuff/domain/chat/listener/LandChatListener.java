package net.mysterria.stuff.domain.chat.listener;

import com.google.gson.Gson;
import lombok.RequiredArgsConstructor;
import me.angeschossen.lands.api.events.LandChatEvent;
import net.mysterria.stuff.util.file.FileQueue;
import org.bukkit.Bukkit;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

import java.io.File;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/** Town and nation chat that was switched on, one JSON line per message in {@code chat-log/<yyyy-mm-dd>.jsonl} (UTC). */
@RequiredArgsConstructor
public class LandChatListener implements Listener {

    private static final Gson GSON = new Gson();

    private final File folder;
    private final FileQueue files;

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onLandChat(LandChatEvent event) {
        // a message sent with a command comes on the main thread, and is logged as that command
        if (!event.isAsynchronous() || event.getSource() != LandChatEvent.MessageSource.MINECRAFT) return;
        long now = System.currentTimeMillis();
        UUID player = event.getPlayerUUID();
        Map<String, Object> line = new LinkedHashMap<>();
        line.put("t", now);
        line.put("p", player);
        line.put("name", Bukkit.getOfflinePlayer(player).getName());
        line.put("to", event.getMemberHolder().getType());
        line.put("text", event.getMessage().strip());
        LocalDate day = Instant.ofEpochMilli(now).atZone(ZoneOffset.UTC).toLocalDate();
        files.append(new File(folder, day + ".jsonl"), GSON.toJson(line));
    }
}
