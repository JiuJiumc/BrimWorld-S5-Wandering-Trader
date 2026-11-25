package su.brim.config;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import static org.junit.jupiter.api.Assertions.*;

class TradeConfigTest {
    @TempDir Path temp;
    private TradeConfig config() {
        return new TradeConfig(Map.of("DIRT", new TradeConfig.ItemSpec(Material.DIRT, 64),
                "DIAMOND", new TradeConfig.ItemSpec(Material.DIAMOND, 64)), Map.of());
    }
    private YamlConfiguration valid() {
        var yaml = new YamlConfiguration();
        yaml.set("settings.min-trades", 1);
        yaml.set("settings.max-trades", 2);
        yaml.set("trades.test.result.material", "DIRT");
        return yaml;
    }
    @ParameterizedTest
    @ValueSource(strings={"settings.min-trades", "settings.max-trades", "trades.test.weight",
            "trades.test.max-uses", "trades.test.result.amount", "trades.test.cost.amount"})
    void rejectsNegativeNumbersWithoutReplacingLiveSnapshot(String key) {
        var manager = config();
        var old = manager.parse(valid());
        manager.publish(old);
        var bad = valid(); bad.set(key, -1);
        assertThrows(IllegalArgumentException.class, () -> manager.publish(manager.parse(bad)));
        assertSame(old, manager.snapshot());
    }
    @ParameterizedTest @ValueSource(strings={"settings.min-trades", "settings.max-trades", "trades.test.weight"})
    void rejectsStringAndFloatNumbers(String key) {
        var yaml = valid(); yaml.set(key, "10");
        assertThrows(IllegalArgumentException.class, () -> config().parse(yaml));
        yaml.set(key, 1.5);
        assertThrows(IllegalArgumentException.class, () -> config().parse(yaml));
    }
    @Test void rejectsRangeOverflowAndInvalidItems() {
        var yaml = valid(); yaml.set("settings.max-trades", Integer.MAX_VALUE);
        assertThrows(IllegalArgumentException.class, () -> config().parse(yaml));
        var reversed = valid(); reversed.set("settings.min-trades", 3);
        assertThrows(IllegalArgumentException.class, () -> config().parse(reversed));
        for (String material : List.of("AIR", "UNKNOWN", "craftengine:coin")) {
            var bad = valid(); bad.set("trades.test.result.material", material);
            assertThrows(IllegalArgumentException.class, () -> config().parse(bad));
        }
    }
    @Test void validatesBooleanCostStackAndEnchantments() {
        for (var pair : List.<Object[]>of(new Object[]{"settings.replace-all-trades", "true"},
                new Object[]{"trades.test.result.amount", 65}, new Object[]{"trades.test.second-cost.material", "UNKNOWN"},
                new Object[]{"trades.test.enchantments.MISSING", 1}, new Object[]{"trades.test.weight", 1_000_000_001})) {
            var bad = valid(); bad.set((String) pair[0], pair[1]);
            assertThrows(IllegalArgumentException.class, () -> config().parse(bad));
        }
    }
    @Test void limitsFileAndTradeCount() throws Exception {
        var manager = config();
        Path oversized = temp.resolve("config.yml");
        Files.write(oversized, new byte[TradeConfig.MAX_CONFIG_BYTES + 1]);
        assertThrows(IllegalArgumentException.class, () -> manager.read(oversized));
        var yaml = valid();
        for (int i = 0; i < 1024; i++) yaml.set("trades.extra" + i + ".enabled", false);
        assertThrows(IllegalArgumentException.class, () -> manager.parse(yaml));
    }
    @Test void invalidYamlDoesNotPublish() throws Exception {
        var manager = config(); var old = manager.parse(valid()); manager.publish(old);
        Path file = temp.resolve("config.yml"); Files.writeString(file, "trades: [");
        assertThrows(Exception.class, () -> manager.publish(manager.read(file)));
        assertSame(old, manager.snapshot());
    }
    @Test void validFileAndZeroWeights() throws Exception {
        var manager = config(); var yaml = valid();
        Path file = temp.resolve("config.yml"); yaml.save(file.toFile());
        assertEquals(1, manager.read(file).trades().size());
        yaml.set("trades.test.weight", 0);
        assertThrows(IllegalArgumentException.class, () -> manager.parse(yaml));
        yaml.set("settings.min-trades", 0);
        assertTrue(manager.parse(yaml).select().isEmpty());
    }
    @Test void concurrentReadersObserveOnlyCompleteImmutableSnapshots() {
        var manager = config(); var first = manager.parse(valid());
        var yaml = valid(); yaml.set("settings.min-trades", 2); yaml.set("settings.max-trades", 3);
        var second = manager.parse(yaml); manager.publish(first);
        CompletableFuture<?> writer = CompletableFuture.runAsync(() -> {
            for (int i = 0; i < 50_000; i++) manager.publish(i % 2 == 0 ? first : second);
        });
        CompletableFuture<?>[] readers = new CompletableFuture<?>[4];
        for (int n = 0; n < readers.length; n++) readers[n] = CompletableFuture.runAsync(() -> {
            for (int i = 0; i < 20_000; i++) {
                var snapshot = manager.snapshot();
                assertTrue(snapshot == first || snapshot == second);
                assertEquals(snapshot.minTrades() + 1, snapshot.maxTrades());
                assertEquals(1, snapshot.select().size());
            }
        });
        writer.join(); CompletableFuture.allOf(readers).join();
        assertThrows(UnsupportedOperationException.class, () -> first.trades().clear());
    }
    @Test void dripstoneDefaultsDisabledForExistingConfigurations() {
        assertFalse(config().parse(valid()).dripstone().enabled());
    }
    @Test void dripstoneAcceptsDecimalAndBoundaries() {
        for (double value : new double[]{0, 50, 12.5, 100}) {
            var yaml = valid();
            yaml.set("vanilla-trades.pointed-dripstone.enabled", true);
            yaml.set("vanilla-trades.pointed-dripstone.chance-percent", value);
            var rule = config().parse(yaml).dripstone();
            assertTrue(rule.enabled()); assertEquals(value, rule.chancePercent());
            assertEquals(1, rule.emeraldCost()); assertEquals(2, rule.amount()); assertEquals(5, rule.maxUses());
        }
    }
    @Test void dripstoneRejectsInvalidProbabilityWithoutPublishing() {
        var manager = config(); var old = manager.parse(valid()); manager.publish(old);
        for (Object bad : new Object[]{-1, 101, Double.NaN, Double.POSITIVE_INFINITY, "50", true}) {
            var yaml = valid(); yaml.set("vanilla-trades.pointed-dripstone.chance-percent", bad);
            assertThrows(IllegalArgumentException.class, () -> manager.publish(manager.parse(yaml)));
            assertSame(old, manager.snapshot());
        }
    }
    @Test void dripstoneRejectsInvalidRecipe() {
        for (String key : List.of("emerald-cost", "amount", "max-uses")) {
            var yaml = valid(); yaml.set("vanilla-trades.pointed-dripstone." + key, 0);
            assertThrows(IllegalArgumentException.class, () -> config().parse(yaml));
        }
    }
}
