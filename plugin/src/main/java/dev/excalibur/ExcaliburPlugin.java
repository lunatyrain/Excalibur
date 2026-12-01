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
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class ExcaliburPlugin extends JavaPlugin implements Listener, TabExecutor {
    private static final UUID PACK_ID = UUID.fromString("e8c4ab12-7d6f-4a3e-9b1c-0a1e5ca11b00");
    private final Cooldowns cooldowns = new Cooldowns();

    public Cooldowns cooldowns() { return cooldowns; }

    @Override
    public void onEnable() {
        saveDefaultConfig();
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

    // ------------------------------------------------------------ resource pack
    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        String url = getConfig().getString("resource-pack.url", "");
        if (url == null || url.isBlank()) return;
        String sha = getConfig().getString("resource-pack.sha1", "");
        byte[] hash = null;
        if (sha != null && sha.length() == 40) {
            try { hash = HexFormat.of().parseHex(sha); } catch (IllegalArgumentException ignored) {}
        }
        e.getPlayer().setResourcePack(PACK_ID, url, hash,
                Component.text("Excalibur needs its custom models."),
                getConfig().getBoolean("resource-pack.force", true));
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) { cooldowns.clear(e.getPlayer()); }

    // ------------------------------------------------------------ command
    @Override
    public boolean onCommand(CommandSender s, Command c, String label, String[] a) {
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

    @Override
    public List<String> onTabComplete(CommandSender s, Command c, String label, String[] a) {
        if (a.length == 1) return List.of("give", "reload", "summon", "clearstones");
        if (a.length == 2 && a[0].equalsIgnoreCase("give"))
            return Bukkit.getOnlinePlayers().stream().map(Player::getName).toList();
        return List.of();
    }
}
