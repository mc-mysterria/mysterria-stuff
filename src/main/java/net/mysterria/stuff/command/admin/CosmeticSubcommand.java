package net.mysterria.stuff.command.admin;

import lombok.RequiredArgsConstructor;
import net.mysterria.stuff.domain.cosmetic.model.Cosmetic;
import net.mysterria.stuff.domain.cosmetic.service.CosmeticCatalog;
import net.mysterria.stuff.domain.cosmetic.service.CosmeticOwnership;
import net.mysterria.stuff.domain.cosmetic.service.SceneService;
import net.mysterria.stuff.domain.cosmetic.service.Wardrobe;
import net.mysterria.stuff.util.log.PrettyLogger;
import net.mysterria.stuff.util.text.Feedback;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Failures are thrown: that is the only thing the delivery plugin sees as a purchase that did not arrive. */
@RequiredArgsConstructor
public class CosmeticSubcommand extends Subcommand {

    private static final String PERMISSION = "mysterriastuff.cosmetic";
    private static final String USAGE = "Usage: /mystuff cosmetic <give|take|list> <player> [id]";

    private final CosmeticCatalog catalog;
    private final CosmeticOwnership ownership;
    private final Wardrobe wardrobe;
    private final SceneService scenes;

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
            List<String> ids = ownership.owned(target.getUniqueId()).stream().map(Cosmetic::getId).toList();
            Feedback.info(sender, args[2] + " owns " + (ids.isEmpty() ? "no cosmetics." : String.join(", ", ids)));
            return;
        }
        Cosmetic cosmetic = catalog.find(args[3]);
        if (cosmetic == null) {
            throw new IllegalArgumentException("Unknown cosmetic: " + args[3]);
        }
        if (action.equals("give")) {
            give(target, cosmetic);
        } else {
            take(target, cosmetic);
        }
        String done = (action.equals("give") ? "Gave " + args[3] + " to " : "Took " + args[3] + " from ") + args[2];
        Feedback.success(sender, done + ".");
        PrettyLogger.info(sender.getName() + ": " + done);
    }

    private void give(OfflinePlayer target, Cosmetic cosmetic) {
        ownership.give(target.getUniqueId(), cosmetic);
        if (target.getPlayer() != null) {
            wardrobe.wearIfEmpty(target.getPlayer(), cosmetic);
            scenes.update(target.getPlayer());
        }
    }

    private void take(OfflinePlayer target, Cosmetic cosmetic) {
        ownership.take(target.getUniqueId(), cosmetic);
        if (target.getPlayer() != null) {
            wardrobe.takeOff(target.getPlayer(), cosmetic);
            scenes.update(target.getPlayer());
        }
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
