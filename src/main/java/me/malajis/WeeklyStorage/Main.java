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

    // ============================================================
    // 权益系统数据
    // ============================================================

    /** 玩家拥有的权益编号列表 (玩家名 -> 权益编号列表) */
    private Map<String, List<Integer>> playerRights = new HashMap<>();

    /** 玩家已发放的权益编号列表 (玩家名 -> 已发放编号列表) */
    private Map<String, List<Integer>> claimedRights = new HashMap<>();

    /** 权益配置 (编号 -> 权益配置) */
    private Map<Integer, RightConfig> rightConfigs = new HashMap<>();

    /** 权益系统开关（仅控制自动发放，管理员仍可手动操作） */
    private boolean rightsEnabled;

    // ============================================================
    // 纪念品仓库数据
    // ============================================================

    /** 玩家纪念品仓库数据 (玩家名 -> 仓库存储对象) */
    private Map<String, MementoStorage> playerMementos = new HashMap<>();

    /** 允许存入的Lore关键词列表 */
    private List<String> allowedLore = new ArrayList<>();

    /** 仓库最大容量（格数） */
    private int maxMementoSize;

    /** GUI标题 */
    private String guiTitle;

    /** 数据存储目录名 */
    private String mementoFolder;

    /** 是否允许重复存入相同物品 */
    private boolean allowDuplicate;

    /** 存入提示消息模板 */
    private String storeMessage;

    /** 取出提示消息模板 */
    private String takeMessage;

    /** 纪念品仓库GUI实例 */
    private MementoGUI mementoGUI;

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

    /** 创建数据文件夹并保存默认配置 */
    private void initializeDataFolders() {
        getDataFolder().mkdirs();
        saveDefaultConfig();
        saveResource("rights.yml", false);
    }

    /** 加载所有配置 */
    private void loadConfigurations() {
        loadConfig();
        loadMessages();
    }

    /** 加载所有数据 */
    private void loadData() {
        loadRightsConfig();
        loadRightsData();
        loadClaimedData();
        loadAllMementos();
    }

    /** 注册事件和命令处理器 */
    private void registerComponents() {
        mementoGUI = new MementoGUI(this);
        getServer().getPluginManager().registerEvents(mementoGUI, this);
        getServer().getPluginManager().registerEvents(this, this);
        getCommand("ws").setExecutor(new CommandHandler(this));
        getCommand("ws").setTabCompleter(new CommandTabCompleter(this));
    }

    /** 输出启动信息 */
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

    /** 加载主配置文件 */
    private void loadConfig() {
        reloadConfig();

        // 权益系统配置
        rightsEnabled = getConfig().getBoolean("rights.enabled", false);
        rightsFile = getConfig().getString("rights.rights-file", "rights.yml");
        rightsDataFile = getConfig().getString("rights.data-file", "rights_data.yml");
        rightsClaimedFile = getConfig().getString("rights.claimed-file", "rights_claimed.yml");

        // 纪念品仓库配置
        allowedLore = getConfig().getStringList("memento.allowed-lore");
        maxMementoSize = Math.min(getConfig().getInt("memento.max-size", 54), 54);
        guiTitle = getConfig().getString("memento.gui-title", "§6§l纪念品仓库");
        mementoFolder = getConfig().getString("memento.data-folder", "memento");
        allowDuplicate = getConfig().getBoolean("memento.allow-duplicate", true);
        storeMessage = getConfig().getString("memento.store-message", "§a已存入纪念品: §f{name}");
        takeMessage = getConfig().getString("memento.take-message", "§a已取出纪念品: §f{name}");
    }

    /** 加载语言配置 */
    private void loadMessages() {
        messages.clear();
        ConfigurationSection msgSection = getConfig().getConfigurationSection("messages");
        if (msgSection != null) {
            for (String key : msgSection.getKeys(true)) {
                messages.put(key, msgSection.getString(key));
            }
        }
    }

    /**
     * 获取带前缀的消息
     * @param key 消息键
     * @return 带前缀的消息文本
     */
    public String getMessage(String key) {
        String prefix = getConfig().getString("messages.prefix", "§7[§6周目仓库§7] ");
        String message = messages.getOrDefault(key, "§c未知消息: " + key);
        return prefix + message;
    }

    /**
     * 获取不带前缀的消息
     * @param key 消息键
     * @return 原始消息文本
     */
    public String getRawMessage(String key) {
        return messages.getOrDefault(key, "§c未知消息: " + key);
    }

    // ============================================================
    // 权益系统 - 数据持久化
    // ============================================================

    /** 加载权益配置 (rights.yml) */
    private void loadRightsConfig() {
        rightConfigs.clear();
        File file = new File(getDataFolder(), rightsFile);
        if (!file.exists()) {
            getLogger().warning("权益配置文件不存在: " + rightsFile);
            return;
        }

        YamlConfiguration config = YamlConfiguration.loadConfiguration(file);
        for (String key : config.getKeys(false)) {
            try {
                int id = Integer.parseInt(key);
                String name = config.getString(key + ".name", "权益" + id);
                List<String> commands = config.getStringList(key + ".commands");
                rightConfigs.put(id, new RightConfig(id, name, commands));
            } catch (NumberFormatException e) {
                getLogger().warning("无效的权益编号: " + key);
            }
        }
    }

    /** 加载玩家权益数据 (rights_data.yml) */
    private void loadRightsData() {
        playerRights.clear();
        File file = new File(getDataFolder(), rightsDataFile);
        if (!file.exists()) return;

        YamlConfiguration config = YamlConfiguration.loadConfiguration(file);
        for (String playerName : config.getKeys(false)) {
            List<Integer> rights = config.getIntegerList(playerName);
            playerRights.put(playerName, rights);
        }
    }

    /** 加载已发放记录 (rights_claimed.yml) */
    private void loadClaimedData() {
        claimedRights.clear();
        File file = new File(getDataFolder(), rightsClaimedFile);
        if (!file.exists()) return;

        YamlConfiguration config = YamlConfiguration.loadConfiguration(file);
        for (String playerName : config.getKeys(false)) {
            List<Integer> claimed = config.getIntegerList(playerName);
            claimedRights.put(playerName, claimed);
        }
    }

    /** 保存玩家权益数据 */
    public void saveRightsData() {
        File file = new File(getDataFolder(), rightsDataFile);
        YamlConfiguration config = new YamlConfiguration();
        for (Map.Entry<String, List<Integer>> entry : playerRights.entrySet()) {
            config.set(entry.getKey(), entry.getValue());
        }
        try {
            config.save(file);
        } catch (Exception e) {
            getLogger().severe("保存权益数据失败: " + e.getMessage());
        }
    }

    /** 保存已发放记录 */
    public void saveClaimedData() {
        File file = new File(getDataFolder(), rightsClaimedFile);
        YamlConfiguration config = new YamlConfiguration();
        for (Map.Entry<String, List<Integer>> entry : claimedRights.entrySet()) {
            config.set(entry.getKey(), entry.getValue());
        }
        try {
            config.save(file);
        } catch (Exception e) {
            getLogger().severe("保存已发放记录失败: " + e.getMessage());
        }
    }

    // ============================================================
    // 纪念品仓库 - 数据持久化
    // ============================================================

    /** 加载所有玩家的纪念品仓库 */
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
                        ItemStack item = ItemStack.deserialize(itemData);
                        String storedDate = itemsSection.getString(key + ".stored_date");
                        storage.addItem(slot, item, storedDate);
                    } catch (Exception e) {
                        getLogger().warning("加载玩家 " + playerName + " 的物品失败 (槽位 " + key + "): " + e.getMessage());
                    }
                }
            }
            playerMementos.put(playerName, storage);
        }
    }

    /** 保存所有玩家的纪念品仓库 */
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

    /**
     * 获取玩家的纪念品仓库
     * @param playerName 玩家名
     * @return 仓库存储对象
     */
    public MementoStorage getMementoStorage(String playerName) {
        return playerMementos.computeIfAbsent(playerName, k -> new MementoStorage());
    }

    /** 获取 MementoGUI 实例 */
    public MementoGUI getMementoGUI() {
        return mementoGUI;
    }

    // ============================================================
    // Getter 方法
    // ============================================================

    public List<String> getAllowedLore() { return allowedLore; }
    public int getMaxMementoSize() { return maxMementoSize; }
    public String getGuiTitle() { return guiTitle; }
    public String getStoreMessage() { return storeMessage; }
    public String getTakeMessage() { return takeMessage; }
    public boolean isAllowDuplicate() { return allowDuplicate; }
    public boolean isRightsEnabled() { return rightsEnabled; }

    // ============================================================
    // 权益系统 - 核心业务逻辑
    // ============================================================

    /**
     * 玩家进服时自动检测并发放未领取的权益（仅当系统开启时）
     * @param player 玩家对象
     */
    public void checkAndClaimRights(Player player) {
        if (!rightsEnabled) return;

        String playerName = player.getName();
        List<Integer> owned = playerRights.getOrDefault(playerName, new ArrayList<>());
        List<Integer> claimed = claimedRights.getOrDefault(playerName, new ArrayList<>());

        // 找出未领取的权益
        List<Integer> toClaim = new ArrayList<>();
        for (int id : owned) {
            if (!claimed.contains(id)) {
                toClaim.add(id);
            }
        }

        if (toClaim.isEmpty()) return;

        // 发放权益
        for (int id : toClaim) {
            RightConfig config = rightConfigs.get(id);
            if (config != null) {
                for (String cmd : config.getCommands()) {
                    String command = cmd.replace("{player}", playerName);
                    Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command);
                    getLogger().info("执行权益命令: " + command);
                }
                Player target = Bukkit.getPlayerExact(playerName);
                if (target != null && target.isOnline()) {
                    target.sendMessage(getMessage("rights-claimed-on-join").replace("{right}", config.getName()));
                }
            }
        }

        // 更新已发放记录
        claimedRights.merge(playerName, toClaim, (oldList, newList) -> {
            List<Integer> merged = new ArrayList<>(oldList);
            merged.addAll(newList);
            return merged;
        });
        saveClaimedData();
    }

    /**
     * 添加权益并立即发放（用于 grant 命令）
     * @param playerName 玩家名
     * @param rightId 权益编号
     */
    public void grantRight(String playerName, int rightId) {
        // 1. 添加到权益库
        playerRights.compute(playerName, (k, v) -> {
            List<Integer> rights = v != null ? v : new ArrayList<>();
            if (!rights.contains(rightId)) {
                rights.add(rightId);
            }
            return rights;
        });
        saveRightsData();

        // 2. 标记为已领取
        claimedRights.compute(playerName, (k, v) -> {
            List<Integer> claimed = v != null ? v : new ArrayList<>();
            if (!claimed.contains(rightId)) {
                claimed.add(rightId);
            }
            return claimed;
        });
        saveClaimedData();

        // 3. 立即发放权益物品
        RightConfig config = rightConfigs.get(rightId);
        if (config != null) {
            for (String cmd : config.getCommands()) {
                String command = cmd.replace("{player}", playerName);
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command);
                getLogger().info("执行权益命令: " + command);
            }
        }
    }

    /**
     * 添加权益（未领取状态），用于 add 命令
     * @param playerName 玩家名
     * @param rightId 权益编号
     */
    public void addRight(String playerName, int rightId) {
        playerRights.compute(playerName, (k, v) -> {
            List<Integer> rights = v != null ? v : new ArrayList<>();
            if (!rights.contains(rightId)) {
                rights.add(rightId);
            }
            return rights;
        });
        saveRightsData();

        Player player = Bukkit.getPlayerExact(playerName);
        if (player != null && player.isOnline()) {
            player.sendMessage(getMessage("rights-got-on-join").replace("{right}", getRightName(rightId)));
            player.sendMessage(getMessage("rights-will-get-on-next-login-or-claim"));
        }
    }

    /**
     * 标记权益为已领取
     * @param playerName 玩家名
     * @param rightId 权益编号
     */
    public void markRightAsClaimed(String playerName, int rightId) {
        claimedRights.compute(playerName, (k, v) -> {
            List<Integer> claimed = v != null ? v : new ArrayList<>();
            if (!claimed.contains(rightId)) {
                claimed.add(rightId);
            }
            return claimed;
        });
        saveClaimedData();
    }

    /**
     * 移除单个权益
     * @param playerName 玩家名
     * @param rightId 权益编号
     */
    public void removeRight(String playerName, int rightId) {
        playerRights.computeIfPresent(playerName, (k, rights) -> {
            rights.remove(Integer.valueOf(rightId));
            return rights.isEmpty() ? null : rights;
        });
        saveRightsData();

        Player player = Bukkit.getPlayerExact(playerName);
        if (player != null && player.isOnline()) {
            player.sendMessage(getMessage("rights-removed-target").replace("{right}", getRightName(rightId)));
        }
    }

    /**
     * 移除玩家所有权益
     * @param playerName 玩家名
     */
    public void removeAllRights(String playerName) {
        playerRights.remove(playerName);
        saveRightsData();
    }

    /**
     * 重置玩家权益发放状态（允许重新领取）
     * @param playerName 玩家名
     */
    public void resetPlayerClaimed(String playerName) {
        claimedRights.remove(playerName);
        saveClaimedData();
    }

    /**
     * 获取玩家拥有的权益列表
     * @param playerName 玩家名
     * @return 权益编号列表
     */
    public List<Integer> getPlayerRights(String playerName) {
        return playerRights.getOrDefault(playerName, new ArrayList<>());
    }

    /**
     * 获取玩家已领取的权益列表
     * @param playerName 玩家名
     * @return 已领取编号列表
     */
    public List<Integer> getPlayerClaimed(String playerName) {
        return claimedRights.getOrDefault(playerName, new ArrayList<>());
    }

    /**
     * 获取权益名称
     * @param id 权益编号
     * @return 权益名称
     */
    public String getRightName(int id) {
        RightConfig config = rightConfigs.get(id);
        return config != null ? config.getName() : "未知权益";
    }

    /** 获取所有权益配置 */
    public Map<Integer, RightConfig> getRightConfigs() {
        return rightConfigs;
    }

    /** 重载所有配置 */
    public void reloadAll() {
        reloadConfig();
        loadConfig();
        loadMessages();
        loadRightsConfig();
        loadRightsData();
        loadClaimedData();
        loadAllMementos();

        if (mementoGUI != null) {
            mementoGUI.reloadAllowedMaterials();
        }

        getLogger().info("所有配置已重载");
        getLogger().info("已加载权益配置: " + rightConfigs.size() + " 个");
        getLogger().info("权益自动发放: " + (rightsEnabled ? "§a已启用" : "§c已关闭"));
    }

    // ============================================================
    // 事件监听
    // ============================================================

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        Bukkit.getScheduler().runTaskLater(this, () -> checkAndClaimRights(player), 20L);
    }

    // ============================================================
    // 内部类
    // ============================================================

    /**
     * 权益配置类
     * 存储单个权益的编号、名称和执行命令
     */
    public static class RightConfig {
        private final int id;
        private final String name;
        private final List<String> commands;

        public RightConfig(int id, String name, List<String> commands) {
            this.id = id;
            this.name = name;
            this.commands = commands;
        }

        public int getId() { return id; }
        public String getName() { return name; }
        public List<String> getCommands() { return commands; }
    }

    /**
     * 纪念品仓库存储类
     * 管理单个玩家的仓库数据（物品槽位和存入时间）
     */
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