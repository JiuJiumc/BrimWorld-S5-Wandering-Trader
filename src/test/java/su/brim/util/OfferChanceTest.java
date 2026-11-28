package su.brim.util;

import java.util.List;
import java.util.Random;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class OfferChanceTest {
    record Offer(String item) { }
    Offer target = new Offer("dripstone");
    Offer other = new Offer("other");
    List<Offer> apply(List<Offer> list, double percent) {
        return OfferChance.apply(list, o -> o.item.equals("dripstone"), percent, new Random(42), () -> target);
    }
    @Test void zeroRemovesAllTargetOffersAndPreservesOtherIdentity() {
        var result = apply(List.of(target, other, target), 0);
        assertEquals(List.of(other), result); assertSame(other, result.getFirst());
    }
    @Test void hundredPreservesFirstTargetAndRemovesDuplicate() {
        var first = new Offer("dripstone");
        var result = apply(List.of(first, other, target), 100);
        assertEquals(2, result.size()); assertSame(first, result.getFirst()); assertSame(other, result.get(1));
    }
    @Test void hundredAddsOnlyWhenMissing() {
        assertEquals(List.of(other, target), apply(List.of(other), 100));
        var calls = new AtomicInteger();
        OfferChance.apply(List.of(target), o -> true, 100, new Random(), () -> { calls.incrementAndGet(); return target; });
        assertEquals(0, calls.get());
    }
    @Test void fiftyIsIndependentOfOriginalPresence() {
        for (var source : List.of(List.of(other), List.of(other, target))) {
            var random = new Random(25); int included = 0;
            for (int i = 0; i < 100_000; i++) {
                var result = OfferChance.apply(source, o -> o.item.equals("dripstone"), 50, random, () -> target);
                assertSame(other, result.getFirst());
                if (result.contains(target)) included++;
                assertTrue(result.size() <= 2);
            }
            assertTrue(included > 49_000 && included < 51_000, "实际=" + included);
        }
    }
    @Test void rejectsInvalidProbability() {
        for (double value : new double[]{-1, 101, Double.NaN, Double.POSITIVE_INFINITY}) {
            assertThrows(IllegalArgumentException.class, () -> apply(List.of(other), value));
        }
    }
}
