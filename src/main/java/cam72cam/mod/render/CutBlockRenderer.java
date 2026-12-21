package cam72cam.mod.render;

import cam72cam.mod.math.Plane;
import cam72cam.mod.math.Vec3d;
import cam72cam.mod.render.cutter.ClipVertex;
import cam72cam.mod.render.cutter.MeshPlaneCutter;
import cam72cam.mod.render.cutter.Polygon;
import cam72cam.mod.render.cutter.PrimitiveAdapter;
import cam72cam.mod.util.Facing;
import net.minecraft.block.Block;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Standard blocks only. Emit into the caller's existing quad batch without capturing other renderers. */
final class CutBlockRenderer implements PrimitiveAdapter<Polygon, Vec3d> {
    private static final CutBlockRenderer ADAPTER = new CutBlockRenderer();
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
    private static final float[] SHADE = {0.5f, 1, 0.8f, 0.8f, 0.6f, 0.6f};

    static List<Polygon> cut(Vec3d min, Vec3d max, Plane plane) {
        ClipVertex[] corners = new ClipVertex[8];
        for (int i = 0; i < 8; i++) {
            Vec3d pos = new Vec3d((i & 1) == 0 ? min.x : max.x, (i & 2) == 0 ? min.y : max.y,
                    (i & 4) == 0 ? min.z : max.z);
            corners[i] = new ClipVertex(pos, 0, 0, -1, 0, (byte) 0, (byte) 0, (byte) 0);
        }
        List<Polygon> faces = new ArrayList<>(6);
        for (int side = 0; side < FACES.length; side++) {
            List<ClipVertex> vertices = new ArrayList<>(4);
            for (int i : FACES[side]) vertices.add(corners[i]);
            faces.add(new Polygon(vertices, NORMALS[side]));
        }
        return MeshPlaneCutter.cut(faces, plane, ADAPTER);
    }

    static void render(Block block, int meta, IBlockAccess world, int x, int y, int z, Vec3d min, Vec3d max, Plane plane) {
        Tessellator tess = Tessellator.instance;
        int color = block.colorMultiplier(world, x, y, z);
        int brightness = block.getMixedBrightnessForBlock(world, x, y, z);
        for (Polygon quad : cut(min, max, plane)) {
            Facing side = Facing.fromNormal(quad.getNormal());
            IIcon icon = block.getIcon(side.ordinal(), meta);
            if (icon == null) continue;
            float shade = SHADE[side.ordinal()] / 255f;
            tess.setBrightness(brightness);
            tess.setColorOpaque_F(((color >> 16) & 255) * shade, ((color >> 8) & 255) * shade, (color & 255) * shade);
            for (ClipVertex vertex : quad.getVertices()) {
                Vec3d p = vertex.pos;
                double u, v;
                switch (side) {
                    case UP: case DOWN: u = p.x; v = p.z; break;
                    case NORTH: u = 1 - p.x; v = 1 - p.y; break;
                    case SOUTH: u = p.x; v = 1 - p.y; break;
                    case WEST: u = p.z; v = 1 - p.y; break;
                    default: u = 1 - p.z; v = 1 - p.y;
                }
                tess.addVertexWithUV(x + p.x, y + p.y, z + p.z,
                        icon.getInterpolatedU(16 * u), icon.getInterpolatedV(16 * v));
            }
        }
    }

    @Override public Polygon toPolygon(Polygon primitive) { return primitive; }
    @Override public List<Polygon> fromPrimitive(Polygon polygon, Polygon original) { return polygon.convexToQuads(); }
    @Override public Vec3d createTemplate(List<Polygon> primitives, Plane plane) { return plane.normal.scale(-1); }
    @Override public void prepareCap(Polygon polygon, Plane plane, Vec3d normal) { /* UVs are projected at emission. */ }

    @Override
    public List<Polygon> fromTemplate(Polygon polygon, Vec3d outward) {
        List<ClipVertex> vertices = new ArrayList<>(polygon.getVertices());
        Collections.reverse(vertices);
        return new Polygon(vertices, outward).convexToQuads();
    }
}
