package cam72cam.mod.world;

import cam72cam.mod.event.CommonEvents;
import cam72cam.mod.math.Vec3i;
import cam72cam.mod.util.RegistryUtil;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;

/**
 * Internal, do not use directly<br>
 * No more need to save by ourselves since 1.21.5
 */
public class ChunkManager {
    private static Holder<TicketType> UMCTICKET;

    public static void registerEvents() {
        UMCTICKET = CommonEvents.World.TICKETS.register("umc_ticket", () ->
                new TicketType(20, true, TicketType.TicketUse.LOADING_AND_SIMULATION));
    }

    static void flagEntityPos(cam72cam.mod.world.World world, Vec3i inPos) {
        if (world.isClient) {
            return;
        }

        ChunkPos chunkpos = new ChunkPos(inPos.internal());
        ServerLevel server = (ServerLevel) world.internal;
        if (UMCTICKET.isBound()) {
            server.getChunkSource().addTicketWithRadius(UMCTICKET.value(), chunkpos, 3);
        }
    }
}
