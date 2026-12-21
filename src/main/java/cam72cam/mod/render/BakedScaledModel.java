package cam72cam.mod.render;

import cam72cam.mod.math.Vec3d;
import com.mojang.math.Transformation;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.BlockModelPart;
import net.minecraft.client.renderer.block.model.BlockStateModel;
import cam72cam.mod.render.cutter.MeshPlaneCutter;
import cam72cam.mod.math.Plane;
import cam72cam.mod.render.cutter.BakedQuadAdapter;
import cam72cam.mod.util.Facing;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.IQuadTransformer;
import net.neoforged.neoforge.client.model.QuadTransformers;
import org.joml.Matrix4f;
import util.Matrix4;

import java.util.*;

/**
 * Internal class to scale an existing Baked Model
 * <p>
 * Do not use directly
 */
class BakedScaledModel {
    // I know this is evil and I love it :D

    private final Matrix4 transform;
    private final BlockStateModel source;
    private final Plane cutPlane;
    private final Map<Direction, List<BakedQuad>> quadCache = new HashMap<>();

    private final RandomSource quadRand = RandomSource.create();
    private List<BlockModelPart> parts;
    private boolean built;

    public BakedScaledModel(BlockStateModel source, Matrix4 transform) {
        this(source, transform, null);
    }

    public BakedScaledModel(BlockStateModel source, float height) {
        this(source, new Matrix4().scale(1, height, 1), null);
    }

    public BakedScaledModel(BlockStateModel source, Matrix4 transform, Plane plane) {
        this.source = source;
        this.transform = transform;
        this.cutPlane = plane;
    }

    public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource rand) {
        build();
        return quadCache.getOrDefault(side, Collections.emptyList());
    }

    private void build() {
        if (built) {
            return;
        }
        built = true;

        List<BlockModelPart> parts = getParts();
        List<BakedQuad> all = new ArrayList<>();
        for (BlockModelPart part : parts) {
            all.addAll(part.getQuads(null));
            for (Direction dir : Direction.values()) {
                all.addAll(part.getQuads(dir));
            }
        }

        List<BakedQuad> quads = transformQuads(all);
        if (cutPlane != null) {
            quads = MeshPlaneCutter.cut(quads, cutPlane, new BakedQuadAdapter());
        }

        for (BakedQuad quad : quads) {
            quadCache.computeIfAbsent(quad.direction(), k -> new ArrayList<>()).add(quad);
        }
    }

    private List<BlockModelPart> getParts() {
        if (parts == null) {
            parts = source.collectParts(quadRand);
        }
        return parts;
    }

    private List<BakedQuad> transformQuads(List<BakedQuad> quads) {
        Matrix4f mat = transform.convertToMoj().transpose();
        return QuadTransformers.applying(new Transformation(mat)).process(quads);
    }

    public boolean useAmbientOcclusion() {
        return getParts().stream().anyMatch(q -> q.ambientOcclusion().toBoolean(true));
    }

    public TextureAtlasSprite getParticleIcon() {
        List<BlockModelPart> parts = getParts();
        return parts.isEmpty() ? source.particleIcon() : parts.getFirst().particleIcon();
    }
}
