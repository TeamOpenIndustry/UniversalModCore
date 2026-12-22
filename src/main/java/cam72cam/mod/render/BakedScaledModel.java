package cam72cam.mod.render;

import com.mojang.math.Transformation;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import cam72cam.mod.render.cutter.MeshPlaneCutter;
import cam72cam.mod.math.Plane;
import cam72cam.mod.render.cutter.BakedQuadAdapter;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.StairsShape;
import net.neoforged.neoforge.client.model.QuadTransformers;
import org.joml.Matrix4f;
import util.Matrix4;

import java.util.*;

/**
 * Internal class to scale an existing Baked Model
 * <p>
 * Do not use directly
 */
class BakedScaledModel implements BakedModel {
    // I know this is evil and I love it :D

    private final Matrix4 transform;
    private final BakedModel source;
    private final Plane plane;
    private final Map<Direction, List<BakedQuad>> quadCache = new HashMap<>();

    public BakedScaledModel(BakedModel source, Matrix4 transform) {
        this(source, transform, null);
    }

    public BakedScaledModel(BakedModel source, float height) {
        this(source, new Matrix4().scale(1, height, 1));
    }

    public BakedScaledModel(BakedModel source, Matrix4 transform, Plane plane) {
        this.source = source;
        this.transform = transform;
        this.plane = plane;
    }

    @Override
    public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource rand) {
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

    boolean isCut() {
        return plane != null;
    }

    private List<BakedQuad> cut(BlockState state, RandomSource rand) {
        // Every side of a weighted model must select the same variant.
        long seed = rand.nextLong();
        RandomSource variant = RandomSource.create(seed);
        List<BakedQuad> all = new ArrayList<>(source.getQuads(state, null, variant));
        for (Direction dir : Direction.values()) {
            variant.setSeed(seed);
            all.addAll(source.getQuads(state, dir, variant));
        }
        BakedQuadAdapter adapter = new BakedQuadAdapter();
        if (state != null && state.getBlock() instanceof StairBlock && state.getValue(StairBlock.SHAPE) == StairsShape.STRAIGHT) {
            adapter.trimStairTread(all, state.getValue(StairBlock.FACING), state.getValue(StairBlock.HALF) == Half.TOP);
        }
        return MeshPlaneCutter.cut(transformQuads(all), plane, adapter);
    }

    private List<BakedQuad> transformQuads(List<BakedQuad> quads) {
        // Matrix4 stores translation in the last column; JOML's constructor reads columns.
        Matrix4f mat = transform.convertToMoj().transpose();
        return QuadTransformers.applying(new Transformation(mat)).process(quads);
    }

    @Override
    public boolean useAmbientOcclusion() {
        return source.useAmbientOcclusion();
    }

    @Override
    public boolean isGui3d() {
        return source.isGui3d();
    }

    @Override
    public boolean usesBlockLight() {
        return false;
    }

    @Override
    public boolean isCustomRenderer() {
        return source.isCustomRenderer();
    }

    @Override
    public TextureAtlasSprite getParticleIcon() {
        return source.getParticleIcon();
    }

    @Override
    public ItemOverrides getOverrides() {
        return source.getOverrides();
    }

    @Override
    public ItemTransforms getTransforms() {
        return source.getTransforms();
    }
}