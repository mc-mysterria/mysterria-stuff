package net.mysterria.stuff.domain.lastsprint.service;

import net.mysterria.stuff.util.file.FileQueue;
import net.mysterria.stuff.util.item.ItemDelivery;
import net.mysterria.stuff.util.log.PrettyLogger;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

public class LastSprintService {

    private final Plugin plugin;
    private final FileQueue files;
    private final File dataFile;
    private final Set<UUID> giftedPlayers = new HashSet<>();
    private final List<ItemStack> rewards = new ArrayList<>();

    public LastSprintService(Plugin plugin, FileQueue files) {
        this.plugin = plugin;
        this.files = files;
        this.dataFile = new File(plugin.getDataFolder(), "lastsprint_data.yml");
        load();
    }

    public boolean hasReceivedKit(UUID uuid) {
        return giftedPlayers.contains(uuid);
    }

    public void resetReceivedKit(UUID uuid) {
        if (giftedPlayers.remove(uuid)) {
            save();
        }
    }

    public List<ItemStack> getRewards() {
        return rewards.stream().map(ItemStack::clone).toList();
    }

    public void setRewards(List<ItemStack> items) {
        rewards.clear();
        rewards.addAll(items);
        save();
        PrettyLogger.info("Last Sprint kit updated: " + rewards.size() + " items");
    }

    public int getRewardCount() {
        return rewards.size();
    }

    /**
     * Marks the kit as received and hands it over once the mark is on disk. Without the mark the kit is
     * withheld, otherwise the next join would be treated as unclaimed and the kit would be given twice.
     *
     * @return whether the kit was handed over, answered on the main thread
     */
    public CompletableFuture<Boolean> giveKit(Player player) {
        if (!giftedPlayers.add(player.getUniqueId())) {
            deliver(player);
            return CompletableFuture.completedFuture(true);
        }
        return save().thenApplyAsync(saved -> {
            if (saved && player.isOnline()) {
                deliver(player);
                return true;
            }
            PrettyLogger.error("Last Sprint kit withheld from " + player.getName() + (saved ? ", they left" : ", the gift flag was not saved"));
            resetReceivedKit(player.getUniqueId());
            return false;
        }, Bukkit.getScheduler().getMainThreadExecutor(plugin));
    }

    private void deliver(Player player) {
        getRewards().forEach(reward -> ItemDelivery.give(player, reward));
    }

    private void load() {
        YamlConfiguration data = YamlConfiguration.loadConfiguration(dataFile);
        for (String raw : data.getStringList("gifted-players")) {
            try {
                giftedPlayers.add(UUID.fromString(raw));
            } catch (IllegalArgumentException e) {
                PrettyLogger.warn("Skipping invalid UUID in lastsprint_data.yml: " + raw);
            }
        }
        for (String encoded : data.getStringList("reward-items")) {
            rewards.add(ItemStack.deserializeBytes(Base64.getDecoder().decode(encoded)));
        }
    }

    private CompletableFuture<Boolean> save() {
        YamlConfiguration data = new YamlConfiguration();
        data.set("gifted-players", giftedPlayers.stream().map(UUID::toString).toList());
        data.set("reward-items", rewards.stream()
                .map(item -> Base64.getEncoder().encodeToString(item.serializeAsBytes()))
                .toList());
        return files.save(dataFile, data);
    }
}
