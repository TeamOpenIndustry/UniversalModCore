package cam72cam.mod.render.cutter;

import cam72cam.mod.math.Plane;
import cam72cam.mod.math.Vec3d;
import cam72cam.mod.util.Facing;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.core.Direction;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class BakedQuadAdapter implements PrimitiveAdapter<BakedQuad, QuadTemplate> {
    private static final int STRIDE = DefaultVertexFormat.BLOCK.getVertexSize() / 4;

    // Vanilla straight stairs omit the underside of the step but retain the full
    // landing below it. Trim only that overlapping half, before any model transform.
    public void trimStairTread(List<BakedQuad> quads, Direction rise, boolean upper) {
        if (quads.size() != 11) return;
        Direction tread = upper ? Direction.DOWN : Direction.UP;
        for (int i = 0; i < quads.size(); i++) {
            BakedQuad q = quads.get(i);
            if (q.getDirection() != tread) continue;
            Polygon face = toPolygon(q);
            int corners = 0;
            for (ClipVertex v : face.getVertices()) {
                Vec3d p = v.pos;
                if (Math.abs(p.y - .5) > 1e-6 || Math.abs(Math.abs(p.x - .5) - .5) > 1e-6
                        || Math.abs(Math.abs(p.z - .5) - .5) > 1e-6) break;
                corners |= 1 << ((p.x > .5 ? 1 : 0) + (p.z > .5 ? 2 : 0));
            }
            if (corners != 15) continue;
            Plane edge = new Plane(new Vec3d(.5, .5, .5), new Vec3d(-rise.getStepX(), 0, -rise.getStepZ()));
            quads.set(i, fromPrimitive(face.clip(edge).getPolygon(), q).getFirst());
            return;
        }
    }

    // Vanilla AO associates the four light samples with fixed vertex indices.
    // Clipping and cap extraction preserve winding, not the first corner. Match
    // the best cyclic rotation in face space without separating vertex attributes.
    private static int firstCorner(List<ClipVertex> vertices, Direction face) {
        if (vertices.get(2) == vertices.get(3)) return 0; // padded triangle
        int first = 0;
        double best = Double.NEGATIVE_INFINITY;
        for (int i = 0; i < 4; i++) {
            Vec3d a = vertices.get(i).pos, b = vertices.get((i + 2) & 3).pos;
            double dx = a.x - b.x, dy = a.y - b.y, dz = a.z - b.z;
            double score = switch (face) {
                case UP -> -dx - dz;
                case DOWN -> -dx + dz;
                case NORTH -> dx + dy;
                case SOUTH -> -dx + dy;
                case WEST -> -dz + dy;
                case EAST -> dz + dy;
            };
            if (score > best) {
                best = score;
                first = i;
            }
        }
        return first;
    }

    @Override
    public QuadTemplate createTemplate(List<BakedQuad> quads, Plane plane) {
        if (quads.isEmpty()) {
            return null;
        }

        BakedQuad source = findBestQuad(quads, plane);
        if (source == null) {
            return null;
        }

        Vec3d[] sourcePos = new Vec3d[4];
        float[] sourceU = new float[4];
        float[] sourceV = new float[4];
        int[] data = source.getVertices();

        for (int i = 0; i < 4; i++) {
            int base = i * STRIDE;
            sourcePos[i] = new Vec3d(
                    Float.intBitsToFloat(data[base]),
                    Float.intBitsToFloat(data[base + 1]),
                    Float.intBitsToFloat(data[base + 2])
            );
            sourceU[i] = Float.intBitsToFloat(data[base + 4]);
            sourceV[i] = Float.intBitsToFloat(data[base + 5]);
        }

        return new QuadTemplate(
                source.getSprite(),
                Facing.fromNormal(plane.normal.scale(-1)),
                source.getTintIndex(),
                source.isShade(),
                source.hasAmbientOcclusion(),
                DefaultVertexFormat.BLOCK,
                source,
                quads,
                sourcePos,
                sourceU,
                sourceV
        );
    }

    private static BakedQuad findBestQuad(List<BakedQuad> quads, Plane plane) {
        Facing target = Facing.fromNormal(plane.normal.scale(-1));
        if (target == null) {
            return null;
        }

        for (BakedQuad quad : quads) {
            Facing face = Facing.from(quad.getDirection());
            if (face == target) {
                return quad;
            }
        }

        return quads.isEmpty() ? null : quads.getFirst();
    }

    @Override
    public Polygon toPolygon(BakedQuad quad) {
        List<ClipVertex> verts = new ArrayList<>(4);

        int[] data = quad.getVertices();
        for (int i = 0; i < 4; i++) {
            verts.add(readVertex(data, i));
        }

        Facing dir = Facing.from(quad.getDirection());
        Vec3d normal = new Vec3d(dir.getXMultiplier(), dir.getYMultiplier(), dir.getZMultiplier());
        return new Polygon(verts, normal);
    }

    @Override
    public List<BakedQuad> fromPrimitive(Polygon polygon, BakedQuad primitive) {
        List<BakedQuad> result = new ArrayList<>();
        if (polygon.getVertices().size() < 3) {
            return result;
        }

        for (Polygon quad : polygon.convexToQuads()) {
            int[] data = primitive.getVertices().clone();
            List<ClipVertex> quadVerts = quad.getVertices();

            int first = firstCorner(quadVerts, primitive.getDirection());
            for (int i = 0; i < 4; i++) writeVertex(data, i, quadVerts.get((first + i) & 3));

            result.add(new BakedQuad(
                    data,
                    primitive.getTintIndex(),
                    primitive.getDirection(),
                    primitive.getSprite(),
                    primitive.isShade(),
                    primitive.hasAmbientOcclusion()
            ));
        }
        return result;
    }

    @Override
    public List<BakedQuad> fromTemplate(Polygon polygon, QuadTemplate template) {
        List<BakedQuad> result = new ArrayList<>();
        if (polygon.getVertices().size() < 3) {
            return result;
        }

        applyNormal(polygon, polygon.getNormal().scale(-1));

        // Reverse before splitting: triangle padding must stay at the end, so
        // consumers using the first three vertices can still compute a normal.
        List<ClipVertex> outward = new ArrayList<>(polygon.getVertices());
        Collections.reverse(outward);
        for (Polygon quad : new Polygon(outward, polygon.getNormal().scale(-1)).convexToQuads()) {
            int[] data = template.source.getVertices().clone();
            int first = firstCorner(quad.getVertices(), template.facing.internal);
            for (int i = 0; i < 4; i++) writeVertex(data, i, quad.getVertices().get((first + i) & 3));

            result.add(new BakedQuad(
                    data,
                    template.source.getTintIndex(),
                    template.facing.internal,
                    template.source.getSprite(),
                    template.source.isShade(),
                    template.source.hasAmbientOcclusion()
            ));
        }
        return result;
    }

    private static void applyNormal(Polygon polygon, Vec3d normal) {
        byte nx = (byte) Math.round(normal.x * 127);
        byte ny = (byte) Math.round(normal.y * 127);
        byte nz = (byte) Math.round(normal.z * 127);

        for (ClipVertex vertex : polygon.getVertices()) {
            vertex.nx = nx;
            vertex.ny = ny;
            vertex.nz = nz;
        }
    }

    @Override
    public void prepareCap(Polygon polygon, Plane plane, QuadTemplate template) {
        polygon.generateUV(template);
    }

    private static ClipVertex readVertex(int[] data, int index) {
        int base = index * STRIDE;

        float x = Float.intBitsToFloat(data[base]);
        float y = Float.intBitsToFloat(data[base + 1]);
        float z = Float.intBitsToFloat(data[base + 2]);

        int color = data[base + 3];

        float u = Float.intBitsToFloat(data[base + 4]);
        float v = Float.intBitsToFloat(data[base + 5]);

        int light = data[base + 6];

        int packedNormal = data[base + 7];
        byte nx = (byte) packedNormal;
        byte ny = (byte) (packedNormal >> 8);
        byte nz = (byte) (packedNormal >> 16);

        return new ClipVertex(new Vec3d(x, y, z), u, v, color, light, nx, ny, nz);
    }

    private static void writeVertex(int[] data, int index, ClipVertex v) {
        int base = index * STRIDE;

        // DefaultVertexFormats.BLOCK as we can only cut blocks
        data[base] = Float.floatToRawIntBits((float)v.pos.x);
        data[base + 1] = Float.floatToRawIntBits((float)v.pos.y);
        data[base + 2] = Float.floatToRawIntBits((float)v.pos.z);

        data[base + 3] = v.color;

        data[base + 4] = Float.floatToRawIntBits(v.u);
        data[base + 5] = Float.floatToRawIntBits(v.v);

        data[base + 6] = v.light;

        data[base + 7] = (v.nx & 0xff) | ((v.ny & 0xff) << 8) | ((v.nz & 0xff) << 16);
    }
}