package com.MechGaming.playersettlements.config;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Map;
import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.common.config.Property;

/** Keeps every mod setting in config/playersettlements and preserves older pack settings. */
public final class SettlementConfigFiles {
    private SettlementConfigFiles() { }

    public static File resolve(File configDirectory, String name) {
        File folder = directory(new File(configDirectory, "playersettlements"));
        File target = new File(folder, name), oldFolder = new File(configDirectory, "settlements");
        String oldName = name.startsWith("PlayerSettlements") ? "Settlements" + name.substring("PlayerSettlements".length())
                : name.startsWith("playersettlements") ? "settlements" + name.substring("playersettlements".length()) : name;
        // New names win; the former mod folder wins over older root-level files.
        migrateConfiguration(new File(configDirectory, name), target);
        if (!oldName.equals(name)) migrateConfiguration(new File(folder, oldName), target);
        migrateConfiguration(new File(oldFolder, name), target);
        if (!oldName.equals(name)) {
            migrateConfiguration(new File(oldFolder, oldName), target);
            migrateConfiguration(new File(configDirectory, oldName), target);
        }
        return target;
    }

    private static void migrateConfiguration(File source, File target) {
        if (!source.isFile()) return;
        File destination = target;
        if (target.exists()) {
            Configuration merged = new Configuration(target), legacy = new Configuration(source);
            if (target.getName().equals("PlayerSettlements-optional-features.cfg")
                    || target.getName().equals("playersettlements-features.cfg")) {
                // Compare equivalent categories before merging, so new aliases also win.
                normalizeOptionalCategories(merged);
                normalizeOptionalCategories(legacy);
            }
            for (String category : legacy.getCategoryNames()) copyCategory(legacy, category, merged, category);
            if (merged.hasChanged()) merged.save();
            destination = unusedSibling(target, ".legacy");
        }
        move(source, destination);
    }

    /** Carry artist/admin NPC definitions over without replacing explicitly updated files. */
    public static File npcDirectory(File configDirectory) {
        File folder = directory(new File(configDirectory, "playersettlements/npcs"));
        File[] legacy = new File(configDirectory, "settlements/npcs").listFiles(File::isFile);
        if (legacy != null) for (File source : legacy) {
            File target = new File(folder, source.getName());
            move(source, target.exists() ? unusedSibling(target, ".legacy") : target);
        }
        return folder;
    }

    private static File directory(File folder) {
        if (!folder.isDirectory() && !folder.mkdirs()) throw new IllegalStateException("Cannot create PlayerSettlements configuration directory: " + folder);
        return folder;
    }

    private static void move(File source, File destination) {
        try { Files.move(source.toPath(), destination.toPath()); }
        catch (IOException ex) { throw new IllegalStateException("Cannot migrate PlayerSettlements configuration " + source + " to " + destination, ex); }
    }

    private static final String[] OPTIONAL_CATEGORIES={"blueprints","npc","npcs","defense","raids","war"};

    /** Keep new-file values while filling gaps from each older category. */
    public static boolean copyOptionalCategories(Configuration source,Configuration target) {
        boolean found=false;
        for(String category:OPTIONAL_CATEGORIES) {
            if(source.hasCategory(category)) {
                copyCategory(source,category,target,optionalCategory(category));
                found=true;
            }
        }
        return found;
    }

    public static void normalizeOptionalCategories(Configuration optional) {
        for(String old:new String[]{"defense","npcs"}) {
            if(optional.hasCategory(old)) {
                copyCategory(optional,old,optional,optionalCategory(old));
                optional.removeCategory(optional.getCategory(old));
            }
        }
    }

    /** Preserve additional administrator keys in the retired extra-features file too. */
    public static void copyLegacyFeatures(Configuration source,Configuration target) {
        for(String category:new ArrayList<>(source.getCategoryNames()))
            copyCategory(source,category,target,optionalCategory(category));
    }

    public static void removeOptionalCategories(Configuration core) {
        for(String category:OPTIONAL_CATEGORIES)
            if(core.hasCategory(category))core.removeCategory(core.getCategory(category));
    }

    private static String optionalCategory(String category) {
        return "defense".equals(category)?"raids":"npcs".equals(category)?"npc":category;
    }

    private static void copyCategory(Configuration source,String from,Configuration target,String to) {
        for(Map.Entry<String,Property> entry:source.getCategory(from).entrySet())
            if(!target.hasKey(to,entry.getKey()))target.getCategory(to).put(entry.getKey(),entry.getValue());
    }

    /** A raw backup keeps superseded values available when the new file takes precedence. */
    public static File backup(File file,String suffix) {
        File target=unusedSibling(file,suffix);
        try {Files.copy(file.toPath(),target.toPath());return target;}
        catch(IOException ex) {throw new IllegalStateException("Cannot back up PlayerSettlements configuration "+file,ex);}
    }

    public static File archive(File file) {
        File target=unusedSibling(file,".legacy");
        try {Files.move(file.toPath(),target.toPath());return target;}
        catch(IOException ex) {throw new IllegalStateException("Cannot archive PlayerSettlements configuration "+file,ex);}
    }

    private static File unusedSibling(File file,String suffix) {
        File target=new File(file.getParentFile(),file.getName()+suffix);
        for(int i=1;target.exists();i++)target=new File(file.getParentFile(),file.getName()+suffix+"."+i);
        return target;
    }
}
