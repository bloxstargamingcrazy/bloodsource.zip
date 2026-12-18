package dev.bloodprice;

import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Applies milestone perks (attribute bonuses and effects) based on a player's bounty. */
public final class PerkManager {

    private record Tier(long threshold,
                        Map<Attribute, Double> percent,
                        Map<Attribute, Double> add,
                        Map<PotionEffectType, Integer> effects) {}

    private final BloodPricePlugin plugin;
    private final DataStore store;

    public PerkManager(BloodPricePlugin plugin, DataStore store) {
        this.plugin = plugin;
        this.store = store;
    }

    public void refresh(Player p) {
        apply(p, store.get(p.getUniqueId()).bounty, load());
    }

    public void refreshAll() {
        List<Tier> tiers = load();
        for (Player p : Bukkit.getOnlinePlayers()) {
            apply(p, store.get(p.getUniqueId()).bounty, tiers);
        }
    }

    /** Removes every perk (used on shutdown so nothing lingers if the plugin is removed). */
    public void clearAll() {
        List<Tier> tiers = load();
        for (Player p : Bukkit.getOnlinePlayers()) {
            apply(p, Long.MIN_VALUE, tiers);
        }
    }

    // ---- config parsing ----

    private List<Tier> load() {
        List<Tier> out = new ArrayList<>();
        ConfigurationSection root = plugin.getConfig().getConfigurationSection("milestone-perks");
        if (root == null) return out;
        for (String key : root.getKeys(false)) {
            long threshold;
            try {
                threshold = Long.parseLong(key);
            } catch (NumberFormatException ex) {
                continue;
            }
            ConfigurationSection sec = root.getConfigurationSection(key);
            if (sec == null) continue;
            out.add(new Tier(threshold,
                    attributes(sec.getConfigurationSection("percent")),
                    attributes(sec.getConfigurationSection("add")),
                    effects(sec.getConfigurationSection("effects"))));
        }
        out.sort(Comparator.comparingLong(Tier::threshold));
        return out;
    }

    private Map<Attribute, Double> attributes(ConfigurationSection s) {
        Map<Attribute, Double> map = new LinkedHashMap<>();
        if (s == null) return map;
        for (String name : s.getKeys(false)) {
            NamespacedKey nk = NamespacedKey.fromString("minecraft:" + name.toLowerCase());
            Attribute a = nk == null ? null : Registry.ATTRIBUTE.get(nk);
            if (a == null) {
                plugin.getLogger().warning("Unknown attribute in milestone-perks: " + name);
                continue;
            }
            map.put(a, s.getDouble(name));
        }
        return map;
    }

    private Map<PotionEffectType, Integer> effects(ConfigurationSection s) {
        Map<PotionEffectType, Integer> map = new LinkedHashMap<>();
        if (s == null) return map;
        for (String name : s.getKeys(false)) {
            NamespacedKey nk = NamespacedKey.fromString("minecraft:" + name.toLowerCase());
            PotionEffectType t = nk == null ? null : PotionEffectType.getByKey(nk);
            if (t == null) {
                plugin.getLogger().warning("Unknown effect in milestone-perks: " + name);
                continue;
            }
            map.put(t, s.getInt(name));
        }
        return map;
    }

    // ---- applying ----

    private void apply(Player p, long bounty, List<Tier> tiers) {
        Map<Attribute, Double> wantPercent = new HashMap<>();
        Map<Attribute, Double> wantAdd = new HashMap<>();
        Map<PotionEffectType, Integer> wantEffects = new HashMap<>();
        Set<PotionEffectType> configured = new HashSet<>();

        for (Tier t : tiers) {
            configured.addAll(t.effects().keySet());
            if (bounty >= t.threshold()) {
                t.percent().forEach((a, v) -> wantPercent.merge(a, v, Double::sum));
                t.add().forEach((a, v) -> wantAdd.merge(a, v, Double::sum));
                t.effects().forEach((e, amp) -> wantEffects.merge(e, amp, Math::max));
            }
        }

        // Attributes: only touch modifiers that actually need to change
        for (Attribute a : Registry.ATTRIBUTE) {
            AttributeInstance inst = p.getAttribute(a);
            if (inst == null) continue;
            String name = a.getKey().getKey();
            sync(inst, new NamespacedKey(plugin, "perk_p_" + name),
                    wantPercent.get(a), AttributeModifier.Operation.MULTIPLY_SCALAR_1);
            sync(inst, new NamespacedKey(plugin, "perk_a_" + name),
                    wantAdd.get(a), AttributeModifier.Operation.ADD_NUMBER);
        }

        // Effects: infinite duration, no particles
        for (PotionEffectType t : configured) {
            Integer amp = wantEffects.get(t);
            PotionEffect cur = p.getPotionEffect(t);
            if (amp != null) {
                if (cur != null && cur.getAmplifier() > amp) continue; // keep a stronger natural effect
                if (cur != null && cur.getAmplifier() == amp
                        && cur.getDuration() == PotionEffect.INFINITE_DURATION) continue;
                p.addPotionEffect(new PotionEffect(t, PotionEffect.INFINITE_DURATION, amp, true, false, true));
            } else if (cur != null && cur.getDuration() == PotionEffect.INFINITE_DURATION) {
                p.removePotionEffect(t);
            }
        }
    }

    private void sync(AttributeInstance inst, NamespacedKey key, Double amount,
                      AttributeModifier.Operation op) {
        AttributeModifier cur = null;
        for (AttributeModifier m : inst.getModifiers()) {
            if (m.getKey().equals(key)) {
                cur = m;
                break;
            }
        }
        if (amount == null || amount == 0.0) {
            if (cur != null) inst.removeModifier(cur);
            return;
        }
        if (cur != null) {
            if (Math.abs(cur.getAmount() - amount) < 1e-9 && cur.getOperation() == op) return;
            inst.removeModifier(cur);
        }
        inst.addTransientModifier(new AttributeModifier(key, amount, op));
    }
}
