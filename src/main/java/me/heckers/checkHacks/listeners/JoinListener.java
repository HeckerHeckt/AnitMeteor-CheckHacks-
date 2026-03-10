package me.heckers.checkHacks.listeners;

import java.util.List;
import java.util.Map;
import me.heckers.checkHacks.CheckHacksPlugin;
import me.heckers.checkHacks.HackDefinition;
import me.heckers.checkHacks.utils.MessageUtil;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.Bukkit;

public class JoinListener implements Listener {
    private final CheckHacksPlugin plugin;

    public JoinListener(CheckHacksPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        if (!plugin.getConfigManager().isJoinCheckEnabled()) return;
        Player player = event.getPlayer();

        if (plugin.getConfigManager().isOnlyFirstJoin() && player.hasPlayedBefore()) return;

        List<HackDefinition> hacks = plugin.getConfigManager().getJoinCheckHacks();
        if (hacks.isEmpty()) return;

        MessageUtil.broadcastComponent(
                MessageUtil.parse(plugin, "join-check", Map.of("player", player.getName())),
                "checkhacks.results");

        Bukkit.getScheduler().runTaskLater((Plugin) plugin, () -> {
            if (player.isOnline())
                plugin.getCheckManager().startCheck(player, null, hacks, true, "Auto-check on join");
        }, 40L);
    }
}
