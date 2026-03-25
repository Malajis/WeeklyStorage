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
 * <p>
 * 根据玩家权限动态显示可补全的命令
 * </p>
 */
public class CommandTabCompleter implements TabCompleter {

    private final Main plugin;

    /** 玩家通用命令（所有玩家可见） */
    private static final List<String> PLAYER_COMMANDS = Arrays.asList("store", "myrights", "claim", "help");

    /** 管理员命令（只有管理员可见） */
    private static final List<String> ADMIN_COMMANDS = Arrays.asList("open", "clear", "rights", "reload");

    /** rights 子命令 */
    private static final List<String> RIGHTS_SUB_COMMANDS = Arrays.asList("add", "remove", "list", "reset", "give", "grant");

    /** clear 子命令 */
    private static final List<String> CLEAR_SUB_COMMANDS = Arrays.asList("memento", "rights");

    public CommandTabCompleter(Main plugin) {
        this.plugin = plugin;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        boolean isAdmin = sender.hasPermission("ws.admin");

        // 第一级参数补全
        if (args.length == 1) {
            return completeFirstLevel(sender, args[0], isAdmin);
        }

        // 第二级及以上的补全
        return completeSubCommands(sender, args, isAdmin);
    }

    /**
     * 第一级参数补全
     */
    private List<String> completeFirstLevel(CommandSender sender, String input, boolean isAdmin) {
        List<String> completions = new ArrayList<>();
        String lowerInput = input.toLowerCase();

        // 玩家命令
        for (String cmd : PLAYER_COMMANDS) {
            if (cmd.startsWith(lowerInput)) {
                completions.add(cmd);
            }
        }

        // 管理员命令（仅管理员可见）
        if (isAdmin) {
            for (String cmd : ADMIN_COMMANDS) {
                if (cmd.startsWith(lowerInput)) {
                    completions.add(cmd);
                }
            }
        }

        return completions;
    }

    /**
     * 子命令补全
     */
    private List<String> completeSubCommands(CommandSender sender, String[] args, boolean isAdmin) {
        String mainCmd = args[0].toLowerCase();

        // rights 命令补全
        if (mainCmd.equals("rights") && isAdmin) {
            return completeRightsCommand(args);
        }

        // clear 命令补全
        if (mainCmd.equals("clear") && isAdmin) {
            return completeClearCommand(args);
        }

        // open 命令补全（玩家名）
        if (mainCmd.equals("open") && isAdmin && args.length == 2) {
            return completePlayerNames(args[1]);
        }

        return new ArrayList<>();
    }

    /**
     * rights 命令补全
     */
    private List<String> completeRightsCommand(String[] args) {
        // 第二级：子命令补全
        if (args.length == 2) {
            return completeSubCommand(args[1], RIGHTS_SUB_COMMANDS);
        }

        // 第三级：玩家名补全
        if (args.length == 3) {
            String subCmd = args[1].toLowerCase();
            if (isPlayerNameCommand(subCmd)) {
                return completePlayerNames(args[2]);
            }
        }

        // 第四级：权益编号补全
        if (args.length == 4) {
            String subCmd = args[1].toLowerCase();
            if (isNumberCommand(subCmd)) {
                return completeRightIds(args[3]);
            }
        }

        return new ArrayList<>();
    }

    /**
     * clear 命令补全
     */
    private List<String> completeClearCommand(String[] args) {
        // 第二级：子命令补全
        if (args.length == 2) {
            return completeSubCommand(args[1], CLEAR_SUB_COMMANDS);
        }

        // 第三级：玩家名补全
        if (args.length == 3) {
            String subCmd = args[1].toLowerCase();
            if (subCmd.equals("memento") || subCmd.equals("rights")) {
                return completePlayerNames(args[2]);
            }
        }

        return new ArrayList<>();
    }

    // ============================================================
    // 辅助方法
    // ============================================================

    /**
     * 补全子命令
     */
    private List<String> completeSubCommand(String input, List<String> candidates) {
        List<String> completions = new ArrayList<>();
        String lowerInput = input.toLowerCase();

        for (String sub : candidates) {
            if (sub.startsWith(lowerInput)) {
                completions.add(sub);
            }
        }
        return completions;
    }

    /**
     * 判断是否需要补全玩家名
     */
    private boolean isPlayerNameCommand(String subCmd) {
        return subCmd.equals("add") || subCmd.equals("remove") ||
                subCmd.equals("list") || subCmd.equals("reset") ||
                subCmd.equals("give") || subCmd.equals("grant");
    }

    /**
     * 判断是否需要补全权益编号
     */
    private boolean isNumberCommand(String subCmd) {
        return subCmd.equals("add") || subCmd.equals("remove") ||
                subCmd.equals("give") || subCmd.equals("grant");
    }

    /**
     * 补全在线玩家名
     */
    private List<String> completePlayerNames(String input) {
        List<String> completions = new ArrayList<>();
        String lowerInput = input.toLowerCase();

        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.getName().toLowerCase().startsWith(lowerInput)) {
                completions.add(player.getName());
            }
        }
        return completions;
    }

    /**
     * 补全权益编号
     */
    private List<String> completeRightIds(String input) {
        List<String> completions = new ArrayList<>();
        String lowerInput = input.toLowerCase();

        for (Integer id : plugin.getRightConfigs().keySet()) {
            String idStr = String.valueOf(id);
            if (idStr.startsWith(lowerInput)) {
                completions.add(idStr);
            }
        }
        return completions;
    }
}