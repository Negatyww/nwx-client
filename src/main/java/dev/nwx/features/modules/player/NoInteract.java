package dev.nwx.features.modules.player;

import dev.nwx.features.modules.Module;
import dev.nwx.setting.Setting;

public class NoInteract extends Module {
    public NoInteract() {
        super("NoInteract", Category.PLAYER);
    }

    public static Setting<Boolean> onlyAura = new Setting<>("OnlyAura", false);
}
