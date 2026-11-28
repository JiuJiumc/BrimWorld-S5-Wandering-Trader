package su.brim.util;

import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

/** 检测只在构造时执行一次；所有调度使用编译期官方API。 */
public final class TaskScheduler {
    private final Plugin plugin;
    private final boolean folia;
    public TaskScheduler(Plugin plugin) {
        this.plugin = plugin;
        boolean detected;
        try {
            Class.forName("io.papermc.paper.threadedregions.RegionizedServer");
            detected = true;
        } catch (ClassNotFoundException error) { detected = false; }
        this.folia = detected;
    }
    public boolean atEntity(Entity entity, Runnable task, Runnable retired) {
        if (folia) return entity.getScheduler().runDelayed(plugin, ignored -> task.run(), retired, 1L) != null;
        Bukkit.getScheduler().runTaskLater(plugin, task, 1L);
        return true;
    }
    public void async(Runnable task) {
        if (folia) Bukkit.getAsyncScheduler().runNow(plugin, ignored -> task.run());
        else Bukkit.getScheduler().runTaskAsynchronously(plugin, task);
    }
    public void reply(CommandSender sender, Runnable task) {
        if (sender instanceof Player player) atEntity(player, task, () -> { });
        else if (folia) Bukkit.getGlobalRegionScheduler().run(plugin, ignored -> task.run());
        else Bukkit.getScheduler().runTask(plugin, task);
    }
    public void cancelAll() {
        if (folia) {
            Bukkit.getAsyncScheduler().cancelTasks(plugin);
            Bukkit.getGlobalRegionScheduler().cancelTasks(plugin);
        } else Bukkit.getScheduler().cancelTasks(plugin);
        // EntityScheduler由服务端在插件停用时取消；回调另有active检查。
    }
}
