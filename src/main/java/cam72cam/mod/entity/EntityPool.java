package cam72cam.mod.entity;

import cam72cam.mod.Config;
import cam72cam.mod.ModCore;
import cam72cam.mod.event.CommonEvents;
import cam72cam.mod.math.Vec3i;
import cam72cam.mod.serialization.TagCompound;
import cam72cam.mod.world.World;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.Chunk;

import java.util.*;

/** One live object per vehicle UUID per server world, including unloaded vehicles. */
public final class EntityPool {
    private static final Map<World, EntityPool> INSTANCES = new IdentityHashMap<>();
    private static IEntityPoolPolicy policy;

    private final World world;
    private final Map<UUID, ModdedEntity> all = new HashMap<>();
    private final Collection<ModdedEntity> view = Collections.unmodifiableCollection(all.values());
    private final Map<UUID, Long> retryAfter = new HashMap<>();
    private final Map<UUID, Long> nextReport = new HashMap<>();
    private int ticks;

    private EntityPool(World world) {
        this.world = world;
    }

    public static void register(IEntityPoolPolicy impl) {
        boolean first = policy == null;
        policy = Objects.requireNonNull(impl);
        if (!first) return;
        World.registerLifecycleListener(new World.EntityLifecycleListener() {
            @Override
            public void onEntityAdded(net.minecraft.entity.Entity raw) {
                if (!(raw instanceof ModdedEntity) || raw.worldObj.isRemote || !policy.isEnabled()) return;
                ModdedEntity entity = (ModdedEntity) raw;
                if (!policy.shouldPool(entity.getSelf())) return;
                World world = World.get(raw.worldObj);
                if (world != null) get(world).joined(entity);
            }

            @Override
            public void onEntityRemoved(net.minecraft.entity.Entity raw) {
                if (!(raw instanceof ModdedEntity)) return;
                EntityPool pool = existing(raw.worldObj);
                if (pool == null || pool.all.get(raw.getPersistentID()) != raw) return;
                // Chunk.removeEntity does not reset this flag in 1.7.10.
                raw.addedToChunk = false;
                if (raw.isDead) pool.forget((ModdedEntity) raw);
            }
        });
        CommonEvents.Entity.JOIN.subscribe((level, raw) -> {
            if (!(raw instanceof ModdedEntity)) return true;
            EntityPool pool = existing(level);
            if (pool == null) return true;
            ModdedEntity current = pool.all.get(raw.getPersistentID());
            return current == null || current.isDead || current == raw;
        });
        World.onTick(world -> {
            if (!world.isServer) return;
            EntityPool pool = INSTANCES.get(world);
            if (pool != null) pool.tick();
        });
    }

    private static EntityPool existing(net.minecraft.world.World level) {
        if (level == null || level.isRemote) return null;
        World world = World.get(level.provider.dimensionId, false);
        return world != null && world.internal == level ? INSTANCES.get(world) : null;
    }

    /** Called before Chunk.onChunkLoad iterates the lists, for both sync and async IO. */
    public static void filterChunkCopies(Chunk chunk) {
        EntityPool pool = existing(chunk.worldObj);
        if (pool == null || pool.all.isEmpty()) return;
        for (List<?> section : chunk.entityLists) {
            for (Iterator<?> it = section.iterator(); it.hasNext();) {
                Object raw = it.next();
                if (!(raw instanceof ModdedEntity)) continue;
                ModdedEntity copy = (ModdedEntity) raw;
                ModdedEntity current = pool.all.get(copy.getUUID());
                if (current == null || current.isDead || current == copy) continue;
                if (copy.ridingEntity != null || copy.riddenByEntity != null || copy.getSelf() == null
                        || current.getSelf().getClass() != copy.getSelf().getClass()) continue;
                it.remove();
                copy.addedToChunk = false;
                chunk.setChunkModified();
            }
        }
    }

    public static void afterChunkSave(Chunk chunk) {
        if (chunk.isChunkLoaded) return;
        EntityPool pool = existing(chunk.worldObj);
        if (pool == null || pool.all.isEmpty()) return;
        // Vanilla has queued removal and serialized the chunk. Do not let
        // Forge.fetchDormantChunk reset the ID of a vehicle now running elsewhere.
        for (List<?> section : chunk.entityLists) {
            section.removeIf(e -> e instanceof ModdedEntity && pool.all.get(((ModdedEntity) e).getUUID()) == e);
        }
    }

    public static EntityPool get(World world) {
        return INSTANCES.computeIfAbsent(Objects.requireNonNull(world), EntityPool::new);
    }

    public static void unload(World world) {
        INSTANCES.remove(world);
    }

    public static CustomEntity lookupOfflineEntity(World world, UUID uuid) {
        if (!world.isServer || policy == null || !policy.isEnabled()) return null;
        EntityPool pool = INSTANCES.get(world);
        ModdedEntity entity = pool == null ? null : pool.getEntity(uuid);
        return entity == null ? null : entity.getSelf();
    }

    public Collection<ModdedEntity> getAllEntities() {
        return view;
    }

    public ModdedEntity getEntity(UUID uuid) {
        ModdedEntity e = all.get(uuid);
        return e == null || e.isDead ? null : e;
    }

    public ModdedEntity createFromTagCompound(TagCompound data) {
        ModdedEntity entity = world.createModdedEntity(data);
        ModdedEntity current = getEntity(entity.getUUID());
        if (current != null) return current;
        if (!world.isServer || policy == null || !policy.shouldPool(entity.getSelf()) || entity.refusedToJoin != null) {
            throw new IllegalArgumentException("Cannot pool entity " + entity.getUUID());
        }
        entity.addedToChunk = false;
        all.put(entity.getUUID(), entity);
        return entity;
    }

    private void joined(ModdedEntity e) {
        UUID id = e.getUUID();
        ModdedEntity current = getEntity(id);
        if (current != null && current != e) {
            // A forceSpawn entity can bypass cancellation of the Forge join event.
            e.setDead();
            return;
        }
        all.put(id, e);
        retryAfter.remove(id);
        if (e.addedToChunk) policy.onEntitySpawned(e);
    }

    private void forget(ModdedEntity e) {
        UUID id = e.getUUID();
        if (all.get(id) != e) return;
        all.remove(id);
        retryAfter.remove(id);
        nextReport.remove(id);
    }

    private void tick() {
        if (all.isEmpty()) return;
        boolean enabled = policy.isEnabled();
        boolean fullScan = ++ticks >= Math.max(1, policy.getProximityInterval());
        if (fullScan) ticks = 0;
        boolean scan = (fullScan || ticks % 4 == 0) && !world.internal.playerEntities.isEmpty();
        // Loading a chunk or ticking a vehicle can synchronously add/remove other vehicles.
        for (ModdedEntity e : new ArrayList<>(all.values())) {
            if (all.get(e.getUUID()) != e) continue;
            try {
                if (e.isDead) {
                    forget(e);
                    continue;
                }
                // Crossing into an unloaded chunk can clear addedToChunk while the
                // world and tracker still own the entity. Detach before offline motion.
                if (!e.addedToChunk && world.internal.getEntityByID(e.getEntityId()) == e) detach(e);
                if (!enabled) {
                    if (!e.addedToChunk) spawn(e);
                    if (e.addedToChunk) forget(e);
                    continue;
                }
                if (scan && (fullScan || !e.addedToChunk)) checkProximity(e);
                // The world will tick a successful wake later in this same tick.
                if (!e.addedToChunk && !e.isDead) e.offlineTick();
                if (e.isDead) forget(e);
            } catch (Exception ex) {
                ModCore.catching(ex, "Entity pool tick failed for %s", e.getUUID());
            }
        }
    }

    private void checkProximity(ModdedEntity e) {
        if (e.riddenByEntity != null || e.ridingEntity != null || (e.getPassengerCount() > 0 && !e.getSelf().getPassengers().isEmpty())) return;
        double nearest = Double.MAX_VALUE;
        EntityPlayer closest = null;
        for (Object raw : world.internal.playerEntities) {
            EntityPlayer player = (EntityPlayer) raw;
            if (player.isDead) continue;
            double distance = player.getDistanceSqToEntity(e);
            if (distance < nearest) {
                nearest = distance;
                closest = player;
            }
        }
        if (closest == null) return;
        if (!e.addedToChunk) {
            if (nearest < policy.getSpawnDistanceSq()) spawn(e);
        } else if (nearest > policy.getDespawnDistanceSq()) {
            detach(e);
        } else if (Config.DebugEntityPool && closest instanceof EntityPlayerMP && nearest < policy.getSpawnDistanceSq()) {
            inspectVisibility(e, (EntityPlayerMP) closest);
        }
    }

    private void detach(ModdedEntity e) {
        // removePlayerEntityDangerously calls setDead -> IKillable.onRemoved.
        // Pool transitions are not kills; still notify vanilla's tracker and UMC.
        if (e.addedToChunk && world.internal.getChunkProvider().chunkExists(e.chunkCoordX, e.chunkCoordZ)) {
            Chunk chunk = world.internal.getChunkFromChunkCoords(e.chunkCoordX, e.chunkCoordZ);
            chunk.removeEntity(e);
            chunk.setChunkModified();
        }
        e.addedToChunk = false;
        world.internal.loadedEntityList.remove(e);
        world.internal.onEntityRemoved(e);
    }

    public void spawn(ModdedEntity e) {
        UUID id = e.getUUID();
        if (e.addedToChunk || getEntity(id) != e || world.getTicks() < retryAfter.getOrDefault(id, 0L)) return;
        int x = (int) Math.floor(e.posX) >> 4;
        int z = (int) Math.floor(e.posZ) >> 4;
        // loadChunk also clears a pending drop; provideChunk may return a dummy.
        world.internal.getChunkProvider().loadChunk(x, z);
        if (e.addedToChunk || getEntity(id) != e) return;
        if (!policy.isEnabled()) world.keepLoaded(new Vec3i(x << 4, 0, z << 4));
        if (!world.internal.spawnEntityInWorld(e)) {
            retryAfter.put(id, world.getTicks() + 20);
            report(e, "spawn rejected; retaining offline instance");
        }
    }

    private void inspectVisibility(ModdedEntity e, EntityPlayerMP player) {
        if (!(world.internal instanceof WorldServer) || world.getTicks() < nextReport.getOrDefault(e.getUUID(), 0L)) return;
        WorldServer server = (WorldServer) world.internal;
        int range = MinecraftServer.getServer().getConfigurationManager().getEntityViewDistance();
        if (Math.max(Math.abs(e.posX - player.posX), Math.abs(e.posZ - player.posZ)) > range) return;
        if (server.getEntityByID(e.getEntityId()) != e) report(e, "world ID mismatch");
        else if (!server.getEntityTracker().getTrackingPlayers(e).contains(player)) {
            boolean watching = server.getPlayerManager().isPlayerWatchingChunk(player, e.chunkCoordX, e.chunkCoordZ);
            report(e, watching ? "not tracked" : "chunk not watched");
        }
    }

    private void report(ModdedEntity e, String reason) {
        long now = world.getTicks();
        if (!Config.DebugEntityPool || now < nextReport.getOrDefault(e.getUUID(), 0L)) return;
        ModCore.info("[EntityPool] %s dim=%d tick=%d uuid=%s id=%d chunk=%d,%d", reason, world.getId(), now,
                e.getUUID(), e.getEntityId(), e.chunkCoordX, e.chunkCoordZ);
        nextReport.put(e.getUUID(), now + 600);
    }
}
