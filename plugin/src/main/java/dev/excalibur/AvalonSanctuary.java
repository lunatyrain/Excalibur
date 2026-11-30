package dev.excalibur;

import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.*;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/** A sacred circle that follows the caster: heals allies, burns the undead. */
public final class AvalonSanctuary extends BukkitRunnable {
    private final ExcaliburPlugin plugin;
    private final Player caster;
    private final World world;
    private final float radius;
    private final int duration;
    private final double heal, undeadDmg;
    private final ItemDisplay circle, runes;
    private final List<Ring> rings = new ArrayList<>();
    private int tick = 0;

    public static void cast(ExcaliburPlugin plugin, Player p) {
        new AvalonSanctuary(plugin, p).runTaskTimer(plugin, 0L, 1L);
    }

    private AvalonSanctuary(ExcaliburPlugin plugin, Player caster) {
        this.plugin = plugin;
        this.caster = caster;
        this.world = caster.getWorld();
        FileConfiguration c = plugin.getConfig();
        this.radius = (float) c.getDouble("avalon-sanctuary.radius", 6.0);
        this.duration = (int) (c.getDouble("avalon-sanctuary.duration", 8) * 20);
        this.heal = c.getDouble("avalon-sanctuary.heal-per-second", 2.0);
        this.undeadDmg = c.getDouble("avalon-sanctuary.undead-damage-per-second", 4.0);

        Location feet = feet();
        circle = ModelDisplay.spawn(feet, "magic_circle", Display.Billboard.FIXED);
        runes = ModelDisplay.spawn(feet.clone().add(0, 0.03, 0), "halo", Display.Billboard.FIXED);
        world.playSound(feet, Sound.BLOCK_BEACON_POWER_SELECT, 2.0f, 1.2f);
        world.playSound(feet, Sound.BLOCK_AMETHYST_CLUSTER_BREAK, 2.0f, 0.6f);
    }

    private Location feet() {
        Location l = caster.getLocation();
        l.setY(l.getY() + 0.05);
        l.setPitch(0);
        l.setYaw(0);
        return l;
    }

    @Override
    public void run() {
        try {
            tick++;
            if (!caster.isOnline() || caster.isDead() || !caster.getWorld().equals(world) || tick > duration) {
                finish();
                return;
            }
            Location feet = feet();
            circle.teleport(feet);
            runes.teleport(feet.clone().add(0, 0.03, 0));

            float open = ModelDisplay.easeOutCubic(tick / 10f);
            float close = Math.min(1f, (duration - tick) / 10f);
            float s = radius * 2.4f * open * close;
            ModelDisplay.set(circle, 0, 0, 0, new Quaternionf().rotateY(tick * 0.05f), s, 1f, s, 2);
            float s2 = s * 0.78f;
            ModelDisplay.set(runes, 0, 0, 0, new Quaternionf().rotateY(-tick * 0.09f), s2, 1f, s2, 2);

            if (tick % 25 == 5) rings.add(new Ring(feet.clone().add(0, 0.05, 0), radius * 1.6f, 30, 5f));
            for (Iterator<Ring> it = rings.iterator(); it.hasNext(); ) {
                Ring r = it.next();
                if (!r.tick()) it.remove();
            }

            if (tick % 20 == 0) pulse();
        } catch (Throwable t) {
            plugin.getLogger().warning("Avalon Sanctuary error: " + t);
            finish();
        }
    }

    private void pulse() {
        Location c = caster.getLocation();
        double r2 = (double) radius * radius;
        for (Entity e : world.getNearbyEntities(c, radius, 3, radius)) {
            if (!(e instanceof LivingEntity le) || e instanceof ArmorStand) continue;
            if (le.getLocation().distanceSquared(c) > r2 + 4) continue;

            if (le instanceof Player p) {
                AttributeInstance max = p.getAttribute(Attribute.MAX_HEALTH);
                double cap = max == null ? 20 : max.getValue();
                p.setHealth(Math.min(cap, p.getHealth() + heal));
                p.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, 50, 0, true, false));
            } else if (DivineJudgement.isUndead(le)) {
                le.damage(undeadDmg, caster);
            }
        }
        world.playSound(c, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1.2f, 1.5f);
    }

    private void finish() {
        if (!isCancelled()) cancel();
        ModelDisplay.remove(circle);
        ModelDisplay.remove(runes);
        rings.forEach(Ring::kill);
    }
}
