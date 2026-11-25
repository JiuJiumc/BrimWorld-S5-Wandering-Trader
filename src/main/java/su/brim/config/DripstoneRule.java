package su.brim.config;

/** 一次商人生成使用一份不可变规则；百分数不是商品池权重。 */
public record DripstoneRule(boolean enabled, double chancePercent, int emeraldCost, int amount, int maxUses) {
    public static DripstoneRule disabled() { return new DripstoneRule(false, 50, 1, 2, 5); }
    public DripstoneRule {
        if (!Double.isFinite(chancePercent) || chancePercent < 0 || chancePercent > 100)
            throw new IllegalArgumentException("滴水石锥概率必须在0～100之间");
        if (emeraldCost < 1 || emeraldCost > 64 || amount < 1 || amount > 64 || maxUses < 1 || maxUses > 1_000_000)
            throw new IllegalArgumentException("滴水石锥价格、数量或库存不合法");
    }
}
