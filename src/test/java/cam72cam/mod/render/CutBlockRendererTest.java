package cam72cam.mod.render;

import cam72cam.mod.math.Plane;
import cam72cam.mod.math.Vec3d;
import cam72cam.mod.render.cutter.ClipVertex;
import cam72cam.mod.render.cutter.Polygon;
import junit.framework.TestCase;
import net.minecraft.block.Block;
import net.minecraft.block.BlockOldLog;
import net.minecraft.block.BlockStairs;
import net.minecraft.block.BlockStoneSlab;

import java.util.List;

public class CutBlockRendererTest extends TestCase {
    private static final Vec3d OFFSET = new Vec3d(33, -8, -124);

    public void testLocalTextureCoordinates() {
        for (double min : new double[]{OFFSET.x, OFFSET.y, OFFSET.z}) {
            assertEquals(0, CutBlockRenderer.local(min - .001, min, min + .5), 0);
            assertEquals(.25, CutBlockRenderer.local(min + .125, min, min + .5), 0);
            assertEquals(1, CutBlockRenderer.local(min + .501, min, min + .5), 0);
        }
    }

    public void testClosedCuts() {
        Block log = new BlockOldLog();
        checkCuts(log, 2, 1);
        checkCuts(new BlockStoneSlab(false), 0, .5);
        checkCuts(new BlockStoneSlab(false), 8, .5);
        checkCuts(new BlockStoneSlab(true), 0, 1);
        Block stairs = new BlockStairs(log, 0) {};
        for (int i = 0; i < 8; i++) checkCuts(stairs, i, .75);
    }

    private void checkCuts(Block block, int meta, double volume) {
        assertEquals(volume, volume(block, meta, null), 1e-6);
        for (Vec3d normal : new Vec3d[]{new Vec3d(0, 1, 0), new Vec3d(1, 0, 0), new Vec3d(0, 0, 1),
                new Vec3d(1, 1, 0), new Vec3d(1, -1, 1), new Vec3d(.1, -1, .27)}) {
            for (double t : new double[]{0, .25, .5, .75, 1}) {
                Plane plane = new Plane(OFFSET.add(t, t, t), normal);
                assertEquals(volume, volume(block, meta, plane) + volume(block, meta, plane.flip()), 1e-6);
            }
        }
    }

    private double volume(Block block, int meta, Plane plane) {
        double volume = 0;
        Vec3d area = new Vec3d(0, 0, 0);
        for (Polygon face : CutBlockRenderer.geometry(block, meta, OFFSET, OFFSET.add(1, 1, 1), plane)) {
            List<ClipVertex> vertices = face.getVertices();
            assertEquals(4, vertices.size());
            Vec3d a = vertices.get(0).pos;
            for (int i = 1; i <= 2; i++) {
                Vec3d cross = vertices.get(i).pos.subtract(a).crossProduct(vertices.get(i + 1).pos.subtract(a));
                assertTrue("inverted face", cross.dotProduct(face.getNormal()) >= -1e-8);
                area = area.add(cross);
                volume += a.subtract(OFFSET).dotProduct(cross) / 6;
            }
        }
        assertEquals("open cut", 0, area.length(), 1e-6);
        return volume;
    }
}
