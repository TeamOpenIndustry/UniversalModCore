package cam72cam.mod.world;

import cam72cam.mod.MinecraftClient;
import cam72cam.mod.ModCore;
import cam72cam.mod.block.BlockEntity;
import cam72cam.mod.block.BlockType;
import cam72cam.mod.block.IBlockTypeBlock;
import cam72cam.mod.block.tile.TileEntity;
import cam72cam.mod.entity.*;
import cam72cam.mod.entity.boundingbox.BoundingBox;
import cam72cam.mod.entity.boundingbox.DefaultBoundingBox;
import cam72cam.mod.entity.boundingbox.IBoundingBox;
import cam72cam.mod.event.ClientEvents;
import cam72cam.mod.event.CommonEvents;
import cam72cam.mod.fluid.ITank;
import cam72cam.mod.item.IInventory;
import cam72cam.mod.item.ItemStack;
import cam72cam.mod.math.Vec3d;
import cam72cam.mod.math.Vec3i;
import cam72cam.mod.util.Facing;
import cam72cam.mod.serialization.TagCompound;
import net.minecraft.block.*;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.client.network.NetHandlerPlayClient;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.inventory.ISidedInventory;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.EnumSkyBlock;
import net.minecraftforge.common.IPlantable;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.fluids.IFluidHandler;

import java.util.*;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/** Wraps both ClientWorld and ServerWorld */
public class World {

    /* Static access to loaded worlds */
    private static final Map<Integer, World> clientWorlds = new HashMap<>();
    private static final Map<Integer, World> serverWorlds = new HashMap<>();
    private static final Queue<Consumer<World>> onTicks = new ConcurrentLinkedDeque<>();

    /** Internal, do not use */
    public final net.minecraft.world.World internal;
    /** isClient == world.isRemote */
    public final boolean isClient;
    /** isServer != world.isRemote */
    public final boolean isServer;

    private final Map<Integer, Entity> entityByID = new HashMap<>();
    private final Map<UUID, Entity> entityByUUID = new HashMap<>();
    private final Map<Class<?>, List<Entity>> entitiesByClass = new HashMap<>();

    public final WorldEntityTracker tracker = new WorldEntityTracker();

    /* World Initialization */

    private World(net.minecraft.world.World world) {
        internal = world;
        isClient = world.isRemote;
        isServer = !world.isRemote;
    }

    /** Helper function to get a world map (client or server) */
    private static Map<Integer, World> getWorldMap(net.minecraft.world.World world) {
        return world.isRemote ? clientWorlds : serverWorlds;
    }
    /** Helper function to get a world in it's respective map */
    private static World getWorld(net.minecraft.world.World world){
        return getWorldMap(world).get(world.provider.dimensionId);
    }

    /** Load world hander, sets up maps and internal handlers */
    private static void loadWorld(net.minecraft.world.World world) {
        //HACK for fake world created by other mods
        if(world.isRemote && world instanceof WorldClient
                && (((WorldClient) world).sendQueue == null
                    || ((WorldClient)world).sendQueue.getClass() != NetHandlerPlayClient.class)){ //Essentials use their own fakeNetHandler
            //Meaning it is a "fake world" created by other mods for rendering
            return;
        }

        World previous = getWorld(world);
        if (previous == null || previous.internal != world) {
            if (previous != null) previous.unload();
            World worldWrap = new World(world);
            getWorldMap(world).put(worldWrap.getId(), worldWrap);
            world.addWorldAccess(new WorldEventListener(worldWrap));
        }
    }

    /** Called from Event system, wires into common world events */
    public static void registerEvents() {
        CommonEvents.World.LOAD.subscribe(World::loadWorld);

        CommonEvents.World.UNLOAD.subscribe(world -> {
            World current = getWorld(world);
            if (current != null && current.internal == world) {
                getWorldMap(world).remove(world.provider.dimensionId);
                current.unload();
            }
        });

        CommonEvents.World.TICK.subscribe(world -> {
            World current = get(world);
            if (current == null) return;
            onTicks.forEach(fn -> fn.accept(current));
            current.checkLoadedEntities();
        });
    }

    private void unload() {
        EntityPool.unload(this);
        entityByID.clear();
        entityByUUID.clear();
        entitiesByClass.clear();
    }

    public static void registerClientEvnets() {
        ClientEvents.TICK.subscribe(() -> {
            if (MinecraftClient.isReady()) {
                MinecraftClient.getPlayer().getWorld().checkLoadedEntities();
            }
        });
    }

    private void checkLoadedEntities() {
        if (this.getTicks() % 1000 == 0) {
            List ments = new ArrayList(internal.loadedEntityList);
            // Only our modded entities
            ments.removeIf(o -> !(o instanceof ModdedEntity) || ((ModdedEntity) o).isDead);

            // Lowest ID's first
            ments.sort(Comparator.comparingInt(o -> ((net.minecraft.entity.Entity) o).getEntityId()));

            Map<UUID, net.minecraft.entity.Entity> keeps = new HashMap<>();
            for (Object o : ments) {
                net.minecraft.entity.Entity ent = (net.minecraft.entity.Entity) o;
                // Never discard the pool owner in favour of an older chunk copy.
                CustomEntity owner = EntityPool.lookupOfflineEntity(this, ent.getUniqueID());
                if (owner != null) keeps.put(ent.getUniqueID(), owner.internal);
                else keeps.putIfAbsent(ent.getUniqueID(), ent);
            }
            ments.removeIf(o -> keeps.get(((ModdedEntity) o).getUUID()) == o);
            if (!ments.isEmpty()) {
                ModCore.warn("BUG: Removing %s duplicated Entities", ments.size());
                for (Object ment : ments) {
                    internal.removeEntity((ModdedEntity) ment);
                }
            }
        }

        // Once a second scan entities that may have de-sync'd with the UMC world
        if (this.getTicks() % 20 == 0) {
            for (Object entityObj : this.internal.loadedEntityList) {
                net.minecraft.entity.Entity entity = (net.minecraft.entity.Entity) entityObj;
                if (entity.isDead) continue;
                if (!this.entityByID.containsKey(entity.getEntityId())) {
                    ModCore.warn("Adding entity that was not wrapped correctly %s - %s", entity.getUniqueID(), entity);
                    if (entity instanceof EntityPlayerMP && !this.internal.playerEntities.contains(entity)) {
                        // if player is no longer online then remove player from loadedEntityList
                        this.internal.loadedEntityList.remove(entity);
                        ModCore.warn("Removing entity with uuid %s from loadedEntityList", entity.getUniqueID());
                        return;
                    }
                    this.onEntityAdded(entity);
                }
            }
            for (int entityId : new ArrayList<>(this.entityByID.keySet())) {
                if (this.internal.getEntityByID(entityId) == null) {
                    Entity entity = this.entityByID.get(entityId);
                    if (entity != null && !this.internal.loadedEntityList.contains(entity.internal)) {
                        ModCore.warn("Dropping entity that was not removed correctly %s - %s", entity.getUUID(), entity);
                        this.onEntityRemoved(entity.internal);
                    }
                }
            }
            for (Map.Entry<UUID, Entity> entry : new HashSet<>(this.entityByUUID.entrySet())) {
                UUID uuid = entry.getKey();
                Entity entity = entry.getValue();

                // 1.7.10 desync's UUIDs between client and server.  We fix that in the entity, but need to update the mapping
                if (!uuid.equals(entity.getUUID())) {
                    ModCore.warn("1.7.10 UUID Desync.  Fixing...");
                    this.entityByUUID.remove(uuid);
                    this.entityByUUID.put(entity.getUUID(), entity);
                }
            }
        }
    }

    /** Turn a MC world into a UMC world */
    public static World get(net.minecraft.world.World world) {
        if (world == null) {
            return null;
        }

        // Bspkrs helper
        if (world.getClass().toString().contains("Fake")) {
            return null;
        }

        if (getWorld(world) == null) {
            // WTF forge
            // I should NOT need to do this
            loadWorld(world);
        }

        World current = getWorld(world);
        return current != null && current.internal == world ? current : null;
    }

    /** Based on dim/isRemote get the corresponding UMC world.  Not recommended for general use. */
    public static World get(int dimID, boolean isClient) {
        return (isClient ? clientWorlds : serverWorlds).get(dimID);
    }

    /** Add tick handler */
    public static void onTick(Consumer<World> fn) {
        onTicks.add(fn);
    }

    /** World's internal ID, Not recommended for general use. */
    public int getId() {
        return internal.provider.dimensionId;
    }

    /** Stable across client/server and independent of translated provider names. */
    public String getStringId() {
        switch (getId()) {
            case 0: return "overworld";
            case -1: return "the_nether";
            case 1: return "the_end";
            default: return "dim_" + getId();
        }
    }

    /* Event Methods */

    /**
     * Handle tracking entities that have been added to the internal world.
     * Wiring from WorldEventListener
     */
    void onEntityAdded(net.minecraft.entity.Entity entityIn) {
        Entity previous = entityByID.get(entityIn.getEntityId());
        if (previous != null) {
            if (previous.internal == entityIn) return;
            // A re-tracked entity can arrive before the old client's removal callback.
            // MC Entity.equals compares numeric IDs, not the two object instances.
            forgetEntity(previous.internal);
        }

        Entity entity;
        if (entityIn instanceof ModdedEntity) {
            entity = ((ModdedEntity) entityIn).getSelf();
            tracker.join((ModdedEntity) entityIn);
        } else if (entityIn instanceof EntityPlayer) {
            entity = new Player((EntityPlayer) entityIn);
        } else if (entityIn instanceof EntityLiving) {
            entity = new Living((EntityLiving) entityIn);
        } else if (entityIn instanceof EntityItem) {
            entity = new cam72cam.mod.entity.ItemEntity((EntityItem) entityIn);
        } else {
            entity = new Entity(entityIn);
        }
        entitiesByClass.putIfAbsent(entity.getClass(), new ArrayList<>());
        entitiesByClass.get(entity.getClass()).add(entity);
        entityByID.put(entityIn.getEntityId(), entity);
        entityByUUID.put(entity.getUUID(), entity);

        for (EntityLifecycleListener l : lifecycleListeners) {
            try { l.onEntityAdded(entityIn); } catch (Exception e) { ModCore.catching(e); }
        }
    }

    private void forgetEntity(net.minecraft.entity.Entity entity) {
        Entity current = entityByID.get(entity.getEntityId());
        if (current != null && current.internal == entity) {
            entityByID.remove(entity.getEntityId());
            if (entityByUUID.get(entity.getUniqueID()) == current) {
                entityByUUID.remove(entity.getUniqueID());
            }
            entitiesByClass.get(current.getClass()).removeIf(inner -> inner.internal == entity);
        }
        if (entity instanceof ModdedEntity) {
            tracker.leave((ModdedEntity) entity);
        }
    }

    /**
     * Handle tracking entities that have been removed from the internal world.
     * Wiring from WorldEventListener
     */
    void onEntityRemoved(net.minecraft.entity.Entity entity) {
        if(entity == null) {
            ModCore.warn("Somehow removed a null entity?");
            return;
        }
        forgetEntity(entity);

        for (EntityLifecycleListener l : lifecycleListeners) {
            try { l.onEntityRemoved(entity); } catch (Exception e) { ModCore.catching(e); }
        }
    }

    /* Entity Methods */

    /** Find a UMC entity by MC entity */
    public Entity getEntity(net.minecraft.entity.Entity entity) {
        return getEntity(entity.getUniqueID(), Entity.class);
    }

    /** Find a UMC entity by MC ID and Entity class */
    public <T extends Entity> T getEntity(int id, Class<T> type) {
        Entity ent = entityByID.get(id);
        if (ent == null) {
            return null;
        }
        if (!type.isInstance(ent)) {
            ModCore.warn("When looking for entity %s by id %s, we instead got a %s", type, id, ent.getClass());
            return null;
        }
        return (T) ent;
    }

    /** Find UMC entity by MC Entity, assuming type */
    public <T extends Entity> T getEntity(UUID id, Class<T> type) {
        Entity ent = entityByUUID.get(id);
        if (ent == null) ent = EntityPool.lookupOfflineEntity(this, id);
        return type.isInstance(ent) ? type.cast(ent) : null;
    }

    public ModdedEntity createModdedEntity() {
        return new ModdedEntity(internal);
    }

    public ModdedEntity createModdedEntity(TagCompound data) {
        ModdedEntity entity = createModdedEntity();
        entity.deserializeFromTagCompound(data);
        return entity;
    }

    /** Find UMC entities by type */
    public <T extends Entity> List<T> getEntities(Class<T> type) {
        return getEntities((T val) -> true, type);
    }

    /** Find UMC Entities which match the filter and are of the given type */
    public <T extends Entity> List<T> getEntities(Predicate<T> filter, Class<T> type) {
        List<T> list = new ArrayList<>();
        for (Class<?> key : entitiesByClass.keySet()) {
            if (type.isAssignableFrom(key)) {
                for (Entity entity : entitiesByClass.get(key)) {
                    T as = entity.as(type);
                    if (as != null) {
                        if (filter.test(as)) {
                            list.add(as);
                        }
                    }
                }
            }
        }
        return list;
    }

    /**
     * Find UMC Entities which within the BB and are of the given type
     * <p>
     * More performant when region is known
     * */
    public <T extends Entity> List<T> getEntitiesWithinBB(IBoundingBox bb, Class<T> type) {
        return getEntitiesWithinBB(bb, (T val) -> true, type);
    }

    /**
     * Find UMC Entities which within the BB, match the filter and are of the given type
     * <p>
     * More performant when region is known
     * */
    public <T extends Entity> List<T> getEntitiesWithinBB(IBoundingBox bb , Predicate<T> filter, Class<T> type) {
        List<net.minecraft.entity.Entity> entitiesWithinAABB = internal.getEntitiesWithinAABB(net.minecraft.entity.Entity.class,
                                    bb instanceof DefaultBoundingBox
                                    ? ((DefaultBoundingBox)bb).internal
                                    : AxisAlignedBB.getBoundingBox(bb.min().x, bb.min().y, bb.min().z, bb.max().x, bb.max().y, bb.max().z));

        return entitiesWithinAABB.stream()
                                 .map(this::getEntity)
                                 .filter(type::isInstance)
                                 .map(type::cast)
                                 .filter(filter)
                                 .collect(Collectors.toList());
    }

    /** Add a constructed entity to the world */
    public boolean spawnEntity(Entity ent) {
        return internal.spawnEntityInWorld(ent.internal);
    }

    /** Kill an entity */
    public void removeEntity(Entity entity) {
        internal.removeEntity(entity.internal);
    }

    /** Load the chunk immediately, without retaining a ticket. */
    public void forceLoadChunkAt(Vec3i pos) {
        if (isServer) internal.getChunkProvider().loadChunk(pos.x >> 4, pos.z >> 4);
    }

    /** Force a chunk for up to 5s */
    public void keepLoaded(Vec3i pos) {
        ChunkManager.flagEntityPos(this, pos);
    }

    /** Internal, do not use */
    public <T extends net.minecraft.tileentity.TileEntity> T getTileEntity(Vec3i pos, Class<T> cls) {
        return getTileEntity(pos, cls, true);
    }

    /** Internal, do not use */
    public <T extends net.minecraft.tileentity.TileEntity> T getTileEntity(Vec3i pos, Class<T> cls, boolean create) {
        net.minecraft.tileentity.TileEntity ent;
        ent = internal.getChunkFromBlockCoords(pos.x, pos.z).getTileEntityUnsafe(pos.x, pos.y, pos.z);
        if (ent == null && create) {
            ent = internal.getTileEntity(pos.x, pos.y, pos.z);
        }
        if (cls.isInstance(ent)) {
            return (T) ent;
        }
        return null;
    }

    /** Get all block entities of the given type */
    public <T extends BlockEntity> List<T> getBlockEntities(Class<T> cls) {
        return ((List<net.minecraft.tileentity.TileEntity>)internal.loadedTileEntityList).stream()
                .filter(x -> x instanceof cam72cam.mod.block.tile.TileEntity && ((TileEntity) x).isLoaded() && cls.isInstance(((TileEntity) x).instance()))
                .map(x -> (T) ((TileEntity) x).instance())
                .collect(Collectors.toList());
    }

    /** Get a block entity at the position, assuming type */
    public <T extends BlockEntity> T getBlockEntity(Vec3i pos, Class<T> cls) {
        TileEntity te = getTileEntity(pos, TileEntity.class);
        if (te == null) {
            return null;
        }
        BlockEntity instance = te.instance();
        if (cls.isInstance(instance)) {
            return (T) instance;
        }
        return null;
    }

    /** Does this block have a block entity of the given type? */
    public <T extends BlockEntity> boolean hasBlockEntity(Vec3i pos, Class<T> cls) {
        TileEntity te = getTileEntity(pos, TileEntity.class);
        if (te == null) {
            return false;
        }
        return cls.isInstance(te.instance());
    }

    /**
     * Turn the given data back into a block
     *
     * @see BlockEntity#getData
     */
    public BlockEntity reconstituteBlockEntity(TagCompound data) {
        TileEntity te = (TileEntity) TileEntity.createAndLoadEntity(data.internal);
        if (te == null) {
            ModCore.warn("BAD TE DATA " + data);
            return null;
        }
        te.setWorldObj(internal);
        if (te.instance() == null) {
            ModCore.warn("Loaded " + te.isLoaded() + " " + data);
        }
        return te.instance();
    }

    /** Set the block entity at pos to given entity */
    public void setBlockEntity(Vec3i pos, BlockEntity entity) {
        internal.setTileEntity(pos.x, pos.y, pos.z, entity.internal);
        entity.markDirty();
    }

    /** World time in ticks (Day/Night cycle time)*/
    public long getTime() {
        return internal.getWorldTime();
    }

    /** Time since world was originally created (updated when loaded) */
    public long getTicks() {
        return internal.getTotalWorldTime();
    }

    /** Ticks per second (with up to N samples) */
    public double getTPS(int sampleSize) {

        if (MinecraftServer.getServer() == null) {
            return 20;
        }

        long[] ttl = MinecraftServer.getServer().worldTickTimes.get(internal.provider.dimensionId);

        sampleSize = Math.min(sampleSize, ttl.length);
        double ttus = 0;
        for (int i = 0; i < sampleSize; i++) {
            ttus += ttl[ttl.length - 1 - i] / (double) sampleSize;
        }

        if (ttus == 0) {
            ttus = 0.01;
        }

        double ttms = ttus * 1.0E-6D;
        return Math.min(1000.0 / ttms, 20);
    }

    /** Height of the ground for precipitation purposes at the given block */
    public Vec3i getPrecipitationHeight(Vec3i pos) {
        return new Vec3i(pos.x, internal.getPrecipitationHeight(pos.x, pos.z), pos.z);
    }

    /** Set the given pos to air */
    public void setToAir(Vec3i pos) {
        internal.setBlockToAir(pos.x, pos.y, pos.z);
    }

    /** If the block at pos is air */
    public boolean isAir(Vec3i ph) {
        return internal.isAirBlock(ph.x, ph.y, ph.z);
    }

    /** Set the snow level to the given depth (1-8) */
    public void setSnowLevel(Vec3i ph, int snowDown) {
        snowDown = Math.max(1, Math.min(8, snowDown));
        if (snowDown == 8) {
            internal.setBlock(ph.x, ph.y, ph.z, Blocks.snow, 0, 3);
        } else {
            internal.setBlock(ph.x, ph.y, ph.z, Blocks.snow_layer, snowDown, 3);
        }
    }

    /** Get the snow level (1-8) */
    public int getSnowLevel(Vec3i ph) {
        Block block = internal.getBlock(ph.x, ph.y, ph.z);
        return block instanceof BlockSnow ? internal.getBlockMetadata(ph.x, ph.y, ph.z) & 7 : block instanceof BlockSnowBlock ? 8 : 0;
    }

    /** If this block is snow or snow layers */
    public boolean isSnow(Vec3i ph) {
        Block block = internal.getBlock(ph.x, ph.y, ph.z);
        return block == Blocks.snow || block == Blocks.snow_layer;
    }

    /** If it is snowing or raining */
    public boolean isPrecipitating() {
        return internal.isRaining();
    }

    /** If it is is raining */
    public boolean isRaining(Vec3i pos) {
        return isPrecipitating() && internal.getBiomeGenForCoords(pos.x, pos.z).canSpawnLightningBolt();
    }

    /** If it is snowing */
    public boolean isSnowing(Vec3i pos) {
        return isPrecipitating() && internal.getBiomeGenForCoords(pos.x, pos.z).getEnableSnow();
    }

    /** Temp in celsius */
    public float getTemperature(Vec3i pos) {
        float mctemp = internal.getBiomeGenForCoords(pos.x, pos.z).temperature;
        //https://www.reddit.com/r/Minecraft/comments/3eh7yu/the_rl_temperature_of_minecraft_biomes_revealed/ctex050/
        return (13.6484805403f * mctemp) + 7.0879687222f;
    }

    /** Drop a stack on the ground at pos */
    public ItemEntity dropItem(ItemStack stack, Vec3i pos) {
        return dropItem(stack, new Vec3d(pos), Vec3d.ZERO);
    }

    /** Drop a stack on the ground at pos */
    public ItemEntity dropItem(ItemStack stack, Vec3d pos) {
        return dropItem(stack, pos, Vec3d.ZERO);
    }

    /** Drop a stack on the ground at pos with velocity.
     * <p>
     * Note that if system property <code>forge.debugBlockSnapshot</code> is true and forge is capturing block snapshot, item entity will not be spawned and this method will return null!
     */
    public ItemEntity dropItem(ItemStack stack, Vec3d pos, Vec3d velocity) {
        EntityItem entity = new EntityItem(internal, pos.x, pos.y, pos.z, stack.internal);
        entity.addVelocity(velocity.x, velocity.y, velocity.z);
        entity.velocityChanged = true;
        internal.spawnEntityInWorld(entity);
        return getEntity(entity.getUniqueID(), ItemEntity.class);
    }

    /** Check if the block is currently in a loaded chunk */
    public boolean isBlockLoaded(Vec3i pos) {
        return internal.getChunkProvider().chunkExists(pos.x >> 4, pos.z >> 4);
    }

    /** Check if block at pos collides with a BB */
    public boolean doesBlockCollideWith(Vec3i bp, IBoundingBox bb) {
        AxisAlignedBB cbb = internal.getBlock(bp.x, bp.y, bp.z).getCollisionBoundingBoxFromPool(internal, bp.x, bp.y, bp.z);
        if (cbb == null) {
           return false;
        }
        return bb.intersects(IBoundingBox.from(cbb));
    }

    public List<Vec3i> blocksInBounds(IBoundingBox bb) {
        return ((List<AxisAlignedBB>)internal.func_147461_a(BoundingBox.from(bb))).stream()
                .map(blockBox -> new Vec3i(blockBox.minX, blockBox.minY, blockBox.minZ))
                .collect(Collectors.toList());
    }

    /** Break block (with in-world drops) */
    public void breakBlock(Vec3i pos) {
        this.breakBlock(pos, true);
    }

    /** Break block with sound effecnts, particles and optional drops */
    public void breakBlock(Vec3i pos, boolean drop) {
        internal.breakBlock(pos.x, pos.y, pos.z, drop);
    }

    /** If block is the given type */
    public boolean isBlock(Vec3i pos, BlockType block) {
        return internal.getBlock(pos.x, pos.y, pos.z) == block.internal;
    }

    /** Set block to a given block type */
    public void setBlock(Vec3i pos, BlockType block) {
        internal.setBlock(pos.x, pos.y, pos.z, block.internal);
    }

    /** Set a block to given stack (best guestimate) */
    public void setBlock(Vec3i pos, ItemStack stack) {
        if (stack.isEmpty()) {
            internal.setBlockToAir(pos.x, pos.y, pos.z);
        } else {
            internal.setBlock(pos.x, pos.y, pos.z, Block.getBlockFromItem(stack.internal.getItem()), stack.internal.getMetadata(), 3);
        }
    }

    /** Is the top of the block solid?  Based on some AABB nonsense */
    public boolean isTopSolid(Vec3i pos) {
        return internal.getBlock(pos.x, pos.y, pos.z).isSideSolid(internal, pos.x, pos.y, pos.z, ForgeDirection.UP);
    }

    /** How hard is the block? */
    public float getBlockHardness(Vec3i pos) {
        return internal.getBlock(pos.x, pos.y, pos.z).getBlockHardness(internal, pos.x, pos.y, pos.z);
    }

    /** Get max redstone power surrounding this block */
    public int getRedstone(Vec3i pos) {
        return internal.getStrongestIndirectPower(pos.x, pos.y, pos.z);
    }

    /** If the sky is visible at this position */
    public boolean canSeeSky(Vec3i pos) {
        return internal.canBlockSeeTheSky(pos.x, pos.y, pos.z);
    }

    /**
     * Some generic rules for if a block is replaceable
     *
     * This mainly relies on Block.isReplaceable, but not all mod authors hook into it correctly.
     */
    public boolean isReplaceable(Vec3i pos) {
        if (isAir(pos)) {
            return true;
        }

        Block block = internal.getBlock(pos.x, pos.y, pos.z);

        if (block.isReplaceable(internal, pos.x, pos.y, pos.z)) {
            return true;
        }
        if (block instanceof IGrowable && !(block instanceof BlockGrass)) {
            return true;
        }
        if (block instanceof IPlantable) {
            return true;
        }
        if (block instanceof BlockLiquid) {
            return true;
        }
        if (block instanceof BlockSnow) {
            return true;
        }
        if (block instanceof BlockLeaves) {
            return true;
        }
        return false;
    }

    /* Capabilities */

    /** Get the inventory at this block (accessed from any side) */
    public IInventory getInventory(Vec3i offset) {
        for (Facing value : Facing.values()) {
            IInventory inv = getInventory(offset, value);
            if (inv != null) {
                return inv;
            }
        }
        return null;
    }

    /** Get the inventory at this block (accessed from given side) */
    public IInventory getInventory(Vec3i pos, Facing dir) {
        net.minecraft.tileentity.TileEntity te = internal.getTileEntity(pos.x, pos.y, pos.z);
        if (te instanceof ISidedInventory) {
            // TODO getSlotsForFace
            return IInventory.from((net.minecraft.inventory.IInventory) te);
        }
        return null;
    }

    /** Get the tank at this block (accessed from any side) */
    public List<ITank> getTank(Vec3i offset) {
        for (Facing value : Facing.values()) {
            List<ITank> tank = getTank(offset, value);
            if (tank != null) {
                return tank;
            }
        }
        return getTank(offset, null);
    }

    /** Get the tank at this block (accessed from given side) */
    public List<ITank> getTank(Vec3i pos, Facing dir) {
        net.minecraft.tileentity.TileEntity te = internal.getTileEntity(pos.x, pos.y, pos.z);
        if (te instanceof IFluidHandler) {
            return ITank.getTank((IFluidHandler) te, dir);
        }
        return null;
    }

    /** Get stack equiv of block at pos (Unreliable!) */
    public ItemStack getItemStack(Vec3i pos) {
        Block block = internal.getBlock(pos.x, pos.y, pos.z);
        try {
            return new ItemStack(new net.minecraft.item.ItemStack(block, 1, block.damageDropped(internal.getBlockMetadata(pos.x, pos.y, pos.z))));
        } catch (Exception ex) {
            ModCore.catching(ex);
            return ItemStack.EMPTY;
        }
    }

    /** Get dropped items within the given area */
    public List<ItemStack> getDroppedItems(IBoundingBox bb) {
        List<EntityItem> items = internal.getEntitiesWithinAABB(EntityItem.class, BoundingBox.from(bb));
        return items.stream().map((EntityItem::getEntityItem)).map(ItemStack::new).collect(Collectors.toList());
    }

    /** Get a BlockInfo that can be used to overwrite a block in the future.  Does not currently include TE data */
    public BlockInfo getBlock(Vec3i pos) {
        return new BlockInfo(internal.getBlock(pos.x, pos.y, pos.z), internal.getBlockMetadata(pos.x, pos.y, pos.z));
    }

    /** Overwrite the block at pos from the given info */
    public void setBlock(Vec3i pos, BlockInfo info) {
        internal.removeTileEntity(pos.x, pos.y, pos.z);
        if (info == null || info.internal == null) {
            internal.setBlockToAir(pos.x, pos.y, pos.z);
        } else {
            internal.setBlock(pos.x, pos.y, pos.z, info.internal, info.internalMeta, 3);
        }
    }

    /** Opt in collision overriding */
    public boolean canEntityCollideWith(Vec3i bp, Entity entity) {
        Block block = internal.getBlock(bp.x, bp.y, bp.z);

        if (block instanceof IConditionalCollision && ((IConditionalCollision) block).canCollide(internal, bp.x, bp.y, bp.z, entity.internal))
            return true;

        if (block instanceof IBlockTypeBlock) {
            BlockType type = ((IBlockTypeBlock) block).getType();
            if (type instanceof IBlockEntityCollision) {
                return ((IBlockEntityCollision) type).canCollide(this, bp, entity);
            }
        }
        return false;
    }

    /** Spawn a particle */
    public void createParticle(ParticleType type, Vec3d position, Vec3d velocity) {
        internal.spawnParticle(type.internal, position.x, position.y, position.z, velocity.x, velocity.y, velocity.z);
    }

    /**
     *
     * Updates the blocks around the position.
     * Value updateObservers will be ignored in some MC versions.
     *
     * @param pos
     * @param blockType
     * @param updateObservers
     */
    public void notifyNeighborsOfStateChange(Vec3i pos, BlockType blockType, boolean updateObservers){
        this.internal.notifyBlocksOfNeighborChange(pos.x, pos.y, pos.z, blockType.internal);
    }

    public enum ParticleType {
        SMOKE("smoke"),
        // Incomplete
        ;

        private final String internal;

        ParticleType(String internal) {
            this.internal = internal;
        }
    }

    public float getBlockLightLevel(Vec3i pos) {
        return internal.getSavedLightValue(EnumSkyBlock.Block, pos.x, pos.y, pos.z) / 15f;
    }

    public float getSkyLightLevel(Vec3i pos) {
        return internal.getSavedLightValue(EnumSkyBlock.Sky, pos.x, pos.y, pos.z) / 15f;
    }

    public interface EntityLifecycleListener {
        void onEntityAdded(net.minecraft.entity.Entity entity);
        void onEntityRemoved(net.minecraft.entity.Entity entity);
    }

    private static final List<EntityLifecycleListener> lifecycleListeners = new ArrayList<>();

    public static void registerLifecycleListener(EntityLifecycleListener listener) {
        lifecycleListeners.add(listener);
    }
}
