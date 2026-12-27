package cam72cam.mod;

import cam72cam.mod.entity.Entity;
import cam72cam.mod.entity.Player;
import cam72cam.mod.math.Vec3d;
import cam72cam.mod.math.Vec3i;
import cam72cam.mod.world.World;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.player.ClientPlayerEntity;
import net.minecraft.util.SharedConstants;
import net.minecraft.util.math.EntityRayTraceResult;
import net.minecraft.util.math.RayTraceResult;

/** Static Minecraft Client props, don't touch server side */
public class MinecraftClient {
    /** Minecraft is loaded and has a loaded world */
    public static boolean isReady() {
        return Minecraft.getInstance().player != null;
    }

    private static Player playerCache;
    /** Hey, it's you! */
    public static Player getPlayer() {
        ClientPlayerEntity internal = Minecraft.getInstance().player;
        if (internal == null) {
            throw new RuntimeException("Called to get the player before minecraft has actually started!");
        }
        if (playerCache == null || internal != playerCache.internal) {
            playerCache = World.get(internal.world).getEntity(internal).asPlayer();
        }
        return playerCache;
    }

    /** Hooks into the GUI profiler */
    public static void startProfiler(String section) {
        Minecraft.getInstance().getProfiler().startSection(section);
    }

    /** Hooks into the GUI profiler */
    public static void endProfiler() {
        Minecraft.getInstance().getProfiler().endSection();
    }

    /** Entity that you are currently looking at (distance limited) */
    public static Entity getEntityMouseOver() {
        if (Minecraft.getInstance().objectMouseOver instanceof EntityRayTraceResult) {
            net.minecraft.entity.Entity ent = ((EntityRayTraceResult) Minecraft.getInstance().objectMouseOver).getEntity();
            if (ent != null) {
                return getPlayer().getWorld().getEntity(ent.getUniqueID(), Entity.class);
            }
        }
        return null;
    }

    /** Block you are currently pointing at (distance limited) */
    public static Vec3i getBlockMouseOver() {
        return Minecraft.getInstance().objectMouseOver != null && Minecraft.getInstance().objectMouseOver.getType() == RayTraceResult.Type.BLOCK ? new Vec3i(new Vec3d(Minecraft.getInstance().objectMouseOver.getHitVec())) : null;
    }

    /** Offset inside the block you are currently pointing at (distance limited) */
    public static Vec3d getPosMouseOver() {
        return Minecraft.getInstance().objectMouseOver != null && Minecraft.getInstance().objectMouseOver.getType() == RayTraceResult.Type.BLOCK ? new Vec3d(Minecraft.getInstance().objectMouseOver.getHitVec()) : null;
    }

    /** Is the game in the paused state? */
    public static boolean isPaused() {
        return Minecraft.getInstance().isGamePaused();
    }

    /**
     * Sends a slash-prefixed command as the local player. Does nothing outside a world.
     * @throws IllegalArgumentException if the input is not a command or cannot be sent intact
     */
    public static void sendPlayerCommand(String command) {
        if (!isPlayerCommand(command)) {
            throw new IllegalArgumentException("Expected a slash-prefixed player command of at most 256 characters");
        }
        ClientPlayerEntity player = Minecraft.getInstance().player;
        if (player != null) {
            player.sendChatMessage(command);
        }
    }

    static boolean isPlayerCommand(String command) {
        // CPacketChatMessage silently truncates longer strings, potentially changing the command.
        if (command == null || command.length() < 2 || command.length() > 256 || !command.startsWith("/")) {
            return false;
        }
        if (Character.isWhitespace(command.charAt(1)) || Character.isSpaceChar(command.charAt(1))) {
            return false;
        }
        for (int i = 1; i < command.length(); i++) {
            if (!SharedConstants.isAllowedCharacter(command.charAt(i))) {
                return false;
            }
        }
        return true;
    }
}
