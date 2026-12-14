package com.MechGaming.playersettlements.common;

import com.MechGaming.playersettlements.block.SettlementFlagBlock;
import com.MechGaming.playersettlements.command.WorldSettlementVoteCommand;
import com.MechGaming.playersettlements.config.SettlementConfig;
import com.MechGaming.playersettlements.data.SettlementData;
import com.MechGaming.playersettlements.data.WorldSettlement;
import com.MechGaming.playersettlements.data.WorldSettlementVote;
import com.MechGaming.playersettlements.registry.RegistryHandler;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.util.text.event.ClickEvent;
import net.minecraft.world.WorldServer;

import java.util.UUID;

public final class WorldSettlementDisbandService {
    private WorldSettlementDisbandService() { }

    static void start(EntityPlayerMP player, BlockPos flag, long created) {
        MinecraftServer server = player.getServer();
        WorldSettlement world = SettlementService.data(player.world).worldSettlement;
        if (!SettlementConfig.worldSettlement || world == null || world.created != created || !world.flag.equals(flag))
            throw new IllegalArgumentException("This World Settlement is no longer available.");
        if (player.isSpectator() || !player.isEntityAlive() || !world.contains(player.dimension, player.getPosition()))
            throw new IllegalArgumentException("Stand inside the World Settlement to start a disband vote.");
        long now = System.currentTimeMillis();
        expireVote(server, world, now);
        if (world.disbandVote != null) throw new IllegalArgumentException("A disband vote is already open.");
        world.disbandVote = new WorldSettlementVote(SettlementConfig.worldSettlementMinimumPlayers, now);
        for (EntityPlayerMP participant : SettlementService.onlineParticipants(player.world))
            sendBallot(participant, world);
    }

    public static void cast(EntityPlayerMP player, UUID id, boolean yes) {
        MinecraftServer server = player.getServer();
        if (player.isSpectator() || server.getPlayerList().getPlayerByUUID(player.getUniqueID()) != player)
            throw new IllegalArgumentException("Only online nonspectators can vote to disband the World Settlement.");
        WorldSettlement world = SettlementService.data(player.world).worldSettlement;
        expireVote(server, world, System.currentTimeMillis());
        WorldSettlementVote vote = world == null ? null : world.disbandVote;
        if (vote == null || !vote.id.equals(id)) throw new IllegalArgumentException("This disband vote is closed.");
        UUID voter = player.getUniqueID();
        if (vote.hasVoted(voter)) throw new IllegalArgumentException("You have already voted.");
        if (yes && vote.passesWithOneMoreYes()) {
            broadcast(server, remove(server));
            return;
        }
        vote.cast(voter, yes);
        SettlementService.tell(player, "Vote recorded. " + tally(vote) + ".");
    }

    public static String remove(MinecraftServer server) {
        WorldServer overworld = server.getWorld(0);
        if (overworld == null) throw new IllegalArgumentException("The overworld is unavailable.");
        SettlementData data = SettlementService.data(overworld);
        WorldSettlement current = data.worldSettlement;
        if (current == null) throw new IllegalArgumentException("There is no World Settlement to delete.");
        WorldServer world = server.getWorld(current.dimension);
        if (world == null) throw new IllegalArgumentException("The World Settlement's dimension is unavailable.");

        // This is an explicit mutation of one known block, even if nobody is near the flag.
        world.getChunkFromBlockCoords(current.flag);
        IBlockState state = world.getBlockState(current.flag);
        if (state.getBlock() == RegistryHandler.SETTLEMENT_FLAG) {
            boolean sharedAnchor = data.settlements.stream().anyMatch(settlement ->
                    settlement.dimension == current.dimension && settlement.flag.equals(current.flag));
            boolean updated = sharedAnchor
                    ? !state.getValue(SettlementFlagBlock.WORLD_SETTLEMENT)
                        || world.setBlockState(current.flag, state.withProperty(SettlementFlagBlock.WORLD_SETTLEMENT, false), 3)
                    : world.setBlockToAir(current.flag);
            if (!updated) throw new IllegalArgumentException("The World Settlement flag could not be updated. Try again.");
        }
        data.clearWorldSettlement();
        WorldSettlementSpawnService.update(overworld);
        BedRespawnEvents.refreshOnlineBedSpawns(server);
        SettlementService.syncAll(overworld);
        return "World Settlement " + current.name + " disbanded. One flag returned to the shared World Settlement allowance.";
    }

    static void sendActiveBallot(EntityPlayerMP player) {
        WorldSettlement world = SettlementService.data(player.world).worldSettlement;
        if (SettlementConfig.worldSettlement && world != null && world.disbandVote != null
                && !world.disbandVote.expired(System.currentTimeMillis()) && !player.isSpectator()
                && !world.disbandVote.hasVoted(player.getUniqueID())) sendBallot(player, world);
    }

    static void expireVote(MinecraftServer server, WorldSettlement world, long now) {
        if (world == null || world.disbandVote == null) return;
        WorldSettlementVote vote = world.disbandVote;
        if (vote.expired(now) || !SettlementConfig.worldSettlement) {
            world.disbandVote = null;
            broadcast(server, "Disband vote closed for " + world.name + ". " + tally(vote) + ".");
        }
    }

    private static String tally(WorldSettlementVote vote) {
        return vote.yesVotes() + "/" + vote.requiredYes + " Yes, " + vote.noVotes() + " No";
    }

    private static void sendBallot(EntityPlayerMP player, WorldSettlement world) {
        WorldSettlementVote vote = world.disbandVote;
        BlockPos flag = world.flag;
        ITextComponent message = new TextComponentString("Disband World Settlement " + world.name + " at "
                + flag.getX() + ", " + flag.getY() + ", " + flag.getZ() + " (dimension " + world.dimension + ") ");
        message.appendSibling(choice("Yes", "yes", TextFormatting.GREEN, vote.id));
        message.appendText(" ");
        message.appendSibling(choice("No", "no", TextFormatting.RED, vote.id));
        message.appendText(" (" + vote.requiredYes + " Yes votes required)");
        player.sendMessage(message);
    }

    private static ITextComponent choice(String label, String option, TextFormatting color, UUID id) {
        ITextComponent button = new TextComponentString("[" + label + "]");
        button.getStyle().setColor(color).setClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND,
                "/" + WorldSettlementVoteCommand.NAME + " " + id + " " + option));
        return button;
    }

    private static void broadcast(MinecraftServer server, String message) {
        for (EntityPlayerMP player : server.getPlayerList().getPlayers()) SettlementService.tell(player, message);
    }
}
