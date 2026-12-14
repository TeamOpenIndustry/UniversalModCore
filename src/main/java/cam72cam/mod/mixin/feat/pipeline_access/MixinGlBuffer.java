package cam72cam.mod.mixin.feat.pipeline_access;

import cam72cam.mod.mixin.accessor.AGlBuffer;
import com.mojang.blaze3d.opengl.GlBuffer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(GlBuffer.class)
public class MixinGlBuffer implements AGlBuffer {
    @Shadow @Final
    protected int handle;

    public int getHandle() {
        return handle;
    }
}
