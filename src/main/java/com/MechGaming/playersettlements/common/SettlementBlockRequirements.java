package com.MechGaming.playersettlements.common;

import com.MechGaming.playersettlements.data.WorldSettlement;
import io.netty.buffer.Unpooled;
import net.minecraft.block.Block;
import net.minecraft.block.BlockBed;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.network.PacketBuffer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityBed;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Set;
import java.util.TreeMap;

/** Bounded, loaded-chunk-only founding checks. Required blocks are observed, never consumed. */
public final class SettlementBlockRequirements {
    public static final int MAX_ENTRIES = 64, MAX_COUNT = 4096, MAX_TEXT = 2048;
    private static final int SECTIONS_PER_TICK = 32, MAX_JOBS = 64, MAX_CHUNKS = 16384;
    private static final String VANILLA_BED = "minecraft:bed";
    private static final ResourceLocation WAYSTONE = new ResourceLocation("waystones", "waystone");
    private static final String NO_BED_FOUND = "No bed found in the zone";
    private static final Map<Key, Job> JOBS = new LinkedHashMap<>();
    private static long clock;
    private SettlementBlockRequirements() { }

    public enum Status { PENDING, SATISFIED, MISSING }
    public static final class Result {
        public final Status status;
        public final String message;
        private Result(Status status,String message) { this.status=status;this.message=message; }
        public boolean pending() { return status==Status.PENDING; }
        public boolean satisfied() { return status==Status.SATISFIED; }
    }
    private static final Result SATISFIED=new Result(Status.SATISFIED,"");
    private static final Result PENDING=new Result(Status.PENDING,"Checking required blocks inside the proposed settlement...");

    /** Entries are registry IDs with optional =count. Repeated IDs add to the quantity. */
    public static String[] validate(String[] entries) {
        if(entries==null)throw new IllegalArgumentException("Required block list cannot be null.");
        if(entries.length>MAX_ENTRIES)throw new IllegalArgumentException("At most "+MAX_ENTRIES+" required block entries are allowed.");
        Map<String,Integer> counts=new LinkedHashMap<>();int length=0;
        for(String raw:entries) {
            if(raw==null)throw new IllegalArgumentException("Required block entries cannot be null.");
            String entry=raw.trim();length+=entry.length()+1;
            if(length>MAX_TEXT)throw new IllegalArgumentException("Required block list is too long.");
            if(entry.isEmpty())throw new IllegalArgumentException("Required block entries cannot be blank.");
            String[] parts=entry.split("=",-1);
            if(parts.length>2||!parts[0].matches("[a-z0-9_.-]+:[a-z0-9_/.-]+"))throw new IllegalArgumentException("Required blocks use namespace:block or namespace:block=count.");
            if("minecraft:air".equals(parts[0]))throw new IllegalArgumentException("Air cannot be a required placed block.");
            int count=1;
            try { if(parts.length==2)count=Integer.parseInt(parts[1]); }
            catch(NumberFormatException ex) { throw new IllegalArgumentException("Required block counts must be whole numbers."); }
            long sum=(long)counts.getOrDefault(parts[0],0)+count;
            if(count<1||count>MAX_COUNT||sum>MAX_COUNT)throw new IllegalArgumentException("Required block counts must be from 1 to "+MAX_COUNT+".");
            counts.put(parts[0],(int)sum);
        }
        String[] normalized=new String[counts.size()];int i=0;
        for(Map.Entry<String,Integer> entry:counts.entrySet())normalized[i++]=entry.getKey()+(entry.getValue()==1?"":"="+entry.getValue());
        return normalized;
    }

    public static String[] parse(String text) {
        if(text==null||text.length()>MAX_TEXT)throw new IllegalArgumentException("Required block list is too long.");
        return validate(text.trim().isEmpty()?new String[0]:text.split(",",-1));
    }

    /** The configured entries have already been normalized and duplicate quantities combined. */
    static int requiredBeds(String[] entries) {
        for (String entry : entries) {
            if (entry.equals(VANILLA_BED)) return 1;
            if (entry.startsWith(VANILLA_BED + "=")) return Integer.parseInt(entry.substring(VANILLA_BED.length() + 1));
        }
        return 0;
    }

    static String[] withoutVanillaBeds(String[] entries) {
        return Arrays.stream(entries).filter(entry -> !entry.equals(VANILLA_BED) && !entry.startsWith(VANILLA_BED + "="))
                .toArray(String[]::new);
    }

    /** Use the live server tile entities so founding can answer before the next planner update. */
    public static String worldRespawnPointError(WorldServer world, WorldSettlement area, int required, boolean countWaystones) {
        if (required == 0) return null;
        Set<BlockPos> counted = new HashSet<>();
        for (TileEntity tile : world.loadedTileEntityList) {
            if (tile.isInvalid()) continue;
            BlockPos pos = tile.getPos();
            if (tile instanceof TileEntityBed && completeVanillaBedIn(world, area, pos)
                    && counted.add(pos) && counted.size() >= required) return null;
            if (countWaystones && isWaystoneTile(tile) && area.contains(area.dimension, pos)
                    && completeWaystone(world, pos)) return null;
        }
        return counted.isEmpty() ? NO_BED_FOUND : missingBlockMessage(Blocks.BED, counted.size(), required);
    }

    /** One rolling snapshot per dimension gives moving previews a count with bounded work. */
    static final class LoadedRespawnPoints {
        private static final int TILES_PER_UPDATE = 4096;
        private final WorldServer world;
        private final Map<Long, RespawnCounts> countsByCenter = new HashMap<>();
        private NavigableMap<Integer, Map<BlockPos, RespawnPoint>> pending = new TreeMap<>();
        private NavigableMap<Integer, Map<BlockPos, RespawnPoint>> complete;
        private TileEntity[] tiles;
        private int cursor;
        private int countedSide;
        private boolean countWaystones;

        LoadedRespawnPoints(WorldServer world) { this.world = world; }

        void update(boolean includeWaystones) {
            setCountWaystones(includeWaystones);
            // The list contains only loaded tile entities and is
            // copied on the server thread so entries cannot shift while a census spans updates.
            if (tiles == null) tiles = world.loadedTileEntityList.toArray(new TileEntity[0]);
            int end = Math.min(tiles.length, cursor + TILES_PER_UPDATE);
            for (; cursor < end; cursor++) {
                TileEntity tile = tiles[cursor];
                if (tile.isInvalid()) continue;
                BlockPos pos = tile.getPos();
                if (tile instanceof TileEntityBed && vanillaBedFoot(world, pos) != null) {
                    pending.computeIfAbsent(pos.getX(), x -> new LinkedHashMap<>()).put(pos.toImmutable(), RespawnPoint.BED);
                } else if (countWaystones && isWaystoneTile(tile) && completeWaystone(world, pos)) {
                    pending.computeIfAbsent(pos.getX(), x -> new LinkedHashMap<>()).put(pos.toImmutable(), RespawnPoint.WAYSTONE);
                }
            }
            if (cursor == tiles.length) {
                complete = pending;
                resetScan();
            }
            countsByCenter.clear();
        }

        RespawnCounts countIn(WorldSettlement area, boolean includeWaystones) {
            setCountWaystones(includeWaystones);
            if (complete == null) return RespawnCounts.PENDING;
            if (countedSide != area.sideLength()) {
                countedSide = area.sideLength();
                countsByCenter.clear();
            }
            long center = ChunkPos.asLong(area.flag.getX(), area.flag.getZ());
            return countsByCenter.computeIfAbsent(center, key -> countMatchingPoints(area));
        }

        private void setCountWaystones(boolean includeWaystones) {
            if (countWaystones == includeWaystones) return;
            countWaystones = includeWaystones;
            resetScan();
            countsByCenter.clear();
        }

        private void resetScan() {
            pending = new TreeMap<>();
            tiles = null;
            cursor = 0;
        }

        private RespawnCounts countMatchingPoints(WorldSettlement area) {
            int beds = 0, waystones = 0;
            if (area.minX() > area.maxX()) return new RespawnCounts(0, 0);
            for (Map<BlockPos, RespawnPoint> column : complete.subMap(area.minX(), true, area.maxX(), true).values()) {
                for (Map.Entry<BlockPos, RespawnPoint> entry : column.entrySet()) {
                    BlockPos pos = entry.getKey();
                    if (entry.getValue() == RespawnPoint.BED) {
                        if (completeVanillaBedIn(world, area, pos)) beds++;
                    } else if (countWaystones && area.contains(area.dimension, pos) && completeWaystone(world, pos)) {
                        waystones++;
                    }
                }
            }
            return new RespawnCounts(beds, waystones);
        }
    }

    private enum RespawnPoint { BED, WAYSTONE }

    static final class RespawnCounts {
        static final RespawnCounts PENDING = new RespawnCounts(-1, 0);
        final int beds, waystones;

        private RespawnCounts(int beds, int waystones) {
            this.beds = beds;
            this.waystones = waystones;
        }
    }

    private static boolean isWaystoneTile(TileEntity tile) {
        return WAYSTONE.equals(TileEntity.getKey(tile.getClass()));
    }

    /** Waystones 4.1.0 uses one tile at each half and can give the top the default facing. */
    private static boolean completeWaystone(WorldServer world, BlockPos pos) {
        BlockPos top = pos.up();
        if (top.getY() >= world.getHeight() || !world.isBlockLoaded(pos)) return false;
        IBlockState lower = world.getBlockState(pos);
        Block block = lower.getBlock();
        if (!WAYSTONE.equals(block.getRegistryName())) return false;
        IProperty<?> baseProperty = block.getBlockState().getProperty("base");
        if (!(baseProperty instanceof PropertyBool)) return false;
        PropertyBool base = (PropertyBool) baseProperty;
        if (!lower.getValue(base)) return false;
        IBlockState upper = world.getBlockState(top); // Same loaded column as the base.
        return upper.getBlock() == block && !upper.getValue(base);
    }

    private static boolean completeVanillaBedIn(WorldServer world, WorldSettlement area, BlockPos head) {
        if (!area.contains(area.dimension, head)) return false;
        BlockPos foot = vanillaBedFoot(world, head);
        return foot != null && area.contains(area.dimension, foot);
    }

    private static BlockPos vanillaBedFoot(WorldServer world, BlockPos head) {
        if (!world.isBlockLoaded(head)) return null;
        IBlockState state = world.getBlockState(head);
        return state.getBlock() == Blocks.BED ? matchingBedFoot(world, head, state) : null;
    }

    private static String missingBlockMessage(Block block, int count, int required) {
        return "Required block inside proposed settlement: " + block.getRegistryName() + " (" + count + "/" + required + " found in loaded chunks).";
    }

    public static Result check(WorldServer world,WorldSettlement area,String[] entries) {
        String[] normalized=validate(entries);
        if(normalized.length==0)return SATISFIED;
        if(world==null||area==null||world.provider.getDimension()!=area.dimension)return missing("The settlement's dimension is unavailable.");
        Key key=new Key(world,area,normalized);Job job=JOBS.get(key);
        if(job!=null) {
            job.touched=clock;
            if(job.complete&&job.satisfied())return SATISFIED;
            if(job.complete&&clock-job.completed<20)return new Result(Status.MISSING,job.missingMessage());
            if(!job.complete)return PENDING;
            JOBS.remove(key);
        }
        if(JOBS.size()>=MAX_JOBS)return missing("Too many settlement block checks are active; try again shortly.");
        try { job=new Job(world,area,normalized); }
        catch(IllegalArgumentException ex) { return missing(ex.getMessage()); }
        JOBS.put(key,job);
        // Beds and other block entities are cheap to find without scanning terrain.
        job.scanBlockEntities();
        if(job.satisfied()) {job.finish();return SATISFIED;}
        job.step();
        if(job.complete)return job.satisfied()?SATISFIED:new Result(Status.MISSING,job.missingMessage());
        return PENDING;
    }

    public static void tick() {
        clock++;
        JOBS.values().removeIf(job->clock-job.touched>400);
        int budget=SECTIONS_PER_TICK,idle=0;
        // Round-robin shares the fixed global budget, including when only one scan is active.
        while(budget>0&&!JOBS.isEmpty()&&idle<JOBS.size()) {
            Key first=JOBS.keySet().iterator().next();Job job=JOBS.remove(first);JOBS.put(first,job);
            if(job.complete)idle++;
            else {job.step();budget--;idle=0;}
        }
    }

    public static void clear(World world) { JOBS.values().removeIf(job->job.world==world); }
    public static void clearAll() { JOBS.clear();clock=0; }
    private static Result missing(String message) { return new Result(Status.MISSING,message); }

    private static final class Key {
        final WorldServer world;final int dim,x,z,side;final List<String> requirements;
        Key(WorldServer world,WorldSettlement area,String[] requirements) {
            this.world=world;dim=area.dimension;x=area.flag.getX();z=area.flag.getZ();side=area.sideLength();this.requirements=Arrays.asList(requirements.clone());
        }
        @Override public int hashCode() {return System.identityHashCode(world)*31+java.util.Objects.hash(dim,x,z,side,requirements);}
        @Override public boolean equals(Object other) {if(!(other instanceof Key))return false;Key k=(Key)other;return world==k.world&&dim==k.dim&&x==k.x&&z==k.z&&side==k.side&&requirements.equals(k.requirements);}
    }

    private static final class Job {
        final WorldServer world;final WorldSettlement area;
        final Map<Block,Integer> needed=new LinkedHashMap<>();
        final Map<Block,Set<BlockPos>> found=new LinkedHashMap<>();
        final List<Chunk> chunks=new ArrayList<>();
        int chunkIndex,sectionIndex;boolean complete;long completed,touched=clock;
        Job(WorldServer world,WorldSettlement area,String[] entries) {
            this.world=world;this.area=WorldSettlement.forSize(area.dimension,area.flag,area.sideLength());
            for(String entry:entries) {
                String[] pair=entry.split("=");ResourceLocation id=new ResourceLocation(pair[0]);
                Block block=ForgeRegistries.BLOCKS.getValue(id);
                if(block==null||!ForgeRegistries.BLOCKS.containsKey(id))throw new IllegalArgumentException("Unknown required block: "+id+".");
                needed.put(block,pair.length==1?1:Integer.parseInt(pair[1]));found.put(block,new LinkedHashSet<>());
            }
            for(Chunk chunk:world.getChunkProvider().getLoadedChunks()) {
                if(((long)chunk.x<<4)>area.maxX()||(((long)chunk.x<<4)+15)<area.minX()
                        ||((long)chunk.z<<4)>area.maxZ()||(((long)chunk.z<<4)+15)<area.minZ())continue;
                if(chunks.size()>=MAX_CHUNKS)throw new IllegalArgumentException("Too many loaded chunks in this settlement to verify required blocks.");
                chunks.add(chunk);
            }
            chunks.sort(Comparator.comparingLong(chunk->{long x=((long)chunk.x<<4)+8-area.flag.getX(),z=((long)chunk.z<<4)+8-area.flag.getZ();return x*x+z*z;}));
        }
        void scanBlockEntities() {
            int chunksChecked=0,positionsChecked=0;
            for(Chunk chunk:chunks) {
                if(++chunksChecked>64)return;
                for(BlockPos pos:chunk.getTileEntityMap().keySet()) {
                    if(++positionsChecked>4096)return;
                    if(area.contains(area.dimension,pos))record(pos,chunk.getBlockState(pos));
                }
                if(satisfied())return;
            }
        }
        boolean satisfied() {
            for(Map.Entry<Block,Integer> required:needed.entrySet()) {
                Set<BlockPos> positions=found.get(required.getKey());
                positions.removeIf(pos->!validWitness(world,area,pos,required.getKey()));
                if(positions.size()<required.getValue())return false;
            }
            return true;
        }
        void finish() {complete=true;completed=clock;}
        void step() {
            while(chunkIndex<chunks.size()) {
                Chunk chunk=chunks.get(chunkIndex);
                if(world.getChunkProvider().getLoadedChunk(chunk.x,chunk.z)!=chunk) {chunkIndex++;sectionIndex=0;continue;}
                ExtendedBlockStorage[] sections=chunk.getBlockStorageArray();
                if(sectionIndex>=sections.length) {chunkIndex++;sectionIndex=0;continue;}
                ExtendedBlockStorage section=sections[sectionIndex++];
                if(section!=null&&!section.isEmpty()&&mayContain(section,needed)) {
                    int minX=Math.max(0,area.minX()-(chunk.x<<4)),maxX=Math.min(15,area.maxX()-(chunk.x<<4));
                    int minZ=Math.max(0,area.minZ()-(chunk.z<<4)),maxZ=Math.min(15,area.maxZ()-(chunk.z<<4));
                    for(int y=0;y<16;y++)for(int z=minZ;z<=maxZ;z++)for(int x=minX;x<=maxX;x++) {
                        IBlockState state=section.get(x,y,z);Block block=state.getBlock();
                        if(needed.containsKey(block)&&found.get(block).size()<needed.get(block))record(new BlockPos((chunk.x<<4)+x,section.getYLocation()+y,(chunk.z<<4)+z),state);
                    }
                    if(satisfied())finish();
                }
                return;
            }
            finish();
        }
        void record(BlockPos pos,IBlockState state) {
            Block block=state.getBlock();Set<BlockPos> positions=found.get(block);
            if(positions!=null&&positions.size()<needed.get(block)&&validWitness(world,area,pos,block))positions.add(pos.toImmutable());
        }
        String missingMessage() {
            Set<BlockPos> beds = found.get(Blocks.BED);
            if (beds != null) {
                beds.removeIf(pos -> !validWitness(world, area, pos, Blocks.BED));
                if (beds.isEmpty()) return NO_BED_FOUND;
            }
            for(Map.Entry<Block,Integer> required:needed.entrySet()) {
                int count=found.get(required.getKey()).size();
                if(count<required.getValue())return missingBlockMessage(required.getKey(),count,required.getValue());
            }
            return "Required blocks changed; try placing the settlement again.";
        }
    }

    /** Packet palettes avoid inspecting all 4096 positions in sections with no matching block. */
    private static boolean mayContain(ExtendedBlockStorage section,Map<Block,Integer> needed) {
        PacketBuffer buffer=new PacketBuffer(Unpooled.buffer());
        try {
            section.getData().write(buffer);int bits=buffer.readUnsignedByte();
            if(bits>8)return true;
            int paletteSize=buffer.readVarInt();
            for(int i=0;i<paletteSize;i++) {IBlockState state=Block.BLOCK_STATE_IDS.getByValue(buffer.readVarInt());if(state!=null&&needed.containsKey(state.getBlock()))return true;}
            return false;
        } finally {buffer.release();}
    }

    private static boolean validWitness(WorldServer world,WorldSettlement area,BlockPos pos,Block block) {
        if(!area.contains(area.dimension,pos)||!world.isBlockLoaded(pos))return false;
        IBlockState state=world.getBlockState(pos);
        if(state.getBlock()!=block)return false;
        if(!(block instanceof BlockBed))return true;
        BlockPos foot=matchingBedFoot(world,pos,state);
        return foot!=null&&area.contains(area.dimension,foot);
    }

    private static BlockPos matchingBedFoot(WorldServer world, BlockPos head, IBlockState state) {
        if (state.getValue(BlockBed.PART) != BlockBed.EnumPartType.HEAD) return null;
        BlockPos foot = head.offset(state.getValue(BlockBed.FACING).getOpposite());
        if (!world.isBlockLoaded(foot)) return null;
        IBlockState partner = world.getBlockState(foot);
        return partner.getBlock() == state.getBlock() && partner.getValue(BlockBed.PART) == BlockBed.EnumPartType.FOOT
                && partner.getValue(BlockBed.FACING) == state.getValue(BlockBed.FACING) ? foot : null;
    }
}
