package cam72cam.mod.mixin.accessor;

import com.mojang.blaze3d.opengl.GlBuffer;

public interface AGlBuffer {
    int getHandle();

    static AGlBuffer from(GlBuffer glBuffer) {
        return (AGlBuffer) glBuffer;
    }
}
