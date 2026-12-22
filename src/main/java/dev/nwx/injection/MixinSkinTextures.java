package dev.nwx.injection;

import net.minecraft.client.util.SkinTextures;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import dev.nwx.core.manager.client.ModuleManager;
import dev.nwx.features.modules.client.Media;
import dev.nwx.utility.render.TextureStorage;

@Mixin(SkinTextures.class)
public class MixinSkinTextures {
    @Inject(method = "texture", at = @At("HEAD"), cancellable = true)
    public void getSkinTextureHook(CallbackInfoReturnable<Identifier> cir) {
        if (ModuleManager.media.isEnabled() && Media.skinProtect.getValue()) {
            cir.setReturnValue(TextureStorage.sunRiseSkin);
        }
    }
}
