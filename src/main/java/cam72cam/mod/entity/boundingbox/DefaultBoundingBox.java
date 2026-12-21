package cam72cam.mod.entity.boundingbox;

import cam72cam.mod.math.Vec3d;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;

import java.util.Collection;
import java.util.Collections;
import java.util.Optional;

/** Default implementation of IBoundingBox, do not use directly! */
public class DefaultBoundingBox implements IBoundingBox {
    protected final AABB internal;
    private Vec3d minCached;
    private Vec3d centerCached;
    private Vec3d maxCached;

    public DefaultBoundingBox(AABB internal) {
        this.internal = internal;
    }

    @Override
    public Vec3d min() {
        if (minCached == null) {
            minCached = new Vec3d(internal.minX, internal.minY, internal.minZ);
        }
        return minCached;
    }

    @Override
    public Vec3d center() {
        if (centerCached == null) {
            centerCached = new Vec3d(internal.getCenter());
        }
        return centerCached;
    }

    @Override
    public Vec3d max() {
        if (maxCached == null) {
            maxCached = new Vec3d(internal.maxX, internal.maxY, internal.maxZ);
        }
        return maxCached;
    }

    @Override
    public IBoundingBox expand(Vec3d centered) {
        return IBoundingBox.from(internal.expandTowards(centered.x, centered.y, centered.z));
    }

    @Override
    public IBoundingBox contract(Vec3d centered) {
        return IBoundingBox.from(internal.contract(centered.x, centered.y, centered.z));
    }

    @Override
    public IBoundingBox grow(Vec3d val) {
        return IBoundingBox.from(internal.inflate(val.x, val.y, val.z));
    }

    @Override
    public IBoundingBox offset(Vec3d vec3d) {
        return IBoundingBox.from(internal.move(vec3d.internal()));
    }

    @Override
    public double calculateXOffset(IBoundingBox other, double offsetX) {
        return 0;// internal.calculateXOffset(BoundingBox.from(other), offsetX);
    }

    @Override
    public double calculateYOffset(IBoundingBox other, double offsetY) {
        return 0;//internal.calculateYOffset(BoundingBox.from(other), offsetY);
    }

    @Override
    public double calculateZOffset(IBoundingBox other, double offsetZ) {
        return 0;//internal.calculateZOffset(BoundingBox.from(other), offsetZ);
    }

    @Override
    public boolean intersects(Vec3d min, Vec3d max) {
        return internal.intersects(min.x, min.y, min.z, max.x, max.y, max.z);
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
        Collection<AABB> single = Collections.singleton(internal);
        BlockHitResult result = AABB.clip(single, startVec.internal(), endVec.internal(), BlockPos.ZERO);
        return result == null ? Optional.empty() : Optional.of(new Vec3d(result.getLocation()));
    }

    @Override
    public boolean contains(Vec3d vec) {
        return internal.contains(vec.internal());
    }

    public AABB getInternal() {
        return internal;
    }
}
