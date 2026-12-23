package net.mysterria.stuff.domain.cosmetic.service;

import net.luckperms.api.LuckPerms;
import net.luckperms.api.model.data.NodeMap;
import net.luckperms.api.model.user.User;
import net.luckperms.api.node.Node;
import net.mysterria.stuff.domain.cosmetic.model.Cosmetic;
import net.mysterria.stuff.util.file.FileQueue;
import net.mysterria.stuff.util.log.PrettyLogger;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Owned means the player has the cosmetic's permission in LuckPerms, which answers in its own time. A purchase is
 * written to a file before {@link #give} returns and tried again on every start and join until LuckPerms has it.
 */
public class CosmeticOwnership {

    private static final int TIMEOUT_SECONDS = 30;

    private final Plugin plugin;
    private final LuckPerms luckPerms;
    private final CosmeticCatalog catalog;
    private final Wardrobe wardrobe;
    private final SceneService scenes;
    private final FileQueue files;
    private final File file;
    private final List<Purchase> pending = new ArrayList<>();
    // one change at a time: loading a user again drops what another change has not saved yet
    private CompletableFuture<?> last = CompletableFuture.completedFuture(null);

    public CosmeticOwnership(Plugin plugin, LuckPerms luckPerms, CosmeticCatalog catalog, Wardrobe wardrobe, SceneService scenes, FileQueue files) {
        this.plugin = plugin;
        this.luckPerms = luckPerms;
        this.catalog = catalog;
        this.wardrobe = wardrobe;
        this.scenes = scenes;
        this.files = files;
        this.file = new File(plugin.getDataFolder(), "pending_cosmetics.yml");
        for (String line : YamlConfiguration.loadConfiguration(file).getStringList("pending")) {
            pending.add(new Purchase(UUID.fromString(line.substring(0, 36)), line.substring(37)));
        }
        List.copyOf(pending).forEach(this::retry);
    }

    /**
     * Waits for the short file write, the one thing that makes a purchase safe to report.
     *
     * @throws IllegalStateException when even that failed: nothing was given
     */
    public CompletableFuture<Void> give(UUID player, Cosmetic cosmetic) {
        Purchase purchase = new Purchase(player, cosmetic.getId());
        pending.add(purchase);
        if (!savePending().completeOnTimeout(false, 5, TimeUnit.SECONDS).join()) {
            pending.remove(purchase);
            savePending();
            throw new IllegalStateException("The purchase could not be saved");
        }
        return deliver(purchase, cosmetic);
    }

    public CompletableFuture<Void> take(UUID player, Cosmetic cosmetic) {
        if (pending.removeIf(purchase -> purchase.player.equals(player) && purchase.cosmetic.equals(cosmetic.getId()))) {
            savePending();
        }
        return change(player, data -> data.remove(node(cosmetic))).thenRunAsync(() -> {
            Player online = Bukkit.getPlayer(player);
            if (online != null) {
                wardrobe.takeOff(online, cosmetic);
                scenes.update(online);
            }
        }, mainThread());
    }

    public CompletableFuture<List<Cosmetic>> owned(UUID player) {
        return queue(() -> luckPerms.getUserManager().loadUser(player)).thenApplyAsync(user -> catalog.all().stream()
                .filter(cosmetic -> user.data().toCollection().contains(node(cosmetic))).toList(), mainThread());
    }

    public void joined(Player player) {
        pending.stream().filter(purchase -> purchase.player.equals(player.getUniqueId())).toList().forEach(this::retry);
    }

    private void retry(Purchase purchase) {
        Cosmetic cosmetic = catalog.find(purchase.cosmetic);
        if (cosmetic == null) {
            PrettyLogger.warn("Still owed to " + purchase.player + ", but no longer in cosmetics.yml: " + purchase.cosmetic);
            return;
        }
        deliver(purchase, cosmetic).exceptionally(error -> {
            PrettyLogger.error("LuckPerms still did not save " + purchase.cosmetic + " for " + purchase.player + ": " + error.getMessage());
            return null;
        });
    }

    private CompletableFuture<Void> deliver(Purchase purchase, Cosmetic cosmetic) {
        return change(purchase.player, data -> data.add(node(cosmetic))).thenRunAsync(() -> {
            if (pending.remove(purchase)) {
                savePending();
            }
            Player online = Bukkit.getPlayer(purchase.player);
            if (online != null) {
                wardrobe.wearIfEmpty(online, cosmetic);
                scenes.update(online);
            }
        }, mainThread());
    }

    private CompletableFuture<Void> change(UUID player, Consumer<NodeMap> edit) {
        return queue(() -> luckPerms.getUserManager().loadUser(player).thenCompose(user -> {
            edit.accept(user.data());
            return luckPerms.getUserManager().saveUser(user).thenRun(() -> push(user));
        }));
    }

    private void push(User user) {
        luckPerms.getMessagingService().ifPresent(service -> service.pushUserUpdate(user));
    }

    private <T> CompletableFuture<T> queue(Supplier<CompletableFuture<T>> work) {
        CompletableFuture<T> next = last.handle((done, error) -> null)
                .thenCompose(ignored -> work.get().copy().orTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS));
        last = next;
        return next;
    }

    private Executor mainThread() {
        return Bukkit.getScheduler().getMainThreadExecutor(plugin);
    }

    private CompletableFuture<Boolean> savePending() {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("pending", pending.stream().map(purchase -> purchase.player + " " + purchase.cosmetic).toList());
        return files.save(file, yaml);
    }

    private static Node node(Cosmetic cosmetic) {
        return Node.builder(cosmetic.permission()).build();
    }

    // Compared by identity: buying the same thing twice is two entries.
    private static class Purchase {
        private final UUID player;
        private final String cosmetic;

        private Purchase(UUID player, String cosmetic) {
            this.player = player;
            this.cosmetic = cosmetic;
        }
    }
}
