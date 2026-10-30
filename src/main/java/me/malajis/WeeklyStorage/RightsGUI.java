package me.malajis.WeeklyStorage;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.*;

public class RightsGUI implements Listener {

    private final Main plugin;
    private final Set<Player> openInventories = new HashSet<>();
    private final Map<Player, Map<Integer, String>> slotRights = new HashMap<>();

    public RightsGUI(Main plugin) {
        this.plugin = plugin;
    }

    public void open(Player player) {
        List<String> rights = plugin.getPlayerRights(player.getName());
        List<String> claimed = plugin.getPlayerClaimed(player.getName());

        int size = Math.max(9, ((rights.size() + 8) / 9) * 9);
        size = Math.min(size, 54);
        if (rights.isEmpty()) size = 9;

        String title = plugin.getRightsGuiTitle();
        if (title == null || title.isEmpty()) title = "§6§l我的权益";

        Inventory inv = Bukkit.createInventory(null, size, title);
        Map<Integer, String> slotMap = new HashMap<>();

        if (rights.isEmpty()) {
            ItemStack empty = new ItemStack(Material.BARRIER);
            ItemMeta meta = empty.getItemMeta();
            if (meta != null) {
                meta.setDisplayName("§c暂无权益");
                meta.setLore(Arrays.asList("§7你目前没有任何权益"));
                empty.setItemMeta(meta);
            }
            inv.setItem(4, empty);
        } else {
            Map<String, Integer> totals = new LinkedHashMap<>();
            for (String key : rights) {
                totals.merge(Main.getBaseName(key), 1, Integer::sum);
            }

            Map<String, Integer> seen = new HashMap<>();
            int shown = Math.min(rights.size(), size);
            for (int i = 0; i < shown; i++) {
                String instanceKey = rights.get(i);
                String baseName = Main.getBaseName(instanceKey);
                boolean isClaimed = claimed.contains(instanceKey);
                Main.RightConfig config = plugin.getRightConfigs().get(baseName);

                ItemStack displayItem;
                if (config != null && !config.getItems().isEmpty()) {
                    displayItem = config.getItems().get(0).clone();
                } else {
                    displayItem = new ItemStack(Material.PAPER);
                }

                int index = seen.merge(baseName, 1, Integer::sum);
                int total = totals.getOrDefault(baseName, index);

                ItemMeta meta = displayItem.getItemMeta();
                if (meta != null) {
                    meta.setDisplayName("§6" + baseName);
                    List<String> lore = new ArrayList<>(meta.hasLore() ? meta.getLore() : new ArrayList<>());
                    lore.add("");
                    lore.add("§7状态: " + (isClaimed ? "§a✓ 已领取" : "§e✦ 未领取 §7(点击领取)"));
                    if (total > 1) {
                        lore.add("§8第 " + index + " / " + total + " 份");
                    }
                    if (config != null && !config.getCommands().isEmpty()) {
                        lore.add("§7包含命令: §f" + config.getCommands().size() + " 条");
                    }
                    meta.setLore(lore);
                    displayItem.setItemMeta(meta);
                }

                inv.setItem(i, displayItem);
                slotMap.put(i, instanceKey);
            }

            if (rights.size() > size) {
                player.sendMessage("§c权益数量过多，界面只显示前 " + size + " 份");
            }
        }

        slotRights.put(player, slotMap);
        player.openInventory(inv);
        openInventories.add(player);
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player)) return;
        Player player = (Player) event.getWhoClicked();
        if (!openInventories.contains(player)) return;

        event.setCancelled(true);

        int slot = event.getSlot();
        Map<Integer, String> slotMap = slotRights.get(player);
        if (slotMap == null) return;

        String instanceKey = slotMap.get(slot);
        if (instanceKey == null) return;

        List<String> claimed = plugin.getPlayerClaimed(player.getName());
        if (claimed.contains(instanceKey)) return;

        claimSingleRight(player, instanceKey);
    }

    private void claimSingleRight(Player player, String instanceKey) {
        String playerName = player.getName();
        Main.RightConfig config = plugin.getRightConfigs().get(Main.getBaseName(instanceKey));
        if (config == null) return;

        for (ItemStack item : config.getItems()) {
            addItemToInventory(player, item.clone());
        }
        for (String cmd : config.getCommands()) {
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd.replace("{player}", playerName));
        }

        plugin.markRightAsClaimed(playerName, instanceKey);
        player.sendMessage(plugin.getMessage("rights-claim-success").replace("{count}", "1"));
        player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1.0f, 1.0f);

        player.closeInventory();
        Bukkit.getScheduler().runTaskLater(plugin, () -> open(player), 2L);
    }

    private void addItemToInventory(Player player, ItemStack item) {
        if (item == null || item.getType() == Material.AIR) return;
        if (player.getInventory().firstEmpty() == -1) {
            player.getWorld().dropItem(player.getLocation(), item);
            player.sendMessage(plugin.getMessage("inventory-full"));
        } else {
            player.getInventory().addItem(item);
        }
    }

    @EventHandler
    public void onInventoryClose(InventoryCloseEvent event) {
        if (!(event.getPlayer() instanceof Player)) return;
        Player player = (Player) event.getPlayer();
        openInventories.remove(player);
        slotRights.remove(player);
    }
}
