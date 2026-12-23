package dev.nwx.injection;

import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import dev.nwx.gui.misc.DialogScreen;
import dev.nwx.gui.mainmenu.MainMenuScreen;
import dev.nwx.utility.render.TextureStorage;
import dev.nwx.core.manager.client.ModuleManager;
import dev.nwx.features.modules.client.ClientSettings;
import dev.nwx.selfdestruct.DestructController;

import static dev.nwx.features.modules.Module.mc;
import static dev.nwx.features.modules.client.ClientSettings.isRu;

@Mixin(TitleScreen.class)
public class MixinTitleScreen extends Screen {
    protected MixinTitleScreen(Text title) {
        super(title);
    }

    @Inject(method = "init", at = @At("RETURN"))
    public void postInitHook(CallbackInfo ci) {
        if (DestructController.get().isDestructed()) return;
        if (ClientSettings.customMainMenu.getValue() && !MainMenuScreen.getInstance().confirm && ModuleManager.clickGui.getBind().getKey() != -1) {
            mc.setScreen(MainMenuScreen.getInstance());
        }
        if (ModuleManager.clickGui.getBind().getKey() == -1) {
            DialogScreen dialogScreen2 = new DialogScreen(
                    TextureStorage.cutie,
                    isRu() ? "ĐˇĐżĐ°ŃĐ¸Đ±Đľ Ń‡Ń‚Đľ ŃĐşĐ°Ń‡Đ°Đ»Đ¸ NWX!" : "Thank you for downloading NWX!",
                    isRu() ? "ĐśĐµĐ˝ŃŽ Ń Ń„ŃĐ˝ĐşŃ†Đ¸ŃŹĐĽĐ¸ ĐşĐ»Đ¸ĐµĐ˝Ń‚Đ° ĐľŃ‚ĐşŃ€Ń‹Đ˛Đ°ĐµŃ‚ŃŃŹ Đ˝Đ° ĐşĐ»Đ°Đ˛Đ¸ŃŃ - P" : "Menu with client modules is opened with the key - P",
                    isRu() ? "Đ—Đ°ĐąŃ‚Đ¸ Đ˛ ĐĽĐ°ĐąĐ˝" : "Join on minecraft",
                    isRu() ? "Đ—Đ°ĐşŃ€Ń‹Ń‚ŃŚ ĐĽĐ°ĐąĐ˝" : "Close minecraft",
                    () -> {
                        ModuleManager.clickGui.setBind(InputUtil.fromTranslationKey("key.keyboard.p").getCode(), false, false);
                        mc.setScreen(MainMenuScreen.getInstance());
                    },
                    () -> {
                        ModuleManager.clickGui.setBind(InputUtil.fromTranslationKey("key.keyboard.p").getCode(), false, false);
                        mc.stop();
                    }
            );
            DialogScreen dialogScreen1 = new DialogScreen(
                    TextureStorage.questionPic,
                    "Hello!",
                    "What's your language?",
                    "Đ ŃŃŃĐşĐ¸Đą",
                    "English",
                    () -> {
                        ClientSettings.language.setValue(ClientSettings.Language.RU);
                        mc.setScreen(dialogScreen2);
                    },
                    () -> {
                        ClientSettings.language.setValue(ClientSettings.Language.ENG);
                        mc.setScreen(dialogScreen2);
                    }
            );
            mc.setScreen(dialogScreen1);
        }
    }
}
