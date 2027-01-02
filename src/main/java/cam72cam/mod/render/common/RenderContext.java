package cam72cam.mod.render.common;

import cam72cam.mod.render.opengl.RenderState;
import cam72cam.mod.util.With;

public abstract class RenderContext {
    private static RenderContext instance;

    public static RenderContext get() {
        return instance;
    }

    public static void set(RenderContext instance) {
        RenderContext.instance = instance;
    }

    /**
     * Apply the given state to global GL state
     * @param state RenderState of given context
     * @return Restorer of the state
     */
    public abstract With apply(RenderState state);

    public enum Stage {
        BLOCK,

        ENTITY,

        ITEM_SPRITE_TEX,
        ITEM_IN_WORLD,
        ITEM_IN_GUI,

        GUI,

        OVERLAY,      //Mouseover...
        OVERLAY_TEXT, //Name plates...

        NONE
    }
}
