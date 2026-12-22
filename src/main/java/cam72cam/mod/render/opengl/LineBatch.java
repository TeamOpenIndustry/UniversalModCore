package cam72cam.mod.render.opengl;

import cam72cam.mod.math.Vec3d;
import cam72cam.mod.util.With;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import org.lwjgl.opengl.GL11;

import java.util.Arrays;

/**
 * A batch of independent, untextured one-pixel line segments.
 * Use on the render thread. For large world coordinates, use positions relative to a local origin
 * and translate the render state by that origin.
 */
public final class LineBatch {
    private static final int COORDINATES_PER_LINE = 6;

    private float[] positions = new float[64 * COORDINATES_PER_LINE];
    private int[] colors = new int[64];
    private int lineCount;

    /** Appends a line with the same RGBA color at both endpoints. Components are in [0, 1]. */
    public LineBatch line(Vec3d start, Vec3d end, double red, double green, double blue, double alpha) {
        return line(start.x, start.y, start.z, end.x, end.y, end.z, red, green, blue, alpha);
    }

    /** Appends a line with the same RGBA color at both endpoints. Components are in [0, 1]. */
    public LineBatch line(double x1, double y1, double z1, double x2, double y2, double z2,
                          double red, double green, double blue, double alpha) {
        if (lineCount == colors.length) {
            int capacity = colors.length * 2;
            positions = Arrays.copyOf(positions, capacity * COORDINATES_PER_LINE);
            colors = Arrays.copyOf(colors, capacity);
        }

        int offset = lineCount * COORDINATES_PER_LINE;
        positions[offset] = (float) x1;
        positions[offset + 1] = (float) y1;
        positions[offset + 2] = (float) z1;
        positions[offset + 3] = (float) x2;
        positions[offset + 4] = (float) y2;
        positions[offset + 5] = (float) z2;
        colors[lineCount] = colorByte(alpha) << 24 | colorByte(red) << 16 | colorByte(green) << 8 | colorByte(blue);
        lineCount++;
        return this;
    }

    private static int colorByte(double component) {
        return (int) Math.round(Math.max(0, Math.min(1, component)) * 255);
    }

    /**
     * Submits all lines currently in this batch. The render state supplies transforms, depth and
     * blending. Each line supplies its own color.
     */
    public void draw(RenderState state) {
        if (lineCount == 0) {
            return;
        }

        RenderState lineState = state.clone().texture(Texture.NO_TEXTURE);
        lineState.color = null;
        lineState.lightmap = null;

        if (lineState.getStage() == RenderContext.Stage.ENTITY) {
            // Existing entries are append-only. Capture the size and arrays at submission time.
            float[] submittedPositions = positions;
            int[] submittedColors = colors;
            int submittedCount = lineCount;
            RenderContext.addDeferred(() -> render(lineState, submittedPositions, submittedColors, submittedCount));
        } else {
            render(lineState, positions, colors, lineCount);
        }
    }

    private static void render(RenderState state, float[] positions, int[] colors, int lineCount) {
        ShaderInstance previousShader = RenderSystem.getShader();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        try (With ctx = RenderContext.apply(state)) {
            float previousWidth = GL11.glGetFloat(GL11.GL_LINE_WIDTH);
            GL11.glLineWidth(1);
            try {
                BufferBuilder builder = Tesselator.getInstance()
                        .begin(VertexFormat.Mode.DEBUG_LINES, DefaultVertexFormat.POSITION_COLOR);
                for (int i = 0; i < lineCount; i++) {
                    int offset = i * COORDINATES_PER_LINE;
                    int color = colors[i];
                    builder.addVertex(positions[offset], positions[offset + 1], positions[offset + 2]).setColor(color);
                    builder.addVertex(positions[offset + 3], positions[offset + 4], positions[offset + 5]).setColor(color);
                }
                BufferUploader.draw(builder.buildOrThrow());
            } finally {
                GL11.glLineWidth(previousWidth);
            }
        } finally {
            RenderSystem.setShader(() -> previousShader);
        }
    }
}
