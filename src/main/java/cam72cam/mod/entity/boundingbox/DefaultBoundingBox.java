package cam72cam.mod.entity.boundingbox;

import cam72cam.mod.math.Vec3d;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MovingObjectPosition;

import java.util.Optional;

/** Default implementation of IBoundingBox, do not use directly! */
public class DefaultBoundingBox implements IBoundingBox {
    public final AxisAlignedBB internal;
    private Vec3d minCached;
    private Vec3d centerCached;
    private Vec3d maxCached;

    public DefaultBoundingBox(AxisAlignedBB internal) {
        this.internal = internal;
    }

    @Override
    public Vec3d min() {
        // Mutable in 1.7.10
        if (minCached != null) {
            if (minCached.x != internal.minX || minCached.y != internal.minY || minCached.z != internal.minZ) {
                minCached = null;
            }
        }
        if (minCached == null) {
            minCached = new Vec3d(internal.minX, internal.minY, internal.minZ);
        }
        return minCached;
    }

    @Override
    public Vec3d center() {
        if (centerCached == null) {
            centerCached = new Vec3d((internal.maxX + internal.minX) / 2, (internal.maxY + internal.minY) / 2, (internal.maxZ + internal.minZ) / 2);
        }
        return centerCached;
    }

    @Override
    public Vec3d max() {
        // Mutable in 1.7.10
        if (maxCached != null) {
            if (maxCached.x != internal.maxX || maxCached.y != internal.maxY || maxCached.z != internal.maxZ) {
                maxCached = null;
            }
        }

        if (maxCached == null) {
            maxCached = new Vec3d(internal.maxX, internal.maxY, internal.maxZ);
        }
        return maxCached;
    }

    @Override
    public IBoundingBox expand(Vec3d centered) {
        return IBoundingBox.from(internal.addCoord(centered.x, centered.y, centered.z));
    }

    @Override
    public IBoundingBox contract(Vec3d centered) {
        return IBoundingBox.from(internal.addCoord(-centered.x, -centered.y, -centered.z));
    }

    @Override
    public IBoundingBox grow(Vec3d val) {
        return IBoundingBox.from(internal.expand(val.x, val.y, val.z));
    }

    @Override
    public IBoundingBox offset(Vec3d vec3d) {
        return IBoundingBox.from(internal.getOffsetBoundingBox(vec3d.x, vec3d.y, vec3d.z));
    }

    @Override
    public double calculateXOffset(IBoundingBox other, double offsetX) {
        return internal.calculateXOffset(BoundingBox.from(other), offsetX);
    }

    @Override
    public double calculateYOffset(IBoundingBox other, double offsetY) {
        return internal.calculateYOffset(BoundingBox.from(other), offsetY);
    }

    @Override
    public double calculateZOffset(IBoundingBox other, double offsetZ) {
        return internal.calculateZOffset(BoundingBox.from(other), offsetZ);
    }

    @Override
    public boolean intersects(Vec3d min, Vec3d max) {
        return internal.intersectsWith(AxisAlignedBB.getBoundingBox(min.x, min.y, min.z, max.x, max.y, max.z));
    }

    @Override
    public IBoundingBox expandToFit(IBoundingBox other) {
        Vec3d min = min();
        Vec3d max = max();

        min = min.min(other.min());
        max = max.max(other.max());

        return IBoundingBox.from(min, max);
    }

    @Override
    public Optional<Vec3d> intersectsSegment(Vec3d startVec, Vec3d endVec) {
        MovingObjectPosition result = internal.calculateIntercept(startVec.internal(), endVec.internal());
        return result == null ? Optional.empty() : Optional.of(new Vec3d(result.hitVec));
    }

    @Override
    public boolean contains(Vec3d vec) {
        return internal.isVecInside(vec.internal());
    }
}
