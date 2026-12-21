package cam72cam.mod.render.cutter;

import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;

/** Cut faces can share an edge without sharing the same projected bounding box. */
public final class CutQuad extends BakedQuad {
    private static final ThreadLocal<LightGrid> GRID = ThreadLocal.withInitial(LightGrid::new);

    CutQuad(int[] vertices, int tint, Direction face, TextureAtlasSprite sprite, boolean shade, boolean ao) {
        super(vertices, tint, face, sprite, shade, ao);
    }

    public void light(BlockAndTintGetter world, BlockPos pos, float[] brightness, int[] light) {
        LightGrid grid = GRID.get();
        grid.begin(pos, brightness);
        interpolate(grid, world.getShade(direction, isShade()), world, brightness, light);
    }

    void interpolate(LightGrid grid, float shade, BlockAndTintGetter world, float[] brightness, int[] light) {
        // Sample half a block outside the face, in block-centre coordinates. At a full
        // cube corner this averages the four exterior cells. A slope blends in depth too.
        for (int i = 0; i < 4; i++) {
            float x = coordinate(vertices[8 * i], direction.getStepX());
            float y = coordinate(vertices[8 * i + 1], direction.getStepY());
            float z = coordinate(vertices[8 * i + 2], direction.getStepZ());
            int x0 = Mth.floor(x), y0 = Mth.floor(y), z0 = Mth.floor(z);
            x -= x0;
            y -= y0;
            z -= z0;
            float ao = 0, block = 0, sky = 0, weight = 0;
            for (int corner = 0; corner < 8; corner++) {
                int dx = corner & 1, dy = (corner >> 1) & 1, dz = corner >> 2;
                float w = (dx == 0 ? 1 - x : x) * (dy == 0 ? 1 - y : y) * (dz == 0 ? 1 - z : z);
                if (w == 0) continue;
                int index = grid.sample(world, x0 + dx, y0 + dy, z0 + dz);
                ao += grid.ambient[index] * w;
                int value = grid.packed[index];
                // Opaque cells still occlude, but must not replace missing light with
                // this particular block's centre light. That would reintroduce seams.
                if (value < 0) continue;
                weight += w;
                block += (value & 255) * w;
                sky += (value >>> 16) * w;
            }
            brightness[i] = shade * ao;
            light[i] = weight == 0 ? 0 : Math.round(block / weight) | (Math.round(sky / weight) << 16);
        }
    }

    private static float coordinate(int bits, int step) {
        return Mth.clamp(Float.intBitsToFloat(bits), 0, 1) + (step - 1) * .5f;
    }

    // Vanilla allocates one AO output array per tesselateWithAO call. Use its identity
    // as the lifetime of this 3x3x3 cache. No level, section or block entity is retained.
    static class LightGrid {
        final int[] packed = new int[27];
        final float[] ambient = new float[27];
        private final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        private float[] batch;
        private int valid;
        int x, y, z;

        void begin(BlockPos pos, float[] batch) {
            if (batch != this.batch || x != pos.getX() || y != pos.getY() || z != pos.getZ()) {
                this.batch = batch;
                x = pos.getX();
                y = pos.getY();
                z = pos.getZ();
                valid = 0;
            }
        }

        int sample(BlockAndTintGetter world, int dx, int dy, int dz) {
            int i = 13 + dx + 3 * dy + 9 * dz;
            if ((valid & (1 << i)) == 0) {
                read(world, cursor.set(x + dx, y + dy, z + dz), i);
                valid |= 1 << i;
            }
            return i;
        }

        void read(BlockAndTintGetter world, BlockPos pos, int i) {
            BlockState state = world.getBlockState(pos);
            ambient[i] = state.getShadeBrightness(world, pos);
            int value = LevelRenderer.getLightColor(world, state, pos);
            packed[i] = value == 0 && state.getLightBlock(world, pos) >= 15 ? -1 : value;
        }
    }
}
