package net.mysterria.stuff.domain.cosmetic.menu;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;

/** The drawn menu: a window title made of the pictures in mysterria-resources tools/cosmetics/wardrobe.py. */
class MenuArt {

    private static final Key FONT = Key.key("mysterria", "wardrobe");
    private static final TextColor TITLE = TextColor.color(0xE8D3A0);
    private static final char WINDOW = '\ue000';
    private static final char OPEN_TAB = '\ue001';
    private static final char TAKE_OFF = '\ue002';
    private static final char PREVIOUS = '\ue003';
    private static final char NEXT = '\ue004';
    private static final char WORN = '\ue010';
    private static final char BACK = '\ue100';
    private static final char FORWARD = '\ue110';
    private static final int WINDOW_WIDTH = 190;
    private static final int MARK_WIDTH = 20;
    private static final int WIDE_BUTTON = 56;
    /** From the title's place to the window's left edge, and to the left edge of a mark on the first column. */
    private static final int TO_WINDOW = -15;
    private static final int TO_FIRST_MARK = -2;
    private static final int SLOT = 18;

    private final StringBuilder pictures = new StringBuilder();

    MenuArt() {
        draw(WINDOW, WINDOW_WIDTH, TO_WINDOW);
    }

    void openTab(int column) {
        draw(OPEN_TAB, MARK_WIDTH, TO_FIRST_MARK + column * SLOT);
    }

    /** @param row 0 for the first row under the tabs */
    void worn(int row, int column) {
        draw((char) (WORN + row), MARK_WIDTH, TO_FIRST_MARK + column * SLOT);
    }

    /** Three columns wide. */
    void takeOff(int column) {
        draw(TAKE_OFF, WIDE_BUTTON, TO_FIRST_MARK + column * SLOT);
    }

    void previous(int column) {
        draw(PREVIOUS, MARK_WIDTH, TO_FIRST_MARK + column * SLOT);
    }

    void next(int column) {
        draw(NEXT, MARK_WIDTH, TO_FIRST_MARK + column * SLOT);
    }

    Component title(Component name) {
        return Component.text().append(Component.text(pictures.toString(), NamedTextColor.WHITE).font(FONT))
                .append(name.colorIfAbsent(TITLE)).decoration(TextDecoration.ITALIC, false).build();
    }

    private void draw(char picture, int width, int at) {
        move(at);
        pictures.append(picture);
        // the font leaves a pixel after every picture
        move(-at - width - 1);
    }

    private void move(int pixels) {
        char first = pixels < 0 ? BACK : FORWARD;
        for (int i = 0, left = Math.abs(pixels); left > 0; i++, left >>= 1) {
            if ((left & 1) == 1) {
                pictures.append((char) (first + i));
            }
        }
    }
}
