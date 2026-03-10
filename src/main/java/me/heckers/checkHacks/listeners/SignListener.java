package me.heckers.checkHacks.listeners;

import me.heckers.checkHacks.CheckHacksPlugin;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.SignChangeEvent;

public class SignListener implements Listener {
    private final CheckHacksPlugin plugin;

    public SignListener(CheckHacksPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = false)
    public void onSignChange(SignChangeEvent event) {
        Player player = event.getPlayer();
        if (!plugin.getCheckManager().isChecking(player.getUniqueId())) return;

        event.setCancelled(true);
        String[] lines = new String[4];
        for (int i = 0; i < 4; i++) {
            Component c = event.line(i);
            lines[i] = c != null ? PlainTextComponentSerializer.plainText().serialize(c) : "";
        }
        plugin.getCheckManager().handleBatchResponse(player, lines);
    }
}
