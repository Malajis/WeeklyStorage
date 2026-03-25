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
 */
public class MementoGUI implements Listener {

    private final Main plugin;
    private final Map<Player, Integer> openInventories = new HashMap<>();
    private final Map<Player, String> viewingTarget = new HashMap<>();
    private Set<Material> allowedMaterials;

    public MementoGUI(Main plugin) {
        this.plugin = plugin;
        reloadAllowedMaterials();
    }

    public void reloadAllowedMaterials() {
        Set<Material> materials = new HashSet<>();
        for (String name : plugin.getAllowedMaterials()) {
            try {
                materials.add(Material.valueOf(name.toUpperCase().trim()));
            } catch (IllegalArgumentException e) {
                plugin.getLogger().warning("无效的材质名称: " + name);
            }
        }
        this.allowedMaterials = materials;
    }

    public void open(Player player) {
        openForPlayer(player, player.getName());
    }

    public void openForAdmin(Player admin, String targetPlayerName) {
        openForPlayer(admin, targetPlayerName);
        viewingTarget.put(admin, targetPlayerName);
    }

    private void openForPlayer(Player viewer, String targetPlayerName) {
        try {
            Main.MementoStorage storage = plugin.getMementoStorage(targetPlayerName);
            int maxSize = plugin.getMaxMementoSize();
            String title = plugin.getGuiTitle();
            if (title == null || title.isEmpty()) title = "§8§l纪念品仓库";

            String displayTitle = viewer.getName().equals(targetPlayerName)
                    ? title : "§6" + targetPlayerName + "的" + title;

            Inventory inv = Bukkit.createInventory(null, maxSize, displayTitle);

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

            viewer.openInventory(inv);
            openInventories.put(viewer, inv.hashCode());
        } catch (Exception e) {
            plugin.getLogger().severe("打开纪念品仓库失败: " + e.getMessage());
            viewer.sendMessage("§c打开仓库失败，请联系管理员！");
        }
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player)) return;
        Player player = (Player) event.getWhoClicked();
        if (!openInventories.containsKey(player)) return;

        if (event.getClickedInventory() != null && event.getClickedInventory().getType() == InventoryType.PLAYER) {
            event.setCancelled(true);
            ItemStack clicked = event.getCurrentItem();
            if (clicked != null && clicked.getType() != Material.AIR) {
                storeItem(player, clicked);
            }
            return;
        }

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
        viewingTarget.remove(player);
    }

    private boolean isAllowedToStore(ItemStack item) {
        if (item == null || item.getType() == Material.AIR) return false;
        if (allowedMaterials != null && allowedMaterials.contains(item.getType())) return true;

        ItemMeta meta = item.getItemMeta();
        if (meta != null && meta.hasLore()) {
            for (String keyword : plugin.getAllowedLore()) {
                for (String line : meta.getLore()) {
                    if (line.contains(keyword)) return true;
                }
            }
        }
        return false;
    }

    private void storeItem(Player player, ItemStack hand) {
        if (hand == null || hand.getType() == Material.AIR) {
            player.sendMessage(plugin.getMessage("memento-empty-hand"));
            return;
        }
        if (!isAllowedToStore(hand)) {
            player.sendMessage(plugin.getMessage("memento-invalid-lore"));
            return;
        }

        String targetPlayerName = viewingTarget.getOrDefault(player, player.getName());
        Main.MementoStorage storage = plugin.getMementoStorage(targetPlayerName);
        int amount = hand.getAmount();
        String itemName = getItemName(hand);

        int remaining = amount;
        int storedCount = 0;

        for (Map.Entry<Integer, ItemStack> entry : storage.getAllItems().entrySet()) {
            int slot = entry.getKey();
            ItemStack existing = entry.getValue();
            if (existing != null && existing.isSimilar(hand)) {
                int maxStack = existing.getMaxStackSize();
                int canAdd = Math.min(remaining, maxStack - existing.getAmount());
                if (canAdd > 0) {
                    existing.setAmount(existing.getAmount() + canAdd);
                    storage.addItem(slot, existing, storage.getStoredDate(slot));
                    remaining -= canAdd;
                    storedCount += canAdd;
                    if (remaining == 0) break;
                }
            }
        }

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
            storedCount += toStore;
        }

        if (storedCount > 0) {
            hand.setAmount(hand.getAmount() - storedCount);
            String msg = plugin.getMessage("memento-stored").replace("{name}", itemName);
            if (storedCount > 1) msg = msg + " §7(x" + storedCount + ")";
            player.sendMessage(msg);
            plugin.saveAllMementos();
            refreshGUI(player);
        }
    }

    private void takeItem(Player player, ItemStack clicked) {
        ItemMeta meta = clicked.getItemMeta();
        if (meta == null || !meta.hasLore()) return;

        int itemNumber = -1;
        for (String line : meta.getLore()) {
            if (line.contains("§7编号: §e")) {
                try { itemNumber = Integer.parseInt(line.replace("§7编号: §e", "")); }
                catch (NumberFormatException ignored) {}
                break;
            }
        }
        if (itemNumber == -1) return;

        String targetPlayerName = viewingTarget.getOrDefault(player, player.getName());
        Main.MementoStorage storage = plugin.getMementoStorage(targetPlayerName);
        ItemStack item = storage.getItem(itemNumber);
        if (item == null || item.getType() == Material.AIR) return;

        int itemAmount = item.getAmount();
        String itemName = getItemName(item);

        int canTake = 0;
        int freeSlots = 0;
        for (ItemStack invItem : player.getInventory().getContents()) {
            if (invItem == null || invItem.getType() == Material.AIR) freeSlots++;
        }

        if (freeSlots > 0) {
            canTake = itemAmount;
        } else {
            for (ItemStack invItem : player.getInventory().getContents()) {
                if (invItem != null && invItem.isSimilar(item)) {
                    int space = invItem.getMaxStackSize() - invItem.getAmount();
                    canTake += space;
                    if (canTake >= itemAmount) { canTake = itemAmount; break; }
                }
            }
        }
        canTake = Math.min(canTake, itemAmount);

        if (canTake <= 0) {
            player.sendMessage(plugin.getMessage("memento-inventory-full"));
            return;
        }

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

        String msg = plugin.getMessage("memento-taken").replace("{name}", itemName);
        if (canTake > 1) msg = msg + " §7(x" + canTake + ")";
        player.sendMessage(msg);
        plugin.saveAllMementos();
        refreshGUI(player);
    }

    private String getItemName(ItemStack item) {
        if (item == null) return "物品";
        ItemMeta meta = item.getItemMeta();
        return (meta != null && meta.hasDisplayName()) ? meta.getDisplayName() : item.getType().name();
    }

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