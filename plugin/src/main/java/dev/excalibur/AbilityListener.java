package dev.excalibur;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;

public final class AbilityListener implements Listener {
    private final ExcaliburPlugin plugin;

    public AbilityListener(ExcaliburPlugin plugin) { this.plugin = plugin; }

    // HIGHEST so protection plugins (e.g. CombatSpawn's spawn protection, which denies item use at HIGH)
    // have already had their say by the time we look at the event.
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInteract(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND) return;
        // Item use was denied by another plugin (spawn protection, claims, ...): no abilities there.
        if (plugin.getConfig().getBoolean("respect-protection", true)
                && e.useItemInHand() == Event.Result.DENY) return;
        Player p = e.getPlayer();
        if (!ExcaliburItem.is(e.getItem()) || !p.hasPermission("excalibur.use")) return;

        Action a = e.getAction();
        if (a == Action.RIGHT_CLICK_AIR || a == Action.RIGHT_CLICK_BLOCK) {
            if (p.isSneaking()) {
                use(p, Cooldowns.Ability.SANCTUARY, () -> { AvalonSanctuary.cast(plugin, p); return true; });
            } else {
                use(p, Cooldowns.Ability.JUDGEMENT, () -> DivineJudgement.cast(plugin, p));
            }
        }
    }

    private void use(Player p, Cooldowns.Ability ability, java.util.function.BooleanSupplier cast) {
        if (!plugin.cooldowns().ready(p, ability)) return; // HUD already shows the timer
        if (!cast.getAsBoolean()) {
            p.sendActionBar(Component.text("No target in range.", NamedTextColor.RED));
            return;
        }
        double cd = plugin.getConfig().getDouble(ability.configKey + ".cooldown", 10);
        plugin.cooldowns().start(p, ability, cd);
    }
}
