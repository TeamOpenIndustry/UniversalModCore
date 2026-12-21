package cam72cam.mod.mixin.fix.entity_tracking;

import cam72cam.mod.entity.EntityPool;
import net.minecraft.world.chunk.Chunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Chunk.class)
public abstract class MixinChunk {
    // Forge 1.7.10 only posts ChunkDataEvent.Load on the asynchronous load path.
    @Inject(method = "onChunkLoad", at = @At("HEAD"), require = 1)
    private void umc$filterPooledEntities(CallbackInfo ci) {
        EntityPool.filterChunkCopies((Chunk) (Object) this);
    }
}
