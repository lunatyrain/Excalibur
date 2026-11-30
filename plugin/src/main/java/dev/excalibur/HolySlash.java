package dev.excalibur;

import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.*;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/** A crescent wave (a real model) that flies forward and cuts through enemies. */
public final class HolySlash extends BukkitRunnable {
    private static boolean flip = false;

    private final ExcaliburPlugin plugin;
    private final Player caster;
    private final World world;
    private final Vector dir;
    private final Location pos;
    private final ItemDisplay display;
    private final double speed, range, damage;
    private final float size, roll;
    private final boolean hitPlayers;
    private final Set<UUID> hit = new HashSet<>();
    private double traveled = 0;
    private int age = 0;

    public static void cast(ExcaliburPlugin plugin, Player p) {
        new HolySlash(plugin, p).runTaskTimer(plugin, 0L, 1L);
    }

    private HolySlash(ExcaliburPlugin plugin, Player caster) {
        this.plugin = plugin;
        this.caster = caster;
        this.world = caster.getWorld();
        FileConfiguration c = plugin.getConfig();
        this.speed = c.getDouble("holy-slash.speed", 1.0);
        this.range = c.getDouble("holy-slash.range", 20);
        this.damage = c.getDouble("holy-slash.damage", 9.0);
        this.size = (float) c.getDouble("holy-slash.size", 5.0);
        this.hitPlayers = c.getBoolean("holy-slash.hit-players", true);

        Location eye = caster.getEyeLocation();
        this.dir = eye.getDirection().normalize();
        this.pos = eye.clone().add(dir.clone().multiply(1.8)).add(0, -0.4, 0);
        this.pos.setYaw(eye.getYaw());
        this.pos.setPitch(eye.getPitch());

        flip = !flip;
        this.roll = (float) Math.toRadians(flip ? 28 : -28);   // alternate diagonal sweeps

        display = ModelDisplay.spawn(pos, "slash", Display.Billboard.FIXED);
        world.playSound(pos, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1.5f, 0.7f);
        world.playSound(pos, Sound.ITEM_TRIDENT_RIPTIDE_1, 0.8f, 1.6f);
    }

    @Override
    public void run() {
        try {
            age++;
            pos.add(dir.clone().multiply(speed));
            traveled += speed;

            if (!pos.getBlock().isPassable() || traveled > range) {
                world.playSound(pos, Sound.BLOCK_AMETHYST_BLOCK_BREAK, 1.5f, 1.2f);
                finish();
                return;
            }
            display.teleport(pos);

            // pop in, hold, shrink near the end of the range
            float grow = Math.min(1f, 0.35f + age / 4f);
            float left = (float) ((range - traveled) / 4.0);
            float shrink = Math.max(0.05f, Math.min(1f, left));
            float s = size * grow * shrink;
            ModelDisplay.set(display, 0, 0, 0, new Quaternionf().rotateZ(roll), s, s, s, 1);

            double reach = Math.max(1.5, size * 0.5);
            for (Entity e : world.getNearbyEntities(pos, reach, reach, reach)) {
                if (!(e instanceof LivingEntity le) || le.equals(caster) || e instanceof ArmorStand) continue;
                if (e instanceof Player && !hitPlayers) continue;
                if (!hit.add(le.getUniqueId())) continue;
                double d = DivineJudgement.isUndead(le) ? damage * 1.5 : damage;
                le.damage(d, caster);
                le.setVelocity(le.getVelocity().add(dir.clone().multiply(0.7).setY(0.3)));
                world.playSound(le.getLocation(), Sound.ENTITY_PLAYER_ATTACK_CRIT, 1.2f, 1.1f);
            }
        } catch (Throwable t) {
            plugin.getLogger().warning("Holy Slash error: " + t);
            finish();
        }
    }

    private void finish() {
        if (!isCancelled()) cancel();
        ModelDisplay.remove(display);
    }
}
