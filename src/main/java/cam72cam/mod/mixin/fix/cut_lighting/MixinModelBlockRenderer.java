package cam72cam.mod.mixin.fix.cut_lighting;

import cam72cam.mod.render.cutter.CutQuad;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ModelBlockRenderer.class)
public class MixinModelBlockRenderer {
    // NeoForge returns true when the lighting arrays are ready. Leave flat faces and other models alone.
    @ModifyExpressionValue(method = "renderModelFaceAO", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/neoforged/neoforge/client/ClientHooks;calculateFaceWithoutAO(Lnet/minecraft/world/level/BlockAndTintGetter;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;Lnet/minecraft/client/renderer/block/model/BakedQuad;Z[F[I)Z"))
    private boolean umc$lightCutFace(boolean ready, @Local BakedQuad quad,
                                       @Local(argsOnly = true) BlockAndTintGetter world, @Local(argsOnly = true) BlockPos pos,
                                       @Local(argsOnly = true) ModelBlockRenderer.AmbientOcclusionFace ao) {
        if (ready || !(quad instanceof CutQuad cut)) return ready;
        cut.light(world, pos, ao.brightness, ao.lightmap);
        return true;
    }
}
