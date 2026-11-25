package su.brim.listener;

import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.WanderingTrader;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.inventory.MerchantRecipe;
import org.bukkit.inventory.ItemStack;
import org.bukkit.Material;
import java.util.concurrent.ThreadLocalRandom;
import su.brim.util.OfferChance;
import su.brim.WanderingTraderPlugin;
import su.brim.config.TradeSnapshot;
import su.brim.model.Trade;

/** 每次生成事件建立有限就绪任务链，不维护UUID集合或五秒清理任务。 */
public final class WanderingTraderListener implements Listener {
    private final WanderingTraderPlugin plugin;
    public WanderingTraderListener(WanderingTraderPlugin plugin) { this.plugin = plugin; }
    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onCreatureSpawn(CreatureSpawnEvent event) {
        if (event.getEntityType() != EntityType.WANDERING_TRADER) return;
        WanderingTrader trader = (WanderingTrader) event.getEntity();
        applyWhenReady(trader, 5);
    }

    private void applyWhenReady(WanderingTrader trader, int remaining) {
        plugin.scheduler().atEntity(trader, () -> {
            if (!plugin.active() || trader.isDead()) return;
            if (!trader.isValid()) {
                // 目标26.2在首次实体任务时可能尚未完成注册；最多等待5次，每次至少1 tick。
                if (remaining > 1) applyWhenReady(trader, remaining - 1);
                return;
            }
            TradeSnapshot snapshot = plugin.getTradeConfig().snapshot();
            List<MerchantRecipe> recipes = new ArrayList<>();
            try {
                for (Trade trade : snapshot.select()) recipes.add(trade.toMerchantRecipe());
                if (!snapshot.replaceAllTrades()) recipes.addAll(trader.getRecipes());
                var rule = snapshot.dripstone();
                if (rule.enabled()) {
                    recipes = OfferChance.apply(recipes,
                            recipe -> recipe.getResult().getType() == Material.POINTED_DRIPSTONE,
                            rule.chancePercent(), ThreadLocalRandom.current(), () -> {
                                // 26.2核心数据：1绿宝石换2滴水石锥，库存5；仅在原列表缺少时补入。
                                var recipe = new MerchantRecipe(new ItemStack(Material.POINTED_DRIPSTONE, rule.amount()),
                                        0, rule.maxUses(), true, 0, 0.05f);
                                recipe.addIngredient(new ItemStack(Material.EMERALD, rule.emeraldCost()));
                                return recipe;
                            });
                }
                trader.setRecipes(recipes);
            } catch (RuntimeException error) {
                plugin.getLogger().log(Level.WARNING, "流浪商人交易生成失败，保留原交易", error);
            }
        }, () -> { });
    }
}



