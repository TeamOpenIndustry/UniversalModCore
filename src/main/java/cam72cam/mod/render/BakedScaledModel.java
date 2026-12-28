package cam72cam.mod.render;

import net.minecraft.block.BlockState;
import net.minecraft.client.renderer.Matrix4f;
import net.minecraft.client.renderer.TransformationMatrix;
import net.minecraft.client.renderer.model.BakedQuad;
import net.minecraft.client.renderer.model.IBakedModel;
import net.minecraft.client.renderer.model.ItemOverrideList;
import cam72cam.mod.render.cutter.MeshPlaneCutter;
import cam72cam.mod.math.Plane;
import cam72cam.mod.render.cutter.BakedQuadAdapter;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.Direction;
import net.minecraftforge.client.model.QuadTransformer;
import util.Matrix4;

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
        Matrix4f mat = new Matrix4f(new float[] {
                (float) transform.m00,
                (float) transform.m01,
                (float) transform.m02,
                (float) transform.m03,
                (float) transform.m10,
                (float) transform.m11,
                (float) transform.m12,
                (float) transform.m13,
                (float) transform.m20,
                (float) transform.m21,
                (float) transform.m22,
                (float) transform.m23,
                (float) transform.m30,
                (float) transform.m31,
                (float) transform.m32,
                (float) transform.m33
        });
        return new QuadTransformer(new TransformationMatrix(mat)).processMany(quads);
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
    public boolean func_230044_c_() {
        return false;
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