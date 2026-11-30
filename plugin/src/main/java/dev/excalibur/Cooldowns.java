package dev.excalibur;

import org.bukkit.entity.Player;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class Cooldowns {
    public enum Ability {
        JUDGEMENT("divine-judgement", "Judgement"),
        SLASH("holy-slash", "Slash"),
        SANCTUARY("avalon-sanctuary", "Sanctuary");

        public final String configKey;
        public final String label;
        Ability(String configKey, String label) { this.configKey = configKey; this.label = label; }
    }

    private final Map<UUID, EnumMap<Ability, Long>> map = new HashMap<>();

    public double remaining(Player p, Ability a) {
        EnumMap<Ability, Long> m = map.get(p.getUniqueId());
        if (m == null) return 0;
        Long until = m.get(a);
        if (until == null) return 0;
        return Math.max(0, (until - System.currentTimeMillis()) / 1000.0);
    }

    public boolean ready(Player p, Ability a) { return remaining(p, a) <= 0; }

    public void start(Player p, Ability a, double seconds) {
        map.computeIfAbsent(p.getUniqueId(), k -> new EnumMap<>(Ability.class))
           .put(a, System.currentTimeMillis() + (long) (seconds * 1000));
    }

    public void clear(Player p) { map.remove(p.getUniqueId()); }
}
