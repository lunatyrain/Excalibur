package dev.excalibur;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class ExcaliburPlugin extends JavaPlugin implements Listener, TabExecutor {
    private final Cooldowns cooldowns = new Cooldowns();
    private TrustManager trust;

    public Cooldowns cooldowns() { return cooldowns; }
    public TrustManager trust() { return trust; }

    @Override
    public void onEnable() {
        saveDefaultConfig();
        trust = new TrustManager(this);
        SwordStone.init(this);
        ExcaliburItem.init(this);
        Bukkit.getPluginManager().registerEvents(new StoneListener(this), this);
        Bukkit.getPluginManager().registerEvents(new AbilityListener(this), this);
        Bukkit.getPluginManager().registerEvents(this, this);
        var cmd = getCommand("excalibur");
        if (cmd != null) { cmd.setExecutor(this); cmd.setTabCompleter(this); }

        // keep every Excalibur's tooltip in sync with config.yml (cheap: only touches changed items)
        Bukkit.getScheduler().runTaskTimer(this, () -> {
            for (Player p : Bukkit.getOnlinePlayers()) ExcaliburItem.refreshInventory(p);
        }, 40L, 40L);

        // action bar cooldown HUD
        Bukkit.getScheduler().runTaskTimer(this, () -> {
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (ExcaliburItem.is(p.getInventory().getItemInMainHand())) p.sendActionBar(hud(p));
            }
        }, 10L, 4L);
    }

    @Override
    public void onDisable() {
        StonePull.abortAll();        // put the sword back in the stone (or hand it over if already pulled)
        CollectAnimation.abortAll();
        ModelDisplay.removeAll();
    }

    private Component hud(Player p) {
        Component out = Component.text("\u2736 ", TextColor.color(0xFFD866));
        Cooldowns.Ability[] all = Cooldowns.Ability.values();
        for (int i = 0; i < all.length; i++) {
            double rem = cooldowns.remaining(p, all[i]);
            out = out.append(Component.text(all[i].label + " ", NamedTextColor.WHITE));
            out = out.append(rem <= 0
                    ? Component.text("READY", NamedTextColor.GREEN)
                    : Component.text(String.format("%.1fs", rem), NamedTextColor.RED));
            if (i < all.length - 1) out = out.append(Component.text("  |  ", NamedTextColor.DARK_GRAY));
        }
        return out;
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) { cooldowns.clear(e.getPlayer()); }

    // ------------------------------------------------------------ command
    @Override
    public boolean onCommand(CommandSender s, Command c, String label, String[] a) {
        if (a.length >= 1) {
            String sub = a[0].toLowerCase();
            if (sub.equals("trust") || sub.equals("untrust") || sub.equals("trustlist")) {
                handleTrust(s, sub, a);
                return true;
            }
        }
        if (!s.hasPermission("excalibur.admin")) { s.sendMessage(Component.text("No permission.", NamedTextColor.RED)); return true; }
        if (a.length >= 1 && a[0].equalsIgnoreCase("reload")) {
            reloadConfig();
            for (Player p : Bukkit.getOnlinePlayers()) ExcaliburItem.refreshInventory(p);
            s.sendMessage(Component.text("Excalibur config reloaded.", NamedTextColor.GOLD));
            return true;
        }
        if (a.length >= 1 && a[0].equalsIgnoreCase("summon")) {
            SwordStone.summonFor(s, java.util.Arrays.copyOfRange(a, 1, a.length));
            return true;
        }
        if (a.length >= 1 && a[0].equalsIgnoreCase("clearstones")) {
            int n = SwordStone.clearAll();
            s.sendMessage(Component.text("Removed " + n + " sword-stone parts from loaded chunks.", NamedTextColor.GOLD));
            return true;
        }
        Player target;
        if (a.length >= 2 && a[0].equalsIgnoreCase("give")) {
            target = Bukkit.getPlayer(a[1]);
            if (target == null) { s.sendMessage(Component.text("Player not found.", NamedTextColor.RED)); return true; }
        } else if (s instanceof Player p) {
            target = p;
        } else {
            s.sendMessage(Component.text("Usage: /excalibur give <player>", NamedTextColor.RED));
            return true;
        }
        Map<Integer, org.bukkit.inventory.ItemStack> left = target.getInventory().addItem(ExcaliburItem.create());
        left.values().forEach(i -> target.getWorld().dropItem(target.getLocation(), i));
        CollectAnimation.play(this, target, null, null);
        s.sendMessage(Component.text("Excalibur given to " + target.getName() + ".", NamedTextColor.GOLD));
        return true;
    }

    /** /excalibur trust <player> | untrust <player> | trustlist. Open to anyone with excalibur.use. */
    private void handleTrust(CommandSender s, String sub, String[] a) {
        if (!(s instanceof Player me)) {
            s.sendMessage(Component.text("Only players have a trust list.", NamedTextColor.RED));
            return;
        }
        if (!me.hasPermission("excalibur.use")) {
            s.sendMessage(Component.text("No permission.", NamedTextColor.RED));
            return;
        }
        if (sub.equals("trustlist")) {
            var ids = trust.of(me.getUniqueId());
            if (ids.isEmpty()) {
                me.sendMessage(Component.text("You trust nobody. Use /excalibur trust <player>.", NamedTextColor.GOLD));
                return;
            }
            String names = ids.stream().map(id -> {
                String n = Bukkit.getOfflinePlayer(id).getName();
                return n == null ? id.toString() : n;
            }).sorted(String.CASE_INSENSITIVE_ORDER).collect(java.util.stream.Collectors.joining(", "));
            me.sendMessage(Component.text("Trusted: " + names, NamedTextColor.GOLD));
            return;
        }
        if (a.length < 2) {
            me.sendMessage(Component.text("Usage: /excalibur " + sub + " <player>", NamedTextColor.RED));
            return;
        }
        org.bukkit.OfflinePlayer target = Bukkit.getPlayerExact(a[1]);
        if (target == null) target = Bukkit.getOfflinePlayerIfCached(a[1]);
        if (target == null) {
            me.sendMessage(Component.text("Unknown player (they must have joined this server before).", NamedTextColor.RED));
            return;
        }
        String name = target.getName() == null ? a[1] : target.getName();
        if (target.getUniqueId().equals(me.getUniqueId())) {
            me.sendMessage(Component.text("You always trust yourself.", NamedTextColor.RED));
            return;
        }
        if (sub.equals("trust")) {
            boolean added = trust.add(me.getUniqueId(), target.getUniqueId());
            me.sendMessage(Component.text(added ? name + " is now trusted: Avalon Sanctuary heals them and Divine Judgement spares them."
                    : name + " is already trusted.", NamedTextColor.GOLD));
        } else {
            boolean removed = trust.remove(me.getUniqueId(), target.getUniqueId());
            me.sendMessage(Component.text(removed ? name + " is no longer trusted." : name + " wasn't trusted.", NamedTextColor.GOLD));
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command c, String label, String[] a) {
        if (a.length == 1) {
            List<String> subs = new java.util.ArrayList<>(List.of("trust", "untrust", "trustlist"));
            if (s.hasPermission("excalibur.admin")) subs.addAll(List.of("give", "reload", "summon", "clearstones"));
            return subs;
        }
        if (a.length == 2 && (a[0].equalsIgnoreCase("give") || a[0].equalsIgnoreCase("trust")))
            return Bukkit.getOnlinePlayers().stream().map(Player::getName).toList();
        if (a.length == 2 && a[0].equalsIgnoreCase("untrust") && s instanceof Player me)
            return trust.of(me.getUniqueId()).stream().map(id -> Bukkit.getOfflinePlayer(id).getName())
                    .filter(java.util.Objects::nonNull).toList();
        return List.of();
    }
}
