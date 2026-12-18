package dev.bloodprice;

import dev.bloodprice.DataStore.PlayerData;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerRespawnEvent;

import java.util.HashMap;
import java.util.Map;

public final class KillListener implements Listener {

    private final BloodPricePlugin plugin;
    private final DataStore store;
    private final BountyManager bounty;
    private final PerkManager perks;
    private final Map<String, Long> pairKills = new HashMap<>();

    public KillListener(BloodPricePlugin plugin, DataStore store, BountyManager bounty, PerkManager perks) {
        this.plugin = plugin;
        this.store = store;
        this.bounty = bounty;
        this.perks = perks;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        store.get(e.getPlayer().getUniqueId()).name = e.getPlayer().getName();
        perks.refresh(e.getPlayer());
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent e) {
        Player p = e.getPlayer();
        plugin.getServer().getScheduler().runTask(plugin, () -> perks.refresh(p));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDeath(PlayerDeathEvent e) {
        Player victim = e.getEntity();
        Player killer = victim.getKiller();
        if (killer == null || killer.getUniqueId().equals(victim.getUniqueId())) return;

        PlayerData v = store.get(victim.getUniqueId());
        PlayerData k = store.get(killer.getUniqueId());
        v.name = victim.getName();
        k.name = killer.getName();

        // Anti-farming: repeat kills on the same victim inside the cooldown pay nothing
        long now = System.currentTimeMillis();
        long cooldownMs = plugin.getConfig().getLong("same-victim-cooldown-seconds", 600) * 1000L;
        String pair = killer.getUniqueId() + ":" + victim.getUniqueId();
        Long prev = pairKills.get(pair);
        boolean farming = prev != null && now - prev < cooldownMs;
        if (!farming) pairKills.put(pair, now);

        // Blood Price: victim loses bounty, killer gains it plus coins
        long victimBounty = v.bounty;
        long lost = bounty.transferFor(victimBounty);
        long minGain = plugin.getConfig().getLong("min-bounty-per-kill", 100);
        long gain = farming ? 0 : Math.max(lost, minGain);
        long coins = farming ? 0 : bounty.coinsFor(victimBounty);

        // Revenge Contract: killing the player who last killed you
        boolean revenge = !farming && victim.getUniqueId().equals(k.lastKiller);
        long revengeBonus = revenge ? plugin.getConfig().getLong("revenge-bonus", 50) : 0;

        long total = coins + revengeBonus;
        if (total > 0) {
            k.coins += total;
            k.earned += total;
        }

        v.bounty = victimBounty - lost;
        v.lastKiller = killer.getUniqueId();
        if (revenge) k.lastKiller = null;

        long before = k.bounty;
        k.bounty += gain;
        perks.refresh(killer);

        // Messages
        if (!farming && victimBounty > 0) {
            Text.send(killer, "&6Blood price collected from &f" + victim.getName()
                    + "&6: &c+" + Text.n(gain) + " bounty&6, &e+" + Text.n(coins) + " coins");
        }
        if (revenge) {
            Text.send(killer, "&cRevenge complete! &e+" + Text.n(revengeBonus) + " bonus coins");
        }
        Text.send(victim, "&7You were killed by &f" + killer.getName()
                + "&7. Kill them for a Revenge Contract bonus. &8(/revenge)");
        if (lost > 0) {
            Text.send(victim, "&7You lost &c" + Text.n(lost) + " bounty&7.");
        }
        long milestone = bounty.milestoneCrossed(before, k.bounty);
        if (milestone > 0) {
            plugin.getServer().broadcast(Text.c("&4&lBOUNTY &c" + killer.getName()
                    + " now carries a bounty of &f" + Text.n(k.bounty)
                    + "&c! Killing them pays &e" + Text.n(bounty.coinsFor(k.bounty)) + " coins&c."));
        }
    }
}
