package com.MechGaming.playersettlements;

import com.MechGaming.playersettlements.command.SettlementCommand;
import com.MechGaming.playersettlements.command.WorldSettlementVoteCommand;
import com.MechGaming.playersettlements.common.CommonProxy;
import com.MechGaming.playersettlements.common.BedRespawnEvents;
import com.MechGaming.playersettlements.common.CoreEvents;
import com.MechGaming.playersettlements.common.PlannerTracker;
import com.MechGaming.playersettlements.common.SettlementService;
import com.MechGaming.playersettlements.common.WorldSettlementSpawnService;
import com.MechGaming.playersettlements.config.SettlementConfig;
import com.MechGaming.playersettlements.features.FeatureEvents;
import com.MechGaming.playersettlements.features.FeatureService;
import com.MechGaming.playersettlements.features.EntitySettler;
import com.MechGaming.playersettlements.network.ClientAction;
import com.MechGaming.playersettlements.network.StateMessage;
import com.MechGaming.playersettlements.network.PlannerSelection;
import com.MechGaming.playersettlements.network.PlannerAppearance;
import com.MechGaming.playersettlements.network.PlanningPreviewMessage;
import com.MechGaming.playersettlements.registry.RegistryHandler;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.SidedProxy;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPostInitializationEvent;
import net.minecraftforge.fml.common.event.FMLServerStartingEvent;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import net.minecraftforge.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import net.minecraftforge.fml.common.registry.EntityRegistry;
import net.minecraftforge.fml.relauncher.Side;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

@Mod(modid = PlayerSettlements.MODID, name = PlayerSettlements.NAME, version = PlayerSettlements.VERSION,
     guiFactory = "com.MechGaming.playersettlements.client.SettlementGuiFactory",
     acceptedMinecraftVersions = "[1.12.2]", dependencies = "required-after:forge@[14.23.5.2860,)")
public class PlayerSettlements {
    public static final String MODID = "playersettlements";
    public static final String NAME = "PlayerSettlements";
    public static final String VERSION = "1.0.4";
    public static final String AUTHOR = "MechGaming";
    public static Logger LOGGER = LogManager.getLogger(NAME);
    public static final SimpleNetworkWrapper NETWORK = NetworkRegistry.INSTANCE.newSimpleChannel(MODID);

    @Mod.Instance(MODID) public static PlayerSettlements INSTANCE;
    @SidedProxy(clientSide = "com.MechGaming.playersettlements.client.ClientProxy",
                serverSide = "com.MechGaming.playersettlements.common.CommonProxy")
    public static CommonProxy PROXY;

    @Mod.EventHandler public void preInit(FMLPreInitializationEvent event) {
        LOGGER = event.getModLog();
        SettlementConfig.load(event.getSuggestedConfigurationFile());
        FeatureService.load(event.getModConfigurationDirectory());
        EntityRegistry.registerModEntity(new ResourceLocation(MODID, "settler"), EntitySettler.class,
                "settler", 0, INSTANCE, 64, 3, true);
        NETWORK.registerMessage(ClientAction.Handler.class, ClientAction.class, 0, Side.SERVER);
        NETWORK.registerMessage(StateMessage.Handler.class, StateMessage.class, 1, Side.CLIENT);
        NETWORK.registerMessage(PlannerSelection.Handler.class, PlannerSelection.class, 2, Side.SERVER);
        NETWORK.registerMessage(PlannerAppearance.Handler.class, PlannerAppearance.class, 3, Side.CLIENT);
        NETWORK.registerMessage(PlanningPreviewMessage.Handler.class, PlanningPreviewMessage.class, 4, Side.CLIENT);
        MinecraftForge.EVENT_BUS.register(RegistryHandler.class);
        MinecraftForge.EVENT_BUS.register(new CoreEvents());
        MinecraftForge.EVENT_BUS.register(new BedRespawnEvents());
        MinecraftForge.EVENT_BUS.register(new com.MechGaming.playersettlements.common.OutpostRespawn());
        net.minecraftforge.fml.common.registry.GameRegistry.registerTileEntity(
                com.MechGaming.playersettlements.common.OutpostFlagTile.class, new ResourceLocation(MODID, "outpost_flag"));
        MinecraftForge.EVENT_BUS.register(new WorldSettlementSpawnService());
        MinecraftForge.EVENT_BUS.register(new PlannerTracker());
        MinecraftForge.EVENT_BUS.register(new FeatureEvents());
        PROXY.preInit();
    }

    @Mod.EventHandler public void init(FMLInitializationEvent event) {
        PROXY.init();
        LOGGER.info("PlayerSettlements {} by {}: server-authoritative claims; optional systems controlled by playersettlements.cfg", VERSION, AUTHOR);
    }

    @Mod.EventHandler public void postInit(FMLPostInitializationEvent event) {
        FeatureService.postInit();
    }

    @Mod.EventHandler public void serverStarting(FMLServerStartingEvent event) {
        event.registerServerCommand(new SettlementCommand());
        event.registerServerCommand(new WorldSettlementVoteCommand());
    }

    @Mod.EventHandler public void serverStopping(net.minecraftforge.fml.common.event.FMLServerStoppingEvent event) {
        net.minecraft.world.WorldServer world = net.minecraftforge.common.DimensionManager.getWorld(0);
        if (world == null) return;
        com.MechGaming.playersettlements.data.SettlementData data =
                com.MechGaming.playersettlements.data.SettlementData.get(world);
        long now = System.currentTimeMillis();
        for (com.MechGaming.playersettlements.data.OutpostRecord record : data.outposts.values())
            if (record.pause(now)) data.markDirty();
    }

    public static void sendState(EntityPlayerMP player) {
        NETWORK.sendTo(new StateMessage(SettlementService.snapshot(player)), player);
    }
}
