package net.mysterria.stuff.command.admin;

import net.mysterria.cosmetics.api.CosmeticOrders;
import net.mysterria.stuff.util.text.Feedback;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Map;

// shortcut: the store and the Battle Pass still order through /mystuff cosmetic, delete this once both run /cosmetics
public class CosmeticSubcommand extends Subcommand {

    @Override
    public String name() {
        return "cosmetic";
    }

    @Override
    public Map<String, String> help(CommandSender sender) {
        return Map.of();
    }

    // A refused order has to be thrown: that is the only thing the delivery plugin sees as a purchase that did not arrive.
    @Override
    public void execute(CommandSender sender, String[] args) {
        if (sender instanceof Player) {
            Feedback.error(sender, "This is /cosmetics give, take and list now.");
            return;
        }
        if (args.length != 4) {
            throw new IllegalArgumentException("Usage: mystuff cosmetic give|take <player> <id>");
        }
        if (!Bukkit.getPluginManager().isPluginEnabled("MysterriaCosmetics")) {
            throw new IllegalStateException("MysterriaCosmetics is not running");
        }
        CosmeticOrders orders = Bukkit.getServicesManager().load(CosmeticOrders.class);
        switch (args[1]) {
            case "give" -> orders.give(sender, args[2], args[3]);
            case "take" -> orders.take(sender, args[2], args[3]);
            default -> throw new IllegalArgumentException("Unknown action: " + args[1]);
        }
    }

    @Override
    public List<String> complete(CommandSender sender, String[] args) {
        return List.of();
    }
}
