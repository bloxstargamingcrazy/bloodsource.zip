package dev.bloodprice;

import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

public final class BloodPricePlugin extends JavaPlugin {

    private DataStore store;

    @Override
    public void onEnable() {
        saveDefaultConfig();

        store = new DataStore(this);
        store.load();

        BountyManager bounty = new BountyManager(this);
        getServer().getPluginManager().registerEvents(new KillListener(this, store, bounty), this);

        Commands handler = new Commands(this, store, bounty);
        for (String name : new String[]{"bal", "bounty", "revenge", "coins"}) {
            PluginCommand c = getCommand(name);
            if (c != null) {
                c.setExecutor(handler);
                c.setTabCompleter(handler);
            }
        }

        // Autosave every 5 minutes
        getServer().getScheduler().runTaskTimer(this, store::save, 6000L, 6000L);
        getLogger().info("BloodPrice enabled.");
    }

    @Override
    public void onDisable() {
        if (store != null) store.save();
    }
}
