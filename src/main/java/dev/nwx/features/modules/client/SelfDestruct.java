package dev.nwx.features.modules.client;

import dev.nwx.features.modules.Module;
import dev.nwx.selfdestruct.DestructController;
import dev.nwx.setting.Setting;

/**
 * Self-destruct.
 *
 * DryRun (domyslnie) - tylko raport planu, zero zmian na dysku.
 * PanicOnly - natychmiastowe ubicie klienta w RAM (zero I/O).
 * Execute - panic, a potem potwierdzenie kodem na czacie i czyszczenie
 * wylacznie wlasnych plikow z allowlisty (mods/nwx*.jar, config/nwx/**,
 * wlasne linie w logs/latest.log).
 */
public final class SelfDestruct extends Module {

    public final Setting<Mode> mode = new Setting<>("Mode", Mode.DryRun);
    public final Setting<Integer> delay = new Setting<>("Delay", 10, 0, 60);
    public final Setting<Boolean> wipeJar = new Setting<>("WipeJar", true);
    public final Setting<Boolean> wipeConfig = new Setting<>("WipeConfig", true);
    public final Setting<Boolean> cleanLogs = new Setting<>("CleanLogs", true);
    public final Setting<Boolean> closeGame = new Setting<>("CloseGame", false);

    public SelfDestruct() {
        super("SelfDestruct", Category.CLIENT);
    }

    @Override
    public void enable() {
        onEnable();
        // Akcja jednorazowa - modul nigdy nie zostaje wlaczony (brak sladu w configu/HUD).
        setEnabled(false);
    }

    @Override
    public void disable() {
        setEnabled(false);
    }

    @Override
    public void toggle() {
        if (isEnabled()) disable();
        else enable();
    }

    @Override
    public void onEnable() {
        DestructController controller = DestructController.get();
        if (controller.isDestructed()) {
            return;
        }

        switch (mode.getValue()) {
            case DryRun -> controller.reportDryRun(wipeJar.getValue(), wipeConfig.getValue(), cleanLogs.getValue());
            case PanicOnly -> controller.panic();
            case Execute -> {
                controller.panic();
                controller.armConfirmation(delay.getValue(), wipeJar.getValue(), wipeConfig.getValue(),
                        cleanLogs.getValue(), closeGame.getValue());
            }
        }
    }

    public enum Mode {
        DryRun,
        PanicOnly,
        Execute
    }
}
