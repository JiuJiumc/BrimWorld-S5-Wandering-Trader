package su.brim.command;

import su.brim.WanderingTraderPlugin;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;

import java.util.Collections;
import java.util.List;

/**
 * Command handler for /wanderingtrader command.
 * Folia-compatible: no thread-unsafe operations.
 */
public class WanderingTraderCommand implements CommandExecutor, TabCompleter {

    private final WanderingTraderPlugin plugin;

    public WanderingTraderCommand(WanderingTraderPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("wanderingtrader.admin")) {
            sender.sendMessage("§c你没有使用此命令的权限。");
            return true;
        }

        if (args.length == 0) {
            sendHelp(sender);
            return true;
        }

        switch (args[0].toLowerCase(java.util.Locale.ROOT)) {
            case "reload" -> {
                plugin.reloadTradeConfig(sender);
            }
            case "list" -> {
                sender.sendMessage("§6=== 流浪商人商品 ===");
                var trades = plugin.getTradeConfig().getAllTrades();
                if (trades.isEmpty()) {
                    sender.sendMessage("§c没有已启用的商品。");
                } else {
                    for (var trade : trades) {
                        sender.sendMessage(String.format("§7- §f%s§7: %dx %s，价格 %dx %s (权重: %d)",
                                trade.getId(),
                                trade.getResultAmount(),
                                formatMaterial(trade.getResultMaterial().name()),
                                trade.getCostAmount(),
                                formatMaterial(trade.getCostMaterial().name()),
                                trade.getWeight()));
                    }
                }
            }
            case "info" -> {
                var snapshot = plugin.getTradeConfig().snapshot();
                sender.sendMessage("§6=== 流浪商人信息 ===");
                sender.sendMessage("§7每个商人商品数下限：§f" + snapshot.minTrades());
                sender.sendMessage("§7每个商人商品数上限：§f" + snapshot.maxTrades());
                sender.sendMessage("§7替换原版交易：§f" + snapshot.replaceAllTrades());
                sender.sendMessage("§7已启用商品总数：§f" + snapshot.trades().size());
                sender.sendMessage("§7滴水石锥独立概率：§f" + (snapshot.dripstone().enabled()
                        ? snapshot.dripstone().chancePercent() + "%" : "未启用（沿用原版）"));
            }
            default -> sendHelp(sender);
        }

        return true;
    }

    private void sendHelp(CommandSender sender) {
        sender.sendMessage("§6=== 流浪商人管理 ===");
        sender.sendMessage("§e/wanderingtrader reload §7- 重载并检查配置");
        sender.sendMessage("§e/wanderingtrader list §7- 查看商品列表");
        sender.sendMessage("§e/wanderingtrader info §7- 查看插件信息");
    }

    private String formatMaterial(String material) {
        return material.toLowerCase(java.util.Locale.ROOT).replace("_", " ");
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!sender.hasPermission("wanderingtrader.admin")) {
            return Collections.emptyList();
        }

        if (args.length == 1) {
            return List.of("reload", "list", "info").stream()
                    .filter(s -> s.startsWith(args[0].toLowerCase(java.util.Locale.ROOT)))
                    .toList();
        }

        return Collections.emptyList();
    }
}

