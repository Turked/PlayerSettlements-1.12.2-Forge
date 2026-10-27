package com.MechGaming.settlements.config;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Map;
import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.common.config.Property;

/** Keeps every mod setting in config/settlements and preserves older pack settings. */
public final class SettlementConfigFiles {
    private SettlementConfigFiles() { }

    public static File resolve(File configDirectory, String name) {
        File folder = new File(configDirectory, "settlements");
        if (!folder.isDirectory() && !folder.mkdirs()) throw new IllegalStateException("Cannot create Settlements configuration directory: " + folder);
        File target = new File(folder, name), legacy = new File(configDirectory, name);
        if (legacy.isFile()) {
            File destination = target;
            // An already migrated configuration wins. Keep the old file beside it for review.
            if (target.exists()) {
                destination = new File(folder, name + ".legacy");
                for (int i = 1; destination.exists(); i++) destination = new File(folder, name + ".legacy." + i);
            }
            try { Files.move(legacy.toPath(), destination.toPath()); }
            catch (IOException ex) { throw new IllegalStateException("Cannot migrate Settlements configuration " + legacy + " to " + destination, ex); }
        }
        return target;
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
        catch(IOException ex) {throw new IllegalStateException("Cannot back up Settlements configuration "+file,ex);}
    }

    public static File archive(File file) {
        File target=unusedSibling(file,".legacy");
        try {Files.move(file.toPath(),target.toPath());return target;}
        catch(IOException ex) {throw new IllegalStateException("Cannot archive Settlements configuration "+file,ex);}
    }

    private static File unusedSibling(File file,String suffix) {
        File target=new File(file.getParentFile(),file.getName()+suffix);
        for(int i=1;target.exists();i++)target=new File(file.getParentFile(),file.getName()+suffix+"."+i);
        return target;
    }
}
