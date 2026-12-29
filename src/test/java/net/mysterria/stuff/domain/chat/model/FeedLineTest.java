package net.mysterria.stuff.domain.chat.model;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.mysterria.stuff.domain.chat.model.source.ChatTab;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FeedLineTest {

    @Test
    void sortsLinesAsThePluginsSendThem() {
        assertEquals(ChatTab.CHAT, tab("[G] Vela » anyone for the raid?"));
        assertEquals(ChatTab.CHAT, tab("[Discord | Leader] Vela » hello"));
        assertEquals(ChatTab.NEWS, tab("<glyph:mysterria_chat_info> Players » Vela left Mysterria"));
        assertEquals(ChatTab.QUESTS, tab("\uA3AA Lesson » Bring three candles"));
        assertEquals(ChatTab.SYSTEM, tab("<glyph:mysterria_chat_warning> Zone » Other players can attack you here"));
        assertEquals(ChatTab.SYSTEM, tab("a line without a label"));
        assertEquals(ChatTab.GROUPS, tab("[Church] Vela » the service starts"));
        assertEquals(ChatTab.GROUPS, tab("Land | Mayor Vela » who took the iron"));
        assertEquals(ChatTab.SYSTEM, tab("Shop » 3 iron | 2 coins"));
        assertEquals(ChatTab.NEWS, read(Component.translatable("death.attack.drown", Component.text("Vela"))).getTab());
    }

    @Test
    void privateMessagesAndWarningsAreUrgent() {
        assertTrue(read(Component.text("[✉] Vela → you » come here")).isUrgent());
        assertTrue(read(Component.text("\uA3AB Zone » Other players can attack you here")).isUrgent());
        assertFalse(read(Component.text("[G] Vela » \uA3AB fake warning")).isUrgent());
    }

    @Test
    void aSpeakerIsSortedByTheMarkerOnTheName() {
        FeedLine line = read(Component.textOfChildren(Component.text("Tobias").clickEvent(FeedLine.opens(ChatTab.QUESTS)),
                Component.text(" » "), Component.text("Everybody » gets ink on them")));
        assertEquals(ChatTab.QUESTS, line.getTab());
        assertEquals("Tobias", line.getLabel());
        assertEquals("Everybody » gets ink on them", line.getBody());
    }

    @Test
    void aLineWithoutALabelGoesWithTheOneBefore() {
        FeedLine line = FeedLine.read(1, Component.text("│  Bring them to me"), read(Component.text("Lesson » Find three candles")));
        assertEquals(ChatTab.QUESTS, line.getTab());
        assertEquals("Bring them to me", line.getBody());
        assertNull(line.withButton().clickEvent());
    }

    @Test
    void onlyTheLabelBecomesAButton() {
        ClickEvent<?> whisper = ClickEvent.suggestCommand("/msg Vela ");
        Component line = read(Component.textOfChildren(Component.text("[G]"), Component.text(" Vela").clickEvent(whisper),
                Component.text(" » "), Component.text("hello"))).withButton();
        assertEquals(FeedLine.opens(ChatTab.CHAT), line.children().get(0).clickEvent());
        assertEquals(whisper, line.children().get(1).clickEvent());
        assertNull(line.children().get(3).clickEvent());
    }

    private static ChatTab tab(String line) {
        return read(Component.text(line)).getTab();
    }

    private static FeedLine read(Component line) {
        return FeedLine.read(0, line, null);
    }
}
