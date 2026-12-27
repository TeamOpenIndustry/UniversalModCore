package cam72cam.mod;

import cam72cam.mod.entity.Entity;
import cam72cam.mod.entity.Player;
import cam72cam.mod.math.Vec3d;
import cam72cam.mod.math.Vec3i;
import cam72cam.mod.world.World;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityClientPlayerMP;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.util.ChatAllowedCharacters;

/** Static Minecraft Client props, don't touch server side */
public class MinecraftClient {
    /** Minecraft is loaded and has a loaded world */
    public static boolean isReady() {
        return Minecraft.getMinecraft().thePlayer != null && Minecraft.getMinecraft().theWorld != null && getPlayer() != null;
    }

    private static Player playerCache;
    /** Hey, it's you! */
    public static Player getPlayer() {
        EntityPlayerSP internal = Minecraft.getMinecraft().thePlayer;
        if (internal == null) {
            throw new RuntimeException("Called to get the player before minecraft has actually started!");
        }
        if ((playerCache == null || internal != playerCache.internal) && !(internal.worldObj == null || World.get(internal.worldObj) == null || internal.getUniqueID() == null || World.get(internal.worldObj).getEntity(internal) == null)) {
            playerCache = World.get(internal.worldObj).getEntity(internal).asPlayer();
        }
        return playerCache;
    }

    /** Hooks into the GUI profiler */
    public static void startProfiler(String section) {
        Minecraft.getMinecraft().mcProfiler.startSection(section);
    }

    /** Hooks into the GUI profiler */
    public static void endProfiler() {
        Minecraft.getMinecraft().mcProfiler.endSection();
    }

    /** Entity that you are currently looking at (distance limited) */
    public static Entity getEntityMouseOver() {
        if (getPlayer() == null){
            return null;
        }
        net.minecraft.entity.Entity ent = Minecraft.getMinecraft().objectMouseOver.entityHit;
        if (ent != null) {
            return getPlayer().getWorld().getEntity(ent.getUniqueID(), Entity.class);
        }
        return null;
    }

    /** Block you are currently pointing at (distance limited) */
    public static Vec3i getBlockMouseOver() {
        return Minecraft.getMinecraft().objectMouseOver != null && Minecraft.getMinecraft().objectMouseOver.typeOfHit == MovingObjectPosition.MovingObjectType.BLOCK ?
                new Vec3i(
                        Minecraft.getMinecraft().objectMouseOver.blockX,
                        Minecraft.getMinecraft().objectMouseOver.blockY,
                        Minecraft.getMinecraft().objectMouseOver.blockZ
                ) : null;
    }

    /** Offset inside the block you are currently pointing at (distance limited) */
    public static Vec3d getPosMouseOver() {
        return Minecraft.getMinecraft().objectMouseOver != null && Minecraft.getMinecraft().objectMouseOver.typeOfHit == MovingObjectPosition.MovingObjectType.BLOCK ? new Vec3d(Minecraft.getMinecraft().objectMouseOver.hitVec) : null;
    }

    /** Is the game in the paused state? */
    public static boolean isPaused() {
        return Minecraft.getMinecraft().isGamePaused();
    }

    /**
     * Sends a slash-prefixed command as the local player. Does nothing outside a world.
     * @throws IllegalArgumentException if the input is not a command or cannot be sent intact
     */
    public static void sendPlayerCommand(String command) {
        if (!isPlayerCommand(command)) {
            throw new IllegalArgumentException("Expected a slash-prefixed player command of at most 256 characters");
        }
        EntityClientPlayerMP player = Minecraft.getMinecraft().thePlayer;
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
            if (!ChatAllowedCharacters.isAllowedCharacter(command.charAt(i))) {
                return false;
            }
        }
        return true;
    }
}
