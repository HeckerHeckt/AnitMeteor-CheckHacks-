package me.heckers.checkHacks.utils;

import java.util.Map;
import me.heckers.checkHacks.CheckHacksPlugin;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

public class MessageUtil {
    private static final MiniMessage MM = MiniMessage.miniMessage();

    public static Component parse(CheckHacksPlugin plugin, String messageKey, Map<String, String> placeholders) {
        return parseRaw(plugin, plugin.getConfigManager().getMessage(messageKey), placeholders);
    }

    public static Component parseRaw(CheckHacksPlugin plugin, String raw, Map<String, String> placeholders) {
        raw = raw.replace("{prefix}", plugin.getConfigManager().getPrefix());
        for (Map.Entry<String, String> e : placeholders.entrySet())
            raw = raw.replace("{" + e.getKey() + "}", e.getValue());
        if (isPapiAvailable())
            raw = applyPapi(null, raw);
        return MM.deserialize(raw);
    }

    public static void broadcast(CheckHacksPlugin plugin, String messageKey, String permission, Map<String, String> placeholders) {
        broadcastComponent(parse(plugin, messageKey, placeholders), permission);
    }

    public static void broadcastComponent(Component msg, String permission) {
        for (Player p : Bukkit.getOnlinePlayers())
            if (p.hasPermission(permission)) p.sendMessage(msg);
        Bukkit.getConsoleSender().sendMessage(msg);
    }

    private static boolean isPapiAvailable() {
        return Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI");
    }

    private static String applyPapi(Player player, String text) {
        try {
            Class<?> papi = Class.forName("me.clip.placeholderapi.PlaceholderAPI");
            return (String) papi.getMethod("setPlaceholders", Player.class, String.class).invoke(null, player, text);
        } catch (Exception e) {
            return text;
        }
    }
}
