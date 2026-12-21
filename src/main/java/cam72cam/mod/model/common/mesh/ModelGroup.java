package cam72cam.mod.model.common.mesh;

import cam72cam.mod.math.Vec3d;
import cam72cam.mod.serialization.TagCompound;
import org.apache.commons.lang3.tuple.Pair;

import java.util.function.Supplier;

public class ModelGroup {
    public final String name;
    // Both inclusive
    public final int faceStart;
    public final int faceEnd;

    private Supplier<Pair<Vec3d, Vec3d>> bounds;
    private Vec3d min;
    private Vec3d max;

    // Approximated direction
    private final Vec3d normal;

    private ModelGroup(String name, int faceStart, int faceEnd, Supplier<Pair<Vec3d, Vec3d>> bounds, Vec3d normal) {
        this.name = name;
        this.faceStart = faceStart;
        this.faceEnd = faceEnd;
        this.bounds = bounds;
        this.normal = normal;
    }

    /**
     * Creates a group with precomputed bounds, e.g. one loaded from the cache or built by a parser.
     */
    public static ModelGroup construct(String name, int faceStart, int faceEnd, Vec3d min, Vec3d max, Vec3d normal) {
        return new ModelGroup(name, faceStart, faceEnd, () -> Pair.of(min, max), normal);
    }

    /**
     * Creates a group whose bounds are computed lazily from the given VBO range on first access.
     * The normal remains uncomputed and is <code>null</code>.
     *
     * @param vbo       Interleaved vertex data (the same array the owning model draws from)
     * @param layout    Vertex layout describing the stride/position offset of {@code vbo}
     */
    public static ModelGroup lazy(String name, int faceStart, int faceEnd, float[] vbo, VAOLayout layout) {
        return new ModelGroup(name, faceStart, faceEnd,
                () -> computeBounds(vbo, layout, faceStart, faceEnd),
                null);
    }

    /** @return The minimum corner of this group's axis-aligned bounds */
    public Vec3d min() {
        if (min == null) {
            Pair<Vec3d, Vec3d> pair = bounds.get();
            bounds = null;
            min = pair.getLeft();
            max = pair.getRight();
        }
        return min;
    }

    /** @return The maximum corner of this group's axis-aligned bounds */
    public Vec3d max() {
        if (max == null) {
            Pair<Vec3d, Vec3d> pair = bounds.get();
            bounds = null;
            min = pair.getLeft();
            max = pair.getRight();
        }
        return max;
    }

    public Vec3d normal() {
        return normal;
    }

    /**
     * Computes the bounds and normal of a group from its vertex points.
     *
     * @param name    Group name
     * @param start   First face index (inclusive)
     * @param faceEnd Last face index (inclusive)
     * @param posLookup  Flat xyz positions, 3 floats per vertex
     * @param pointIdx   De-duplicated vertex indices belonging to the group
     * @param pointCnt Number of valid entries in {@code pointIdx}
     * @return The constructed group
     */
    public static ModelGroup buildGroup(String name, int start, int faceEnd, float[] posLookup, int[] pointIdx, int pointCnt) {
        // Vec3d first = points.get(0);
        int first = pointIdx[0] * 3;
        double minX = posLookup[first], minY = posLookup[first + 1], minZ = posLookup[first + 2];
        double maxX = minX, maxY = minY, maxZ = minZ;
        for (int i = 0; i < pointCnt; i++) {
            int b = pointIdx[i] * 3;
            double x = posLookup[b], y = posLookup[b + 1], z = posLookup[b + 2];
            minX = Math.min(minX, x); minY = Math.min(minY, y); minZ = Math.min(minZ, z);
            maxX = Math.max(maxX, x); maxY = Math.max(maxY, y); maxZ = Math.max(maxZ, z);
        }
        Vec3d groupMin = new Vec3d(minX, minY, minZ);
        Vec3d groupMax = new Vec3d(maxX, maxY, maxZ);
        double centerX = (maxX + minX) * 0.5, centerY = (maxY + minY) * 0.5, centerZ = (maxZ + minZ) * 0.5;

        // Vec3d min = first; Vec3d max = first;
        double maxPtX = posLookup[first], maxPtY = posLookup[first + 1], maxPtZ = posLookup[first + 2];
        for (int i = 0; i < pointCnt; i++) {
            // Furthest from center
            int b = pointIdx[i] * 3;
            double x = posLookup[b], y = posLookup[b + 1], z = posLookup[b + 2];
            double maxDx = maxPtX - centerX, maxDy = maxPtY - centerY, maxDz = maxPtZ - centerZ;
            double ptDx = x - centerX, ptDy = y - centerY, ptDz = z - centerZ;
            if (maxDx * maxDx + maxDy * maxDy + maxDz * maxDz < ptDx * ptDx + ptDy * ptDy + ptDz * ptDz) {
                maxPtX = x; maxPtY = y; maxPtZ = z;
            }
        }

        double minPtX = posLookup[first], minPtY = posLookup[first + 1], minPtZ = posLookup[first + 2];
        for (int i = 0; i < pointCnt; i++) {
            // Furthest from max
            int b = pointIdx[i] * 3;
            double x = posLookup[b], y = posLookup[b + 1], z = posLookup[b + 2];
            double minDx = minPtX - maxPtX, minDy = minPtY - maxPtY, minDz = minPtZ - maxPtZ;
            double ptDx = x - maxPtX, ptDy = y - maxPtY, ptDz = z - maxPtZ;
            if (minDx * minDx + minDy * minDy + minDz * minDz < ptDx * ptDx + ptDy * ptDy + ptDz * ptDz) {
                minPtX = x; minPtY = y; minPtZ = z;
            }
        }

        // Vec3d finalMin = min.lengthSquared() < max.lengthSquared() ? min : max;
        // Vec3d finalMax = min.lengthSquared() < max.lengthSquared() ? max : min;
        double minLen = minPtX * minPtX + minPtY * minPtY + minPtZ * minPtZ;
        double maxLen = maxPtX * maxPtX + maxPtY * maxPtY + maxPtZ * maxPtZ;
        if (minLen < maxLen) {
            minX = minPtX; minY = minPtY; minZ = minPtZ;
            maxX = maxPtX; maxY = maxPtY; maxZ = maxPtZ;
        } else {
            minX = maxPtX; minY = maxPtY; minZ = maxPtZ;
            maxX = minPtX; maxY = minPtY; maxZ = minPtZ;
        }

        // Calculate minG/maxG
        double minSumX = 0, minSumY = 0, minSumZ = 0;
        double maxSumX = 0, maxSumY = 0, maxSumZ = 0;
        int minCount = 0, maxCount = 0;
        for (int i = 0; i < pointCnt; i++) {
            int b = pointIdx[i] * 3;
            double x = posLookup[b], y = posLookup[b + 1], z = posLookup[b + 2];
            double minDx = x - minX, minDy = y - minY, minDz = z - minZ;
            double maxDx = x - maxX, maxDy = y - maxY, maxDz = z - maxZ;
            double dMin = minDx * minDx + minDy * minDy + minDz * minDz;
            double dMax = maxDx * maxDx + maxDy * maxDy + maxDz * maxDz;
            if (dMin < dMax) {
                minSumX += x; minSumY += y; minSumZ += z; minCount++;
            } else if (dMin > dMax) {
                maxSumX += x; maxSumY += y; maxSumZ += z; maxCount++;
            }
        }

        Vec3d normal = new Vec3d(0, 0, 1);
        if (minCount > 0 && maxCount > 0) {
            double mn = 1d / minCount, ma = 1d / maxCount;
            Vec3d minN = new Vec3d(minSumX * mn, minSumY * mn, minSumZ * mn);
            Vec3d maxN = new Vec3d(maxSumX * ma, maxSumY * ma, maxSumZ * ma);
            normal = maxN.subtract(minN).normalize();
        }

        return construct(name, start, faceEnd, groupMin, groupMax, normal);
    }

    private static Pair<Vec3d, Vec3d> computeBounds(float[] vbo, VAOLayout layout, int faceStart, int faceEnd) {
        int stride = layout.getStride();
        int posOff = layout.getOffset(VAOLayout.Usage.POSITION);
        Vec3d min = null;
        Vec3d max = null;
        for (int face = faceStart; face <= faceEnd; face++) {
            for (int k = 0; k < 3; k++) {
                int idx = (face * 3 + k) * stride + posOff;
                Vec3d p = new Vec3d(vbo[idx], vbo[idx + 1], vbo[idx + 2]);
                min = min == null ? p : min.min(p);
                max = max == null ? p : max.max(p);
            }
        }
        return Pair.of(min, max);
    }

    public TagCompound serialize() {
        return new TagCompound()
                .setString("name", name)
                .setInteger("faceStart", faceStart)
                .setInteger("faceStop", faceEnd)
                .setVec3d("min", min())
                .setVec3d("max", max())
                .setVec3d("normal", normal() == null ? Vec3d.ZERO : normal);
    }

    public static ModelGroup deserialize(TagCompound d) {
        return construct(
                d.getString("name"),
                d.getInteger("faceStart"),
                d.getInteger("faceStop"),
                d.getVec3d("min"),
                d.getVec3d("max"),
                d.getVec3d("normal")
        );
    }
}
