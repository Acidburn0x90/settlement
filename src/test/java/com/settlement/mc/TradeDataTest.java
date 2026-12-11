package com.settlement.mc;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Validates the 26.1 data-driven granary-keeper trade definitions without booting Minecraft.
 */
class TradeDataTest {

    private static Path resourcesRoot() {
        Path dir = Path.of("").toAbsolutePath();
        while (dir != null) {
            Path candidate = dir.resolve("src/main/resources");
            if (Files.isDirectory(candidate)) {
                return candidate;
            }
            dir = dir.getParent();
        }
        return Path.of("src/main/resources");
    }

    @Test
    @DisplayName("every villager trade JSON is well-formed and references vanilla items")
    void tradeFilesAreWellFormed() throws IOException {
        Path root = resourcesRoot().resolve("data/settlement/villager_trade/granary_keeper");
        assertTrue(Files.isDirectory(root), "Missing granary_keeper trade directory");

        int count = 0;
        try (Stream<Path> paths = Files.walk(root)) {
            for (Path file : paths.filter(p -> p.toString().endsWith(".json")).toList()) {
                JsonObject trade = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
                assertTrue(trade.has("gives"), "Missing gives in " + file);
                assertTrue(trade.has("wants"), "Missing wants in " + file);
                assertTrue(trade.getAsJsonObject("gives").get("id").getAsString().startsWith("minecraft:"));
                assertTrue(trade.getAsJsonObject("wants").get("id").getAsString().startsWith("minecraft:"));
                count++;
            }
        }
        assertEquals(5, count);
    }

    @Test
    @DisplayName("trade tags reference existing trade entries and trade sets reference existing tags")
    void tagsAndTradeSetsResolve() throws IOException {
        Path root = resourcesRoot().resolve("data/settlement");
        Set<String> tradeIds = new HashSet<>();
        for (int level = 1; level <= 5; level++) {
            Path dir = root.resolve("villager_trade/granary_keeper/" + level);
            try (Stream<Path> files = Files.list(dir)) {
                for (Path file : files.filter(p -> p.toString().endsWith(".json")).toList()) {
                    String name = file.getFileName().toString().replace(".json", "");
                    tradeIds.add("settlement:granary_keeper/" + level + "/" + name);
                }
            }
        }
        assertEquals(5, tradeIds.size());

        Map<Integer, String> tagHead = new HashMap<>();
        for (int level = 1; level <= 5; level++) {
            Path tagFile = root.resolve("tags/villager_trade/granary_keeper/level_" + level + ".json");
            assertTrue(Files.isRegularFile(tagFile), "Missing tag " + tagFile);
            JsonObject tag = JsonParser.parseString(Files.readString(tagFile)).getAsJsonObject();
            assertTrue(tag.getAsJsonArray("values").size() > 0);
            tag.getAsJsonArray("values").forEach(value ->
                    assertTrue(tradeIds.contains(value.getAsString()), "Unknown trade id " + value));
            tagHead.put(level, "#settlement:granary_keeper/level_" + level);
        }

        for (int level = 1; level <= 5; level++) {
            Path setFile = root.resolve("trade_set/granary_keeper/level_" + level + ".json");
            assertTrue(Files.isRegularFile(setFile), "Missing trade_set " + setFile);
            JsonObject set = JsonParser.parseString(Files.readString(setFile)).getAsJsonObject();
            assertEquals(tagHead.get(level), set.get("trades").getAsString());
            assertEquals("settlement:trade_set/granary_keeper/level_" + level,
                    set.get("random_sequence").getAsString());
        }
    }

    @Test
    @DisplayName("no settlement trade data is registered under the minecraft namespace")
    void vanillaNamespaceUntouched() {
        Path minecraft = resourcesRoot().resolve("data/minecraft");
        assertFalse(Files.exists(minecraft.resolve("villager_trade/granary_keeper")),
                "Settlement trades must never be placed in the minecraft namespace");
        assertTrue(Files.isDirectory(resourcesRoot().resolve("data/settlement")),
                "Settlement trade data should live under data/settlement");
    }

    @Test
    @DisplayName("MC 26.1 client item definition exists for debug_wand")
    void debugWandItemDefinitionExists() throws IOException {
        Path itemDef = resourcesRoot().resolve("assets/settlement/items/debug_wand.json");
        assertTrue(Files.isRegularFile(itemDef), "Missing MC 26.1 client item definition: " + itemDef);
        JsonObject root = JsonParser.parseString(Files.readString(itemDef)).getAsJsonObject();
        JsonObject model = root.getAsJsonObject("model");
        assertEquals("minecraft:model", model.get("type").getAsString());
        assertEquals("settlement:item/debug_wand", model.get("model").getAsString());
    }

    @Test
    @DisplayName("granary_keeper 64x64 villager profession texture exists")
    void granaryKeeperTextureExists() throws IOException {
        Path tex = resourcesRoot().resolve("assets/settlement/textures/entity/villager/profession/granary_keeper.png");
        assertTrue(Files.isRegularFile(tex), "Missing granary_keeper profession texture: " + tex);
        byte[] bytes = Files.readAllBytes(tex);
        assertTrue(bytes.length > 24);
        int width = ((bytes[16] & 0xFF) << 24) | ((bytes[17] & 0xFF) << 16)
                | ((bytes[18] & 0xFF) << 8) | (bytes[19] & 0xFF);
        int height = ((bytes[20] & 0xFF) << 24) | ((bytes[21] & 0xFF) << 16)
                | ((bytes[22] & 0xFF) << 8) | (bytes[23] & 0xFF);
        assertEquals(64, width);
        assertEquals(64, height);
    }
}
