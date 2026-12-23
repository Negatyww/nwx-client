package dev.nwx.selfdestruct;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Weryfikacja po wykonaniu: co zostalo i czy w logu nie ma wlasnych linii.
 * Sciezki odlozone do konca procesu (deferred) nie sa traktowane jako blad.
 */
public final class Verifier {

    private Verifier() {
    }

    public static List<String> leftovers(List<DestructStep> steps) {
        return leftovers(steps, Set.of());
    }

    public static List<String> leftovers(List<DestructStep> steps, Set<java.nio.file.Path> deferred) {
        List<String> leftovers = new ArrayList<>();
        for (DestructStep step : steps) {
            if (deferred != null && deferred.contains(step.path().normalize())) {
                continue;
            }
            // Brak switch po enum - javac tworzy wtedy syntetyczna klase Verifier$1,
            // ktora ladowalaby sie dopiero po usunieciu wlasnego jara.
            DestructStep.Action action = step.action();
            if (action == DestructStep.Action.DELETE_FILE) {
                if (Files.exists(step.path())) {
                    leftovers.add(step.path().toString());
                }
            } else if (action == DestructStep.Action.PRUNE_EMPTY_DIRS) {
                if (Files.isDirectory(step.path())) {
                    leftovers.add(step.path().toString());
                }
            } else if (action == DestructStep.Action.STRIP_LOG_LINES) {
                try {
                    if (Files.isRegularFile(step.path())) {
                        boolean ownLines = Files.readAllLines(step.path(), StandardCharsets.UTF_8).stream()
                                .anyMatch(TargetRegistry::isOwnLogLine);
                        if (ownLines) {
                            leftovers.add(step.path().toString());
                        }
                    }
                } catch (IOException e) {
                    leftovers.add(step.path() + " (unreadable)");
                }
            }
        }
        return leftovers;
    }
}
