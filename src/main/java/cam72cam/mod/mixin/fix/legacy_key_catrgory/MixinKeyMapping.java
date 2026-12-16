package cam72cam.mod.mixin.fix.legacy_key_catrgory;

import cam72cam.mod.input.Keyboard;
import net.minecraft.client.KeyMapping;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

public class MixinKeyMapping {
    @Mixin(KeyMapping.Category.class)
    public static class MixinCategory {
        @Shadow @Final
        private Identifier id;

        @Inject(method = "label", at = @At("HEAD"))
        private void label(CallbackInfoReturnable<Component> cir) {
            if (Keyboard.translations.containsKey(this.id)) {
                cir.setReturnValue(Component.translatable(Keyboard.translations.get(this.id)));
                cir.cancel();
            }
        }
    }
}
