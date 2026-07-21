package cn.minekuai.villagercontrol;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

final class VillagerControlCommand implements CommandExecutor, TabCompleter {
    private static final String PERMISSION = "villagercontrol.admin";

    private final VillagerControlPlugin plugin;
    private final VillagerManager manager;

    VillagerControlCommand(VillagerControlPlugin plugin, VillagerManager manager) {
        this.plugin = plugin;
        this.manager = manager;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission(PERMISSION)) {
            send(sender, "&c你没有权限使用此命令。");
            return true;
        }

        String subcommand = args.length == 0 ? "help" : args[0].toLowerCase(Locale.ROOT);
        return switch (subcommand) {
            case "help" -> showHelp(sender);
            case "status" -> showStatus(sender);
            case "inspect" -> inspect(sender);
            case "report" -> report(sender, args);
            case "scan" -> scan(sender);
            case "reload" -> reload(sender);
            case "restoreall" -> restoreAll(sender);
            case "resume" -> resume(sender);
            case "thaw" -> thaw(sender, args);
            case "unexempt" -> unexempt(sender, args);
            default -> {
                send(sender, "&c未知子命令。使用 &f/" + label + " help &c查看帮助。");
                yield true;
            }
        };
    }

    private boolean showHelp(CommandSender sender) {
        send(sender, "&6VillagerControl 管理命令");
        send(sender, "&e/vlimit status &7- 查看当前配置与已加载村民数量");
        send(sender, "&e/vlimit inspect &7- 查看你附近 48 格的村民密度");
        send(sender, "&e/vlimit report [世界] &7- 查看村民最多的已加载区块");
        send(sender, "&e/vlimit scan &7- 立即扫描并冻结符合条件的交易村民");
        send(sender, "&e/vlimit reload &7- 重载配置并重新扫描");
        send(sender, "&e/vlimit thaw [半径] &7- 恢复并豁免附近由本插件冻结的村民");
        send(sender, "&e/vlimit unexempt [半径] &7- 取消附近手动豁免并重新接管");
        send(sender, "&e/vlimit restoreall &7- 暂停插件并恢复全部已加载村民");
        send(sender, "&e/vlimit resume &7- 取消暂停并重新扫描");
        return true;
    }

    private boolean showStatus(CommandSender sender) {
        ControlSettings settings = manager.settings();
        VillagerManager.ScanResult result = manager.snapshotLoaded();
        send(sender, "&6VillagerControl v" + plugin.getPluginMeta().getVersion()
                + (manager.isPaused() ? " &c[已暂停]" : " &a[运行中]"));
        send(sender, "&7启用世界: &f" + String.join(", ", settings.enabledWorlds()));
        send(sender, "&7限制: &f水平 " + format(settings.radius()) + " 格 / 总数 "
                + settings.maxTotal() + " / 正常 AI " + settings.maxActive());
        send(sender, "&7已加载普通村民: &f" + result.total()
                + " &7| 正常 AI: &f" + result.active()
                + " &7| 已交易: &f" + result.traded()
                + " &7| 本插件冻结: &f" + result.frozen()
                + " &7| 补货唤醒: &f" + result.restockAwake()
                + " &7| Citizens: &f" + result.citizensNpcs());
        send(sender, "&7补货: " + (settings.restockEnabled()
                ? "&a原版 AI 唤醒 &7(每个游戏日最多 " + settings.maxRestocksPerDay() + " 次)"
                : "&c关闭"));
        return true;
    }

    private boolean inspect(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            send(sender, "&c控制台没有位置，请进入游戏后执行此命令。");
            return true;
        }
        if (!manager.isManagedWorld(player.getWorld())) {
            send(sender, "&e当前世界不在插件启用列表中。");
            return true;
        }
        VillagerPolicy.Density density = manager.countNearby(player.getLocation(), null);
        send(sender, "&7附近 &f" + format(manager.settings().radius()) + " &7格: 普通村民 &f"
                + density.total() + "/" + manager.settings().maxTotal()
                + " &7| 正常 AI &f" + density.active() + "/" + manager.settings().maxActive());
        return true;
    }

    private boolean report(CommandSender sender, String[] args) {
        String world = args.length >= 2 ? args[1] : null;
        List<VillagerManager.ChunkReport> rows = manager.createChunkReport(world, 10);
        if (rows.isEmpty()) {
            send(sender, "&e没有找到符合条件的已加载普通村民。");
            return true;
        }
        send(sender, "&6已加载村民热点（按区块统计）:");
        int index = 1;
        for (VillagerManager.ChunkReport row : rows) {
            send(sender, "&e" + index++ + ". &f" + row.world()
                    + " &7坐标 &f" + row.centerX() + ", " + row.centerZ()
                    + " &7- 总数 &f" + row.total()
                    + " &7/ AI &f" + row.active()
                    + " &7/ 冻结 &f" + row.frozen());
        }
        return true;
    }

    private boolean scan(CommandSender sender) {
        VillagerManager.ScanResult result = manager.scanLoaded();
        send(sender, "&a扫描完成。&7普通村民 &f" + result.total()
                + "&7，新增冻结 &f" + result.newlyFrozen()
                + "&7，当前本插件冻结 &f" + result.frozen()
                + "&7，Citizens 豁免 &f" + result.citizensNpcs() + "&7。");
        return true;
    }

    private boolean reload(CommandSender sender) {
        try {
            VillagerManager.ScanResult result = plugin.reloadPluginSettings();
            send(sender, "&a配置已重载。&7本次新增冻结 &f" + result.newlyFrozen() + "&7 只村民。");
        } catch (RuntimeException exception) {
            plugin.getLogger().severe("Failed to reload VillagerControl: " + exception.getMessage());
            send(sender, "&c重载失败，旧配置继续生效。请查看控制台错误。");
        }
        return true;
    }

    private boolean restoreAll(CommandSender sender) {
        int restored = manager.pauseAndRestoreAll();
        send(sender, "&e插件已暂停，并恢复 &f" + restored + " &e只由本插件冻结的已加载村民。");
        send(sender, "&7若要卸载插件，现在请完整停服后删除 JAR；继续使用请输入 &f/vlimit resume&7。");
        return true;
    }

    private boolean resume(CommandSender sender) {
        VillagerManager.ScanResult result = manager.resumeAndScan();
        send(sender, "&a插件已恢复运行。&7重新冻结 &f" + result.newlyFrozen() + " &7只交易村民。");
        return true;
    }

    private boolean thaw(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            send(sender, "&c此命令必须由游戏内玩家执行。");
            return true;
        }
        double radius = parseRadius(sender, args);
        if (Double.isNaN(radius)) {
            return true;
        }
        int changed = manager.thawNearby(player.getLocation(), radius);
        send(sender, "&e已恢复并手动豁免附近 &f" + changed + " &e只本插件管理的村民。");
        return true;
    }

    private boolean unexempt(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            send(sender, "&c此命令必须由游戏内玩家执行。");
            return true;
        }
        double radius = parseRadius(sender, args);
        if (Double.isNaN(radius)) {
            return true;
        }
        int changed = manager.removeNearbyExemptions(player.getLocation(), radius);
        send(sender, "&a已取消附近 &f" + changed + " &a只村民的手动豁免。");
        return true;
    }

    private double parseRadius(CommandSender sender, String[] args) {
        if (args.length < 2) {
            return 16.0;
        }
        try {
            double radius = Double.parseDouble(args[1]);
            if (!Double.isFinite(radius) || radius < 1.0 || radius > 128.0) {
                send(sender, "&c半径必须是 1 到 128 之间的数字。");
                return Double.NaN;
            }
            return radius;
        } catch (NumberFormatException exception) {
            send(sender, "&c半径必须是数字。");
            return Double.NaN;
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!sender.hasPermission(PERMISSION)) {
            return List.of();
        }
        if (args.length == 1) {
            return filterPrefix(
                    List.of("help", "status", "inspect", "report", "scan", "reload", "thaw", "unexempt", "restoreall", "resume"),
                    args[0]
            );
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("report")) {
            List<String> worlds = plugin.getServer().getWorlds().stream()
                    .filter(manager::isManagedWorld)
                    .map(world -> world.getName())
                    .toList();
            return filterPrefix(worlds, args[1]);
        }
        if (args.length == 2
                && (args[0].equalsIgnoreCase("thaw") || args[0].equalsIgnoreCase("unexempt"))) {
            return filterPrefix(List.of("8", "16", "32", "48"), args[1]);
        }
        return List.of();
    }

    private static List<String> filterPrefix(List<String> values, String prefix) {
        String normalized = prefix.toLowerCase(Locale.ROOT);
        List<String> matches = new ArrayList<>();
        for (String value : values) {
            if (value.toLowerCase(Locale.ROOT).startsWith(normalized)) {
                matches.add(value);
            }
        }
        return matches;
    }

    private static void send(CommandSender sender, String message) {
        sender.sendMessage(VillagerManager.color("&8[&6村民限制&8] &r" + message));
    }

    private static String format(double value) {
        return value == Math.rint(value) ? Integer.toString((int) value) : Double.toString(value);
    }
}
