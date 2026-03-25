package me.malajis.WeeklyStorage;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.*;

/**
 * 纪念品仓库 GUI 类
 * <p>
 * 功能说明：
 * 1. 玩家可以打开自己的纪念品仓库进行存取操作
 * 2. 管理员可以打开其他玩家的仓库进行管理
 * 3. 支持根据 Lore 关键词和物品材质两种方式判断是否允许存入
 * 4. 支持批量存入/取出堆叠物品
 * </p>
 */
public class MementoGUI implements Listener {

    private final Main plugin;

    /** 记录当前打开的仓库（玩家 -> 仓库哈希值） */
    private final Map<Player, Integer> openInventories = new HashMap<>();

    /** 记录管理员正在查看的目标玩家（管理员 -> 目标玩家名） */
    private final Map<Player, String> viewingTarget = new HashMap<>();

    /** 允许存入的材质白名单 */
    private Set<Material> allowedMaterials;

    // ============================================================
    // 构造与初始化
    // ============================================================

    public MementoGUI(Main plugin) {
        this.plugin = plugin;
        reloadAllowedMaterials();
    }

    /**
     * 重新加载允许存入的材质列表（reload 时调用）
     */
    public void reloadAllowedMaterials() {
        Set<Material> materials = new HashSet<>();
        List<String> materialNames = plugin.getConfig().getStringList("memento.allowed-materials");

        for (String name : materialNames) {
            try {
                String upperName = name.toUpperCase().trim();
                materials.add(Material.valueOf(upperName));
                plugin.getLogger().info("已加载允许材质: " + upperName);
            } catch (IllegalArgumentException e) {
                plugin.getLogger().warning("无效的材质名称: " + name);
            }
        }
        this.allowedMaterials = materials;
        plugin.getLogger().info("已重新加载材质白名单，共 " + materials.size() + " 个材质");
    }

    // ============================================================
    // GUI 打开方法
    // ============================================================

    /**
     * 玩家打开自己的纪念品仓库
     * @param player 玩家对象
     */
    public void open(Player player) {
        openForPlayer(player, player.getName());
    }

    /**
     * 管理员打开其他玩家的纪念品仓库
     * @param admin 管理员玩家
     * @param targetPlayerName 目标玩家名
     */
    public void openForAdmin(Player admin, String targetPlayerName) {
        openForPlayer(admin, targetPlayerName);
        viewingTarget.put(admin, targetPlayerName);
    }

    /**
     * 打开指定玩家的纪念品仓库（核心方法）
     * @param viewer 查看者（可能是玩家自己或管理员）
     * @param targetPlayerName 目标玩家名
     */
    private void openForPlayer(Player viewer, String targetPlayerName) {
        try {
            Main.MementoStorage storage = plugin.getMementoStorage(targetPlayerName);
            int maxSize = plugin.getMaxMementoSize();
            String title = plugin.getGuiTitle();

            if (title == null || title.isEmpty()) {
                title = "§8§l纪念品仓库";
            }

            // 如果是管理员查看他人仓库，标题显示玩家名
            String displayTitle = viewer.getName().equals(targetPlayerName)
                    ? title
                    : "§6" + targetPlayerName + "的" + title;

            Inventory inv = Bukkit.createInventory(null, maxSize, displayTitle);
            populateInventory(storage, inv);

            viewer.openInventory(inv);
            openInventories.put(viewer, inv.hashCode());

        } catch (Exception e) {
            plugin.getLogger().severe("打开纪念品仓库失败: " + e.getMessage());
            e.printStackTrace();
            viewer.sendMessage("§c打开仓库失败，请联系管理员！");
        }
    }

    /**
     * 将仓库数据填充到 GUI 中
     * @param storage 仓库存储对象
     * @param inv 库存对象
     */
    private void populateInventory(Main.MementoStorage storage, Inventory inv) {
        for (Map.Entry<Integer, ItemStack> entry : storage.getAllItems().entrySet()) {
            int slot = entry.getKey() - 1;
            if (slot < 0 || slot >= inv.getSize()) continue;

            ItemStack item = entry.getValue();
            if (item == null || item.getType() == Material.AIR) continue;

            ItemStack displayItem = item.clone();
            ItemMeta meta = displayItem.getItemMeta();
            if (meta != null) {
                List<String> lore = meta.getLore();
                if (lore == null) lore = new ArrayList<>();
                lore.add("");
                lore.add("§7编号: §e" + entry.getKey());
                lore.add("§7数量: §e" + item.getAmount());
                meta.setLore(lore);
                displayItem.setItemMeta(meta);
            }
            inv.setItem(slot, displayItem);
        }
    }

    // ============================================================
    // 事件处理
    // ============================================================

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player)) return;
        Player player = (Player) event.getWhoClicked();

        if (!openInventories.containsKey(player)) return;

        // 点击背包区域 -> 存入物品
        if (event.getClickedInventory() != null
                && event.getClickedInventory().getType() == InventoryType.PLAYER) {
            event.setCancelled(true);
            ItemStack clicked = event.getCurrentItem();
            if (clicked != null && clicked.getType() != Material.AIR) {
                storeItem(player, clicked);
            }
            return;
        }

        // 点击仓库区域 -> 取出物品
        if (event.getClickedInventory() != null
                && event.getClickedInventory().getType() == InventoryType.CHEST) {
            event.setCancelled(true);
            int slot = event.getSlot();
            if (slot < 0 || slot >= event.getInventory().getSize()) return;

            ItemStack clicked = event.getCurrentItem();
            if (clicked != null && clicked.getType() != Material.AIR) {
                takeItem(player, clicked);
            }
        }
    }

    @EventHandler
    public void onInventoryClose(InventoryCloseEvent event) {
        if (!(event.getPlayer() instanceof Player)) return;
        Player player = (Player) event.getPlayer();
        openInventories.remove(player);
        viewingTarget.remove(player);
    }

    // ============================================================
    // 存入检查
    // ============================================================

    /**
     * 检查物品是否允许存入
     * @param item 待检查的物品
     * @return true 允许存入，false 不允许
     */
    private boolean isAllowedToStore(ItemStack item) {
        if (item == null || item.getType() == Material.AIR) return false;

        // 方式1：检查材质是否在白名单中
        if (allowedMaterials != null && allowedMaterials.contains(item.getType())) {
            return true;
        }

        // 方式2：检查 Lore 是否包含关键词
        ItemMeta meta = item.getItemMeta();
        if (meta != null && meta.hasLore()) {
            List<String> lore = meta.getLore();
            for (String keyword : plugin.getAllowedLore()) {
                for (String line : lore) {
                    if (line.contains(keyword)) {
                        return true;
                    }
                }
            }
        }

        return false;
    }

    // ============================================================
    // 业务逻辑 - 存入
    // ============================================================

    /**
     * 存入物品（支持批量堆叠）
     * @param player 操作玩家
     * @param hand 手持物品
     */
    private void storeItem(Player player, ItemStack hand) {
        // 验证物品有效性
        if (hand == null || hand.getType() == Material.AIR) {
            player.sendMessage(plugin.getMessage("memento-empty-hand"));
            return;
        }

        // 检查是否允许存入
        if (!isAllowedToStore(hand)) {
            player.sendMessage(plugin.getMessage("memento-invalid-lore"));
            return;
        }

        // 获取目标玩家（管理员查看他人仓库时操作目标玩家数据）
        String targetPlayerName = viewingTarget.getOrDefault(player, player.getName());
        Main.MementoStorage storage = plugin.getMementoStorage(targetPlayerName);
        int amount = hand.getAmount();
        String itemName = getItemName(hand);

        int remaining = amount;
        int storedCount = 0;

        // 第一阶段：合并到已有的相同物品槽位
        storedCount += mergeToExistingSlots(storage, hand, remaining);
        remaining = amount - storedCount;

        // 第二阶段：放入新的空槽位
        if (remaining > 0) {
            storedCount += addToNewSlots(storage, player, hand, remaining);
        }

        // 处理存入结果
        if (storedCount > 0) {
            hand.setAmount(hand.getAmount() - storedCount);
            sendStoreMessage(player, itemName, storedCount);
            plugin.saveAllMementos();
            refreshGUI(player);
        }
    }

    /**
     * 合并到已有相同物品的槽位
     */
    private int mergeToExistingSlots(Main.MementoStorage storage, ItemStack hand, int maxAmount) {
        int remaining = maxAmount;
        int stored = 0;

        for (Map.Entry<Integer, ItemStack> entry : storage.getAllItems().entrySet()) {
            int slot = entry.getKey();
            ItemStack existing = entry.getValue();

            if (existing != null && existing.isSimilar(hand)) {
                int maxStack = existing.getMaxStackSize();
                int currentAmount = existing.getAmount();
                int canAdd = Math.min(remaining, maxStack - currentAmount);

                if (canAdd > 0) {
                    existing.setAmount(currentAmount + canAdd);
                    storage.addItem(slot, existing, storage.getStoredDate(slot));
                    remaining -= canAdd;
                    stored += canAdd;
                    if (remaining == 0) break;
                }
            }
        }
        return stored;
    }

    /**
     * 放入新的空槽位
     */
    private int addToNewSlots(Main.MementoStorage storage, Player player, ItemStack hand, int remaining) {
        int stored = 0;

        while (remaining > 0) {
            int slot = storage.getNextEmptySlot();
            if (slot == -1) {
                player.sendMessage(plugin.getMessage("memento-full"));
                break;
            }

            int toStore = Math.min(remaining, hand.getMaxStackSize());
            ItemStack toStoreItem = hand.clone();
            toStoreItem.setAmount(toStore);
            storage.addItem(slot, toStoreItem);
            remaining -= toStore;
            stored += toStore;
        }
        return stored;
    }

    /**
     * 发送存入成功消息
     */
    private void sendStoreMessage(Player player, String itemName, int count) {
        String msg = plugin.getMessage("memento-stored").replace("{name}", itemName);
        if (count > 1) {
            msg = msg + " §7(x" + count + ")";
        }
        player.sendMessage(msg);
    }

    // ============================================================
    // 业务逻辑 - 取出
    // ============================================================

    /**
     * 取出物品（支持批量取出）
     * @param player 操作玩家
     * @param clicked 点击的物品
     */
    private void takeItem(Player player, ItemStack clicked) {
        ItemMeta meta = clicked.getItemMeta();
        if (meta == null || !meta.hasLore()) return;

        int itemNumber = extractItemNumber(meta.getLore());
        if (itemNumber == -1) return;

        String targetPlayerName = viewingTarget.getOrDefault(player, player.getName());
        Main.MementoStorage storage = plugin.getMementoStorage(targetPlayerName);
        ItemStack item = storage.getItem(itemNumber);
        if (item == null || item.getType() == Material.AIR) return;

        int itemAmount = item.getAmount();
        String itemName = getItemName(item);

        // 计算可取出数量
        int canTake = calculateTakeAmount(player, item, itemAmount);
        if (canTake <= 0) {
            player.sendMessage(plugin.getMessage("memento-inventory-full"));
            return;
        }

        // 执行取出
        if (canTake >= itemAmount) {
            storage.removeItem(itemNumber);
            player.getInventory().addItem(item.clone());
        } else {
            item.setAmount(itemAmount - canTake);
            storage.addItem(itemNumber, item, storage.getStoredDate(itemNumber));
            ItemStack toGive = item.clone();
            toGive.setAmount(canTake);
            player.getInventory().addItem(toGive);
        }

        sendTakeMessage(player, itemName, canTake);
        plugin.saveAllMementos();
        refreshGUI(player);
    }

    /**
     * 计算可以取出的物品数量（考虑背包空间）
     */
    private int calculateTakeAmount(Player player, ItemStack item, int itemAmount) {
        int canTake = 0;
        int freeSlots = 0;

        // 统计空格子
        for (ItemStack invItem : player.getInventory().getContents()) {
            if (invItem == null || invItem.getType() == Material.AIR) {
                freeSlots++;
            }
        }

        if (freeSlots > 0) {
            canTake = itemAmount;
        } else {
            // 没有空格子，尝试合并到已有的相同物品
            for (ItemStack invItem : player.getInventory().getContents()) {
                if (invItem != null && invItem.isSimilar(item)) {
                    int maxStack = invItem.getMaxStackSize();
                    int space = maxStack - invItem.getAmount();
                    canTake += space;
                    if (canTake >= itemAmount) {
                        canTake = itemAmount;
                        break;
                    }
                }
            }
        }

        return Math.min(canTake, itemAmount);
    }

    /**
     * 发送取出成功消息
     */
    private void sendTakeMessage(Player player, String itemName, int count) {
        String msg = plugin.getMessage("memento-taken").replace("{name}", itemName);
        if (count > 1) {
            msg = msg + " §7(x" + count + ")";
        }
        player.sendMessage(msg);
    }

    // ============================================================
    // 辅助方法
    // ============================================================

    /**
     * 从 Lore 中提取物品编号
     * @param lore 物品 Lore 列表
     * @return 物品编号，-1 表示未找到
     */
    private int extractItemNumber(List<String> lore) {
        for (String line : lore) {
            if (line.contains("§7编号: §e")) {
                try {
                    return Integer.parseInt(line.replace("§7编号: §e", ""));
                } catch (NumberFormatException ignored) {}
            }
        }
        return -1;
    }

    /**
     * 获取物品的显示名称
     * @param item 物品
     * @return 显示名称（优先使用自定义名称，否则使用材质名）
     */
    private String getItemName(ItemStack item) {
        if (item == null) return "物品";
        ItemMeta meta = item.getItemMeta();
        if (meta != null && meta.hasDisplayName()) {
            return meta.getDisplayName();
        }
        return item.getType().name();
    }

    /**
     * 刷新 GUI
     * @param player 玩家
     */
    private void refreshGUI(Player player) {
        String currentTarget = viewingTarget.get(player);
        player.closeInventory();

        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (currentTarget != null && !currentTarget.equals(player.getName())) {
                openForAdmin(player, currentTarget);
            } else {
                open(player);
            }
        }, 2L);
    }
}