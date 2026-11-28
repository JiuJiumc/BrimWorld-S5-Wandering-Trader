package su.brim.util;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.random.RandomGenerator;

/** 独立决定目标商品入选；非目标配方不复制、不修改，保持顺序。 */
public final class OfferChance {
    private OfferChance() { }
    public static <T> List<T> apply(List<T> source, Predicate<T> target, double percent,
                                   RandomGenerator random, Supplier<T> fallback) {
        if (!Double.isFinite(percent) || percent < 0 || percent > 100)
            throw new IllegalArgumentException("概率必须在0～100之间");
        boolean include = random.nextDouble() < percent / 100.0;
        List<T> result = new ArrayList<>(source.size() + 1);
        boolean found = false;
        for (T offer : source) {
            if (!target.test(offer)) result.add(offer);
            else if (include && !found) { result.add(offer); found = true; }
        }
        if (include && !found) result.add(fallback.get());
        return result;
    }
}
