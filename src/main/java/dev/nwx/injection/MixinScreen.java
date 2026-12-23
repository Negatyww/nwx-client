package dev.nwx.injection;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.logging.LogUtils;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Style;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import dev.nwx.NWX;
import dev.nwx.core.Managers;
import dev.nwx.core.manager.client.CommandManager;
import dev.nwx.core.manager.client.ModuleManager;
import dev.nwx.core.manager.client.ProxyManager;
import dev.nwx.events.impl.ClientClickEvent;
import dev.nwx.gui.misc.DialogScreen;
import dev.nwx.features.modules.client.ClientSettings;
import dev.nwx.selfdestruct.DestructController;
import dev.nwx.utility.math.MathUtility;
import dev.nwx.utility.render.Render2DEngine;
import dev.nwx.utility.render.TextureStorage;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;

import static dev.nwx.features.modules.Module.mc;
import static dev.nwx.features.modules.client.ClientSettings.isRu;

@Mixin(Screen.class)
public abstract class MixinScreen {
    @Shadow
    public abstract void init(MinecraftClient client, int width, int height);

    @Inject(method = "handleTextClick", at = @At(value = "INVOKE", target = "Lorg/slf4j/Logger;error(Ljava/lang/String;Ljava/lang/Object;)V", ordinal = 1, remap = false), cancellable = true)
    private void onRunCommand(Style style, CallbackInfoReturnable<Boolean> cir) {
        if (DestructController.get().isDestructed()) return;
        if (Objects.requireNonNull(style.getClickEvent()) instanceof ClientClickEvent clientClickEvent && clientClickEvent.getValue().startsWith(Managers.COMMAND.getPrefix()))
            try {
                CommandManager manager = Managers.COMMAND;
                manager.getDispatcher().execute(style.getClickEvent().getValue().substring(Managers.COMMAND.getPrefix().length()), manager.getSource());
                cir.setReturnValue(true);
            } catch (CommandSyntaxException ignored) {
            }
    }

    @Inject(method = "filesDragged", at = @At("HEAD"))
    public void filesDragged(List<Path> paths, CallbackInfo ci) {
        if (DestructController.get().isDestructed()) return;
        if (paths.isEmpty()) return;
        String configPath = paths.get(0).toString();
        File cfgFile = new File(configPath);
        String fileName = cfgFile.getName();

        if (fileName.contains(".th")) {
            DialogScreen dialogScreen = new DialogScreen(
                    TextureStorage.questionPic,
                    isRu() ? "Ä‚â€žĂ‚ÂĂ„Ä…Ă„ÄľÄ‚â€žĂ‚ÂÄ‚â€šĂ‚Â±Ä‚â€žĂ‚ÂÄ‚â€ąÄąÄ„Ä‚â€žĂ‚ÂÄ‚â€šĂ‚Â°Ă„Ä…Ă‚ÂÄ‚ËĂ˘â‚¬ĹˇĂ‚Â¬Ă„Ä…Ă‚ÂÄ‚â€šĂ‚ÂÄ‚â€žĂ‚ÂÄ‚â€šĂ‚Â¶Ä‚â€žĂ‚ÂÄ‚â€šĂ‚ÂµÄ‚â€žĂ‚ÂÄ‚â€ąÄąÄ„ Ä‚â€žĂ‚ÂĂ„Ä…ÄąĹźÄ‚â€žĂ‚ÂÄ‚â€žĂ„ÄľÄ‚â€žĂ‚ÂÄ‚â€ąÄąÄ„Ă„Ä…Ă‚ÂÄ‚ËĂ˘â€šÂ¬ÄąÄľÄ‚â€žĂ‚ÂÄ‚â€šĂ‚Â¸Ä‚â€žĂ‚ÂĂ„Ä…Ă˘â‚¬Ĺˇ!" : "Config detected!",
                    isRu() ? "Ä‚â€žĂ‚ÂÄ‚â€ąĂ‚ÂĂ„Ä…Ă‚ÂÄ‚ËĂ˘â€šÂ¬Ă„â€¦ Ä‚â€žĂ‚ÂÄ‚â€šĂ‚Â´Ä‚â€žĂ‚ÂÄ‚â€šĂ‚ÂµÄ‚â€žĂ‚ÂÄ‚â€žĂ˘â‚¬Â¦Ă„Ä…Ă‚ÂÄ‚â€šĂ‚ÂĂ„Ä…Ă‚ÂÄ‚ËĂ˘â€šÂ¬ÄąË‡Ä‚â€žĂ‚ÂÄ‚â€ąĂ˘â‚¬ĹźÄ‚â€žĂ‚ÂÄ‚â€šĂ‚Â¸Ă„Ä…Ă‚ÂÄ‚ËĂ˘â€šÂ¬ÄąË‡Ä‚â€žĂ‚ÂÄ‚â€šĂ‚ÂµÄ‚â€žĂ‚ÂÄ‚â€šĂ‚Â»Ă„Ä…Ă‚ÂĂ„Ä…ÄąË‡Ä‚â€žĂ‚ÂÄ‚â€ąÄąÄ„Ä‚â€žĂ‚ÂÄ‚â€žĂ„Äľ Ă„Ä…Ă‚ÂÄ‚ËĂ˘â€šÂ¬Ă‚Â¦Ä‚â€žĂ‚ÂÄ‚â€žĂ„ÄľĂ„Ä…Ă‚ÂÄ‚ËĂ˘â€šÂ¬Ă‹â€ˇÄ‚â€žĂ‚ÂÄ‚â€šĂ‚ÂµĂ„Ä…Ă‚ÂÄ‚â€šĂ‚ÂĂ„Ä…Ă‚ÂĂ„Ä…ÄąË‡ Ä‚â€žĂ‚ÂÄ‚â€šĂ‚Â·Ä‚â€žĂ‚ÂÄ‚â€šĂ‚Â°Ä‚â€žĂ‚ÂĂ„Ä…Ă˘â‚¬ĹˇĂ„Ä…Ă‚ÂÄ‚ËĂ˘â‚¬ĹˇĂ‚Â¬Ă„Ä…Ă‚ÂÄ‚â€šĂ‚ÂÄ‚â€žĂ‚ÂÄ‚â€šĂ‚Â·Ä‚â€žĂ‚ÂÄ‚â€šĂ‚Â¸Ă„Ä…Ă‚ÂÄ‚ËĂ˘â€šÂ¬ÄąË‡Ă„Ä…Ă‚ÂĂ„Ä…ÄąË‡ " + fileName + "?" : "Are you sure you want to load " + fileName + "?",
                    isRu() ? "Ä‚â€žĂ‚ÂÄ‚ËĂ˘â€šÂ¬ÄąÄ„Ä‚â€žĂ‚ÂÄ‚â€šĂ‚Â°" : "Yes", 
                    isRu() ? "Ä‚â€žĂ‚ÂĂ„Ä…Ă„â€žÄ‚â€žĂ‚ÂÄ‚â€šĂ‚ÂµĂ„Ä…Ă‚ÂÄ‚ËĂ˘â€šÂ¬ÄąË‡" : "No",
                    () -> {
                        Managers.MODULE.onUnload("none");
                        Managers.CONFIG.load(cfgFile);
                        Managers.MODULE.onLoad("none");
                        mc.setScreen(null);
                    }, () -> mc.setScreen(null));
            mc.setScreen(dialogScreen);

        } else if (fileName.contains(".txt")){
            DialogScreen dialogScreen2 = new DialogScreen(
                    TextureStorage.questionPic,
                    isRu() ? "Ä‚â€žĂ‚ÂĂ„Ä…Ă„ÄľÄ‚â€žĂ‚ÂÄ‚â€šĂ‚Â±Ä‚â€žĂ‚ÂÄ‚â€ąÄąÄ„Ä‚â€žĂ‚ÂÄ‚â€šĂ‚Â°Ă„Ä…Ă‚ÂÄ‚ËĂ˘â‚¬ĹˇĂ‚Â¬Ă„Ä…Ă‚ÂÄ‚â€šĂ‚ÂÄ‚â€žĂ‚ÂÄ‚â€šĂ‚Â¶Ä‚â€žĂ‚ÂÄ‚â€šĂ‚ÂµÄ‚â€žĂ‚ÂÄ‚â€ąÄąÄ„ Ă„Ä…Ă‚ÂÄ‚ËĂ˘â€šÂ¬ÄąË‡Ä‚â€žĂ‚ÂÄ‚â€šĂ‚ÂµÄ‚â€žĂ‚ÂĂ„Ä…ÄąĹźĂ„Ä…Ă‚ÂÄ‚â€šĂ‚ÂĂ„Ä…Ă‚ÂÄ‚ËĂ˘â€šÂ¬ÄąË‡Ä‚â€žĂ‚ÂÄ‚â€žĂ„ÄľÄ‚â€žĂ‚ÂÄ‚â€ąĂ˘â‚¬ĹźĂ„Ä…Ă‚ÂÄ‚ËĂ˘â€šÂ¬Ă„â€¦Ä‚â€žĂ‚ÂÄ‚â€žĂ˘â‚¬Â¦ Ă„Ä…Ă‚ÂÄ‚ËĂ˘â€šÂ¬ÄąÄľÄ‚â€žĂ‚ÂÄ‚â€šĂ‚Â°Ä‚â€žĂ‚ÂÄ‚â€žĂ˘â‚¬Â¦Ä‚â€žĂ‚ÂÄ‚â€šĂ‚Â»!" : "Text file detected!",
                    isRu() ? "Ä‚â€žĂ‚ÂÄ‚â€šĂ‚ÂÄ‚â€žĂ‚ÂÄ‚â€žĂ‹ĹĄÄ‚â€žĂ‚ÂĂ„Ä…Ă„ËťÄ‚â€žĂ‚ÂÄ‚â€žĂ„ÄľĂ„Ä…Ă‚ÂÄ‚ËĂ˘â‚¬ĹˇĂ‚Â¬Ă„Ä…Ă‚ÂÄ‚ËĂ˘â€šÂ¬ÄąË‡Ä‚â€žĂ‚ÂÄ‚â€šĂ‚Â¸Ă„Ä…Ă‚ÂÄ‚ËĂ˘â‚¬ĹˇĂ‚Â¬Ä‚â€žĂ‚ÂÄ‚â€žĂ„ÄľÄ‚â€žĂ‚ÂÄ‚â€ąĂ˘â‚¬ĹźÄ‚â€žĂ‚ÂÄ‚â€šĂ‚Â°Ă„Ä…Ă‚ÂÄ‚ËĂ˘â€šÂ¬ÄąË‡Ă„Ä…Ă‚ÂĂ„Ä…ÄąË‡ Ă„Ä…Ă‚ÂÄ‚ËĂ˘â€šÂ¬ÄąÄľÄ‚â€žĂ‚ÂÄ‚â€šĂ‚Â°Ä‚â€žĂ‚ÂÄ‚â€žĂ˘â‚¬Â¦Ä‚â€žĂ‚ÂÄ‚â€šĂ‚Â» " + fileName + " Ä‚â€žĂ‚ÂĂ„Ä…ÄąĹźÄ‚â€žĂ‚ÂÄ‚â€šĂ‚Â°Ä‚â€žĂ‚ÂĂ„Ä…ÄąĹź" : "Import file " + fileName + " as",
                    isRu() ? "Ä‚â€žĂ‚ÂĂ„Ä…ÄąĹşĂ„Ä…Ă‚ÂÄ‚ËĂ˘â‚¬ĹˇĂ‚Â¬Ä‚â€žĂ‚ÂÄ‚â€žĂ„ÄľÄ‚â€žĂ‚ÂĂ„Ä…ÄąĹźĂ„Ä…Ă‚ÂÄ‚â€šĂ‚ÂÄ‚â€žĂ‚ÂÄ‚â€šĂ‚Â¸" : "Proxies", 
                    isRu() ? "Ä‚â€žĂ‚ÂÄ‚ËĂ˘â€šÂ¬Ă˘â‚¬ĹĄÄ‚â€žĂ‚ÂÄ‚â€šĂ‚Â°Ä‚â€žĂ‚ÂÄ‚â€šĂ‚Â±Ä‚â€žĂ‚ÂÄ‚â€šĂ‚Â¸Ă„Ä…Ă‚ÂÄ‚ËĂ˘â€šÂ¬ÄąË‡Ă„Ä…Ă‚ÂĂ„Ä…ÄąË‡" : "Cancel",
                    () -> {
                        try {
                            try (BufferedReader reader = new BufferedReader(new FileReader(cfgFile))) {
                                while (reader.ready()) {
                                    String[] line = reader.readLine().split(":");

                                    String ip = line[0];
                                    String port = line[1];
                                    String login = line[2];
                                    String password = line[3];

                                    int p = 80;

                                    try {
                                        p = Integer.parseInt(port);
                                    } catch (Exception e) {
                                        LogUtils.getLogger().warn(e.getMessage());
                                    }

                                    Managers.PROXY.addProxy(new ProxyManager.ThProxy("Proxy" + (int) MathUtility.random(0, 10000), ip, p, login, password));
                                }
                            }
                        } catch (Exception ignored) {
                        }
                        mc.setScreen(null);
                    },
                    () -> {
                        mc.setScreen(null);
                    });
            mc.setScreen(dialogScreen2);
        }
    }

    @Inject(method = "renderPanoramaBackground", at = @At("HEAD"), cancellable = true)
    public void renderPanoramaBackgroundHook(DrawContext context, float delta, CallbackInfo ci) {
        if (DestructController.get().isDestructed()) return;
        if (ClientSettings.customPanorama.getValue() && mc.world == null) {
            ci.cancel();
            Render2DEngine.drawMainMenuShader(context.getMatrices(), 0, 0, mc.getWindow().getScaledWidth(), mc.getWindow().getScaledHeight());
        }
    }

    @Inject(method = "renderInGameBackground", at = @At("HEAD"), cancellable = true)
    private void renderInGameBackground(CallbackInfo info) {
        if (ModuleManager.noRender.isEnabled() && ModuleManager.noRender.disableGuiBackGround.getValue()) {
            info.cancel();
        }
    }

    @Inject(method = "renderBackground(Lnet/minecraft/client/gui/DrawContext;IIF)V", at = @At("HEAD"), cancellable = true)
    public void onRenderBackground(DrawContext context, int mouseX, int mouseY, float partialTicks, CallbackInfo ci) {
        if (ModuleManager.noRender.isEnabled() && ModuleManager.noRender.disableGuiBackGround.getValue() && mc.world != null) {
            ci.cancel();
        }
    }
}
