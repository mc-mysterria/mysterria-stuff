package net.mysterria.stuff.domain.joinmessage.service;

import net.mysterria.stuff.domain.joinmessage.model.MessagePair;
import org.bukkit.Bukkit;
import org.bukkit.Server;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JoinMessageStoreTest {

    private static final UUID ALICE = UUID.fromString("11111111-2222-3333-4444-555555555555");
    private static final List<MessagePair> THREE = List.of(
            new MessagePair("%player% in 0", "%player% out 0"),
            new MessagePair("%player% in 1", "%player% out 1"),
            new MessagePair("%player% in 2", "%player% out 2"));
    private static final String OLD_FORMAT = """
            default:
              join: '{player} joined'
              quit: '{player} left'
            first-join: 'Welcome {player}'
            players:
              11111111-2222-3333-4444-555555555555:
                name: Alice
                join: '&a{player} arrives'
                quit: '&c{player} departs'
            pending:
            - name: .Bedrock
              join: '{player} rides in'
            """;

    @TempDir
    Path dataFolder;
    private Path file;

    @BeforeAll
    static void silentConsole() throws ReflectiveOperationException {
        ConsoleCommandSender console = fake(ConsoleCommandSender.class, (proxy, method, args) -> null);
        // Bukkit.setServer looks up build information that only a real server has
        Field server = Bukkit.class.getDeclaredField("server");
        server.setAccessible(true);
        server.set(null, fake(Server.class, (proxy, method, args) -> console));
    }

    @BeforeEach
    void oldStore() throws IOException {
        file = dataFolder.resolve("messages/join-quit-messages.yml");
        Files.createDirectories(file.getParent());
        Files.writeString(file, OLD_FORMAT);
    }

    @Test
    void oldFormatKeepsShowingAfterLoadAndSave() {
        JoinMessageStore store = open();
        for (int round = 0; round < 2; round++) {
            assertEquals("&aAlice arrives", store.resolveJoinMessage(player(ALICE, "Alice", round)));
            assertEquals("&cAlice departs", store.resolveQuitMessage(player(ALICE, "Alice", round + 1)));
            assertEquals("Bob joined", store.resolveJoinMessage(player(UUID.randomUUID(), "Bob", 0)));
            assertEquals("Welcome Bob", store.firstJoinMessageFor(player(UUID.randomUUID(), "Bob", 0)));
            Player bedrock = player(new UUID(0, 7), ".Bedrock", 4);
            assertEquals(".Bedrock rides in", store.resolveJoinMessage(bedrock));
            assertEquals(".Bedrock left", store.resolveQuitMessage(bedrock));
            store = open();
        }
    }

    @Test
    void pairsRotateAndTheQuitMessageMatchesTheJoinMessage() {
        assertTrue(open().replaceMessages(player(ALICE, "Alice", 0), THREE, "bell", false));
        for (int visits = 0; visits < 7; visits++) {
            JoinMessageStore store = open();
            assertEquals("Alice in " + visits % 3, store.resolveJoinMessage(player(ALICE, "Alice", visits)));
            assertEquals("Alice out " + visits % 3, store.resolveQuitMessage(player(ALICE, "Alice", visits + 1)));
            assertEquals("bell", store.joinSoundOf(player(ALICE, "Alice", visits)));
        }
    }

    @Test
    void freeChangeDateSurvivesSaveLoadAndTokenChanges() {
        Player alice = player(ALICE, "Alice", 0);
        assertTrue(open().replaceMessages(alice, THREE, null, true));
        long next = open().resolveEntry(alice).nextFreeChange();
        assertTrue(next > System.currentTimeMillis());

        assertTrue(open().replaceMessages(alice, THREE.subList(0, 1), null, false));
        assertEquals(next, open().resolveEntry(alice).nextFreeChange());

        JoinMessageStore store = open();
        assertTrue(store.resetFreeChange(store.resolveEntry(alice)));
        assertEquals(0, open().resolveEntry(alice).nextFreeChange());
    }

    @Test
    void failedWriteKeepsTheOldMessagesAndTheFreeChange() {
        JoinMessageStore store = open();
        Player alice = player(ALICE, "Alice", 0);
        File blocked = new File(file.getParent().toFile(), file.getFileName() + ".tmp");
        assertTrue(blocked.mkdir());

        assertFalse(store.replaceMessages(alice, THREE, "bell", true));
        assertEquals("&aAlice arrives", store.resolveJoinMessage(alice));
        assertNull(store.joinSoundOf(alice));
        assertEquals(0, store.resolveEntry(alice).nextFreeChange());
    }

    private JoinMessageStore open() {
        return new JoinMessageStore(dataFolder.toFile());
    }

    private static Player player(UUID uuid, String name, int visits) {
        return fake(Player.class, (proxy, method, args) -> switch (method.getName()) {
            case "getUniqueId" -> uuid;
            case "getName" -> name;
            case "getStatistic" -> visits;
            default -> throw new UnsupportedOperationException(method.getName());
        });
    }

    private static <T> T fake(Class<T> type, InvocationHandler handler) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, handler));
    }
}
