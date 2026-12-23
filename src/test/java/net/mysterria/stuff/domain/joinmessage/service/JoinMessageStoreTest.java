package net.mysterria.stuff.domain.joinmessage.service;

import net.mysterria.stuff.domain.joinmessage.model.MessagePair;
import net.mysterria.stuff.domain.joinmessage.model.source.SetResult;
import net.mysterria.stuff.util.file.FileQueue;
import org.bukkit.Bukkit;
import org.bukkit.Server;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitScheduler;
import org.junit.jupiter.api.AfterEach;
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
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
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

    private static final BlockingQueue<Runnable> MAIN_THREAD = new LinkedBlockingQueue<>();

    @TempDir
    Path dataFolder;
    private Path file;
    private FileQueue files;

    @BeforeAll
    static void silentServer() throws ReflectiveOperationException {
        ConsoleCommandSender console = fake(ConsoleCommandSender.class, (proxy, method, args) -> null);
        BukkitScheduler scheduler = fake(BukkitScheduler.class, (proxy, method, args) -> (Executor) MAIN_THREAD::add);
        // Bukkit.setServer looks up build information that only a real server has
        Field server = Bukkit.class.getDeclaredField("server");
        server.setAccessible(true);
        server.set(null, fake(Server.class, (proxy, method, args) -> method.getName().equals("getScheduler") ? scheduler : console));
    }

    @BeforeEach
    void oldStore() throws IOException {
        file = dataFolder.resolve("messages/join-quit-messages.yml");
        Files.createDirectories(file.getParent());
        Files.writeString(file, OLD_FORMAT);
        MAIN_THREAD.clear();
    }

    @AfterEach
    void stop() {
        files.close();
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
        assertTrue(answer(open().replaceMessages(player(ALICE, "Alice", 0), THREE, "bell", false)));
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
        assertTrue(answer(open().replaceMessages(alice, THREE, null, true)));
        long next = open().resolveEntry(alice).nextFreeChange();
        assertTrue(next > System.currentTimeMillis());

        assertTrue(answer(open().replaceMessages(alice, THREE.subList(0, 1), null, false)));
        assertEquals(next, open().resolveEntry(alice).nextFreeChange());

        JoinMessageStore store = open();
        assertTrue(answer(store.resetFreeChange(store.resolveEntry(alice))));
        assertEquals(0, open().resolveEntry(alice).nextFreeChange());
    }

    @Test
    void failedWriteKeepsTheOldMessagesAndTheFreeChange() {
        JoinMessageStore store = open();
        Player alice = player(ALICE, "Alice", 0);
        assertTrue(blocked().mkdir());

        assertFalse(answer(store.replaceMessages(alice, THREE, "bell", true)));
        assertEquals("&aAlice arrives", store.resolveJoinMessage(alice));
        assertNull(store.joinSoundOf(alice));
        assertEquals(0, store.resolveEntry(alice).nextFreeChange());
    }

    @Test
    void failedFirstMessagesLeaveNoEntry() {
        JoinMessageStore store = open();
        Player bob = player(UUID.randomUUID(), "Bob", 0);
        assertTrue(blocked().mkdir());

        assertFalse(answer(store.replaceMessages(bob, THREE, "bell", false)));
        assertNull(store.resolveEntry(bob));
    }

    @Test
    void failedWriteKeepsWhatAnAdminSetMeanwhile() {
        JoinMessageStore store = open();
        Player alice = player(ALICE, "Alice", 0);
        assertTrue(blocked().mkdir());

        CompletableFuture<Boolean> change = store.replaceMessages(alice, THREE, "bell", true);
        CompletableFuture<SetResult> admin = store.setPlayerMessages(alice, "%player% by admin", null);
        assertFalse(answer(change));
        assertEquals(SetResult.WRITE_ERROR, answer(admin));
        assertEquals("Alice by admin", store.resolveJoinMessage(alice));
        assertEquals(0, store.resolveEntry(alice).nextFreeChange());
    }

    @Test
    void twoFailedWritesGoBackToTheStoredMessages() {
        JoinMessageStore store = open();
        Player alice = player(ALICE, "Alice", 0);
        assertTrue(blocked().mkdir());

        CompletableFuture<Boolean> free = store.replaceMessages(alice, THREE, "bell", true);
        CompletableFuture<Boolean> paid = store.replaceMessages(alice, THREE.subList(1, 2), null, false);
        assertFalse(answer(free));
        assertEquals("Alice in 1", store.resolveJoinMessage(alice));
        assertEquals(0, store.resolveEntry(alice).nextFreeChange());
        assertFalse(answer(paid));
        assertEquals("&aAlice arrives", store.resolveJoinMessage(alice));
        assertEquals(0, store.resolveEntry(alice).nextFreeChange());
    }

    @Test
    void failedChangeDoesNotReachTheFileWithALaterSave() throws InterruptedException {
        JoinMessageStore store = open();
        Player alice = player(ALICE, "Alice", 0);
        assertTrue(blocked().mkdir());

        CompletableFuture<Boolean> change = store.replaceMessages(alice, THREE, "bell", true);
        Runnable failed = MAIN_THREAD.poll(10, TimeUnit.SECONDS);
        assertTrue(blocked().delete());
        assertTrue(answer(store.setDefaultJoinMessage("%player% is here")));
        failed.run();
        assertFalse(change.join());

        store = open();
        assertEquals("&aAlice arrives", store.resolveJoinMessage(alice));
        assertEquals(0, store.resolveEntry(alice).nextFreeChange());
        assertEquals("{player} is here", store.getDefaultJoinMessage());
    }

    @Test
    void reloadKeepsAChangeMadeWhileItReads() {
        JoinMessageStore store = open();
        Player alice = player(ALICE, "Alice", 0);
        CompletableFuture<Void> reload = store.reload();
        CompletableFuture<Boolean> change = store.replaceMessages(alice, THREE, "bell", true);
        answer(reload);
        assertTrue(answer(change));
        assertEquals("Alice in 0", store.resolveJoinMessage(alice));
        assertEquals("bell", store.joinSoundOf(alice));
    }

    private File blocked() {
        return new File(file.getParent().toFile(), file.getFileName() + ".tmp");
    }

    private JoinMessageStore open() {
        if (files != null) {
            files.close();
        }
        files = new FileQueue();
        return new JoinMessageStore(fake(Plugin.class, (proxy, method, args) -> dataFolder.toFile()), files);
    }

    /** Runs what the store hands to the main thread until the answer is there. */
    private static <T> T answer(CompletableFuture<T> change) {
        while (!change.isDone()) {
            try {
                Runnable task = MAIN_THREAD.poll(10, TimeUnit.SECONDS);
                assertNotNull(task, "no answer on the main thread");
                task.run();
            } catch (InterruptedException e) {
                throw new IllegalStateException(e);
            }
        }
        return change.join();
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
