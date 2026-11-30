package dev.excalibur;

import org.bukkit.Location;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.joml.Quaternionf;

/** A halo model that spins, rises and shrinks, then removes itself. */
final class Ring {
    private final ItemDisplay display;
    private final float baseScale;
    private final int life;
    private final float rise;
    private int age = 0;

    Ring(Location loc, float baseScale, int life, float rise) {
        this.display = ModelDisplay.spawn(loc, "halo", Display.Billboard.FIXED);
        this.baseScale = baseScale;
        this.life = life;
        this.rise = rise;
    }

    /** @return false once the ring is finished (and removed). */
    boolean tick() {
        age++;
        float t = age / (float) life;
        if (t >= 1f) {
            ModelDisplay.remove(display);
            return false;
        }
        float pop = Math.min(1f, age / 4f);
        float s = baseScale * (1f - 0.65f * t) * pop;
        ModelDisplay.set(display, 0, rise * t, 0, new Quaternionf().rotateY(age * 0.18f), s, 1f, s, 2);
        return true;
    }

    void kill() { ModelDisplay.remove(display); }
}
