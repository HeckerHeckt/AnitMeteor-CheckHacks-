package me.heckers.checkHacks.commands;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import me.heckers.checkHacks.CheckHacksPlugin;
import me.heckers.checkHacks.HackDefinition;
import me.heckers.checkHacks.utils.MessageUtil;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

public class CheckHacksCommand implements CommandExecutor, TabCompleter {
    private static final MiniMessage MM = MiniMessage.miniMessage();
    private final CheckHacksPlugin plugin;

    public CheckHacksCommand(CheckHacksPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length >= 1 && args[0].equalsIgnoreCase("reload")) {
            return handleReload(sender);
        }
        if (args.length >= 1 && args[0].equalsIgnoreCase("ban")) {
            return handleBan(sender, args);
        }
        return handleCheck(sender, args);
    }

    // -------------------------------------------------------
    //  /checkhacks reload
    // -------------------------------------------------------
    private boolean handleReload(CommandSender sender) {
        if (!sender.hasPermission("checkhacks.reload")) {
            sender.sendMessage(MessageUtil.parse(plugin, "no-permission", Map.of()));
            return true;
        }
        plugin.getConfigManager().reload();
        sender.sendMessage(MessageUtil.parse(plugin, "reload-done", Map.of()));
        return true;
    }

    // -------------------------------------------------------
    //  /checkhacks ban <player> <hack> <duration>
    // -------------------------------------------------------
    private boolean handleBan(CommandSender sender, String[] args) {
        if (!sender.hasPermission("checkhacks.ban")) {
            sender.sendMessage(MessageUtil.parse(plugin, "no-permission", Map.of()));
            return true;
        }
        String prefix = plugin.getConfigManager().getPrefix();
        if (args.length < 4) {
            sender.sendMessage(MM.deserialize(prefix + "<red>Usage: /checkhacks ban <player> <hack> <duration|permanent>"));
            return true;
        }

        String playerName = args[1];
        String hackName   = args[2];
        String duration   = args[3];

        Player target = Bukkit.getPlayerExact(playerName);
        if (target == null) {
            sender.sendMessage(MessageUtil.parse(plugin, "player-not-found", Map.of("player", playerName)));
            return true;
        }

        // Validate duration
        if (!duration.equalsIgnoreCase("permanent")) {
            Duration parsed = plugin.getBanManager().parseDuration(duration);
            if (parsed == null) {
                sender.sendMessage(MM.deserialize(prefix
                        + "<red>Invalid duration <white>" + duration
                        + "<red>. Use e.g. <white>7d<red>, <white>24h<red>, <white>30m<red>, <white>1d12h<red> or <white>permanent<red>."));
                return true;
            }
        }

        String reasonTemplate = plugin.getConfigManager().getBanReason();
        plugin.getBanManager().banPlayer(target, hackName, duration, reasonTemplate);

        String durationDisplay = duration.equalsIgnoreCase("permanent")
                ? "permanently"
                : "for " + plugin.getBanManager().formatDuration(plugin.getBanManager().parseDuration(duration));

        sender.sendMessage(MM.deserialize(prefix
                + "<white>Banned <yellow>" + target.getName()
                + " <white>" + durationDisplay
                + " <white>for <yellow>" + hackName + "<white>."));
        return true;
    }

    // -------------------------------------------------------
    //  /checkhacks <player> [hack1,hack2,...]
    // -------------------------------------------------------
    private boolean handleCheck(CommandSender sender, String[] args) {
        if (!sender.hasPermission("checkhacks.check")) {
            sender.sendMessage(MessageUtil.parse(plugin, "no-permission", Map.of()));
            return true;
        }
        String prefix = plugin.getConfigManager().getPrefix();
        if (args.length < 1) {
            sender.sendMessage(MM.deserialize(prefix
                    + "<red>Usage: /checkhacks <player> [hack1,hack2,...]\n"
                    + prefix + "<red>       /checkhacks ban <player> <hack> <duration>\n"
                    + prefix + "<red>       /checkhacks reload"));
            return true;
        }

        Player target = Bukkit.getPlayerExact(args[0]);
        if (target == null) {
            sender.sendMessage(MessageUtil.parse(plugin, "player-not-found", Map.of("player", args[0])));
            return true;
        }
        if (plugin.getCheckManager().isChecking(target.getUniqueId())) {
            sender.sendMessage(MessageUtil.parse(plugin, "already-checking", Map.of("player", target.getName())));
            return true;
        }

        List<HackDefinition> hacks;
        if (args.length >= 2) {
            hacks = new ArrayList<>();
            for (String id : args[1].split(",")) {
                HackDefinition h = plugin.getConfigManager().getHack(id.trim().toLowerCase());
                if (h == null) {
                    sender.sendMessage(MessageUtil.parse(plugin, "invalid-hack", Map.of("hack", id.trim())));
                    return true;
                }
                hacks.add(h);
            }
        } else {
            hacks = plugin.getConfigManager().getDefaultCheckHacks();
        }

        if (hacks.isEmpty()) {
            sender.sendMessage(MM.deserialize(prefix + "<red>No valid hacks to check."));
            return true;
        }

        Player initiator = sender instanceof Player p ? p : null;
        String reason = initiator != null ? "Manual check by " + initiator.getName() : "Console check";
        plugin.getCheckManager().startCheck(target, initiator, hacks, false, reason);
        return true;
    }

    // -------------------------------------------------------
    //  Tab completion
    // -------------------------------------------------------
    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        String prefix2 = args.length > 0 ? args[0].toLowerCase() : "";

        if (args.length == 1) {
            List<String> suggestions = new ArrayList<>(List.of("ban", "reload"));
            Bukkit.getOnlinePlayers().stream().map(Player::getName).forEach(suggestions::add);
            return suggestions.stream()
                    .filter(s -> s.toLowerCase().startsWith(prefix2))
                    .collect(Collectors.toList());
        }

        // /checkhacks ban <player> <hack> <duration>
        if (args[0].equalsIgnoreCase("ban")) {
            if (!sender.hasPermission("checkhacks.ban")) return List.of();
            if (args.length == 2) {
                return Bukkit.getOnlinePlayers().stream()
                        .map(Player::getName)
                        .filter(n -> n.toLowerCase().startsWith(args[1].toLowerCase()))
                        .collect(Collectors.toList());
            }
            if (args.length == 3) {
                return plugin.getConfigManager().getHacks().keySet().stream()
                        .filter(id -> id.startsWith(args[2].toLowerCase()))
                        .collect(Collectors.toList());
            }
            if (args.length == 4) {
                return List.of("permanent", "30m", "1h", "12h", "1d", "7d", "30d");
            }
            return List.of();
        }

        // /checkhacks <player> [hacks]
        if (!sender.hasPermission("checkhacks.check")) return List.of();
        if (args.length == 2) {
            String typed   = args[1];
            String pfx     = typed.contains(",") ? typed.substring(0, typed.lastIndexOf(',') + 1) : "";
            String current = typed.contains(",") ? typed.substring(typed.lastIndexOf(',') + 1) : typed;
            return plugin.getConfigManager().getHacks().keySet().stream()
                    .filter(id -> id.startsWith(current.toLowerCase()))
                    .map(id -> pfx + id)
                    .collect(Collectors.toList());
        }
        return List.of();
    }
}
