package me.heckers.checkHacks.commands;

import java.util.Map;
import me.heckers.checkHacks.CheckHacksPlugin;
import me.heckers.checkHacks.utils.MessageUtil;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;

public class CHReloadCommand implements CommandExecutor {
    private final CheckHacksPlugin plugin;

    public CHReloadCommand(CheckHacksPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("checkhacks.reload")) {
            sender.sendMessage(MessageUtil.parse(plugin, "no-permission", Map.of()));
            return true;
        }
        plugin.getConfigManager().reload();
        sender.sendMessage(MessageUtil.parse(plugin, "reload-done", Map.of()));
        return true;
    }
}
