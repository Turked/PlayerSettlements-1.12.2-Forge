package com.MechGaming.playersettlements.network;

import com.MechGaming.playersettlements.PlayerSettlements;
import io.netty.buffer.ByteBuf;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import java.util.UUID;

/** Server-authenticated virtual held item for players visible to this client. */
public final class PlannerAppearance implements IMessage {
    private UUID player;
    private int dimension, selection;
    private boolean world;

    public PlannerAppearance() { }
    public PlannerAppearance(UUID player, int dimension, int selection) {
        this(player, dimension, selection, false);
    }
    public PlannerAppearance(UUID player, int dimension, int selection, boolean world) {
        this.player = player;
        this.dimension = dimension;
        this.selection = PlannerSelection.validate(selection);
        this.world = world && selection == PlannerSelection.FLAG;
    }

    public UUID player() { return player; }
    public int dimension() { return dimension; }
    public int selection() { return selection; }
    public boolean world() { return world; }

    @Override public void fromBytes(ByteBuf buf) {
        if (buf.readableBytes() != 22) throw new IllegalArgumentException("Invalid planner appearance packet");
        player = new UUID(buf.readLong(), buf.readLong());
        dimension = buf.readInt();
        selection = PlannerSelection.validate(buf.readUnsignedByte());
        int color = buf.readUnsignedByte();
        if (color > 1 || color == 1 && selection != PlannerSelection.FLAG) throw new IllegalArgumentException("Invalid world flag appearance");
        world = color == 1;
    }

    @Override public void toBytes(ByteBuf buf) {
        buf.writeLong(player.getMostSignificantBits());
        buf.writeLong(player.getLeastSignificantBits());
        buf.writeInt(dimension);
        buf.writeByte(selection);
        buf.writeBoolean(world);
    }

    public static final class Handler implements IMessageHandler<PlannerAppearance, IMessage> {
        @Override public IMessage onMessage(PlannerAppearance message, MessageContext context) {
            FMLCommonHandler.instance().getWorldThread(context.netHandler).addScheduledTask(() ->
                    PlayerSettlements.PROXY.acceptPlannerAppearance(message.player, message.dimension, message.selection, message.world));
            return null;
        }
    }
}
