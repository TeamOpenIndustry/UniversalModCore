package cam72cam.mod.world;

import cam72cam.mod.ModCore;
import cam72cam.mod.event.CommonEvents;
import cam72cam.mod.math.Vec3i;
import net.minecraft.world.ChunkCoordIntPair;
import cam72cam.mod.serialization.TagCompound;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.gen.ChunkProviderServer;
import net.minecraftforge.common.ForgeChunkManager;
import net.minecraftforge.common.ForgeChunkManager.Ticket;

import java.util.*;
import java.util.stream.Collectors;

/** Internal, do not use directly */
public class ChunkManager implements ForgeChunkManager.LoadingCallback {
    /*
     * This takes a similar approach to FTBUtilities
     * One massive ticket for each dim
     *
     * CHUNK_MAP is a TLRU like structure keeping track of chunks in use from
     * server entities point of view.
     *
     * This is used in internal onTick to force/unforce chunks
     */

    private static final Map<Integer, Ticket> TICKETS = new HashMap<>();
    private static final Map<ChunkPos, Integer> CHUNK_MAP = new HashMap<>();


    private static ChunkManager instance;


    public static void setup() {
        ModCore.debug("Setting up chunk loading...");
        if (instance == null) {
            instance = new ChunkManager();
            CommonEvents.World.TICK.subscribe(ChunkManager::onWorldTick);
            CommonEvents.World.UNLOAD.subscribe(ChunkManager::unload);
        }
    }

    private static Ticket ticketForWorld(World world) {
        int dim = world.provider.dimensionId;
        Ticket previous = TICKETS.get(dim);
        if (previous != null && previous.world != world) {
            CHUNK_MAP.keySet().removeIf(pos -> pos.dim == dim);
            TICKETS.remove(dim);
        }
        if (!TICKETS.containsKey(dim)) {
            TICKETS.put(dim, ForgeChunkManager.requestTicket(ModCore.instance, world, ForgeChunkManager.Type.NORMAL));
        }
        return TICKETS.get(dim);
    }

    static void flagEntityPos(cam72cam.mod.world.World world, Vec3i inPos) {
        if (world.isClient) {
            return;
        }

        ChunkPos pos = new ChunkPos(world.internal, inPos);

        int currTicks = 0;

        if (CHUNK_MAP.containsKey(pos)) {
            currTicks = CHUNK_MAP.get(pos) + 1;
        } else {
            ModCore.debug("NEW CHUNK %s %s", pos.chunkX, pos.chunkZ);
        }
        // max 5s before unload
        CHUNK_MAP.put(pos, Math.max(10, Math.min(100, currTicks)));
    }

    private static void unload(World world) {
        if (world.isRemote) return;
        int dim = world.provider.dimensionId;
        Ticket ticket = TICKETS.get(dim);
        if (ticket != null && ticket.world != world) return;
        if (ticket != null) saveChunks(world);
        TICKETS.remove(dim);
        CHUNK_MAP.keySet().removeIf(pos -> pos.dim == dim);
    }

    private static void onWorldTick(World world) {
        if (world.isRemote) return;
        Ticket ticket;
        try {
            ticket = ticketForWorld(world);
        } catch (Exception ex) {
            ModCore.error("Something broke inside ticketForWorld!");
            return;
        }

        if (ticket == null) return;
        int dim = world.provider.dimensionId;
        Set<ChunkPos> keys = CHUNK_MAP.keySet();

        Set<ChunkPos> loaded = new HashSet<ChunkPos>();
        Set<ChunkPos> unload = new HashSet<ChunkPos>();

        for (ChunkPos pos : keys) {
            if (pos.dim != dim) {
                continue;
            }

            int ticks = CHUNK_MAP.get(pos);

            if (ticks > 0) {
                loaded.add(pos);
                CHUNK_MAP.put(pos, ticks - 1);
            } else {
                unload.add(pos);
            }
        }

        for (ChunkPos pos : unload) {
            CHUNK_MAP.remove(pos);
        }

        for (ChunkCoordIntPair chunk : ticket.getChunkList()) {
            if (!loaded.remove(new ChunkPos(world, chunk.chunkXPos, chunk.chunkZPos))) {
                try {
                    ModCore.debug("UNFORCED CHUNK %s %s", chunk.chunkXPos, chunk.chunkZPos);
                    ForgeChunkManager.unforceChunk(ticket, chunk);
                    if (world instanceof WorldServer) {
                        if (!((WorldServer)world).getPlayerManager().func_152621_a(chunk.chunkXPos, chunk.chunkZPos)) {
                            ModCore.debug("UNLOADED CHUNK %s %s", chunk.chunkXPos, chunk.chunkZPos);
                            ((ChunkProviderServer)world.getChunkProvider()).dropChunk(chunk.chunkXPos, chunk.chunkZPos);
                        }
                    }
                } catch (Exception ex) {
                    ModCore.catching(ex);
                }
            }
        }

        for (ChunkPos pos : loaded) {
            ModCore.debug("FORCED CHUNK %s %s", pos.chunkX, pos.chunkZ);
            try {
                // A 1.7 ticket protects a chunk but does not load it. Only request
                // it when acquiring the ticket, not on every keepLoaded call.
                world.getChunkProvider().loadChunk(pos.chunkX, pos.chunkZ);
                ForgeChunkManager.forceChunk(ticket, new ChunkCoordIntPair(pos.chunkX, pos.chunkZ));
            } catch (Exception ex) {
                ModCore.catching(ex);
            }
        }
        if (world.getTotalWorldTime() % 100 == 0) {
            ModCore.debug("Tracking %s loaded chunks", ticket.getChunkList().size());
            saveChunks(world);
        }
    }

    private ChunkManager() {
        if (!ForgeChunkManager.getConfig().hasCategory(ModCore.MODID)) {
            ForgeChunkManager.getConfig().get(ModCore.MODID, "maximumChunksPerTicket", 1000000).setMinValue(0);
            ForgeChunkManager.getConfig().save();
        }

        ForgeChunkManager.setForcedChunkLoadingCallback(ModCore.instance, this);
    }

    private static void saveChunks(World world) {
        Ticket ticket = ticketForWorld(world);
        int dim = world.provider.dimensionId;
        TagCompound data = new TagCompound(ticket.getModData());
        data.setList("chunks", CHUNK_MAP.keySet().stream().filter(x -> x.dim == dim).collect(Collectors.toList()), cm -> {
            TagCompound chunk = new TagCompound();
            chunk.setInteger("cx", cm.chunkX);
            chunk.setInteger("cz", cm.chunkZ);
            return chunk;
        });
    }


    @Override
    public void ticketsLoaded(List<Ticket> tickets, World world) {
        int dim = world.provider.dimensionId;
        ModCore.debug("Loading chunks for %s (%s tickets)", dim, tickets.size());

        CHUNK_MAP.keySet().stream().filter(x -> x.dim == dim).collect(Collectors.toList()).forEach(CHUNK_MAP::remove);

        TICKETS.remove(dim);
        if (tickets.size() == 1) {
            TICKETS.put(dim, tickets.get(0));
            TagCompound data = new TagCompound(tickets.get(0).getModData());
            if (data.hasKey("chunks")) {
                for (TagCompound chunk : data.getList("chunks", x -> x)) {
                    ModCore.debug("%s", chunk);
                    CHUNK_MAP.put(new ChunkPos(world, chunk.getInteger("cx"), chunk.getInteger("cz")), 100);
                }
            }
        } else {
            ModCore.warn("Got extra tickets!  Ignoring chunk ticket data");
        }
    }
}
