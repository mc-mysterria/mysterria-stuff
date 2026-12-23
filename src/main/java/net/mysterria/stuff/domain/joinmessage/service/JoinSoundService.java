package net.mysterria.stuff.domain.joinmessage.service;

import lombok.RequiredArgsConstructor;
import net.mysterria.stuff.config.models.JoinSound;
import net.mysterria.stuff.config.models.JoinSoundSettings;
import org.bukkit.Bukkit;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;

import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

@RequiredArgsConstructor
public class JoinSoundService {

    private final Supplier<JoinSoundSettings> settings;
    private final Map<UUID, Long> lastPlayed = new HashMap<>();

    public List<JoinSound> sounds() {
        return settings.get().getSounds();
    }

    public List<String> ids() {
        return sounds().stream().map(JoinSound::getId).toList();
    }

    public int cooldownMinutes() {
        return settings.get().getCooldownMinutes();
    }

    public JoinSound find(String id) {
        return sounds().stream().filter(sound -> sound.getId().equalsIgnoreCase(id)).findFirst().orElse(null);
    }

    public void play(Player listener, JoinSound sound) {
        listener.playSound(listener, sound.getKey(), SoundCategory.PLAYERS, sound.getVolume(), sound.getPitch());
    }

    public void announce(Player joined, String id) {
        JoinSound sound = find(id);
        long now = System.currentTimeMillis();
        Long last = lastPlayed.get(joined.getUniqueId());
        if (sound == null || last != null && now - last < Duration.ofMinutes(cooldownMinutes()).toMillis()) {
            return;
        }
        lastPlayed.put(joined.getUniqueId(), now);
        Bukkit.getOnlinePlayers().forEach(listener -> play(listener, sound));
    }
}
