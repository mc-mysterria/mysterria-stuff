package net.mysterria.stuff.util.text;

import lombok.RequiredArgsConstructor;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.ShadowColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/** The icon and colour of a chat line. Every line sent to a player's chat goes through here, so it always names its feature. */
@RequiredArgsConstructor
public enum ChatKind {

    FATE("fate", 0xD0A4FF, 0xD4C0F0),
    WARNING("warning", 0xFF8669, 0xFF8080),
    REWARD("reward", 0xFFCF72, 0xD4C0F0),
    INFO("info", 0x7EDDF9, 0xD4C0F0);

    private final String icon;
    private final int labelColor;
    private final int textColor;

    public void send(CommandSender to, String label, Component text) {
        to.sendMessage(to instanceof Player ? line(label, text) : text);
    }

    public void broadcast(String label, Component text) {
        Component line = line(label, text);
        Bukkit.getOnlinePlayers().forEach(player -> player.sendMessage(line));
        Bukkit.getConsoleSender().sendMessage(text);
    }

    private Component line(String label, Component text) {
        Component glyph = Bukkit.getPluginManager().isPluginEnabled("Nexo")
                ? Component.text("<glyph:mysterria_chat_" + icon + ">", NamedTextColor.WHITE).shadowColor(ShadowColor.none()).appendSpace()
                : Component.empty();
        return Component.empty()
                .append(glyph)
                .append(Component.text(label, TextColor.color(labelColor)))
                .append(Component.text(" » ", TextColor.color(0x8B52B8)))
                .append(Component.empty().color(TextColor.color(textColor)).append(text));
    }
}
