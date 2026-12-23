package dev.nwx.selfdestruct;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryNotEmptyException;
import java.nio.file.DirectoryStream;
import java.nio.file.FileSystemException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Stream;

/**
 * Wykonawca planu. Domyslnie dry-run (zero zapisow). Przy realnym usuwaniu
 * przerywa natychmiast przy pierwszym bledzie - zadnego "lecimy dalej".
 *
 * Blokada pliku (Windows): wlasny jar moda jest trzymany otwarty przez Fabric.
 * Przed usunieciem zwalniamy zipfs i URLClassLoader (JarLockRelease), a jesli
 * plik nadal jest zablokowany - usuniecie jest odkladane do konca zycia JVM
 * i odnotowane jako "deferred", zeby verifier nie zglosil falszywego
 * left-overa.
 */
public final class Cleaner {

    private static final AtomicBoolean EXIT_STRIP_REGISTERED = new AtomicBoolean(false);
    private static final Set<Path> EXIT_DELETES = ConcurrentHashMap.newKeySet();

    public record Result(boolean success, boolean dryRun, List<String> lines,
                         String failedPath, String error, Set<Path> deferred) {

        public Result withError(String path, String message) {
            return new Result(false, dryRun, lines, path, message, deferred);
        }
    }

    private Cleaner() {
    }

    public static Result execute(List<DestructStep> steps, boolean dryRun, Path runDirectory) {
        List<String> lines = new ArrayList<>();
        Set<Path> deferred = new HashSet<>();
        preloadAfterDelete();

        for (DestructStep step : steps) {
            if (!TargetRegistry.isAllowed(step.path(), runDirectory)) {
                return new Result(false, dryRun, lines, step.path().toString(), "path outside allowlist", deferred);
            }

            if (dryRun) {
                lines.add("[dry-run] " + describe(step));
                continue;
            }

            try {
                switch (step.action()) {
                    case DELETE_FILE -> deleteFile(step.path(), runDirectory, lines, deferred);
                    case STRIP_LOG_LINES -> stripLog(step.path(), lines, deferred);
                    case PRUNE_EMPTY_DIRS -> pruneEmptyDirs(step.path(), lines);
                }
            } catch (Exception e) {
                String message = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
                return new Result(false, dryRun, lines, step.path().toString(), message, deferred);
            }
        }

        return new Result(true, dryRun, lines, null, null, deferred);
    }

    private static void deleteFile(Path path, Path runDirectory, List<String> lines,
                                   Set<Path> deferred) throws IOException {
        if (!Files.exists(path)) {
            lines.add("missing, skipped " + path);
            return;
        }

        try {
            Files.delete(path);
            lines.add("deleted " + path);
        } catch (NoSuchFileException e) {
            lines.add("missing, skipped " + path);
        } catch (DirectoryNotEmptyException e) {
            throw e;
        } catch (FileSystemException e) {
            if (!Files.isRegularFile(path)) {
                throw e;
            }

            // Windows: otwarty plik (zwlaszcza wlasny jar moda) daje
            // FileSystemException/AccessDeniedException zamiast usuniecia.
            if (isOwnJar(path, runDirectory)) {
                JarLockRelease.release(path, true);
                try {
                    Files.delete(path);
                    lines.add("deleted (unlocked) " + path);
                    return;
                } catch (NoSuchFileException ignored) {
                    lines.add("missing, skipped " + path);
                    return;
                } catch (DirectoryNotEmptyException locked) {
                    throw locked;
                } catch (FileSystemException stillLocked) {
                    // ponizej: odlozenie do konca procesu
                }
            }

            scheduleExitDelete(path);
            deferred.add(path.normalize());
            lines.add("locked, scheduled for exit " + path);
        }
    }

    private static boolean isOwnJar(Path path, Path runDirectory) {
        Path modsDirectory = runDirectory.toAbsolutePath().normalize().resolve("mods");
        Path normalized = path.toAbsolutePath().normalize();
        if (normalized.getParent() == null || !normalized.getParent().equals(modsDirectory)) {
            return false;
        }
        String name = normalized.getFileName().toString().toLowerCase(Locale.ROOT);
        return name.startsWith("nwx") && name.endsWith(".jar");
    }

    private static void preloadAfterDelete() {
        ClassLoader loader = Cleaner.class.getClassLoader();
        if (loader == null) {
            return;
        }
        // Po usunieciu jara nie da sie juz doladowac klas z nwx - te musza byc
        // zaladowane zanim zniknie plik.
        String[] names = {
                "dev.nwx.selfdestruct.Verifier",
                "dev.nwx.selfdestruct.TargetRegistry",
                "dev.nwx.selfdestruct.JarLockRelease",
                "dev.nwx.selfdestruct.Cleaner$Result",
                "dev.nwx.selfdestruct.DestructStep",
                "dev.nwx.selfdestruct.DestructStep$Action",
                "dev.nwx.selfdestruct.DestructController",
                "dev.nwx.features.cmd.Command",
                "dev.nwx.core.manager.client.CommandManager"
        };
        for (String name : names) {
            try {
                // Inicjalizacja juz teraz - po usunieciu jara nie moze juz
                // dojsc do zaladowania ani zainicjowania zadnej z tych klas.
                Class.forName(name, true, loader);
            } catch (Throwable ignored) {
            }
        }
    }

    private static void stripLog(Path log, List<String> lines, Set<Path> deferred) throws IOException {
        if (!Files.isRegularFile(log)) {
            lines.add("missing, skipped " + log);
            return;
        }
        if (TargetRegistry.isLogTooLarge(log)) {
            lines.add("log too large, skipped " + log);
            return;
        }

        // Zamykamy Log4j zanim przepiszemy plik - inaczej appender trzyma
        // wlasny wskaznik i po truncate dopisalby zera w starym miejscu.
        stopLogging();

        List<String> kept = new ArrayList<>();
        int removed = 0;
        for (String line : Files.readAllLines(log, StandardCharsets.UTF_8)) {
            if (TargetRegistry.isOwnLogLine(line)) {
                removed++;
            } else {
                kept.add(line);
            }
        }

        if (removed == 0) {
            lines.add("no own lines in " + log);
            return;
        }

        try {
            writeLines(log, kept);
            lines.add("filtered " + removed + " line(s) from " + log);
        } catch (FileSystemException e) {
            scheduleExitStrip(log);
            deferred.add(log.normalize());
            lines.add("log locked, deferred " + removed + " line(s) " + log);
        }
    }

    private static void writeLines(Path file, List<String> kept) throws IOException {
        String content = kept.isEmpty() ? "" : String.join("\n", kept) + "\n";
        Files.write(file, content.getBytes(StandardCharsets.UTF_8),
                StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE);
    }

    private static void stopLogging() {
        try {
            org.apache.logging.log4j.LogManager.shutdown();
        } catch (Throwable ignored) {
        }
    }

    private static void pruneEmptyDirs(Path root, List<String> lines) throws IOException {
        if (!Files.isDirectory(root)) {
            return;
        }

        List<Path> directories = new ArrayList<>();
        try (Stream<Path> walk = Files.walk(root)) {
            walk.filter(Files::isDirectory).forEach(directories::add);
        }
        directories.sort(Comparator.reverseOrder());

        int removed = 0;
        for (Path directory : directories) {
            try (DirectoryStream<Path> stream = Files.newDirectoryStream(directory)) {
                if (!stream.iterator().hasNext()) {
                    Files.deleteIfExists(directory);
                    removed++;
                }
            } catch (IOException ignored) {
                // katalog niepusty albo chwilowo zajety - zostawiamy
            }
        }
        lines.add("pruned " + removed + " empty dir(s) under " + root);
    }

    private static void scheduleExitDelete(Path path) {
        if (!EXIT_DELETES.add(path)) {
            return;
        }
        try {
            Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                try {
                    Thread.sleep(1000L);
                } catch (InterruptedException ignored) {
                    Thread.currentThread().interrupt();
                }
                try {
                    if (!Files.exists(path)) {
                        return;
                    }
                    try {
                        Files.deleteIfExists(path);
                    } catch (FileSystemException locked) {
                        JarLockRelease.release(path, false);
                        Files.deleteIfExists(path);
                    }
                } catch (Throwable ignored) {
                }
            }));
        } catch (Throwable ignored) {
        }
    }

    private static void scheduleExitStrip(Path log) {
        if (!EXIT_STRIP_REGISTERED.compareAndSet(false, true)) {
            return;
        }
        try {
            Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                try {
                    Thread.sleep(750L);
                } catch (InterruptedException ignored) {
                    Thread.currentThread().interrupt();
                }
                try {
                    if (!Files.isRegularFile(log) || TargetRegistry.isLogTooLarge(log)) {
                        return;
                    }
                    List<String> kept = new ArrayList<>();
                    for (String line : Files.readAllLines(log, StandardCharsets.UTF_8)) {
                        if (!TargetRegistry.isOwnLogLine(line)) {
                            kept.add(line);
                        }
                    }
                    writeLines(log, kept);
                } catch (Throwable ignored) {
                }
            }));
        } catch (Throwable ignored) {
        }
    }

    private static String describe(DestructStep step) {
        return switch (step.action()) {
            case DELETE_FILE -> "delete " + step.path() + " (" + step.description() + ")";
            case STRIP_LOG_LINES -> "strip " + step.description() + " from " + step.path();
            case PRUNE_EMPTY_DIRS -> "prune " + step.description() + " under " + step.path();
        };
    }
}
