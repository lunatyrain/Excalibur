package dev.excalibur;

import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.*;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Divine Judgement.
 * A magic circle blooms on the ground, halos rise, a giant Excalibur (a real model)
 * drops from the sky and stabs into the circle, and a pillar of light erupts.
 */
public final class DivineJudgement extends BukkitRunnable {
    private static final int SWORD_SPAWN = 12;   // tick the sword appears high in the sky
    private static final int DROP_START = 17;    // tick it starts falling
    private static final int IMPACT = 28;        // tick the sword lands
    private static final int BEAM_LIFE = 22;
    private static final int FADE = 52;
    private static final int END = 62;

    private static final float SWORD_SCALE = 8f;
    private static final float SWORD_DROP = 40f;
    private static final float BEAM_HEIGHT = 48f;
    // Item displays render the model flipped 180 degrees around Y, so the sprite (blade 44 degrees up-right
    // in the texture) is MIRRORED in the transform's frame: blade at 136 degrees, tip at (-TIP_X, +TIP_Y).
    // Rotating +133.958 degrees (not -) turns that blade straight down.
    private static final float TIP_X = -0.421875f, TIP_Y = 0.453125f;
    private static final float DOWN_ROT = (float) Math.toRadians(133.958);

    private final ExcaliburPlugin plugin;
    private final Player caster;
    private final World world;
    private final Location ground;
    private final float radius;
    private final double damage;
    private final boolean hitPlayers;

    private final ItemDisplay circle;
    private final ItemDisplay runes;
    private final ItemDisplay[] swords = new ItemDisplay[1];
    private ItemDisplay beam;
    private final List<Ring> rings = new ArrayList<>();
    private int tick = 0;

    public static boolean cast(ExcaliburPlugin plugin, Player p) {
        FileConfiguration cfg = plugin.getConfig();
        double range = cfg.getDouble("divine-judgement.range", 32);
        Location eye = p.getEyeLocation();
        World w = p.getWorld();

        RayTraceResult r = w.rayTrace(eye, eye.getDirection(), range, FluidCollisionMode.NEVER, true, 0.5,
                e -> e instanceof LivingEntity && !e.equals(p));
        Location point = (r != null)
                ? r.getHitPosition().toLocation(w)
                : eye.clone().add(eye.getDirection().multiply(range));

        // drop the point down onto the floor
        RayTraceResult down = w.rayTraceBlocks(point.clone().add(0, 1.5, 0), new Vector(0, -1, 0), 64,
                FluidCollisionMode.NEVER, true);
        if (down == null) return false;
        Location ground = down.getHitPosition().toLocation(w).add(0, 0.04, 0);

        new DivineJudgement(plugin, p, ground).runTaskTimer(plugin, 0L, 1L);
        return true;
    }

    private DivineJudgement(ExcaliburPlugin plugin, Player caster, Location ground) {
        this.plugin = plugin;
        this.caster = caster;
        this.world = ground.getWorld();
        this.ground = ground;
        FileConfiguration cfg = plugin.getConfig();
        this.radius = (float) cfg.getDouble("divine-judgement.radius", 4.5);
        this.damage = cfg.getDouble("divine-judgement.damage", 40.0);
        this.hitPlayers = cfg.getBoolean("divine-judgement.hit-players", true);

        circle = ModelDisplay.spawn(ground, "magic_circle_" + (1 + java.util.concurrent.ThreadLocalRandom.current().nextInt(5)),
                Display.Billboard.FIXED);
        runes = ModelDisplay.spawn(ground.clone().add(0, 0.03, 0), "halo", Display.Billboard.FIXED);
        world.playSound(ground, Sound.BLOCK_BEACON_ACTIVATE, 2.0f, 1.3f);
    }

    @Override
    public void run() {
        try {
            tick++;
            animateCircle();
            tickRings();

            if (tick == 8 || tick == 13 || tick == 18) {
                rings.add(new Ring(ground.clone().add(0, 0.05, 0), radius * 2.2f, 34, 14f));
                world.playSound(ground, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 2.5f, 0.8f + tick * 0.04f);
            }
            if (tick == SWORD_SPAWN) spawnSword();
            if (tick == DROP_START) dropSword();
            if (tick == IMPACT) impact();
            if (beam != null) animateBeam();
            if (tick == FADE) fadeOut();
            if (tick >= END) finish();
        } catch (Throwable t) {
            plugin.getLogger().warning("Divine Judgement error: " + t);
            finish();
        }
    }

    // ---------------------------------------------------------------- visuals
    private void animateCircle() {
        float grow = ModelDisplay.easeOutCubic(tick / 14f);
        float s = radius * 2.5f * grow;
        if (tick >= FADE) return;
        ModelDisplay.set(circle, 0, 0, 0, new Quaternionf().rotateY(tick * 0.06f), s, 1f, s, 2);
        float s2 = s * 0.8f;
        ModelDisplay.set(runes, 0, 0, 0, new Quaternionf().rotateY(-tick * 0.10f), s2, 1f, s2, 2);
    }

    private void tickRings() {
        for (Iterator<Ring> it = rings.iterator(); it.hasNext(); ) {
            if (!it.next().tick()) it.remove();
        }
    }

    /** Translation that puts the (rotated, scaled) blade tip exactly at the entity origin, 0.3 below it. */
    private float[] tipOffset() {
        float c = (float) Math.cos(DOWN_ROT), sn = (float) Math.sin(DOWN_ROT);
        float rx = TIP_X * c - TIP_Y * sn;
        float ry = TIP_X * sn + TIP_Y * c;
        return new float[]{-rx * SWORD_SCALE, -0.3f - ry * SWORD_SCALE};
    }

    private void spawnSword() {
        float[] t = tipOffset();
        // a single sword; the vertical billboard keeps it facing the viewer so it is never edge-on
        for (int i = 0; i < swords.length; i++) {
            Location loc = ground.clone();
            loc.setYaw(i * 90f);
            swords[i] = ModelDisplay.spawn(loc, "excalibur", Display.Billboard.VERTICAL,
                    new org.bukkit.util.Transformation(new org.joml.Vector3f(t[0], t[1] + SWORD_DROP, 0),
                            new Quaternionf().rotateZ(DOWN_ROT),
                            new org.joml.Vector3f(SWORD_SCALE), new Quaternionf()));
        }
        world.playSound(ground, Sound.ITEM_TRIDENT_THUNDER, 3.0f, 0.6f);
    }

    private void dropSword() {
        float[] t = tipOffset();
        for (ItemDisplay sw : swords) {
            ModelDisplay.set(sw, t[0], t[1], 0, new Quaternionf().rotateZ(DOWN_ROT),
                    SWORD_SCALE, SWORD_SCALE, SWORD_SCALE, IMPACT - tick);
        }
    }

    private void impact() {
        // pulse the circle
        float s = radius * 2.5f * 1.18f;
        ModelDisplay.set(circle, 0, 0, 0, new Quaternionf().rotateY(tick * 0.06f), s, 1f, s, 2);

        beam = ModelDisplay.spawn(ground, "beam", Display.Billboard.FIXED);
        ModelDisplay.set(beam, 0, BEAM_HEIGHT / 2f, 0, new Quaternionf(), 0.2f, BEAM_HEIGHT, 0.2f, 0);

        world.playSound(ground, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 4.0f, 1.2f);
        world.playSound(ground, Sound.BLOCK_ANVIL_LAND, 3.0f, 0.5f);
        world.playSound(ground, Sound.ENTITY_GENERIC_EXPLODE, 2.0f, 1.4f);

        double r2 = radius * radius;
        for (Entity e : world.getNearbyEntities(ground, radius, 10, radius)) {
            if (!(e instanceof LivingEntity le) || le.equals(caster) || e instanceof ArmorStand) continue;
            if (e instanceof Player && !hitPlayers) continue;
            if (e instanceof Player tp && plugin.trust().isTrusted(caster.getUniqueId(), tp.getUniqueId())) continue;
            if (e instanceof Tameable pet && pet.getOwnerUniqueId() != null
                    && plugin.trust().isTrusted(caster.getUniqueId(), pet.getOwnerUniqueId())) continue;
            double dx = le.getLocation().getX() - ground.getX();
            double dz = le.getLocation().getZ() - ground.getZ();
            if (dx * dx + dz * dz > r2) continue;

            le.damage(damage, caster);
            Vector away = new Vector(dx, 0, dz);
            if (away.lengthSquared() > 0.001) away.normalize().multiply(0.45);
            le.setVelocity(away.setY(0.9));
        }
    }

    private void animateBeam() {
        int age = tick - IMPACT;
        float w;
        if (age < 3) w = radius * 0.3f + (radius * 1.0f) * (age / 3f);
        else if (age < BEAM_LIFE - 8) w = radius * 1.3f + (float) Math.sin(age * 1.3) * 0.15f;
        else w = Math.max(0.01f, radius * 1.3f * (1f - (age - (BEAM_LIFE - 8)) / 8f));
        if (age > BEAM_LIFE) {
            ModelDisplay.remove(beam);
            beam = null;
            return;
        }
        ModelDisplay.set(beam, 0, BEAM_HEIGHT / 2f, 0, new Quaternionf().rotateY(age * 0.35f),
                w, BEAM_HEIGHT, w, 2);
    }

    private void fadeOut() {
        ModelDisplay.set(circle, 0, 0, 0, new Quaternionf().rotateY(tick * 0.06f), 0.01f, 1f, 0.01f, 8);
        ModelDisplay.set(runes, 0, 0, 0, new Quaternionf().rotateY(-tick * 0.1f), 0.01f, 1f, 0.01f, 8);
        for (ItemDisplay sw : swords) {
            if (sw != null) ModelDisplay.set(sw, 0, -0.3f, 0,
                    new Quaternionf().rotateZ(DOWN_ROT), 0.01f, 0.01f, 0.01f, 8);
        }
    }

    private void finish() {
        if (!isCancelled()) cancel();
        ModelDisplay.remove(circle);
        ModelDisplay.remove(runes);
        for (ItemDisplay sw : swords) ModelDisplay.remove(sw);
        ModelDisplay.remove(beam);
        rings.forEach(Ring::kill);
    }

    /** Kept only because HolySlash still calls it; Divine Judgement itself no longer uses it. */
    static boolean isUndead(LivingEntity e) {
        return e instanceof Zombie || e instanceof AbstractSkeleton || e instanceof Phantom
                || e instanceof Wither || e instanceof SkeletonHorse || e instanceof ZombieHorse
                || e instanceof Zoglin;
    }
}
