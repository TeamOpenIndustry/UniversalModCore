package cam72cam.mod.render;

import cam72cam.mod.math.Vec3d;
import cam72cam.mod.render.cutter.ClipVertex;
import cam72cam.mod.render.cutter.Polygon;
import cam72cam.mod.util.Facing;
import net.minecraft.block.Block;
import net.minecraft.client.renderer.RenderBlocks;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;

import java.util.List;

/** Capture the native four AO samples per face without emitting a second, uncut cube. */
final class CutBlockLighting extends RenderBlocks {
    // RenderBlocks emits TL, BL, BR, TR in a different world-space order on each face.
    // Store by increasing (x,z) on Y faces, (x,y) on Z faces, (z,y) on X faces.
    private static final int[][] CORNERS = {
            {2, 0, 1, 3}, {3, 1, 0, 2}, {2, 3, 1, 0},
            {2, 0, 1, 3}, {3, 2, 0, 1}, {1, 0, 2, 3}
    };
    private final int[] light = new int[24];
    private final float[] shade = new float[24];
    private final int meta;

    CutBlockLighting(int meta) {
        this.meta = meta;
    }

    void sample(Block block, IBlockAccess world, int x, int y, int z, List<Polygon> quads) {
        blockAccess = world;
        renderAllFaces = true;
        renderMinX = renderMinY = renderMinZ = 1;
        renderMaxX = renderMaxY = renderMaxZ = 0;
        for (Polygon face : quads) {
            for (ClipVertex vertex : face.getVertices()) {
                Vec3d p = vertex.pos;
                renderMinX = Math.min(renderMinX, p.x);
                renderMinY = Math.min(renderMinY, p.y);
                renderMinZ = Math.min(renderMinZ, p.z);
                renderMaxX = Math.max(renderMaxX, p.x);
                renderMaxY = Math.max(renderMaxY, p.y);
                renderMaxZ = Math.max(renderMaxZ, p.z);
            }
        }
        // Use full corner samples. Partial AO would interpolate once here and again at emission.
        renderStandardBlockWithAmbientOcclusion(block, x, y, z, 1, 1, 1);
    }

    @Override public IIcon getBlockIcon(Block block, IBlockAccess world, int x, int y, int z, int side) {
        return getBlockIconFromSideAndMetadata(block, side, meta);
    }
    @Override public void renderFaceYNeg(Block b, double x, double y, double z, IIcon icon) { capture(0); }
    @Override public void renderFaceYPos(Block b, double x, double y, double z, IIcon icon) { capture(1); }
    @Override public void renderFaceZNeg(Block b, double x, double y, double z, IIcon icon) { capture(2); }
    @Override public void renderFaceZPos(Block b, double x, double y, double z, IIcon icon) { capture(3); }
    @Override public void renderFaceXNeg(Block b, double x, double y, double z, IIcon icon) { capture(4); }
    @Override public void renderFaceXPos(Block b, double x, double y, double z, IIcon icon) { capture(5); }

    private void capture(int side) {
        int[] c = CORNERS[side];
        int base = side * 4;
        light[base + c[0]] = brightnessTopLeft;
        light[base + c[1]] = brightnessBottomLeft;
        light[base + c[2]] = brightnessBottomRight;
        light[base + c[3]] = brightnessTopRight;
        shade[base + c[0]] = colorRedTopLeft;
        shade[base + c[1]] = colorRedBottomLeft;
        shade[base + c[2]] = colorRedBottomRight;
        shade[base + c[3]] = colorRedTopRight;
    }

    float apply(Tessellator tess, Facing side, Vec3d p) {
        double u = side == Facing.WEST || side == Facing.EAST ? p.z : p.x;
        double v = side == Facing.DOWN || side == Facing.UP ? p.z : p.y;
        double a = (1 - u) * (1 - v), b = u * (1 - v), c = (1 - u) * v, d = u * v;
        int i = side.ordinal() * 4;
        tess.setBrightness(mixAoBrightness(light[i], light[i + 1], light[i + 2], light[i + 3], a, b, c, d));
        return (float) (shade[i] * a + shade[i + 1] * b + shade[i + 2] * c + shade[i + 3] * d);
    }
}
