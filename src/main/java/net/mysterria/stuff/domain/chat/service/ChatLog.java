package net.mysterria.stuff.domain.chat.service;

import com.google.gson.Gson;
import lombok.RequiredArgsConstructor;
import net.mysterria.stuff.util.file.FileQueue;
import org.bukkit.Bukkit;

import java.io.File;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/** One JSON line per staff message, and per town or nation message sent while that chat is switched on, in {@code chat-log/<yyyy-mm-dd>.jsonl} (UTC). */
@RequiredArgsConstructor
public class ChatLog {

    private static final Gson GSON = new Gson();

    private final File folder;
    private final FileQueue files;

    /** @param channel the route id of the shortcut, such as {@code lands} or {@code staff} */
    public void write(UUID player, String channel, String text) {
        long now = System.currentTimeMillis();
        Map<String, Object> line = new LinkedHashMap<>();
        line.put("t", now);
        line.put("p", player);
        line.put("name", Bukkit.getOfflinePlayer(player).getName());
        line.put("to", channel);
        line.put("text", text);
        LocalDate day = Instant.ofEpochMilli(now).atZone(ZoneOffset.UTC).toLocalDate();
        files.append(new File(folder, day + ".jsonl"), GSON.toJson(line));
    }
}
