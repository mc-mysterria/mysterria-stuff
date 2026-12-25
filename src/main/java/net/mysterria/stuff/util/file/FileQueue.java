package net.mysterria.stuff.util.file;

import net.mysterria.stuff.util.log.PrettyLogger;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/** Writes data files one after another, off the main thread. */
public class FileQueue {

    private final ExecutorService thread = Executors.newSingleThreadExecutor(task -> new Thread(task, "MysterriaStuff files"));

    /**
     * @param yaml must not change any more
     * @return whether the file was written
     */
    public CompletableFuture<Boolean> save(File file, YamlConfiguration yaml) {
        return CompletableFuture.supplyAsync(() -> write(file.toPath(), yaml), thread);
    }

    /** Adds a line to a log. */
    public void append(File file, String line) {
        thread.execute(() -> {
            try {
                Files.createDirectories(file.toPath().getParent());
                Files.writeString(file.toPath(), line + "\n", StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            } catch (IOException e) {
                PrettyLogger.error("Could not write to " + file.getName() + ": " + e.getMessage());
            }
        });
    }

    /** Reads a file after the writes queued so far. */
    public CompletableFuture<YamlConfiguration> load(File file) {
        return CompletableFuture.supplyAsync(() -> YamlConfiguration.loadConfiguration(file), thread);
    }

    public void close() {
        thread.shutdown();
        try {
            if (!thread.awaitTermination(30, TimeUnit.SECONDS)) {
                PrettyLogger.error("Some data files were not saved in time");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static boolean write(Path file, YamlConfiguration yaml) {
        Path temp = file.resolveSibling(file.getFileName() + ".tmp");
        try {
            Files.createDirectories(file.getParent());
            yaml.save(temp.toFile());
            if (Files.exists(file)) {
                Files.copy(file, file.resolveSibling(file.getFileName() + ".bak"), StandardCopyOption.REPLACE_EXISTING);
            }
            try {
                Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
            }
            return true;
        } catch (IOException | RuntimeException e) {
            PrettyLogger.error("Could not save " + file.getFileName() + ": " + e.getMessage());
            return false;
        }
    }
}
