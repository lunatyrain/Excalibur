package dev.excalibur;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.server.ServerCommandEvent;
import org.bukkit.inventory.EquipmentSlot;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Pickup animation, the sword stone's right click, and the "/summon excalibur" shortcut. */
public final class StoneListener implements Listener {
    private final ExcaliburPlugin plugin;
    private final Map<UUID, Long> lastCollect = new HashMap<>();

    public StoneListener(ExcaliburPlugin plugin) { this.plugin = plugin; }

    // ------------------------------------------------------------ collecting
    @EventHandler(ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent e) {
        if (!(e.getEntity() instanceof Player p)) return;
        if (!ExcaliburItem.is(e.getItem().getItemStack())) return;
        long now = System.currentTimeMillis();
        Long last = lastCollect.get(p.getUniqueId());
        if (last != null && now - last < 4000) return; // dropping and re-grabbing shouldn't spam it
        lastCollect.put(p.getUniqueId(), now);
        CollectAnimation.play(plugin, p, null, null);
    }

    // ------------------------------------------------------------ the stone
    @EventHandler
    public void onStoneClick(PlayerInteractEntityEvent e) {
        if (!(e.getRightClicked() instanceof Interaction in) || !SwordStone.isStone(in)) return;
        e.setCancelled(true);
        if (e.getHand() != EquipmentSlot.HAND) return;
        Player p = e.getPlayer();
        if (!p.hasPermission("excalibur.pull")) {
            p.sendActionBar(Component.text("You are not worthy.", NamedTextColor.RED));
            return;
        }
        StonePull.start(plugin, p, in);
    }

    /** While pulling, the player is rooted (they can still look around). */
    @EventHandler(ignoreCancelled = true)
    public void onMove(PlayerMoveEvent e) {
        if (!StonePull.isLocked(e.getPlayer())) return;
        Location from = e.getFrom(), to = e.getTo();
        if (to == null) return;
        if (from.getX() != to.getX() || from.getZ() != to.getZ()) {
            e.setTo(new Location(to.getWorld(), from.getX(), to.getY(), from.getZ(), to.getYaw(), to.getPitch()));
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        lastCollect.remove(e.getPlayer().getUniqueId());
        StonePull.cancelFor(e.getPlayer());
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent e) { StonePull.cancelFor(e.getEntity()); }

    // ------------------------------------------------------------ /summon excalibur
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onPlayerCommand(PlayerCommandPreprocessEvent e) {
        String[] coords = parse(e.getMessage());
        if (coords == null) return;
        Player p = e.getPlayer();
        if (!p.hasPermission("excalibur.admin")) return; // let vanilla answer
        e.setCancelled(true);
        SwordStone.summonFor(p, coords);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onServerCommand(ServerCommandEvent e) {
        String[] coords = parse(e.getCommand());
        if (coords == null) return;
        CommandSender s = e.getSender();
        e.setCancelled(true);
        SwordStone.summonFor(s, coords);
    }

    /** @return the coordinate arguments after "summon excalibur", or null if this isn't that command. */
    private static String[] parse(String raw) {
        if (raw == null) return null;
        String[] a = raw.trim().replaceFirst("^/", "").split("\\s+");
        if (a.length < 2) return null;
        String cmd = a[0].toLowerCase();
        if (!cmd.equals("summon") && !cmd.equals("minecraft:summon")) return null;
        String what = a[1].toLowerCase();
        if (!what.equals("excalibur") && !what.equals("excalibur:excalibur") && !what.equals("minecraft:excalibur")) return null;
        return Arrays.copyOfRange(a, 2, a.length);
    }
}
