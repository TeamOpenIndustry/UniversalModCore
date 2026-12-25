package cam72cam.mod.net;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;

import cam72cam.mod.MinecraftClient;
import cam72cam.mod.ModCore;
import cam72cam.mod.ModEvent;
import cam72cam.mod.entity.Entity;
import cam72cam.mod.entity.Player;
import cam72cam.mod.math.Vec3d;
import cam72cam.mod.serialization.SerializationException;
import cam72cam.mod.serialization.TagCompound;
import cam72cam.mod.serialization.TagField;
import cam72cam.mod.serialization.TagSerializer;
import cam72cam.mod.world.World;
import io.netty.buffer.ByteBuf;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.network.ByteBufUtils;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import net.minecraftforge.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import net.minecraftforge.fml.common.registry.EntityRegistry;
import net.minecraftforge.fml.relauncher.Side;

/**
 * Packet abstraction and registration
 * @see TagSerializer
 */
public abstract class Packet {
    private static final SimpleNetworkWrapper net = NetworkRegistry.INSTANCE.newSimpleChannel("cam72cam.mod");

    // Packet id -> Packet Constructor
    private static final Map<String, PacketDefinition> definitions = new HashMap<>();

    static {
        // Client to server
        net.registerMessage(new Packet.Handler<>(), Message.class, 0, Side.CLIENT);
        // Server to client
        net.registerMessage(new Packet.Handler<>(), Message.class, 1, Side.SERVER);
    }

    // Received packet context
    private MessageContext ctx;
    // Received packet data
    private TagCompound data;
    // Received extra binary data, aiming at bypassing nbt size limits
    protected byte[] raw;

    protected final String id = this.getClass().getName();

    /**
     * So either forge or minecraft has a bug where it mixes up the player in the context handler...
     * <p>
     * We now track player and world ourselves
     */
    @TagField("umcPlayer")
    private Player player;

    @TagField("umcWorld")
    private World world;

    /** Entrypoint of registering a packet (Do in {@link ModEvent#CONSTRUCT} phase) */
    public static void register(Supplier<? extends Packet> sup, PacketDirection dir) {
        Packet packet = sup.get();
        if (definitions.containsKey(packet.id)) {
            //Already registered, goodbye
            return;
        }
        definitions.put(packet.id, new PacketDefinition(packet.id, sup, dir));
    }

    /** Called after deserialization */
    protected abstract void handle();

    /** Only valid during handle */
    protected final World getWorld() {
        if (ctx.side == Side.CLIENT) {
            return getPlayer().getWorld();
        }
        return world;
    }

    /** Only valid during handle */
    protected final Player getPlayer() {
        if (ctx.side == Side.CLIENT) {
            return MinecraftClient.getPlayer();
        }
        return player;
    }

    /** Send from server to all players around this pos */
    public void sendToAllAround(World world, Vec3d pos, double distance) {
        if(!definitions.get(this.id).direction.canSendToClient()) {
            throw new IllegalStateException(String.format("Can't send C2S only packet %s to client side!", this.id));
        }
        net.sendToAllAround(new Message(this),
                new NetworkRegistry.TargetPoint(world.getId(), pos.x, pos.y, pos.z, distance));
    }

    /** Send from server to any player who is within viewing (entity tracker update) distance of the entity */
    public void sendToObserving(Entity entity) {
        if(!definitions.get(this.id).direction.canSendToClient()) {
            throw new IllegalStateException(String.format("Can't send C2S only packet %s to client side!", this.id));
        }
        net.minecraft.entity.Entity internal = entity.internal;
        int syncDist = EntityRegistry.instance().lookupModSpawn(internal.getClass(), true).getTrackingRange();
        this.sendToAllAround(entity.getWorld(), entity.getPosition(), syncDist);
    }

    /** Send from client to server */
    public void sendToServer() {
        if(!definitions.get(this.id).direction.canSendToServer()) {
            throw new IllegalStateException(String.format("Can't send S2C only packet %s to server side!", this.id));
        }
        this.player = MinecraftClient.getPlayer();
        this.world = MinecraftClient.getPlayer().getWorld();
        net.sendToServer(new Message(this));
    }

    /** Broadcast to all players from server */
    public void sendToAll() {
        if(!definitions.get(this.id).direction.canSendToClient()) {
            throw new IllegalStateException(String.format("Can't send C2S only packet %s to client side!", this.id));
        }
        net.sendToAll(new Message(this));
    }

	/** Send from server to player */
	public void sendToPlayer(Player player) {
        if(!definitions.get(this.id).direction.canSendToClient()) {
            throw new IllegalStateException(String.format("Can't send C2S only packet %s to client side!", this.id));
        }
		net.sendTo(new Message(this), (EntityPlayerMP) player.internal);
	}

    protected byte[] raw;

    private static class PacketDefinition {
        final String id;
        final Supplier<? extends Packet> supplier;
        final PacketDirection direction;

        public PacketDefinition(String id, Supplier<? extends Packet> supplier, PacketDirection direction) {
            this.id = id;
            this.supplier = supplier;
            this.direction = direction;
        }
    }

    /** Forge message construct.  Do not use directly */
    public static class Message implements IMessage {
        Packet packet;

        public Message() {
            // FORGE REFLECTION
        }

        public Message(Packet pkt) {
            this.packet = pkt;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            TagCompound data = new TagCompound(ByteBufUtils.readTag(buf));
            String id = data.getString("cam72cam.mod.pktid");
            packet = definitions.get(id).supplier.get();
            packet.data = data;

            packet.raw = new byte[buf.readInt()];
            buf.readBytes(packet.raw);
        }

        @Override
        public void toBytes(ByteBuf buf) {
            TagCompound data = new TagCompound();
            data.setString("cam72cam.mod.pktid", packet.id);
            try {
                TagSerializer.serialize(data, packet);
            } catch (SerializationException e) {
                ModCore.catching(e);
            }
            ByteBufUtils.writeTag(buf, data.internal);

            if (packet.raw != null) {
                buf.writeInt(packet.raw.length);
                buf.writeBytes(packet.raw);
            } else {
                buf.writeInt(0);
            }
        }
    }

    /** Forge message handler construct.  Do not use directly */
    public static class Handler<T extends Message> implements IMessageHandler<T, IMessage> {
        @Override
        public IMessage onMessage(T message, MessageContext ctx) {
            FMLCommonHandler.instance().getWorldThread(ctx.netHandler).addScheduledTask(() -> handle(message, ctx));
            return null;
        }

        private void handle(T message, MessageContext ctx) {
            message.packet.ctx = ctx;
            World world = ctx.side == Side.CLIENT ? MinecraftClient.getPlayer().getWorld() : World.get(ctx.getServerHandler().player.world);
            try {
                TagSerializer.deserialize(message.packet.data, message.packet, world);
            } catch (SerializationException e) {
                ModCore.catching(e);
                return;
            }
            if (message.packet.getPlayer() == null) {
                try {
                    throw new Exception(String.format("Packet %s is missing player. If the server is in offline mode, please consider installing an offline UUID fix mod.",
                                                      message.packet.id));
                } catch (Exception e) {
                    ModCore.catching(e);
                    return;
                }
            }
            message.packet.handle();
        }
    }
}
