package dev.excalibur;

import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Who each Excalibur owner trusts. Trusted players get healed by Avalon Sanctuary and spared by Divine Judgement. */
public final class TrustManager {
    private final ExcaliburPlugin plugin;
    private final File file;
    private final Map<UUID, Set<UUID>> trusted = new HashMap<>();

    public TrustManager(ExcaliburPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "trust.yml");
        load();
    }

    private void load() {
        if (!file.exists()) return;
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        for (String owner : y.getKeys(false)) {
            try {
                UUID o = UUID.fromString(owner);
                Set<UUID> set = new HashSet<>();
                for (String s : y.getStringList(owner)) set.add(UUID.fromString(s));
                trusted.put(o, set);
            } catch (IllegalArgumentException ignored) { /* skip bad entry */ }
        }
    }

    private void save() {
        YamlConfiguration y = new YamlConfiguration();
        for (Map.Entry<UUID, Set<UUID>> en : trusted.entrySet()) {
            List<String> list = new ArrayList<>();
            for (UUID u : en.getValue()) list.add(u.toString());
            if (!list.isEmpty()) y.set(en.getKey().toString(), list);
        }
        try {
            plugin.getDataFolder().mkdirs();
            y.save(file);
        } catch (IOException ex) {
            plugin.getLogger().warning("Could not save trust.yml: " + ex);
        }
    }

    /** The owner always counts as trusted by themselves. */
    public boolean isTrusted(UUID owner, UUID other) {
        if (owner.equals(other)) return true;
        Set<UUID> set = trusted.get(owner);
        return set != null && set.contains(other);
    }

    public boolean add(UUID owner, UUID other) {
        boolean changed = trusted.computeIfAbsent(owner, k -> new HashSet<>()).add(other);
        if (changed) save();
        return changed;
    }

    public boolean remove(UUID owner, UUID other) {
        Set<UUID> set = trusted.get(owner);
        boolean changed = set != null && set.remove(other);
        if (changed) save();
        return changed;
    }

    public Set<UUID> of(UUID owner) {
        return trusted.getOrDefault(owner, Set.of());
    }
}
