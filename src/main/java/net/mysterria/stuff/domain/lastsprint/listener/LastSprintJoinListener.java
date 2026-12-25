package net.mysterria.stuff.domain.lastsprint.listener;

import lombok.RequiredArgsConstructor;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.title.Title;
import net.mysterria.stuff.config.ConfigManager;
import net.mysterria.stuff.domain.lastsprint.service.LastSprintService;
import net.mysterria.stuff.util.log.PrettyLogger;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.Plugin;

import java.time.Duration;
import net.mysterria.stuff.util.text.ChatKind;

@RequiredArgsConstructor
public class LastSprintJoinListener implements Listener {

    public static final String CHAT_LABEL = "Last Sprint";
    private static final TextColor ACCENT = TextColor.color(0xAA55FF);

    private final Plugin plugin;
    private final ConfigManager config;
    private final LastSprintService service;

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        if (!config.isLastSprintActive() || service.getRewardCount() == 0 || service.hasReceivedKit(player.getUniqueId())) {
            return;
        }
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (player.isOnline() && !service.hasReceivedKit(player.getUniqueId())) {
                service.giveKit(player).thenAccept(given -> {
                    if (given) {
                        welcome(player);
                    }
                });
            }
        }, 20L);
    }

    private void welcome(Player player) {
        player.showTitle(Title.title(
                Component.text("Welcome to Mysterria!", ACCENT),
                Component.text("Your Last Sprint starter kit is in your inventory", NamedTextColor.GRAY),
                Title.Times.times(Duration.ofMillis(500), Duration.ofSeconds(4), Duration.ofSeconds(1))));
        player.playSound(player, Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f);
        ChatKind.REWARD.send(player, CHAT_LABEL, Component.text("A starter kit is in your inventory. The Great Reset is close, and the kit lets you see as much of Mysterria as you can before it changes."));
        ChatKind.REWARD.broadcast(CHAT_LABEL, Component.text(player.getName(), TextColor.color(0x7EC8E3)).append(Component.text(" joined and received a starter kit.", TextColor.color(0xD4C0F0))));
        PrettyLogger.info("Gave the Last Sprint kit to " + player.getName());
    }
}
