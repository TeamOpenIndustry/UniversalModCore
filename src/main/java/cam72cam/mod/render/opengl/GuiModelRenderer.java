package cam72cam.mod.render.opengl;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.gui.render.state.pip.PictureInPictureRenderState;
import net.minecraft.client.renderer.MultiBufferSource;
import net.neoforged.neoforge.client.event.RegisterPictureInPictureRenderersEvent;

import java.util.ArrayList;
import java.util.List;

public final class GuiModelRenderer extends PictureInPictureRenderer<GuiModelRenderer.Batch> {
    public record Batch(int x0, int y0, int x1, int y1, float scale,
                 ScreenRectangle scissorArea, ScreenRectangle bounds,
                 List<Runnable> draws)
            implements PictureInPictureRenderState {
        Batch(GuiGraphics graphics) {
            this(graphics.guiWidth(), graphics.guiHeight(), graphics.peekScissorStack(), new ArrayList<>());
        }

        Batch(int width, int height, ScreenRectangle scissorArea, List<Runnable> draws) {
            this(0, 0, width, height, 1,
                 scissorArea, PictureInPictureRenderState.getBounds(0, 0, width, height, scissorArea),
                 draws);
        }
    }

    private GuiModelRenderer(MultiBufferSource.BufferSource buffers) {
        super(buffers);
    }

    public static void register(RegisterPictureInPictureRenderersEvent event) {
        event.register(Batch.class, GuiModelRenderer::new);
    }

    @Override
    public Class<Batch> getRenderStateClass() {
        return Batch.class;
    }

    @Override
    protected void renderToTexture(Batch batch, PoseStack pose) {
        // Each draw carries its own top-left GUI transform, including all group modifiers.
        batch.draws().forEach(Runnable::run);
    }

    @Override
    protected String getTextureLabel() {
        return "UMC In-Gui model";
    }
}
