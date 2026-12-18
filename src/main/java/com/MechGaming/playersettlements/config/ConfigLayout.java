package com.MechGaming.playersettlements.config;

import net.minecraftforge.common.config.ConfigCategory;
import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.common.config.Property;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.BufferedWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Render Forge properties in the supplied layout without Forge's alphabetical rewrite. */
final class ConfigLayout {
    private static final Pattern CATEGORY = Pattern.compile("([^#]+?)\\s*\\{");
    private static final Pattern PROPERTY = Pattern.compile("(\\s*[BIDS]:([^=<>]+?)\\s*(=\\s*|<)).*");

    private ConfigLayout() {}

    static void save(Configuration config, File file) {
        Path path = file.toPath();
        Path temp = null;
        try {
            String content = render(config, file.getName());
            byte[] bytes = content.getBytes(StandardCharsets.UTF_8);
            if (Files.exists(path) && java.util.Arrays.equals(Files.readAllBytes(path), bytes)) return;
            temp = Files.createTempFile(path.getParent(), "playersettlements-", ".tmp");
            Files.write(temp, bytes);
            try {
                Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (java.nio.file.AtomicMoveNotSupportedException ignored) {
                Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException ex) {
            throw new IllegalStateException("Could not save " + file, ex);
        } finally {
            if (temp != null) {
                try { Files.deleteIfExists(temp); } catch (IOException ignored) { }
            }
        }
    }

    private static String render(Configuration config, String filename) throws IOException {
        StringBuilder result = new StringBuilder();
        Set<String> sections = new HashSet<>();
        Set<String> keys = new LinkedHashSet<>();
        ConfigCategory category = null;
        int commentStart = -1;
        InputStream source = ConfigLayout.class.getResourceAsStream("/config-layout/" + filename);
        if (source == null) throw new IOException("Missing config layout " + filename);
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(source, StandardCharsets.UTF_8))) {
            for (String line; (line = reader.readLine()) != null;) {
                Matcher header = CATEGORY.matcher(line.trim());
                Matcher entry = PROPERTY.matcher(line);
                if (line.trim().startsWith("#")) {
                    if (commentStart < 0) commentStart = result.length();
                } else if (!entry.matches()) commentStart = -1;
                if (header.matches()) {
                    String name = header.group(1).replace("\"", "").toLowerCase(Locale.ROOT);
                    category = config.getCategory(name);
                    sections.add(name);
                    keys.clear();
                } else if (category != null && entry.matches()) {
                    String key = entry.group(2).trim();
                    Property property = category.get(key);
                    if (property == null) {
                        if (commentStart >= 0) result.setLength(commentStart);
                        if (entry.group(3).equals("<"))
                            while ((line = reader.readLine()) != null && !line.trim().equals(">")) { }
                        commentStart = -1;
                        continue;
                    }
                    commentStart = -1;
                    keys.add(key);
                    if (entry.group(3).equals("<")) {
                        result.append(entry.group(1)).append('\n');
                        for (String value : property.getStringList())
                            result.append("        ").append(value).append('\n');
                        while ((line = reader.readLine()) != null && !line.trim().equals(">")) { }
                        result.append(line == null ? "    >" : line).append('\n');
                    } else {
                        result.append(entry.group(1) + property.getString()).append('\n');
                    }
                    continue;
                } else if (category != null && line.trim().equals("}")) {
                    for (String key : category.keySet()) if (!keys.contains(key)) appendProperty(result, key, category.get(key));
                    category.setPropertyOrder(new ArrayList<>(keys));
                    category = null;
                }
                result.append(line).append('\n');
            }
        }
        for (String name : config.getCategoryNames()) {
            if (sections.contains(name)) continue;
            ConfigCategory remaining = config.getCategory(name);
            if (remaining.isChild() || remaining.isEmpty()) continue;
            StringWriter buffer = new StringWriter();
            try (BufferedWriter writer = new BufferedWriter(buffer)) { remaining.write(writer, 0); }
            result.append('\n').append(buffer);
        }
        return result.toString();
    }

    private static void appendProperty(StringBuilder result, String key, Property value) {
        if (value.getComment() != null) for (String line : value.getComment().split("\\r?\\n"))
            result.append("    # ").append(line).append('\n');
        result.append("    ").append(value.getType() == null ? 'S' : value.getType().getID()).append(':').append(key);
        if (value.isList()) {
            result.append(" <\n");
            for (String entry : value.getStringList()) result.append("        ").append(entry).append('\n');
            result.append("    >\n");
        } else result.append('=').append(value.getString()).append('\n');
    }
}
