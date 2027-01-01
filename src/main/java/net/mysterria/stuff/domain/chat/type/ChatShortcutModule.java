package net.mysterria.stuff.domain.chat.type;

import org.bukkit.entity.Player;

public interface ChatShortcutModule extends AutoCloseable {

    void reload();

    /**
     * Whether this raw chat line ({@code !<alias> ...}) is one of the typed shortcuts, so a relay
     * such as DiscordSRV can leave it out of public channels.
     */
    boolean isShortcut(String rawMessage);

    /** Runs a shortcut of a channel that ZelChat itself carries. Returns false for anything else. */
    boolean runBeforeZelChat(Player player, String rawMessage);

    @Override
    void close();
}
