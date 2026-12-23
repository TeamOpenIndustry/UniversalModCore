package cam72cam.mod.render;

import cam72cam.mod.math.Plane;
import cam72cam.mod.math.Vec3d;
import cam72cam.mod.render.cutter.ClipVertex;
import cam72cam.mod.render.cutter.MeshPlaneCutter;
import cam72cam.mod.render.cutter.Polygon;
import cam72cam.mod.render.cutter.PrimitiveAdapter;
import cam72cam.mod.util.Facing;
import net.minecraft.block.Block;
import net.minecraft.block.BlockSlab;
import net.minecraft.block.BlockStairs;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Clip in model space, but project UVs in the original unit block, never in preview/world space. */
final class CutBlockRenderer {
    // Corner bits: x=1, y=2, z=4. Outward winding, in vanilla side order.
    private static final int[][] FACES = {
            {0, 1, 5, 4}, {2, 6, 7, 3}, {0, 2, 3, 1},
            {4, 5, 7, 6}, {0, 4, 6, 2}, {1, 3, 7, 5}
    };
    // 1.7.10 EnumFacing has reversed EAST/WEST offsets. Use the actual block texture side IDs.
    private static final Vec3d[] NORMALS = {
            new Vec3d(0, -1, 0), new Vec3d(0, 1, 0), new Vec3d(0, 0, -1),
            new Vec3d(0, 0, 1), new Vec3d(-1, 0, 0), new Vec3d(1, 0, 0)
    };
    private static final int[] HIGH_SIDE = {5, 4, 3, 2};
    private static final double EPS = 1e-6;
    private static final float[] SHADE = {0.5f, 1, 0.8f, 0.8f, 0.6f, 0.6f};

    private final Block block;
    private final int meta;
    private final Vec3d min, max;
    private final Plane plane;
    private List<Polygon> quads;

    CutBlockRenderer(Block block, int meta, Vec3d min, Vec3d max, Plane plane) {
        this.block = block;
        this.meta = meta;
        this.min = min;
        this.max = max;
        this.plane = plane;
    }

    static List<Polygon> geometry(Block block, int meta, Vec3d min, Vec3d max, Plane plane) {
        List<Polygon> faces = new ArrayList<>(block instanceof BlockStairs ? 14 : 6);
        double midY = (min.y + max.y) * .5;
        if (block instanceof BlockStairs) {
            // An item has no neighbours: straight stairs, with the two shared faces omitted.
            boolean upper = (meta & 4) != 0;
            int highSide = HIGH_SIDE[meta & 3];
            double midX = (min.x + max.x) * .5, midZ = (min.z + max.z) * .5;
            for (int half = 0; half < 2; half++) {
                boolean high = half == 1;
                int side = high ? highSide : highSide ^ 1;
                double x0 = side == 5 ? midX : min.x, x1 = side == 4 ? midX : max.x;
                double z0 = side == 3 ? midZ : min.z, z1 = side == 2 ? midZ : max.z;
                int shared = 1 << (side ^ 1);
                if (high) shared |= 1 << (upper ? 0 : 1);
                box(faces, plane, new Vec3d(x0, upper ? midY : min.y, z0),
                        new Vec3d(x1, upper ? max.y : midY, z1), shared);
                if (high) {
                    box(faces, plane, new Vec3d(x0, upper ? min.y : midY, z0),
                            new Vec3d(x1, upper ? midY : max.y, z1), 1 << (upper ? 1 : 0));
                }
            }
        } else if (block instanceof BlockSlab && !block.renderAsNormalBlock()) {
            if ((meta & 8) == 0) box(faces, plane, min, new Vec3d(max.x, midY, max.z), 0);
            else box(faces, plane, new Vec3d(min.x, midY, min.z), max, 0);
        } else {
            box(faces, plane, min, max, 0);
        }
        return faces;
    }

    private static void box(List<Polygon> faces, Plane plane, Vec3d min, Vec3d max, int hidden) {
        // Clip closed convex pieces: a single concave stair cap can cross the missing step.
        // A cut exactly on a shared face exposes that face on the surviving piece.
        if (plane != null) {
            Vec3d n = plane.normal;
            double far = plane.distance(new Vec3d(n.x > 0 ? max.x : min.x, n.y > 0 ? max.y : min.y, n.z > 0 ? max.z : min.z));
            if (far <= EPS) return;
            double near = plane.distance(new Vec3d(n.x > 0 ? min.x : max.x, n.y > 0 ? min.y : max.y, n.z > 0 ? min.z : max.z));
            if (near >= -EPS) {
                if (hidden != 0 && near <= EPS) {
                    int side = Facing.fromNormal(n.scale(-1)).ordinal();
                    if (NORMALS[side].crossProduct(n).length() < EPS) hidden &= ~(1 << side);
                }
                plane = null;
            }
        }
        List<Polygon> piece = plane == null ? faces : new ArrayList<>(6);
        ClipVertex[] corners = new ClipVertex[8];
        for (int i = 0; i < 8; i++) {
            Vec3d pos = new Vec3d((i & 1) == 0 ? min.x : max.x, (i & 2) == 0 ? min.y : max.y,
                    (i & 4) == 0 ? min.z : max.z);
            corners[i] = new ClipVertex(pos, 0, 0, -1, 0, (byte) 0, (byte) 0, (byte) 0);
        }
        for (int side = 0; side < FACES.length; side++) {
            if (plane == null && (hidden & (1 << side)) != 0) continue;
            List<ClipVertex> vertices = new ArrayList<>(4);
            for (int i : FACES[side]) vertices.add(corners[i]);
            piece.add(new Polygon(vertices, NORMALS[side]));
        }
        if (plane != null) {
            faces.addAll(MeshPlaneCutter.cut(piece, plane, hidden == 0 ? ADAPTER : new BoxAdapter(hidden)));
        }
    }

    static double local(double value, double min, double max) {
        return min == max ? 0 : Math.max(0, Math.min(1, (value - min) / (max - min)));
    }

    void render(IBlockAccess world, int x, int y, int z, boolean preview) {
        // Preview models are reused. Cache geometry only, not icons or lighting.
        if (quads == null) quads = geometry(block, meta, min, max, plane);
        if (quads.isEmpty()) return;
        Tessellator tess = Tessellator.instance;
        int color = block.colorMultiplier(world, x, y, z);
        CutBlockLighting ao = null;
        if (!preview && Minecraft.isAmbientOcclusionEnabled() && block.getLightValue() == 0) {
            ao = new CutBlockLighting(meta);
            ao.sample(block, world, x, y, z, quads);
        } else {
            tess.setBrightness(block.getMixedBrightnessForBlock(world, x, y, z));
        }
        for (Polygon quad : quads) {
            Facing side = Facing.fromNormal(quad.getNormal());
            IIcon icon = block.getIcon(side.ordinal(), meta);
            if (icon == null) continue;
            for (ClipVertex vertex : quad.getVertices()) {
                Vec3d p = vertex.pos;
                float shade = (ao == null ? SHADE[side.ordinal()] : ao.apply(tess, side, p)) / 255f;
                tess.setColorOpaque_F(((color >> 16) & 255) * shade, ((color >> 8) & 255) * shade, (color & 255) * shade);
                double lx = local(p.x, min.x, max.x);
                double ly = local(p.y, min.y, max.y);
                double lz = local(p.z, min.z, max.z);
                double u, v;
                switch (side) {
                    case UP: case DOWN: u = lx; v = lz; break;
                    case NORTH: u = 1 - lx; v = 1 - ly; break;
                    case SOUTH: u = lx; v = 1 - ly; break;
                    case WEST: u = lz; v = 1 - ly; break;
                    default: u = 1 - lz; v = 1 - ly;
                }
                tess.addVertexWithUV(x + p.x, y + p.y, z + p.z,
                        icon.getInterpolatedU(16 * u), icon.getInterpolatedV(16 * v));
            }
        }
    }

    private static final BoxAdapter ADAPTER = new BoxAdapter(0);

    private static final class BoxAdapter implements PrimitiveAdapter<Polygon, Vec3d> {
        private final int hidden;

        BoxAdapter(int hidden) { this.hidden = hidden; }

        @Override public Polygon toPolygon(Polygon primitive) { return primitive; }
        @Override public List<Polygon> fromPrimitive(Polygon polygon, Polygon original) {
            // Shared faces are needed to close the cutting loop, but not for rendering.
            if (hidden != 0 && (hidden & (1 << Facing.fromNormal(original.getNormal()).ordinal())) != 0) {
                return Collections.emptyList();
            }
            return polygon.convexToQuads();
        }
        @Override public Vec3d createTemplate(List<Polygon> primitives, Plane plane) { return plane.normal.scale(-1); }
        @Override public void prepareCap(Polygon polygon, Plane plane, Vec3d normal) { /* UVs are projected at emission. */ }

        @Override
        public List<Polygon> fromTemplate(Polygon polygon, Vec3d outward) {
            List<ClipVertex> vertices = new ArrayList<>(polygon.getVertices());
            Collections.reverse(vertices);
            return new Polygon(vertices, outward).convexToQuads();
        }
    }
}
