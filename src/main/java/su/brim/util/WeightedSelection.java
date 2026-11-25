package su.brim.util;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToLongFunction;
import java.util.random.RandomGenerator;

/** 不按权重展开列表；空间仅随商品种类增长，抽样不重复。 */
public final class WeightedSelection {
    private WeightedSelection() { }
    public static <T> List<T> select(List<T> source, ToLongFunction<T> weight,
                                    int min, int max, RandomGenerator random) {
        if (min < 0 || max < min || max > 64) throw new IllegalArgumentException("无效抽样数量");
        List<T> available = new ArrayList<>(source.size());
        long total = 0;
        for (T item : source) {
            long value = weight.applyAsLong(item);
            if (value < 0) throw new IllegalArgumentException("权重不能为负数");
            if (value > 0) {
                available.add(item);
                total = Math.addExact(total, value);
            }
        }
        int count = Math.min(available.size(), random.nextInt(min, max + 1));
        List<T> selected = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            long ticket = random.nextLong(total);
            for (int j = 0; j < available.size(); j++) {
                T item = available.get(j);
                long value = weight.applyAsLong(item);
                if (ticket < value) {
                    selected.add(item);
                    available.remove(j);
                    total -= value;
                    break;
                }
                ticket -= value;
            }
        }
        return List.copyOf(selected);
    }
}
