package dev.nwx.core.hooks;

import dev.nwx.core.Managers;
import dev.nwx.selfdestruct.DestructController;

public class ManagerShutdownHook extends Thread {
    @Override
    public void run() {
        // Po panicu zero zapisu na dysk - cleaner sam decyduje, co i kiedy usunac.
        if (DestructController.get().isDestructed()) {
            DestructController.get().cancelPendingCleanup();
            return;
        }
        // Memory-only: domyslnie nic nie zapisujemy przy zamykaniu gry.
        Managers.ADDON.shutDown();
    }
}
