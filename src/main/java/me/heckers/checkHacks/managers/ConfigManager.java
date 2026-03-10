package me.heckers.checkHacks.managers;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import me.heckers.checkHacks.CheckHacksPlugin;
import me.heckers.checkHacks.DetectionMode;
import me.heckers.checkHacks.HackDefinition;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;

public class ConfigManager {
    private final CheckHacksPlugin plugin;
    private FileConfiguration config;
    private final Map<String, HackDefinition> hacks = new LinkedHashMap<>();

    public ConfigManager(CheckHacksPlugin plugin) {
        this.plugin = plugin;
        this.reload();
    }

    public void reload() {
        plugin.reloadConfig();
        config = plugin.getConfig();
        loadHacks();
    }

    private void loadHacks() {
        hacks.clear();
        ConfigurationSection section = config.getConfigurationSection("hacks");
        if (section == null) return;
        for (String id : section.getKeys(false)) {
            String displayName = section.getString(id + ".display-name", id);
            String key = section.getString(id + ".key", "");
            if (key.isBlank()) continue;
            DetectionMode mode;
            try {
                mode = DetectionMode.valueOf(section.getString(id + ".mode", "TRANSLATE").toUpperCase());
            } catch (IllegalArgumentException e) {
                mode = DetectionMode.TRANSLATE;
            }
            hacks.put(id, new HackDefinition(id, displayName, key, mode));
        }
        plugin.getLogger().info("Loaded " + hacks.size() + " hacks: " + hacks.keySet());
    }

    public Map<String, HackDefinition> getHacks() { return hacks; }
    public HackDefinition getHack(String id) { return hacks.get(id); }

    public List<HackDefinition> getDefaultCheckHacks() { return resolveList("default-check-hacks"); }
    public List<HackDefinition> getJoinCheckHacks()    { return resolveList("auto-check-on-join.hacks"); }

    private List<HackDefinition> resolveList(String path) {
        List<HackDefinition> result = new ArrayList<>();
        for (String id : config.getStringList(path)) {
            HackDefinition h = hacks.get(id);
            if (h != null) result.add(h);
        }
        return result;
    }

    public String getPrefix()       { return config.getString("prefix", "<yellow>[CheckHacks] <gray>"); }
    public String getMessage(String key) { return config.getString("messages." + key, "<red>Missing: " + key); }

    public boolean isDiscordEnabled()   { return config.getBoolean("discord.enabled", false); }
    public String getWebhookUrl()       { return config.getString("discord.webhook-url", ""); }
    public int getEmbedColor()          { return config.getInt("discord.embed-color", 0xFFFF00); }
    public String getDiscordMessage()   { return config.getString("discord.message", ""); }

    public boolean isJoinCheckEnabled() { return config.getBoolean("auto-check-on-join.enabled", false); }
    public boolean isOnlyFirstJoin()    { return config.getBoolean("auto-check-on-join.only-first-join", false); }

    // Ban system
    public boolean isBanEnabled()   { return config.getBoolean("ban.enabled", false); }
    public String getBanDuration()  { return config.getString("ban.duration", "7d"); }
    public String getBanReason()    { return config.getString("ban.reason", "Cheating - detected {hack}"); }

    public int getTimeoutTicks()      { return config.getInt("timeout-ticks", 200); }
    public int getBetweenSignTicks()  { return config.getInt("between-sign-ticks", 20); }
}
