package cam72cam.mod.render.cutter;

import net.minecraft.client.renderer.FaceInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockAndTintGetter;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CutQuadTest {
    private static final float[] BOX = {0, 1, 0, 1, 0, 1};

    private static CutQuad face(Direction side) {
        int[] data = new int[32];
        for (int i = 0; i < 4; i++) {
            var corner = FaceInfo.fromFacing(side).getVertexInfo(i);
            set(data, i, BOX[corner.xFace], BOX[corner.yFace], BOX[corner.zFace]);
        }
        return new CutQuad(data, -1, side, null, true, true);
    }

    private static void set(int[] data, int i, float x, float y, float z) {
        data[i * 8] = Float.floatToRawIntBits(x);
        data[i * 8 + 1] = Float.floatToRawIntBits(y);
        data[i * 8 + 2] = Float.floatToRawIntBits(z);
    }

    private static class Grid extends CutQuad.LightGrid {
        int reads;
        @Override void read(BlockAndTintGetter world, BlockPos p, int i) {
            reads++;
            int value = Math.floorMod(p.getX() * 7 + p.getY() * 3 + p.getZ() * 11, 16);
            packed[i] = value == 0 ? -1 : (value << 4) | ((15 - value) << 20);
            ambient[i] = value == 0 ? .2f : 1f;
        }
    }

    @Test
    void allFacesShareSamplesOnlyWithinOneBuild() {
        Grid grid = new Grid();
        float[] ao = new float[4];
        int[] light = new int[4];
        for (int pass = 0; pass < 2; pass++) {
            for (Direction side : Direction.values()) {
                grid.begin(BlockPos.ZERO, ao);
                face(side).interpolate(grid, 1, null, ao, light);
                for (int i = 0; i < 4; i++) {
                    assertTrue(ao[i] > 0 && ao[i] <= 1);
                    assertEquals(240, (light[i] & 255) + (light[i] >>> 16));
                }
            }
            assertEquals(26, grid.reads);
        }
        float[] next = new float[4];
        grid.begin(BlockPos.ZERO, next);
        face(Direction.UP).interpolate(grid, 1, null, next, light);
        assertEquals(35, grid.reads);
    }

    @Test
    void slopeVariesContinuouslyWithHeight() {
        Grid grid = new Grid() {
            @Override void read(BlockAndTintGetter world, BlockPos p, int i) {
                int y = p.getY();
                packed[i] = ((12 - y * 8) << 20) | ((4 + y * 8) << 4);
                ambient[i] = .5f + y * .5f;
            }
        };
        float[] ao = new float[4];
        int[] light = new int[4];
        grid.begin(BlockPos.ZERO, ao);
        CutQuad quad = face(Direction.UP);
        for (int i = 0; i <= 128; i++) {
            set(quad.getVertices(), 0, 0, i / 128f, 0);
            quad.interpolate(grid, 1, null, ao, light);
            assertEquals(.5f + i / 256f, ao[0], 1e-6f);
            assertEquals(64 + i, light[0] & 255);
            assertEquals(192 - i, light[0] >>> 16);
        }
    }

    @Test
    void coincidentVerticesMatchAcrossBlocksAndPaddedTriangles() {
        Grid grid = new Grid();
        BlockPos origin = new BlockPos(15, 15, -1);
        for (Direction side : Direction.values()) {
            for (Direction offset : Direction.values()) {
                if (side.getAxis() == offset.getAxis()) continue;
                for (int step = 0; step <= 32; step++) {
                    float h = step / 32f;
                    float x = offset.getStepX() == 0 ? h : (offset.getStepX() + 1) / 2f;
                    float y = offset.getStepY() == 0 ? h : (offset.getStepY() + 1) / 2f;
                    float z = offset.getStepZ() == 0 ? h : (offset.getStepZ() + 1) / 2f;
                    CutQuad a = face(side), b = face(side);
                    set(a.getVertices(), 0, x, y, z);
                    for (int i = 2; i < 4; i++) set(b.getVertices(), i, x - offset.getStepX(), y - offset.getStepY(), z - offset.getStepZ());
                    float[] left = new float[4], right = new float[4];
                    int[] l = new int[4], r = new int[4];
                    grid.begin(origin, left);
                    a.interpolate(grid, .8f, null, left, l);
                    grid.begin(origin.relative(offset), right);
                    b.interpolate(grid, .8f, null, right, r);
                    for (int i = 2; i < 4; i++) {
                        assertEquals(left[0], right[i], 1e-6f);
                        assertEquals(l[0], r[i]);
                    }
                }
            }
        }
    }
}
