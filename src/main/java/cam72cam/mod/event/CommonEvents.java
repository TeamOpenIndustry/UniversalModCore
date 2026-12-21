package cam72cam.mod.event;

import cam72cam.mod.Config;
import cam72cam.mod.ModCore;
import cam72cam.mod.entity.ModdedEntity;
import cam72cam.mod.entity.EntityPool;
import cam72cam.mod.mixin.fix.entity_tracking.EntityPlayerMPAccessor;
import cam72cam.mod.world.ChunkPos;
import cam72cam.mod.math.Vec3i;
import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraftforge.event.entity.EntityEvent;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.world.BlockEvent;
import net.minecraftforge.event.world.ChunkDataEvent;
import net.minecraftforge.event.world.WorldEvent;

import java.io.File;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/** Registry of events that fire off on both client and server.  Do not use directly! */
public class CommonEvents {
    private static void registerEvents() {
        cam72cam.mod.world.World.registerEvents();
        cam72cam.mod.entity.EntityRegistry.registerEvents();

        Block.REGISTER.execute(Runnable::run);
        Item.REGISTER.execute(Runnable::run);
        Entity.REGISTER.execute(Runnable::run);
        Recipe.REGISTER.execute(Runnable::run);
    }

    public static final class World {
        public static final Event<Consumer<net.minecraft.world.World>> LOAD = new Event<>();
        public static final Event<Consumer<net.minecraft.world.World>> UNLOAD = new Event<>();
        public static final Event<Consumer<net.minecraft.world.World>> TICK = new Event<>();
    }

    /** Server save directory shared by all dimensions of this save. */
    public static final class WorldData {
        public static final Event<BiConsumer<cam72cam.mod.world.World, File>> LOAD = new Event<>();
        public static final Event<BiConsumer<cam72cam.mod.world.World, File>> SAVE = new Event<>();
        public static final Event<BiConsumer<cam72cam.mod.world.World, File>> UNLOAD = new Event<>();
    }

    public static final class Block {
        public static final Event<Runnable> REGISTER = new Event<>();
        public static final Event<EventBus.BlockBrokenEvent> BROKEN = new Event<>();
    }

    public static final class Item {
        public static final Event<Runnable> REGISTER = new Event<>();
    }

    public static final class Recipe {
        public static final Event<Runnable> REGISTER = new Event<>();
    }

    public static final class Entity {
        public static final Event<Runnable> REGISTER = new Event<>();
        public static final Event<EventBus.EntityJoinEvent> JOIN = new Event<>();
    }

    public static final class EventBus {
        public EventBus() {
            registerEvents();
        }

        // World
        @SubscribeEvent
        public void onWorldLoad(WorldEvent.Load event) {
            World.LOAD.execute(x -> x.accept(event.world));
            fireWorldData(event, WorldData.LOAD);
        }

        private void fireWorldData(WorldEvent event, Event<BiConsumer<cam72cam.mod.world.World, File>> callbacks) {
            if (event.world.isRemote) return;
            cam72cam.mod.world.World world = cam72cam.mod.world.World.get(event.world.provider.dimensionId, false);
            if (world == null || world.internal != event.world) return;
            File directory = event.world.getSaveHandler().getWorldDirectory();
            callbacks.execute(x -> x.accept(world, directory));
        }

        @SubscribeEvent
        public void onWorldSave(WorldEvent.Save event) {
            fireWorldData(event, WorldData.SAVE);
        }

        @SubscribeEvent
        public void onWorldUnload(WorldEvent.Unload event) {
            try {
                fireWorldData(event, WorldData.UNLOAD);
            } finally {
                World.UNLOAD.execute(x -> x.accept(event.world));
            }
        }

        @SubscribeEvent
        public void onChunkSave(ChunkDataEvent.Save event) {
            EntityPool.afterChunkSave(event.getChunk());
        }

        @SubscribeEvent
        public void onWorldTick(TickEvent.WorldTickEvent event) {
            if (event.phase == TickEvent.Phase.START) {
                World.TICK.execute(x -> x.accept(event.world));
            }
        }

        @FunctionalInterface
        public interface BlockBrokenEvent {
            boolean onBroken(net.minecraft.world.World world, Vec3i pos, EntityPlayer player);
        }
        @SubscribeEvent
        public void onBlockBreakEvent(BlockEvent.BreakEvent event) {
            if (!Block.BROKEN.executeCancellable(x -> x.onBroken(event.world, new Vec3i(event.x, event.y, event.z), event.getPlayer()))) {
                event.setCanceled(true);
            }
        }

        @FunctionalInterface
        public interface EntityJoinEvent {
            boolean onJoin(net.minecraft.world.World world, net.minecraft.entity.Entity entity);
        }
        @SubscribeEvent
        public void onEntityJoin(EntityJoinWorldEvent event) {
            if (!Entity.JOIN.executeCancellable(x -> x.onJoin(event.world, event.entity))) {
                event.setCanceled(true);
            }
        }

        @SubscribeEvent(priority = EventPriority.HIGHEST)
        public void onStartTracking(PlayerEvent.StartTracking event) {
            if (!(event.target instanceof ModdedEntity) || !(event.entityPlayer instanceof EntityPlayerMPAccessor)) return;
            // 1.7.10 sends spawns immediately, but batches destroys until the next
            // player update. A retracked ID must not be destroyed after its new spawn.
            EntityPlayerMPAccessor player = (EntityPlayerMPAccessor) event.entityPlayer;
            int id = event.target.getEntityId();
            if (player.umc$getPendingDestroys().removeIf(pending -> pending == id) && Config.DebugEntityPool) {
                ModCore.info("[EntityPool] Cancelled stale destroy on retrack: id=%d uuid=%s player=%d",
                        id, event.target.getPersistentID(), event.entityPlayer.getEntityId());
            }
        }

        @SubscribeEvent
        public void onEntityTransfer(EntityEvent.EnteringChunk event) {
            if (event.entity instanceof ModdedEntity) {
                ModdedEntity modded = (ModdedEntity) event.entity;
                // Chunk.addEntity also fires this during NBT decoding, before world join.
                cam72cam.mod.world.World world = cam72cam.mod.world.World.get(modded.worldObj);
                if (world == null || world.getEntity(modded.getEntityId(), cam72cam.mod.entity.Entity.class) != modded.getSelf()) return;
                world.tracker
                        .move(modded,
                              //Don't calculate Y in 1.16- as no corresponding event posted
                              ChunkPos.asLong(event.oldChunkX, 0, event.oldChunkZ),
                              ChunkPos.asLong(event.newChunkX, 0, event.newChunkZ));
            }
        }
    }
}
