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
    private static final int FRAMES = 10;                 // slash_0 .. slash_9 (ported Godot "Procedural Cyclic Slash")
    private static final float FRONT_OFFSET = (float) Math.PI;   // item displays render flipped 180 degrees around Y; set to 0f if the crescent flies backwards
    private static final float ARC_FORWARD = 0.34f;        // arc sits this fraction of the quad width ahead of its centre

    private final ExcaliburPlugin plugin;
    private final Player caster;
    private final World world;
    private final Vector dir;
    private final Location pos;
    private final ItemDisplay display;
    private final double speed, range, damage;
    private final float size;
    private final float fx, fz;       // flattened (horizontal) travel direction
    private final float yaw;          // rotation that turns the crescent to face forward
    private int frame = 0;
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
        this.pos.setYaw(0);     // entity stays unrotated so the transform below is in world axes
        this.pos.setPitch(0);

        // the crescent now lies FLAT (turned 90 degrees down); its arc points toward the flattened travel direction
        double flat = Math.sqrt(dir.getX() * dir.getX() + dir.getZ() * dir.getZ());
        this.fx = flat < 1e-4 ? 0f : (float) (dir.getX() / flat);
        this.fz = flat < 1e-4 ? 1f : (float) (dir.getZ() / flat);
        // texture top ends up on local +Z after the display flip; rotateY(t) sends (0,0,1) to (sin t, 0, cos t)
        this.yaw = (float) Math.atan2(-fx, -fz) + FRONT_OFFSET;

        display = ModelDisplay.spawn(pos, "slash_0", Display.Billboard.FIXED);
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
            float s = size * 2.4f * grow * shrink;          // quad width; the arc fills ~60% of it

            // play the shader frames across the flight
            int total = Math.max(1, (int) Math.ceil(range / speed));
            int f = Math.min(FRAMES - 1, age * FRAMES / total);
            if (f != frame) {
                frame = f;
                ModelDisplay.setModel(display, "slash_" + frame);
            }

            // shift the quad back so the arc (not the ring centre) sits on the projectile position
            ModelDisplay.set(display, -fx * s * ARC_FORWARD, 0, -fz * s * ARC_FORWARD,
                    new Quaternionf().rotateY(yaw), s, 1f, s, 1);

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
