package net.mysterria.stuff.domain.chat.menu;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.ShadowColor;
import net.kyori.adventure.text.format.TextColor;
import net.mysterria.stuff.domain.chat.model.FeedLine;
import net.mysterria.stuff.domain.chat.model.source.ChatTab;

import java.util.Map;

// the font and its pictures come from MysterriaHud (tools/chat_tabs.py there); every row of chat carries this bar, and the pack's text shader shows the lowest one
public class TabBar {

    public static final Key SETTINGS = Key.key(FeedLine.CLICKS, "settings");
    public static final Key NOTES = Key.key(FeedLine.CLICKS, "notes");

    private static final ClickEvent<?> NOTHING = ClickEvent.custom(Key.key(FeedLine.CLICKS, "nothing"));
    private static final Key FONT = Key.key("mysterria_hud", "chat_tabs");
    private static final TextColor HINT = TextColor.color(0x9370BB);
    private static final TextColor PICTURE = part(1);
    private static final TextColor PICTURE_END = part(2);
    private static final TextColor WIDE = part(3);
    private static final TextColor NARROW_TOP = part(4);
    private static final TextColor NARROW_BOTTOM = part(5);
    private static final int WIDE_LEFT = -4;
    private static final int WIDE_RIGHT = 314;
    private static final int PICTURE_ROWS = 10;
    private static final int NARROW_LEFT = -2;
    private static final int NARROW_WIDTH = 147;
    private static final int NARROW_COLUMNS = 3;
    private static final int NARROW = 0x100;

    public static Component wide(ChatTab open, Map<ChatTab, Integer> unread) {
        TextComponent.Builder tabs = Component.text().content(shift(WIDE_LEFT)).color(WIDE);
        for (ChatTab tab : ChatTab.values()) {
            tabs.append(tab(tab, 0, 0x40, open, unread));
        }
        return Component.textOfChildren(picture(open),
                // lies over the bar of the row above, which is not drawn there but would still take clicks
                Component.text(shift(WIDE_LEFT) + glyph(0) + shift(-1) + glyph(1) + shift(-320)).clickEvent(NOTHING).hoverEvent(Component.empty()),
                tabs.append(gear(0), book(0)).build(),
                Component.text(shift(-WIDE_RIGHT))).font(FONT).shadowColor(ShadowColor.none());
    }

    public static Component narrow(ChatTab open, Map<ChatTab, Integer> unread) {
        TextComponent.Builder top = Component.text().content(shift(NARROW_LEFT)).color(NARROW_TOP);
        TextComponent.Builder bottom = Component.text().content(shift(-NARROW_WIDTH)).color(NARROW_BOTTOM);
        for (ChatTab tab : ChatTab.values()) {
            boolean upper = tab.ordinal() < NARROW_COLUMNS;
            (upper ? top : bottom).append(tab(tab, NARROW, upper ? 0x40 : 0x50, open, unread));
        }
        return Component.textOfChildren(
                Component.text(shift(NARROW_LEFT) + glyph(NARROW) + shift(-1 - NARROW_WIDTH - NARROW_LEFT)).clickEvent(NOTHING).hoverEvent(Component.empty()),
                top.append(gear(NARROW)).build(), bottom.append(book(NARROW)).build(),
                Component.text(shift(-NARROW_WIDTH - NARROW_LEFT))).font(FONT).shadowColor(ShadowColor.none());
    }

    // hangs 11 to 20 rows below its own row, which the client draws only while the chat is open
    public static Component picture(ChatTab open) {
        StringBuilder pictures = new StringBuilder();
        StringBuilder ends = new StringBuilder();
        for (int row = 0; row < PICTURE_ROWS; row++) {
            int first = 0x1000 + row * 0x10;
            pictures.append(shift(WIDE_LEFT)).append(glyph(first + open.ordinal())).append(shift(-1))
                    .append(glyph(first + 8 + open.ordinal())).append(shift(-1 - WIDE_RIGHT));
            ends.append(shift(WIDE_RIGHT)).append(glyph(first + 0xF)).append(shift(-WIDE_RIGHT - 6));
        }
        return Component.text(pictures.toString(), PICTURE).append(Component.text(ends.toString(), PICTURE_END))
                .font(FONT).shadowColor(ShadowColor.none());
    }

    private static Component gear(int layout) {
        return Component.text(glyph(layout + 0x30) + shift(-1)).clickEvent(ClickEvent.custom(SETTINGS)).hoverEvent(Component.text("Choose what All shows", HINT));
    }

    private static Component book(int layout) {
        return Component.text(glyph(layout + 0x31) + shift(-1)).clickEvent(ClickEvent.custom(NOTES)).hoverEvent(Component.text("Quest notes", HINT));
    }

    private static Component tab(ChatTab tab, int layout, int digitZero, ChatTab open, Map<ChatTab, Integer> unread) {
        int waiting = tab == open ? 0 : unread.getOrDefault(tab, 0);
        StringBuilder text = new StringBuilder(glyph(layout + 0x10 + tab.ordinal() * 3 + (tab == open ? 1 : waiting > 0 ? 2 : 0))).append(shift(-1));
        if (waiting > 0) {
            String digits = String.valueOf(Math.min(waiting, 99));
            text.append(shift(-4 * digits.length() - 1));
            digits.chars().forEach(digit -> text.append(glyph(layout + digitZero + digit - '0')));
            text.append(shift(1));
        }
        return Component.text(text.toString()).clickEvent(FeedLine.opens(tab));
    }

    private static String glyph(int number) {
        return String.valueOf((char) (0xE000 + number));
    }

    private static String shift(int pixels) {
        StringBuilder text = new StringBuilder();
        for (int bit = 0; bit < 9; bit++) {
            if ((Math.abs(pixels) >> bit & 1) == 1) {
                text.append(glyph((pixels < 0 ? 0x1800 : 0x1810) + bit));
            }
        }
        return text.toString();
    }

    // colours the text shader knows the parts of the bar by
    private static TextColor part(int number) {
        return TextColor.color(77, 84, number);
    }
}
