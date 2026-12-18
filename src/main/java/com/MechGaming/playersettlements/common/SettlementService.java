package com.MechGaming.playersettlements.common;

import com.MechGaming.playersettlements.PlayerSettlements;
import com.MechGaming.playersettlements.block.SettlementFlagBlock;
import com.MechGaming.playersettlements.config.SettlementConfig;
import com.MechGaming.playersettlements.data.*;
import com.MechGaming.playersettlements.features.FeatureService;
import com.MechGaming.playersettlements.registry.RegistryHandler;
import net.minecraft.entity.player.*;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.*;
import net.minecraft.init.SoundEvents;
import net.minecraft.network.play.server.SPacketSoundEffect;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import java.util.*;

/** All client intent and command mutations pass through these server-side checks. */
public final class SettlementService {
    private static final Map<UUID,Long> LAST_ACTION=new HashMap<>();
    private static final Map<UUID,Long> LAST_SYNC=new HashMap<>();
    private static final Map<UUID,Long> PROPOSAL_WARNINGS=new HashMap<>();
    private static final Map<UUID,Corner> CORNERS=new HashMap<>();
    private static final Map<UUID,String> GUI=new HashMap<>(), GUI_ZONE=new HashMap<>(),GUI_SETTLEMENT=new HashMap<>();
    private static final Map<UUID,String> SELECTION=new HashMap<>();
    private static final Map<UUID,PreparedProposal> PREPARED=new HashMap<>();
    private static final Map<UUID,PendingBlockCheck> BLOCK_CHECKS=new LinkedHashMap<>();
    private static final class Corner { final BlockPos pos;final int dim,mode;final boolean allow;Corner(BlockPos p,int d,int m,boolean a){pos=p;dim=d;mode=m;allow=a;} }
    private static final class PendingBlockCheck {
        final EntityPlayerMP player;final World world;final String action,text;final BlockPos pos;final int value,side;final boolean worldFlag,worldPending;
        final String[] requirements,scanRequirements;final NBTTagCompound payload;final long expires=System.currentTimeMillis()+120000L;
        PendingBlockCheck(EntityPlayerMP p,String action,BlockPos pos,int value,String text,NBTTagCompound payload,boolean worldFlag,WorldSettlement bounds,String[] requirements,String[] scanRequirements){
            player=p;world=p.world;this.action=action;this.pos=pos.toImmutable();this.value=value;this.text=text;this.payload=payload.copy();
            this.worldFlag=worldFlag;worldPending=isWorldPending(p.world);side=bounds.sideLength();this.requirements=requirements.clone();
            this.scanRequirements=scanRequirements.clone();
        }
    }
    private SettlementService(){}
    public static SettlementData data(World world){return SettlementData.get(world);}
    public static Settlement findAt(World world,BlockPos pos){for(Settlement s:data(world).settlements)if(s.contains(world.provider.getDimension(),pos))return s;return null;}
    public static Settlement ownedBy(EntityPlayerMP p){for(Settlement s:data(p.world).settlements)if(s.owner.equals(p.getUniqueID()))return s;return null;}
    /** An explicit claim selection never falls back to a different claim. */
    public static Settlement targetOwned(EntityPlayerMP player,NBTTagCompound payload){return targetOwned(player,payload==null?"":payload.getString("settlement"));}
    public static Settlement targetOwned(EntityPlayerMP player,String selection){if(selection==null||selection.isEmpty())return ownedBy(player);UUID id=uuid(selection);for(Settlement s:data(player.world).settlements)if(s.id.equals(id)&&s.owner.equals(player.getUniqueID()))return s;return null;}
    public static Settlement forPlayer(EntityPlayerMP p){for(Settlement s:data(p.world).settlements)if(isMember(s,p.getUniqueID()))return s;return null;}
    public static boolean isMember(Settlement s,UUID p){return s!=null&&(s.owner.equals(p)||s.members.contains(p));}
    public static boolean isOperator(EntityPlayer p){return p.canUseCommand(2,"settlements");}
    public static void tell(EntityPlayer p,String text){p.sendMessage(new TextComponentString("[PlayerSettlements] "+text));}
    public static void syncAll(World world){for(EntityPlayerMP p:world.getMinecraftServer().getPlayerList().getPlayers())PlayerSettlements.sendState(p);}
    public static Zone zoneAt(World world,BlockPos pos,String type){if(!SettlementConfig.zones)return null;Zone result=null;for(Zone z:data(world).zones)if(z.type.equals(type)&&z.contains(world.provider.getDimension(),pos))result=z;return result;}
    public static boolean allowedAt(World world,BlockPos pos,String type){if(!SettlementConfig.zones)return true;Zone z=zoneAt(world,pos,type);return z==null?("spawn".equals(type)||SettlementConfig.defaultAllowed):z.allowed;}
    public static boolean canModify(EntityPlayerMP p,BlockPos pos){if(isOperator(p))return true;Settlement s=findAt(p.world,pos);return !SettlementConfig.protectClaims||s==null||isMember(s,p.getUniqueID())||FeatureService.canAttack(p,s);}
    private static boolean regularFlag(ItemStack stack) {
        return stack.getItem() == RegistryHandler.FLAG_ITEM
                && !com.MechGaming.playersettlements.item.FlagItem.isWorldVariant(stack);
    }
    public static int flagCount(EntityPlayer p){int count=StarterFlagAllowance.remaining(p.getEntityData().getCompoundTag(EntityPlayer.PERSISTED_NBT_TAG));for(ItemStack stack:p.inventory.mainInventory)if(regularFlag(stack))count+=stack.getCount();for(ItemStack stack:p.inventory.offHandInventory)if(regularFlag(stack))count+=stack.getCount();return count;}
    public static int worldFlagCount(EntityPlayerMP player){return data(player.world).remainingWorldFlags(SettlementConfig.worldSettlementFlags);}
    public static int placementFlagCount(EntityPlayerMP player){return isWorldPending(player.world)?worldFlagCount(player):flagCount(player);}
    public static int placementRequiredFlags(EntityPlayerMP player){return isWorldPending(player.world)?1:SettlementConfig.requiredFlags;}
    private static void consumeFlags(EntityPlayerMP p,int count){NBTTagCompound persisted=p.getEntityData().getCompoundTag(EntityPlayer.PERSISTED_NBT_TAG);count-=StarterFlagAllowance.consume(persisted,count);p.getEntityData().setTag(EntityPlayer.PERSISTED_NBT_TAG,persisted);for(ItemStack stack:p.inventory.mainInventory){if(count>0&&regularFlag(stack)){int n=Math.min(count,stack.getCount());stack.shrink(n);count-=n;}}if(count>0)for(ItemStack stack:p.inventory.offHandInventory)if(regularFlag(stack)){int n=Math.min(count,stack.getCount());stack.shrink(n);count-=n;}p.inventory.markDirty();p.inventoryContainer.detectAndSendChanges();}
    public static boolean isFull(Settlement s){return s.members.size()>=SettlementConfig.maxPlayers;}
    public static boolean seesArea(EntityPlayerMP player,int dimension,BlockPos flag,int radius){if(player==null||player.dimension!=dimension)return false;if(Math.abs((long)player.getPosition().getX()-flag.getX())<=radius&&Math.abs((long)player.getPosition().getZ()-flag.getZ())<=radius)return true;if(!player.world.isAreaLoaded(player.getPosition().add(-8,-8,-8),player.getPosition().add(8,8,8),false))return false;net.minecraft.util.math.RayTraceResult hit=player.rayTrace(8.0,1.0F);return hit!=null&&hit.typeOfHit==net.minecraft.util.math.RayTraceResult.Type.BLOCK&&Math.abs((long)hit.getBlockPos().getX()-flag.getX())<=radius&&Math.abs((long)hit.getBlockPos().getZ()-flag.getZ())<=radius;}
    private static boolean ready(EntityPlayerMP player,Proposal p){return player!=null&&forPlayer(player)==null&&seesArea(player,p.dimension,p.flag,p.radius);}
    private static UUID uuid(String text){try{return UUID.fromString(text);}catch(IllegalArgumentException e){return null;}}
    private static String name(String text){String s=text==null?"":text.replaceAll("[\\p{Cntrl}§]","").trim();return s.substring(0,Math.min(40,s.length()));}
    private static boolean near(EntityPlayerMP p,BlockPos pos,double range){return p.getDistanceSqToCenter(pos)<=range*range&&p.world.isBlockLoaded(pos)&&p.world.getWorldBorder().contains(pos);}
    private static void require(boolean condition,String message){if(!condition)throw new IllegalArgumentException(message);}
    public static boolean isWorldPending(World world){return SettlementConfig.worldSettlement&&data(world).worldSettlement==null;}
    public static boolean onlyWorldMode(){return SettlementModePolicy.onlyWorld(SettlementConfig.worldSettlement,SettlementConfig.onlyWorldSettlement);}
    public static boolean allowsFlagPlanning(World world){return SettlementModePolicy.allowsFlagPlanning(SettlementConfig.worldSettlement,SettlementConfig.onlyWorldSettlement,data(world).worldSettlement!=null);}
    public static boolean isWorldAnchor(World world,BlockPos pos){WorldSettlement shared=data(world).worldSettlement;return shared!=null&&shared.dimension==world.provider.getDimension()&&shared.flag.equals(pos)&&world.isBlockLoaded(pos)&&world.getBlockState(pos).getBlock()==RegistryHandler.SETTLEMENT_FLAG;}
    public static List<EntityPlayerMP> onlineParticipants(World world){List<EntityPlayerMP> participants=new ArrayList<>();for(EntityPlayerMP p:world.getMinecraftServer().getPlayerList().getPlayers())if(!p.isSpectator())participants.add(p);return participants;}
    static int worldRequiredPlayers(int onlinePlayers) {
        return Math.max(SettlementConfig.worldSettlementMinimumPlayers, onlinePlayers);
    }
    static int worldRequiredBeds(int onlinePlayers) {
        return SettlementConfig.worldSettlementRequireRespawnPoints ? worldRequiredPlayers(onlinePlayers)
                : SettlementBlockRequirements.requiredBeds(SettlementConfig.worldSettlementRequiredBlocks);
    }
    static boolean worldCountsWaystones() {
        return SettlementConfig.worldSettlementRequireRespawnPoints && SettlementConfig.countWaystones;
    }
    public static int worldSideLength(){return WorldSettlement.sizeFor(SettlementConfig.radius,SettlementConfig.worldSettlementSize,SettlementConfig.worldSettlementSizeUnit);}
    public static WorldSettlement worldDraft(int dimension,BlockPos flag){return WorldSettlement.forSize(dimension,flag,worldSideLength());}
    private static WorldSettlement blockBounds(EntityPlayerMP player,BlockPos flag,boolean worldFlag,int regularRadius){return worldFlag?worldDraft(player.dimension,flag):WorldSettlement.forSize(player.dimension,flag,regularRadius*2+1);}
    private static String[] requiredBlocks(boolean worldFlag){return worldFlag?SettlementConfig.worldSettlementRequiredBlocks:SettlementConfig.settlementRequiredBlocks;}
    private static boolean blocksReady(EntityPlayerMP player,String action,BlockPos pos,int value,String text,NBTTagCompound payload,boolean worldFlag){
        WorldSettlement bounds=blockBounds(player,pos,worldFlag,SettlementConfig.radius);String[] requirements=requiredBlocks(worldFlag);
        UUID id = player.getUniqueID();
        String[] scanRequirements = requirements;
        int bedsRequired = worldFlag ? worldRequiredBeds(onlineParticipants(player.world).size()) : 0;
        if (bedsRequired > 0) {
            String bedError = SettlementBlockRequirements.worldRespawnPointError(
                    player.getServerWorld(), bounds, bedsRequired, worldCountsWaystones());
            if (bedError != null) {
                BLOCK_CHECKS.remove(id);
                throw new IllegalArgumentException(bedError);
            }
            scanRequirements = SettlementBlockRequirements.withoutVanillaBeds(requirements);
        }
        SettlementBlockRequirements.Result result=SettlementBlockRequirements.check(player.getServerWorld(),bounds,scanRequirements);
        if(result.pending()){
            require(BLOCK_CHECKS.containsKey(id)||BLOCK_CHECKS.size()<64,"Too many settlement checks are running; try again shortly.");
            BLOCK_CHECKS.put(id,new PendingBlockCheck(player,action,pos,value,text,payload,worldFlag,bounds,requirements,scanRequirements));
            player.sendStatusMessage(new TextComponentString(TextFormatting.GRAY+result.message),true);return false;
        }
        BLOCK_CHECKS.remove(id);require(result.satisfied(),result.message);return true;
    }
    /** Large loaded areas are checked across ticks; all founding rules run again before resuming. */
    public static void tickBlockChecks(){
        SettlementBlockRequirements.tick();
        if(BLOCK_CHECKS.isEmpty())return;
        List<PendingBlockCheck> pending=new ArrayList<>(BLOCK_CHECKS.values());int resumed=0;
        for(PendingBlockCheck request:pending){
            EntityPlayerMP player=request.player;UUID id=player.getUniqueID();
            if(player.getServer()==null||player.connection==null||player.getServer().getPlayerList().getPlayerByUUID(id)!=player||player.world!=request.world||!player.isEntityAlive()){
                BLOCK_CHECKS.remove(id);continue;
            }
            int side=request.worldFlag?worldSideLength():SettlementConfig.radius*2+1;
            boolean stale=request.expires<=System.currentTimeMillis()||request.worldPending!=isWorldPending(player.world)||request.side!=side
                    ||!Arrays.equals(request.requirements,requiredBlocks(request.worldFlag));
            boolean playerDraft="prepare_proposal".equals(request.action)||"propose".equals(request.action);
            if(playerDraft&&(!PlanningPreviewService.isFlagHolder(player)||!PlanningPreviewService.target(player).equals(request.pos)))stale=true;
            if(stale){BLOCK_CHECKS.remove(id);rejectFounding(player,"The proposal changed; propose this area again.");continue;}
            SettlementBlockRequirements.Result result=SettlementBlockRequirements.check(player.getServerWorld(),blockBounds(player,request.pos,request.worldFlag,SettlementConfig.radius),request.scanRequirements);
            if(result.pending())continue;
            Long last=LAST_ACTION.get(id);if(last!=null&&System.currentTimeMillis()-last<100)continue;
            BLOCK_CHECKS.remove(id);
            // At most eight completed requests resume in one tick. The rest retain their queued intent.
            if(resumed++>=8){BLOCK_CHECKS.put(id,request);continue;}
            handle(player,request.action,request.pos,request.value,request.text,request.payload);
        }
    }
    public static void clearBlockChecks(World world){if(world.provider.getDimension()==0){BLOCK_CHECKS.clear();SettlementBlockRequirements.clearAll();}else{BLOCK_CHECKS.values().removeIf(request->request.world==world);SettlementBlockRequirements.clear(world);}}
    public static int placementRadius(EntityPlayerMP player){return isWorldPending(player.world)?worldSideLength()/2:SettlementConfig.radius;}
    /** Shared with live previews; checks geometry without consuming items or establishing a claim. */
    public static String placementError(EntityPlayerMP player,BlockPos flag){return isWorldPending(player.world)?anchorError(player.world,flag,placementRadius(player),false):claimError(player.world,flag,SettlementConfig.radius,null);}
    private static String foundingError(EntityPlayerMP player,BlockPos flag,boolean worldFlag){
        if(player.isSpectator()||!player.isEntityAlive())return "You must be alive to place a settlement flag.";
        if(!allowsFlagPlanning(player.world))return SettlementModePolicy.ONLY_WORLD_MESSAGE;
        int requiredFlags=placementRequiredFlags(player);
        if(placementFlagCount(player)<requiredFlags)return worldFlag?"Require at least 1 World Settlement flag":"Require at least "+requiredFlags+" settlement flag"+(requiredFlags==1?"":"s");
        if(!near(player,flag,8))return "Place a settlement flag within eight blocks of you.";
        String error=placementError(player,flag);if(error!=null)return error;
        if(worldFlag){
            List<EntityPlayerMP> participants=onlineParticipants(player.world);String populationError=SettlementModePolicy.worldPopulationError(participants.size(),SettlementConfig.worldSettlementMinimumPlayers);if(populationError!=null)return populationError;
            WorldSettlement draft=worldDraft(player.dimension,flag);for(EntityPlayerMP p:participants)if(!draft.contains(p.dimension,p.getPosition()))return "All online players must stand inside the proposed World Settlement.";
        }else{
            error=placementPermissionError(player,flag,false);if(error!=null)return error;
            if(forPlayer(player)!=null)return "Leave your current settlement before founding another.";
            if(data(player.world).settlements.size()>=SettlementConfig.maxSettlements)return "This world's settlement limit has been reached.";
            if(PlanningPreviewService.readySupporters(player,flag,SettlementConfig.radius).size()<SettlementConfig.requiredPlayers)return "Require at least "+SettlementConfig.requiredPlayers+" Settlemate"+(SettlementConfig.requiredPlayers==1?"":"s")+" ready with the raised hand.";
        }
        return null;
    }
    private static boolean playerFoundingReady(EntityPlayerMP player, String action, BlockPos pos, int value, String text, NBTTagCompound payload) {
        boolean worldFlag = isWorldPending(player.world);
        String error = foundingError(player, pos, worldFlag);
        require(error == null, error);
        if (!blocksReady(player, action, pos, value, text, payload, worldFlag)) return false;
        if (worldFlag) {
            error = placementPermissionError(player, pos, true);
            require(error == null, error);
        }
        return true;
    }
    private static void rejectFounding(EntityPlayerMP player,String message){
        player.sendStatusMessage(new TextComponentString(TextFormatting.RED+message),true);
        player.connection.sendPacket(new SPacketSoundEffect(SoundEvents.ENTITY_VILLAGER_NO,SoundCategory.PLAYERS,player.posX,player.posY,player.posZ,0.7F,1.0F));
    }
    public static void handle(EntityPlayerMP player,String action,BlockPos pos,int value,String text,NBTTagCompound payload){
        if(player==null||player.world.isRemote)return;
        if(pos==null)pos=player.getPosition();if(payload==null)payload=new NBTTagCompound();if(text==null)text="";
        if(text.length()>512||action==null||action.length()>64)return;
        long now=System.currentTimeMillis();Map<UUID,Long> actionTimes="sync".equals(action)?LAST_SYNC:LAST_ACTION;Long last=actionTimes.get(player.getUniqueID());
        if(!"cancel_draft".equals(action)){if(last!=null&&now-last<("sync".equals(action)?200:100))return;actionTimes.put(player.getUniqueID(),now);}
        SettlementData d=data(player.world); boolean changed=false;
        if(payload.hasKey("settlement",8)){UUID requested=uuid(payload.getString("settlement"));for(Settlement s:d.settlements)if(s.id.equals(requested)&&isMember(s,player.getUniqueID())){SELECTION.put(player.getUniqueID(),s.id.toString());break;}}
        try{
            Settlement own=targetOwned(player,payload);UUID selected=uuid(text);
            switch(action){
                case "sync": break;
                case "context": {if(SettlementConfig.worldSettlement&&isWorldAnchor(player.world,pos)&&d.worldSettlement.contains(player.dimension,player.getPosition())){GUI.put(player.getUniqueID(),"world");break;}Settlement here=findAt(player.world,pos);if(here!=null&&here.owner.equals(player.getUniqueID())){GUI.put(player.getUniqueID(),"settlement");GUI_SETTLEMENT.put(player.getUniqueID(),here.id.toString());SELECTION.put(player.getUniqueID(),here.id.toString());}break;}
                case "world_context": {if(SettlementConfig.worldSettlement&&(d.worldSettlement==null||d.worldSettlement.contains(player.dimension,player.getPosition())))GUI.put(player.getUniqueID(),"world");break;}
                case "world_disband_start": {
                    require(payload.hasKey("created",4),"Open the World Settlement menu again.");
                    WorldSettlementDisbandService.start(player,pos,payload.getLong("created"));
                    break;
                }
                case "cancel_draft": {BLOCK_CHECKS.remove(player.getUniqueID());PREPARED.remove(player.getUniqueID());PlanningPreviewService.releaseDraft(player);break;}
                case "prepare_proposal": {
                    require(PlanningPreviewService.isFlagHolder(player),"Hold a settlement flag to propose its area.");
                    pos=PlanningPreviewService.target(player);
                    if(!playerFoundingReady(player,action,pos,value,text,payload))break;
                    PREPARED.put(player.getUniqueID(),new PreparedProposal(pos,player.dimension,isWorldPending(player.world),now,isWorldPending(player.world)?worldSideLength():SettlementConfig.radius*2+1));PlanningPreviewService.freezeDraft(player,pos);GUI.put(player.getUniqueID(),"propose");break;
                }
                case "create_settlement":case "propose_settlement": {
                    require(isOperator(player),"Only operators can create server settlements.");require(near(player,pos,8),"Place the server settlement flag within eight blocks of you.");
                    String error=claimError(player.world,pos,SettlementConfig.radius,null);require(error==null,error);require(d.settlements.size()<SettlementConfig.maxSettlements,"This world's settlement limit has been reached.");
                    if(!blocksReady(player,action,pos,value,text,payload,false))break;
                    if("propose_settlement".equals(action)){
                        require(d.proposals.size()<SettlementConfig.maxSettlements,"The proposal limit has been reached.");Proposal p=new Proposal();p.owner=UUID.randomUUID();p.serverOwned=true;p.flag=pos.toImmutable();p.dimension=player.dimension;p.radius=SettlementConfig.radius;p.name=name(text);if(p.name.isEmpty())p.name="Server Settlement";p.expires=now+SettlementConfig.proposalMinutes*60000L;d.proposals.add(p);tell(player,"Server proposal created: "+p.name+". Right click with the raised hand to support it.");
                    }else{
                        require(placeFlag(player,pos,null),"The server settlement flag could not be placed.");Settlement s=new Settlement();s.owner=UUID.randomUUID();s.serverOwned=true;s.flag=pos.toImmutable();s.dimension=player.dimension;s.radius=SettlementConfig.radius;s.name=name(text);if(s.name.isEmpty())s.name="Server Settlement";s.created=now;d.settlements.add(s);tell(player,"Server settlement created: "+s.name+". Right click with the raised hand to join it.");
                    }changed=true;break;
                }
                case "propose": {
                    PreparedProposal prepared=PREPARED.get(player.getUniqueID());if(prepared!=null&&prepared.expires<=now){PREPARED.remove(player.getUniqueID());PlanningPreviewService.releaseDraft(player);throw new IllegalArgumentException("Proposal naming timed out; propose this area again.");}
                    require(PlanningPreviewService.isFlagHolder(player),"Hold a settlement flag to propose its area.");
                    if(prepared!=null){String contextError=prepared.contextError(pos,player.dimension,isWorldPending(player.world),now);require(contextError==null,contextError);require(prepared.matchesSize(isWorldPending(player.world)?worldSideLength():SettlementConfig.radius*2+1),"The settlement size changed; propose this area again.");require(PlanningPreviewService.isPrepared(player,pos),"That proposal is no longer active; propose it again.");}
                    else require(pos.equals(PlanningPreviewService.target(player)),"Look at the proposed settlement center or stand on it.");
                    if(!playerFoundingReady(player,action,pos,value,text,payload))break;
                    boolean world=isWorldPending(player.world);int radius=placementRadius(player);List<EntityPlayerMP> ready=world?Collections.emptyList():PlanningPreviewService.readySupporters(player,pos,radius);
                    require(placeFlag(player,pos,null,world),"The settlement flag could not be placed here.");
                    if(!world)consumeFlags(player,SettlementConfig.requiredFlags);
                    if(world){
                        WorldSettlement boundary=worldDraft(player.dimension,pos);boundary.players=onlineParticipants(player.world).size();boundary.created=now;boundary.name=name(text);if(boundary.name.isEmpty())boundary.name="World Settlement";d.worldSettlement=boundary;
                        WorldSettlementSpawnService.update(player.getServer().getWorld(0));
                        tell(player,onlyWorldMode()?"World Settlement established.":"World Settlement established. PlayerSettlements can now be founded within its boundary.");
                    }
                    else{Settlement settlement=new Settlement();settlement.owner=player.getUniqueID();settlement.flag=pos.toImmutable();settlement.dimension=player.dimension;settlement.radius=radius;settlement.name=name(text);if(settlement.name.isEmpty())settlement.name=player.getName()+"'s Settlement";settlement.created=now;for(EntityPlayerMP member:ready){if(settlement.members.size()>=SettlementConfig.maxPlayers)break;settlement.members.add(member.getUniqueID());settlement.memberNames.put(member.getUniqueID(),member.getName());for(Settlement other:d.settlements)other.requests.remove(member.getUniqueID());tell(member,"Settlement established: "+settlement.name+".");}d.settlements.add(settlement);}
                    d.proposals.removeIf(p->!p.serverOwned&&p.owner.equals(player.getUniqueID()));PREPARED.remove(player.getUniqueID());PlanningPreviewService.releaseDraft(player);changed=true;break;
                }
                case "support": {
                    Proposal p=null;for(Proposal candidate:d.proposals)if(candidate.id.equals(selected))p=candidate;if(p==null){require(selected!=null&&PlanningPreviewService.support(player,selected),"That proposed settlement is no longer available.");break;}require(forPlayer(player)==null,"You already belong to a settlement.");require(seesArea(player,p.dimension,p.flag,p.radius),"Look at or stand in the proposed settlement to support it.");require(p.expires>now,"That proposal expired.");require(p.supporters.containsKey(player.getUniqueID())||p.supporters.size()<SettlementConfig.maxPlayers,"Can't join, settlement full.");p.supporters.put(player.getUniqueID(),player.getName());changed=true;tell(player,"You are ready to join "+p.name+".");tryFinalize(player.world,p);break;
                }
                case "cancel": {Proposal p=null;for(Proposal q:d.proposals)if(q.owner.equals(player.getUniqueID()))p=q;require(p!=null,"You have no proposal.");d.proposals.remove(p);changed=true;tell(player,"Proposal cancelled; no flags were consumed.");break;}
                case "join": {
                    require(forPlayer(player)==null,"You already belong to a settlement.");Settlement target=null;for(Settlement s:d.settlements)if(s.id.equals(selected))target=s;require(target!=null,"That settlement no longer exists.");require(!isFull(target),"Can't join, settlement full.");require(target.accepting,"That settlement is closed to requests.");require(seesArea(player,target.dimension,target.flag,target.radius),"Look at or stand in the settlement to join it.");
                    if(target.serverOwned){target.members.add(player.getUniqueID());target.memberNames.put(player.getUniqueID(),player.getName());for(Settlement s:d.settlements)s.requests.remove(player.getUniqueID());tell(player,"You joined "+target.name+".");}
                    else{require(target.requests.size()<256,"The settlement inbox is full.");target.requests.put(player.getUniqueID(),player.getName());EntityPlayerMP leader=player.getServer().getPlayerList().getPlayerByUUID(target.owner);if(leader!=null)tell(leader,player.getName()+" requested to join "+target.name+". Check your settlement inbox.");tell(player,"Membership request sent.");}changed=true;break;
                }
                case "accept":case "deny": {
                    require(own!=null,"Only the settlement owner can manage requests.");require(selected!=null&&own.requests.containsKey(selected),"That request no longer exists.");if("accept".equals(action))for(Settlement s:d.settlements){require(!isMember(s,selected),"That player has already joined another settlement.");if(s.owner.equals(own.owner))require(s.members.size()<SettlementConfig.maxPlayers,"Can't join, settlement full.");}String applicant=own.requests.remove(selected);if("accept".equals(action)){for(Settlement s:d.settlements){if(s.owner.equals(own.owner)){s.members.add(selected);s.memberNames.put(selected,applicant);}s.requests.remove(selected);}}EntityPlayerMP target=player.getServer().getPlayerList().getPlayerByUUID(selected);if(target!=null)tell(target,"Your request to join "+own.name+" was "+("accept".equals(action)?"accepted.":"declined."));changed=true;break;
                }
                case "accepting": require(own!=null,"Only the settlement owner can change recruitment.");own.accepting=value!=0;changed=true;break;
                case "leave": {Settlement memberOf=forPlayer(player);require(memberOf!=null,"You do not belong to a settlement.");require(!memberOf.owner.equals(player.getUniqueID()),"Owners must disband their settlement.");require(!FeatureService.hasWar(player.world,memberOf.id),"Wait until your settlement's war agreement ends before leaving its membership. You may opt out of combat during war preparation.");for(Settlement s:d.settlements)if(s.owner.equals(memberOf.owner)){s.members.remove(player.getUniqueID());s.memberNames.remove(player.getUniqueID());}changed=true;break;}
                case "disband": {
                    Settlement target=own;if(!text.isEmpty()){target=null;require(selected!=null,"Select a valid settlement UUID.");for(Settlement s:d.settlements)if(s.id.equals(selected)&&(isOperator(player)||s.owner.equals(player.getUniqueID())))target=s;}
                    require(target!=null,"Only the owner or an operator can disband this settlement.");require(payload.getBoolean("confirm"),"Disbanding requires explicit confirmation.");require(!FeatureService.hasWar(player.world,target.id),"Resolve the settlement's war agreement before disbanding: decline/cancel before combat, or surrender during an active war.");World world=player.getServer().getWorld(target.dimension);require(world!=null,"That settlement's dimension is unavailable; retry when it is loaded.");world.getChunkFromBlockCoords(target.flag);if(world.getBlockState(target.flag).getBlock()==RegistryHandler.SETTLEMENT_FLAG&&!isWorldAnchor(world,target.flag))world.setBlockToAir(target.flag);d.settlements.remove(target);changed=true;tell(player,"Settlement disbanded. Consumed flags are not refunded.");break;
                }
                case "dev_menu": {
                    require(isOperator(player),"The developer tool requires operator permission level 2.");Zone z=zoneAt(player.world,player.getPosition(),"build");GUI.put(player.getUniqueID(),value==1||z==null?"config":"zone");if(z!=null)GUI_ZONE.put(player.getUniqueID(),z.id.toString());break;
                }
                case "zone_mode": {
                    require(isOperator(player),"Only operators can edit zones.");ItemStack held=player.getHeldItemMainhand();require(held.getItem()==RegistryHandler.DEV_TOOL,"Hold the developer tool.");NBTTagCompound n=held.getTagCompound();if(n==null){n=new NBTTagCompound();held.setTagCompound(n);}if(value==2)n.setBoolean("zoneAllow",!n.getBoolean("zoneAllow"));else n.setInteger("zoneMode",value==1?1:0);CORNERS.remove(player.getUniqueID());tell(player,"Tool: "+(n.getInteger("zoneMode")==1?"spawn":"build")+" zones, "+(n.getBoolean("zoneAllow")?"allow":"restrict")+".");break;
                }
                case "zone_corner": {
                    require(isOperator(player),"Only operators can edit zones.");require(near(player,pos,128),"Zone corners must be within 128 blocks and loaded.");boolean allow="allow".equals(text);int mode=value==1?1:0;Corner c=CORNERS.get(player.getUniqueID());if(c==null||c.dim!=player.dimension||c.mode!=mode||c.allow!=allow){CORNERS.put(player.getUniqueID(),new Corner(pos.toImmutable(),player.dimension,mode,allow));tell(player,"First corner selected at "+pos.getX()+", "+pos.getZ()+". Select the opposite corner.");break;}
                    require(d.zones.size()<SettlementConfig.maxZones,"Zone limit reached.");require(Math.abs((long)c.pos.getX()-pos.getX())+1<=SettlementConfig.maxZoneSize&&Math.abs((long)c.pos.getZ()-pos.getZ())+1<=SettlementConfig.maxZoneSize,"Zone exceeds the configured side length limit.");Zone z=new Zone();z.type=mode==1?"spawn":"build";z.dimension=player.dimension;z.allowed=allow;z.name=(allow?"Allowed ":"Restricted ")+z.type+" zone";z.minX=Math.min(c.pos.getX(),pos.getX());z.maxX=Math.max(c.pos.getX(),pos.getX());z.minZ=Math.min(c.pos.getZ(),pos.getZ());z.maxZ=Math.max(c.pos.getZ(),pos.getZ());z.preventBuild=SettlementConfig.preventBuildOutsideZones;z.decay=SettlementConfig.decayOutsideZones;d.zones.add(z);CORNERS.remove(player.getUniqueID());changed=true;tell(player,"Created "+z.name+" ("+z.id+"). Later zones override earlier zones.");if(SettlementConfig.advancedZoneSettings){GUI.put(player.getUniqueID(),"zone");GUI_ZONE.put(player.getUniqueID(),z.id.toString());}break;
                }
                case "zone_settings":case "zone_delete": {
                    require(isOperator(player),"Only operators can edit zones.");Zone z=null;for(Zone q:d.zones)if(q.id.equals(selected))z=q;require(z!=null,"Zone not found.");if("zone_delete".equals(action))d.zones.remove(z);else {String[] newBlacklist=payload.hasKey("blacklist",8)?SettlementConfig.parseBlacklist(payload.getString("blacklist")):null;if(payload.hasKey("allowed",1))z.allowed=payload.getBoolean("allowed");if(payload.hasKey("preventBuild",1))z.preventBuild=payload.getBoolean("preventBuild");if(payload.hasKey("decay",1))z.decay=payload.getBoolean("decay");if(payload.hasKey("name",8))z.name=name(payload.getString("name"));if(newBlacklist!=null){z.blacklist.clear();z.blacklist.addAll(Arrays.asList(newBlacklist));}}changed=true;break;
                }
                case "config":
                    require(isOperator(player),"Only operators can change server configuration.");
                    SettlementConfig.apply(payload);
                    WorldSettlementSpawnService.update(player.getServer().getWorld(0));
                    tell(player,"Configuration saved and applied. Existing claim sizes stay unchanged.");
                    changed=true;break;
                default: if(!FeatureService.handle(player,action,pos,value,text,payload))tell(player,"Unknown action. Use /playersettlements help.");break;
            }
        }catch(IllegalArgumentException ex){String message=ex.getMessage()==null?"Action rejected.":ex.getMessage();if("prepare_proposal".equals(action)||"propose".equals(action))rejectFounding(player,message);else tell(player,message);}
        if(changed){d.markDirty();syncAll(player.world);}else PlayerSettlements.sendState(player);
    }
    public static String claimError(World world,BlockPos flag,int radius,Proposal self){
        if(onlyWorldMode())return SettlementModePolicy.ONLY_WORLD_MESSAGE;
        SettlementData d=data(world);if(SettlementConfig.worldSettlement){if(d.worldSettlement==null)return "Place the World Settlement before founding ordinary settlements.";if(!d.worldSettlement.containsClaim(world.provider.getDimension(),flag,radius))return "The entire settlement must be inside the World Settlement boundary.";}
        String anchorError=anchorError(world,flag,radius,true);if(anchorError!=null)return anchorError;
        for(Settlement s:d.settlements)if(s.dimension==world.provider.getDimension()&&Math.abs((long)s.flag.getX()-flag.getX())<=s.radius+radius&&Math.abs((long)s.flag.getZ()-flag.getZ())<=s.radius+radius)return "Too Close to neighboring settlement";
        for(Proposal p:d.proposals)if(p!=self&&p.dimension==world.provider.getDimension()&&Math.abs((long)p.flag.getX()-flag.getX())<=p.radius+radius&&Math.abs((long)p.flag.getZ()-flag.getZ())<=p.radius+radius)return "Too Close to neighboring settlement";
        if(SettlementConfig.firstSettlementDistance>0&&!d.settlements.isEmpty()){Settlement first=d.settlements.get(0);if(first.dimension!=world.provider.getDimension()||first.flag.distanceSq(flag)>(double)SettlementConfig.firstSettlementDistance*SettlementConfig.firstSettlementDistance)return "The flag is too far from this world's first settlement.";}
        if(!ZonePolicy.allows(d.zones,SettlementConfig.defaultAllowed,world.provider.getDimension(),flag,radius))return "Part of this claim is inside a restricted build zone.";
        if(SettlementConfig.requireMobZone&&!hasAllowedSpawnRing(world,flag,radius))return "This settlement requires an allowed mob spawning zone in its outer spawning ring.";
        return null;
    }
    private static String anchorError(World world,BlockPos flag,int radius,boolean allowWorldAnchor){
        WorldSettlement boundary=!allowWorldAnchor&&isWorldPending(world)?worldDraft(world.provider.getDimension(),flag):null;
        BlockPos low=boundary==null?flag.add(-radius,0,-radius):new BlockPos(boundary.minX(),flag.getY(),boundary.minZ());
        BlockPos high=boundary==null?flag.add(radius,0,radius):new BlockPos(boundary.maxX(),flag.getY(),boundary.maxZ());
        if(!world.isBlockLoaded(flag)||!world.getWorldBorder().contains(low)||!world.getWorldBorder().contains(high))return "The entire claim must lie inside the world border.";
        boolean reusable=allowWorldAnchor&&isWorldAnchor(world,flag);
        if(flag.getY()<1||flag.getY()>=world.getHeight()-1||(!reusable&&!world.getBlockState(flag).getBlock().isReplaceable(world,flag))||!world.getBlockState(flag.down()).isSideSolid(world,flag.down(),net.minecraft.util.EnumFacing.UP))return "The flag needs clear space above a solid supporting block.";
        return null;
    }
    private static boolean hasAllowedSpawnRing(World world,BlockPos flag,int radius){
        int outer=radius+SettlementConfig.spawnMaxDistance,inner=radius+SettlementConfig.spawnMinDistance,width=outer*2+1,left=flag.getX()-outer,top=flag.getZ()-outer;BitSet[] rows=new BitSet[width];for(int row=0;row<width;row++)rows[row]=new BitSet(width);
        for(Zone z:data(world).zones){if(!"spawn".equals(z.type)||z.dimension!=world.provider.getDimension())continue;int x1=Math.max(0,z.minX-left),x2=Math.min(width-1,z.maxX-left),z1=Math.max(0,z.minZ-top),z2=Math.min(width-1,z.maxZ-top);if(x1>x2||z1>z2)continue;for(int row=z1;row<=z2;row++)rows[row].set(x1,x2+1,z.allowed);}
        // An explicit allowed zone must retain at least one point outside the inner square,
        // even after later restricted zones override it.
        for(int row=0;row<width;row++){if(Math.abs(row-outer)<inner)rows[row].clear(outer-inner+1,outer+inner);if(!rows[row].isEmpty())return true;}return false;
    }
    public static boolean tryFinalize(World world,Proposal p){
        if(onlyWorldMode())return false;
        if(p.expires<=System.currentTimeMillis())return false;
        EntityPlayerMP owner=p.serverOwned?null:world.getMinecraftServer().getPlayerList().getPlayerByUUID(p.owner);
        if(!p.serverOwned&&(!ready(owner,p)||flagCount(owner)<SettlementConfig.requiredFlags||!PlanningPreviewService.isFlagHolder(owner)||!PlanningPreviewService.target(owner).equals(p.flag)))return false;
        List<EntityPlayerMP> ready=new ArrayList<>();for(UUID id:p.supporters.keySet()){EntityPlayerMP candidate=world.getMinecraftServer().getPlayerList().getPlayerByUUID(id);if(ready(candidate,p)&&ready.size()<SettlementConfig.maxPlayers)ready.add(candidate);}
        if(ready.size()<SettlementConfig.requiredPlayers)return false;
        EntityPlayerMP placer=p.serverOwned?ready.get(0):owner;
        long now=System.currentTimeMillis();Long warned=PROPOSAL_WARNINGS.get(p.id);if(warned!=null&&now-warned<10000)return false;
        String error=claimError(placer.world,p.flag,p.radius,p);if(error!=null){tell(placer,error);PROPOSAL_WARNINGS.put(p.id,now);return false;}
        SettlementBlockRequirements.Result blocks=SettlementBlockRequirements.check(placer.getServerWorld(),blockBounds(placer,p.flag,false,p.radius),SettlementConfig.settlementRequiredBlocks);
        if(!blocks.satisfied()){if(!blocks.pending()){tell(placer,blocks.message);PROPOSAL_WARNINGS.put(p.id,now);}return false;}
        SettlementData d=data(world);if(d.settlements.size()>=SettlementConfig.maxSettlements||!placeFlag(placer,p.flag,p.id))return false;
        if(!p.serverOwned)consumeFlags(owner,SettlementConfig.requiredFlags);
        Settlement s=new Settlement();s.owner=p.owner;s.serverOwned=p.serverOwned;s.name=p.name;s.flag=p.flag;s.radius=p.radius;s.dimension=p.dimension;s.created=now;
        for(EntityPlayerMP member:ready){s.members.add(member.getUniqueID());s.memberNames.put(member.getUniqueID(),member.getName());tell(member,"Settlement established: "+s.name+".");}
        d.settlements.add(s);d.proposals.remove(p);PROPOSAL_WARNINGS.remove(p.id);d.markDirty();return true;
    }
    private static boolean placeFlag(EntityPlayerMP placer,BlockPos flag,UUID proposal){return placeFlag(placer,flag,proposal,false);}
    private static String placementPermissionError(EntityPlayerMP placer,BlockPos flag,boolean worldFlag){
        boolean reuse=!worldFlag&&isWorldAnchor(placer.world,flag);
        if(!placer.canPlayerEdit(flag,net.minecraft.util.EnumFacing.UP,new ItemStack(RegistryHandler.FLAG_ITEM))||placer.getServer().isBlockProtected(placer.world,flag,placer)||!canModify(placer,flag)||(!reuse&&!placer.world.mayPlace(RegistryHandler.SETTLEMENT_FLAG,flag,false,net.minecraft.util.EnumFacing.UP,placer)))return "The flag cannot be placed here: check spawn protection, edit permissions, and entity collisions.";
        return null;
    }
    private static boolean placeFlag(EntityPlayerMP placer,BlockPos flag,UUID proposal,boolean worldFlag){
        if(!worldFlag&&onlyWorldMode())return false;
        boolean reuse=!worldFlag&&isWorldAnchor(placer.world,flag);
        String error=placementPermissionError(placer,flag,worldFlag);if(error!=null){
            if(proposal!=null)PROPOSAL_WARNINGS.put(proposal,System.currentTimeMillis());tell(placer,error);return false;
        }
        net.minecraftforge.common.util.BlockSnapshot previous=net.minecraftforge.common.util.BlockSnapshot.getBlockSnapshot(placer.world,flag);
        if(reuse){if(net.minecraftforge.event.ForgeEventFactory.onPlayerBlockPlace(placer,previous,net.minecraft.util.EnumFacing.UP,net.minecraft.util.EnumHand.MAIN_HAND).isCanceled()){if(proposal!=null)PROPOSAL_WARNINGS.put(proposal,System.currentTimeMillis());tell(placer,"Another protection rule prevented founding a settlement at this flag.");return false;}return true;}
        if(!placer.world.setBlockState(flag,RegistryHandler.SETTLEMENT_FLAG.getDefaultState().withProperty(SettlementFlagBlock.WORLD_SETTLEMENT,worldFlag),3))return false;
        if(net.minecraftforge.event.ForgeEventFactory.onPlayerBlockPlace(placer,previous,net.minecraft.util.EnumFacing.UP,net.minecraft.util.EnumHand.MAIN_HAND).isCanceled()){
            previous.restore(true,true);if(proposal!=null)PROPOSAL_WARNINGS.put(proposal,System.currentTimeMillis());tell(placer,"Another protection rule prevented placing this flag.");return false;
        }
        if(worldFlag&&!data(placer.world).consumeWorldFlag(SettlementConfig.worldSettlementFlags)){
            previous.restore(true,true);tell(placer,"Require at least 1 World Settlement flag");return false;
        }
        return true;
    }
    public static NBTTagCompound snapshot(EntityPlayerMP player){
        NBTTagCompound n=new NBTTagCompound();n.setString("myId",player.getUniqueID().toString());n.setBoolean("operator",isOperator(player));n.setInteger("flags",flagCount(player));n.setInteger("requiredFlags",SettlementConfig.requiredFlags);n.setInteger("requiredPlayers",SettlementConfig.requiredPlayers);n.setInteger("radius",SettlementConfig.radius);n.setInteger("maxPlayers",SettlementConfig.maxPlayers);n.setInteger("firstSettlementDistance",SettlementConfig.firstSettlementDistance);n.setBoolean("requireMobZone",SettlementConfig.requireMobZone);n.setInteger("spawnMinDistance",SettlementConfig.spawnMinDistance);n.setInteger("spawnMaxDistance",SettlementConfig.spawnMaxDistance);n.setBoolean("defaultAllowed",SettlementConfig.defaultAllowed);n.setInteger("dimension",player.dimension);
        n.setBoolean("worldSettlementEnabled",SettlementConfig.worldSettlement);n.setBoolean("onlyWorldSettlement",onlyWorldMode());n.setBoolean("showFlagCount",SettlementConfig.showFlagCount);n.setInteger("worldFlags",worldFlagCount(player));n.setInteger("requiredWorldFlags",1);n.setInteger("worldFlagLimit",SettlementConfig.worldSettlementFlags);n.setInteger("worldSettlementSize",SettlementConfig.worldSettlementSize);n.setString("worldSettlementSizeUnit",SettlementConfig.worldSettlementSizeUnit);n.setInteger("worldSettlementMinimumPlayers",SettlementConfig.worldSettlementMinimumPlayers);n.setInteger("onlinePlayers",onlineParticipants(player.world).size());WorldSettlement worldSettlement=data(player.world).worldSettlement;n.setTag("worldSettlement",worldSettlement==null?new NBTTagCompound():worldSettlement.snapshot());n.setInteger("worldSettlementRadius",worldSettlement==null?worldSideLength()/2:worldSettlement.radius);n.setInteger("worldSettlementSizeBlocks",worldSettlement==null?worldSideLength():worldSettlement.sideLength());
        NBTTagCompound featureFlags=new NBTTagCompound();featureFlags.setBoolean("enableNpcs",SettlementConfig.enableNpcs);featureFlags.setBoolean("autoRepair",SettlementConfig.autoRepair);featureFlags.setBoolean("mobsAttackSettlement",SettlementConfig.mobsAttackSettlement);featureFlags.setBoolean("warsWithoutRuin",SettlementConfig.warsWithoutRuin);n.setTag("featureFlags",featureFlags);
        NBTTagList entries=new NBTTagList();Settlement own=ownedBy(player);if(own!=null)n.setString("owned",own.id.toString());
        for(Settlement s:data(player.world).settlements){NBTTagCompound e=entry(s.id,s.name,s.owner,s.dimension,s.flag,s.radius);e.setString("ownerName",s.serverOwned?"Server":s.memberNames.getOrDefault(s.owner,"Owner"));e.setBoolean("serverOwned",s.serverOwned);e.setInteger("maxPlayers",SettlementConfig.maxPlayers);e.setBoolean("full",isFull(s));e.setBoolean("owned",s.owner.equals(player.getUniqueID()));e.setBoolean("member",isMember(s,player.getUniqueID()));e.setBoolean("accepting",s.accepting);e.setInteger("players",s.members.size());if(s.owner.equals(player.getUniqueID())){NBTTagList requests=new NBTTagList();s.requests.forEach((id,name)->{NBTTagCompound r=new NBTTagCompound();r.setString("id",id.toString());r.setString("name",name);requests.appendTag(r);});e.setTag("requests",requests);}entries.appendTag(e);}
        for(Proposal p:data(player.world).proposals){NBTTagCompound e=entry(p.id,p.name,p.owner,p.dimension,p.flag,p.radius);e.setString("ownerName",p.serverOwned?"Server":p.supporters.getOrDefault(p.owner,"Owner"));e.setBoolean("serverOwned",p.serverOwned);e.setInteger("maxPlayers",SettlementConfig.maxPlayers);e.setBoolean("full",p.supporters.size()>=SettlementConfig.maxPlayers);e.setBoolean("proposal",true);e.setBoolean("owned",p.owner.equals(player.getUniqueID()));e.setBoolean("member",p.supporters.containsKey(player.getUniqueID()));int count=0;NBTTagList supporters=new NBTTagList(),readyIds=new NBTTagList();for(Map.Entry<UUID,String> supporter:p.supporters.entrySet()){EntityPlayerMP candidate=player.getServer().getPlayerList().getPlayerByUUID(supporter.getKey());boolean ready=ready(candidate,p);NBTTagCompound person=new NBTTagCompound();person.setString("id",supporter.getKey().toString());person.setString("name",supporter.getValue());person.setBoolean("ready",ready);supporters.appendTag(person);if(ready){count++;readyIds.appendTag(new NBTTagString(supporter.getKey().toString()));}}e.setTag("supporters",supporters);e.setTag("readyIds",readyIds);e.setInteger("players",count);e.setInteger("requiredPlayers",SettlementConfig.requiredPlayers);e.setLong("expires",p.expires);entries.appendTag(e);}n.setTag("entries",entries);
        NBTTagList zones=new NBTTagList();for(Zone z:data(player.world).zones){NBTTagCompound e=z.write();e.setString("id",z.id.toString());zones.appendTag(e);}n.setTag("zones",zones);
        long now = System.currentTimeMillis();
        OutpostRecord outpost = OutpostRespawn.activeRecord(player, now);
        if (SettlementConfig.outpostEnabled && outpost != null) {
            n.setLong("outpostRemaining", outpost.remainingMillis(now));
            n.setLong("outpostDuration", outpost.durationMillis());
        }
        if(isOperator(player))n.setTag("config",SettlementConfig.snapshot());n.setTag("features",FeatureService.snapshot(player,SELECTION.getOrDefault(player.getUniqueID(),"")));
        PlanningPreviewService.appendSnapshot(n,player);String gui=GUI.remove(player.getUniqueID());if(gui!=null)n.setString("openGui",gui);if("propose".equals(gui)){PreparedProposal prepared=PREPARED.get(player.getUniqueID());if(prepared!=null){n.setLong("proposalPosition",prepared.pos.toLong());n.setBoolean("proposalWorld",prepared.world);}}String zone=GUI_ZONE.remove(player.getUniqueID());if(zone!=null)n.setString("selectedZone",zone);String selectedSettlement=GUI_SETTLEMENT.remove(player.getUniqueID());if(selectedSettlement!=null)n.setString("selectedSettlement",selectedSettlement);return n;
    }
    private static NBTTagCompound entry(UUID id,String name,UUID owner,int dimension,BlockPos pos,int radius){NBTTagCompound e=new NBTTagCompound();e.setString("id",id.toString());e.setString("name",name);e.setString("owner",owner.toString());e.setInteger("dimension",dimension);e.setInteger("x",pos.getX());e.setInteger("y",pos.getY());e.setInteger("z",pos.getZ());e.setInteger("radius",radius);return e;}
    public static void forget(UUID id){LAST_ACTION.remove(id);LAST_SYNC.remove(id);CORNERS.remove(id);GUI.remove(id);GUI_ZONE.remove(id);GUI_SETTLEMENT.remove(id);SELECTION.remove(id);PREPARED.remove(id);BLOCK_CHECKS.remove(id);}
}

