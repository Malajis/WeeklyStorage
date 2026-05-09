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

        switch (args[0].toLowerCase()) {
            case "help": case "?":
                sendHelp(sender);
                return true;
            case "store": return handleStore(sender);
            case "myrights": return handleMyRights(sender);
            case "claim": return handleClaim(sender);
            case "memento": return handleMemento(sender, args);
            case "rights": return handleRights(sender, args);
            case "reload": return handleReload(sender);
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
        plugin.getRightsGUI().open((Player) sender);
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

    private boolean handleMemento(CommandSender sender, String[] args) {
        if (!sender.hasPermission("ws.admin")) {
            sendMessage(sender, "no-permission");
            return true;
        }
        if (args.length < 2) {
            showMementoHelp(sender);
            return true;
        }
        String subCmd = args[1].toLowerCase();
        switch (subCmd) {
            case "open":
                if (args.length < 3) {
                    sender.sendMessage("§c用法: /ws memento open <玩家名>");
                    return true;
                }
                openPlayerMemento(sender, args[2]);
                break;
            case "clear":
                if (args.length < 3) {
                    sender.sendMessage("§c用法: /ws memento clear <玩家名>");
                    return true;
                }
                clearPlayerMemento(sender, args[2]);
                break;
            default:
                sender.sendMessage("§c未知子命令: " + args[1]);
        }
        return true;
    }

    private void showMementoHelp(CommandSender sender) {
        sender.sendMessage("§e▸ §7纪念品仓库管理");
        sender.sendMessage("§8  ├ §7/ws memento open <玩家> §f- 打开玩家的纪念品仓库");
        sender.sendMessage("§8  └ §7/ws memento clear <玩家> §f- 清空玩家纪念品仓库");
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

    // ==================== 权益系统管理 ====================

    private void handleRightsCommand(CommandSender sender, String[] args) {
        if (args.length < 2) {
            showRightsHelp(sender);
            return;
        }

        String subCmd = args[1].toLowerCase();

        switch (subCmd) {
            case "create": handleRightsCreate(sender, args); break;
            case "add": handleRightsAdd(sender, args); break;
            case "remove": handleRightsRemove(sender, args); break;
            case "list": handleRightsList(sender, args); break;
            case "reset": handleRightsReset(sender, args); break;
            case "give": handleRightsGive(sender, args); break;
            case "grant": handleRightsGrant(sender, args); break;
            case "addclaimed": handleRightsAddClaimed(sender, args); break;
            default: sender.sendMessage("§c未知的子命令: " + args[1]);
        }
    }

    private void showRightsHelp(CommandSender sender) {
        sender.sendMessage("§e▸ §7权益系统管理");
        sender.sendMessage("§8  ├ §7/ws rights create <名称> §f- 从手中物品创建权益");
        sender.sendMessage("§8  ├ §7/ws rights add <玩家> <名称> §f- 给玩家添加权益");
        sender.sendMessage("§8  ├ §7/ws rights remove <玩家> [名称|all] §f- 移除权益");
        sender.sendMessage("§8  ├ §7/ws rights list <玩家> §f- 查看玩家权益");
        sender.sendMessage("§8  ├ §7/ws rights reset <玩家|all> §f- 重置权益发放状态");
        sender.sendMessage("§8  ├ §7/ws rights give <玩家> <名称> §f- 给予权益物品（不添加权益）");
        sender.sendMessage("§8  ├ §7/ws rights grant <玩家> <名称> §f- 添加并立即发放");
        sender.sendMessage("§8  └ §7/ws rights addclaimed <玩家> <名称> §f- 添加权益（标记已领取）");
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

        StringBuilder nameBuilder = new StringBuilder();
        for (int i = 2; i < args.length; i++) {
            if (i > 2) nameBuilder.append(" ");
            nameBuilder.append(args[i]);
        }
        String rightName = nameBuilder.toString();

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
            List<Map<String, Object>> itemsList = new ArrayList<>();
            itemsList.add(hand.serialize());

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
                if (meta.hasDisplayName()) sender.sendMessage("§a名称: §f" + meta.getDisplayName());
                if (meta.hasLore()) sender.sendMessage("§aLore: §f" + meta.getLore().size() + " 行");
                if (meta.hasEnchants()) sender.sendMessage("§a附魔: §f" + meta.getEnchants().size() + " 个");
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

        StringBuilder nameBuilder = new StringBuilder();
        for (int i = 3; i < args.length; i++) {
            if (i > 3) nameBuilder.append(" ");
            nameBuilder.append(args[i]);
        }
        String rightName = nameBuilder.toString();

        String matchedName = findMatchingRightName(rightName);
        if (matchedName != null) {
            plugin.addRight(playerName, matchedName);
            sendMessage(sender, "rights-added", "player", playerName, "right", matchedName);
        } else {
            sendMessage(sender, "rights-not-exist", "id", rightName);
            sendMessage(sender, "rights-available", "ids", plugin.getRightConfigs().keySet().toString());
        }
    }

    private void handleRightsRemove(CommandSender sender, String[] args) {
        if (args.length < 3) {
            sender.sendMessage("§c用法: /ws rights remove <玩家> [权益名称|all]");
            return;
        }

        String playerName = args[2];

        // 检查是否是移除所有权益
        if (args.length == 3 && args.length == 3) {
            // 只有三个参数，说明是 /ws rights remove <玩家>
            // 没有指定权益名称，默认移除所有权益
            plugin.removeAllRights(playerName);
            sendMessage(sender, "rights-cleared", "player", playerName);
            return;
        }

        // 检查第四个参数是否是 all
        if (args.length >= 4 && args[3].equalsIgnoreCase("all")) {
            plugin.removeAllRights(playerName);
            sendMessage(sender, "rights-cleared", "player", playerName);
            return;
        }

        // 移除指定权益
        StringBuilder nameBuilder = new StringBuilder();
        for (int i = 3; i < args.length; i++) {
            if (i > 3) nameBuilder.append(" ");
            nameBuilder.append(args[i]);
        }
        String rightName = nameBuilder.toString();

        // 尝试不区分大小写匹配
        String matchedName = findMatchingRightName(rightName);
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
            sender.sendMessage("§c用法: /ws rights reset <玩家|all>");
            return;
        }

        String target = args[2];
        if (target.equalsIgnoreCase("all")) {
            int count = plugin.getClaimedRightsCount();
            plugin.resetAllClaimedRights();
            sender.sendMessage("§a已重置所有玩家的权益发放状态，共 " + count + " 人");
            sender.sendMessage("§e所有玩家下次登录时将重新领取未领取的权益");
        } else {
            plugin.resetPlayerClaimed(target);
            sendMessage(sender, "rights-reset", "player", target);
        }
    }

    private void handleRightsGive(CommandSender sender, String[] args) {
        if (args.length < 4) {
            sender.sendMessage("§c用法: /ws rights give <玩家> <权益名称>");
            return;
        }
        String playerName = args[2];

        StringBuilder nameBuilder = new StringBuilder();
        for (int i = 3; i < args.length; i++) {
            if (i > 3) nameBuilder.append(" ");
            nameBuilder.append(args[i]);
        }
        String rightName = nameBuilder.toString();

        String matchedName = findMatchingRightName(rightName);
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

        StringBuilder nameBuilder = new StringBuilder();
        for (int i = 3; i < args.length; i++) {
            if (i > 3) nameBuilder.append(" ");
            nameBuilder.append(args[i]);
        }
        String rightName = nameBuilder.toString();

        String matchedName = findMatchingRightName(rightName);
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

    private void handleRightsAddClaimed(CommandSender sender, String[] args) {
        if (args.length < 4) {
            sender.sendMessage("§c用法: /ws rights addclaimed <玩家> <权益名称>");
            return;
        }
        String playerName = args[2];

        StringBuilder nameBuilder = new StringBuilder();
        for (int i = 3; i < args.length; i++) {
            if (i > 3) nameBuilder.append(" ");
            nameBuilder.append(args[i]);
        }
        String rightName = nameBuilder.toString();

        String matchedName = findMatchingRightName(rightName);
        if (matchedName == null) {
            sendMessage(sender, "rights-not-exist", "id", rightName);
            return;
        }

        plugin.addRightAsClaimed(playerName, matchedName);
        sendMessage(sender, "rights-addclaimed", "player", playerName, "right", matchedName);

        Player target = Bukkit.getPlayerExact(playerName);
        if (target != null && target.isOnline()) {
            sendMessage(target, "rights-addclaimed-target", "right", matchedName);
        }
    }

    private String findMatchingRightName(String input) {
        for (String name : plugin.getRightConfigs().keySet()) {
            if (name.equalsIgnoreCase(input)) return name;
        }
        return null;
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

        sender.sendMessage("");
        sender.sendMessage("§6§l▎WeeklyStorage §ev" + plugin.getDescription().getVersion());
        sender.sendMessage("");

        sender.sendMessage("§e▸ §7/ws store §f- 打开纪念品仓库");
        sender.sendMessage("§e▸ §7/ws myrights §f- 查看我的权益");
        sender.sendMessage("§e▸ §7/ws claim §f- 领取未领取的权益");

        if (isAdmin) {
            sender.sendMessage("");
            sender.sendMessage("§e▸ §7/ws memento §f- 纪念品仓库管理");
            sender.sendMessage("§8  ├ §7/ws memento open <玩家> §f- 打开玩家的纪念品仓库");
            sender.sendMessage("§8  └ §7/ws memento clear <玩家> §f- 清空玩家纪念品仓库");
            sender.sendMessage("");
            sender.sendMessage("§e▸ §7/ws rights §f- 权益系统管理");
            sender.sendMessage("§8  ├ §7/ws rights create <名称> §f- 从手中物品创建权益");
            sender.sendMessage("§8  ├ §7/ws rights add <玩家> <名称> §f- 给玩家添加权益");
            sender.sendMessage("§8  ├ §7/ws rights remove <玩家> [名称|all] §f- 移除权益");
            sender.sendMessage("§8  ├ §7/ws rights list <玩家> §f- 查看玩家权益");
            sender.sendMessage("§8  ├ §7/ws rights reset <玩家|all> §f- 重置权益发放状态");
            sender.sendMessage("§8  ├ §7/ws rights give <玩家> <名称> §f- 给予权益物品（不添加权益）");
            sender.sendMessage("§8  ├ §7/ws rights grant <玩家> <名称> §f- 添加并立即发放");
            sender.sendMessage("§8  └ §7/ws rights addclaimed <玩家> <名称> §f- 添加权益（标记已领取）");
            sender.sendMessage("");
            sender.sendMessage("§e▸ §7/ws reload §f- 重载所有配置");
        }

        sender.sendMessage("");
        sender.sendMessage("§e▸ §7/ws help §f- 查看帮助");
    }
}