package cam72cam.mod.mixin.feat.oversized_items;

import cam72cam.mod.item.ItemStack;
import cam72cam.mod.render.ItemRender;
import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.state.GuiItemRenderState;
import net.minecraft.client.renderer.item.TrackingItemStackRenderState;
import org.joml.Matrix3x2f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/**
 * Allow unlimited screen space for UMC Item model in Gui
 */
@Mixin(GuiItemRenderState.class)
public class MixinGuiItemRenderState {
    @Shadow @Final @Mutable
    private ScreenRectangle scissorArea;
    @Shadow @Final @Mutable
    private ScreenRectangle oversizedItemBounds;
    @Shadow @Final @Mutable
    private ScreenRectangle bounds;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void allowOversizedModel(String name, Matrix3x2f pose, TrackingItemStackRenderState state,
                                     int x, int y, ScreenRectangle scissor, CallbackInfo ci) {
        if (!(state.getModelIdentity() instanceof List<?> identity)
                || identity.stream().noneMatch(part -> part instanceof ItemStack stack
                   && ItemRender.hasSpecialModel(stack))) {
            return;
        }

        if (pose.determinant() == 0) {
            return;
        }

        Window window = Minecraft.getInstance().getWindow();
        ScreenRectangle viewport = new ScreenRectangle(0, 0, window.getGuiScaledWidth(), window.getGuiScaledHeight());
        ScreenRectangle area = viewport.transformMaxBounds(new Matrix3x2f(pose).invert());

        int maxSize = RenderSystem.getDevice().getMaxTextureSize() / window.getGuiScale();
        int width = Math.min(area.width() + 1, maxSize);
        int height = Math.min(area.height() + 1, maxSize);
        int left = Math.clamp(x + 8 - width / 2, area.left(), area.right() + 1 - width);
        int top = Math.clamp(y + 8 - height / 2, area.top(), area.bottom() + 1 - height);
        oversizedItemBounds = new ScreenRectangle(left, top, width, height);
        bounds = viewport;
        scissorArea = null;
        state.setAnimated();

        state.appendModelIdentityElement(new ScreenRectangle(left - x, top - y, width, height));
    }
}
