# WeeklyStorage

WeeklyStorage is a Minecraft Bukkit/Spigot plugin that provides an item storage system and permission management. Players can store items via a GUI interface, and the plugin supports a permission system to manage players' storage rights.

## Features

- **Item Storage System**: Store and retrieve items through a GUI interface
- **Permission Management**: Administrators can assign, remove, and manage player storage permissions
- **Permission Claiming**: Players can view and claim permissions assigned to them
- **Item Merging**: Automatically merges identical items into existing slots
- **Customizable Configuration**: Flexible message and configuration options
- **Data Persistence**: Automatically saves player data and permission information

## Supported Commands

### Player Commands

| Command | Description |
|---------|-------------|
| `/store` | Open the storage interface |
| `/memento` | Open the storage interface (same as `/store`) |
| `/myrights` | View permissions you currently hold |

### Admin Commands

| Command | Description |
|---------|-------------|
| `/rights` | Main command for permission management |
| `/rights add <player> <permissionID>` | Add a permission to a player |
| `/rights remove <player> <permissionID>` | Remove a permission from a player |
| `/rights give <player> <permissionID>` | Grant a permission to a player (claimable) |
| `/rights grant <player> <permissionID>` | Immediately grant a permission to a player |
| `/rights list [player]` | View the permission list of a player |
| `/rights reset <player>` | Reset all permissions for a player |
| `/claim` | Claim available permissions |
| `/open <player>` | View a specified player's storage |
| `/clear <player>` | Clear a specified player's storage |

## Configuration

### config.yml

The main configuration file, containing message texts, GUI settings, and other options.

### rights.yml

The permission configuration file, defining the names and associated commands for each permission ID.

## Installation

1. Place the compiled `.jar` file into the server's `plugins` folder
2. Restart the server or use `/reload` to load the plugin
3. The plugin will automatically generate necessary configuration files

## Permission Nodes

- `weeklystorage.use` - Permission to use the storage feature
- `weeklystorage.admin` - Permission to manage permissions

## Technology Stack

- Java
- Maven
- Bukkit/Spigot API

## License

This plugin is intended solely for personal learning purposes.