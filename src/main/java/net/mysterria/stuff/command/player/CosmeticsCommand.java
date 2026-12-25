package net.mysterria.stuff.command.player;

import lombok.RequiredArgsConstructor;
import net.mysterria.stuff.domain.cosmetic.menu.WardrobeMenu;
import net.mysterria.stuff.domain.cosmetic.service.Showcase;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;
import net.kyori.adventure.text.Component;
import net.mysterria.stuff.util.text.ChatKind;

/** /cosmetics opens the wardrobe, /cosmetics off takes everything off. /cosmetics showcase [kind|off], for staff, stands copies of the player side by side; showcase film [kind] shows them one after another for a recording. */
@RequiredArgsConstructor
public class CosmeticsCommand implements TabExecutor {

    private static final String STAFF = "mysterriastuff.cosmetic";
    private static final String SHOWCASE = "showcase";
    private static final String OFF = "off";
    private static final String FILM = "film";

    private final WardrobeMenu menu;
    private final Showcase showcase;

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (!(sender instanceof Player player)) {
            return true;
        }
        if (args.length > 0 && args[0].equalsIgnoreCase(OFF)) {
            menu.takeOffAll(player);
            return true;
        }
        if (args.length == 0 || !args[0].equalsIgnoreCase(SHOWCASE) || !player.hasPermission(STAFF)) {
            menu.open(player);
            return true;
        }
        String kind = args.length > 1 ? args[1].toLowerCase(Locale.ROOT) : "all";
        if (kind.equals(OFF)) {
            showcase.close(player.getUniqueId());
        } else if (kind.equals(FILM)) {
            film(player, args.length > 2 ? args[2].toLowerCase(Locale.ROOT) : "all");
        } else if (showcase.open(player, kind) == 0) {
            usage(player, OFF + "|" + FILM + " <kind>|");
        }
        return true;
    }

    private void film(Player player, String kind) {
        int seconds = showcase.film(player, kind);
        if (seconds == 0) {
            usage(player, FILM + " ");
            return;
        }
        ChatKind.INFO.send(player, WardrobeMenu.CHAT_LABEL, Component.text("Filming starts in 6 seconds and takes up to %d:%02d. Press F1, start recording and stand still. Stop early with /cosmetics showcase off."
                .formatted(seconds / 60, seconds % 60)));
    }

    private void usage(Player player, String word) {
        ChatKind.WARNING.send(player, WardrobeMenu.CHAT_LABEL, Component.text("Usage: /cosmetics showcase " + word + String.join("|", showcase.choices())));
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        boolean staff = sender.hasPermission(STAFF);
        Stream<String> words = switch (args.length) {
            case 1 -> staff ? Stream.of(OFF, SHOWCASE) : Stream.of(OFF);
            case 2 -> !staff || !args[0].equalsIgnoreCase(SHOWCASE) ? Stream.empty() : Stream.concat(showcase.choices().stream(), Stream.of(FILM, OFF));
            case 3 -> staff && args[0].equalsIgnoreCase(SHOWCASE) && args[1].equalsIgnoreCase(FILM) ? showcase.choices().stream() : Stream.empty();
            default -> Stream.empty();
        };
        return words.filter(word -> word.startsWith(args[args.length - 1].toLowerCase(Locale.ROOT))).toList();
    }
}
