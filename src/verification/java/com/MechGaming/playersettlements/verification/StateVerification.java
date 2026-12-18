package com.MechGaming.playersettlements.verification;

import com.MechGaming.playersettlements.data.Proposal;
import com.MechGaming.playersettlements.data.Settlement;
import com.MechGaming.playersettlements.data.SettlementData;
import com.MechGaming.playersettlements.data.Zone;
import com.MechGaming.playersettlements.data.WorldSettlement;
import com.MechGaming.playersettlements.config.SettlementConfig;
import com.MechGaming.playersettlements.common.PreparedProposal;
import com.MechGaming.playersettlements.common.WorldSettlementSpawnVerification;
import com.MechGaming.playersettlements.network.ClientAction;
import com.MechGaming.playersettlements.features.FeatureWorldData;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.math.BlockPos;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.UUID;

/** Executable regression checks using the actual Minecraft 1.12 NBT and wire codecs. */
public final class StateVerification {
    private static int checks;
    public static void main(String[] args) throws Exception {
        check(SettlementConfig.worldSettlement && SettlementConfig.snapshot().getBoolean("worldSettlement"), "World Settlement is enabled by default and exposed in server configuration");
        NBTTagCompound worldConfig = new NBTTagCompound(); worldConfig.setBoolean("worldSettlement", false); SettlementConfig.apply(worldConfig);
        check(!SettlementConfig.worldSettlement && !SettlementConfig.snapshot().getBoolean("worldSettlement"), "Operator configuration can disable World Settlement mode");
        worldConfig.setBoolean("worldSettlement", true); SettlementConfig.apply(worldConfig);
        check(SettlementConfig.worldSettlement, "Operator configuration can reenable World Settlement mode");
        Settlement original = new Settlement();
        original.owner = UUID.randomUUID();
        original.members.add(original.owner);
        original.memberNames.put(original.owner, "MechGaming");
        UUID member = UUID.randomUUID(), request = UUID.randomUUID();
        original.members.add(member);
        original.memberNames.put(member, "Member");
        original.requests.put(request, "Applicant");
        original.name = "PlayerSettlements – Persistence";
        original.dimension = -1;
        original.flag = new BlockPos(-100, 70, 200);
        original.radius = 32;
        original.created = 12345L;
        check(original.contains(-1, new BlockPos(-132, 0, 232)), "Inclusive claim edges");
        check(original.contains(-1, new BlockPos(-68, 255, 168)), "Claims cover full height");
        check(!original.contains(0, original.flag), "Dimensions are isolated");
        check(!original.contains(-1, new BlockPos(-133, 70, 200)), "Outside edge rejected");
        check(!original.contains(-1, new BlockPos(29999999, 70, 200)), "Distant coordinates rejected");
        Settlement restored = Settlement.read(roundTrip(original.write()));
        check(restored.id.equals(original.id) && restored.owner.equals(original.owner), "Claim identity survives NBT compression");
        check(restored.memberNames.equals(original.memberNames) && restored.members.equals(original.members), "Membership survives reload");
        check(restored.requests.equals(original.requests), "Inbox survives reload");
        check(restored.flag.equals(original.flag) && restored.name.equals(original.name) && restored.created == original.created, "Claim details survive reload");

        Settlement serverSettlement = new Settlement(); serverSettlement.owner = UUID.randomUUID(); serverSettlement.serverOwned = true;
        Settlement restoredServerSettlement = Settlement.read(roundTrip(serverSettlement.write()));
        check(restoredServerSettlement.serverOwned && restoredServerSettlement.owner.equals(serverSettlement.owner), "Server ownership survives reload");
        check(restoredServerSettlement.members.isEmpty() && restoredServerSettlement.memberNames.isEmpty(), "Server-created settlements do not acquire an implicit owner member");
        serverSettlement.members.add(member); serverSettlement.memberNames.put(member, "Settlemate");
        check(Settlement.read(roundTrip(serverSettlement.write())).members.equals(serverSettlement.members), "Explicit server settlement memberships persist without a phantom founder");

        NBTTagCompound legacyStarterFlag = new NBTTagCompound();
        legacyStarterFlag.setBoolean("settlementsStarterFlagUsed", true);
        check(com.MechGaming.playersettlements.common.StarterFlagAllowance.remaining(legacyStarterFlag) == 0, "Renaming the mod does not refund spent starter flags");
        NBTTagCompound starterFlag = new NBTTagCompound();
        check(com.MechGaming.playersettlements.common.StarterFlagAllowance.remaining(starterFlag) == 1, "Every player starts with one available planner flag");
        check(com.MechGaming.playersettlements.common.StarterFlagAllowance.consume(starterFlag, 0) == 0
                && com.MechGaming.playersettlements.common.StarterFlagAllowance.remaining(starterFlag) == 1, "Zero cost does not consume the starter flag");
        check(com.MechGaming.playersettlements.common.StarterFlagAllowance.consume(starterFlag, 3) == 1, "Starter credit pays exactly one flag of a larger cost");
        starterFlag = roundTrip(starterFlag);
        check(com.MechGaming.playersettlements.common.StarterFlagAllowance.remaining(starterFlag) == 0
                && com.MechGaming.playersettlements.common.StarterFlagAllowance.consume(starterFlag, 1) == 0, "Used starter flag stays consumed across persisted player data reloads");

        Zone zone = new Zone();
        zone.dimension = -1; zone.minX = -200; zone.maxX = -50; zone.minZ = 100; zone.maxZ = 300;
        zone.type = "spawn"; zone.allowed = false; zone.preventBuild = true; zone.decay = true;
        zone.blacklist.add("minecraft:tnt");
        Zone loadedZone = Zone.read(roundTrip(zone.write()));
        check(loadedZone.contains(-1, new BlockPos(-200, 255, 100)), "Inclusive zone corners");
        check(!loadedZone.contains(0, original.flag), "Zone dimensions are isolated");
        check(loadedZone.blacklist.contains("minecraft:tnt") && loadedZone.decay && loadedZone.preventBuild, "Zone policies persist");
        check(loadedZone.type.equals("spawn") && !loadedZone.allowed, "Spawn policy persists");

        Proposal proposal = new Proposal();
        proposal.owner = original.owner; proposal.flag = original.flag; proposal.dimension = -1; proposal.radius = 32;
        proposal.expires = 55555; proposal.supporters.put(original.owner, "MechGaming");
        Proposal loadedProposal = Proposal.read(roundTrip(proposal.write()));
        check(loadedProposal.supporters.equals(proposal.supporters) && loadedProposal.expires == proposal.expires, "Proposal support and expiry persist");
        Proposal serverProposal = new Proposal(); serverProposal.owner = UUID.randomUUID(); serverProposal.serverOwned = true; serverProposal.radius = 32;
        Proposal restoredServerProposal = Proposal.read(roundTrip(serverProposal.write()));
        check(restoredServerProposal.serverOwned && restoredServerProposal.supporters.isEmpty(), "Server proposals persist without implicitly enrolling the command executor");

        WorldSettlement worldSettlement = new WorldSettlement();
        worldSettlement.name = "Shared World"; worldSettlement.dimension = -1; worldSettlement.flag = new BlockPos(-200, 80, 400);
        check(SettlementConfig.worldSettlementSize == 20 && SettlementConfig.worldSettlementFlags == 1,
                "Default World Settlement uses twenty regular settlement areas and one server-wide flag");
        NBTTagCompound savedWorldSettings = SettlementConfig.snapshot();
        check(savedWorldSettings.getInteger("worldSettlementSize") == 20 && savedWorldSettings.getInteger("worldSettlementFlags") == 1,
                "Operator configuration publishes independent World size and shared flag settings");
        int originalRegularCost = SettlementConfig.requiredFlags;
        NBTTagCompound changedWorldConfig = new NBTTagCompound();
        changedWorldConfig.setInteger("worldSettlementSize", 7); changedWorldConfig.setInteger("worldSettlementFlags", 3);
        SettlementConfig.apply(changedWorldConfig);
        check(SettlementConfig.worldSettlementSize == 7 && SettlementConfig.worldSettlementFlags == 3
                && SettlementConfig.requiredFlags == originalRegularCost,
                "Changing World size and shared allowance leaves regular flag costs unchanged");
        changedWorldConfig.setInteger("worldSettlementSize", -10); changedWorldConfig.setInteger("worldSettlementFlags", -10);
        SettlementConfig.apply(changedWorldConfig);
        check(SettlementConfig.worldSettlementSize == 1 && SettlementConfig.worldSettlementFlags == 0,
                "World settings enforce a usable minimum area while allowing the shared budget to be disabled");
        changedWorldConfig.setInteger("worldSettlementSize", Integer.MAX_VALUE); changedWorldConfig.setInteger("worldSettlementFlags", Integer.MAX_VALUE);
        SettlementConfig.apply(changedWorldConfig);
        check(SettlementConfig.worldSettlementSize == 1024 && SettlementConfig.worldSettlementFlags == 1024,
                "World settings bound excessive area and allowance requests");
        SettlementConfig.apply(savedWorldSettings);
        worldSettlement.radius = WorldSettlement.radiusForSize(32, SettlementConfig.worldSettlementSize);
        worldSettlement.players = 4; worldSettlement.created = 98765L;
        check(worldSettlement.radius == 145,
                "Twenty default settlement areas produce a rounded 291 by 291 block World Settlement");
        WorldSettlement loadedWorldSettlement = WorldSettlement.read(roundTrip(worldSettlement.write()));
        check(loadedWorldSettlement.flag.equals(worldSettlement.flag) && loadedWorldSettlement.radius == worldSettlement.radius
                && loadedWorldSettlement.players == 4 && loadedWorldSettlement.created == worldSettlement.created
                && loadedWorldSettlement.name.equals(worldSettlement.name), "World Settlement founding geometry and population survive compressed NBT");
        check(loadedWorldSettlement.snapshot().getBoolean("placed") && loadedWorldSettlement.snapshot().getInteger("playerCount") == 4,
                "World Settlement client state marks the barrier placed and preserves its founding population");
        worldSettlement.players = 100;
        check(WorldSettlement.read(roundTrip(worldSettlement.write())).radius == loadedWorldSettlement.radius,
                "Founding population metadata does not determine the configured World boundary size");
        worldSettlement.players = 4;
        check(loadedWorldSettlement.contains(-1, worldSettlement.flag.add(worldSettlement.radius, 255, -worldSettlement.radius))
                && !loadedWorldSettlement.contains(0, worldSettlement.flag), "World boundary includes its edges, spans world height, and is dimension scoped");
        check(loadedWorldSettlement.containsClaim(-1, worldSettlement.flag.add(worldSettlement.radius - 32, 0, 0), 32)
                && !loadedWorldSettlement.containsClaim(-1, worldSettlement.flag.add(worldSettlement.radius - 31, 0, 0), 32),
                "Ordinary settlements must fit entirely inside the world boundary, including inclusive edges");
        NBTTagCompound invalidWorld = worldSettlement.write(); invalidWorld.setInteger("radius", WorldSettlement.MAX_RADIUS + 1);
        boolean invalidWorldRejected = false; try { WorldSettlement.read(invalidWorld); } catch (IllegalArgumentException expected) { invalidWorldRejected = true; }
        check(invalidWorldRejected, "Malformed oversized World Settlement radii are rejected before ground geometry allocation");

        BlockPos.MutableBlockPos mutableCenter = new BlockPos.MutableBlockPos(-10, 72, 30);
        BlockPos frozenCenter = mutableCenter.toImmutable();
        PreparedProposal prepared = new PreparedProposal(mutableCenter, -1, true, 1000L);
        mutableCenter.setPos(99, 10, 99);
        check(prepared.pos.equals(frozenCenter), "A proposal naming window freezes an immutable server-selected center");
        check(prepared.contextError(frozenCenter, -1, true, 1000L) == null,
                "A current naming window accepts only its original founding context");
        check(prepared.contextError(frozenCenter, -1, true, prepared.expires - 1) == null,
                "The prepared context remains usable immediately before its expiry");
        check(prepared.contextError(frozenCenter, -1, true, prepared.expires) != null
                && prepared.contextError(frozenCenter, -1, true, prepared.expires + 1) != null,
                "Submission at or after the naming deadline requires a fresh preflight");
        check(prepared.contextError(frozenCenter.add(1, 0, 0), -1, true, 1001L) != null
                && prepared.contextError(frozenCenter.add(0, 1, 0), -1, true, 1001L) != null
                && prepared.contextError(frozenCenter.add(0, 0, 1), -1, true, 1001L) != null,
                "A client cannot substitute a different anchor coordinate after preflight");
        check(prepared.contextError(frozenCenter, 0, true, 1001L) != null,
                "Changing dimension invalidates a prepared founding intent even at identical coordinates");
        check(prepared.contextError(frozenCenter, -1, false, 1001L) != null,
                "A placed or disabled World Settlement cannot silently convert a prepared world founding into an ordinary claim");
        PreparedProposal regularPrepared = new PreparedProposal(frozenCenter, 0, false, 1000L);
        check(regularPrepared.contextError(frozenCenter, 0, false, 1001L) == null
                && regularPrepared.contextError(frozenCenter, 0, true, 1001L) != null,
                "Enabling an unplaced World Settlement also invalidates a prepared ordinary founding intent");

        SettlementData data = new SettlementData();
        data.settlements.add(original); data.zones.add(zone); data.proposals.add(proposal); data.worldSettlement = worldSettlement;
        SettlementData loadedData = new SettlementData();
        NBTTagCompound saved = roundTrip(data.writeToNBT(new NBTTagCompound()));
        loadedData.readFromNBT(saved); loadedData.readFromNBT(saved);
        check(loadedData.settlements.size() == 1 && loadedData.zones.size() == 1 && loadedData.proposals.size() == 1, "Reload does not duplicate world records");
        check(loadedData.settlements.get(0).requests.containsKey(request), "Whole-world save retains inbox");
        check(loadedData.worldSettlement != null && loadedData.worldSettlement.players == 4
                && loadedData.settlements.size() == 1, "Shared World Settlement persists separately without becoming a player membership claim");
        NBTTagCompound legacyWorldSave = saved.copy(); legacyWorldSave.removeTag("worldSettlement"); loadedData.readFromNBT(legacyWorldSave);
        check(loadedData.worldSettlement == null && loadedData.settlements.size() == 1,
                "Legacy worlds keep existing settlements while starting without a shared world boundary");
        NBTTagCompound malformed = original.write(); malformed.setInteger("radius", Integer.MAX_VALUE);
        check(Settlement.read(malformed).radius <= 256, "Persisted radius is bounded");
        malformed.setInteger("radius", -1);
        check(Settlement.read(malformed).radius >= 1, "Persisted radius stays positive");

        NBTTagCompound payload = new NBTTagCompound(); payload.setBoolean("confirm", true);
        ClientAction action = new ClientAction("disband", original.flag, 17, original.id.toString(), payload);
        ByteBuf bytes = Unpooled.buffer();
        action.toBytes(bytes);
        ClientAction decoded = new ClientAction(); decoded.fromBytes(bytes); bytes.release();
        check(decoded.action.equals("disband") && decoded.pos.equals(original.flag) && decoded.value == 17, "Packet action/position round trip");
        check(decoded.text.equals(original.id.toString()) && decoded.payload.getBoolean("confirm"), "Packet target and confirmation round trip");
        bytes = Unpooled.buffer();
        new ClientAction("sync", BlockPos.ORIGIN, 0, repeat('x', 257), payload).toBytes(bytes);
        boolean rejected = false;
        try { new ClientAction().fromBytes(bytes); } catch (IllegalArgumentException expected) { rejected = true; } finally { bytes.release(); }
        check(rejected, "Oversized packet text rejected");
        bytes = Unpooled.buffer(20000); bytes.writeZero(20000); rejected = false;
        try { new ClientAction().fromBytes(bytes); } catch (IllegalArgumentException expected) { rejected = true; } finally { bytes.release(); }
        check(rejected, "Oversized packet frame rejected before decoding");
        FeatureWorldData features = new FeatureWorldData();
        NBTTagCompound record = new NBTTagCompound(); record.setString("marker", "retained");
        features.rooms.appendTag(record.copy()); features.blueprints.appendTag(record.copy());
        features.raids.appendTag(record.copy()); features.wars.appendTag(record.copy());
        features.restorations.appendTag(record.copy()); features.payouts.appendTag(record.copy());
        features.bedRestorations.appendTag(record.copy());
        FeatureWorldData restoredFeatures = new FeatureWorldData();
        restoredFeatures.readFromNBT(roundTrip(features.writeToNBT(new NBTTagCompound())));
        check(restoredFeatures.rooms.tagCount() == 1 && restoredFeatures.blueprints.tagCount() == 1, "Rooms and blueprints persist");
        check(restoredFeatures.raids.tagCount() == 1 && restoredFeatures.wars.tagCount() == 1, "Event records persist");
        check(restoredFeatures.restorations.tagCount() == 1 && restoredFeatures.payouts.tagCount() == 1, "Pending restoration and offline payouts persist");
        check(restoredFeatures.bedRestorations.tagCount() == 1, "Pending vanilla bed restoration persists");
        PolicyVerification.run();
        OnlyWorldVerification.run();
        WorldSizeVerification.run();
        WorldSettlementSpawnVerification.run();
        PreparedProposal fixedSize = new PreparedProposal(BlockPos.ORIGIN, 0, true, 0, 500);
        check(fixedSize.matchesSize(500) && !fixedSize.matchesSize(501), "Resizing while naming invalidates the frozen settlement area");
        BedRespawnVerification.run();
        ConfigMigrationVerification.run();
        ConfigSplitVerification.run();
        ProtectionOutpostVerification.run();
        SharedWorldFlagVerification.run();
        PlannerAppearanceVerification.run();
        com.MechGaming.playersettlements.client.GroundVisionVerification.run();
        com.MechGaming.playersettlements.features.FeatureVerification.run();
        BlockRequirementVerification.run();
        RegistryRenameVerification.run();
        ResourceVerification.run();
        System.out.println("Passed " + checks + " settlement state and packet checks.");
    }
    private static NBTTagCompound roundTrip(NBTTagCompound data) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream(); CompressedStreamTools.writeCompressed(data, out);
        return CompressedStreamTools.readCompressed(new ByteArrayInputStream(out.toByteArray()));
    }
    private static void check(boolean condition, String message) {
        checks++; if (!condition) throw new AssertionError(message);
    }
    private static String repeat(char c, int count) {
        char[] text = new char[count]; java.util.Arrays.fill(text, c); return new String(text);
    }
}
