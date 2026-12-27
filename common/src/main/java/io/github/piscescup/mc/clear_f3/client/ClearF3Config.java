package io.github.piscescup.mc.clear_f3.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import io.github.piscescup.mc.clear_f3.ClearF3References;
import io.github.piscescup.mc.clear_f3.client.debug.DebugColorRole;
import io.github.piscescup.mc.clear_f3.client.debug.DebugGroup;
import io.github.piscescup.mc.clear_f3.client.debug.DebugGroups;
import io.github.piscescup.mc.clear_f3.client.debug.DebugRowCatalog;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Persistent client settings, with separate key and value colors for each row.
 *
 * @author Github: <a href="https://github.com/Piscescup">Pisces Cup</a><br>
 * Name: <b>Yuantong Ren</b>
 * @version 1.0.0
 * @since 1.0.0
 */
public final class ClearF3Config {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().serializeNulls().create();
    private static Path file;
    private static boolean backupRequired;
    private static final JsonObject OTHER_SETTINGS = new JsonObject();
    private static final JsonObject OTHER_COLORS = new JsonObject();
    private static boolean enabled = true;
    private static final Map<String, Map<String, RowColors>> COLORS = new LinkedHashMap<>();

    // Older parsers could leave a row in the group selected by the previous vanilla line.
    private record RowAlias(String oldGroup, String oldRow, String group, String row) {}
    private static final List<RowAlias> ALIASES = List.of(
        new RowAlias("minecraft:chunk_source", "literal:Chunks[C] W", "minecraft:chunk_source", "clear_f3.row.client_chunks"),
        new RowAlias("minecraft:chunk_source", "literal:Chunks[S] W", "minecraft:chunk_source", "clear_f3.row.server_chunks"),
        new RowAlias("minecraft:rendering", "literal:Chunks[C] W", "minecraft:chunk_source", "clear_f3.row.client_chunks"),
        new RowAlias("minecraft:rendering", "literal:Chunks[S] W", "minecraft:chunk_source", "clear_f3.row.server_chunks"),
        new RowAlias("minecraft:position", "clear_f3.row.blending", "minecraft:chunk_generation", "clear_f3.row.blending"),
        new RowAlias("minecraft:heightmaps", "clear_f3.row.blending", "minecraft:chunk_generation", "clear_f3.row.blending"),
        new RowAlias("minecraft:spawn_counts", "clear_f3.row.post_effect", "minecraft:rendering", "clear_f3.row.post_effect"),
        new RowAlias("minecraft:position", "clear_f3.row.post_effect", "minecraft:rendering", "clear_f3.row.post_effect"),
        new RowAlias("minecraft:heightmaps", "clear_f3.row.post_effect", "minecraft:rendering", "clear_f3.row.post_effect"),
        new RowAlias("minecraft:chunk_generation", "clear_f3.row.post_effect", "minecraft:rendering", "clear_f3.row.post_effect")
    );

    /** Keep old keys separate so a toggle cannot promote a fallback to a permanent override. */
    private static final class RowColors {
        final EnumMap<DebugColorRole, Integer> current = new EnumMap<>(DebugColorRole.class);
        final Map<RowAlias, EnumMap<DebugColorRole, Integer>> legacy = new LinkedHashMap<>();

        Integer get(DebugColorRole role) {
            Integer color = current.get(role);
            if (color != null || legacy.isEmpty()) return color;
            for (var previous : legacy.values()) {
                color = previous.get(role);
                if (color != null) return color;
            }
            return null;
        }
    }

    private static RowColors rowColors(String group, String row) {
        return COLORS.computeIfAbsent(group, ignored -> new LinkedHashMap<>())
            .computeIfAbsent(row, ignored -> new RowColors());
    }

    private ClearF3Config() {
    }

    /**
     * Load client settings from the mod's subdirectory in the active instance's config directory.
     */
    public static void load(Path directory) {
        String filename = ClearF3References.MOD_ID + ".json";
        file = directory.resolve(ClearF3References.MOD_ID).resolve(filename);
        enabled = true;
        backupRequired = false;
        OTHER_SETTINGS.entrySet().clear();
        OTHER_COLORS.entrySet().clear();
        COLORS.clear();
        if (Files.notExists(file)) {
            save();
            return;
        }
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            JsonObject config = GSON.fromJson(reader, JsonObject.class);
            if (config == null) throw new JsonParseException("Expected a settings object");
            for (var setting : config.entrySet()) {
                if (!setting.getKey().equals("enabled") && !setting.getKey().equals("colors")) {
                    OTHER_SETTINGS.add(setting.getKey(), setting.getValue());
                }
            }
            var value = config.get("enabled");
            if (value != null) {
                if (value.isJsonPrimitive() && value.getAsJsonPrimitive().isBoolean()) {
                    enabled = value.getAsBoolean();
                } else {
                    backupRequired = true;
                    ClearF3References.LOGGER.warn("Invalid Clear F3 enabled setting: {}", value);
                }
            }
            var groups = config.get("colors");
            if (groups == null) return;
            if (!groups.isJsonObject()) {
                backupRequired = true;
                ClearF3References.LOGGER.warn("Invalid Clear F3 colors setting: expected an object");
                return;
            }
            for (var group : groups.getAsJsonObject().entrySet()) {
                if (!group.getValue().isJsonObject()) {
                    backupRequired = true;
                    ClearF3References.LOGGER.warn("Ignoring invalid Clear F3 color group: {}", group.getKey());
                    continue;
                }
                for (var row : group.getValue().getAsJsonObject().entrySet()) {
                    if (!row.getValue().isJsonObject()) {
                        backupRequired = true;
                        ClearF3References.LOGGER.warn("Ignoring invalid Clear F3 color row: {}/{}", group.getKey(), row.getKey());
                        continue;
                    }
                    for (var setting : row.getValue().getAsJsonObject().entrySet()) {
                        var role = DebugColorRole.fromKey(setting.getKey());
                        var colorValue = setting.getValue();
                        if (role.isEmpty()) {
                            // A newer version may have added another role to this row.
                            section(section(OTHER_COLORS, group.getKey()), row.getKey()).add(setting.getKey(), colorValue);
                            continue;
                        }
                        if (!colorValue.isJsonPrimitive() || !colorValue.getAsJsonPrimitive().isString()) {
                            backupRequired = true;
                            ClearF3References.LOGGER.warn("Ignoring invalid Clear F3 row color: {}/{}/{}",
                                group.getKey(), row.getKey(), setting.getKey());
                            continue;
                        }
                        var color = DebugColorRole.parse(colorValue.getAsString());
                        if (color.isEmpty()) {
                            backupRequired = true;
                            ClearF3References.LOGGER.warn("Ignoring invalid Clear F3 row color: {}/{}/{}",
                                group.getKey(), row.getKey(), setting.getKey());
                            continue;
                        }
                        rowColors(group.getKey(), row.getKey()).current.put(role.get(), color.get());
                    }
                }
            }
            // Prefer current keys, then the most recent legacy key, independently for each color role.
            for (RowAlias alias : ALIASES) {
                var oldRows = COLORS.get(alias.oldGroup());
                if (oldRows == null) continue;
                var previous = oldRows.remove(alias.oldRow());
                if (previous == null) continue;
                if (oldRows.isEmpty()) COLORS.remove(alias.oldGroup());
                rowColors(alias.group(), alias.row()).legacy.put(alias, previous.current);
            }
        } catch (IOException | JsonParseException | IllegalStateException exception) {
            backupRequired = true;
            ClearF3References.LOGGER.warn("Could not read Clear F3 settings from {}; using defaults", file, exception);
        }
    }

    public static boolean isEnabled() {
        return enabled;
    }

    public static boolean toggle() {
        setEnabled(!enabled);
        return enabled;
    }

    public static void setEnabled(boolean value) {
        if (enabled != value) {
            enabled = value;
            save();
        }
    }

    private static RowColors overrides(DebugGroup group, DebugRowCatalog.Entry row) {
        var rows = COLORS.get(group.id().toString());
        return rows == null ? null : rows.get(row.id());
    }

    /**
     * Query the row, falling back to a legacy aggregate and then the default color.
     */
    public static int color(DebugGroup group, DebugRowCatalog.Entry row, DebugColorRole role) {
        Integer custom = appliedColor(group, row, role);
        return custom != null ? custom : role.defaultColor(row);
    }

    /** Include the older aggregate color without duplicating it in the saved configuration. */
    public static Integer appliedColor(DebugGroup group, DebugRowCatalog.Entry row, DebugColorRole role) {
        var colors = overrides(group, row);
        Integer color = colors == null ? null : colors.get(role);
        return color != null ? color : inheritedColor(group, row, role);
    }

    /** Preview the result of removing this specific override. */
    public static int resetPreview(DebugGroup group, DebugRowCatalog.Entry row, DebugColorRole role) {
        Integer inherited = inheritedColor(group, row, role);
        return inherited != null ? inherited : role.defaultColor(row);
    }

    private static Integer inheritedColor(DebugGroup group, DebugRowCatalog.Entry row, DebugColorRole role) {
        var rows = COLORS.get(group.id().toString());
        if (rows == null) return null;
        String id = row.id();
        String parent;
        if (group.id().equals(DebugGroups.HEIGHTMAP.id())) {
            if (id.startsWith("clear_f3.row.client_heightmap|")) parent = "clear_f3.row.client_heightmap_values";
            else if (id.startsWith("clear_f3.row.server_heightmap|")) parent = "clear_f3.row.server_heightmap_values";
            else return null;
        } else if (group.id().equals(DebugGroups.SPAWN_COUNTS.id())
            && (id.equals("clear_f3.row.spawnable_chunks") || id.startsWith("clear_f3.mob_category."))) {
            parent = "clear_f3.row.spawn_statistics";
        } else {
            return null;
        }
        var colors = rows.get(parent);
        return colors == null ? null : colors.get(role);
    }

    /** Only local overrides can be reset individually. */
    public static boolean hasColor(DebugGroup group, DebugRowCatalog.Entry row, DebugColorRole role) {
        var colors = overrides(group, row);
        return colors != null && colors.get(role) != null;
    }

    public static void setColor(DebugGroup group, DebugRowCatalog.Entry row, DebugColorRole role, int color) {
        var colors = rowColors(group.id().toString(), row.id());
        colors.current.put(role, color);
        colors.legacy.values().forEach(previous -> previous.put(role, color));
        save();
    }

    public static void resetColor(DebugGroup group, DebugRowCatalog.Entry row, DebugColorRole role) {
        var colors = overrides(group, row);
        if (colors != null && colors.get(role) != null) {
            colors.current.remove(role);
            colors.legacy.values().removeIf(previous -> {
                previous.remove(role);
                return previous.isEmpty();
            });
            if (colors.current.isEmpty() && colors.legacy.isEmpty()) {
                resetColors(group, row);
                return;
            }
            save();
        }
    }

    /**
     * Restore both colors of one row in a single write.
     */
    public static void resetColors(DebugGroup group, DebugRowCatalog.Entry row) {
        var rows = COLORS.get(group.id().toString());
        if (rows != null && rows.remove(row.id()) != null) {
            if (rows.isEmpty()) COLORS.remove(group.id().toString());
            save();
        }
    }

    public static void resetColors(DebugGroup group) {
        if (COLORS.remove(group.id().toString()) != null) save();
    }

    public static void resetColors() {
        if (!COLORS.isEmpty()) {
            COLORS.clear();
            save();
        }
    }

    private static JsonObject section(JsonObject parent, String key) {
        if (!parent.has(key)) parent.add(key, new JsonObject());
        return parent.getAsJsonObject(key);
    }

    private static void writeRow(JsonObject groups, String group, String row, Map<DebugColorRole, Integer> colors) {
        if (colors.isEmpty()) return;
        JsonObject values = section(section(groups, group), row);
        colors.forEach((role, color) -> values.addProperty(role.key(), DebugColorRole.format(color)));
    }

    /** Preserve fields from newer versions and replace the file only after the full JSON has been written. */
    private static void save() {
        if (file == null) return;
        JsonObject config = OTHER_SETTINGS.deepCopy();
        config.addProperty("enabled", enabled);
        JsonObject groups = OTHER_COLORS.deepCopy();
        COLORS.forEach((group, rows) -> rows.forEach((row, colors) -> {
            writeRow(groups, group, row, colors.current);
            colors.legacy.forEach((alias, previous) -> writeRow(groups, alias.oldGroup(), alias.oldRow(), previous));
        }));
        config.add("colors", groups);
        try {
            Files.createDirectories(file.getParent());
            if (backupRequired && !Files.notExists(file)) {
                Path backup = Files.createTempFile(file.getParent(), file.getFileName() + ".", ".bak");
                Files.copy(file, backup, StandardCopyOption.REPLACE_EXISTING);
                backupRequired = false;
                ClearF3References.LOGGER.warn("Preserved unreadable Clear F3 settings in {}", backup);
            }
            Path temp = Files.createTempFile(file.getParent(), file.getFileName() + ".", ".tmp");
            try {
                Files.writeString(temp, GSON.toJson(config) + System.lineSeparator(), StandardCharsets.UTF_8);
                try {
                    Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                } catch (AtomicMoveNotSupportedException | FileAlreadyExistsException unsupported) {
                    Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
                }
            } finally {
                Files.deleteIfExists(temp);
            }
        } catch (IOException exception) {
            ClearF3References.LOGGER.warn("Could not save Clear F3 settings to {}", file, exception);
        }
    }
}
