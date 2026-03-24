package me.malajis.WeeklyStorage;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * 命令自动补全
 */
public class CommandTabCompleter implements TabCompleter {

    // 玩家通用命令（所有玩家可见）
    private static final List<String> PLAYER_COMMANDS = Arrays.asList("store", "myrights", "claim", "help");
    // 管理员命令（只有管理员可见）
    private static final List<String> ADMIN_COMMANDS = Arrays.asList("open", "clear", "rights", "reload");
    // rights 子命令
    private static final List<String> RIGHTS_SUB_COMMANDS = Arrays.asList("add", "remove", "list", "reset", "give", "grant");
    // clear 子命令
    private static final List<String> CLEAR_SUB_COMMANDS = Arrays.asList("memento", "rights");

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> completions = new ArrayList<>();
        boolean isAdmin = sender.hasPermission("ws.admin");

        // 第一级参数补全
        if (args.length == 1) {
            // 玩家命令（所有玩家可见）
            for (String cmd : PLAYER_COMMANDS) {
                if (cmd.startsWith(args[0].toLowerCase())) {
                    completions.add(cmd);
                }
            }
            // 管理员命令（只有管理员可见）
            if (isAdmin) {
                for (String cmd : ADMIN_COMMANDS) {
                    if (cmd.startsWith(args[0].toLowerCase())) {
                        completions.add(cmd);
                    }
                }
            }
            return completions;
        }

        // rights 命令补全
        if (args[0].equalsIgnoreCase("rights") && isAdmin) {
            return completeRightsCommand(args);
        }

        // clear 命令补全
        if (args[0].equalsIgnoreCase("clear") && isAdmin) {
            return completeClearCommand(args);
        }

        // open 命令补全
        if (args[0].equalsIgnoreCase("open") && isAdmin && args.length == 2) {
            return completePlayerNames(args[1]);
        }

        return completions;
    }

    /**
     * rights 命令的补全
     */
    private List<String> completeRightsCommand(String[] args) {
        List<String> completions = new ArrayList<>();

        // 第二级：子命令补全
        if (args.length == 2) {
            for (String sub : RIGHTS_SUB_COMMANDS) {
                if (sub.startsWith(args[1].toLowerCase())) {
                    completions.add(sub);
                }
            }
            return completions;
        }

        // 第三级：玩家名补全
        if (args.length == 3) {
            String subCommand = args[1].toLowerCase();
            if (isRightsPlayerCommand(subCommand)) {
                return completePlayerNames(args[2]);
            }
        }

        // 第四级：权益编号补全
        if (args.length == 4) {
            String subCommand = args[1].toLowerCase();
            if (isRightsNumberCommand(subCommand)) {
                Main plugin = (Main) Bukkit.getPluginManager().getPlugin("WeeklyStorage");
                if (plugin != null) {
                    for (Integer id : plugin.getRightConfigs().keySet()) {
                        String idStr = String.valueOf(id);
                        if (idStr.startsWith(args[3])) {
                            completions.add(idStr);
                        }
                    }
                }
            }
        }

        return completions;
    }

    /**
     * clear 命令的补全
     */
    private List<String> completeClearCommand(String[] args) {
        List<String> completions = new ArrayList<>();

        // 第二级：子命令补全
        if (args.length == 2) {
            for (String sub : CLEAR_SUB_COMMANDS) {
                if (sub.startsWith(args[1].toLowerCase())) {
                    completions.add(sub);
                }
            }
            return completions;
        }

        // 第三级：玩家名补全
        if (args.length == 3) {
            String subCommand = args[1].toLowerCase();
            if (subCommand.equals("memento") || subCommand.equals("rights")) {
                return completePlayerNames(args[2]);
            }
        }

        return completions;
    }

    /**
     * 判断是否是需要玩家名的 rights 子命令
     */
    private boolean isRightsPlayerCommand(String subCommand) {
        return subCommand.equals("add") || subCommand.equals("remove") ||
                subCommand.equals("list") || subCommand.equals("reset") ||
                subCommand.equals("give") || subCommand.equals("grant");
    }

    /**
     * 判断是否需要补全权益编号的 rights 子命令
     */
    private boolean isRightsNumberCommand(String subCommand) {
        return subCommand.equals("add") || subCommand.equals("remove") ||
                subCommand.equals("give") || subCommand.equals("grant");
    }

    /**
     * 补全在线玩家名
     */
    private List<String> completePlayerNames(String input) {
        List<String> completions = new ArrayList<>();
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.getName().toLowerCase().startsWith(input.toLowerCase())) {
                completions.add(player.getName());
            }
        }
        return completions;
    }
}