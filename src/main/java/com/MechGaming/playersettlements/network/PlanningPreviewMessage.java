package com.MechGaming.playersettlements.network;

import com.MechGaming.playersettlements.PlayerSettlements;
import io.netty.buffer.ByteBuf;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.network.ByteBufUtils;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;

/** Compact, replace-all live preview view supplied by the server. */
public final class PlanningPreviewMessage implements IMessage {
    private NBTTagList previews = new NBTTagList();
    public PlanningPreviewMessage() { }
    public PlanningPreviewMessage(NBTTagList previews) { this.previews = previews.copy(); }
    public NBTTagList previews() { return previews; }
    @Override public void fromBytes(ByteBuf buf) {
        NBTTagCompound data = ByteBufUtils.readTag(buf);
        if (data == null || buf.isReadable()) throw new IllegalArgumentException("Invalid live preview packet");
        previews = data.getTagList("previews", 10);
    }
    @Override public void toBytes(ByteBuf buf) {
        NBTTagCompound data = new NBTTagCompound(); data.setTag("previews", previews); ByteBufUtils.writeTag(buf, data);
    }
    public static final class Handler implements IMessageHandler<PlanningPreviewMessage, IMessage> {
        @Override public IMessage onMessage(PlanningPreviewMessage message, MessageContext context) {
            FMLCommonHandler.instance().getWorldThread(context.netHandler).addScheduledTask(() ->
                    PlayerSettlements.PROXY.acceptPlanningPreviews(message.previews));
            return null;
        }
    }
}
