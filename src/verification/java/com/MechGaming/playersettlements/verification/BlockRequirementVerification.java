package com.MechGaming.playersettlements.verification;

import com.MechGaming.playersettlements.common.SettlementBlockRequirements;
import com.MechGaming.playersettlements.data.WorldSettlement;
import net.minecraft.block.BlockBed;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.init.Bootstrap;
import net.minecraft.profiler.Profiler;
import net.minecraft.tileentity.TileEntityBed;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.WorldProviderSurface;
import net.minecraft.world.WorldServer;
import net.minecraft.world.World;
import net.minecraft.world.WorldType;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;
import net.minecraft.world.gen.ChunkProviderServer;
import sun.misc.Unsafe;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;

/** Exercises the scanner against actual vanilla chunk sections and bed states, without starting a server. */
public final class BlockRequirementVerification {
    private static int checks;
    private BlockRequirementVerification() { }
    public static void run() throws Exception {
        checks=0;
        check(SettlementBlockRequirements.validate(new String[0]).length==0,"An empty list disables its block requirement");
        check(Arrays.equals(SettlementBlockRequirements.validate(new String[]{"minecraft:bed","minecraft:bed=2"}),new String[]{"minecraft:bed=3"}),"Duplicate block requirements add quantities");
        check(Arrays.equals(SettlementBlockRequirements.parse(" minecraft:bed , minecraft:chest=2 "),new String[]{"minecraft:bed","minecraft:chest=2"}),"GUI parsing normalizes the same array syntax");
        for(String invalid:new String[]{"bed","minecraft:air","minecraft:bed=0","minecraft:bed=-1","minecraft:bed=1.5","minecraft:bed=4097","minecraft:bed=","minecraft:bed,","minecraft:bed==2"})
            rejects(()->SettlementBlockRequirements.parse(invalid),"Malformed block requirement rejected: "+invalid);
        rejects(()->SettlementBlockRequirements.validate(new String[]{"minecraft:bed=4096","minecraft:bed"}),"Duplicate quantities cannot exceed the configured limit");
        check(SettlementBlockRequirements.check(null,null,new String[0]).satisfied(),"Disabled block requirements do not inspect a world");
        check(SettlementBlockRequirements.check(null,null,new String[]{"minecraft:bed"}).status==SettlementBlockRequirements.Status.MISSING,"Enabled requirements reject an unavailable dimension");

        Bootstrap.register();
        FakeWorld world=FakeWorld.create();
        try {
            Chunk chunk=world.addChunk(0,0);
            WorldSettlement area=WorldSettlement.forSize(0,new BlockPos(8,64,8),33);
            BlockPos head=new BlockPos(8,64,8),foot=head.south();
            IBlockState headState=Blocks.BED.getDefaultState().withProperty(BlockBed.PART,BlockBed.EnumPartType.HEAD).withProperty(BlockBed.FACING,EnumFacing.NORTH);
            IBlockState footState=headState.withProperty(BlockBed.PART,BlockBed.EnumPartType.FOOT);
            check("No bed found in the zone".equals(SettlementBlockRequirements.worldBedError(world,area,1)),"An empty World draft reports the bed error immediately");
            put(chunk,head,headState);put(chunk,foot,footState);
            TileEntityBed bed=new TileEntityBed();bed.setPos(head);
            chunk.getTileEntityMap().put(head,bed);world.loadedTileEntityList.add(bed);
            check(SettlementBlockRequirements.worldBedError(world,area,1)==null,"A newly placed World bed counts before the next preview or scan tick");
            check(SettlementBlockRequirements.worldBedError(world,area,2).contains("1/2 found"),"World bed counts below a custom minimum report the shortage immediately");
            check(SettlementBlockRequirements.check(world,area,new String[]{"minecraft:bed"}).satisfied(),"One complete bed satisfies the default requirement immediately");
            check(await(world,area,new String[]{"minecraft:bed=2"}).message.contains("1/2 found"),"A partial bed requirement reports the number of complete beds");
            put(chunk,foot,Blocks.AIR.getDefaultState());
            check("No bed found in the zone".equals(SettlementBlockRequirements.worldBedError(world,area,1)),"World founding rejects a bed broken after the last preview immediately");
            check(!SettlementBlockRequirements.check(world,area,new String[]{"minecraft:bed"}).satisfied(),"Removing a cached bed foot invalidates the successful witness");
            SettlementBlockRequirements.clear(world);put(chunk,foot,footState.withProperty(BlockBed.FACING,EnumFacing.SOUTH));
            check(await(world,area,new String[]{"minecraft:bed"}).message.equals("No bed found in the zone"),"Mismatched bed facing never counts as a complete bed");
            check(await(world,area,new String[]{"minecraft:chest","minecraft:bed"}).message.equals("No bed found in the zone"),"A missing bed is reported even when another required block is missing");
            put(chunk,foot,footState);SettlementBlockRequirements.clear(world);
            WorldSettlement headOnly=WorldSettlement.forSize(0,head,1);
            check("No bed found in the zone".equals(SettlementBlockRequirements.worldBedError(world,headOnly,1)),"Both World bed halves must be inside the draft");
            check(await(world,headOnly,new String[]{"minecraft:bed"}).status==SettlementBlockRequirements.Status.MISSING,"Both bed halves must fit within the proposed boundary");
            SettlementBlockRequirements.clear(world);
            put(chunk,new BlockPos(10,64,8),Blocks.STONE.getDefaultState());put(chunk,new BlockPos(11,64,8),Blocks.STONE.getDefaultState());
            check(await(world,area,new String[]{"minecraft:stone=2"}).satisfied(),"Ordinary blocks without tile entities are found in section palettes and data");
            put(chunk,new BlockPos(11,64,8),Blocks.AIR.getDefaultState());
            check(!SettlementBlockRequirements.check(world,area,new String[]{"minecraft:stone=2"}).satisfied(),"Removing a generic witness invalidates cached success");
            SettlementBlockRequirements.clear(world);
            check(await(world,area,new String[]{"minecraft:chest"}).status==SettlementBlockRequirements.Status.MISSING,"Unmatched section palettes finish with a missing requirement");
            check(SettlementBlockRequirements.check(world,area,new String[]{"missing_mod:unknown"}).message.contains("Unknown required block"),"Unknown installed block IDs give actionable feedback");
            check(world.unloadedReads==0,"Scanning never reads blocks from an unloaded chunk");
            WorldSettlement otherDimension=WorldSettlement.forSize(-1,head,33);
            check(SettlementBlockRequirements.check(world,otherDimension,new String[]{"minecraft:bed"}).status==SettlementBlockRequirements.Status.MISSING,"Requirements cannot borrow blocks from another dimension");
        } finally {SettlementBlockRequirements.clearAll();}
        System.out.println("Passed "+checks+" block requirement parser, bed and loaded-section checks.");
    }
    private static SettlementBlockRequirements.Result await(FakeWorld world,WorldSettlement area,String[] required) {
        SettlementBlockRequirements.Result result=SettlementBlockRequirements.check(world,area,required);
        for(int tick=0;tick<200&&result.pending();tick++) {SettlementBlockRequirements.tick();result=SettlementBlockRequirements.check(world,area,required);}
        check(!result.pending(),"Small loaded-area scans finish within their bounded tick budget");return result;
    }
    private static void put(Chunk chunk,BlockPos pos,IBlockState state) {
        ExtendedBlockStorage[] sections=chunk.getBlockStorageArray();int section=pos.getY()>>4;
        if(sections[section]==null)sections[section]=new ExtendedBlockStorage(section<<4,true);
        sections[section].set(pos.getX()&15,pos.getY()&15,pos.getZ()&15,state);
    }
    private static void rejects(Runnable action,String message) {boolean rejected=false;try{action.run();}catch(IllegalArgumentException expected){rejected=true;}check(rejected,message);}
    private static void check(boolean value,String message) {checks++;if(!value)throw new AssertionError(message);}

    /** Only world lookup is stubbed; chunks, section palettes and bed block states are vanilla objects. */
    private static final class FakeWorld extends WorldServer {
        private ChunkProviderServer loaded;int unloadedReads;
        private FakeWorld() {super(null,null,null,0,new Profiler());}
        static FakeWorld create() throws Exception {
            Field field=Unsafe.class.getDeclaredField("theUnsafe");field.setAccessible(true);
            FakeWorld world=(FakeWorld)((Unsafe)field.get(null)).allocateInstance(FakeWorld.class);
            Field provider=World.class.getDeclaredField("provider");provider.setAccessible(true);provider.set(world,new WorldProviderSurface());
            Field tiles=World.class.getDeclaredField("loadedTileEntityList");tiles.setAccessible(true);tiles.set(world,new ArrayList<>());
            world.provider.setDimension(0);world.loaded=new ChunkProviderServer(world,null,null);return world;
        }
        Chunk addChunk(int x,int z) {Chunk chunk=new Chunk(this,x,z);loaded.id2ChunkMap.put(ChunkPos.asLong(x,z),chunk);return chunk;}
        @Override public ChunkProviderServer getChunkProvider() {return loaded;}
        @Override public WorldType getWorldType() {return WorldType.DEFAULT;}
        @Override public boolean isBlockLoaded(BlockPos pos) {return loaded.getLoadedChunk(pos.getX()>>4,pos.getZ()>>4)!=null;}
        @Override public IBlockState getBlockState(BlockPos pos) {
            Chunk chunk=loaded.getLoadedChunk(pos.getX()>>4,pos.getZ()>>4);
            if(chunk==null) {unloadedReads++;throw new AssertionError("Unexpected unloaded block read");}
            return chunk.getBlockState(pos);
        }
    }
}
