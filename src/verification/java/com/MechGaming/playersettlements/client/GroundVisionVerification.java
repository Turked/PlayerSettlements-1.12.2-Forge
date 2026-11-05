package com.MechGaming.playersettlements.client;

import com.MechGaming.playersettlements.common.ZonePolicy;
import com.MechGaming.playersettlements.common.SettlementModePolicy;
import com.MechGaming.playersettlements.data.Zone;
import com.MechGaming.playersettlements.data.WorldSettlement;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.math.BlockPos;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Placement colors are checked against server geometry without constructing a client or world. */
public final class GroundVisionVerification {
    private static int checks;

    public static void run() {
        checks = 0;
        for (boolean worldEnabled : new boolean[] {false, true}) {
            for (boolean onlyWorld : new boolean[] {false, true}) {
                check(SettlementModePolicy.onlyWorld(worldEnabled, onlyWorld) == (worldEnabled && onlyWorld),
                        "Only-World mode is effective only when World Settlement is enabled");
                check(SettlementModePolicy.allowsFlagPlanning(worldEnabled, onlyWorld, false),
                        "The founding World flag remains available before the World Settlement is placed");
                check(SettlementModePolicy.allowsFlagPlanning(worldEnabled, onlyWorld, true) == !(worldEnabled && onlyWorld),
                        "Placed World Settlement blocks ordinary drafts only in Only-World mode");
            }
        }
        NBTTagCompound snapshot = snapshot();
        check(policy(snapshot).allows(new BlockPos(0, 64, 0)), "Unzoned terrain is allowed by default");
        snapshot.setBoolean("defaultAllowed", false);
        check(!policy(snapshot).allows(new BlockPos(0, 64, 0)), "Restricted default colors unzoned terrain red");
        zone(snapshot, "build", -4, 4, -4, 4, true, 0);
        check(policy(snapshot).allows(new BlockPos(0, 64, 0)), "Whole footprint fits inclusive allowed zone");
        check(!policy(snapshot).allows(new BlockPos(1, 64, 0)), "Center alone in allowed zone is insufficient");

        snapshot = snapshot();
        zone(snapshot, "build", 5, 5, 0, 0, false, 0);
        check(policy(snapshot).allows(new BlockPos(0, 64, 0)), "Restriction just outside footprint is ignored");
        check(!policy(snapshot).allows(new BlockPos(1, 64, 0)), "Restriction touching footprint edge denies it");
        zone(snapshot, "build", 5, 5, 0, 0, true, 0);
        check(policy(snapshot).allows(new BlockPos(1, 64, 0)), "Later allowed zone overrides earlier restriction");
        zone(snapshot, "build", -10, 10, -10, 10, false, 1);
        check(policy(snapshot).allows(new BlockPos(1, 64, 0)), "Other-dimension zones do not affect vision");

        snapshot = snapshot();
        entry(snapshot, 0, 64, 0, 2, false, 0);
        check(!policy(snapshot).allows(new BlockPos(6, 64, 0)), "Expanded existing claim overlap includes exact edge");
        check(policy(snapshot).allows(new BlockPos(7, 64, 0)), "One-block gap permits a new footprint");
        entry(snapshot, 16, 64, 0, 2, true, 0);
        check(!policy(snapshot).allows(new BlockPos(10, 64, 0)), "Proposal overlap uses the same expanded footprint");
        entry(snapshot, -16, 64, 0, 2, false, 1);
        check(policy(snapshot).allows(new BlockPos(-16, 64, 0)), "Other-dimension claims do not affect vision");

        snapshot = snapshot();
        entry(snapshot, 0, 64, 0, 1, false, 0);
        snapshot.setInteger("firstSettlementDistance", 10);
        check(policy(snapshot).allows(new BlockPos(9, 68, 0)), "First settlement distance includes valid vertical distance");
        check(!policy(snapshot).allows(new BlockPos(9, 69, 0)), "First settlement distance rejects excessive vertical distance");
        check(!new GroundVisionPolicy(snapshot, 1, -32, -32, 65).allows(new BlockPos(9, 64, 0)), "First settlement distance isolates dimensions");

        snapshot = snapshot();
        snapshot.setBoolean("requireMobZone", true);
        snapshot.setInteger("spawnMinDistance", 2);
        snapshot.setInteger("spawnMaxDistance", 6);
        check(!policy(snapshot).allows(new BlockPos(0, 64, 0)), "Required spawn ring needs an explicit allowed point");
        zone(snapshot, "spawn", 5, 5, 0, 0, true, 0);
        check(!policy(snapshot).allows(new BlockPos(0, 64, 0)), "Allowed spawn point inside inner square is insufficient");
        zone(snapshot, "spawn", 6, 6, 0, 0, true, 0);
        check(policy(snapshot).allows(new BlockPos(0, 64, 0)), "Spawn ring includes inner square boundary");
        zone(snapshot, "spawn", 6, 6, 0, 0, false, 0);
        check(!policy(snapshot).allows(new BlockPos(0, 64, 0)), "Later restriction removes spawn ring permission");
        zone(snapshot, "spawn", 10, 10, 0, 0, true, 0);
        check(policy(snapshot).allows(new BlockPos(0, 64, 0)), "Spawn ring includes outer square boundary");

        snapshot = snapshot();
        snapshot.setBoolean("worldSettlementEnabled", true);
        snapshot.setInteger("worldSettlementRadius", WorldSettlement.MAX_RADIUS);
        snapshot.setBoolean("onlyWorldSettlement", true);
        snapshot.setBoolean("defaultAllowed", false);
        snapshot.setBoolean("requireMobZone", true);
        entry(snapshot, 0, 64, 0, 8, false, 0);
        check(policy(snapshot).radius() == WorldSettlement.MAX_RADIUS, "Pending World Settlement uses its configured radius");
        check(policy(snapshot).allows(new BlockPos(0, 64, 0)), "Founding world barrier does not compete with ordinary claims or zones");
        snapshot.setInteger("worldSettlementRadius", WorldSettlement.radiusForSize(32, 20));
        snapshot.setInteger("onlinePlayers", 1);
        int configuredRadius = policy(snapshot).radius();
        snapshot.setInteger("onlinePlayers", 100);
        check(configuredRadius == 145 && policy(snapshot).radius() == configuredRadius,
                "Online player changes leave configured pending World terrain geometry unchanged");

        snapshot = snapshot();
        WorldSettlement world = new WorldSettlement();
        world.flag = new BlockPos(-10, 64, -12);
        world.radius = 16;
        world.dimension = 0;
        snapshot.setBoolean("worldSettlementEnabled", true);
        snapshot.setTag("worldSettlement", world.snapshot());
        snapshot.setInteger("worldSettlementRadius", 100);
        check(policy(snapshot).radius() == 4, "Normal flags retain their ordinary radius after world founding");
        check(policy(snapshot).allows(new BlockPos(2, 64, -12)), "Complete normal claim can touch the world barrier's inclusive edge");
        check(!policy(snapshot).allows(new BlockPos(3, 64, -12)), "World barrier rejects a footprint extending one block past its edge");
        check(!policy(snapshot).allows(new BlockPos(-10, 64, 1)), "World barrier applies independently on the other horizontal axis");
        check(!new GroundVisionPolicy(snapshot, -1, -32, -32, 65).allows(new BlockPos(-10, 64, -12)), "World barrier rejects other dimensions");
        snapshot.setBoolean("onlyWorldSettlement", true);
        check(!policy(snapshot).allows(world.flag), "Only-World mode denies a normal flag even inside the World Settlement");
        check(!policy(snapshot).allows(new BlockPos(2, 64, -12)), "Only-World mode also denies a normal claim touching the World barrier");
        snapshot.setBoolean("onlyWorldSettlement", false);
        check(policy(snapshot).allows(world.flag), "Turning Only-World mode off restores ordinary claims inside the World Settlement");
        snapshot.setBoolean("onlyWorldSettlement", true);
        snapshot.setBoolean("worldSettlementEnabled", false);
        check(policy(snapshot).allows(new BlockPos(20, 64, 20)), "Disabling World Settlement restores unrestricted ordinary placement");

        NBTTagCompound worldBoundary = snapshot();
        WorldSettlement exactWorld = new WorldSettlement();
        exactWorld.flag = new BlockPos(0, 64, 0);
        exactWorld.dimension = 0;
        exactWorld.setSizeBlocks(500);
        worldBoundary.setBoolean("worldSettlementEnabled", true);
        worldBoundary.setBoolean("onlyWorldSettlement", true);
        worldBoundary.setBoolean("defaultAllowed", false);
        worldBoundary.setTag("worldSettlement", exactWorld.snapshot());
        check(GroundVisionPolicy.showWorldBoundary(worldBoundary, true), "Shown boundaries select the World-only green/red membership map");
        check(!GroundVisionPolicy.showWorldBoundary(worldBoundary, false), "Hidden boundaries turn off the placed World membership map");
        check(!policy(worldBoundary).allows(BlockPos.ORIGIN) && GroundVisionPolicy.insideWorldBoundary(worldBoundary, 0, 0, 0),
                "World interior remains green while ordinary founding is forbidden in World-only mode");
        for (int x : new int[] {-251, -250, 0, 249, 250}) for (int z : new int[] {-251, -250, 0, 249, 250}) {
            boolean inside = x >= -250 && x <= 249 && z >= -250 && z <= 249;
            check(GroundVisionPolicy.insideWorldBoundary(worldBoundary, 0, x, z) == inside,
                    "Even 500-block World vision includes its exact edges and colors either outside axis red");
        }
        check(!GroundVisionPolicy.insideWorldBoundary(worldBoundary, 1, 0, 0), "World vision colors other dimensions red");
        worldBoundary.setBoolean("onlyWorldSettlement", false);
        check(!GroundVisionPolicy.showWorldBoundary(worldBoundary, true), "Ordinary settlement mode retains its own boundary palette");
        check(!policy(worldBoundary).allows(new BlockPos(0, 64, 0)), "Ordinary placement still respects configured zone restrictions");
        worldBoundary.setBoolean("defaultAllowed", true);
        check(new GroundVisionPolicy(worldBoundary, 0, 240, -32, 65).allows(new BlockPos(245, 64, 0)),
                "Normal claim fits exactly against the positive edge of an even World size");
        check(!new GroundVisionPolicy(worldBoundary, 0, 240, -32, 65).allows(new BlockPos(246, 64, 0)),
                "Normal claim extending one block beyond an even World size is denied");
        NBTTagCompound legacyWorld = exactWorld.snapshot();
        for (String key : new String[] {"sizeBlocks", "minX", "maxX", "minZ", "maxZ"}) legacyWorld.removeTag(key);
        worldBoundary.setTag("worldSettlement", legacyWorld);
        check(GroundVisionPolicy.insideWorldBoundary(worldBoundary, 0, 250, 250), "Radius-only legacy snapshots retain inclusive positive edges");
        check(!GroundVisionPolicy.insideWorldBoundary(worldBoundary, 0, 251, 0), "Radius-only legacy snapshots reject terrain beyond their radius");
        worldBoundary.setBoolean("worldSettlementEnabled", false);
        check(!GroundVisionPolicy.showWorldBoundary(worldBoundary, true)
                && !GroundVisionPolicy.insideWorldBoundary(worldBoundary, 0, 0, 0), "Disabled World Settlement does not render a stale World map");
        NBTTagCompound pendingWorld = snapshot();
        pendingWorld.setBoolean("worldSettlementEnabled", true);
        pendingWorld.setBoolean("onlyWorldSettlement", true);
        pendingWorld.setInteger("worldSettlementRadius", 250);
        pendingWorld.setInteger("worldSettlementSizeBlocks", 500);
        check(policy(pendingWorld).negativeExtent() == 250 && policy(pendingWorld).positiveExtent() == 249,
                "Pending even World size uses exact negative and positive extents at the vanilla world border");
        check(!GroundVisionPolicy.showWorldBoundary(pendingWorld, true) && policy(pendingWorld).allows(BlockPos.ORIGIN),
                "Pending World retains placement colors rather than a placed membership map");

        snapshot = snapshot();
        world.radius = 4;
        snapshot.setBoolean("worldSettlementEnabled", true);
        snapshot.setTag("worldSettlement", world.snapshot());
        check(policy(snapshot).allows(world.flag), "Solo world barrier accepts a normal claim at the reusable founding anchor");
        check(!policy(snapshot).allows(world.flag.east()), "Solo world barrier requires the exact founding center for a full normal claim");
        entry(snapshot, world.flag.getX(), world.flag.getY(), world.flag.getZ(), 4, false, 0);
        check(!policy(snapshot).allows(world.flag), "Reusing a founding anchor cannot bypass an existing ordinary claim's overlap");

        for (int normalRadius : new int[] {1, 4, 32, 128}) for (int configuredSize = 1; configuredSize <= 1024; configuredSize++) {
            int radius = WorldSettlement.radiusForSize(normalRadius, configuredSize);
            long targetArea = (long) (normalRadius * 2 + 1) * (normalRadius * 2 + 1) * configuredSize;
            check((long) (radius * 2 + 1) * (radius * 2 + 1) >= targetArea,
                    "World area covers the full configured settlement area");
            check(radius == 0 || (long) (radius * 2 - 1) * (radius * 2 - 1) < targetArea,
                    "World radius is the smallest whole-block radius that covers the target area");
            world.radius = radius;
            check(world.containsClaim(0, world.flag.add(radius - normalRadius, 0, 0), normalRadius),
                    "Configured-size barrier accepts a complete footprint touching its edge");
            check(!world.containsClaim(0, world.flag.add(radius - normalRadius + 1, 0, 0), normalRadius),
                    "Configured-size barrier rejects a partially escaping footprint");
        }
        world.flag = new BlockPos(Integer.MIN_VALUE, 64, Integer.MIN_VALUE);
        world.radius = 32;
        check(!world.containsClaim(0, new BlockPos(Integer.MAX_VALUE, 64, Integer.MAX_VALUE), 4),
                "Extreme coordinates cannot wrap into a world barrier");

        Random random = new Random(725119);
        for (int scenario = 0; scenario < 20; scenario++) {
            snapshot = snapshot();
            boolean defaultAllowed = random.nextBoolean();
            snapshot.setBoolean("defaultAllowed", defaultAllowed);
            List<Zone> zones = new ArrayList<>();
            for (int i = 0; i < 12; i++) {
                int x = random.nextInt(61) - 30, z = random.nextInt(61) - 30;
                Zone zone = new Zone();
                zone.dimension = random.nextInt(3) == 0 ? 1 : 0;
                zone.type = random.nextBoolean() ? "spawn" : "build";
                zone.allowed = random.nextBoolean();
                zone.minX = x; zone.maxX = x + random.nextInt(21);
                zone.minZ = z; zone.maxZ = z + random.nextInt(21);
                zones.add(zone);
                snapshot.getTagList("zones", 10).appendTag(zone.write());
            }
            GroundVisionPolicy vision = policy(snapshot);
            for (int z = -28; z <= 28; z += 4) for (int x = -28; x <= 28; x += 4) {
                BlockPos flag = new BlockPos(x, 64, z);
                check(vision.allows(flag) == ZonePolicy.allows(zones, defaultAllowed, 0, flag, 4),
                        "Vision agrees with server zone policy at negative and positive coordinates");
            }
        }
        System.out.println("Ground vision: " + checks + " placement checks passed.");
    }

    private static NBTTagCompound snapshot() {
        NBTTagCompound snapshot = new NBTTagCompound();
        snapshot.setInteger("radius", 4);
        snapshot.setBoolean("defaultAllowed", true);
        snapshot.setTag("zones", new NBTTagList());
        snapshot.setTag("entries", new NBTTagList());
        return snapshot;
    }

    private static GroundVisionPolicy policy(NBTTagCompound snapshot) {
        return new GroundVisionPolicy(snapshot, 0, -32, -32, 65);
    }

    private static void zone(NBTTagCompound snapshot, String type, int minX, int maxX,
                             int minZ, int maxZ, boolean allowed, int dimension) {
        NBTTagCompound zone = new NBTTagCompound();
        zone.setString("type", type); zone.setInteger("dimension", dimension);
        zone.setInteger("minX", minX); zone.setInteger("maxX", maxX);
        zone.setInteger("minZ", minZ); zone.setInteger("maxZ", maxZ);
        zone.setBoolean("allowed", allowed);
        snapshot.getTagList("zones", 10).appendTag(zone);
    }

    private static void entry(NBTTagCompound snapshot, int x, int y, int z, int radius, boolean proposal, int dimension) {
        NBTTagCompound entry = new NBTTagCompound();
        entry.setInteger("x", x); entry.setInteger("y", y); entry.setInteger("z", z);
        entry.setInteger("radius", radius); entry.setInteger("dimension", dimension);
        entry.setBoolean("proposal", proposal);
        snapshot.getTagList("entries", 10).appendTag(entry);
    }

    private static void check(boolean condition, String message) {
        checks++;
        if (!condition) throw new AssertionError(message);
    }
}
