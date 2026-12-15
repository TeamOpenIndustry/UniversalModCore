package cam72cam.mod.mixin.fix.direct_draw_call;

import cam72cam.mod.render.opengl.RenderContext;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.framegraph.FrameGraphBuilder;
import com.mojang.blaze3d.framegraph.FramePass;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LevelTargetBundle;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
public class MixinLevelRenderer {
    @Shadow @Final
    private LevelTargetBundle targets;

    // Flush after clouds and before weather particles
    @Inject(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/LevelRenderer;addWeatherPass(Lcom/mojang/blaze3d/framegraph/FrameGraphBuilder;Lnet/minecraft/world/phys/Vec3;FLcom/mojang/blaze3d/buffers/GpuBufferSlice;Lorg/joml/Matrix4f;Lnet/minecraft/client/Camera;)V"))
    public void renderDeferred(GraphicsResourceAllocator p_361796_, DeltaTracker p_348530_, boolean p_109603_,
                               Camera p_109604_, Matrix4f p_254120_, Matrix4f p_323920_, GpuBufferSlice p_425977_,
                               Vector4f p_425544_, boolean p_426302_, CallbackInfo ci,
                               @Local FrameGraphBuilder builder) {
        FramePass pass = builder.addPass("UMC deferred");
        targets.main = pass.readsAndWrites(targets.main);
        // For Fabulous
        if (targets.particles != null) pass.reads(targets.particles);
        if (targets.clouds != null) pass.reads(targets.clouds);
        if (targets.weather != null) pass.reads(targets.weather);
        pass.executes(RenderContext::flushDeferred);
    }
}
