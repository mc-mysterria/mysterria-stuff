package net.mysterria.stuff.domain.chat.service;

import com.viaversion.viaversion.api.Via;
import io.netty.channel.Channel;
import io.papermc.paper.connection.PlayerGameConnection;
import io.papermc.paper.event.player.AsyncChatEvent;
import io.papermc.paper.event.player.PlayerCustomClickEvent;
import net.kyori.adventure.key.Key;
import net.minecraft.network.HandlerNames;
import net.mysterria.stuff.domain.chat.menu.BedrockChat;
import net.mysterria.stuff.domain.chat.menu.CaseNotes;
import net.mysterria.stuff.domain.chat.menu.ChatChoice;
import net.mysterria.stuff.domain.chat.menu.TabBar;
import net.mysterria.stuff.domain.chat.model.ChatSettings;
import net.mysterria.stuff.domain.chat.model.FeedLine;
import net.mysterria.stuff.domain.chat.model.source.ChatTab;
import net.mysterria.stuff.util.file.FileQueue;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.craftbukkit.entity.CraftPlayer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerResourcePackStatusEvent;
import org.bukkit.event.player.PlayerResourcePackStatusEvent.Status;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;

public class ChatTabs implements Listener {

    private static final String HANDLER = "mysterria_chat_tabs";
    // the oldest client whose text shader MysterriaHud adds the bar to (ChatBarListener there)
    private static final int OLDEST_WITH_BAR = 777;
    private static final long NO_PACK_TICKS = 100;

    private final JavaPlugin plugin;
    private final FileQueue files;
    private final File file;
    // only what differs from the default
    private final Map<UUID, ChatSettings> chosen = new ConcurrentHashMap<>();

    public ChatTabs(JavaPlugin plugin, FileQueue files) {
        this.plugin = plugin;
        this.files = files;
        file = new File(plugin.getDataFolder(), "chat/choices.yml");
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        for (String id : yaml.getKeys(false)) {
            Set<ChatTab> muted = EnumSet.noneOf(ChatTab.class);
            yaml.getStringList(id + ".muted").forEach(tab -> muted.add(ChatTab.valueOf(tab)));
            chosen.put(UUID.fromString(id), new ChatSettings(muted, yaml.getInt(id + ".width")));
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        // last before the encoder: Nexo and Transitions have already written their icons and player chat into the system lines this reads
        channel(player).pipeline().addAfter(HandlerNames.ENCODER, HANDLER,
                new ChatFeed(bedrock(player), chosen.getOrDefault(player.getUniqueId(), ChatSettings.DEFAULT)));
        packLoaded(player, player.getResourcePackStatus());
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            if (player.getResourcePackStatus() == null) {
                packLoaded(player, Status.DECLINED);
            }
        }, NO_PACK_TICKS);
    }

    @EventHandler
    public void onPack(PlayerResourcePackStatusEvent event) {
        packLoaded(event.getPlayer(), event.getStatus());
    }

    // NexoProxy answers for a pack the client already has from the lobby, which arrives here as declined or not at all
    private void packLoaded(Player player, Status status) {
        // Geyser answers "loaded" to every required pack
        if ((status == Status.SUCCESSFULLY_LOADED || status == Status.DECLINED) && !bedrock(player) && knowsShader(player)) {
            with(player, ChatFeed::packLoaded);
        }
    }

    // a linked account has a Java id and keeps the brand
    private static boolean bedrock(Player player) {
        return player.getUniqueId().getMostSignificantBits() == 0 || "Geyser".equals(player.getClientBrandName());
    }

    private static boolean knowsShader(Player player) {
        return !Bukkit.getPluginManager().isPluginEnabled("ViaVersion") || Via.getAPI().getPlayerVersion(player.getUniqueId()) >= OLDEST_WITH_BAR;
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onChat(AsyncChatEvent event) {
        with(event.getPlayer(), ChatFeed::spoke);
    }

    @EventHandler
    public void onClick(PlayerCustomClickEvent event) {
        Key key = event.getIdentifier();
        if (!key.namespace().equals(FeedLine.CLICKS) || !(event.getCommonConnection() instanceof PlayerGameConnection connection)) {
            return;
        }
        Player player = connection.getPlayer();
        if (key.equals(TabBar.SETTINGS)) {
            choose(player);
        } else if (key.equals(TabBar.NOTES)) {
            notes(player);
        } else if (key.equals(ChatChoice.SAVE) && event.getDialogResponseView() != null) {
            save(player, ChatChoice.read(event.getDialogResponseView()));
        } else {
            for (ChatTab tab : ChatTab.values()) {
                if (key.value().equals(FeedLine.TAB + tab.id())) {
                    with(player, feed -> feed.openFromChat(tab));
                }
            }
        }
    }

    public void menu(Player player) {
        if (bedrock(player)) {
            BedrockChat.tabs(player, tab -> open(player, tab), () -> choose(player));
        } else {
            open(player, ChatTab.ALL);
        }
    }

    public void open(Player player, ChatTab tab) {
        if (bedrock(player)) {
            show(player, feed -> feed.kept(tab), (reader, lines) -> BedrockChat.lines(reader, tab, lines, () -> menu(reader)));
        } else {
            with(player, feed -> feed.open(tab));
        }
    }

    public void choose(Player player) {
        if (bedrock(player)) {
            show(player, ChatFeed::getSettings, (reader, settings) -> BedrockChat.choose(reader, settings, answer -> save(reader, answer)));
        } else {
            show(player, feed -> ChatChoice.dialog(feed.getSettings()), Player::showDialog);
        }
    }

    public void notes(Player player) {
        if (bedrock(player)) {
            open(player, ChatTab.QUESTS);
        } else {
            show(player, feed -> CaseNotes.book(feed.kept(ChatTab.QUESTS)), Player::openBook);
        }
    }

    private void save(Player player, ChatSettings settings) {
        with(player, feed -> feed.choose(settings));
        if (settings.equals(ChatSettings.DEFAULT)) {
            chosen.remove(player.getUniqueId());
        } else {
            chosen.put(player.getUniqueId(), settings);
        }
        YamlConfiguration yaml = new YamlConfiguration();
        chosen.forEach((id, choice) -> {
            yaml.set(id + ".muted", choice.getMuted().stream().map(ChatTab::name).toList());
            yaml.set(id + ".width", choice.getWidth());
        });
        files.save(file, yaml);
    }

    private void with(Player player, Consumer<ChatFeed> action) {
        Channel channel = channel(player);
        channel.eventLoop().execute(() -> {
            if (channel.pipeline().get(HANDLER) instanceof ChatFeed feed) {
                action.accept(feed);
            }
        });
    }

    private <T> void show(Player player, Function<ChatFeed, T> read, BiConsumer<Player, T> window) {
        with(player, feed -> {
            T state = read.apply(feed);
            plugin.getServer().getScheduler().runTask(plugin, () -> window.accept(player, state));
        });
    }

    private static Channel channel(Player player) {
        return ((CraftPlayer) player).getHandle().connection.connection.channel;
    }
}
