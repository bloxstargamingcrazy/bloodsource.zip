package dev.bloodprice;

import dev.bloodprice.DataStore.PlayerData;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class Commands implements CommandExecutor, TabCompleter {

    private final BloodPricePlugin plugin;
    private final DataStore store;
    private final BountyManager bounty;

    public Commands(BloodPricePlugin plugin, DataStore store, BountyManager bounty) {
        this.plugin = plugin;
        this.store = store;
        this.bounty = bounty;
    }

    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] a) {
        switch (cmd.getName().toLowerCase()) {
            case "bal" -> bal(s, a);
            case "bounty" -> bountyCmd(s, a);
            case "revenge" -> revenge(s);
            case "coins" -> coins(s, a);
            default -> { }
        }
        return true;
    }

    // ---- /bal [player] ----
    private void bal(CommandSender s, String[] a) {
        UUID target;
        if (a.length >= 1) {
            target = store.resolve(a[0]);
            if (target == null) {
                Text.send(s, "&cUnknown player: " + a[0]);
                return;
            }
        } else if (s instanceof Player p) {
            target = p.getUniqueId();
        } else {
            Text.send(s, "&cUsage: /bal <player>");
            return;
        }
        PlayerData d = store.get(target);
        Text.send(s, "&6" + d.name + "&7's balance: &e" + Text.n(d.coins) + " coins");
    }

    // ---- /bounty [view <player> | top | <player>] ----
    private void bountyCmd(CommandSender s, String[] a) {
        if (a.length >= 1 && a[0].equalsIgnoreCase("top")) {
            top(s);
            return;
        }
        int idx = (a.length >= 1 && a[0].equalsIgnoreCase("view")) ? 1 : 0;
        UUID target;
        if (a.length > idx) {
            target = store.resolve(a[idx]);
            if (target == null) {
                Text.send(s, "&cUnknown player: " + a[idx]);
                return;
            }
        } else if (s instanceof Player p) {
            target = p.getUniqueId();
        } else {
            Text.send(s, "&cUsage: /bounty view <player>");
            return;
        }

        PlayerData d = store.get(target);
        Text.send(s, "&8--- &cBounty: &f" + d.name + " &8---");
        Text.send(s, "&7Current bounty: &c" + Text.n(d.bounty));
        Text.send(s, "&7Killing them pays: &c+" + Text.n(bounty.transferFor(d.bounty)) + " bounty &7and &e"
                + Text.n(bounty.coinsFor(d.bounty)) + " coins");
        long next = bounty.nextMilestone(d.bounty);
        if (next > 0) {
            Text.send(s, "&7Next milestone: &f" + Text.n(next) + " &7bounty");
        }
        Text.send(s, "&7Coins awarded from hunting: &6" + Text.n(d.earned));
    }

    private void top(CommandSender s) {
        List<PlayerData> list = new ArrayList<>();
        for (PlayerData d : store.all().values()) {
            if (d.bounty > 0) list.add(d);
        }
        list.sort((x, y) -> Long.compare(y.bounty, x.bounty));
        Text.send(s, "&8--- &cTop Bounties &8---");
        if (list.isEmpty()) {
            Text.send(s, "&7No active bounties.");
            return;
        }
        for (int i = 0; i < Math.min(10, list.size()); i++) {
            PlayerData d = list.get(i);
            Text.send(s, "&7" + (i + 1) + ". &f" + d.name + " &8- &c" + Text.n(d.bounty));
        }
    }

    // ---- /revenge ----
    private void revenge(CommandSender s) {
        if (!(s instanceof Player p)) {
            Text.send(s, "&cPlayers only.");
            return;
        }
        PlayerData d = store.get(p.getUniqueId());
        if (d.lastKiller == null) {
            Text.send(s, "&7You have no active Revenge Contract.");
            return;
        }
        long bonus = plugin.getConfig().getLong("revenge-bonus", 50);
        Text.send(s, "&cRevenge Contract: &7kill &f" + store.nameOf(d.lastKiller)
                + " &7for a &e+" + Text.n(bonus) + " coin &7bonus.");
    }

    // ---- /coins <set|add|take> <player> <amount> ----
    private void coins(CommandSender s, String[] a) {
        if (!s.hasPermission("bloodprice.admin")) {
            Text.send(s, "&cYou don't have permission.");
            return;
        }
        if (a.length != 3) {
            Text.send(s, "&cUsage: /coins <set|add|take> <player> <amount>");
            return;
        }
        long amt;
        try {
            amt = Long.parseLong(a[2]);
        } catch (NumberFormatException ex) {
            Text.send(s, "&cAmount must be a whole number.");
            return;
        }
        if (amt < 0 || amt > 1_000_000_000_000L) {
            Text.send(s, "&cAmount must be between 0 and 1,000,000,000,000.");
            return;
        }
        UUID t = store.resolve(a[1]);
        if (t == null) {
            Text.send(s, "&cUnknown player: " + a[1] + " (they must have joined before).");
            return;
        }
        PlayerData d = store.get(t);
        switch (a[0].toLowerCase()) {
            case "set" -> d.coins = amt;
            case "add" -> d.coins += amt;
            case "take" -> d.coins = Math.max(0, d.coins - amt);
            default -> {
                Text.send(s, "&cUsage: /coins <set|add|take> <player> <amount>");
                return;
            }
        }
        Text.send(s, "&a" + d.name + " now has &e" + Text.n(d.coins) + " coins&a.");
        Player online = Bukkit.getPlayer(t);
        if (online != null && !online.equals(s)) {
            Text.send(online, "&7Your balance is now &e" + Text.n(d.coins) + " coins&7.");
        }
    }

    // ---- tab completion ----
    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String label, String[] a) {
        List<String> out = new ArrayList<>();
        List<String> names = new ArrayList<>();
        for (Player p : Bukkit.getOnlinePlayers()) names.add(p.getName());

        switch (cmd.getName().toLowerCase()) {
            case "coins" -> {
                if (!s.hasPermission("bloodprice.admin")) return List.of();
                if (a.length == 1) out.addAll(List.of("set", "add", "take"));
                else if (a.length == 2) out.addAll(names);
            }
            case "bounty" -> {
                if (a.length == 1) {
                    out.addAll(List.of("view", "top"));
                    out.addAll(names);
                } else if (a.length == 2 && a[0].equalsIgnoreCase("view")) {
                    out.addAll(names);
                }
            }
            case "bal" -> {
                if (a.length == 1) out.addAll(names);
            }
            default -> { }
        }
        String prefix = a[a.length - 1].toLowerCase();
        return out.stream().filter(x -> x.toLowerCase().startsWith(prefix)).toList();
    }
}
