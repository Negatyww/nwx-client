package dev.nwx.features.modules.player;

import meteordevelopment.orbit.EventHandler;
import meteordevelopment.orbit.EventPriority;
import dev.nwx.NWX;
import dev.nwx.core.Managers;
import dev.nwx.core.manager.client.ModuleManager;
import dev.nwx.events.impl.EventTick;
import dev.nwx.features.modules.Module;

public class TpsSync extends Module {
    public TpsSync() {
        super("TpsSync", Module.Category.PLAYER);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onTick(EventTick e) {
        if (ModuleManager.timer.isEnabled()) return;
        if (Managers.SERVER.getTPS() > 1)
            NWX.TICK_TIMER = Managers.SERVER.getTPS() / 20f;
        else NWX.TICK_TIMER = 1f;
    }

    @Override
    public void onDisable() {
        NWX.TICK_TIMER = 1f;
    }
}
