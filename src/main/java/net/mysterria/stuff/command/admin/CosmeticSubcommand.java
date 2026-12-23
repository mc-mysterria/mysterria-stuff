package net.mysterria.stuff.command.admin;

import lombok.RequiredArgsConstructor;
import net.mysterria.stuff.domain.cosmetic.model.Cosmetic;
import net.mysterria.stuff.domain.cosmetic.service.CosmeticCatalog;
import net.mysterria.stuff.domain.cosmetic.service.CosmeticOwnership;
import net.mysterria.stuff.util.log.PrettyLogger;
import net.mysterria.stuff.util.text.Feedback;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Failures are thrown: that is the only thing the delivery plugin sees as a purchase that did not arrive. LuckPerms
 * answers after the command has returned, so {@link CosmeticOwnership} keeps a purchase until it is stored there.
 */
@RequiredArgsConstructor
public class CosmeticSubcommand extends Subcommand {

    private static final String PERMISSION = "mysterriastuff.cosmetic";
    private static final String USAGE = "Usage: /mystuff cosmetic <give|take|list> <player> [id]";

    private final CosmeticCatalog catalog;
    private final CosmeticOwnership ownership;

    @Override
    public String name() {
        return "cosmetic";
    }

    @Override
    public Map<String, String> help(CommandSender sender) {
        Map<String, String> help = new LinkedHashMap<>();
        if (sender.hasPermission(PERMISSION)) {
            help.put("/mystuff cosmetic give|take <player> <id>", "Give a cosmetic for good, or take it back");
            help.put("/mystuff cosmetic list <player>", "List a player's cosmetics");
        }
        return help;
    }

    @Override
    public void execute(CommandSender sender, String[] args) {
        if (!allowed(sender, PERMISSION)) {
            return;
        }
        try {
            run(sender, args);
        } catch (IllegalArgumentException | IllegalStateException e) {
            if (!(sender instanceof Player)) {
                throw e;
            }
            Feedback.error(sender, e.getMessage());
        }
    }

    private void run(CommandSender sender, String[] args) {
        String action = args.length > 1 ? args[1].toLowerCase() : "";
        if (args.length != (action.equals("list") ? 3 : 4) || !List.of("give", "take", "list").contains(action)) {
            throw new IllegalArgumentException(USAGE);
        }
        OfflinePlayer target = Bukkit.getPlayerExact(args[2]);
        if (target == null) {
            target = Bukkit.getOfflinePlayerIfCached(args[2]);
        }
        if (target == null) {
            throw new IllegalArgumentException("Unknown player: " + args[2]);
        }
        if (action.equals("list")) {
            ownership.owned(target.getUniqueId()).thenAccept(owned -> {
                List<String> ids = owned.stream().map(Cosmetic::getId).toList();
                Feedback.info(sender, args[2] + " owns " + (ids.isEmpty() ? "no cosmetics." : String.join(", ", ids)));
            }).exceptionally(error -> failed(sender, "LuckPerms could not load " + args[2] + ".", error));
            return;
        }
        Cosmetic cosmetic = catalog.find(args[3]);
        if (cosmetic == null) {
            throw new IllegalArgumentException("Unknown cosmetic: " + args[3]);
        }
        boolean give = action.equals("give");
        String done = (give ? "Gave " + args[3] + " to " : "Took " + args[3] + " from ") + args[2];
        (give ? ownership.give(target.getUniqueId(), cosmetic) : ownership.take(target.getUniqueId(), cosmetic)).thenRun(() -> {
            Feedback.success(sender, done + ".");
            PrettyLogger.info(sender.getName() + ": " + done);
        }).exceptionally(error -> failed(sender, "LuckPerms did not save the change for " + args[2]
                + (give ? ", it is tried again when they join and after a restart." : ", nothing was taken."), error));
    }

    private static Void failed(CommandSender sender, String message, Throwable error) {
        Feedback.error(sender, message);
        PrettyLogger.error(message + " " + error.getMessage());
        return null;
    }

    @Override
    public List<String> complete(CommandSender sender, String[] args) {
        if (!sender.hasPermission(PERMISSION)) {
            return List.of();
        }
        return switch (args.length) {
            case 2 -> matching(List.of("give", "take", "list"), args[1]);
            case 3 -> matching(onlineNames(), args[2]);
            case 4 -> args[1].equalsIgnoreCase("list") ? List.of() : matching(catalog.all().stream().map(Cosmetic::getId).toList(), args[3]);
            default -> List.of();
        };
    }
}
