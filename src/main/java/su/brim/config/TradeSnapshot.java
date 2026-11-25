package su.brim.config;

import java.util.List;
import su.brim.model.Trade;
import su.brim.util.WeightedSelection;

/** 一次生成只读取一份不可变快照，重载不会暴露半成品。 */
public record TradeSnapshot(int minTrades, int maxTrades, boolean replaceAllTrades, List<Trade> trades,
                            DripstoneRule dripstone) {
    public TradeSnapshot(int minTrades, int maxTrades, boolean replaceAllTrades, List<Trade> trades) {
        this(minTrades, maxTrades, replaceAllTrades, trades, DripstoneRule.disabled());
    }
    public TradeSnapshot { trades = List.copyOf(trades); }
    public List<Trade> select() {
        return WeightedSelection.select(trades, Trade::getWeight, minTrades, maxTrades,
                java.util.concurrent.ThreadLocalRandom.current());
    }
}
