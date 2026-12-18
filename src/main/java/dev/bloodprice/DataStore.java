package dev.bloodprice;

import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.File;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class DataStore {

    public static final class PlayerData {
        public String name = "Unknown";
        public long coins;
        public long bounty;
        public long earned;
        public UUID lastKiller;
    }

    private final BloodPricePlugin plugin;
    private final File file;
    private final Map<UUID, PlayerData> players = new HashMap<>();

    public DataStore(BloodPricePlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "data.yml");
    }

    public PlayerData get(UUID id) {
        return players.computeIfAbsent(id, k -> new PlayerData());
    }

    public Map<UUID, PlayerData> all() {
        return players;
    }

    /** Online players first, then names seen before. Never does a web lookup. */
    public UUID resolve(String name) {
        Player online = Bukkit.getPlayerExact(name);
        if (online != null) return online.getUniqueId();
        for (Map.Entry<UUID, PlayerData> e : players.entrySet()) {
            if (e.getValue().name.equalsIgnoreCase(name)) return e.getKey();
        }
        return null;
    }

    public String nameOf(UUID id) {
        return id == null ? "Unknown" : get(id).name;
    }

    public void load() {
        if (!file.exists()) return;
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection sec = y.getConfigurationSection("players");
        if (sec == null) return;
        for (String key : sec.getKeys(false)) {
            UUID id;
            try {
                id = UUID.fromString(key);
            } catch (IllegalArgumentException ex) {
                continue;
            }
            PlayerData d = new PlayerData();
            d.name = sec.getString(key + ".name", "Unknown");
            d.coins = sec.getLong(key + ".coins");
            d.bounty = sec.getLong(key + ".bounty");
            d.earned = sec.getLong(key + ".earned");
            String lk = sec.getString(key + ".last-killer");
            if (lk != null) {
                try {
                    d.lastKiller = UUID.fromString(lk);
                } catch (IllegalArgumentException ignored) {
                }
            }
            players.put(id, d);
        }
    }

    public void save() {
        YamlConfiguration y = new YamlConfiguration();
        for (Map.Entry<UUID, PlayerData> e : players.entrySet()) {
            String p = "players." + e.getKey();
            PlayerData d = e.getValue();
            y.set(p + ".name", d.name);
            y.set(p + ".coins", d.coins);
            y.set(p + ".bounty", d.bounty);
            y.set(p + ".earned", d.earned);
            y.set(p + ".last-killer", d.lastKiller == null ? null : d.lastKiller.toString());
        }
        try {
            plugin.getDataFolder().mkdirs();
            y.save(file);
        } catch (IOException ex) {
            plugin.getLogger().severe("Could not save data.yml: " + ex.getMessage());
        }
    }
}
