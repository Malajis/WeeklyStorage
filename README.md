# WeeklyStorage

WeeklyStorage 是一款 Minecraft Bukkit/Spigot 插件，提供**纪念品仓库**和**权益系统**两大核心功能。玩家可以将纪念品存入仓库永久保存，管理员可以管理玩家购买的氪金权益。

## ✨ 功能特性

### 🎁 纪念品仓库
- **GUI 界面操作**：点击背包物品存入，点击仓库物品取出
- **支持堆叠物品**：自动合并相同物品，支持批量存入/取出
- **存入规则**：物品 Lore 包含指定关键词，或材质在白名单中
- **数据持久化**：完整保存物品名称、Lore、附魔、无法破坏等属性
- **管理员查看**：`/ws memento open <玩家>` 打开其他玩家的仓库

### 🎫 权益系统
- **GUI 查看**：`/ws myrights` 打开权益界面，点击未领取权益一键领取
- **权益配置**：支持物品奖励和命令奖励
- **自动发放**：玩家进服时自动检测并发放未领取的权益（可开关）
- **四种添加方式**：
  - `add` — 仅记录，下次登录/手动领取
  - `grant` — 记录 + 立即发放
  - `addclaimed` — 记录 + 标记已领取（不发放物品）
  - `give` — 仅发放物品（不记录权益）
- **从手中创建**：手持物品 `/ws rights create <名称>` 快速创建权益配置

## 📋 指令

### 👤 玩家指令

| 指令 | 说明 |
|------|------|
| `/ws store` | 打开纪念品仓库 |
| `/ws myrights` | 打开权益列表 GUI（点击未领取权益可领取） |
| `/ws claim` | 一键领取所有未领取的权益 |
| `/ws help` | 查看帮助 |

### 🔧 管理员指令

| 指令 | 说明 |
|------|------|
| `/ws memento open <玩家>` | 打开玩家的纪念品仓库 |
| `/ws memento clear <玩家>` | 清空玩家的纪念品仓库 |
| `/ws rights create <名称>` | 从手中物品创建权益 |
| `/ws rights add <玩家> <名称>` | 给玩家添加权益（下次登录/手动领取） |
| `/ws rights remove <玩家> [名称\|all]` | 移除玩家权益 |
| `/ws rights list <玩家>` | 查看玩家权益列表 |
| `/ws rights reset <玩家\|all>` | 重置权益发放状态 |
| `/ws rights give <玩家> <名称>` | 发放权益物品（不添加权益记录） |
| `/ws rights grant <玩家> <名称>` | 添加权益并立即发放 |
| `/ws rights addclaimed <玩家> <名称>` | 添加权益（标记已领取，不发放物品） |
| `/ws reload` | 重载所有配置 |

## ⚙️ 配置说明

### config.yml

```yaml
# 权益系统配置
rights:
  enabled: false                    # 是否开启权益自动发放
  rights-file: "rights.yml"         # 权益配置文件
  data-file: "rights_data.yml"      # 玩家权益数据文件
  claimed-file: "rights_claimed.yml" # 已发放记录文件
  gui-title: "§6§l我的权益"         # 权益查看 GUI 标题

# 纪念品仓库配置
memento:
  allowed-lore:                     # 允许存入的Lore关键词
    - "纪念品"
    - "抽奖"
    - "捕获"
    - "精华"
    - "奖励"
    - "风格"
    - "粒子"
  allowed-materials:                # 允许存入的材质列表
    - "DRAGON_EGG"
    - "DRAGON_HEAD"
    - "PLAYER_HEAD"
    - "BEDROCK"
  max-size: 54                      # 仓库容量（最大54）
  gui-title: "§8§l纪念品仓库"        # 纪念品仓库 GUI 标题
  data-folder: "memento"            # 数据存储目录
  allow-duplicate: true             # 是否允许重复存入相同物品

# 语言配置（支持完整自定义）
messages:
  prefix: "§8[§6周目权益§8] "       # 消息前缀
  # 详见 config.yml 中完整配置
```

### rights.yml

权益配置文件，定义每个权益的物品和命令奖励。

```yaml
神级氪金镐:
  items:
    - type: NETHERITE_PICKAXE
      meta:
        display-name: '{"text":"§c§l✧ §6神级·氪金镐"}'
        lore:
          - '{"text":"§3拾取后自动绑定"}'
        enchants:
          DIG_SPEED: 10
          LOOT_BONUS_BLOCKS: 7
        Unbreakable: true
  commands: []

VIP称号:
  items: []
  commands:
    - "lp user {player} permission set chat.prefix.vip true"
```

> **提示**：使用 `/ws rights create <名称>` 手持物品即可自动生成正确的物品序列化格式，无需手动编写。

## ❓ 常见问题

**Q: 如何创建权益？**  
A: 手持物品，执行 `/ws rights create <权益名称>`，物品的完整属性（名称、Lore、附魔、无法破坏等）都会被保存。

**Q: 玩家如何领取权益？**  
A: 
- GUI 领取：`/ws myrights` 打开界面，点击未领取的权益
- 一键领取：`/ws claim` 领取所有未领取的权益
- 自动领取：开启 `rights.enabled: true`，玩家进服时自动发放

**Q: 纪念品仓库如何存入物品？**  
A: 执行 `/ws store` 打开仓库，点击背包中的物品即可存入。只有包含指定 Lore 或材质在白名单中的物品才能存入。

**Q: 如何清空玩家数据？**  
A:
- 清空纪念品仓库：`/ws memento clear <玩家>`
- 清空所有权益：`/ws rights remove <玩家> all`

**Q: add / grant / addclaimed / give 有什么区别？**  
A:

| 命令 | 记录权益 | 标记已领 | 发放物品 |
|------|:---:|:---:|:---:|
| `add` | ✅ | ❌ | ❌ |
| `addclaimed` | ✅ | ✅ | ❌ |
| `grant` | ✅ | ✅ | ✅ |
| `give` | ❌ | ❌ | ✅ |

## 安装方法

1. 将 `.jar` 文件放入服务器的 `plugins` 文件夹
2. 重启服务器或使用 `/reload` 加载插件
3. 插件自动生成配置文件，按需修改后 `/ws reload` 重载

## 权限节点

| 权限 | 说明 | 默认 |
|------|------|------|
| `ws.admin` | 管理员权限（memento/rights/reload 命令） | OP |

## 技术栈

- Java 17
- Maven
- Spigot API 1.20.4

## 许可证

本插件仅供个人学习使用。
