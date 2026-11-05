package com.MechGaming.playersettlements.network;

import com.MechGaming.playersettlements.common.PlannerTracker;
import io.netty.buffer.ByteBuf;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;

/** Cosmetic selection only; the server supplies the player identity and dimension. */
public final class PlannerSelection implements IMessage {
    public static final int NONE = 0, FLAG = 1, HAND = 2;
    private int selection;

    public PlannerSelection() { }
    public PlannerSelection(int selection) {
        this.selection = validate(selection);
    }

    public int selection() { return selection; }

    public static int validate(int selection) {
        if (selection < NONE || selection > HAND) throw new IllegalArgumentException("Invalid planner selection");
        return selection;
    }

    /** The shared World-only flag uses presence in its area instead of a hand slot. */
    public static int forMode(int selection, boolean onlyWorld, boolean worldPlaced) {
        validate(selection);
        if (!onlyWorld || selection == NONE) return selection;
        return worldPlaced ? NONE : FLAG;
    }

    @Override public void fromBytes(ByteBuf buf) {
        if (buf.readableBytes() != 1) throw new IllegalArgumentException("Invalid planner selection packet");
        selection = validate(buf.readUnsignedByte());
    }

    @Override public void toBytes(ByteBuf buf) { buf.writeByte(selection); }

    public static final class Handler implements IMessageHandler<PlannerSelection, IMessage> {
        @Override public IMessage onMessage(PlannerSelection message, MessageContext context) {
            EntityPlayerMP player = context.getServerHandler().player;
            player.getServerWorld().addScheduledTask(() -> {
                if (player.connection != null && player.getServer() != null
                        && player.getServer().getPlayerList().getPlayerByUUID(player.getUniqueID()) == player) {
                    PlannerTracker.select(player, message.selection);
                }
            });
            return null;
        }
    }
}
