package su.brim.config;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.enchantments.Enchantment;
import su.brim.model.Trade;

/** 文件与YAML解析使用独立对象；只在全部校验成功后发布。 */
public final class TradeConfig {
    public static final int MAX_CONFIG_BYTES = 2 * 1024 * 1024;
    private final AtomicReference<TradeSnapshot> current = new AtomicReference<>(
            new TradeSnapshot(0, 0, false, List.of()));
    private final Map<String, ItemSpec> materials;
    private final Map<String, Enchantment> enchantments;
    public record ItemSpec(Material material, int maxStackSize) { }
    public TradeConfig(Map<String, ItemSpec> materials, Map<String, Enchantment> enchantments) {
        this.materials = Map.copyOf(materials);
        this.enchantments = Map.copyOf(enchantments);
    }
    public TradeSnapshot snapshot() { return current.get(); }
    public void publish(TradeSnapshot snapshot) { current.set(snapshot); }
    public List<Trade> getAllTrades() { return snapshot().trades(); }
    public int getMinTrades() { return snapshot().minTrades(); }
    public int getMaxTrades() { return snapshot().maxTrades(); }
    public boolean isReplaceAllTrades() { return snapshot().replaceAllTrades(); }

    public TradeSnapshot read(Path file) throws IOException, InvalidConfigurationException {
        byte[] bytes;
        try (InputStream input = Files.newInputStream(file)) { bytes = input.readNBytes(MAX_CONFIG_BYTES + 1); }
        if (bytes.length > MAX_CONFIG_BYTES) throw new IllegalArgumentException("config.yml 不得超过2MiB");
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.loadFromString(new String(bytes, StandardCharsets.UTF_8));
        return parse(yaml);
    }
    public TradeSnapshot parse(ConfigurationSection yaml) {
        int min = integer(yaml, "settings.min-trades", 5, 0, 64);
        int max = integer(yaml, "settings.max-trades", 8, min, 64);
        boolean replace = bool(yaml, "settings.replace-all-trades", true);
        ConfigurationSection definitions = yaml.getConfigurationSection("trades");
        if (definitions == null) throw new IllegalArgumentException("trades 必须为商品配置列表");
        if (definitions.getKeys(false).size() > 1024) throw new IllegalArgumentException("商品定义不得超过1024项");
        List<Trade> trades = new ArrayList<>();
        for (String id : definitions.getKeys(false)) {
            ConfigurationSection section = definitions.getConfigurationSection(id);
            if (section == null) throw new IllegalArgumentException("trades." + id + " 必须为配置段");
            try {
                if (!bool(section, "enabled", true)) continue;
                ItemSpec result = item(section, "result.material", null);
                ItemSpec cost = item(section, "cost.material", "DIAMOND");
                int resultAmount = integer(section, "result.amount", 1, 1, result.maxStackSize());
                int costAmount = integer(section, "cost.amount", 1, 1, cost.maxStackSize());
                ItemSpec second = null;
                int secondAmount = 0;
                if (section.contains("second-cost")) {
                    second = item(section, "second-cost.material", null);
                    secondAmount = integer(section, "second-cost.amount", 1, 1, second.maxStackSize());
                }
                int uses = integer(section, "max-uses", 3, 1, 1_000_000);
                int weight = integer(section, "weight", 10, 0, 1_000_000_000);
                Map<Enchantment, Integer> enchants = new HashMap<>();
                if (section.contains("enchantments")) {
                    ConfigurationSection ench = section.getConfigurationSection("enchantments");
                    if (ench == null) throw new IllegalArgumentException("enchantments 必须为配置段");
                    for (String key : ench.getKeys(false)) {
                        String normalized = key.toLowerCase(Locale.ROOT);
                        if (!normalized.contains(":")) normalized = "minecraft:" + normalized;
                        Enchantment enchantment = enchantments.get(normalized);
                        if (enchantment == null) throw new IllegalArgumentException("未知附魔 " + key);
                        enchants.put(enchantment, integer(ench, key, 1, 1, 255));
                    }
                    if (!enchants.isEmpty() && result.material() != Material.ENCHANTED_BOOK) {
                        throw new IllegalArgumentException("enchantments 当前仅支持附魔书");
                    }
                }
                trades.add(new Trade(id, result.material(), resultAmount, cost.material(), costAmount,
                        second == null ? null : second.material(), secondAmount, uses, weight, true, enchants));
            } catch (IllegalArgumentException error) {
                throw new IllegalArgumentException("trades." + id + ": " + error.getMessage(), error);
            }
        }
        if (min > 0 && trades.stream().noneMatch(trade -> trade.getWeight() > 0)) {
            throw new IllegalArgumentException("min-trades 大于0时至少需要一个正权重商品");
        }
        boolean enabled = bool(yaml, "vanilla-trades.pointed-dripstone.enabled", false);
        Object chance = yaml.get("vanilla-trades.pointed-dripstone.chance-percent", 50);
        if (!(chance instanceof Number number) || !Double.isFinite(number.doubleValue())
                || number.doubleValue() < 0 || number.doubleValue() > 100) {
            throw new IllegalArgumentException("vanilla-trades.pointed-dripstone.chance-percent 必须为0～100的数字");
        }
        var rule = new DripstoneRule(enabled, ((Number) chance).doubleValue(),
                integer(yaml, "vanilla-trades.pointed-dripstone.emerald-cost", 1, 1, 64),
                integer(yaml, "vanilla-trades.pointed-dripstone.amount", 2, 1, 64),
                integer(yaml, "vanilla-trades.pointed-dripstone.max-uses", 5, 1, 1_000_000));
        return new TradeSnapshot(min, max, replace, trades, rule);
    }
    private ItemSpec item(ConfigurationSection section, String key, String fallback) {
        Object raw = section.get(key, fallback);
        if (!(raw instanceof String value)) throw new IllegalArgumentException(key + " 必须填写物品材质");
        String normalized = value.toUpperCase(Locale.ROOT);
        if (normalized.startsWith("MINECRAFT:")) normalized = normalized.substring(10);
        ItemSpec spec = materials.get(normalized);
        if (spec == null) throw new IllegalArgumentException(key + " 不是有效物品材质: " + value);
        return spec;
    }
    private static int integer(ConfigurationSection section, String key, int fallback, int min, int max) {
        Object value = section.get(key, fallback);
        if (!(value instanceof Integer || value instanceof Long)) throw new IllegalArgumentException(key + " 必须为整数");
        long number = ((Number) value).longValue();
        if (number < min || number > max) throw new IllegalArgumentException(key + " 范围应为 " + min + "～" + max);
        return (int) number;
    }
    private static boolean bool(ConfigurationSection section, String key, boolean fallback) {
        Object value = section.get(key, fallback);
        if (!(value instanceof Boolean result)) throw new IllegalArgumentException(key + " 必须为 true 或 false");
        return result;
    }
}
