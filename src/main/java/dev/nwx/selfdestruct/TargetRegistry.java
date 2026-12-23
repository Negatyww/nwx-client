package dev.nwx.selfdestruct;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

/**
 * Wyznacza wylacznie dozwolone cele self-destructu:
 *   mods/nwx*.jar
 *   config/nwx/**
 *   logs/latest.log (tylko wlasne linie)
 *
 * Zadnych innych sciezek - to jest allowlista, nie "heurystyka".
 */
public final class TargetRegistry {

    private static final List<String> OWN_LOG_MARKERS = List.of(
            "dev.nwx",
            "nwx.mixins",
            "nwx.accesswidener",
            "assets/nwx",
            "nwx-1.0.0",
            "[nwx]",
            "nwx",
            // komunikaty wlasnego protokolu self-destructu (chat klienta)
            "to clean own files in",
            "confirmed - cleaning own files",
            "cancelled - own files left untouched",
            "cleanup failed:",
            "done - own files processed",
            "done - own files removed",
            "dry-run:",
            "run directory unavailable",
            "default clickgui keybind"
    );

    private static final long MAX_LOG_SIZE = 32L * 1024 * 1024;

    private TargetRegistry() {
    }

    public static List<DestructStep> scan(Path runDirectory, boolean includeJar, boolean includeConfig, boolean includeLog) {
        List<DestructStep> steps = new ArrayList<>();

        Path log = runDirectory.resolve("logs").resolve("latest.log").normalize();
        if (includeLog && Files.isRegularFile(log) && isAllowed(log, runDirectory)) {
            steps.add(new DestructStep(DestructStep.Action.STRIP_LOG_LINES, log, "own lines in latest.log"));
        }

        Path configDirectory = runDirectory.resolve("config").resolve("nwx").normalize();
        if (includeConfig && Files.isDirectory(configDirectory)) {
            try (Stream<Path> walk = Files.walk(configDirectory)) {
                walk.filter(Files::isRegularFile)
                        .forEach(path -> steps.add(new DestructStep(
                                DestructStep.Action.DELETE_FILE, path.normalize(), "config file")));
            } catch (IOException ignored) {
                // brak dostepu - plan po prostu pominie ten katalog
            }
            steps.add(new DestructStep(DestructStep.Action.PRUNE_EMPTY_DIRS, configDirectory, "empty config directories"));
        }

        Path modsDirectory = runDirectory.resolve("mods").normalize();
        if (includeJar && Files.isDirectory(modsDirectory)) {
            try (DirectoryStream<Path> stream = Files.newDirectoryStream(modsDirectory)) {
                for (Path entry : stream) {
                    if (!Files.isRegularFile(entry)) {
                        continue;
                    }
                    String name = entry.getFileName().toString().toLowerCase(Locale.ROOT);
                    if (name.startsWith("nwx") && name.endsWith(".jar")) {
                        steps.add(new DestructStep(DestructStep.Action.DELETE_FILE, entry.normalize(), "mod jar"));
                    }
                }
            } catch (IOException ignored) {
                // jak wyzej
            }
        }

        return steps;
    }

    /** Defense in depth - kazdy krok jest sprawdzany ponownie tuz przed wykonaniem. */
    public static boolean isAllowed(Path path, Path runDirectory) {
        Path normalized = path.toAbsolutePath().normalize();
        Path root = runDirectory.toAbsolutePath().normalize();

        Path modsDirectory = root.resolve("mods");
        Path configDirectory = root.resolve("config").resolve("nwx");
        Path log = root.resolve("logs").resolve("latest.log");

        if (normalized.equals(log)) {
            return true;
        }
        if (normalized.startsWith(configDirectory)) {
            return true;
        }
        if (normalized.startsWith(modsDirectory) && normalized.getParent() != null
                && normalized.getParent().equals(modsDirectory)) {
            String name = normalized.getFileName().toString().toLowerCase(Locale.ROOT);
            return name.startsWith("nwx") && name.endsWith(".jar");
        }
        return false;
    }

    public static boolean isOwnLogLine(String line) {
        if (line == null) {
            return false;
        }
        String lower = line.toLowerCase(Locale.ROOT);
        for (String marker : OWN_LOG_MARKERS) {
            if (lower.contains(marker)) {
                return true;
            }
        }
        return false;
    }

    public static boolean isLogTooLarge(Path log) {
        try {
            return Files.size(log) > MAX_LOG_SIZE;
        } catch (IOException e) {
            return true;
        }
    }
}
