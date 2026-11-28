package su.brim;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Level;
import org.bukkit.Material;
import org.bukkit.Registry;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.event.HandlerList;
import org.bukkit.plugin.java.JavaPlugin;
import su.brim.command.WanderingTraderCommand;
import su.brim.config.TradeConfig;
import su.brim.config.TradeSnapshot;
import su.brim.listener.WanderingTraderListener;
import su.brim.util.TaskScheduler;

public final class WanderingTraderPlugin extends JavaPlugin {
    private static volatile WanderingTraderPlugin instance;
    private final AtomicBoolean reloading = new AtomicBoolean();
    private volatile boolean active;
    private TradeConfig tradeConfig;
    private TaskScheduler scheduler;
    private Path configFile;
    private final Object lifecycle = new Object();
    @Override public void onEnable() {
        instance = this;
        scheduler = new TaskScheduler(this);
        saveDefaultConfig();
        configFile = getDataFolder().toPath().resolve("config.yml");
        // 启动时捕获只读信息，异步解析不访问服务端注册表。
        Map<String, TradeConfig.ItemSpec> materials = new HashMap<>();
        for (Material material : Material.values()) {
            if (material.isItem() && !material.isAir() && !material.isLegacy()) {
                materials.put(material.name(), new TradeConfig.ItemSpec(material, material.getMaxStackSize()));
            }
        }
        Map<String, Enchantment> enchantments = new HashMap<>();
        for (Enchantment enchantment : Registry.ENCHANTMENT) enchantments.put(enchantment.getKey().toString(), enchantment);
        tradeConfig = new TradeConfig(materials, enchantments);
        try { tradeConfig.publish(tradeConfig.read(configFile)); }
        catch (Exception error) {
            getLogger().log(Level.SEVERE, "配置无效，插件未启用：" + error.getMessage());
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        active = true;
        getServer().getPluginManager().registerEvents(new WanderingTraderListener(this), this);
        PluginCommand command = getCommand("wanderingtrader");
        if (command != null) {
            WanderingTraderCommand executor = new WanderingTraderCommand(this);
            command.setExecutor(executor);
            command.setTabCompleter(executor);
        }
        getLogger().info("流浪商人已启用，载入 " + tradeConfig.getAllTrades().size() + " 项交易。");
    }
    @Override public void onDisable() {
        synchronized (lifecycle) {
            active = false;
            if (tradeConfig != null) tradeConfig.publish(new TradeSnapshot(0, 0, false, java.util.List.of()));
        }
        if (scheduler != null) scheduler.cancelAll();
        HandlerList.unregisterAll(this);
        reloading.set(false);
        if (instance == this) instance = null;
    }
    public static WanderingTraderPlugin getInstance() { return instance; }
    public TradeConfig getTradeConfig() { return tradeConfig; }
    public TaskScheduler scheduler() { return scheduler; }
    public boolean active() { return active; }
    public void reloadTradeConfig() { reloadTradeConfig(getServer().getConsoleSender()); }
    public void reloadTradeConfig(CommandSender sender) {
        if (!active) return;
        if (!reloading.compareAndSet(false, true)) {
            sender.sendMessage("§e配置正在重载，请稍候。");
            return;
        }
        sender.sendMessage("§e正在读取并检查配置……");
        try {
            scheduler.async(() -> {
                String message;
                try {
                    TradeSnapshot next = tradeConfig.read(configFile);
                    synchronized (lifecycle) {
                        if (!active) return;
                        tradeConfig.publish(next);
                    }
                    message = "§a配置重载成功，共 " + next.trades().size() + " 项交易。";
                } catch (Exception error) {
                    message = "§c配置重载失败，继续使用原配置：" + error.getMessage();
                    getLogger().warning(message.substring(2));
                } finally { reloading.set(false); }
                String reply = message;
                if (active) {
                    try { scheduler.reply(sender, () -> { if (active) sender.sendMessage(reply); }); }
                    catch (RuntimeException error) { if (active) getLogger().warning("无法返回重载结果：" + error.getMessage()); }
                }
            });
        } catch (RuntimeException error) {
            reloading.set(false);
            if (active) sender.sendMessage("§c无法提交配置重载任务。");
        }
    }
}
