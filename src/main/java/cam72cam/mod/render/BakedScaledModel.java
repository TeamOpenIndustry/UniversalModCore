package cam72cam.mod.render;

import cam72cam.mod.math.Vec3d;
import net.minecraft.block.BlockState;
import net.minecraft.client.renderer.model.BakedQuad;
import net.minecraft.client.renderer.model.IBakedModel;
import net.minecraft.client.renderer.model.ItemOverrideList;
import cam72cam.mod.render.cutter.MeshPlaneCutter;
import cam72cam.mod.math.Plane;
import cam72cam.mod.render.cutter.BakedQuadAdapter;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.vertex.VertexFormat;
import net.minecraft.util.Direction;
import util.Matrix4;

import javax.vecmath.Vector3f;
import java.util.*;

/**
 * Internal class to scale an existing Baked Model
 *
 * Do not use directly
 */
class BakedScaledModel implements IBakedModel {
    // I know this is evil and I love it :D

    private final Matrix4 transform;
    private final IBakedModel source;
    private final Plane plane;
    private final Map<Direction, List<BakedQuad>> quadCache = new HashMap<>();

    private final Random quadRand = new Random(42L);

    public BakedScaledModel(IBakedModel source, Matrix4 transform) {
        this(source, transform, null);
    }

    public BakedScaledModel(IBakedModel source, float height) {
        this(source, new Matrix4().scale(1, height, 1));
    }

    public BakedScaledModel(IBakedModel source, Matrix4 transform, Plane plane) {
        this.source = source;
        this.transform = transform;
        this.plane = plane;
    }

    @Override
    public List<BakedQuad> getQuads(BlockState state, Direction side, Random rand) {
        // Cut surfaces are not necessarily on a block boundary. Emit them once as
        // unculled geometry; the renderer may build a new wrapper for each side.
        if (plane != null && side != null) return Collections.emptyList();
        List<BakedQuad> quads = quadCache.get(side);
        if (quads == null) {
            quads = plane == null ? transformQuads(source.getQuads(state, side, rand)) : cut(state, rand);
            quadCache.put(side, quads);
        }
        return quads;
    }

    private List<BakedQuad> cut(BlockState state, Random rand) {
        List<BakedQuad> all = new ArrayList<>(source.getQuads(state, null, rand));
        for (Direction dir : Direction.values()) {
            all.addAll(source.getQuads(state, dir, rand));
        }
        return MeshPlaneCutter.cut(transformQuads(all), plane, new BakedQuadAdapter());
    }

    private List<BakedQuad> transformQuads(List<BakedQuad> quads) {
        // We can't use QuadTransformer here yet.  It's buggy in 1.14.4
        List<BakedQuad> altered = new ArrayList<>();
        for (BakedQuad quad : quads) {
            int[] newData = Arrays.copyOf(quad.getVertexData(), quad.getVertexData().length);

            VertexFormat format = quad.getFormat();

            for (int i = 0; i < 4; ++i) {
                int j = format.getIntegerSize() * i;
                Vec3d vec = new Vec3d(
                        Float.intBitsToFloat(newData[j]),
                        Float.intBitsToFloat(newData[j + 1]),
                        Float.intBitsToFloat(newData[j + 2])
                );
                vec = transform.apply(vec);

                newData[j] = Float.floatToRawIntBits((float) vec.x);
                newData[j + 1] = Float.floatToRawIntBits((float) vec.y);
                newData[j + 2] = Float.floatToRawIntBits((float) vec.z);
            }

            altered.add(new BakedQuad(
                    newData,
                    quad.getTintIndex(),
                    quad.getFace(),
                    quad.getSprite(),
                    quad.shouldApplyDiffuseLighting(),
                    quad.getFormat()
            ));
        }
        return altered;
    }

    @Override
    public boolean isAmbientOcclusion() {
        return source.isAmbientOcclusion();
    }

    @Override
    public boolean isGui3d() {
        return source.isGui3d();
    }

    @Override
    public boolean isBuiltInRenderer() {
        return source.isBuiltInRenderer();
    }

    @Override
    public TextureAtlasSprite getParticleTexture() {
        return source.getParticleTexture();
    }

    @Override
    public ItemOverrideList getOverrides() {
        return source.getOverrides();
    }

}