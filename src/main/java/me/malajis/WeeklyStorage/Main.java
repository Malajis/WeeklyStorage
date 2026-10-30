package me.malajis.WeeklyStorage;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.*;

/**
 * WeeklyStorage 主类
 * <p>
 * 功能说明：
 * 1. 纪念品仓库 - 玩家可以存入/取出带有特定Lore或指定材质的纪念品
 * 2. 权益系统 - 管理玩家购买的氪金权益，支持自动发放和手动领取
 * </p>
 */
public class Main extends JavaPlugin implements Listener {

    /** 权益实例 key 的分隔符（如 "神奇的鞘翅#2" 表示同一权益的第 2 份） */
    public static final String INSTANCE_SEPARATOR = "#";

    // ============================================================
    // 权益系统数据
    // ============================================================

    /** 玩家拥有的权益列表 (玩家名 -> 权益名称列表) */
    private Map<String, List<String>> playerRights = new HashMap<>();

    /** 玩家已发放的权益列表 (玩家名 -> 已发放名称列表) */
    private Map<String, List<String>> claimedRights = new HashMap<>();

    /** 权益配置 (权益名称 -> 权益配置) */
    private Map<String, RightConfig> rightConfigs = new HashMap<>();

    /** 权益系统开关（仅控制自动发放，管理员仍可手动操作） */
    private boolean rightsEnabled;

    // ============================================================
    // 纪念品仓库数据
    // ============================================================

    /** 玩家纪念品仓库数据 (玩家名 -> 仓库存储对象) */
    private Map<String, MementoStorage> playerMementos = new HashMap<>();

    /** 允许存入的Lore关键词列表 */
    private List<String> allowedLore = new ArrayList<>();

    /** 允许存入的材质列表 */
    private List<String> allowedMaterials = new ArrayList<>();

    /** 仓库最大容量（格数） */
    private int maxMementoSize;

    /** GUI标题 */
    private String guiTitle;

    /** 数据存储目录名 */
    private String mementoFolder;

    /** 是否允许重复存入相同物品 */
    private boolean allowDuplicate;

    /** 权益GUI标题 */
    private String rightsGuiTitle;

    /** 纪念品仓库GUI实例 */
    private MementoGUI mementoGUI;

    /** 权益查看GUI实例 */
    private RightsGUI rightsGUI;

    // ============================================================
    // 配置文件路径
    // ============================================================

    private String rightsFile;
    private String rightsDataFile;
    private String rightsClaimedFile;

    // ============================================================
    // 语言配置
    // ============================================================

    /** 所有可配置的消息文本 */
    private Map<String, String> messages = new HashMap<>();

    // ============================================================
    // 插件生命周期
    // ============================================================

    @Override
    public void onEnable() {
        initializeDataFolders();
        loadConfigurations();
        loadData();
        registerComponents();
        logStartupInfo();
    }

    @Override
    public void onDisable() {
        saveAllMementos();
        saveRightsData();
        saveClaimedData();
        getLogger().info("WeeklyStorage 插件已卸载");
    }

    // ============================================================
    // 初始化与加载
    // ============================================================

    private void initializeDataFolders() {
        getDataFolder().mkdirs();
        saveDefaultConfig();
        saveResource("rights.yml", false);
    }

    private void loadConfigurations() {
        loadConfig();
        loadMessages();
    }

    private void loadData() {
        loadRightsConfig();
        loadRightsData();
        loadClaimedData();
        loadAllMementos();
        cleanupDeletedRights();
        normalizeClaimedRights();
    }

    private void registerComponents() {
        mementoGUI = new MementoGUI(this);
        rightsGUI = new RightsGUI(this);
        getServer().getPluginManager().registerEvents(mementoGUI, this);
        getServer().getPluginManager().registerEvents(rightsGUI, this);
        getServer().getPluginManager().registerEvents(this, this);
        getCommand("ws").setExecutor(new CommandHandler(this));
        getCommand("ws").setTabCompleter(new CommandTabCompleter(this));
    }

    private void logStartupInfo() {
        getLogger().info("=== WeeklyStorage 插件已启用 ===");
        getLogger().info("已加载权益配置: " + rightConfigs.size() + " 个");
        getLogger().info("已加载玩家权益: " + playerRights.size() + " 人");
        getLogger().info("已加载已发放记录: " + claimedRights.size() + " 人");
        getLogger().info("已加载纪念品仓库: " + playerMementos.size() + " 人");
        getLogger().info("权益自动发放: " + (rightsEnabled ? "§a已启用" : "§c已关闭"));
    }

    // ============================================================
    // 配置加载
    // ============================================================

    private void loadConfig() {
        reloadConfig();
        updateConfigWithDefaults();

        rightsEnabled = getConfig().getBoolean("rights.enabled", false);
        rightsFile = getConfig().getString("rights.rights-file", "rights.yml");
        rightsDataFile = getConfig().getString("rights.data-file", "rights_data.yml");
        rightsClaimedFile = getConfig().getString("rights.claimed-file", "rights_claimed.yml");

        allowedLore = getConfig().getStringList("memento.allowed-lore");
        allowedMaterials = getConfig().getStringList("memento.allowed-materials");
        maxMementoSize = Math.min(getConfig().getInt("memento.max-size", 54), 54);
        guiTitle = getConfig().getString("memento.gui-title", "§6§l纪念品仓库");
        mementoFolder = getConfig().getString("memento.data-folder", "memento");
        allowDuplicate = getConfig().getBoolean("memento.allow-duplicate", true);

        rightsGuiTitle = getConfig().getString("rights.gui-title", "§6§l我的权益");
    }

    private void updateConfigWithDefaults() {
        boolean changed = false;
        InputStream defaultStream = getResource("config.yml");
        if (defaultStream == null) return;

        YamlConfiguration defaultConfig = YamlConfiguration.loadConfiguration(
                new InputStreamReader(defaultStream, StandardCharsets.UTF_8));

        changed |= mergeConfigSection(getConfig(), defaultConfig);

        if (changed) {
            saveConfig();
            getLogger().info("配置文件已自动更新，补全了缺失的配置项");
        }
    }

    private boolean mergeConfigSection(ConfigurationSection current, ConfigurationSection defaults) {
        boolean changed = false;
        for (String key : defaults.getKeys(false)) {
            if (defaults.isConfigurationSection(key)) {
                ConfigurationSection defaultSub = defaults.getConfigurationSection(key);
                ConfigurationSection currentSub = current.getConfigurationSection(key);
                if (currentSub == null) {
                    current.createSection(key);
                    currentSub = current.getConfigurationSection(key);
                    changed = true;
                }
                if (currentSub != null && defaultSub != null) {
                    changed |= mergeConfigSection(currentSub, defaultSub);
                }
            } else {
                if (!current.isSet(key)) {
                    current.set(key, defaults.get(key));
                    changed = true;
                }
            }
        }
        return changed;
    }

    private void loadMessages() {
        messages.clear();
        ConfigurationSection msgSection = getConfig().getConfigurationSection("messages");
        if (msgSection != null) {
            for (String key : msgSection.getKeys(true)) {
                messages.put(key, msgSection.getString(key));
            }
        }
    }

    public String getMessage(String key) {
        String prefix = getConfig().getString("messages.prefix", "§7[§6周目仓库§7] ");
        String message = messages.getOrDefault(key, "§c未知消息: " + key);
        return prefix + message;
    }

    public String getRawMessage(String key) {
        return messages.getOrDefault(key, "§c未知消息: " + key);
    }

    // ============================================================
    // 权益系统 - 数据持久化
    // ============================================================

    public void loadRightsConfig() {
        rightConfigs.clear();
        File file = new File(getDataFolder(), rightsFile);
        if (!file.exists()) {
            getLogger().warning("权益配置文件不存在: " + rightsFile);
            return;
        }

        YamlConfiguration config = YamlConfiguration.loadConfiguration(file);
        for (String name : config.getKeys(false)) {
            if (name.contains(INSTANCE_SEPARATOR)) {
                getLogger().warning("权益配置名称不能包含 # 符号，已跳过: " + name);
                continue;
            }
            try {
                List<ItemStack> items = new ArrayList<>();
                List<Map<?, ?>> itemList = config.getMapList(name + ".items");

                for (Map<?, ?> itemMap : itemList) {
                    try {
                        Map<String, Object> itemData = new HashMap<>();
                        for (Map.Entry<?, ?> entry : itemMap.entrySet()) {
                            if (entry.getKey() != null) {
                                itemData.put(entry.getKey().toString(), entry.getValue());
                            }
                        }
                        items.add(ItemStack.deserialize(itemData));
                    } catch (Exception e) {
                        getLogger().warning("加载物品失败: " + e.getMessage() + "，跳过此物品");
                    }
                }

                List<String> commands = config.getStringList(name + ".commands");
                rightConfigs.put(name, new RightConfig(name, items, commands));
                getLogger().info("成功加载权益: " + name);
            } catch (Exception e) {
                getLogger().warning("加载权益配置失败: " + name + " - " + e.getMessage());
            }
        }
        getLogger().info("加载了 " + rightConfigs.size() + " 个权益配置");
    }

    private void loadRightsData() {
        playerRights.clear();
        File file = new File(getDataFolder(), rightsDataFile);
        if (!file.exists()) return;

        YamlConfiguration config = YamlConfiguration.loadConfiguration(file);
        for (String playerName : config.getKeys(false)) {
            playerRights.put(playerName, config.getStringList(playerName));
        }
    }

    private void loadClaimedData() {
        claimedRights.clear();
        File file = new File(getDataFolder(), rightsClaimedFile);
        if (!file.exists()) return;

        YamlConfiguration config = YamlConfiguration.loadConfiguration(file);
        for (String playerName : config.getKeys(false)) {
            claimedRights.put(playerName, config.getStringList(playerName));
        }
    }

    public void saveRightsData() {
        File file = new File(getDataFolder(), rightsDataFile);
        YamlConfiguration config = new YamlConfiguration();
        for (Map.Entry<String, List<String>> entry : playerRights.entrySet()) {
            config.set(entry.getKey(), entry.getValue());
        }
        try {
            config.save(file);
        } catch (Exception e) {
            getLogger().severe("保存权益数据失败: " + e.getMessage());
        }
    }

    public void saveClaimedData() {
        File file = new File(getDataFolder(), rightsClaimedFile);
        YamlConfiguration config = new YamlConfiguration();
        for (Map.Entry<String, List<String>> entry : claimedRights.entrySet()) {
            config.set(entry.getKey(), entry.getValue());
        }
        try {
            config.save(file);
        } catch (Exception e) {
            getLogger().severe("保存已发放记录失败: " + e.getMessage());
        }
    }

    private void cleanupDeletedRights() {
        boolean changed = false;

        Iterator<Map.Entry<String, List<String>>> it = playerRights.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<String, List<String>> entry = it.next();
            List<String> rights = entry.getValue();
            if (rights.removeIf(name -> !rightConfigs.containsKey(getBaseName(name)))) {
                changed = true;
            }
            if (rights.isEmpty()) {
                it.remove();
            }
        }

        Iterator<Map.Entry<String, List<String>>> claimedIt = claimedRights.entrySet().iterator();
        while (claimedIt.hasNext()) {
            Map.Entry<String, List<String>> entry = claimedIt.next();
            List<String> claimed = entry.getValue();
            if (claimed.removeIf(name -> !rightConfigs.containsKey(getBaseName(name)))) {
                changed = true;
            }
            if (claimed.isEmpty()) {
                claimedIt.remove();
            }
        }

        if (changed) {
            saveRightsData();
            saveClaimedData();
            getLogger().info("已清理不存在的权益记录");
        }
    }

    /**
     * 修复数据：已发放记录必须是拥有记录的子集。
     * 防止手改配置文件或历史 Bug 造成“已发放了实际没有的权益”。
     */
    private void normalizeClaimedRights() {
        boolean changed = false;

        Iterator<Map.Entry<String, List<String>>> it = claimedRights.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<String, List<String>> entry = it.next();
            List<String> owned = playerRights.get(entry.getKey());
            if (owned == null) {
                it.remove();
                changed = true;
                continue;
            }
            if (entry.getValue().removeIf(key -> !owned.contains(key))) {
                changed = true;
            }
            if (entry.getValue().isEmpty()) {
                it.remove();
            }
        }

        if (changed) {
            saveClaimedData();
            getLogger().info("已修复异常的权益发放记录");
        }
    }

    // ============================================================
    // 纪念品仓库 - 数据持久化
    // ============================================================

    private void loadAllMementos() {
        playerMementos.clear();
        File folder = new File(getDataFolder(), mementoFolder);
        if (!folder.exists()) {
            folder.mkdirs();
            return;
        }

        File[] files = folder.listFiles((dir, name) -> name.endsWith(".yml"));
        if (files == null) return;

        for (File file : files) {
            String playerName = file.getName().replace(".yml", "");
            MementoStorage storage = new MementoStorage();
            YamlConfiguration config = YamlConfiguration.loadConfiguration(file);
            ConfigurationSection itemsSection = config.getConfigurationSection("items");

            if (itemsSection != null) {
                for (String key : itemsSection.getKeys(false)) {
                    try {
                        int slot = Integer.parseInt(key);
                        ConfigurationSection itemSection = itemsSection.getConfigurationSection(key);
                        if (itemSection == null) continue;

                        Map<String, Object> itemData = new HashMap<>();
                        for (String dataKey : itemSection.getKeys(false)) {
                            if (!dataKey.equals("stored_date")) {
                                itemData.put(dataKey, itemSection.get(dataKey));
                            }
                        }
                        String storedDate = itemsSection.getString(key + ".stored_date");
                        storage.addItem(slot, ItemStack.deserialize(itemData), storedDate);
                    } catch (Exception e) {
                        getLogger().warning("加载玩家 " + playerName + " 的物品失败 (槽位 " + key + "): " + e.getMessage());
                    }
                }
            }
            playerMementos.put(playerName, storage);
        }
    }

    public void saveAllMementos() {
        File folder = new File(getDataFolder(), mementoFolder);
        if (!folder.exists()) folder.mkdirs();

        for (Map.Entry<String, MementoStorage> entry : playerMementos.entrySet()) {
            String playerName = entry.getKey();
            MementoStorage storage = entry.getValue();
            File file = new File(folder, playerName + ".yml");
            YamlConfiguration config = new YamlConfiguration();

            for (int slot = 1; slot <= maxMementoSize; slot++) {
                ItemStack item = storage.getItem(slot);
                if (item != null && item.getType() != Material.AIR) {
                    Map<String, Object> serialized = item.serialize();
                    for (Map.Entry<String, Object> dataEntry : serialized.entrySet()) {
                        config.set("items." + slot + "." + dataEntry.getKey(), dataEntry.getValue());
                    }
                    config.set("items." + slot + ".stored_date", storage.getStoredDate(slot));
                }
            }

            try {
                config.save(file);
            } catch (Exception e) {
                getLogger().severe("保存玩家 " + playerName + " 的纪念品仓库失败: " + e.getMessage());
            }
        }
    }

    public MementoStorage getMementoStorage(String playerName) {
        return playerMementos.computeIfAbsent(playerName, k -> new MementoStorage());
    }

    public MementoGUI getMementoGUI() {
        return mementoGUI;
    }

    public RightsGUI getRightsGUI() {
        return rightsGUI;
    }

    public String getRightsGuiTitle() {
        return rightsGuiTitle;
    }

    // ============================================================
    // Getter 方法
    // ============================================================

    public List<String> getAllowedLore() { return allowedLore; }
    public List<String> getAllowedMaterials() { return allowedMaterials; }
    public int getMaxMementoSize() { return maxMementoSize; }
    public String getGuiTitle() { return guiTitle; }
    public boolean isAllowDuplicate() { return allowDuplicate; }
    public boolean isRightsEnabled() { return rightsEnabled; }

    // ============================================================
    // 权益系统 - 核心业务逻辑
    // ============================================================

    /**
     * 取权益的基础名称：去掉 "#数字" 实例后缀。
     * 例如 "神奇的鞘翅#2" -> "神奇的鞘翅"，"神奇的鞘翅" -> "神奇的鞘翅"。
     */
    public static String getBaseName(String name) {
        if (name == null) return null;
        int idx = name.lastIndexOf(INSTANCE_SEPARATOR);
        if (idx <= 0 || idx == name.length() - 1) return name;
        for (int i = idx + 1; i < name.length(); i++) {
            if (!Character.isDigit(name.charAt(i))) return name;
        }
        return name.substring(0, idx);
    }

    /**
     * 为玩家生成一个新的权益实例 key，每一份权益都是独立的 key。
     * 例如 "神奇的鞘翅#1"、"神奇的鞘翅#2"。
     */
    public String createInstanceKey(String playerName, String baseName) {
        Set<String> used = new HashSet<>(playerRights.getOrDefault(playerName, new ArrayList<>()));
        used.addAll(claimedRights.getOrDefault(playerName, new ArrayList<>()));

        String prefix = baseName + INSTANCE_SEPARATOR;
        int next = 1;
        for (String key : used) {
            if (!key.startsWith(prefix)) continue;
            String suffix = key.substring(prefix.length());
            if (suffix.isEmpty()) continue;
            boolean digits = true;
            for (int i = 0; i < suffix.length(); i++) {
                if (!Character.isDigit(suffix.charAt(i))) {
                    digits = false;
                    break;
                }
            }
            if (!digits) continue;
            try {
                next = Math.max(next, Integer.parseInt(suffix) + 1);
            } catch (NumberFormatException ignored) {
                // 数字过长时忽略
            }
        }
        return prefix + next;
    }

    /** 统计玩家某个权益（按基础名称）一共有几份 */
    public int countRights(String playerName, String baseName) {
        int count = 0;
        for (String key : playerRights.getOrDefault(playerName, new ArrayList<>())) {
            if (getBaseName(key).equals(baseName)) count++;
        }
        return count;
    }

    public void checkAndClaimRights(Player player) {
        if (!rightsEnabled) return;

        String playerName = player.getName();
        List<String> owned = playerRights.getOrDefault(playerName, new ArrayList<>());
        List<String> claimed = claimedRights.getOrDefault(playerName, new ArrayList<>());

        List<String> toClaim = new ArrayList<>();
        for (String key : owned) {
            if (!claimed.contains(key)) toClaim.add(key);
        }

        if (toClaim.isEmpty()) return;

        Map<String, Integer> granted = new LinkedHashMap<>();
        for (String key : toClaim) {
            String baseName = getBaseName(key);
            RightConfig config = rightConfigs.get(baseName);
            if (config == null) continue;

            for (ItemStack item : config.getItems()) {
                addItemToInventory(player, item.clone());
            }
            for (String cmd : config.getCommands()) {
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd.replace("{player}", playerName));
            }
            granted.merge(baseName, 1, Integer::sum);
        }

        for (Map.Entry<String, Integer> entry : granted.entrySet()) {
            String displayName = entry.getValue() > 1
                    ? entry.getKey() + " ×" + entry.getValue()
                    : entry.getKey();
            player.sendMessage(getMessage("rights-claimed-on-join").replace("{right}", displayName));
        }

        claimedRights.computeIfAbsent(playerName, k -> new ArrayList<>()).addAll(toClaim);
        saveClaimedData();
    }

    public void grantRight(String playerName, String rightName) {
        String instanceKey = createInstanceKey(playerName, rightName);
        playerRights.computeIfAbsent(playerName, k -> new ArrayList<>()).add(instanceKey);
        saveRightsData();

        claimedRights.computeIfAbsent(playerName, k -> new ArrayList<>()).add(instanceKey);
        saveClaimedData();

        RightConfig config = rightConfigs.get(rightName);
        if (config != null) {
            for (ItemStack item : config.getItems()) {
                Player target = Bukkit.getPlayerExact(playerName);
                if (target != null && target.isOnline()) addItemToInventory(target, item.clone());
            }
            for (String cmd : config.getCommands()) {
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd.replace("{player}", playerName));
            }
        }
    }

    public void addRight(String playerName, String rightName) {
        String instanceKey = createInstanceKey(playerName, rightName);
        playerRights.computeIfAbsent(playerName, k -> new ArrayList<>()).add(instanceKey);
        saveRightsData();

        Player player = Bukkit.getPlayerExact(playerName);
        if (player != null && player.isOnline()) {
            player.sendMessage(getMessage("rights-got-on-join").replace("{right}", rightName));
            player.sendMessage(getMessage("rights-will-get-on-next-login-or-claim"));
        }
    }

    public void addRightAsClaimed(String playerName, String rightName) {
        String instanceKey = createInstanceKey(playerName, rightName);
        playerRights.computeIfAbsent(playerName, k -> new ArrayList<>()).add(instanceKey);
        saveRightsData();

        claimedRights.computeIfAbsent(playerName, k -> new ArrayList<>()).add(instanceKey);
        saveClaimedData();
    }

    public void markRightAsClaimed(String playerName, String rightName) {
        markRightsAsClaimed(playerName, Collections.singletonList(rightName));
    }

    /** 批量标记已发放，只写一次文件 */
    public void markRightsAsClaimed(String playerName, Collection<String> rightKeys) {
        if (rightKeys.isEmpty()) return;

        List<String> claimed = claimedRights.computeIfAbsent(playerName, k -> new ArrayList<>());
        for (String key : rightKeys) {
            if (!claimed.contains(key)) claimed.add(key);
        }
        saveClaimedData();
    }

    /**
     * 移除一份权益（rightName 为基础名称）。
     * 优先移除没领取的那一份，避免删掉已领取的份后剩余份又能被重新领取。
     */
    public boolean removeRight(String playerName, String rightName) {
        List<String> rights = playerRights.get(playerName);
        if (rights == null || rights.isEmpty()) return false;

        List<String> claimed = claimedRights.getOrDefault(playerName, new ArrayList<>());

        String target = null;
        for (String key : rights) {
            if (getBaseName(key).equals(rightName) && !claimed.contains(key)) {
                target = key;
                break;
            }
        }
        if (target == null) {
            for (String key : rights) {
                if (getBaseName(key).equals(rightName) || key.equals(rightName)) {
                    target = key;
                    break;
                }
            }
        }
        if (target == null) return false;

        rights.remove(target);
        if (rights.isEmpty()) playerRights.remove(playerName);
        saveRightsData();

        List<String> claimedList = claimedRights.get(playerName);
        if (claimedList != null) {
            claimedList.remove(target);
            if (claimedList.isEmpty()) claimedRights.remove(playerName);
            saveClaimedData();
        }

        Player player = Bukkit.getPlayerExact(playerName);
        if (player != null && player.isOnline()) {
            player.sendMessage(getMessage("rights-removed-target").replace("{right}", rightName));
        }
        return true;
    }

    public void removeAllRights(String playerName) {
        playerRights.remove(playerName);
        claimedRights.remove(playerName);
        saveRightsData();
        saveClaimedData();
    }

    public void resetPlayerClaimed(String playerName) {
        claimedRights.remove(playerName);
        saveClaimedData();
    }

    public int getClaimedRightsCount() {
        return claimedRights.size();
    }

    public void resetAllClaimedRights() {
        claimedRights.clear();
        saveClaimedData();
    }

    public List<String> getPlayerRights(String playerName) {
        return playerRights.getOrDefault(playerName, new ArrayList<>());
    }

    public List<String> getPlayerClaimed(String playerName) {
        return claimedRights.getOrDefault(playerName, new ArrayList<>());
    }

    public Map<String, RightConfig> getRightConfigs() {
        return rightConfigs;
    }

    public void reloadAll() {
        reloadConfig();
        loadConfig();
        loadMessages();
        loadRightsConfig();
        loadRightsData();
        loadClaimedData();
        loadAllMementos();
        cleanupDeletedRights();
        normalizeClaimedRights();

        if (mementoGUI != null) mementoGUI.reloadAllowedMaterials();

        getLogger().info("所有配置已重载");
        getLogger().info("已加载权益配置: " + rightConfigs.size() + " 个");
        getLogger().info("权益自动发放: " + (rightsEnabled ? "§a已启用" : "§c已关闭"));
    }

    private void addItemToInventory(Player player, ItemStack item) {
        if (item == null || item.getType() == Material.AIR) return;
        if (player.getInventory().firstEmpty() == -1) {
            player.getWorld().dropItem(player.getLocation(), item);
            player.sendMessage(getMessage("inventory-full"));
        } else {
            player.getInventory().addItem(item);
        }
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        Bukkit.getScheduler().runTaskLater(this, () -> checkAndClaimRights(event.getPlayer()), 20L);
    }

    // ============================================================
    // 内部类
    // ============================================================

    public static class RightConfig {
        private final String name;
        private final List<ItemStack> items;
        private final List<String> commands;

        public RightConfig(String name, List<ItemStack> items, List<String> commands) {
            this.name = name;
            this.items = items != null ? items : new ArrayList<>();
            this.commands = commands != null ? commands : new ArrayList<>();
        }

        public String getName() { return name; }
        public List<ItemStack> getItems() { return items; }
        public List<String> getCommands() { return commands; }
    }

    public static class MementoStorage {
        private final Map<Integer, ItemStack> items = new HashMap<>();
        private final Map<Integer, String> storedDates = new HashMap<>();

        public void addItem(int slot, ItemStack item, String date) {
            items.put(slot, item.clone());
            storedDates.put(slot, date);
        }

        public void addItem(int slot, ItemStack item) {
            items.put(slot, item.clone());
            storedDates.put(slot, new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date()));
        }

        public ItemStack getItem(int slot) {
            ItemStack item = items.get(slot);
            return item != null ? item.clone() : null;
        }

        public String getStoredDate(int slot) { return storedDates.get(slot); }

        public void removeItem(int slot) {
            items.remove(slot);
            storedDates.remove(slot);
        }

        public int getSize() { return items.size(); }

        public Map<Integer, ItemStack> getAllItems() {
            Map<Integer, ItemStack> copy = new HashMap<>();
            for (Map.Entry<Integer, ItemStack> entry : items.entrySet()) {
                copy.put(entry.getKey(), entry.getValue().clone());
            }
            return copy;
        }

        public int getNextEmptySlot() {
            for (int i = 1; i <= 54; i++) {
                if (!items.containsKey(i)) return i;
            }
            return -1;
        }
    }
}