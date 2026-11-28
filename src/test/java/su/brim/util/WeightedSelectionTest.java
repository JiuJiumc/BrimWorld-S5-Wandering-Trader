package su.brim.util;

import java.time.Duration;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class WeightedSelectionTest {
    record Entry(int id, long weight) { }
    @Test void respectsBoundsAndNeverDuplicates() {
        var source = List.of(new Entry(1, 5), new Entry(2, 10), new Entry(3, 0), new Entry(4, 20));
        var random = new Random(42);
        for (int i = 0; i < 10_000; i++) {
            var result = WeightedSelection.select(source, Entry::weight, 1, 64, random);
            assertTrue(result.size() >= 1 && result.size() <= 3);
            assertEquals(result.size(), new HashSet<>(result).size());
            assertTrue(result.stream().allMatch(e -> e.weight > 0));
        }
    }
    @Test void cumulativeWeightsPreserveDistribution() {
        var source = List.of(new Entry(1, 1), new Entry(2, 3));
        var random = new Random(42);
        int first = 0;
        for (int i = 0; i < 100_000; i++) {
            if (WeightedSelection.select(source, Entry::weight, 1, 1, random).getFirst().id == 1) first++;
        }
        assertTrue(first > 24_000 && first < 26_000, "1:3权重应接近25%:75%，实际=" + first);
    }
    @Test void hugeWeightsDoNotExpandIntoBillionsOfEntries() {
        var source = List.of(new Entry(1, 1_000_000_000), new Entry(2, 1_000_000_000), new Entry(3, 1_000_000_000));
        assertTimeout(Duration.ofSeconds(3), () -> {
            for (int i = 0; i < 20_000; i++) {
                assertEquals(3, WeightedSelection.select(source, Entry::weight, 3, 3, new Random(i)).size());
            }
        });
    }
    @Test void zeroEmptyAndInvalidBoundsAreHandled() {
        assertTrue(WeightedSelection.select(List.<Entry>of(), Entry::weight, 0, 0, new Random()).isEmpty());
        assertTrue(WeightedSelection.select(List.of(new Entry(1, 0)), Entry::weight, 1, 1, new Random()).isEmpty());
        assertThrows(IllegalArgumentException.class, () -> WeightedSelection.select(List.<Entry>of(), Entry::weight, -1, 2, new Random()));
        assertThrows(IllegalArgumentException.class, () -> WeightedSelection.select(List.<Entry>of(), Entry::weight, 3, 2, new Random()));
        assertThrows(IllegalArgumentException.class, () -> WeightedSelection.select(List.<Entry>of(), Entry::weight, 0, Integer.MAX_VALUE, new Random()));
    }
}
