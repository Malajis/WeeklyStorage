package me.malajis.WeeklyStorage;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 命令自动补全
 */
public class CommandTabCompleter implements TabCompleter {

    private final Main plugin;
    private static final List<String> PLAYER_COMMANDS = Arrays.asList("store", "myrights", "claim", "help");
    private static final List<String> ADMIN_COMMANDS = Arrays.asList("memento", "rights", "reload");
    private static final List<String> RIGHTS_SUB_COMMANDS = Arrays.asList("create", "add", "remove", "list", "reset", "give", "grant", "addclaimed");
    private static final List<String> MEMENTO_SUB_COMMANDS = Arrays.asList("open", "clear");

    public CommandTabCompleter(Main plugin) {
        this.plugin = plugin;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        boolean isAdmin = sender.hasPermission("ws.admin");

        if (args.length == 1) {
            List<String> completions = new ArrayList<>();
            for (String cmd : PLAYER_COMMANDS) {
                if (cmd.startsWith(args[0].toLowerCase())) completions.add(cmd);
            }
            if (isAdmin) {
                for (String cmd : ADMIN_COMMANDS) {
                    if (cmd.startsWith(args[0].toLowerCase())) completions.add(cmd);
                }
            }
            return completions;
        }

        String mainCmd = args[0].toLowerCase();

        if (mainCmd.equals("rights") && isAdmin) {
            return completeRightsCommand(args);
        }
        if (mainCmd.equals("memento") && isAdmin) {
            return completeMementoCommand(args);
        }

        return new ArrayList<>();
    }

    private List<String> completeRightsCommand(String[] args) {
        // 第二级：子命令补全
        if (args.length == 2) {
            List<String> completions = new ArrayList<>();
            for (String sub : RIGHTS_SUB_COMMANDS) {
                if (sub.startsWith(args[1].toLowerCase())) completions.add(sub);
            }
            return completions;
        }

        String subCmd = args[1].toLowerCase();

        // 第三级：玩家名补全
        if (args.length == 3) {
            if (subCmd.equals("add") || subCmd.equals("remove") ||
                    subCmd.equals("list") || subCmd.equals("reset") ||
                    subCmd.equals("give") || subCmd.equals("grant") ||
                    subCmd.equals("addclaimed")) {
                List<String> completions = new ArrayList<>();
                if (subCmd.equals("reset") && "all".startsWith(args[2].toLowerCase())) {
                    completions.add("all");
                }
                completions.addAll(completePlayerNames(args[2]));
                return completions;
            }
            if (subCmd.equals("create")) {
                return new ArrayList<>();
            }
        }

        // 第四级：权益名称补全（add/remove/give/grant/addclaimed 需要权益名称）
        if (args.length == 4) {
            if (subCmd.equals("add") || subCmd.equals("remove") ||
                    subCmd.equals("give") || subCmd.equals("grant") ||
                    subCmd.equals("addclaimed")) {
                List<String> completions = new ArrayList<>();
                String playerName = args[2];

                if (subCmd.equals("remove")) {
                    if ("all".startsWith(args[3].toLowerCase())) {
                        completions.add("all");
                    }
                    Set<String> names = new LinkedHashSet<>();
                    for (String key : plugin.getPlayerRights(playerName)) {
                        names.add(Main.getBaseName(key));
                    }
                    for (String name : names) {
                        if (name.toLowerCase().startsWith(args[3].toLowerCase())) {
                            completions.add(name);
                        }
                    }
                    return completions;
                }

                for (String name : plugin.getRightConfigs().keySet()) {
                    if (name.toLowerCase().startsWith(args[3].toLowerCase())) {
                        completions.add(name);
                    }
                }
                return completions;
            }
        }

        return new ArrayList<>();
    }

    private List<String> completeMementoCommand(String[] args) {
        if (args.length == 2) {
            List<String> completions = new ArrayList<>();
            for (String sub : MEMENTO_SUB_COMMANDS) {
                if (sub.startsWith(args[1].toLowerCase())) completions.add(sub);
            }
            return completions;
        }
        if (args.length == 3 && (args[1].equalsIgnoreCase("open") || args[1].equalsIgnoreCase("clear"))) {
            return completePlayerNames(args[2]);
        }
        return new ArrayList<>();
    }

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