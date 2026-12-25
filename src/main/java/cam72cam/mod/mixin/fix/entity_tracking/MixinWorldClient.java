package cam72cam.mod.mixin.fix.entity_tracking;

import cam72cam.mod.entity.ModdedEntity;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.BlockPos;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Iterator;
import java.util.Set;

@Mixin(WorldClient.class)
public abstract class MixinWorldClient {
    @Shadow @Final private Set<Entity> entitySpawnQueue;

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
            if (current != pending || pending.isAddedToWorld() || pending.ticksExisted == 0) continue;
            double x = pending.serverPosX / 4096.0;
            double y = pending.serverPosY / 4096.0;
            double z = pending.serverPosZ / 4096.0;
            if (world.isBlockLoaded(new BlockPos(x, 0, z))) {
                pending.setPosition(x, y, z);
            }
        }
    }

    // Drop pending retries on explicit destroy, before the same ID can reappear.
    @Inject(method = "removeEntityFromWorld", at = @At("HEAD"), require = 1)
    private void umc$dropDestroyedStock(int id, org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Entity> cir) {
        Entity removed = ((WorldClient) (Object) this).getEntityByID(id);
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
