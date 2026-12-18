package com.MechGaming.playersettlements.client;

import com.MechGaming.playersettlements.PlayerSettlements;
import com.MechGaming.playersettlements.config.SettlementConfig;
import com.MechGaming.playersettlements.features.FeatureService;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.util.text.TextComponentString;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.config.ConfigCategory;
import net.minecraftforge.common.config.ConfigElement;
import net.minecraftforge.fml.client.IModGuiFactory;
import net.minecraftforge.client.event.GuiOpenEvent;
import net.minecraftforge.fml.client.config.GuiConfig;
import net.minecraftforge.fml.client.config.GuiMessageDialog;
import net.minecraftforge.fml.client.config.IConfigElement;
import net.minecraftforge.fml.client.config.DummyConfigElement.DummyCategoryElement;
import net.minecraftforge.fml.client.event.ConfigChangedEvent;
import net.minecraftforge.fml.common.eventhandler.Event;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

public final class SettlementGuiFactory implements IModGuiFactory {
    private String validationError;
    @Override public void initialize(Minecraft minecraft) {
        MinecraftForge.EVENT_BUS.register(this);
    }

    @Override public boolean hasConfigGui() { return true; }

    @Override public Set<RuntimeOptionCategoryElement> runtimeGuiCategories() {
        return Collections.emptySet();
    }

    @Override public GuiScreen createConfigGui(GuiScreen parent) {
        List<IConfigElement> entries = sections(SettlementConfig.CORE_FILE);
        addPage(entries, "World Settlement", SettlementConfig.WORLD_SETTLEMENT_FILE);
        addPage(entries, "Zones", SettlementConfig.ZONES_FILE);
        addPage(entries, "Miscellaneous Features", SettlementConfig.Misc_FEATURES_FILE);
        return new GuiConfig(parent, entries, PlayerSettlements.MODID, false, false,
                "Player Settlements", "Use Extra Features to enable pages. Done saves your changes.");
    }

    private static void addPage(List<IConfigElement> entries, String title, String filename) {
        List<IConfigElement> categories = sections(filename);
        if (!categories.isEmpty()) entries.add(new DummyCategoryElement(title, title, categories));
    }

    private static List<IConfigElement> sections(String filename) {
        List<IConfigElement> entries = new ArrayList<>();
        for (ConfigCategory category : SettlementConfig.guiSections(filename)) {
            String name = category.getName().replace('_', ' ');
            String title = name.equals("world limits") ? "World Limits" : name.equals("extrafeatures") ? "Extra Features" :
                    Character.toUpperCase(name.charAt(0)) + name.substring(1);
            List<IConfigElement> controls = new ArrayList<>(new ConfigElement(category).getChildElements());
            if (SettlementConfig.onlyWorldMode())
                controls.removeIf(element -> SettlementConfig.regularOnlySetting(element.getName()));
            if (!controls.isEmpty()) entries.add(new DummyCategoryElement(title, title, controls));
        }
        return entries;
    }

    @SubscribeEvent public void onConfigChanged(ConfigChangedEvent.OnConfigChangedEvent event) {
        if (!PlayerSettlements.MODID.equals(event.getModID())) return;
        try {
            SettlementConfig.commitGui();
            FeatureService.postInit();
        } catch (IllegalArgumentException | IllegalStateException error) {
            event.setResult(Event.Result.DENY);
            validationError = error.getMessage();
        }
    }

    @SubscribeEvent public void showConfigError(GuiOpenEvent event) {
        if (validationError == null || !(Minecraft.getMinecraft().currentScreen instanceof GuiConfig)) return;
        String message = validationError;
        validationError = null;
        event.setGui(new GuiMessageDialog(event.getGui(), "Player Settlements",
                new TextComponentString(message), "gui.done"));
    }
}
