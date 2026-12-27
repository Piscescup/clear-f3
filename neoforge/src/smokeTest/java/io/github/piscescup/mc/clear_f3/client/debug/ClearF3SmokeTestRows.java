package io.github.piscescup.mc.clear_f3.client.debug;

import com.google.gson.JsonParser;
import io.github.piscescup.mc.clear_f3.client.ClearF3Config;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import static io.github.piscescup.mc.clear_f3.client.debug.DebugColorRole.KEY;
import static io.github.piscescup.mc.clear_f3.client.debug.DebugColorRole.VALUE;

/** Run the same migration and formatting contracts on each mapped set of common classes. */
public final class ClearF3SmokeTestRows {
    private ClearF3SmokeTestRows() {}

    public static void verify() throws IOException {
        var fps = new DebugGroupContents(DebugGroups.LEFT_PRIORITY);
        VanillaDebugText.append(fps, "  60 fps T: 120fast B: 2 GPU: \u00a7c100%  ");
        check(fps.rows().get(1).value().getString().equals("120"), "Graphics mode joined to frame limit");
        var details = fps.rows().get(2).value();
        check(details.getString().equals("fast B: 2 GPU: 100%"), "Lost FPS details");
        check(details.visit((style, text) -> text.contains("100%") && style.getColor() != null
            ? Optional.of(style.getColor().getValue()) : Optional.<Integer>empty(), Style.EMPTY).orElse(-1) == 0xFF5555,
            "Lost inline GPU warning color");
        var charts = new DebugAdapter();
        charts.beginFrame();
        charts.addHelp(List.of("[F3 + 1] Profiler hidden; [F3 + 2] fps + tps visible;"));
        check(charts.groups().stream().flatMap(group -> group.rows().stream())
            .anyMatch(row -> "clear_f3.chart.fps_tps".equals(row.colorKey())), "Unrecognized chart label");
        check(DebugColorRole.parse("#00123456").orElseThrow() == 0x00123456, "Lost fully transparent alpha");
        //#if MC<12106
        //$$ check(DebugColorRole.textColor(0x01123456) == 0x04123456, "Legacy font would make text opaque");
        //#else
        check(DebugColorRole.textColor(0x01123456) == 0x01123456, "Modern font alpha changed");
        //#endif
        verifyNotice();

        // Keep fixtures separate from both the normal client's config and the test mod's config.
        Path root = Files.createTempDirectory(Path.of("."), "clear-f3-settings-");
        Path folder = Files.createDirectory(root.resolve("clear_f3"));
        Path file = folder.resolve("clear_f3.json");
        try {
            verifyMigration(root, file);
            verifyWorldChange();
            verifyBackup(root, file);
        } finally {
            ClearF3Config.load(Path.of("config"));
        }
        Files.delete(file);
        Files.delete(folder);
        Files.delete(root);
    }

    private static void verifyNotice() {
        var left = new DebugGroupLayout(DebugGroups.LEFT_PRIORITY, 80, 18, 0, List.of(), List.of());
        var right = new DebugGroupLayout(DebugGroups.RIGHT_PRIORITY, 80, 18, 0, List.of(), List.of());
        var placed = List.of(new DebugLayout.Placement(left, 3, 2, DebugGroup.Column.LEFT),
            new DebugLayout.Placement(right, 117, 2, DebugGroup.Column.RIGHT));
        var below = DebugLayout.noticePosition(placed, 200, 80, 75, 9);
        check(below != null && below.y() > 21 && below.y() + 9 < 80, "Notice overlaps a panel");
        var beside = DebugLayout.noticePosition(placed, 200, 25, 12, 9);
        check(beside != null && beside.x() > 84 && beside.x() + 12 < 116, "Compact notice overlaps a panel");
        check(DebugLayout.noticePosition(placed, 200, 25, 75, 9) == null, "Notice forced into a full viewport");
    }

    private static void verifyMigration(Path root, Path file) throws IOException {
        Files.writeString(file, """
            {"future": null, "colors": {
              "minecraft:rendering": {"literal:Chunks[C] W": {"key":"#112233","futureRole":null}},
              "minecraft:heightmaps": {"clear_f3.row.client_heightmap_values": {"value":"#80AABBCC"}},
              "minecraft:spawn_counts": {"clear_f3.row.spawn_statistics": {"key":"#ABCDEF"}}
            }}
            """);
        ClearF3Config.load(root);
        var chunks = DebugGroups.CHUNK_SOURCE;
        var client = entry("client_chunks");
        check(ClearF3Config.color(chunks, client, KEY) == 0xFF112233, "Missing legacy chunk color");
        ClearF3Config.toggle();
        var saved = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
        var groups = saved.getAsJsonObject("colors");
        var old = groups.getAsJsonObject("minecraft:rendering").getAsJsonObject("literal:Chunks[C] W");
        check(saved.get("future").isJsonNull() && old.get("futureRole").isJsonNull(), "Discarded unknown settings");
        check(!groups.has("minecraft:chunk_source"), "Toggle promoted the legacy fallback to an override");
        old.addProperty("key", "#123456");
        Files.writeString(file, saved.toString());
        ClearF3Config.load(root);
        check(ClearF3Config.color(chunks, client, KEY) == 0xFF123456, "Ignored an edit made after downgrading");
        ClearF3Config.resetColor(chunks, client, KEY);

        var heightmaps = DebugGroups.HEIGHTMAP;
        var surface = DebugRowCatalog.remember(heightmaps, new DebugRow(Component.translatable(
            "clear_f3.row.client_heightmap", Component.translatable("clear_f3.heightmap.world_surface")), Component.empty()));
        check(ClearF3Config.color(heightmaps, surface, VALUE) == 0x80AABBCC, "Missing aggregate heightmap color");
        check(!ClearF3Config.hasColor(heightmaps, surface, VALUE), "Inherited color marked as explicit");
        ClearF3Config.setColor(heightmaps, surface, VALUE, 0);
        ClearF3Config.load(root);
        check(ClearF3Config.color(heightmaps, surface, VALUE) == 0, "Explicit transparent color lost precedence");
        ClearF3Config.resetColors(heightmaps, surface);
        ClearF3Config.load(root);
        check(ClearF3Config.color(heightmaps, surface, VALUE) == 0x80AABBCC, "Reset did not restore inheritance");
        check(!ClearF3Config.hasColor(chunks, client, KEY), "Removed legacy alias returned after reload");
        var spawns = DebugGroups.SPAWN_COUNTS;
        check(ClearF3Config.color(spawns, entry("spawnable_chunks"), KEY) == 0xFFABCDEF, "Missing spawn color");
        check(ClearF3Config.appliedColor(spawns, entry("spawnable_chunks"), VALUE) == null, "Key leaked into value");
    }

    private static void verifyWorldChange() {
        var group = DebugGroups.MISC;
        var custom = DebugRowCatalog.remember(group, new DebugRow(Component.literal("My mod"), Component.empty()));
        var translated = DebugRowCatalog.remember(group, new DebugRow(Component.translatable("other.mod"), Component.empty()));
        ClearF3Config.setColor(group, custom, VALUE, 0);
        for (int i = 0; i < 1000; i++) {
            DebugRowCatalog.remember(group, new DebugRow(Component.literal("Entity " + i), Component.empty()));
        }
        DebugRowCatalog.clearTransientLabels();
        var kept = DebugRowCatalog.rows(group);
        check(kept.contains(custom) && kept.contains(translated), "World change removed a stable or edited row");
        check(kept.stream().noneMatch(row -> row.id().startsWith("literal:Entity ")), "Stale entity rows survived");
        ClearF3Config.resetColors(group, custom);
        DebugRowCatalog.clearTransientLabels();
        check(!DebugRowCatalog.rows(group).contains(custom), "Reset no longer released the literal row");
    }

    private static void verifyBackup(Path root, Path file) throws IOException {
        String invalid = "{\"colors\":[]}";
        Files.writeString(file, invalid);
        ClearF3Config.load(root);
        check(Files.readString(file).equals(invalid), "Loading changed an unreadable config");
        ClearF3Config.toggle();
        ClearF3Config.toggle();
        try (var files = Files.list(file.getParent())) {
            var backups = files.filter(path -> path.toString().endsWith(".bak")).toList();
            check(backups.size() == 1 && Files.readString(backups.get(0)).equals(invalid), "Expected one original backup");
            Files.delete(backups.get(0));
        }
    }

    private static DebugRowCatalog.Entry entry(String name) {
        return new DebugRowCatalog.Entry("clear_f3.row." + name, Component.literal(name), true);
    }

    private static void check(boolean condition, String problem) {
        if (!condition) throw new AssertionError(problem);
    }
}
