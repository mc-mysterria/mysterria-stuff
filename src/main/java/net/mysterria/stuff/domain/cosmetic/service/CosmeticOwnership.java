package net.mysterria.stuff.domain.cosmetic.service;

import net.luckperms.api.LuckPerms;
import net.luckperms.api.model.user.User;
import net.luckperms.api.node.Node;
import net.mysterria.stuff.domain.cosmetic.model.Cosmetic;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.ExecutionException;

/** Waits for LuckPerms to store each change, so a purchase never reports success before it is saved. */
public class CosmeticOwnership {

    private static final int TIMEOUT_SECONDS = 5;

    private final LuckPerms luckPerms;
    private final CosmeticCatalog catalog;

    public CosmeticOwnership(LuckPerms luckPerms, CosmeticCatalog catalog) {
        this.luckPerms = luckPerms;
        this.catalog = catalog;
    }

    public void give(UUID player, Cosmetic cosmetic) {
        User user = load(player);
        user.data().add(node(cosmetic));
        save(user);
    }

    public void take(UUID player, Cosmetic cosmetic) {
        User user = load(player);
        user.data().remove(node(cosmetic));
        save(user);
    }

    public List<Cosmetic> owned(UUID player) {
        User user = load(player);
        return catalog.all().stream().filter(cosmetic -> user.data().toCollection().contains(node(cosmetic))).toList();
    }

    private static Node node(Cosmetic cosmetic) {
        return Node.builder(cosmetic.permission()).build();
    }

    private User load(UUID player) {
        return await(luckPerms.getUserManager().loadUser(player));
    }

    private void save(User user) {
        await(luckPerms.getUserManager().saveUser(user));
        luckPerms.getMessagingService().ifPresent(service -> service.pushUserUpdate(user));
    }

    private static <T> T await(CompletableFuture<T> change) {
        try {
            return change.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while LuckPerms was saving", e);
        } catch (ExecutionException | TimeoutException e) {
            throw new IllegalStateException("LuckPerms did not save the change", e);
        }
    }
}
