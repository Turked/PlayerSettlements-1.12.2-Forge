package com.MechGaming.playersettlements.data;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.storage.MapStorage;
import net.minecraft.world.storage.WorldSavedData;
import java.util.*;

public final class SettlementData extends WorldSavedData {
    // Retain the serialized key so existing worlds and player credits survive the mod rename.
    public static final String KEY="settlements_world";
    public final List<Settlement> settlements=new ArrayList<>();
    public final List<Proposal> proposals=new ArrayList<>();
    public final List<Zone> zones=new ArrayList<>();
    public WorldSettlement worldSettlement;
    public final Map<UUID, OutpostRecord> outposts = new HashMap<>();
    /** Original Overworld settings while the World Settlement controls global spawning. */
    public WorldSpawn previousWorldSpawn;
    /** Shared World Settlement flags spent by this server, independent of every player's flags. */
    public int worldFlagsUsed;
    /** Deferred decay entries, persisted so a restart cannot bypass zone rules. */
    public final List<NBTTagCompound> decay=new ArrayList<>();
    public SettlementData(){super(KEY);}
    public SettlementData(String name){super(name);}

    public static final class WorldSpawn {
        public final BlockPos position;
        public final String radius;

        public WorldSpawn(BlockPos position, String radius) {
            this.position = position.toImmutable();
            this.radius = radius;
        }
    }
    public static SettlementData get(World world){
        if(world.isRemote)throw new IllegalStateException("Settlement data is server authoritative");
        World overworld=world.getMinecraftServer().getWorld(0);MapStorage storage=overworld.getMapStorage();
        SettlementData d=(SettlementData)storage.getOrLoadData(SettlementData.class,KEY);
        if(d==null){d=new SettlementData();storage.setData(KEY,d);d.markDirty();}return d;
    }
    public int remainingWorldFlags(int allowance){return Math.max(0,Math.max(0,allowance)-Math.max(0,worldFlagsUsed));}
    /** A failed debit leaves the shared pool unchanged. Call only after a World flag is placed. */
    public boolean consumeWorldFlag(int allowance){
        if(remainingWorldFlags(allowance)<1)return false;
        worldFlagsUsed=Math.max(0,worldFlagsUsed)+1;markDirty();return true;
    }
    /** Clear the boundary and refund exactly one shared flag after updating the anchor. */
    public void clearWorldSettlement(){
        if(worldSettlement==null)return;
        worldSettlement=null;
        if(worldFlagsUsed>0)worldFlagsUsed--;
        markDirty();
    }
    @Override public void readFromNBT(NBTTagCompound n){
        settlements.clear();proposals.clear();zones.clear();decay.clear();worldSettlement=null;worldFlagsUsed=0;previousWorldSpawn=null;
        if(n.hasKey("worldSettlement",10))try{worldSettlement=WorldSettlement.read(n.getCompoundTag("worldSettlement"));}catch(IllegalArgumentException ex){warn("World Settlement",0,ex);}
        NBTTagCompound spawn = n.getCompoundTag("previousWorldSpawn");
        if (spawn.hasKey("x", 3) && spawn.hasKey("y", 3) && spawn.hasKey("z", 3) && spawn.hasKey("spawnRadius", 8)) {
            BlockPos position = new BlockPos(spawn.getInteger("x"), spawn.getInteger("y"), spawn.getInteger("z"));
            previousWorldSpawn = new WorldSpawn(position, spawn.getString("spawnRadius"));
        }
        worldFlagsUsed=n.hasKey("worldFlagsUsed",3)?Math.max(0,n.getInteger("worldFlagsUsed")):(worldSettlement==null?0:1);
        outposts.clear();
        NBTTagList outpostList = n.getTagList("outposts", 10);
        for (int i = 0; i < outpostList.tagCount(); i++) {
            NBTTagCompound entry = outpostList.getCompoundTagAt(i);
            if (entry.hasUniqueId("owner")) outposts.put(entry.getUniqueId("owner"), OutpostRecord.read(entry));
        }
        NBTTagList a=n.getTagList("settlements",10);for(int i=0;i<a.tagCount()&&i<2048;i++)try{settlements.add(Settlement.read(a.getCompoundTagAt(i)));}catch(IllegalArgumentException ex){warn("settlement",i,ex);}
        a=n.getTagList("proposals",10);for(int i=0;i<a.tagCount()&&i<2048;i++)try{proposals.add(Proposal.read(a.getCompoundTagAt(i)));}catch(IllegalArgumentException ex){warn("proposal",i,ex);}
        a=n.getTagList("zones",10);for(int i=0;i<a.tagCount()&&i<2048;i++)try{zones.add(Zone.read(a.getCompoundTagAt(i)));}catch(IllegalArgumentException ex){warn("zone",i,ex);}
        a=n.getTagList("decay",10);for(int i=0;i<a.tagCount()&&i<8192;i++)decay.add(a.getCompoundTagAt(i));
    }
    private static void warn(String kind,int index,Exception error){org.apache.logging.log4j.LogManager.getLogger("PlayerSettlements").warn("Skipped malformed {} record {}: {}",kind,index,error.getMessage());}
    @Override public NBTTagCompound writeToNBT(NBTTagCompound n){
        if(worldSettlement!=null)n.setTag("worldSettlement",worldSettlement.write());else n.removeTag("worldSettlement");
        if (previousWorldSpawn != null) {
            NBTTagCompound spawn = new NBTTagCompound();
            spawn.setInteger("x", previousWorldSpawn.position.getX());
            spawn.setInteger("y", previousWorldSpawn.position.getY());
            spawn.setInteger("z", previousWorldSpawn.position.getZ());
            spawn.setString("spawnRadius", previousWorldSpawn.radius);
            n.setTag("previousWorldSpawn", spawn);
        } else n.removeTag("previousWorldSpawn");
        n.setInteger("worldFlagsUsed",Math.max(0,worldFlagsUsed));
        NBTTagList outpostList = new NBTTagList();
        outposts.forEach((owner, record) -> {
            NBTTagCompound entry = record.write();
            entry.setUniqueId("owner", owner);
            outpostList.appendTag(entry);
        });
        n.setTag("outposts", outpostList);
        NBTTagList a=new NBTTagList();settlements.forEach(s->a.appendTag(s.write()));n.setTag("settlements",a);
        NBTTagList b=new NBTTagList();proposals.forEach(s->b.appendTag(s.write()));n.setTag("proposals",b);
        NBTTagList c=new NBTTagList();zones.forEach(s->c.appendTag(s.write()));n.setTag("zones",c);NBTTagList e=new NBTTagList();decay.forEach(e::appendTag);n.setTag("decay",e);n.setInteger("version",1);return n;
    }
}
