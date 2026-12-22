package dev.nwx.selfdestruct;

import java.nio.file.Path;

/**
 * Jeden krok planu self-destructu. Plan jest czystymi danymi - dopoki
 * uzytkownik nie potwierdzi, nic nie jest ruszane na dysku.
 */
public record DestructStep(Action action, Path path, String description) {

    public enum Action {
        DELETE_FILE,
        STRIP_LOG_LINES,
        PRUNE_EMPTY_DIRS
    }
}
