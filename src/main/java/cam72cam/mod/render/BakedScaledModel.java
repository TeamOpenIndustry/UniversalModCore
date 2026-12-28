package cam72cam.mod.render;

import cam72cam.mod.render.cutter.MeshPlaneCutter;
import cam72cam.mod.math.Plane;
import cam72cam.mod.render.cutter.BakedQuadAdapter;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.client.renderer.block.model.ItemCameraTransforms;
import net.minecraft.client.renderer.block.model.ItemOverrideList;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.vertex.VertexFormat;
import net.minecraft.util.EnumFacing;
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
    private final Map<EnumFacing, List<BakedQuad>> quadCache = new HashMap<>();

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
    public List<BakedQuad> getQuads(IBlockState state, EnumFacing side, long rand) {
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

    private List<BakedQuad> cut(IBlockState state, long rand) {
        List<BakedQuad> all = new ArrayList<>(source.getQuads(state, null, rand));
        for (EnumFacing dir : EnumFacing.values()) {
            all.addAll(source.getQuads(state, dir, rand));
        }
        return MeshPlaneCutter.cut(transformQuads(all), plane, new BakedQuadAdapter());
    }

    private List<BakedQuad> transformQuads(List<BakedQuad> quads) {
        List<BakedQuad> result = new ArrayList<>(quads.size());

        for (BakedQuad quad : quads) {
            int[] newData = Arrays.copyOf(quad.getVertexData(), quad.getVertexData().length);
            VertexFormat format = quad.getFormat();

            for (int i = 0; i < 4; i++) {
                int j = format.getIntegerSize() * i;
                Vector3f vec = new Vector3f(
                        Float.intBitsToFloat(newData[j]),
                        Float.intBitsToFloat(newData[j + 1]),
                        Float.intBitsToFloat(newData[j + 2])
                );
                transform.apply(vec);
                newData[j]     = Float.floatToRawIntBits(vec.x);
                newData[j + 1] = Float.floatToRawIntBits(vec.y);
                newData[j + 2] = Float.floatToRawIntBits(vec.z);
            }

            result.add(new BakedQuad(
                    newData,
                    quad.getTintIndex(),
                    quad.getFace(),
                    quad.getSprite(),
                    quad.shouldApplyDiffuseLighting(),
                    quad.getFormat()
            ));
        }

        return result;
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

    public ItemCameraTransforms getItemCameraTransforms() { return ItemCameraTransforms.DEFAULT; }

    @Override
    public ItemOverrideList getOverrides() {
        return source.getOverrides();
    }

}