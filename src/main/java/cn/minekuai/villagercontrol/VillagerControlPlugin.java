package cn.minekuai.villagercontrol;

import java.util.Objects;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

public final class VillagerControlPlugin extends JavaPlugin {
    private ControlSettings settings;
    private VillagerManager manager;
    private BukkitTask startupScanTask;
    private BukkitTask scanTask;
    private BukkitTask priorityTask;
    private BukkitTask professionTask;
    private BukkitTask restockTask;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        settings = ControlSettings.load(this);
        manager = new VillagerManager(this, settings);

        VillagerListener listener = new VillagerListener(this, manager);
        getServer().getPluginManager().registerEvents(listener, this);

        VillagerControlCommand commandHandler = new VillagerControlCommand(this, manager);
        PluginCommand command = Objects.requireNonNull(
                getCommand("villagercontrol"),
                "villagercontrol command is missing from plugin.yml"
        );
        command.setExecutor(commandHandler);
        command.setTabCompleter(commandHandler);

        scheduleTasks(true);
        getLogger().info("VillagerControl enabled for worlds: " + String.join(", ", settings.enabledWorlds()));
        getLogger().info("Limits: radius=" + settings.radius()
                + ", total=" + settings.maxTotal()
                + ", activeAI=" + settings.maxActive());
    }

    @Override
    public void onDisable() {
        cancelTasks();
        if (manager != null) {
            int restored = manager.restoreAllLoadedForShutdown();
            getLogger().info("Restored " + restored + " loaded villagers managed by VillagerControl.");
        }
    }

    VillagerManager.ScanResult reloadPluginSettings() {
        reloadConfig();
        ControlSettings next = ControlSettings.load(this);
        manager.updateSettings(next);
        settings = next;
        scheduleTasks(false);
        return manager.scanLoaded();
    }

    private void scheduleTasks(boolean includeStartupScan) {
        cancelTasks();
        if (includeStartupScan) {
            startupScanTask = getServer().getScheduler().runTaskLater(
                    this,
                    () -> {
                        VillagerManager.ScanResult result = manager.scanLoaded();
                        if (result.newlyFrozen() > 0) {
                            getLogger().info("Scan froze " + result.newlyFrozen() + " newly traded villagers.");
                        }
                    },
                    20L
            );
        }

        if (settings.scanIntervalTicks() > 0L) {
            scanTask = getServer().getScheduler().runTaskTimer(
                    this,
                    () -> {
                        VillagerManager.ScanResult result = manager.scanLoaded();
                        if (result.newlyFrozen() > 0) {
                            getLogger().info("Scan froze " + result.newlyFrozen() + " newly traded villagers.");
                        }
                    },
                    settings.scanIntervalTicks(),
                    settings.scanIntervalTicks()
            );
        }

        if (settings.agePriorityEnabled()) {
            priorityTask = getServer().getScheduler().runTaskTimer(
                    this,
                    manager::tickPriorityDispatcher,
                    10L,
                    10L
            );
        }

        professionTask = getServer().getScheduler().runTaskTimer(
                this,
                manager::tickProfessionDispatcher,
                includeStartupScan ? 30L : 10L,
                10L
        );

        if (settings.restockEnabled() && settings.maxRestocksPerDay() > 0) {
            restockTask = getServer().getScheduler().runTaskTimer(
                    this,
                    () -> {
                        VillagerManager.RestockTickResult result = manager.tickRestockDispatcher();
                        if (result.awakened() > 0 || result.closed() > 0) {
                            getLogger().fine("Restock AI leases: awakened="
                                    + result.awakened() + ", closed=" + result.closed());
                        }
                    },
                    20L,
                    20L
            );
        }
    }

    private void cancelTasks() {
        if (startupScanTask != null) {
            startupScanTask.cancel();
            startupScanTask = null;
        }
        if (scanTask != null) {
            scanTask.cancel();
            scanTask = null;
        }
        if (priorityTask != null) {
            priorityTask.cancel();
            priorityTask = null;
        }
        if (professionTask != null) {
            professionTask.cancel();
            professionTask = null;
        }
        if (restockTask != null) {
            restockTask.cancel();
            restockTask = null;
        }
    }
}
