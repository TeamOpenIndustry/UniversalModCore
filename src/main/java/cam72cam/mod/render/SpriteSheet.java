package cam72cam.mod.render;

import cam72cam.mod.render.opengl.DirectDraw;
import cam72cam.mod.render.opengl.RenderState;
import cam72cam.mod.resource.Identifier;
import com.mojang.blaze3d.opengl.GlDevice;
import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.opengl.GlTexture;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.*;
import org.lwjgl.opengl.GL30;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * A custom sprite sheet which can span multiple texture sheets
 */
public class SpriteSheet {
    public final int spriteSize;
    private final Map<Identifier, SpriteInfo> sprites = new HashMap<>();
    private final List<SpriteInfo> unallocated = new ArrayList<>();
    private GpuTextureView view;

    /**
     * sprite width/height in px
     */
    public SpriteSheet(int spriteSize) {
        this.spriteSize = spriteSize;
    }

    /**
     * Create new blank sheet and add slots to unallocated
     */
    private void allocateSheet() {
        int sheetSize = Math.min(1024, RenderSystem.getDevice().getMaxTextureSize());
        GpuTexture tex = RenderSystem.getDevice().createTexture("UMC",
                                                                GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_COPY_SRC | GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_RENDER_ATTACHMENT,
                                                                TextureFormat.RGBA8, sheetSize, sheetSize, 1, 1);
        tex.setTextureFilter(FilterMode.NEAREST, FilterMode.NEAREST, false);
        tex.setAddressMode(AddressMode.CLAMP_TO_EDGE, AddressMode.CLAMP_TO_EDGE);
        this.view = RenderSystem.getDevice().createTextureView(tex);

        for (int uPx = 0; uPx < sheetSize; uPx += spriteSize) {
            for (int vPx = 0; vPx < sheetSize; vPx += spriteSize) {
                float u = uPx / (float) sheetSize;
                float uMax = (uPx + spriteSize) / (float) sheetSize;
                float v = vPx / (float) sheetSize;
                float vMax = (vPx + spriteSize) / (float) sheetSize;
                unallocated.add(new SpriteInfo(u, uMax, uPx, v, vMax, vPx, view, sheetSize));
            }
        }
    }

    /**
     * Allocate a slot in the sheet and write pixels to it
     */
    public void setSprite(Identifier id, ByteBuffer pixels) {
        if (!sprites.containsKey(id)) {
            if (unallocated.isEmpty()) {
                allocateSheet();
            }
            sprites.put(id, unallocated.removeFirst());
        }
        SpriteInfo sprite = sprites.get(id);
        //Pixels are tightly packed RGBA, upload them straight into this sprite's slot in the sheet
        RenderSystem.getDevice().createCommandEncoder().writeToTexture(sprite.view.texture(),
                                                                       pixels.asIntBuffer(), NativeImage.Format.RGBA,
                                                                       0, 0, sprite.uPx, sprite.vPx, spriteSize, spriteSize);
    }

    /**
     * Allocate a slot in the sheet and copy from an existing sheet
     */
    void copySprite(Identifier id, GpuTexture source) {
        if (!sprites.containsKey(id)) {
            if (unallocated.isEmpty()) {
                allocateSheet();
            }
            sprites.put(id, unallocated.removeFirst());
        }
        SpriteInfo sprite = sprites.get(id);
        GlDevice device = (GlDevice) RenderSystem.getDevice();
        int prevRead = GlStateManager.getFrameBuffer(GL30.GL_READ_FRAMEBUFFER);
        int prevDraw = GlStateManager.getFrameBuffer(GL30.GL_DRAW_FRAMEBUFFER);
        int prevTex = GL30.glGetInteger(GL30.GL_TEXTURE_BINDING_2D);
        int readFbo = ((GlTexture) source).getFbo(device.directStateAccess(), null);

        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, readFbo);
        GlStateManager._bindTexture(((GlTexture) sprite.view.texture()).glId());
        GL30.glCopyTexSubImage2D(GL30.GL_TEXTURE_2D, 0, sprite.uPx, sprite.vPx, 0, 0, spriteSize, spriteSize);

        GlStateManager._bindTexture(prevTex);
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, prevRead);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, prevDraw);
    }

    /**
     * Render the sprite represented by id (skip if unknown)
     */
    public void renderSprite(Identifier id, RenderState state) {
        SpriteInfo sprite = sprites.get(id);
        if (sprite == null) {
            return;
        }
        state.texture(() -> sprite.view)
                .rotate(180, 1, 0, 0)
                .translate(0, -1, 0);
        DirectDraw buffer = new DirectDraw();
        buffer.vertex(0, 0, 0).color(1, 1, 1, 1).uv(sprite.uMin, sprite.vMin);
        buffer.vertex(0, 1, 0).color(1, 1, 1, 1).uv(sprite.uMin, sprite.vMax);
        buffer.vertex(1, 1, 0).color(1, 1, 1, 1).uv(sprite.uMax, sprite.vMax);
        buffer.vertex(1, 0, 0).color(1, 1, 1, 1).uv(sprite.uMax, sprite.vMin);
        buffer.draw(state);
    }

    /**
     * Remove a sprite from the sheet (does not reduce used GPU memory yet)
     */
    public void freeSprite(Identifier id) {
        unallocated.add(sprites.remove(id));
        // TODO shrink number of sheets?
    }

    private static class SpriteInfo {
        final float uMin;
        final float uMax;
        final int uPx;
        final float vMin;
        final float vMax;
        final int vPx;
        final GpuTextureView view;
        private final int sheetSize;

        private SpriteInfo(float u, float uMax, int uPx, float v, float vMax, int vPx, GpuTextureView view, int sheetSize) {
            this.uMin = u;
            this.uMax = uMax;
            this.uPx = uPx;
            this.vMin = v;
            this.vMax = vMax;
            this.vPx = vPx;
            this.view = view;
            this.sheetSize = sheetSize;
        }
    }
}
