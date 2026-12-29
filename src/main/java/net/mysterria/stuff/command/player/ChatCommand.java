package net.mysterria.stuff.command.player;

import lombok.RequiredArgsConstructor;
import net.mysterria.stuff.domain.chat.model.source.ChatTab;
import net.mysterria.stuff.domain.chat.service.ChatTabs;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

@RequiredArgsConstructor
public class ChatCommand implements TabExecutor {

    private static final String CHOOSE = "choose";
    private static final String NOTES = "notes";

    private final ChatTabs tabs;

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (!(sender instanceof Player player)) {
            return true;
        }
        String word = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
        switch (word) {
            case CHOOSE -> tabs.choose(player);
            case NOTES -> tabs.notes(player);
            default -> Arrays.stream(ChatTab.values()).filter(tab -> tab.id().equals(word)).findFirst()
                    .ifPresentOrElse(tab -> tabs.open(player, tab), () -> tabs.menu(player));
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        return args.length != 1 ? List.of() : Stream.concat(Arrays.stream(ChatTab.values()).map(ChatTab::id), Stream.of(CHOOSE, NOTES))
                .filter(word -> word.startsWith(args[0].toLowerCase(Locale.ROOT))).toList();
    }
}
