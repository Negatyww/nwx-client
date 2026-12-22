package dev.nwx.selfdestruct;

import dev.nwx.NWX;
import dev.nwx.core.Managers;
import dev.nwx.features.cmd.Command;
import dev.nwx.features.modules.Module;
import net.minecraft.SharedConstants;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.Icons;

import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Sterownik self-destructu.
 *
 * Etap (a) - panic: natychmiastowe ubicie modulow i wyczyszczenie stanu w RAM,
 * zero I/O. Etap (b) - plan i opcjonalne czyszczenie wlasnych plikow,
 * domyslnie dry-run. Realne usuwanie rusza dopiero po potwierdzeniu kodem
 * wpisanym na czacie (wiadomosc jest przechwytywana, nie leci na serwer).
 */
public final class DestructController {

    private static final DestructController INSTANCE = new DestructController();

    public enum State {
        IDLE, AWAITING_CONFIRM, COUNTDOWN, CLEANING, CLEANED, FAILED, CANCELLED
    }

    private final AtomicBoolean destructed = new AtomicBoolean(false);

    private State state = State.IDLE;
    private String code;
    private int delaySeconds;
    private boolean wipeJar;
    private boolean wipeConfig;
    private boolean cleanLogs;
    private boolean closeGame;
    private Thread cleanupThread;

    private DestructController() {
    }

    public static DestructController get() {
        return INSTANCE;
    }

    public boolean isDestructed() {
        return destructed.get();
    }

    public synchronized State getState() {
        return state;
    }

    public synchronized String getCode() {
        return code;
    }

    // ------------------------------------------------------------------
    // Etap (a): panic - tylko RAM, zero I/O
    // ------------------------------------------------------------------

    public void panic() {
        if (!destructed.compareAndSet(false, true)) {
            return;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null) {
            return;
        }
        if (client.isOnThread()) {
            panicOnClientThread(client);
        } else {
            client.execute(() -> panicOnClientThread(client));
        }
    }

    private void panicOnClientThread(MinecraftClient client) {
        try {
            client.setScreen(null);
        } catch (Throwable ignored) {
        }
        try {
            if (client.inGameHud != null) {
                client.inGameHud.getChatHud().clear(true);
            }
        } catch (Throwable ignored) {
        }
        try {
            client.getWindow().setIcon(client.getDefaultResourcePack(),
                    SharedConstants.getGameVersion().isStable() ? Icons.RELEASE : Icons.SNAPSHOT);
        } catch (Throwable ignored) {
        }

        try {
            NWX.gps_position = null;
        } catch (Throwable ignored) {
        }

        // Moduly: tylko stan w RAM, bez onDisable (zero I/O, zero logow).
        for (Module module : Managers.MODULE.modules) {
            try {
                NWX.EVENT_BUS.unsubscribe(module);
            } catch (Throwable ignored) {
            }
            try {
                module.setEnabled(false);
            } catch (Throwable ignored) {
            }
        }
        try {
            Managers.MODULE.sortedModules.clear();
            Managers.MODULE.activeMouseKeys.clear();
        } catch (Throwable ignored) {
        }

        // Managery: odpinamy wszystko, co mogloby dalej pisac lub laczyc sie z siecia.
        List<Object> managers = List.of(
                Managers.NOTIFICATION,
                Managers.SERVER,
                Managers.PLAYER,
                Managers.COMBAT,
                Managers.ASYNC
        );
        for (Object manager : managers) {
            try {
                NWX.EVENT_BUS.unsubscribe(manager);
            } catch (Throwable ignored) {
            }
        }
        try {
            NWX.EVENT_BUS.unsubscribe(NWX.core);
        } catch (Throwable ignored) {
        }

        try {
            Managers.NOTIFICATION.clearNative();
        } catch (Throwable ignored) {
        }
        try {
            Managers.ASYNC.shutdown();
        } catch (Throwable ignored) {
        }
    }

    // ------------------------------------------------------------------
    // Etap (b): plan (dry-run) i potwierdzone czyszczenie
    // ------------------------------------------------------------------

    /** Podglad planu - wylacznie odczyt, nic nie jest zmieniane na dysku. */
    public void reportDryRun(boolean wipeJar, boolean wipeConfig, boolean cleanLogs) {
        Path run = runDirectory();
        if (run == null) {
            notifyClient("run directory unavailable");
            return;
        }

        List<DestructStep> steps = TargetRegistry.scan(run, wipeJar, wipeConfig, cleanLogs);
        if (steps.isEmpty()) {
            notifyClient("dry-run: nothing to clean");
            return;
        }

        notifyClient("dry-run: " + steps.size() + " step(s), nothing changed");
        int shown = 0;
        for (DestructStep step : steps) {
            if (shown >= 12) {
                notifyClient("dry-run: ... and " + (steps.size() - shown) + " more");
                break;
            }
            notifyClient("dry-run: " + step.action() + " " + step.path());
            shown++;
        }
    }

    /**
     * Uzbrojenie potwierdzenia po panicu. Nic nie jest usuwane, dopoki
     * uzytkownik nie wpisze kodu na czacie.
     */
    public void armConfirmation(int delaySeconds, boolean wipeJar, boolean wipeConfig,
                                boolean cleanLogs, boolean closeGame) {
        String newCode;
        synchronized (this) {
            if (!destructed.get() || state != State.IDLE) {
                return;
            }
            newCode = String.format("%04d", ThreadLocalRandom.current().nextInt(10000));
            this.code = newCode;
            this.delaySeconds = Math.max(0, delaySeconds);
            this.wipeJar = wipeJar;
            this.wipeConfig = wipeConfig;
            this.cleanLogs = cleanLogs;
            this.closeGame = closeGame;
            this.state = State.AWAITING_CONFIRM;
        }
        notifyClient("type " + newCode + " in chat to clean own files in " + this.delaySeconds
                + "s, or '" + newCode + " cancel' to abort (nothing is deleted without it)");
    }

    /**
     * Przechwytuje wiadomosci z czatu przeznaczone dla self-destructu.
     *
     * @return true jezeli wiadomosc zostala skonsumowana (nie moze poleciec na serwer)
     */
    public boolean handleChatInput(String message) {
        if (message == null) {
            return false;
        }
        String trimmed = message.trim();

        boolean confirm = false;
        boolean cancel = false;
        boolean consume = false;
        int delay = 0;
        boolean wj = false, wc = false, cl = false, cg = false;
        String activeCode;

        synchronized (this) {
            if (code == null || state == State.IDLE || state == State.CLEANED
                    || state == State.FAILED || state == State.CANCELLED) {
                return false;
            }
            activeCode = code;
            if (trimmed.equals(code)) {
                consume = true;
                if (state == State.AWAITING_CONFIRM) {
                    state = State.COUNTDOWN;
                    confirm = true;
                    delay = delaySeconds;
                    wj = wipeJar;
                    wc = wipeConfig;
                    cl = cleanLogs;
                    cg = closeGame;
                }
            } else if (trimmed.equals(code + " cancel")) {
                consume = true;
                if (state == State.AWAITING_CONFIRM || state == State.COUNTDOWN) {
                    cancelLocked();
                    cancel = true;
                }
            }
        }

        if (confirm) {
            notifyClient("confirmed - cleaning own files in " + delay + "s; type '"
                    + activeCode + " cancel' to abort");
            startCleanupThread(delay, wj, wc, cl, cg);
        } else if (cancel) {
            notifyClient("cancelled - own files left untouched");
        }
        return consume;
    }

    /** Przerwanie odliczania (rowniez z shutdown hooka). */
    public void cancelPendingCleanup() {
        boolean cancelled;
        synchronized (this) {
            cancelled = state == State.AWAITING_CONFIRM || state == State.COUNTDOWN;
            if (cancelled) {
                cancelLocked();
            }
        }
        if (cancelled && destructed.get()) {
            notifyClient("cancelled - own files left untouched");
        }
    }

    private void cancelLocked() {
        state = State.CANCELLED;
        code = null;
        Thread thread = cleanupThread;
        cleanupThread = null;
        if (thread != null) {
            thread.interrupt();
        }
    }

    private void startCleanupThread(int delay, boolean wipeJar, boolean wipeConfig,
                                    boolean cleanLogs, boolean closeGame) {
        Thread thread = new Thread(() -> {
            try {
                if (delay > 0) {
                    Thread.sleep(delay * 1000L);
                }
            } catch (InterruptedException e) {
                return;
            }

            synchronized (DestructController.this) {
                if (state != State.COUNTDOWN) {
                    return;
                }
                state = State.CLEANING;
            }

            Path run = runDirectory();
            Cleaner.Result result;
            if (run == null) {
                result = new Cleaner.Result(false, false, List.of(), null,
                        "run directory unavailable", java.util.Set.of());
            } else {
                List<DestructStep> steps = TargetRegistry.scan(run, wipeJar, wipeConfig, cleanLogs);
                result = Cleaner.execute(steps, false, run);
                if (result.success()) {
                    List<String> leftovers = Verifier.leftovers(steps, result.deferred());
                    if (!leftovers.isEmpty()) {
                        result = result.withError(leftovers.get(0), "leftover after cleanup");
                    }
                }
            }

            synchronized (DestructController.this) {
                state = result.success() ? State.CLEANED : State.FAILED;
                code = null;
                cleanupThread = null;
            }

            if (!result.success()) {
                notifyClient("cleanup failed: " + (result.error() == null ? "unknown" : result.error())
                        + (result.failedPath() == null ? "" : " (" + result.failedPath() + ")"));
                return;
            }

            if (!result.deferred().isEmpty()) {
                notifyClient("done - own files processed (" + result.deferred().size()
                        + " locked - close the game to finish deleting them)");
            } else {
                notifyClient("done - own files removed");
            }
            if (closeGame) {
                MinecraftClient client = MinecraftClient.getInstance();
                if (client != null) {
                    client.execute(client::scheduleStop);
                }
            }
        }, "Cleaner");
        thread.setDaemon(true);
        synchronized (this) {
            cleanupThread = thread;
        }
        thread.start();
    }

    private static void notifyClient(String message) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null) {
            return;
        }
        Runnable task = () -> {
            try {
                Command.sendMessage(message);
            } catch (Throwable ignored) {
            }
        };
        if (client.isOnThread()) {
            task.run();
        } else {
            client.execute(task);
        }
    }

    private static Path runDirectory() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.runDirectory == null) {
            return null;
        }
        return client.runDirectory.toPath().toAbsolutePath().normalize();
    }
}
