package com.MechGaming.playersettlements.command;

import com.MechGaming.playersettlements.common.WorldSettlementDisbandService;
import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.command.WrongUsageException;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;

import java.util.UUID;

/** Chat buttons run this player command through vanilla's normal chat pipeline. */
public final class WorldSettlementVoteCommand extends CommandBase {
    public static final String NAME = "playersettlements_vote";

    @Override public String getName() { return NAME; }
    @Override public String getUsage(ICommandSender sender) { return "Click [Yes] or [No] in the World Settlement ballot in chat."; }

    @Override public boolean checkPermission(MinecraftServer server, ICommandSender sender) {
        // Minecraft 1.12 rejects unrecognized command names for non-ops even at permission level zero.
        return sender instanceof EntityPlayerMP;
    }

    @Override public void execute(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        if (args.length != 2 || (!"yes".equals(args[1]) && !"no".equals(args[1])))
            throw new WrongUsageException(getUsage(sender));
        UUID id;
        try { id = UUID.fromString(args[0]); }
        catch (IllegalArgumentException ex) { throw new CommandException("This disband vote is closed."); }
        try { WorldSettlementDisbandService.cast(getCommandSenderAsPlayer(sender), id, "yes".equals(args[1])); }
        catch (IllegalArgumentException ex) { throw new CommandException(ex.getMessage()); }
    }
}
