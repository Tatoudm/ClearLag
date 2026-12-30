package fr.tatoudm.clearlag;

import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.EntityType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ClearLagConfigTest {
    @TempDir
    Path directory;

    @BeforeAll
    static void loadRegistries() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void defaultFileIsCreatedAndFullyValid() throws IOException {
        Path file = directory.resolve("clearlag").resolve("config.yml");
        ClearLagConfig config = ClearLagConfig.load(file);
        assertTrue(Files.exists(file));
        assertEquals(List.of(), config.findProblems(EntityCleaner::isKnownType));
        assertEquals(600, config.clearIntervalSeconds());
        assertEquals(List.of(60, 30, 10, 5), config.warningSeconds());
        assertEquals(600, config.minimumAgeTicks());
        assertTrue(config.isEntityTypeEnabled("ITEM"));
        assertTrue(config.isEntityTypeEnabled("EXPERIENCE_ORB"));
        assertFalse(config.isEntityTypeEnabled("ARROW"));
        assertFalse(config.isEntityTypeEnabled("ZOMBIE"));
    }

    @Test
    void existingFileIsKept() throws IOException {
        Path file = directory.resolve("config.yml");
        Files.writeString(file, "clear-interval-seconds: 42");
        assertEquals(42, ClearLagConfig.load(file).clearIntervalSeconds());
        assertEquals("clear-interval-seconds: 42", Files.readString(file));
    }

    @Test
    void invalidYamlIsRejected() {
        assertThrows(IOException.class, () -> ClearLagConfig.parse("warnings: [1, 2"));
        assertThrows(IOException.class, () -> ClearLagConfig.parse("\tkey: value"));
        assertThrows(IOException.class, () -> ClearLagConfig.parse("just text"));
    }

    @Test
    void unusualYamlNeverCrashes() {
        assertThrows(IOException.class, () -> ClearLagConfig.parse("a: &a { b: *a }"));
        assertThrows(IOException.class, () -> ClearLagConfig.parse("a: !!int abc"));
    }

    @Test
    void otherEncodingsAreAccepted() throws IOException {
        Path file = directory.resolve("config.yml");
        Files.write(file, "messages: { time: 'pr\u00e9vu' }".getBytes(StandardCharsets.ISO_8859_1));
        assertTrue(ClearLagConfig.load(file).message("time", "").startsWith("pr"));
        Files.writeString(file, "\ufeffclear-interval-seconds: 42");
        assertEquals(42, ClearLagConfig.load(file).clearIntervalSeconds());
    }

    @Test
    void intervalLimits() throws IOException {
        long year = ClearLagConfig.MAX_INTERVAL_SECONDS;
        checkInterval("0", 0, 0);
        checkInterval("0.5", 1, 0);
        checkInterval("1", 1, 0);
        checkInterval(Long.toString(year), year, 0);
        checkInterval(Long.toString(year + 1), year, 1);
        checkInterval("99999999999999999999", year, 1);
        checkInterval("-5", 600, 1);
        checkInterval(".nan", 600, 1);
    }

    private static void checkInterval(String value, long expected, int problems) throws IOException {
        ClearLagConfig config = ClearLagConfig.parse("clear-interval-seconds: " + value);
        assertEquals(expected, config.clearIntervalSeconds(), value);
        assertEquals(problems, config.findProblems(EntityCleaner::isKnownType).size(), value);
    }

    @Test
    void misplacedRulesAreReported() throws IOException {
        ClearLagConfig config = ClearLagConfig.parse("entity-types: { ITEM: true, OAK_BOAT: { enabled: true } }");
        assertEquals(2, config.findProblems(EntityCleaner::isKnownType).size());
    }

    @Test
    void emptyConfigRemovesNothing() throws IOException {
        ClearLagConfig config = ClearLagConfig.parse("");
        assertFalse(config.isEntityTypeEnabled("ITEM"));
        assertTrue(config.protection("ignore-named"));
        assertEquals(List.of(60, 30, 10, 5), config.warningSeconds());
    }

    @Test
    void mistakesAreReported() throws IOException {
        ClearLagConfig config = ClearLagConfig.parse("""
                clear-interval-seconds: soon
                protections: { ignore-named: maybe }
                entity-types:
                  ITEMS: { enabled: true }
                  ARROW: { enabled: 'true' }
                vehicle-types:
                  boats: { empty: { enabled: 1 } }
                """);
        assertEquals(5, config.findProblems(EntityCleaner::isKnownType).size());
        assertEquals(600, config.clearIntervalSeconds());
    }

    @Test
    void vehicleRules() throws IOException {
        ClearLagConfig config = ClearLagConfig.parse("""
                vehicle-types:
                  boats: { empty: { enabled: true } }
                  minecarts:
                    MINECART: { occupied: { enabled: true } }
                    TNT_MINECART: { empty: { enabled: true } }
                """);
        assertTrue(config.isVehicleEnabled(VehicleRule.of("MINECART", true)));
        assertFalse(config.isVehicleEnabled(VehicleRule.of("MINECART", false)));
        assertTrue(config.isVehicleEnabled(VehicleRule.of("TNT_MINECART", false)));
        assertNull(VehicleRule.of("TNT_MINECART", true));
        assertNull(VehicleRule.of("ITEM", false));

        int boats = 0;
        int chestBoats = 0;
        for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
            String name = EntityCleaner.typeName(type);
            if (!name.contains("BOAT") && !name.contains("RAFT")) continue;
            VehicleRule rule = VehicleRule.of(name, false);
            assertNotNull(rule, name);
            assertEquals(name.contains("CHEST") ? "chest-boats" : "boats", rule.group(), name);
            assertEquals(!name.contains("CHEST"), config.isVehicleEnabled(rule), name);
            if (name.contains("CHEST")) chestBoats++; else boats++;
        }
        assertTrue(boats > 0);
        assertEquals(boats, chestBoats);
    }
}
