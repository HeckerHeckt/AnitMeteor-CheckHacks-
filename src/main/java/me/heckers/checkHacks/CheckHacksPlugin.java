package me.heckers.checkHacks;

import me.heckers.checkHacks.commands.CHReloadCommand;
import me.heckers.checkHacks.commands.CheckHacksCommand;
import me.heckers.checkHacks.listeners.JoinListener;
import me.heckers.checkHacks.listeners.SignListener;
import me.heckers.checkHacks.managers.BanManager;
import me.heckers.checkHacks.managers.CheckManager;
import me.heckers.checkHacks.managers.ConfigManager;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;

public class CheckHacksPlugin extends JavaPlugin {
    private static CheckHacksPlugin instance;
    private ConfigManager configManager;
    private CheckManager checkManager;
    private BanManager banManager;

    @Override
    public void onEnable() {
        instance = this;
        saveDefaultConfig();
        configManager = new ConfigManager(this);
        banManager = new BanManager(this);
        checkManager = new CheckManager(this);

        CheckHacksCommand checkCmd = new CheckHacksCommand(this);
        getCommand("checkhacks").setExecutor(checkCmd);
        getCommand("checkhacks").setTabCompleter(checkCmd);
        getCommand("chreload").setExecutor(new CHReloadCommand(this));

        getServer().getPluginManager().registerEvents(new SignListener(this), (Plugin) this);
        getServer().getPluginManager().registerEvents(new JoinListener(this), (Plugin) this);

        getLogger().info("CheckHacks v" + getDescription().getVersion() + " enabled.");
    }

    @Override
    public void onDisable() {
        if (checkManager != null) checkManager.cleanup();
        getLogger().info("CheckHacks disabled.");
    }

    public static CheckHacksPlugin getInstance() { return instance; }
    public ConfigManager getConfigManager() { return configManager; }
    public CheckManager getCheckManager() { return checkManager; }
    public BanManager getBanManager() { return banManager; }
}
