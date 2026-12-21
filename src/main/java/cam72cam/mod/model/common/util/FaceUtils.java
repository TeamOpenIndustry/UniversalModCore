package cam72cam.mod.model.common.util;

import cam72cam.mod.ModCore;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import org.jetbrains.annotations.Unmodifiable;

public class FaceUtils {

    @Unmodifiable
    private static final int[] EMPTY = new int[]{};

    @Unmodifiable
    private static final int[] TRIANGLE = new int[]{0, 1, 2};

    @Unmodifiable
    private static final int[][] QUADS = new int[][]{
            {0, 1, 2, 0, 2, 3},
            {1, 2, 3, 1, 3, 0},
            {2, 3, 0, 2, 0, 1},
            {3, 0, 1, 3, 1, 2},
    };

    /**
     * Triangulates the given polygon vertices using the ear-clipping method.
     *
     * @param vertices Ordered polygon vertices, 3 per face
     * @return Triangulated indices, 3 per face
     */
    public static int[] triangulatePolygon(float[] vertices) {
        int n = vertices.length / 3;
        if (n < 3) {
            return EMPTY;
        } else if (n == 3) {
            return TRIANGLE;
        } else if (n == 4) {
            ModCore.warn("Please use the quad-specified variant triangulateQuad instead of this method!");
        }

        // Newell normal, follows the vertex winding so the dot-product side tests stay consistent
        float nx = 0, ny = 0, nz = 0;
        for (int i = 0; i < n; i++) {
            int aIdx = i * 3;
            int bIdx = ((i + 1) % n) * 3;
            float ax = vertices[aIdx], ay = vertices[aIdx + 1], az = vertices[aIdx + 2];
            float bx = vertices[bIdx], by = vertices[bIdx + 1], bz = vertices[bIdx + 2];
            //normal.add(new Vec3d((a.y - b.y) * (a.z + b.z), (a.z - b.z) * (a.x + b.x), (a.x - b.x) * (a.y + b.y)))
            nx += (ay - by) * (az + bz); ny += (az - bz) * (ax + bx); nz += (ax - bx) * (ay + by);
        }

        // An n-gon yields exactly (n - 2) triangles (3 indices each); size to avoid regrowth
        Buffers.IntBuffer result = new Buffers.IntBuffer((n - 2) * 3);

        IntArrayList remaining = new IntArrayList(n);
        for (int i = 0; i < n; i++) {
            remaining.add(i);
        }
        while (remaining.size() > 3) {
            int ear = -1;
            for (int i = 0; i < remaining.size(); i++) {
                int prev = remaining.getInt((i + remaining.size() - 1) % remaining.size());
                int curr = remaining.getInt(i);
                int next = remaining.getInt((i + 1) % remaining.size());

                float ax = vertices[prev * 3], ay = vertices[prev * 3 + 1], az = vertices[prev * 3 + 2];
                float bx = vertices[curr * 3], by = vertices[curr * 3 + 1], bz = vertices[curr * 3 + 2];
                float cx = vertices[next * 3], cy = vertices[next * 3 + 1], cz = vertices[next * 3 + 2];

                float abX = bx - ax, abY = by - ay, abZ = bz - az;
                float bcX = cx - bx, bcY = cy - by, bcZ = cz - bz;
                float acX = ax - cx, acY = ay - cy, acZ = az - cz;


                // Convex corner: a left turn for the polygon's winding
                // b.subtract(a).crossProduct(c.subtract(b)).dotProduct(normal)
                if ((abY * bcZ - abZ * bcY) * nx + (abZ * bcX - abX * bcZ) * ny + (abX * bcY - abY * bcX) * nz <= 0) {
                    continue;
                }

                // Valid ear: no other remaining vertex lies inside triangle (a, b, c)
                boolean hasPointInside = false;
                for (int j = 0; j < remaining.size(); j++) {
                    int k = remaining.getInt(j);
                    if (k == prev || k == curr || k == next) {
                        continue;
                    }
                    float px = vertices[k * 3], py = vertices[k * 3 + 1], pz = vertices[k * 3 + 2];

                    float apX = px - ax, apY = py - ay, apZ = pz - az;
                    float bpX = px - bx, bpY = py - by, bpZ = pz - bz;
                    float cpX = px - cx, cpY = py - cy, cpZ = pz - cz;

                    // d1 = (b - a) cross (p - a) dot normal
                    float d1 = (abY * apZ - abZ * apY) * nx + (abZ * apX - abX * apZ) * ny + (abX * apY - abY * apX) * nz;
                    // d2 = (c - b) cross (p - b) dot normal
                    float d2 = (bcY * bpZ - bcZ * bpY) * nx + (bcZ * bpX - bcX * bpZ) * ny + (bcX * bpY - bcY * bpX) * nz;
                    // d3 = (a - c) cross (p - c) dot normal
                    float d3 = (acY * cpZ - acZ * cpY) * nx + (acZ * cpX - acX * cpZ) * ny + (acX * cpY - acY * cpX) * nz;
                    if ((d1 >= 0 && d2 >= 0 && d3 >= 0) || (d1 <= 0 && d2 <= 0 && d3 <= 0)) {
                        hasPointInside = true;
                        break;
                    }
                }

                if (!hasPointInside) {
                    ear = i;
                    break;
                }
            }

            if (ear < 0) {
                // Degenerate polygon, fall back to a fan
                for (int i = 1; i + 1 < n; i++) {
                    result.add(0);
                    result.add(i);
                    result.add(i + 1);
                }
                return result.array();
            }

            result.add(remaining.getInt((ear + remaining.size() - 1) % remaining.size())); //prev
            result.add(remaining.getInt(ear)); //current
            result.add(remaining.getInt((ear + 1) % remaining.size())); //next
            remaining.removeInt(ear);
        }

        result.add(remaining.getInt(0));
        result.add(remaining.getInt(1));
        result.add(remaining.getInt(2));
        return result.array();
    }

    /**
     * Fast path for triangulating quads without copying the quad's vertices into a temporary float array.
     */
    public static int[] triangulateQuad(float[] positions, int i0, int i1, int i2, int i3) {
        float x0 = positions[i0 * 3], y0 = positions[i0 * 3 + 1], z0 = positions[i0 * 3 + 2];
        float x1 = positions[i1 * 3], y1 = positions[i1 * 3 + 1], z1 = positions[i1 * 3 + 2];
        float x2 = positions[i2 * 3], y2 = positions[i2 * 3 + 1], z2 = positions[i2 * 3 + 2];
        float x3 = positions[i3 * 3], y3 = positions[i3 * 3 + 1], z3 = positions[i3 * 3 + 2];

        // Newell normal over the quad, following the vertex winding
        float nx = (y0 - y1) * (z0 + z1) + (y1 - y2) * (z1 + z2) + (y2 - y3) * (z2 + z3) + (y3 - y0) * (z3 + z0);
        float ny = (z0 - z1) * (x0 + x1) + (z1 - z2) * (x1 + x2) + (z2 - z3) * (x2 + x3) + (z3 - z0) * (x3 + x0);
        float nz = (x0 - x1) * (y0 + y1) + (x1 - x2) * (y1 + y2) + (x2 - x3) * (y2 + y3) + (x3 - x0) * (y3 + y0);

        // Split along the diagonal opposite the first concave corner
        if (isConcave(x3, y3, z3, x0, y0, z0, x1, y1, z1, nx, ny, nz)) return QUADS[0];
        if (isConcave(x0, y0, z0, x1, y1, z1, x2, y2, z2, nx, ny, nz)) return QUADS[1];
        if (isConcave(x1, y1, z1, x2, y2, z2, x3, y3, z3, nx, ny, nz)) return QUADS[2];
        if (isConcave(x2, y2, z2, x3, y3, z3, x0, y0, z0, nx, ny, nz)) return QUADS[3];
        return QUADS[0];
    }

    /**
     * @return Whether the corner {@code c} between {@code p} and {@code q} is concave for the given normal.
     */
    private static boolean isConcave(float px, float py, float pz, float cx, float cy, float cz,
                                     float qx, float qy, float qz, float nX, float nY, float nZ) {
        float abX = cx - px, abY = cy - py, abZ = cz - pz;
        float bcX = qx - cx, bcY = qy - cy, bcZ = qz - cz;
        float dot = (abY * bcZ - abZ * bcY) * nX + (abZ * bcX - abX * bcZ) * nY + (abX * bcY - abY * bcX) * nZ;
        return dot <= 0;
    }
}
