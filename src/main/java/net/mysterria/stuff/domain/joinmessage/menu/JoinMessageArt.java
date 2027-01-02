package net.mysterria.stuff.domain.joinmessage.menu;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.ShadowColor;
import net.kyori.adventure.text.format.TextColor;

import java.util.List;

// the font, its pictures and the order of the symbols come from tools/gui/joinmessage.py
public class JoinMessageArt {

    public static final int FOOT_WIDTH = 6;
    private static final Key FONT = Key.key("mysterria", "joinmessage");
    private static final TextColor TITLE = TextColor.color(0xF4EEDA);
    private static final List<String> SYMBOLS = List.of("bell", "echo", "chimes", "amethyst", "raven", "bats", "thunder", "horn",
            "note", "quill", "plus", "check", "eye", "none", "back");
    private static final char FIRST_SYMBOL = '\ue010';
    private static final String TO_LEFT = "\ue100";
    private static final String JOIN_HALVES = "\ue101";
    private static final String BACK_TO_LEFT = "\ue102";
    private static final String TO_MIDDLE = "\ue103";
    private static final String WIDE_SPACE = "\ue104";

    // the client measures the text's height at the width of its widest line, the wide space keeps that wider than the board's halves
    public static Component board(String title) {
        return Component.text()
                .append(glyphs(TO_LEFT + halves('\ue000') + BACK_TO_LEFT + halves('\ue002') + BACK_TO_LEFT + halves('\ue004') + TO_MIDDLE))
                .appendNewline().append(Component.text(title, TITLE))
                .appendNewline().append(glyphs(WIDE_SPACE))
                .appendNewline().appendNewline().build();
    }

    public static Component foot() {
        return glyphs(TO_LEFT + halves('\ue006') + TO_MIDDLE);
    }

    public static Component symbol(String name) {
        int index = SYMBOLS.indexOf(name);
        return glyphs(String.valueOf((char) (FIRST_SYMBOL + (index < 0 ? SYMBOLS.indexOf("note") : index))));
    }

    private static String halves(char left) {
        return left + JOIN_HALVES + (char) (left + 1);
    }

    private static Component glyphs(String text) {
        return Component.text(text, NamedTextColor.WHITE).font(FONT).shadowColor(ShadowColor.none());
    }
}
