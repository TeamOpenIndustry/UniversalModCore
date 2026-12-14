package cam72cam.mod.mixin.feat.pipeline_access;

import cam72cam.mod.render.opengl.VBO;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.opengl.GlBuffer;
import com.mojang.blaze3d.opengl.GlCommandEncoder;
import com.mojang.blaze3d.opengl.VertexArrayCache;
import com.mojang.blaze3d.vertex.VertexFormat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(GlCommandEncoder.class)
public class MixinGlCommandEncoder {
    @WrapOperation(method = "drawFromBuffers", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/opengl/VertexArrayCache;bindVertexArray(Lcom/mojang/blaze3d/vertex/VertexFormat;Lcom/mojang/blaze3d/opengl/GlBuffer;)V"))
    private void bindFloatVertexArray(VertexArrayCache cache, VertexFormat format, GlBuffer buffer, Operation<Void> original) {
        if (!VBO.Binding.tryBindingProxied(format, buffer)) {
            original.call(cache, format, buffer);
        }
    }
}
