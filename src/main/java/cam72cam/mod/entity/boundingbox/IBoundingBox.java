package cam72cam.mod.entity.boundingbox;

import cam72cam.mod.math.Vec3d;
import cam72cam.mod.math.Vec3i;
import net.minecraft.util.AxisAlignedBB;

import java.util.Optional;

public interface IBoundingBox {
    IBoundingBox INFINITE = new DefaultBoundingBox(AxisAlignedBB.getBoundingBox(Double.NEGATIVE_INFINITY, Double.NEGATIVE_INFINITY, Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY));
    IBoundingBox ORIGIN = new DefaultBoundingBox(AxisAlignedBB.getBoundingBox(0,0,0,0,0,0));
    IBoundingBox BLOCK = new DefaultBoundingBox(AxisAlignedBB.getBoundingBox(0,0,0,1,1,1));

    static IBoundingBox from(AxisAlignedBB internal) {
        if (internal == null) {
            return null;
        }
        if (internal instanceof BoundingBox) {
            return ((BoundingBox) internal).internal;
        }
        if (
                internal.minX == 0 && internal.minY == 0 && internal.minZ == 0 &&
                internal.maxX == 1 && internal.maxY == 1 && internal.maxZ == 1
        ) {
            return BLOCK;
        }
        return new DefaultBoundingBox(internal);
    }

    /** Create a new 0 size BB at pos */
    static IBoundingBox from(Vec3i pos) {
        return from(AxisAlignedBB.getBoundingBox(pos.x, pos.y, pos.z, pos.x, pos.y, pos.z));
    }

    static IBoundingBox from(Vec3d start, Vec3d end) {
        Vec3d min = start.min(end);
        Vec3d max = start.max(end);
        return from(AxisAlignedBB.getBoundingBox(min.x, min.y, min.z, max.x, max.y, max.z));
    }

    /** Smaller corner of the BB */
    Vec3d min();

    /** Center of the BB */
    Vec3d center();

    /** Larger corner of the BB */
    Vec3d max();

    /** Expands the BB in one direction (positive/negative) */
    IBoundingBox expand(Vec3d val);

    /** Contracts the BB in one direction (positive/negative) */
    IBoundingBox contract(Vec3d val);

    /** Increase the BB's size in all dimensions by value specified (by axis) */
    IBoundingBox grow(Vec3d val);

    /** Move the BB by the given amount */
    IBoundingBox offset(Vec3d vec3d);

    double calculateXOffset(IBoundingBox other, double offsetX);

    double calculateYOffset(IBoundingBox other, double offsetY);

    double calculateZOffset(IBoundingBox other, double offsetZ);

    /** Does the AABB represented by these coords intersect this BB */
    boolean intersects(Vec3d min, Vec3d max);

    /** Expand this BB to contain another BB */
    IBoundingBox expandToFit(IBoundingBox other);

    /**
     * Find the first intersection point between the given segment and this bounding box
     * @param start The start point of the segment
     * @param end The end point of the segment
     * @return The first intersection point along the segment, or {@link Optional#empty()} if the segment does not intersect this bounding box
     */
    Optional<Vec3d> intersectsSegment(Vec3d start, Vec3d end);

    /** Is this vector within bounds */
    boolean contains(Vec3d vec);

    default boolean intersects(IBoundingBox bounds) {
        return this.intersects(bounds.min(), bounds.max());
    }

}
