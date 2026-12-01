package dev.excalibur;

import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

/**
 * The "you got Excalibur" moment. A magic circle blooms under the player, halos rise around them,
 * a pillar of light shines down, and a golden Excalibur rises above their head, spins, then plunges
 * into their chest. Everything is a model - no particles.
 */
public final class CollectAnimation extends BukkitRunnable {
    private static final Set<CollectAnimation> ACTIVE = new HashSet<>();

    private static final int HOVER_AT = 18;     // sword has reached its hover spot
    private static final int PLUNGE_AT = 32;    // sword dives into the player
    private static final int ABSORB_AT = 40;    // sword disappears into the chest
    private static final int END = 54;
    private static final float HOVER_HEIGHT = 2.75f;
    private static final float HOVER_SCALE = 1.5f;

    private final ExcaliburPlugin plugin;
    private final Player player;
    private final World world;
    private final ItemDisplay circle;
    private final ItemDisplay sword;
    private final Location swordStart;
    private final float startScale;
    private ItemDisplay beam;
    private Runnable onAbsorb;
    private final List<Halo> halos = new ArrayList<>();
    private int tick = 0;
    private float spin;

    /**
     * @param existingSword a sword display to take over (the stone pull hands its flying sword over), or null
     *                      to spawn a fresh one at the player's chest
     * @param onAbsorb      runs the moment the sword enters the player (give the item here), or null
     */
    public static void play(ExcaliburPlugin plugin, Player p, ItemDisplay existingSword, Runnable onAbsorb) {
        play(plugin, p, existingSword, onAbsorb, 0f);
    }

    /** @param startSpin the sword's current spin angle, so a taken-over sword keeps turning without a jump */
    public static void play(ExcaliburPlugin plugin, Player p, ItemDisplay existingSword, Runnable onAbsorb, float startSpin) {
        new CollectAnimation(plugin, p, existingSword, onAbsorb, startSpin).runTaskTimer(plugin, 0L, 1L);
    }

    private CollectAnimation(ExcaliburPlugin plugin, Player p, ItemDisplay existingSword, Runnable onAbsorb, float startSpin) {
        this.plugin = plugin;
        this.player = p;
        this.world = p.getWorld();
        this.onAbsorb = onAbsorb;
        this.spin = startSpin;
        Location feet = p.getLocation();

        circle = ModelDisplay.spawn(feet.clone().add(0, 0.03, 0),
                "magic_circle_" + (1 + ThreadLocalRandom.current().nextInt(5)), Display.Billboard.FIXED);

        if (existingSword != null && existingSword.isValid()) {
            sword = existingSword;
            swordStart = existingSword.getLocation().clone();
            startScale = existingSword.getTransformation().getScale().x;
        } else {
            swordStart = feet.clone().add(0, 1.0, 0);
            startScale = 0.25f;
            sword = ModelDisplay.spawn(swordStart, "excalibur", Display.Billboard.FIXED,
                    new Transformation(new Vector3f(), SwordPose.upSpin(0f),
                            new Vector3f(startScale), new Quaternionf()));
        }
        sword.setTeleportDuration(2);
        ACTIVE.add(this);

        world.playSound(feet, Sound.BLOCK_BEACON_ACTIVATE, 1.4f, 1.6f);
        world.playSound(feet, Sound.ITEM_TRIDENT_RETURN, 1.2f, 1.3f);
    }

    @Override
    public void run() {
        try {
            tick++;
            if (!player.isOnline() || player.isDead() || !player.getWorld().equals(world)) {
                finishNow();
                return;
            }
            Location pl = player.getLocation();

            animateCircle(pl);
            animateSword(pl);
            animateBeam(pl);

            if (tick == 6 || tick == 12 || tick == 18) {
                halos.add(new Halo(pl));
                world.playSound(pl, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1.6f, 0.9f + tick * 0.04f);
            }
            if (tick == 10) {
                beam = ModelDisplay.spawn(pl, "beam", Display.Billboard.FIXED);
            }
            if (tick == ABSORB_AT) absorb(pl);

            for (Iterator<Halo> it = halos.iterator(); it.hasNext(); ) {
                if (!it.next().tick(pl)) it.remove();
            }
            if (tick >= END) finishNow();
        } catch (Throwable t) {
            plugin.getLogger().warning("Collect animation error: " + t);
            finishNow();
        }
    }

    // ---------------------------------------------------------------- pieces
    private void animateCircle(Location pl) {
        circle.teleport(pl.clone().add(0, 0.03, 0));
        if (tick >= ABSORB_AT + 2) return;
        float grow = ModelDisplay.easeOutCubic(tick / 10f);
        float s = 3.4f * grow;
        ModelDisplay.set(circle, 0, 0, 0, new Quaternionf().rotateY(tick * 0.09f), s, 1f, s, 2);
    }

    private void animateSword(Location pl) {
        if (tick > ABSORB_AT || !sword.isValid()) return;
        spin += 0.25f + 0.35f * Math.min(1f, tick / 30f);

        Location target;
        float scale;
        if (tick <= HOVER_AT) {
            // rise (or fly in, when taken over from the stone) to the spot above the head
            float t = ModelDisplay.easeOutCubic(tick / (float) HOVER_AT);
            Location hover = pl.clone().add(0, HOVER_HEIGHT, 0);
            target = lerp(swordStart, hover, t);
            scale = startScale + (HOVER_SCALE - startScale) * t;
        } else if (tick < PLUNGE_AT) {
            float bob = (float) Math.sin(tick * 0.45) * 0.08f;
            target = pl.clone().add(0, HOVER_HEIGHT + bob, 0);
            scale = HOVER_SCALE + (float) Math.sin(tick * 0.6) * 0.07f;
        } else {
            float t = ModelDisplay.easeInOut((tick - PLUNGE_AT) / (float) (ABSORB_AT - PLUNGE_AT));
            target = lerp(pl.clone().add(0, HOVER_HEIGHT, 0), pl.clone().add(0, 1.1, 0), t);
            scale = HOVER_SCALE * (1f - 0.93f * t);
        }
        sword.teleport(target);
        ModelDisplay.set(sword, 0, 0, 0, SwordPose.upSpin(spin), scale, scale, scale, 2);
    }

    private void animateBeam(Location pl) {
        if (beam == null) return;
        int age = tick - 10;
        float w;
        if (age < 8) w = 1.2f * (age / 8f);
        else if (tick < PLUNGE_AT) w = 1.2f + (float) Math.sin(age * 1.1) * 0.08f;
        else w = Math.max(0.01f, 1.2f * (1f - (tick - PLUNGE_AT) / 10f));
        if (tick > PLUNGE_AT + 10) {
            ModelDisplay.remove(beam);
            beam = null;
            return;
        }
        beam.teleport(pl);
        ModelDisplay.set(beam, 0, 12f, 0, new Quaternionf().rotateY(age * 0.4f), w, 24f, w, 2);
    }

    private void absorb(Location pl) {
        world.playSound(pl, Sound.ENTITY_PLAYER_LEVELUP, 1.3f, 1.2f);
        world.playSound(pl, Sound.ITEM_ARMOR_EQUIP_NETHERITE, 1.5f, 0.9f);
        world.playSound(pl, Sound.BLOCK_AMETHYST_BLOCK_RESONATE, 1.6f, 1.1f);
        halos.add(new Halo(pl));
        ModelDisplay.remove(sword);
        ModelDisplay.set(circle, 0, 0, 0, new Quaternionf().rotateY(tick * 0.09f), 0.01f, 1f, 0.01f, 10);
        runAbsorb();
    }

    private void runAbsorb() {
        Runnable r = onAbsorb;
        onAbsorb = null;
        if (r != null) r.run();
    }

    // ---------------------------------------------------------------- end
    private void finishNow() {
        if (!isCancelled()) cancel();
        ACTIVE.remove(this);
        runAbsorb(); // never lose the item if the animation is cut short
        ModelDisplay.remove(circle);
        ModelDisplay.remove(sword);
        ModelDisplay.remove(beam);
        halos.forEach(h -> ModelDisplay.remove(h.display));
        halos.clear();
    }

    /** Plugin disable: flush every running animation so pending items are handed over. */
    static void abortAll() {
        for (CollectAnimation a : new ArrayList<>(ACTIVE)) a.finishNow();
    }

    private static Location lerp(Location a, Location b, float t) {
        return new Location(a.getWorld(),
                a.getX() + (b.getX() - a.getX()) * t,
                a.getY() + (b.getY() - a.getY()) * t,
                a.getZ() + (b.getZ() - a.getZ()) * t);
    }

    /** A halo that follows the player, spinning up from their feet to above their head while shrinking. */
    private static final class Halo {
        private static final int LIFE = 24;
        private final ItemDisplay display;
        private int age = 0;

        Halo(Location pl) {
            display = ModelDisplay.spawn(pl.clone().add(0, 0.05, 0), "halo", Display.Billboard.FIXED);
        }

        boolean tick(Location pl) {
            age++;
            float t = age / (float) LIFE;
            if (t >= 1f) {
                ModelDisplay.remove(display);
                return false;
            }
            float rise = 2.6f * ModelDisplay.easeOutCubic(t);
            float s = 3.2f * (1f - 0.7f * t) * Math.min(1f, age / 3f);
            display.teleport(pl.clone().add(0, 0.05 + rise, 0));
            ModelDisplay.set(display, 0, 0, 0, new Quaternionf().rotateY(age * 0.22f), s, 1f, s, 2);
            return true;
        }
    }
}
