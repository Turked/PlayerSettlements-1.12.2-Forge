package com.MechGaming.playersettlements.common;

import com.MechGaming.playersettlements.PlayerSettlements;
import com.MechGaming.playersettlements.network.PlannerSelection;
import com.MechGaming.playersettlements.network.PlanningPreviewMessage;
import com.MechGaming.playersettlements.config.SettlementConfig;
import com.MechGaming.playersettlements.data.WorldSettlement;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import com.MechGaming.playersettlements.registry.RegistryHandler;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.WorldServer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Live proposals are transient intentions, never saved claims or inventory items. */
public final class PlanningPreviewService {
    private static final Map<UUID, Draft> DRAFTS = new HashMap<>();
    private static final Map<UUID, NBTTagList> LAST_SENT = new HashMap<>();
    private static final Map<WorldServer, SettlementBlockRequirements.LoadedRespawnPoints> WORLD_RESPAWN_POINTS = new HashMap<>();
    private static int broadcasts;
    private static final class Draft {
        final EntityPlayerMP holder;
        final Set<UUID> supporters = new LinkedHashSet<>();
        BlockPos frozen;
        long frozenUntil;
        Draft(EntityPlayerMP holder) { this.holder = holder; }
    }
    private PlanningPreviewService() { }

    public static void selection(EntityPlayerMP player, int selected) {
        UUID id = player.getUniqueID();
        Draft draft = DRAFTS.get(id);
        if (!SettlementService.allowsFlagPlanning(player.world)) {
            DRAFTS.remove(id);
        } else if (selected == PlannerSelection.FLAG) {
            if (draft == null || draft.holder != player) DRAFTS.put(id, new Draft(player));
        } else if (draft != null && !frozen(draft)) DRAFTS.remove(id);
    }

    public static boolean naming(EntityPlayerMP player) {
        Draft draft = DRAFTS.get(player.getUniqueID());
        return SettlementService.allowsFlagPlanning(player.world) && draft != null && draft.holder == player && frozen(draft);
    }

    public static boolean isFlagHolder(EntityPlayerMP player) {
        return PlannerTracker.selection(player) == PlannerSelection.FLAG || physicalFlag(player, player.getHeldItemMainhand())
                || physicalFlag(player, player.getHeldItemOffhand());
    }

    private static boolean physicalFlag(EntityPlayerMP player, ItemStack stack) {
        return !stack.isEmpty() && stack.getItem() == RegistryHandler.FLAG_ITEM
                && com.MechGaming.playersettlements.item.FlagItem.isWorldVariant(stack)
                == SettlementService.isWorldPending(player.world);
    }

    private static boolean physicalHolder(EntityPlayerMP player) {
        return PlannerTracker.selection(player) == PlannerSelection.NONE
                && (physicalFlag(player, player.getHeldItemMainhand()) || physicalFlag(player, player.getHeldItemOffhand()));
    }

    public static boolean isPrepared(EntityPlayerMP player, BlockPos pos) {
        Draft draft = DRAFTS.get(player.getUniqueID());
        return draft != null && draft.holder == player && frozen(draft) && draft.frozen.equals(pos);
    }

    public static BlockPos draftAt(EntityPlayerMP player) {
        Draft draft = DRAFTS.get(player.getUniqueID());
        return draft != null && draft.holder == player && frozen(draft) ? draft.frozen : null;
    }

    private static boolean frozen(Draft draft) {
        return draft.frozen != null && draft.frozenUntil > System.currentTimeMillis();
    }

    public static void freezeDraft(EntityPlayerMP player, BlockPos target) {
        if (!SettlementService.allowsFlagPlanning(player.world)) return;
        Draft draft = DRAFTS.get(player.getUniqueID());
        if (draft == null || draft.holder != player) {
            draft = new Draft(player);
            DRAFTS.put(player.getUniqueID(), draft);
        }
        draft.frozen = target.toImmutable();
        draft.frozenUntil = System.currentTimeMillis() + 120000L;
    }

    public static void releaseDraft(EntityPlayerMP player) { DRAFTS.remove(player.getUniqueID()); LAST_SENT.remove(player.getUniqueID()); }
    public static void clear() { DRAFTS.clear(); LAST_SENT.clear(); WORLD_RESPAWN_POINTS.clear(); broadcasts = 0; }

    /** The block under the crosshair, or the holder's feet when no solid block is hit. */
    public static BlockPos target(EntityPlayerMP player) {
        Draft draft = DRAFTS.get(player.getUniqueID());
        if (draft != null && draft.holder == player && frozen(draft)) return draft.frozen;
        WorldServer world = player.getServerWorld();
        Vec3d eye = player.getPositionEyes(1F), end = eye.add(player.getLook(1F).scale(8));
        BlockPos from = new BlockPos(eye), to = new BlockPos(end);
        BlockPos min = new BlockPos(Math.min(from.getX(),to.getX()),Math.min(from.getY(),to.getY()),Math.min(from.getZ(),to.getZ()));
        BlockPos max = new BlockPos(Math.max(from.getX(),to.getX()),Math.max(from.getY(),to.getY()),Math.max(from.getZ(),to.getZ()));
        if (world.isAreaLoaded(min, max, false)) {
            RayTraceResult hit = world.rayTraceBlocks(eye, end, false, true, false);
            if (hit != null && hit.typeOfHit == RayTraceResult.Type.BLOCK && world.isBlockLoaded(hit.getBlockPos())) {
                BlockPos surface = hit.getBlockPos();
                WorldSettlement boundary = SettlementService.data(world).worldSettlement;
                if (SettlementConfig.worldSettlement && boundary != null && boundary.dimension == player.dimension
                        && boundary.flag.equals(surface)) return surface;
                if (world.getBlockState(surface).isSideSolid(world, surface, net.minecraft.util.EnumFacing.UP)) {
                    BlockPos result = surface.up();
                    if (world.isBlockLoaded(result)) return result;
                }
            }
        }
        return player.getPosition();
    }

    /** A raised hand explicitly supports one live holder; changing tools withdraws readiness. */
    public static boolean support(EntityPlayerMP player, UUID holderId) {
        if (SettlementService.onlyWorldMode()) return false;
        Draft draft = DRAFTS.get(holderId);
        if (draft == null || !active(draft) || player == draft.holder
                || PlannerTracker.selection(player) != PlannerSelection.HAND
                || SettlementService.forPlayer(player) != null
                || !SettlementService.seesArea(player, draft.holder.dimension, target(draft.holder),
                        SettlementService.placementRadius(draft.holder))) return false;
        if (!SettlementService.isWorldPending(draft.holder.world) && !draft.supporters.contains(player.getUniqueID())
                && readySupporters(draft.holder,target(draft.holder),SettlementService.placementRadius(draft.holder)).size() >= SettlementConfig.maxPlayers)
            throw new IllegalArgumentException("Can't join, settlement full.");
        for (Draft other : DRAFTS.values()) other.supporters.remove(player.getUniqueID());
        draft.supporters.add(player.getUniqueID());
        return true;
    }

    public static List<EntityPlayerMP> readySupporters(EntityPlayerMP holder, BlockPos pos, int radius) {
        List<EntityPlayerMP> ready = new ArrayList<>();
        if (!holder.isEntityAlive() || holder.isSpectator() || SettlementService.forPlayer(holder) != null) return ready;
        ready.add(holder);
        Draft draft = DRAFTS.get(holder.getUniqueID());
        if (draft == null || draft.holder != holder || holder.getServer() == null) return ready;
        for (UUID id : draft.supporters) {
            EntityPlayerMP player = holder.getServer().getPlayerList().getPlayerByUUID(id);
            if (player != null && player != holder && player.isEntityAlive() && !player.isSpectator()
                    && PlannerTracker.selection(player) == PlannerSelection.HAND
                    && SettlementService.forPlayer(player) == null
                    && SettlementService.seesArea(player, holder.dimension, pos, radius)) ready.add(player);
        }
        return ready;
    }

    private static boolean active(Draft draft) {
        EntityPlayerMP player = draft.holder;
        return SettlementService.allowsFlagPlanning(player.world)
                && player.getServer() != null && player.connection != null && player.isEntityAlive() && !player.isSpectator()
                && player.getServer().getPlayerList().getPlayerByUUID(player.getUniqueID()) == player
                && SettlementService.placementFlagCount(player) >= SettlementService.placementRequiredFlags(player)
                && (SettlementService.isWorldPending(player.world) || SettlementService.forPlayer(player) == null)
                && (PlannerTracker.selection(player) == PlannerSelection.FLAG || physicalHolder(player) || frozen(draft));
    }

    private static NBTTagList rows(boolean refreshRespawnPoints) {
        NBTTagList previews = new NBTTagList();
        Set<WorldServer> scannedWorlds = new LinkedHashSet<>();
        boolean countWaystones = SettlementService.worldCountsWaystones();
        for (Draft draft : DRAFTS.values()) {
            if (!active(draft)) continue;
            EntityPlayerMP holder = draft.holder;
            BlockPos pos = target(holder);
            int radius = SettlementService.placementRadius(holder);
            NBTTagCompound entry = new NBTTagCompound();
            entry.setString("id", holder.getUniqueID().toString());
            entry.setString("owner", holder.getUniqueID().toString());
            entry.setString("ownerName", holder.getName());
            entry.setString("name", holder.getName() + "'s proposed Settlement");
            entry.setInteger("dimension", holder.dimension);
            entry.setInteger("x", pos.getX()); entry.setInteger("y", pos.getY()); entry.setInteger("z", pos.getZ());
            entry.setInteger("radius", radius);
            boolean world = SettlementService.isWorldPending(holder.world);
            entry.setBoolean("world", world);
            entry.setBoolean("allowed", SettlementService.placementError(holder, pos) == null);
            entry.setBoolean("proposal", true); entry.setBoolean("live", true);
            List<EntityPlayerMP> ready;
            int requiredPlayers;
            if (world) {
                WorldSettlement boundary=SettlementService.worldDraft(holder.dimension,pos);
                entry.setInteger("sizeBlocks",boundary.sideLength());
                entry.setInteger("minX",boundary.minX());entry.setInteger("maxX",boundary.maxX());
                entry.setInteger("minZ",boundary.minZ());entry.setInteger("maxZ",boundary.maxZ());
                WorldServer level = holder.getServerWorld();
                if (refreshRespawnPoints && scannedWorlds.add(level)) {
                    WORLD_RESPAWN_POINTS.computeIfAbsent(level, SettlementBlockRequirements.LoadedRespawnPoints::new)
                            .update(countWaystones);
                }
                SettlementBlockRequirements.LoadedRespawnPoints index = WORLD_RESPAWN_POINTS.get(level);
                SettlementBlockRequirements.RespawnCounts counts = index == null
                        ? SettlementBlockRequirements.RespawnCounts.PENDING : index.countIn(boundary, countWaystones);
                List<EntityPlayerMP> participants = SettlementService.onlineParticipants(level);
                requiredPlayers = SettlementService.worldRequiredPlayers(participants.size());
                entry.setInteger("beds", counts.beds);
                entry.setInteger("requiredBeds", SettlementService.worldRequiredBeds(participants.size()));
                if (counts.waystones > 0) entry.setInteger("waystones", counts.waystones);
                ready = new ArrayList<>();
                for (EntityPlayerMP player : participants) {
                    if (boundary.contains(player.dimension,player.getPosition())) ready.add(player);
                }
            } else {
                ready = readySupporters(holder, pos, radius);
                requiredPlayers = SettlementConfig.requiredPlayers;
            }
            entry.setInteger("players", ready.size());
            entry.setInteger("requiredPlayers", requiredPlayers);
            entry.setInteger("maxPlayers", world ? WorldSettlement.MAX_PLAYERS : SettlementConfig.maxPlayers);
            entry.setBoolean("full", !world && ready.size() >= SettlementConfig.maxPlayers);
            NBTTagList readyIds = new NBTTagList();
            for (EntityPlayerMP player : ready) readyIds.appendTag(new NBTTagString(player.getUniqueID().toString()));
            entry.setTag("readyIds", readyIds);
            previews.appendTag(entry);
        }
        if (refreshRespawnPoints) WORLD_RESPAWN_POINTS.keySet().retainAll(scannedWorlds);
        return previews;
    }

    public static NBTTagList snapshot(EntityPlayerMP viewer) { return forViewer(rows(false), viewer); }

    private static NBTTagList forViewer(NBTTagList rows, EntityPlayerMP viewer) {
        NBTTagList result = new NBTTagList();
        String id = viewer.getUniqueID().toString();
        for (int i = 0; i < rows.tagCount(); i++) {
            NBTTagCompound row = rows.getCompoundTagAt(i);
            if (row.getInteger("dimension") != viewer.dimension) continue;
            NBTTagCompound entry = row.copy();
            entry.setBoolean("owned", id.equals(row.getString("owner")));
            NBTTagList readyIds = row.getTagList("readyIds", 8);
            boolean member = false;
            for (int j = 0; j < readyIds.tagCount(); j++) if (id.equals(readyIds.getStringTagAt(j))) { member = true; break; }
            entry.setBoolean("member", member);
            result.appendTag(entry);
        }
        return result;
    }

    public static void appendSnapshot(NBTTagCompound state, EntityPlayerMP viewer) {
        state.setTag("previews", snapshot(viewer));
    }

    /** Called with the server's normal tick; no client may choose another holder's target. */
    public static void tick(net.minecraft.server.MinecraftServer server) {
        DRAFTS.values().removeIf(draft -> !active(draft));
        if (server == null) return;
        boolean refresh = ++broadcasts % 4 == 0;
        for (EntityPlayerMP player : server.getPlayerList().getPlayers()) {
            if (SettlementService.allowsFlagPlanning(player.world) && physicalHolder(player)
                    && !DRAFTS.containsKey(player.getUniqueID())) DRAFTS.put(player.getUniqueID(), new Draft(player));
        }
        NBTTagList shared = rows(true);
        for (EntityPlayerMP viewer : server.getPlayerList().getPlayers()) {
            NBTTagList view = forViewer(shared, viewer);
            if (refresh || !view.equals(LAST_SENT.get(viewer.getUniqueID()))) {
                LAST_SENT.put(viewer.getUniqueID(), view);
                PlayerSettlements.NETWORK.sendTo(new PlanningPreviewMessage(view), viewer);
            }
        }
    }
}
