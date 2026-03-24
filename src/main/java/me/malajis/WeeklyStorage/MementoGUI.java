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
 * 纪念品仓库 GUI
 */
public class MementoGUI implements Listener {

    private final Main plugin;
    private final Map<Player, Integer> openInventories = new HashMap<>();

    public MementoGUI(Main plugin) {
        this.plugin = plugin;
        Bukkit.getPluginManager().registerEvents(this, plugin);
    }

    // ============================================================
    // GUI 打开与刷新
    // ============================================================

    /**
     * 打开玩家的纪念品仓库
     */
    public void open(Player player) {
        Main.MementoStorage storage = plugin.getMementoStorage(player.getName());
        Inventory inv = Bukkit.createInventory(null, plugin.getMaxMementoSize(), plugin.getGuiTitle());

        // 放置已存入的物品
        for (Map.Entry<Integer, ItemStack> entry : storage.getAllItems().entrySet()) {
            int slot = entry.getKey() - 1;
            if (slot >= 0 && slot < inv.getSize()) {
                ItemStack item = entry.getValue();
                if (item == null || item.getType() == Material.AIR) continue;

                ItemStack displayItem = item.clone();
                ItemMeta meta = displayItem.getItemMeta();
                if (meta != null) {
                    List<String> lore = meta.getLore();
                    if (lore == null) lore = new ArrayList<>();
                    lore.add("");
                    lore.add("§7编号: §e" + entry.getKey());
                    meta.setLore(lore);
                    displayItem.setItemMeta(meta);
                }
                inv.setItem(slot, displayItem);
            }
        }

        player.openInventory(inv);
        openInventories.put(player, inv.hashCode());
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
        if (event.getClickedInventory() != null && event.getClickedInventory().getType() == InventoryType.PLAYER) {
            event.setCancelled(true);
            ItemStack clicked = event.getCurrentItem();
            if (clicked != null && clicked.getType() != Material.AIR) {
                storeItem(player, clicked);
            }
            return;
        }

        // 点击仓库区域 -> 取出物品
        if (event.getClickedInventory() != null && event.getClickedInventory().getType() == InventoryType.CHEST) {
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
    }

    // ============================================================
    // 业务逻辑
    // ============================================================

    /**
     * 存入物品
     */
    private void storeItem(Player player, ItemStack hand) {
        // 验证物品
        if (hand == null || hand.getType() == Material.AIR) {
            player.sendMessage(plugin.getMessage("memento-empty-hand"));
            return;
        }

        ItemMeta meta = hand.getItemMeta();
        if (meta == null || !meta.hasLore()) {
            player.sendMessage(plugin.getMessage("memento-invalid-lore"));
            return;
        }

        // 检查 Lore 是否允许存入
        List<String> lore = meta.getLore();
        boolean allowed = plugin.getAllowedLore().stream()
                .anyMatch(keyword -> lore.stream().anyMatch(line -> line.contains(keyword)));

        if (!allowed) {
            player.sendMessage(plugin.getMessage("memento-invalid-lore"));
            return;
        }

        // 获取空槽位
        Main.MementoStorage storage = plugin.getMementoStorage(player.getName());
        int slot = storage.getNextEmptySlot();

        if (slot == -1) {
            player.sendMessage(plugin.getMessage("memento-full"));
            return;
        }

        // 执行存入
        String itemName = meta.hasDisplayName() ? meta.getDisplayName() : hand.getType().name();
        ItemStack toStore = hand.clone();
        toStore.setAmount(1);
        hand.setAmount(hand.getAmount() - 1);
        storage.addItem(slot, toStore);

        player.sendMessage(plugin.getMessage("memento-stored").replace("{name}", itemName));
        plugin.saveAllMementos();

        // 刷新 GUI
        refreshGUI(player);
    }

    /**
     * 取出物品
     */
    private void takeItem(Player player, ItemStack clicked) {
        ItemMeta meta = clicked.getItemMeta();
        if (meta == null || !meta.hasLore()) return;

        // 从 Lore 中提取物品编号
        int itemNumber = extractItemNumber(meta.getLore());
        if (itemNumber == -1) return;

        Main.MementoStorage storage = plugin.getMementoStorage(player.getName());
        ItemStack item = storage.getItem(itemNumber);
        if (item == null || item.getType() == Material.AIR) return;

        // 检查背包空间
        if (player.getInventory().firstEmpty() == -1) {
            player.sendMessage(plugin.getMessage("memento-inventory-full"));
            return;
        }

        // 执行取出
        storage.removeItem(itemNumber);
        player.getInventory().addItem(item.clone());

        String itemName = meta.hasDisplayName() ? meta.getDisplayName() : item.getType().name();
        player.sendMessage(plugin.getMessage("memento-taken").replace("{name}", itemName));
        plugin.saveAllMementos();

        // 刷新 GUI
        refreshGUI(player);
    }

    /**
     * 从 Lore 中提取物品编号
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
     * 刷新 GUI
     */
    private void refreshGUI(Player player) {
        player.closeInventory();
        open(player);
    }
}