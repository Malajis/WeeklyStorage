package me.malajis.WeeklyStorage;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 命令处理器
 */
public class CommandHandler implements CommandExecutor {

    private final Main plugin;

    public CommandHandler(Main plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            sendHelp(sender);
            return true;
        }

        String cmd = args[0].toLowerCase();

        switch (cmd) {
            case "help":
            case "?":
                sendHelp(sender);
                return true;
            case "store":
                return handleStore(sender);
            case "myrights":
                return handleMyRights(sender);
            case "claim":
                return handleClaim(sender);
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

    // ==================== 玩家命令 ====================

    private boolean handleStore(CommandSender sender) {
        if (!(sender instanceof Player)) {
            sendMessage(sender, "player-only");
            return true;
        }
        plugin.getMementoGUI().open((Player) sender);
        return true;
    }

    private boolean handleMyRights(CommandSender sender) {
        if (!(sender instanceof Player)) {
            sendMessage(sender, "player-only");
            return true;
        }
        showMyRights((Player) sender);
        return true;
    }

    private boolean handleClaim(CommandSender sender) {
        if (!(sender instanceof Player)) {
            sendMessage(sender, "player-only");
            return true;
        }
        claimMyRights((Player) sender);
        return true;
    }

    // ==================== 管理员命令 ====================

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
            showClearHelp(sender);
        }
        return true;
    }

    private boolean handleRights(CommandSender sender, String[] args) {
        if (!sender.hasPermission("ws.admin")) {
            sendMessage(sender, "no-permission");
            return true;
        }
        handleRightsCommand(sender, args);
        return true;
    }

    private boolean handleReload(CommandSender sender) {
        if (!sender.hasPermission("ws.admin")) {
            sendMessage(sender, "no-permission");
            return true;
        }
        plugin.reloadAll();
        sendMessage(sender, "admin-reloaded");
        return true;
    }

    // ==================== 玩家权益功能 ====================

    private void showMyRights(Player player) {
        List<String> rights = plugin.getPlayerRights(player.getName());
        List<String> claimed = plugin.getPlayerClaimed(player.getName());

        player.sendMessage("§6§l========= 你的权益列表 =========");
        if (rights.isEmpty()) {
            player.sendMessage("§7  暂无权益");
        } else {
            for (String name : rights) {
                String status = claimed.contains(name) ? "§a已领取" : "§e未领取";
                player.sendMessage("§e  " + name + " §7- " + status);
            }
        }
        player.sendMessage("§6§l==============================");

        boolean hasUnclaimed = rights.stream().anyMatch(n -> !claimed.contains(n));
        if (hasUnclaimed && plugin.isRightsEnabled()) {
            player.sendMessage("§a使用 §6/ws claim §a领取所有未领取的权益！");
        }
    }

    private void claimMyRights(Player player) {
        if (!plugin.isRightsEnabled()) {
            player.sendMessage(plugin.getMessage("rights-system-disabled"));
            return;
        }

        String playerName = player.getName();
        List<String> rights = plugin.getPlayerRights(playerName);
        List<String> claimed = plugin.getPlayerClaimed(playerName);

        List<String> toClaim = new ArrayList<>();
        for (String name : rights) {
            if (!claimed.contains(name)) toClaim.add(name);
        }

        if (toClaim.isEmpty()) {
            player.sendMessage(plugin.getMessage("rights-no-unclaimed"));
            return;
        }

        int claimedCount = 0;
        for (String name : toClaim) {
            Main.RightConfig config = plugin.getRightConfigs().get(name);
            if (config != null) {
                for (ItemStack item : config.getItems()) {
                    addItemToInventory(player, item.clone());
                }
                for (String cmd : config.getCommands()) {
                    Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd.replace("{player}", playerName));
                }
                claimedCount++;
            }
        }

        for (String name : toClaim) {
            plugin.markRightAsClaimed(playerName, name);
        }

        player.sendMessage(plugin.getMessage("rights-claim-success").replace("{count}", String.valueOf(claimedCount)));
        player.playSound(player.getLocation(), org.bukkit.Sound.ENTITY_PLAYER_LEVELUP, 1.0f, 1.0f);
    }

    // ==================== 纪念品仓库管理 ====================

    private void openPlayerMemento(CommandSender sender, String playerName) {
        Player target = Bukkit.getPlayerExact(playerName);
        if (target == null || !target.isOnline()) {
            sender.sendMessage("§c玩家 " + playerName + " 不在线！");
            return;
        }
        if (sender instanceof Player) {
            plugin.getMementoGUI().openForAdmin((Player) sender, target.getName());
            sendMessage(sender, "memento-opened", "player", playerName);
        } else {
            sender.sendMessage("§c此命令只能由玩家执行！");
        }
    }

    private void clearPlayerMemento(CommandSender sender, String playerName) {
        Player target = Bukkit.getPlayerExact(playerName);
        Main.MementoStorage storage = plugin.getMementoStorage(playerName);
        for (int slot = 1; slot <= 54; slot++) storage.removeItem(slot);
        plugin.saveAllMementos();
        sendMessage(sender, "memento-cleared", "player", playerName);
        if (target != null && target.isOnline()) {
            sendMessage(target, "memento-cleared-target");
        }
    }

    private void clearPlayerRights(CommandSender sender, String playerName) {
        Player target = Bukkit.getPlayerExact(playerName);
        if (!plugin.getPlayerRights(playerName).isEmpty()) {
            plugin.removeAllRights(playerName);
            sendMessage(sender, "rights-cleared", "player", playerName);
            if (target != null && target.isOnline()) {
                sendMessage(target, "rights-cleared-target");
            }
        } else {
            sendMessage(sender, "rights-no-rights", "player", playerName);
        }
    }

    private void showClearHelp(CommandSender sender) {
        sender.sendMessage("§c用法:");
        sender.sendMessage("§e  /ws clear memento <玩家> §7- 清空玩家纪念品仓库");
        sender.sendMessage("§e  /ws clear rights <玩家> §7- 清空玩家所有权益");
    }

    // ==================== 权益系统管理 ====================

    private void handleRightsCommand(CommandSender sender, String[] args) {
        if (args.length < 2) {
            showRightsHelp(sender);
            return;
        }

        String subCmd = args[1].toLowerCase();

        switch (subCmd) {
            case "create":
                handleRightsCreate(sender, args);
                break;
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
        }
    }

    private void showRightsHelp(CommandSender sender) {
        sender.sendMessage("§e用法:");
        sender.sendMessage("§e  /ws rights create <权益名称> §7- 从手中物品创建权益");
        sender.sendMessage("§e  /ws rights add <玩家> <权益名称> §7- 给玩家添加权益");
        sender.sendMessage("§e  /ws rights remove <玩家> <权益名称> §7- 移除玩家权益");
        sender.sendMessage("§e  /ws rights list <玩家> §7- 查看玩家权益列表");
        sender.sendMessage("§e  /ws rights reset <玩家> §7- 重置玩家权益发放状态");
        sender.sendMessage("§e  /ws rights give <玩家> <权益名称> §7- 立即发放权益物品");
        sender.sendMessage("§e  /ws rights grant <玩家> <权益名称> §7- 添加并立即发放权益");
        sender.sendMessage("§7提示: 权益名称包含空格时请用引号包裹，如 \"我的权益\"");
    }

    private void handleRightsCreate(CommandSender sender, String[] args) {
        if (!(sender instanceof Player)) {
            sender.sendMessage("§c此命令只能由玩家执行！");
            return;
        }
        if (args.length < 3) {
            sender.sendMessage("§c用法: /ws rights create <权益名称>");
            return;
        }

        // 合并剩余参数作为权益名称（支持空格）
        StringBuilder nameBuilder = new StringBuilder();
        for (int i = 2; i < args.length; i++) {
            if (i > 2) nameBuilder.append(" ");
            nameBuilder.append(args[i]);
        }
        String rightName = nameBuilder.toString();

        // 不区分大小写检查是否存在
        for (String existingName : plugin.getRightConfigs().keySet()) {
            if (existingName.equalsIgnoreCase(rightName)) {
                sender.sendMessage("§c权益 " + existingName + " 已存在！");
                return;
            }
        }

        Player player = (Player) sender;
        ItemStack hand = player.getInventory().getItemInMainHand();
        if (hand == null || hand.getType() == Material.AIR) {
            sender.sendMessage("§c请手持要创建的权益物品！");
            return;
        }

        try {
            // 直接使用 ItemStack.serialize() 获取序列化数据
            Map<String, Object> serialized = hand.serialize();

            List<Map<String, Object>> itemsList = new ArrayList<>();
            itemsList.add(serialized);

            File rightsFile = new File(plugin.getDataFolder(), "rights.yml");
            YamlConfiguration config = rightsFile.exists()
                    ? YamlConfiguration.loadConfiguration(rightsFile)
                    : new YamlConfiguration();
            config.set(rightName + ".items", itemsList);
            config.set(rightName + ".commands", new ArrayList<>());
            config.save(rightsFile);

            plugin.loadRightsConfig();

            sender.sendMessage("§a已创建权益: §6" + rightName);
            sender.sendMessage("§a物品: §f" + hand.getType().name() + " §7x" + hand.getAmount());

            ItemMeta meta = hand.getItemMeta();
            if (meta != null) {
                if (meta.hasDisplayName()) {
                    sender.sendMessage("§a名称: §f" + meta.getDisplayName());
                }
                if (meta.hasLore()) {
                    sender.sendMessage("§aLore: §f" + meta.getLore().size() + " 行");
                }
                if (meta.hasEnchants()) {
                    sender.sendMessage("§a附魔: §f" + meta.getEnchants().size() + " 个");
                }
            }
        } catch (Exception e) {
            sender.sendMessage("§c创建权益失败: " + e.getMessage());
            e.printStackTrace();
        }
    }
    private void handleRightsAdd(CommandSender sender, String[] args) {
        if (args.length < 4) {
            sender.sendMessage("§c用法: /ws rights add <玩家> <权益名称>");
            return;
        }
        String playerName = args[2];

        // 合并剩余参数作为权益名称（支持空格）
        StringBuilder nameBuilder = new StringBuilder();
        for (int i = 3; i < args.length; i++) {
            if (i > 3) nameBuilder.append(" ");
            nameBuilder.append(args[i]);
        }
        String rightName = nameBuilder.toString();

        // 尝试不区分大小写匹配
        String matchedName = null;
        for (String name : plugin.getRightConfigs().keySet()) {
            if (name.equalsIgnoreCase(rightName)) {
                matchedName = name;
                break;
            }
        }

        if (matchedName != null) {
            plugin.addRight(playerName, matchedName);
            sendMessage(sender, "rights-added", "player", playerName, "right", matchedName);
        } else {
            sendMessage(sender, "rights-not-exist", "id", rightName);
            sendMessage(sender, "rights-available", "ids", plugin.getRightConfigs().keySet().toString());
        }
    }

    private void handleRightsRemove(CommandSender sender, String[] args) {
        if (args.length < 4) {
            sender.sendMessage("§c用法: /ws rights remove <玩家> <权益名称>");
            return;
        }
        String playerName = args[2];

        // 合并剩余参数作为权益名称（支持空格）
        StringBuilder nameBuilder = new StringBuilder();
        for (int i = 3; i < args.length; i++) {
            if (i > 3) nameBuilder.append(" ");
            nameBuilder.append(args[i]);
        }
        String rightName = nameBuilder.toString();

        // 尝试不区分大小写匹配
        String matchedName = null;
        for (String name : plugin.getRightConfigs().keySet()) {
            if (name.equalsIgnoreCase(rightName)) {
                matchedName = name;
                break;
            }
        }

        if (matchedName != null) {
            plugin.removeRight(playerName, matchedName);
            sendMessage(sender, "rights-removed", "player", playerName, "right", matchedName);
        } else {
            sendMessage(sender, "rights-not-exist", "id", rightName);
        }
    }

    private void handleRightsList(CommandSender sender, String[] args) {
        if (args.length < 3) {
            sender.sendMessage("§c用法: /ws rights list <玩家>");
            return;
        }
        String playerName = args[2];
        List<String> rights = plugin.getPlayerRights(playerName);
        List<String> claimed = plugin.getPlayerClaimed(playerName);
        sendMessage(sender, "rights-list-header", "player", playerName);
        if (rights.isEmpty()) {
            sendMessage(sender, "rights-list-empty");
        } else {
            for (String name : rights) {
                String status = claimed.contains(name)
                        ? plugin.getRawMessage("status-claimed")
                        : plugin.getRawMessage("status-unclaimed");
                sender.sendMessage("§e  " + name + " §7- " + status);
            }
        }
    }

    private void handleRightsReset(CommandSender sender, String[] args) {
        if (args.length < 3) {
            sender.sendMessage("§c用法: /ws rights reset <玩家>");
            return;
        }
        String playerName = args[2];
        plugin.resetPlayerClaimed(playerName);
        sendMessage(sender, "rights-reset", "player", playerName);
    }

    private void handleRightsGive(CommandSender sender, String[] args) {
        if (args.length < 4) {
            sender.sendMessage("§c用法: /ws rights give <玩家> <权益名称>");
            return;
        }
        String playerName = args[2];

        // 合并剩余参数作为权益名称（支持空格）
        StringBuilder nameBuilder = new StringBuilder();
        for (int i = 3; i < args.length; i++) {
            if (i > 3) nameBuilder.append(" ");
            nameBuilder.append(args[i]);
        }
        String rightName = nameBuilder.toString();

        // 尝试不区分大小写匹配
        String matchedName = null;
        for (String name : plugin.getRightConfigs().keySet()) {
            if (name.equalsIgnoreCase(rightName)) {
                matchedName = name;
                break;
            }
        }

        if (matchedName == null) {
            sendMessage(sender, "rights-not-exist", "id", rightName);
            return;
        }

        Player target = Bukkit.getPlayerExact(playerName);
        if (target != null && target.isOnline()) {
            Main.RightConfig config = plugin.getRightConfigs().get(matchedName);
            for (ItemStack item : config.getItems()) {
                addItemToInventory(target, item.clone());
            }
            for (String cmd : config.getCommands()) {
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd.replace("{player}", target.getName()));
            }
            sendMessage(sender, "rights-given", "player", playerName, "right", matchedName);
            sendMessage(target, "rights-given-target", "right", matchedName);
        } else {
            sendMessage(sender, "rights-player-offline", "player", playerName);
            sendMessage(sender, "rights-add-hint");
        }
    }

    private void handleRightsGrant(CommandSender sender, String[] args) {
        if (args.length < 4) {
            sender.sendMessage("§c用法: /ws rights grant <玩家> <权益名称>");
            return;
        }
        String playerName = args[2];

        // 合并剩余参数作为权益名称（支持空格）
        StringBuilder nameBuilder = new StringBuilder();
        for (int i = 3; i < args.length; i++) {
            if (i > 3) nameBuilder.append(" ");
            nameBuilder.append(args[i]);
        }
        String rightName = nameBuilder.toString();

        // 尝试不区分大小写匹配
        String matchedName = null;
        for (String name : plugin.getRightConfigs().keySet()) {
            if (name.equalsIgnoreCase(rightName)) {
                matchedName = name;
                break;
            }
        }

        if (matchedName == null) {
            sendMessage(sender, "rights-not-exist", "id", rightName);
            return;
        }

        Player target = Bukkit.getPlayerExact(playerName);
        if (target != null && target.isOnline()) {
            plugin.grantRight(playerName, matchedName);
            sendMessage(sender, "rights-granted", "player", playerName, "right", matchedName);
            sendMessage(target, "rights-granted-target", "right", matchedName);
        } else {
            sender.sendMessage("§c玩家 " + playerName + " 不在线，无法发放权益！");
        }
    }

    private void addItemToInventory(Player player, ItemStack item) {
        if (player.getInventory().firstEmpty() == -1) {
            player.getWorld().dropItem(player.getLocation(), item);
            player.sendMessage(plugin.getMessage("inventory-full"));
        } else {
            player.getInventory().addItem(item);
        }
    }

    // ==================== 帮助信息 ====================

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
            sender.sendMessage("§e/ws rights create <名称> §7- 从手中物品创建权益");
            sender.sendMessage("§e/ws rights add <玩家> <名称> §7- 给玩家添加权益");
            sender.sendMessage("§e/ws rights remove <玩家> <名称> §7- 移除玩家权益");
            sender.sendMessage("§e/ws rights list <玩家> §7- 查看玩家权益列表");
            sender.sendMessage("§e/ws rights reset <玩家> §7- 重置玩家权益发放状态");
            sender.sendMessage("§e/ws rights give <玩家> <名称> §7- 立即发放权益物品");
            sender.sendMessage("§e/ws rights grant <玩家> <名称> §7- 添加并立即发放权益");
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