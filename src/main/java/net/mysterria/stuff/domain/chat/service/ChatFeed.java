package net.mysterria.stuff.domain.chat.service;

import io.netty.channel.ChannelDuplexHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelPromise;
import io.papermc.paper.adventure.PaperAdventure;
import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.dialog.PaperDialog;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import lombok.Getter;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.minecraft.network.protocol.common.ClientboundClearDialogPacket;
import net.minecraft.network.protocol.common.ClientboundShowDialogPacket;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.mysterria.stuff.domain.chat.menu.TabBar;
import net.mysterria.stuff.domain.chat.model.ChatSettings;
import net.mysterria.stuff.domain.chat.model.FeedLine;
import net.mysterria.stuff.domain.chat.model.source.ChatTab;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.Deque;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

// one player's chat; everything here runs on that player's network thread
@RequiredArgsConstructor
public class ChatFeed extends ChannelDuplexHandler {

    private static final int CLIENT_LINES = 100;
    private static final int EMPTY_ROWS_APART = 5;
    private static final Set<ChatTab> BUSY = EnumSet.of(ChatTab.ALL, ChatTab.CHAT, ChatTab.NEWS);
    private static final Dialog BLINK = Dialog.create(dialog -> dialog.empty()
            .base(DialogBase.builder(Component.empty()).build()).type(DialogType.notice()));
    private static final byte[] NEW_ROW = ChatBytes.of(Component.newline());
    private static final Component NOTHING_YET = Component.text("New lines of this tab show up here.", TextColor.color(0x9370BB));

    // Bedrock reads its tabs in a form (BedrockChat), so its chat only ever gets the lines as they come
    private final boolean bedrock;
    @Getter
    @NonNull
    private ChatSettings settings;
    private final Map<ChatTab, Deque<FeedLine>> lines = new EnumMap<>(ChatTab.class);
    private final Map<ChatTab, Integer> unread = new EnumMap<>(ChatTab.class);
    private ChannelHandlerContext context;
    private ChatTab open = ChatTab.ALL;
    private FeedLine last;
    private long order;
    private long openedAt;
    // the bar is drawn by the resource pack; without the pack its letters would be empty boxes
    private boolean pictures;
    // encoded once, and again only when a tab opens or a counter moves
    private byte[] bar;

    @Override
    public void handlerAdded(ChannelHandlerContext context) {
        this.context = context;
    }

    @Override
    public void write(ChannelHandlerContext context, Object packet, ChannelPromise promise) throws Exception {
        if (!(packet instanceof ClientboundSystemChatPacket chat) || chat.overlay()) {
            super.write(context, packet, promise);
            return;
        }
        FeedLine line = FeedLine.read(order++, PaperAdventure.asAdventure(chat.content()), last);
        last = line;
        Deque<FeedLine> kept = lines.computeIfAbsent(line.getTab(), tab -> new ArrayDeque<>());
        kept.addLast(line);
        if (kept.size() > CLIENT_LINES) {
            kept.removeFirst();
        }
        if (!shows(line)) {
            unread.merge(line.getTab(), 1, Integer::sum);
            bar = null;
            promise.setSuccess();
        } else {
            super.write(context, bedrock ? packet : ChatBytes.packet(rows(line)), promise);
        }
    }

    private boolean shows(FeedLine line) {
        return line.isUrgent() || holds(open, line);
    }

    private boolean holds(ChatTab tab, FeedLine line) {
        return tab == ChatTab.ALL ? !settings.getMuted().contains(line.getTab()) : line.getTab() == tab;
    }

    public void packLoaded() {
        if (!pictures) {
            pictures = true;
            open(open);
        }
    }

    public void open(ChatTab tab) {
        open = tab;
        openedAt = order;
        redraw();
    }

    // a player who scrolled up keeps that distance and would see only the blank lines; a dialog shown and cleared at once scrolls down
    public void openFromChat(ChatTab tab) {
        context.write(new ClientboundShowDialogPacket(PaperDialog.bukkitToMinecraftHolder(BLINK)));
        open(tab);
        context.writeAndFlush(ClientboundClearDialogPacket.INSTANCE);
    }

    public void spoke() {
        if (!BUSY.contains(open)) {
            open(ChatTab.ALL);
        }
    }

    public void choose(ChatSettings settings) {
        this.settings = settings;
        open(ChatTab.ALL);
    }

    public List<FeedLine> kept(ChatTab tab) {
        return kept(line -> holds(tab, line));
    }

    private List<FeedLine> kept(Predicate<FeedLine> which) {
        return lines.values().stream().flatMap(Collection::stream).filter(which)
                .sorted(Comparator.comparingLong(FeedLine::getOrder)).toList();
    }

    private void redraw() {
        if (bedrock) {
            return;
        }
        List<FeedLine> shown = kept(line -> holds(open, line) || line.isUrgent() && line.getOrder() >= openedAt);
        if (open == ChatTab.ALL) {
            unread.keySet().retainAll(settings.getMuted());
        } else {
            unread.remove(open);
        }
        List<FeedLine> latest = shown.subList(Math.max(0, shown.size() - CLIENT_LINES), shown.size());
        bar = null;
        List<byte[]> page = new ArrayList<>();
        byte[] picture = pictures && wide() ? ChatBytes.of(TabBar.picture(open)) : NEW_ROW;
        for (int row = latest.size(); row < CLIENT_LINES; row++) {
            if (picture != NEW_ROW && row % EMPTY_ROWS_APART == 0) {
                page.add(picture);
            }
            page.add(NEW_ROW);
        }
        for (FeedLine line : latest.isEmpty() ? List.of(FeedLine.read(order, NOTHING_YET, null)) : latest) {
            page.addAll(rows(line));
            page.add(NEW_ROW);
        }
        page.removeLast();
        context.writeAndFlush(ChatBytes.packet(page));
    }

    private boolean wide() {
        return settings.getWidth() == ChatSettings.FULL_WIDTH;
    }

    private List<byte[]> rows(FeedLine line) {
        if (!pictures) {
            return List.of(ChatBytes.of(line.withButton()));
        }
        if (bar == null) {
            bar = ChatBytes.of(wide() ? TabBar.wide(open, unread) : TabBar.narrow(open, unread));
        }
        List<byte[]> parts = new ArrayList<>();
        for (byte[] row : line.rows(settings.getWidth())) {
            if (!parts.isEmpty()) {
                parts.add(NEW_ROW);
            }
            parts.add(bar);
            parts.add(row);
        }
        return parts;
    }
}
