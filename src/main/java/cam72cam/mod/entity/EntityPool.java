package cam72cam.mod.entity;

import cam72cam.mod.ModCore;
import cam72cam.mod.math.Vec3d;
import cam72cam.mod.serialization.TagCompound;
import cam72cam.mod.world.World;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;

import java.util.*;

/**
 * 离线实体池：让车辆类实体脱离 MC 区块 tick 独立运行。
 *
 * 核心思路（Create 式）：
 *   - Simulation 通过 CustomEntity 驱动逻辑，不依赖 ModdedEntity 是否在世界里
 *   - ModdedEntity 只是"临时躯壳"，进出世界时全部销毁重建，绕过 1.21 状态机残留
 *   - 每个 UUID 在池里始终关联一个 ModdedEntity（在线或孤儿），Simulation / 持久化都不用改
 */
public class EntityPool {
    private static final Map<World, EntityPool> INSTANCES = new HashMap<>();
    private static IEntityPoolPolicy policy = null;
    private static boolean registered = false;

    public static void register(IEntityPoolPolicy policyImpl) {
        policy = policyImpl;
        if (registered) return;
        registered = true;

        World.registerLifecycleListener(new World.EntityLifecycleListener() {
            @Override
            public void onEntityAdded(Entity entity) {
                if (!(entity instanceof ModdedEntity me)) return;
                World w = World.get(me.level());
                if (w == null || !w.isServer || policy == null || !policy.isEnabled()) return;
                if (!policy.shouldPool(me.getSelf())) return;

                EntityPool pool = get(w);
                UUID uuid = me.getUUID();

                ModdedEntity existing = pool.all.get(uuid);
                if (existing != null && existing != me) {
                    // 世界里来了一个 me（.mca 加载或 addFreshEntity 成功），
                    // 池里有 existing（孤儿）。让 me 接管，existing 丢弃。
                    final TagCompound mergedData;
                    try {
                        mergedData = existing.serializeToTagCompound();
                    } catch (Exception ex) {
                        ModCore.catching(ex, "Failed to serialize existing %s", uuid);
                        pool.all.remove(uuid);
                        me.setAddedToChunk(true);
                        pool.all.put(uuid, me);
                        return;
                    }
                    pool.all.remove(uuid);
                    me.setAddedToChunk(true);
                    pool.all.put(uuid, me);
                    try {
                        me.deserializeFromTagCompound(mergedData);
                    } catch (Exception ex) {
                        ModCore.catching(ex, "Failed to merge data into %s", uuid);
                    }
                    try {
                        policy.onEntitySpawned(me);
                    } catch (Exception ex) {
                        ModCore.catching(ex, "policy.onEntitySpawned failed for %s", uuid);
                    }
                    return;
                }

                me.setAddedToChunk(true);
                if (existing == null) {
                    pool.all.put(uuid, me);
                    try {
                        policy.onEntitySpawned(me);
                    } catch (Exception ex) {
                        ModCore.catching(ex, "policy.onEntitySpawned failed for %s", uuid);
                    }
                }
            }

            @Override
            public void onEntityRemoved(Entity entity) {
                if (!(entity instanceof ModdedEntity me)) return;
                World w = World.get(me.level());
                if (w == null || !w.isServer || policy == null || !policy.isEnabled()) return;

                EntityPool pool = get(w);
                UUID uuid = me.getUUID();
                if (pool.activelyDespawning.contains(uuid)) return;

                ModdedEntity current = pool.all.get(uuid);
                if (current != me) return;

                // Tracking can stop while the section still owns this UUID. Do not
                // mutate the section from inside its tracking callback.
                if (me.isRemoved() && me.getRemovalReason() != Entity.RemovalReason.UNLOADED_TO_CHUNK) {
                    pool.all.remove(uuid);
                    pool.retryAfter.remove(uuid);
                } else {
                    me.setAddedToChunk(false);
                    pool.trackingLost.add(me);
                }
            }
        });

        World.onTick(EntityPool::onWorldTick);
    }

    public static void unload(World world) {
        INSTANCES.remove(world);
    }

    public static CustomEntity lookupOfflineEntity(World world, UUID uuid) {
        if (!world.isServer || policy == null || !policy.isEnabled()) return null;
        EntityPool pool = INSTANCES.get(world);
        ModdedEntity e = pool == null ? null : pool.all.get(uuid);
        return e == null || e.isRemoved() ? null : e.getSelf();
    }

    /** @deprecated Use the world-scoped overload. Kept for binary compatibility. */
    @Deprecated
    public static CustomEntity lookupOfflineEntity(UUID uuid) {
        if (policy == null || !policy.isEnabled()) return null;
        for (EntityPool pool : INSTANCES.values()) {
            ModdedEntity e = pool.all.get(uuid);
            if (e != null) {
                CustomEntity self = e.getSelf();
                if (self != null) return self;
            }
        }
        return null;
    }

    public static EntityPool get(World world) {
        return INSTANCES.computeIfAbsent(world, EntityPool::new);
    }

    private final World world;
    private final Map<UUID, ModdedEntity> all = new HashMap<>();
    private final Set<UUID> activelyDespawning = new HashSet<>();
    private final Set<ModdedEntity> trackingLost = Collections.newSetFromMap(new IdentityHashMap<>());
    private static final int WAKE_INTERVAL = 4;
    private int tickCounter = 0;
    private final Set<ModdedEntity> pendingJoins = Collections.newSetFromMap(new IdentityHashMap<>());

    // NeoForge posts the join event before it checks UUID uniqueness.
    public static boolean isPendingJoin(World world, ModdedEntity entity) {
        EntityPool pool = INSTANCES.get(world);
        return pool != null && pool.pendingJoins.contains(entity);
    }

    private EntityPool(World world) {
        this.world = world;
    }

    private static void onWorldTick(World w) {
        if (!w.isServer || policy == null) return;
        EntityPool pool = INSTANCES.get(w);
        if (pool == null) return;

        pool.resolveTrackingLoss();
        if (!policy.isEnabled()) {
            pool.flushAndDisable();
            return;
        }
        pool.tick();
    }

    private void resolveTrackingLoss() {
        if (trackingLost.isEmpty()) return;
        for (ModdedEntity e : new ArrayList<>(trackingLost)) {
            trackingLost.remove(e);
            UUID uuid = e.getUUID();
            if (all.get(uuid) != e || e.isAddedToChunk()) continue;
            if (e.isRemoved() && e.getRemovalReason() != Entity.RemovalReason.UNLOADED_TO_CHUNK) {
                all.remove(uuid);
                retryAfter.remove(uuid);
                continue;
            }
            if (!(e.level() instanceof ServerLevel sl)) continue;
            if (sl.getEntity(uuid) == e) {
                restoreTracking(e);
            } else if (!e.isRemoved() && e.getPassengerCount() > 0) {
                world.keepLoaded(e.getSelf().getBlockPosition());
                trackingLost.add(e);
            } else {
                // Detach before offlineTick can move a still-registered shell.
                despawn(e);
            }
        }
    }

    private void restoreTracking(ModdedEntity e) {
        e.setAddedToChunk(true);
        retryAfter.remove(e.getUUID());
        world.onEntityAdded(e);
        notifySpawned(e);
    }

    private void tick() {
        // 只 tick 孤儿 ModdedEntity（不在世界里的），用 offlineTick 绕过 sync/乘客/dataManager
        for (ModdedEntity e : all.values()) {
            if (!e.isAddedToChunk() && !e.isRemoved()) {
                try {
                    e.offlineTick();
                } catch (Exception ex) {
                    ModCore.catching(ex, "Offline tick failed for %s", e.getUUID());
                }
            }
        }

        // Only wake offline stock between full scans. Despawn stays on the IR cadence.
        boolean fullScan = ++tickCounter >= policy.getProximityInterval();
        if (fullScan) tickCounter = 0;
        if (!fullScan && tickCounter % WAKE_INTERVAL != 0) return;
        try {
            checkProximity(fullScan);
        } catch (Exception ex) {
            ModCore.catching(ex, "checkProximity failed in world %s", world.getId());
        }
    }

    private void checkProximity(boolean fullScan) {
        List<Player> players = world.getEntities(Player.class);
        if (players.isEmpty()) return;
        double spawnSq = policy.getSpawnDistanceSq();
        double despawnSq = policy.getDespawnDistanceSq();

        // Loading a chunk can synchronously register additional vehicles.
        for (ModdedEntity e : new ArrayList<>(all.values())) {
            if (e.isRemoved() || (!fullScan && e.isAddedToChunk())) continue;
            double distSq = nearestPlayerDistSq(players, new Vec3d(e.position()));
            if (e.isAddedToChunk() ? distSq <= despawnSq : distSq >= spawnSq) continue;
            if (all.get(e.getUUID()) != e) continue;
            CustomEntity self = e.getSelf();
            if (self != null && !self.getPassengers().isEmpty()) continue;
            if (e.isAddedToChunk()) despawn(e);
            else spawn(e);
        }
    }

    private double nearestPlayerDistSq(List<Player> players, Vec3d pos) {
        double best = Double.MAX_VALUE;
        for (Player p : players) {
            double d = p.internal.position().distanceToSqr(pos.internal());
            if (d < best) best = d;
        }
        return best;
    }

    /**
     * 车离开视野：销毁当前 ModdedEntity，用它的完整 NBT 重建一个孤儿 ModdedEntity，
     * 让 CustomEntity.internal 指向新孤儿。Simulation 通过 CustomEntity 继续驱动。
     *
     * 关键：新孤儿从未进入过世界，1.21 状态机对它无任何记录。
     */
    private void despawn(ModdedEntity real) {
        if (!(real.level() instanceof ServerLevel)) return;

        UUID uuid = real.getUUID();
        activelyDespawning.add(uuid);
        try {
            if (real.getPassengerCount() > 0) {
                ModCore.warn("[POOL] despawn %s: still has passengers, skipping", uuid);
                return;
            }

            CustomEntity self = real.getSelf();
            if (self == null) {
                ModCore.warn("[POOL] despawn %s: self is null", uuid);
                return;
            }

            TagCompound data;
            try {
                data = real.serializeToTagCompound();
            } catch (Exception ex) {
                ModCore.catching(ex, "despawn %s: serialize failed", uuid);
                return;
            }

            // The vanilla removal callback owns section, tracker and UUID cleanup.
            // A hidden entity has already stopped tracking; never remove it twice.
            if (!real.isRemoved()) real.discard();

            EntityType type = real.getType();
            ModdedEntity orphan = new ModdedEntity(type, real.level(), self);
            orphan.deserializeFromTagCompound(data);
            orphan.setAddedToChunk(false);

            all.put(uuid, orphan);
            retryAfter.remove(uuid);
        } catch (Exception ex) {
            ModCore.catching(ex, "despawn failed for %s", uuid);
        } finally {
            activelyDespawning.remove(uuid);
        }
    }

    // Bound repeat attempts without permanently blacklisting a vehicle.
    private final Map<UUID, Long> retryAfter = new HashMap<>();

    private void spawn(ModdedEntity orphan) {
        if (orphan.isAddedToChunk() || orphan.isRemoved()) return;
        if (!(orphan.level() instanceof ServerLevel sl)) return;
        UUID uuid = orphan.getUUID();
        if (all.get(uuid) != orphan || sl.getGameTime() < retryAfter.getOrDefault(uuid, Long.MIN_VALUE)) return;
        CustomEntity self = orphan.getSelf();
        if (self == null) return;

        // A FULL terrain chunk need not be ready for entity ticks. Request the
        // normal stock ticket first and retry on the next wake scan if needed.
        if (!sl.entityManager.canPositionTick(orphan.chunkPosition())) {
            world.keepLoaded(self.getBlockPosition());
        }
        if (all.get(uuid) != orphan || orphan.isRemoved() || orphan.isAddedToChunk()) return;
        Entity present = sl.getEntity(uuid);
        if (present == orphan) {
            restoreTracking(orphan);
            return;
        }
        if (present instanceof ModdedEntity worldMe && worldMe.getType() == orphan.getType() && !worldMe.isRemoved()) {
            worldMe.deserializeFromTagCompound(orphan.serializeToTagCompound());
            finishSpawn(orphan, worldMe);
            return;
        }

        if (present != null || sl.entityManager.isLoaded(uuid)) {
            // A different or still hidden owner must finish its own lifecycle.
            ModCore.debug("[POOL] wake deferred: UUID still registered %s at %s", uuid, orphan.chunkPosition());
            return;
        }
        if (!sl.entityManager.canPositionTick(orphan.chunkPosition())) return;

        TagCompound data = orphan.serializeToTagCompound();
        boolean accepted = false;
        try {
            // The constructor rebinds the shared CustomEntity. Keep the old shell
            // until the level accepts the new one, including all join listeners.
            ModdedEntity real = new ModdedEntity(orphan.getType(), sl, self);
            real.deserializeFromTagCompound(data);
            pendingJoins.add(real);
            try {
                accepted = sl.addFreshEntity(real);
            } finally {
                pendingJoins.remove(real);
            }
            if (accepted) {
                finishSpawn(orphan, real);
                world.onEntityAdded(real);
            }
        } finally {
            if (!accepted) {
                self.setup(orphan);
                orphan.setAddedToChunk(false);
                retryAfter.put(uuid, sl.getGameTime() + 20);
                ModCore.warn("[POOL] Could not spawn %s in %s; keeping offline for retry", uuid, world.getId());
            }
        }
    }

    private void finishSpawn(ModdedEntity orphan, ModdedEntity real) {
        UUID uuid = orphan.getUUID();
        all.put(uuid, real);
        real.setAddedToChunk(true);
        retryAfter.remove(uuid);
        orphan.discard();
        notifySpawned(real);
    }

    private void notifySpawned(ModdedEntity real) {
        UUID uuid = real.getUUID();
        try {
            policy.onEntitySpawned(real);
        } catch (Exception ex) {
            ModCore.catching(ex, "policy.onEntitySpawned failed for %s", uuid);
        }
    }

    private void flushAndDisable() {
        if (all.isEmpty()) return;
        for (ModdedEntity e : new ArrayList<>(all.values())) {
            if (!e.isAddedToChunk() && !e.isRemoved()) {
                try {
                    spawn(e);
                } catch (Exception ex) {
                    ModCore.catching(ex, "flushAndDisable failed for %s", e.getUUID());
                }
            }
        }
        // A failed flush must keep the offline copy available for the next retry.
        all.values().removeIf(e -> e.isAddedToChunk() || e.isRemoved());
        retryAfter.keySet().retainAll(all.keySet());
        activelyDespawning.clear();
    }

    public Collection<ModdedEntity> getAllEntities() {
        return all.values();
    }

    public ModdedEntity getEntity(UUID uuid) {
        return all.get(uuid);
    }

    /**
     * 从持久化数据恢复实体。
     * 如果世界已有同 UUID 的实体（.mca 加载），合并数据进它。
     * 否则创建一个孤儿 ModdedEntity（不 addFreshEntity），由 pool.tick 驱动。
     */
    public ModdedEntity createFromTagCompound(TagCompound data) {
        UUID uuid = data.internal.contains("UUID") ? data.internal.getUUID("UUID") : null;
        if (uuid != null && world.internal instanceof ServerLevel sl) {
            Entity worldExisting = sl.getEntity(uuid);
            if (worldExisting instanceof ModdedEntity me) {
                try {
                    me.deserializeFromTagCompound(data);
                } catch (Exception ex) {
                    ModCore.catching(ex, "Failed to merge file data into world entity %s", uuid);
                }
                me.setAddedToChunk(true);
                if (policy != null && policy.shouldPool(me.getSelf())) {
                    all.put(uuid, me);
                }
                return me;
            }
        }

        ModdedEntity e = world.createModdedEntity(data);
        e.deserializeFromTagCompound(data);
        e.setAddedToChunk(false);
        if (policy != null && policy.shouldPool(e.getSelf())) {
            all.put(e.getUUID(), e);
        }
        return e;
    }
}