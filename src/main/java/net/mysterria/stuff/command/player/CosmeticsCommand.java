package net.mysterria.stuff.command.player;

import lombok.RequiredArgsConstructor;
import net.mysterria.stuff.domain.cosmetic.menu.CosmeticsMenu;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

@RequiredArgsConstructor
public class CosmeticsCommand implements CommandExecutor {

    private final CosmeticsMenu menu;

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (sender instanceof Player player) {
            menu.open(player);
        }
        return true;
    }
}
