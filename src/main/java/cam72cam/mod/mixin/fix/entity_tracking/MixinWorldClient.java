package cam72cam.mod.mixin.fix.entity_tracking;

import cam72cam.mod.entity.ModdedEntity;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Iterator;
import java.util.Set;

@Mixin(WorldClient.class)
public abstract class MixinWorldClient {
    @Shadow private Set<Entity> entitySpawnQueue;

    // Unloaded stock no longer ticks, so IR cannot advance its position. Vanilla
    // still updates serverPos from movement packets, but retries at the old pos.
    @Inject(method = "tick", at = @At("HEAD"), require = 1)
    private void umc$retryTrackedStock(CallbackInfo ci) {
        if (entitySpawnQueue.isEmpty()) return;
        WorldClient world = (WorldClient) (Object) this;
        for (Iterator<Entity> it = entitySpawnQueue.iterator(); it.hasNext();) {
            Entity pending = it.next();
            if (!(pending instanceof ModdedEntity)) continue;
            Entity current = world.getEntityByID(pending.getEntityId());
            if (pending.isDead || (current != null && current != pending)) {
                it.remove();
                continue;
            }
            if (current != pending) continue;
            double x = pending.serverPosX / 32.0;
            double y = pending.serverPosY / 32.0;
            double z = pending.serverPosZ / 32.0;
            if (!world.getChunkFromChunkCoords((int) Math.floor(x) >> 4, (int) Math.floor(z) >> 4).isEmpty()) {
                pending.setPosition(x, y, z);
                pending.lastTickPosX = pending.prevPosX = x;
                pending.lastTickPosY = pending.prevPosY = y;
                pending.lastTickPosZ = pending.prevPosZ = z;
            }
        }
    }

    // Covers both explicit destroy packets and replacement in addEntityToWorld.
    @Inject(method = "removeEntity", at = @At("HEAD"), require = 1)
    private void umc$dropDestroyedStock(Entity removed, CallbackInfo ci) {
        if (removed instanceof ModdedEntity) entitySpawnQueue.remove(removed);
    }

    // Let World notify its listeners first. The remaining vanilla set operations
    // compare by ID and would evict a replacement inserted before this callback.
    @Inject(method = "onEntityRemoved", at = @At(value = "INVOKE",
            target = "Ljava/util/Set;contains(Ljava/lang/Object;)Z", remap = false), cancellable = true, require = 1)
    private void umc$keepReplacement(Entity removed, CallbackInfo ci) {
        if (!(removed instanceof ModdedEntity)) return;
        Entity current = ((WorldClient) (Object) this).getEntityByID(removed.getEntityId());
        if (current instanceof ModdedEntity && current != removed && !current.isDead) {
            ci.cancel();
        }
    }
}
