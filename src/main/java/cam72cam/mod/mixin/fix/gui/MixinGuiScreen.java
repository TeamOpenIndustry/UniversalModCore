package cam72cam.mod.mixin.fix.gui;

import cam72cam.mod.event.ClientEvents;
import net.minecraft.client.gui.GuiScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GuiScreen.class)
public abstract class MixinGuiScreen {
    @Inject(method = "handleMouseInput", at = @At("HEAD"), cancellable = true, require = 1)
    private void umc$guiMouseInput(CallbackInfo ci) {
        if (!ClientEvents.onGuiInput((GuiScreen) (Object) this)) ci.cancel();
    }
}
