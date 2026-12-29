package net.mysterria.stuff.domain.chat.model;

import lombok.AccessLevel;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TranslatableComponent;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import net.mysterria.stuff.domain.chat.model.source.ChatTab;
import net.mysterria.stuff.domain.chat.service.ChatBytes;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

@Getter
@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
public class FeedLine {

    public static final String CLICKS = "mysterria_chat";
    public static final String TAB = "tab/";

    private static final char ARROW = '»';
    // MysterriaFactions puts its label only on the first of several lines and starts the others with this
    private static final String GOES_ON = "│";
    private static final Pattern ICON = Pattern.compile("^(?:<glyph:\\S+?>|[\\uA3AA-\\uA3AD])\\s*");
    private static final Pattern WARNING = Pattern.compile("^(?:<glyph:mysterria_chat_warning>|\\uA3AB)");
    private static final Pattern PLAYER_CHAT = Pattern.compile("^\\[(?:G|L?R|Discord.*?)] ");
    private static final Pattern PRIVATE_CHAT = Pattern.compile("^\\[(?:✉|Staff)]");
    // the group chats of CircleOfImagination and SacredOrder, then those of Lands: "Land | Mayor Vela » hello"
    private static final Pattern GROUP_CHAT = Pattern.compile("^(?:\\[(?:Church|Церква|Cohort|Когорта|Family|Родина|ORG|ОРГ)]|[^»]* \\| [^»]*»)");
    private static final Pattern VANILLA_NEWS = Pattern.compile("^(?:death\\.|chat\\.type\\.advancement\\.|multiplayer\\.player\\.).*");

    private final long order;
    private final ChatTab tab;
    private final boolean urgent;
    private final String label;
    private final String body;
    private final Component text;
    private final boolean goesOn;
    @Getter(AccessLevel.NONE)
    private List<byte[]> rows;
    @Getter(AccessLevel.NONE)
    private int rowsWidth;

    public static FeedLine read(long order, Component text, FeedLine before) {
        String line = PlainTextComponentSerializer.plainText().serialize(text);
        if (before != null && line.startsWith(GOES_ON)) {
            return new FeedLine(order, before.tab, before.urgent, before.label, line.substring(GOES_ON.length()).strip(), text, true);
        }
        String plain = ICON.matcher(line).replaceFirst("");
        int arrow = plain.indexOf(ARROW);
        String label = arrow < 0 ? "" : plain.substring(0, arrow).strip();
        boolean direct = PRIVATE_CHAT.matcher(plain).find();
        return new FeedLine(order, direct ? ChatTab.GROUPS : tab(text, plain, label), direct || WARNING.matcher(line).find(),
                label, plain.substring(arrow + 1).strip(), text, false);
    }

    public static ClickEvent<?> opens(ChatTab tab) {
        return ClickEvent.custom(Key.key(CLICKS, TAB + tab.id()));
    }

    private static ChatTab tab(Component text, String plain, String label) {
        if (PLAYER_CHAT.matcher(plain).find()) {
            return ChatTab.CHAT;
        }
        if (GROUP_CHAT.matcher(plain).find()) {
            return ChatTab.GROUPS;
        }
        if (text instanceof TranslatableComponent vanilla && VANILLA_NEWS.matcher(vanilla.key()).matches()) {
            return ChatTab.NEWS;
        }
        for (ChatTab tab : ChatTab.values()) {
            if (text.children().stream().anyMatch(part -> opens(tab).equals(part.clickEvent()))) {
                return tab;
            }
        }
        return ChatTab.labelled(label);
    }

    public List<byte[]> rows(int chatWidth) {
        if (rows == null || rowsWidth != chatWidth) {
            rows = ChatBytes.rows(withButton(), chatWidth);
            rowsWidth = chatWidth;
        }
        return rows;
    }

    public Component withButton() {
        if (goesOn || label.isEmpty()) {
            return text;
        }
        List<Component> parts = new ArrayList<>(text.children());
        for (int i = 0; i < parts.size(); i++) {
            Component part = parts.get(i);
            String plain = PlainTextComponentSerializer.plainText().serialize(part);
            int arrow = plain.indexOf(ARROW);
            if (arrow >= 0 && !plain.substring(arrow + 1).isBlank()) {
                break;
            }
            if (part.clickEvent() == null || part.clickEvent().equals(opens(tab))) {
                parts.set(i, part.clickEvent(opens(tab)).hoverEvent(Component.text("Show only " + tab.getTitle(), TextColor.color(0x9370BB))));
            }
            if (arrow >= 0) {
                break;
            }
        }
        return text.children(parts);
    }
}
