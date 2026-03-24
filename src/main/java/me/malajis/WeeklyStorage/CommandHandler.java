package me.malajis.WeeklyStorage;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;

/**
 * 命令处理器
 */
public class CommandHandler implements CommandExecutor {

    private final Main plugin;

    public CommandHandler(Main plugin) {
        this.plugin = plugin;
    }

    // ============================================================
    // 命令路由
    // ============================================================

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            sendHelp(sender);
            return true;
        }

        switch (args[0].toLowerCase()) {
            // 帮助命令
            case "help":
            case "?":
                sendHelp(sender);
                return true;

            // 玩家命令
            case "store":
                return handleStore(sender);
            case "myrights":
                return handleMyRights(sender);
            case "claim":
                return handleClaim(sender);

            // 管理员命令
            case "open":
                return handleOpen(sender, args);
            case "clear":
                return handleClear(sender, args);
            case "rights":
                return handleRights(sender, args);
            case "reload":
                return handleReload(sender);

            default:
                sendMessage(sender, "unknown-command");
                return true;
        }
    }

    // ============================================================
    // 消息发送辅助方法
    // ============================================================

    private void sendMessage(CommandSender sender, String key) {
        sender.sendMessage(plugin.getMessage(key));
    }

    private void sendMessage(CommandSender sender, String key, String... replacements) {
        String msg = plugin.getMessage(key);
        for (int i = 0; i < replacements.length; i += 2) {
            if (i + 1 < replacements.length) {
                msg = msg.replace("{" + replacements[i] + "}", replacements[i + 1]);
            }
        }
        sender.sendMessage(msg);
    }

    // ============================================================
    // 玩家命令处理
    // ============================================================

    /**
     * 打开纪念品仓库
     */
    private boolean handleStore(CommandSender sender) {
        if (!(sender instanceof Player)) {
            sendMessage(sender, "player-only");
            return true;
        }
        openMemento((Player) sender);
        return true;
    }

    /**
     * 查看我的权益列表
     */
    private boolean handleMyRights(CommandSender sender) {
        if (!(sender instanceof Player)) {
            sendMessage(sender, "player-only");
            return true;
        }
        showMyRights((Player) sender);
        return true;
    }

    /**
     * 领取未领取的权益
     */
    private boolean handleClaim(CommandSender sender) {
        if (!(sender instanceof Player)) {
            sendMessage(sender, "player-only");
            return true;
        }
        claimMyRights((Player) sender);
        return true;
    }

    // ============================================================
    // 管理员命令处理
    // ============================================================

    /**
     * 打开玩家的纪念品仓库
     */
    private boolean handleOpen(CommandSender sender, String[] args) {
        if (!sender.hasPermission("ws.admin")) {
            sendMessage(sender, "no-permission");
            return true;
        }
        if (args.length >= 2) {
            openPlayerMemento(sender, args[1]);
        } else {
            sender.sendMessage("§c用法: /ws open <玩家名>");
        }
        return true;
    }

    /**
     * 清空数据
     */
    private boolean handleClear(CommandSender sender, String[] args) {
        if (!sender.hasPermission("ws.admin")) {
            sendMessage(sender, "no-permission");
            return true;
        }

        if (args.length >= 3 && args[1].equalsIgnoreCase("memento")) {
            clearPlayerMemento(sender, args[2]);
        } else if (args.length >= 2 && args[1].equalsIgnoreCase("rights")) {
            clearPlayerRights(sender, args[2]);
        } else {
            sender.sendMessage("§c用法:");
            sender.sendMessage("§e  /ws clear memento <玩家> §7- 清空玩家纪念品仓库");
            sender.sendMessage("§e  /ws clear rights <玩家> §7- 清空玩家所有权益");
        }
        return true;
    }

    /**
     * 权益系统管理命令
     */
    private boolean handleRights(CommandSender sender, String[] args) {
        if (!sender.hasPermission("ws.admin")) {
            sendMessage(sender, "no-permission");
            return true;
        }
        handleRightsCommand(sender, args);
        return true;
    }

    /**
     * 重载配置
     */
    private boolean handleReload(CommandSender sender) {
        if (!sender.hasPermission("ws.admin")) {
            sendMessage(sender, "no-permission");
            return true;
        }
        plugin.reloadAll();
        sendMessage(sender, "admin-reloaded");
        return true;
    }

    // ============================================================
    // 玩家权益功能实现
    // ============================================================

    /**
     * 显示玩家的权益列表
     */
    private void showMyRights(Player player) {
        String playerName = player.getName();
        List<Integer> rights = plugin.getPlayerRights(playerName);
        List<Integer> claimed = plugin.getPlayerClaimed(playerName);

        player.sendMessage("§6§l========= 你的权益列表 =========");
        if (rights.isEmpty()) {
            player.sendMessage("§7  暂无权益");
        } else {
            for (int id : rights) {
                String status = claimed.contains(id) ? "§a已领取" : "§e未领取";
                player.sendMessage("§e  " + id + ". " + plugin.getRightName(id) + " §7- " + status);
            }
        }
        player.sendMessage("§6§l==============================");

        // 检查是否有未领取的权益
        boolean hasUnclaimed = rights.stream().anyMatch(id -> !claimed.contains(id));
        if (hasUnclaimed && plugin.isRightsEnabled()) {
            player.sendMessage("§a使用 §6/ws claim §a领取所有未领取的权益！");
        }
    }

    /**
     * 领取未领取的权益
     */
    private void claimMyRights(Player player) {
        if (!plugin.isRightsEnabled()) {
            player.sendMessage(plugin.getMessage("rights-system-disabled"));
            return;
        }

        String playerName = player.getName();
        List<Integer> rights = plugin.getPlayerRights(playerName);
        List<Integer> claimed = plugin.getPlayerClaimed(playerName);

        // 找出未领取的权益
        List<Integer> toClaim = new ArrayList<>();
        for (int id : rights) {
            if (!claimed.contains(id)) {
                toClaim.add(id);
            }
        }

        if (toClaim.isEmpty()) {
            player.sendMessage(plugin.getMessage("rights-no-unclaimed"));
            return;
        }

        // 发放权益
        int claimedCount = 0;
        for (int id : toClaim) {
            Main.RightConfig config = plugin.getRightConfigs().get(id);
            if (config != null) {
                for (String cmd : config.getCommands()) {
                    String command = cmd.replace("{player}", playerName);
                    Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command);
                }
                claimedCount++;
            }
        }

        // 更新已发放记录
        for (int id : toClaim) {
            plugin.markRightAsClaimed(playerName, id);
        }

        player.sendMessage(plugin.getMessage("rights-claim-success").replace("{count}", String.valueOf(claimedCount)));
        player.playSound(player.getLocation(), org.bukkit.Sound.ENTITY_PLAYER_LEVELUP, 1.0f, 1.0f);
    }

    // ============================================================
    // 纪念品仓库功能实现
    // ============================================================

    /**
     * 打开自己的纪念品仓库
     */
    private void openMemento(Player player) {
        MementoGUI gui = new MementoGUI(plugin);
        gui.open(player);
    }

    /**
     * 打开其他玩家的纪念品仓库
     */
    private void openPlayerMemento(CommandSender sender, String playerName) {
        Player target = Bukkit.getPlayerExact(playerName);
        if (target == null || !target.isOnline()) {
            sender.sendMessage("§c玩家 " + playerName + " 不在线！");
            return;
        }
        MementoGUI gui = new MementoGUI(plugin);
        gui.open(target);
        sendMessage(sender, "memento-opened", "player", playerName);
    }

    /**
     * 清空玩家的纪念品仓库
     */
    private void clearPlayerMemento(CommandSender sender, String playerName) {
        Player target = Bukkit.getPlayerExact(playerName);
        Main.MementoStorage storage = plugin.getMementoStorage(playerName);

        for (int slot = 1; slot <= 54; slot++) {
            storage.removeItem(slot);
        }
        plugin.saveAllMementos();

        sendMessage(sender, "memento-cleared", "player", playerName);
        if (target != null && target.isOnline()) {
            sendMessage(target, "memento-cleared-target");
        }
    }

    /**
     * 清空玩家的所有权益
     */
    private void clearPlayerRights(CommandSender sender, String playerName) {
        Player target = Bukkit.getPlayerExact(playerName);

        if (plugin.getPlayerRights(playerName).size() > 0) {
            plugin.removeAllRights(playerName);
            sendMessage(sender, "rights-cleared", "player", playerName);
            if (target != null && target.isOnline()) {
                sendMessage(target, "rights-cleared-target");
            }
        } else {
            sendMessage(sender, "rights-no-rights", "player", playerName);
        }
    }

    // ============================================================
    // 权益系统管理功能实现
    // ============================================================

    /**
     * 处理权益系统管理命令
     */
    private void handleRightsCommand(CommandSender sender, String[] args) {
        if (args.length < 2) {
            sender.sendMessage("§e用法:");
            sender.sendMessage("§e  /ws rights add <玩家> <编号> §7- 给玩家添加权益");
            sender.sendMessage("§e  /ws rights remove <玩家> <编号> §7- 移除玩家权益");
            sender.sendMessage("§e  /ws rights list <玩家> §7- 查看玩家权益列表");
            sender.sendMessage("§e  /ws rights reset <玩家> §7- 重置玩家权益发放状态");
            sender.sendMessage("§e  /ws rights give <玩家> <编号> §7- 立即发放权益物品");
            sender.sendMessage("§e  /ws rights grant <玩家> <编号> §7- 添加并立即发放权益");
            return;
        }

        switch (args[1].toLowerCase()) {
            case "add":
                handleRightsAdd(sender, args);
                break;
            case "remove":
                handleRightsRemove(sender, args);
                break;
            case "list":
                handleRightsList(sender, args);
                break;
            case "reset":
                handleRightsReset(sender, args);
                break;
            case "give":
                handleRightsGive(sender, args);
                break;
            case "grant":
                handleRightsGrant(sender, args);
                break;
            default:
                sender.sendMessage("§c未知的子命令: " + args[1]);
                break;
        }
    }

    /**
     * 添加权益
     */
    private void handleRightsAdd(CommandSender sender, String[] args) {
        if (args.length < 4) {
            sender.sendMessage("§c用法: /ws rights add <玩家> <编号>");
            return;
        }

        try {
            int id = Integer.parseInt(args[3]);
            if (plugin.getRightConfigs().containsKey(id)) {
                plugin.addRight(args[2], id);
                sendMessage(sender, "rights-added", "player", args[2], "right", plugin.getRightName(id));
            } else {
                sendMessage(sender, "rights-not-exist", "id", String.valueOf(id));
                sendMessage(sender, "rights-available", "ids", plugin.getRightConfigs().keySet().toString());
            }
        } catch (NumberFormatException e) {
            sendMessage(sender, "rights-not-number");
        }
    }

    /**
     * 移除权益
     */
    private void handleRightsRemove(CommandSender sender, String[] args) {
        if (args.length < 4) {
            sender.sendMessage("§c用法: /ws rights remove <玩家> <编号>");
            return;
        }

        try {
            int id = Integer.parseInt(args[3]);
            if (plugin.getRightConfigs().containsKey(id)) {
                plugin.removeRight(args[2], id);
                sendMessage(sender, "rights-removed", "player", args[2], "right", plugin.getRightName(id));
            } else {
                sendMessage(sender, "rights-not-exist", "id", String.valueOf(id));
            }
        } catch (NumberFormatException e) {
            sendMessage(sender, "rights-not-number");
        }
    }

    /**
     * 查看玩家权益列表
     */
    private void handleRightsList(CommandSender sender, String[] args) {
        if (args.length < 3) {
            sender.sendMessage("§c用法: /ws rights list <玩家>");
            return;
        }

        List<Integer> rights = plugin.getPlayerRights(args[2]);
        List<Integer> claimed = plugin.getPlayerClaimed(args[2]);

        sendMessage(sender, "rights-list-header", "player", args[2]);
        if (rights.isEmpty()) {
            sendMessage(sender, "rights-list-empty");
        } else {
            for (int id : rights) {
                String status = claimed.contains(id) ? plugin.getRawMessage("status-claimed") : plugin.getRawMessage("status-unclaimed");
                sender.sendMessage("§e  " + id + ". " + plugin.getRightName(id) + " §7- " + status);
            }
        }
    }

    /**
     * 重置玩家权益发放状态
     */
    private void handleRightsReset(CommandSender sender, String[] args) {
        if (args.length < 3) {
            sender.sendMessage("§c用法: /ws rights reset <玩家>");
            return;
        }
        plugin.resetPlayerClaimed(args[2]);
        sendMessage(sender, "rights-reset", "player", args[2]);
    }

    /**
     * 立即发放权益物品（不存储）
     */
    private void handleRightsGive(CommandSender sender, String[] args) {
        if (args.length < 4) {
            sender.sendMessage("§c用法: /ws rights give <玩家> <编号>");
            return;
        }

        try {
            int id = Integer.parseInt(args[3]);
            if (!plugin.getRightConfigs().containsKey(id)) {
                sendMessage(sender, "rights-not-exist", "id", String.valueOf(id));
                return;
            }

            Player target = Bukkit.getPlayerExact(args[2]);
            if (target != null && target.isOnline()) {
                List<String> commands = plugin.getRightConfigs().get(id).getCommands();
                for (String cmd : commands) {
                    String command = cmd.replace("{player}", target.getName());
                    Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command);
                }
                sendMessage(sender, "rights-given", "player", args[2], "right", plugin.getRightName(id));
                sendMessage(target, "rights-given-target", "right", plugin.getRightName(id));
            } else {
                sendMessage(sender, "rights-player-offline", "player", args[2]);
                sendMessage(sender, "rights-add-hint");
            }
        } catch (NumberFormatException e) {
            sendMessage(sender, "rights-not-number");
        }
    }

    /**
     * 添加并立即发放权益（存储+标记已领取+发放）
     */
    private void handleRightsGrant(CommandSender sender, String[] args) {
        if (args.length < 4) {
            sender.sendMessage("§c用法: /ws rights grant <玩家> <编号>");
            return;
        }

        try {
            int id = Integer.parseInt(args[3]);
            if (!plugin.getRightConfigs().containsKey(id)) {
                sendMessage(sender, "rights-not-exist", "id", String.valueOf(id));
                return;
            }

            Player target = Bukkit.getPlayerExact(args[2]);
            if (target != null && target.isOnline()) {
                plugin.grantRight(args[2], id);
                sendMessage(sender, "rights-granted", "player", args[2], "right", plugin.getRightName(id));
                sendMessage(target, "rights-granted-target", "right", plugin.getRightName(id));
            } else {
                sender.sendMessage("§c玩家 " + args[2] + " 不在线，无法发放权益！");
            }
        } catch (NumberFormatException e) {
            sendMessage(sender, "rights-not-number");
        }
    }

    // ============================================================
    // 帮助信息
    // ============================================================

    /**
     * 发送帮助信息
     */
    private void sendHelp(CommandSender sender) {
        boolean isAdmin = sender.hasPermission("ws.admin");

        sender.sendMessage("§6§l========= WeeklyStorage 帮助 =========");
        sender.sendMessage("§e§l【玩家命令】");
        sender.sendMessage("§e/ws store §7- 打开纪念品仓库");
        sender.sendMessage("§e/ws myrights §7- 查看我的权益列表");
        sender.sendMessage("§e/ws claim §7- 领取未领取的权益");
        sender.sendMessage("§7  打开后点击背包物品存入，点击仓库物品取出");

        if (isAdmin) {
            sender.sendMessage("");
            sender.sendMessage("§e§l【管理员命令】");
            sender.sendMessage("§e/ws open <玩家> §7- 打开玩家的纪念品仓库");
            sender.sendMessage("§e/ws clear memento <玩家> §7- 清空玩家纪念品仓库");
            sender.sendMessage("§e/ws clear rights <玩家> §7- 清空玩家所有权益");
            sender.sendMessage("");
            sender.sendMessage("§e/ws rights add <玩家> <编号> §7- 给玩家添加权益");
            sender.sendMessage("§e/ws rights remove <玩家> <编号> §7- 移除玩家权益");
            sender.sendMessage("§e/ws rights list <玩家> §7- 查看玩家权益列表");
            sender.sendMessage("§e/ws rights reset <玩家> §7- 重置玩家权益发放状态");
            sender.sendMessage("§e/ws rights give <玩家> <编号> §7- 立即发放权益物品");
            sender.sendMessage("§e/ws rights grant <玩家> <编号> §7- 添加并立即发放权益");
            sender.sendMessage("");
            sender.sendMessage("§e/ws reload §7- 重载所有配置");
        }

        sender.sendMessage("§e/ws help §7- 查看帮助");
        sender.sendMessage("§6§l====================================");

        if (!isAdmin) {
            sender.sendMessage("§7注: 管理员命令需要 ws.admin 权限");
        }
    }
}