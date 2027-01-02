package cam72cam.mod.render.opengl;

import cam72cam.mod.math.Vec3d;
import cam72cam.mod.render.common.RenderContext;
import cam72cam.mod.util.With;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import org.lwjgl.opengl.GL11;

import java.util.Arrays;

/**
 * A batch of independent, untextured one-pixel line segments.
 * Use on the render thread. For large world coordinates, use positions relative to a local origin
 * and translate the render state by that origin.
 */
public final class LineBatch {
    private static final int COORDINATES_PER_LINE = 6;

    private static Tessellator tessellator;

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

        RenderState lineState = state.clone()
                .texture(Texture.NO_TEXTURE).normals(null).specular(null)
                .lighting(false).lightmap(1, 1).alpha_test(false).color(1, 1, 1, 1);

        if (tessellator == null) {
            tessellator = new Tessellator(1024);
        }

        try (With ctx = RenderContext.get().apply(lineState)) {
            float previousWidth = GL11.glGetFloat(GL11.GL_LINE_WIDTH);
            GL11.glLineWidth(1);
            try {
                BufferBuilder builder = tessellator.getBuffer();
                builder.begin(GL11.GL_LINES, DefaultVertexFormats.POSITION_COLOR);

                for (int i = 0; i < lineCount; i++) {
                    int offset = i * COORDINATES_PER_LINE;
                    int color = colors[i];
                    int red = (color >>> 16) & 255;
                    int green = (color >>> 8) & 255;
                    int blue = color & 255;
                    int alpha = color >>> 24;
                    builder.pos(positions[offset], positions[offset + 1], positions[offset + 2])
                            .color(red, green, blue, alpha).endVertex();
                    builder.pos(positions[offset + 3], positions[offset + 4], positions[offset + 5])
                            .color(red, green, blue, alpha).endVertex();
                }

                tessellator.draw();
            } finally {
                GL11.glLineWidth(previousWidth);
            }
        }
    }
}
