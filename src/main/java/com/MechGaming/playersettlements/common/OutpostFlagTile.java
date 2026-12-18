package com.MechGaming.playersettlements.common;

import com.MechGaming.playersettlements.PlayerSettlements;
import com.MechGaming.playersettlements.config.SettlementConfig;
import com.MechGaming.playersettlements.data.OutpostRecord;
import com.MechGaming.playersettlements.data.SettlementData;
import com.MechGaming.playersettlements.registry.RegistryHandler;
import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ITickable;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

import java.util.UUID;

public final class OutpostFlagTile extends TileEntity implements ITickable {
    private UUID owner;
    private long token;

    public void placedBy(EntityPlayerMP player, World serverWorld, BlockPos flagPos) {
        owner = player.getUniqueID();
        serverWorld.markChunkDirty(flagPos, this);
    }

    public static boolean outsideClaims(World world, BlockPos pos) {
        SettlementData data = SettlementData.get(world);
        return !(SettlementConfig.worldSettlement && WorldProtection.applies(true, data.worldSettlement,
                world.provider.getDimension(), pos)) && SettlementService.findAt(world, pos) == null;
    }

    public static String placementError(EntityPlayerMP player, BlockPos pos, long now) {
        if (!SettlementConfig.outpostEnabled || SettlementConfig.outpostDailyAllowance == 0)
            return "Outpost Flags are disabled.";
        if (!outsideClaims(player.world, pos)) return "Place the Outpost Flag outside settlements.";
        // Reconcile missed block-removal callbacks before checking the daily allowance.
        OutpostRespawn.activeRecord(player, now);
        OutpostRecord record = SettlementData.get(player.world).outposts.get(player.getUniqueID());
        if (record != null && !record.canPlace(now, SettlementConfig.outpostDailyAllowance))
            return record.active(now) ? "You already have an active Outpost Flag." : "You have used today's Outpost Flags.";
        return null;
    }

    @Override public void update() {
        if (world != null && !world.isRemote) tick(world, pos);
    }

    public boolean tick(World serverWorld, BlockPos flagPos) {
        if (token == 0 || serverWorld.getMinecraftServer() == null) return false;
        OutpostRecord record = SettlementData.get(serverWorld).outposts.get(owner);
        if (record != null && record.matches(serverWorld.provider.getDimension(), flagPos, token)
                && record.active(System.currentTimeMillis())) return true;
        if (serverWorld.setBlockToAir(flagPos))
            Block.spawnAsEntity(serverWorld, flagPos, new ItemStack(RegistryHandler.OUTPOST_ITEM));
        return false;
    }

    public boolean belongsTo(UUID player, long expectedToken) {
        return player.equals(owner) && token == expectedToken;
    }

    private boolean canSleep(EntityPlayerMP player, WorldServer serverWorld, BlockPos flagPos, long now) {
        if (!player.getUniqueID().equals(owner)) {
            notice(player, new net.minecraft.util.text.TextComponentString("Only the owner can sleep at this Outpost Flag."));
            return false;
        }
        OutpostRecord record = SettlementData.get(serverWorld).outposts.get(owner);
        if (token != 0 && SettlementConfig.outpostEnabled && outsideClaims(serverWorld, flagPos)
                && record != null && record.matches(serverWorld.provider.getDimension(), flagPos, token) && record.active(now))
            return true;
        String error = placementError(player, flagPos, now);
        if (error == null && token == 0) return true;
        notice(player, new net.minecraft.util.text.TextComponentString(error == null ? "This Outpost Flag has expired." : error));
        return false;
    }

    public void sleep(EntityPlayerMP player, BlockPos flagPos) {
        WorldServer serverWorld = player.getServer().getWorld(player.dimension);
        if (!withinBedRange(player.posX, player.posY, player.posZ, flagPos)) {
            tooFarAway(player);
            return;
        }
        if (!canSleep(player, serverWorld, flagPos, System.currentTimeMillis())) return;
        if (serverWorld.provider.canSleepAt(player, flagPos) != net.minecraft.world.WorldProvider.WorldSleepResult.ALLOW) {
            sleepMessage(player, "tile.bed.noSleep");
            return;
        }
        if (serverWorld.isDaytime()) {
            sleepMessage(player, "tile.bed.noSleep");
            return;
        }
        switch (player.trySleep(flagPos)) {
            case NOT_POSSIBLE_NOW: sleepMessage(player, "tile.bed.noSleep"); break;
            case NOT_SAFE: sleepMessage(player, "tile.bed.notSafe"); break;
            case TOO_FAR_AWAY: tooFarAway(player); break;
            case OK: break;
            default: notice(player, new net.minecraft.util.text.TextComponentString("You cannot sleep at this Outpost Flag right now.")); break;
        }
    }

    public static boolean withinBedRange(double x, double y, double z, BlockPos flagPos) {
        return Math.abs(x - flagPos.getX()) <= 3 && Math.abs(y - flagPos.getY()) <= 2
                && Math.abs(z - flagPos.getZ()) <= 3;
    }

    private static void tooFarAway(EntityPlayerMP player) {
        notice(player, new net.minecraft.util.text.TextComponentTranslation("messages.playersettlements.outpost.tooFarAway"));
    }

    private static void sleepMessage(EntityPlayerMP player, String key) {
        notice(player, new net.minecraft.util.text.TextComponentTranslation(key));
    }

    public void finishSleep(EntityPlayerMP player, BlockPos flagPos) {
        WorldServer serverWorld = player.getServer().getWorld(player.dimension);
        long now = System.currentTimeMillis();
        if (!canSleep(player, serverWorld, flagPos, now)) return;

        // A world with daylight cycling disabled still wakes fully sleeping players.
        // Move to dawn for this completed Outpost sleep without enabling the clock.
        if (!serverWorld.getGameRules().getBoolean("doDaylightCycle")) {
            long current = serverWorld.getWorldTime();
            long dawn = dawnAfterSleeping(current);
            if (dawn != current) serverWorld.setWorldTime(dawn);
        }
        if (token == 0) {
            SettlementData data = SettlementData.get(serverWorld);
            OutpostRecord record = data.outposts.computeIfAbsent(owner, ignored -> new OutpostRecord());
            record.place(now, SettlementConfig.outpostLifetimeMinutes * 60_000L, serverWorld.provider.getDimension(), flagPos);
            token = record.token();
            serverWorld.markChunkDirty(flagPos, this);
            serverWorld.scheduleUpdate(flagPos, RegistryHandler.OUTPOST_FLAG, 20);
            data.markDirty();
        }
        notifySelected(player);
    }

    public static long dawnAfterSleeping(long time) {
        long withinDay = Math.floorMod(time, 24000L);
        return withinDay >= 12000L ? time + (24000L - withinDay) : time;
    }

    public static void notice(EntityPlayerMP player, net.minecraft.util.text.ITextComponent text) {
        NBTTagCompound payload = new NBTTagCompound();
        payload.setString("outpostNotice", net.minecraft.util.text.ITextComponent.Serializer.componentToJson(text));
        PlayerSettlements.NETWORK.sendTo(new com.MechGaming.playersettlements.network.StateMessage(payload), player);
    }

    private static void notifySelected(EntityPlayerMP player) {
        notice(player, new net.minecraft.util.text.TextComponentString("Temporary Respawn Set"));
        PlayerSettlements.sendState(player);
    }

    @Override public NBTTagCompound writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        if (owner != null) tag.setUniqueId("owner", owner);
        tag.setLong("token", token);
        return tag;
    }

    @Override public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        owner = tag.hasUniqueId("owner") ? tag.getUniqueId("owner") : null;
        token = tag.getLong(tag.hasKey("token") ? "token" : "expiresAt");
    }
}
