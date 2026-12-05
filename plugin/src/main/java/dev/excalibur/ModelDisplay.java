package dev.excalibur;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tiny helper around ItemDisplay entities that render the custom models
 * from an externally installed resource pack (excalibur:magic_circle_1..5, :halo, :beam, :excalibur).
 * No particles anywhere - everything is a real model.
 */
public final class ModelDisplay {
    private static final Set<ItemDisplay> LIVE = ConcurrentHashMap.newKeySet();

    private ModelDisplay() {}

    public static ItemDisplay spawn(Location loc, String model, Display.Billboard billboard) {
        return spawn(loc, model, billboard,
                new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(0.001f), new Quaternionf()));
    }

    /** Spawn with an exact starting transform so nothing animates in from a default pose. */
    public static ItemDisplay spawn(Location loc, String model, Display.Billboard billboard, Transformation initial) {
        return create(loc, model, billboard, initial, false);
    }

    /** Same as spawn, but the entity is saved with the world and is NOT removed on plugin disable (the sword stone). */
    public static ItemDisplay spawnPersistent(Location loc, String model, Display.Billboard billboard, Transformation initial) {
        return create(loc, model, billboard, initial, true);
    }

    private static ItemDisplay create(Location loc, String model, Display.Billboard billboard,
                                      Transformation initial, boolean persistent) {
        ItemStack stack = new ItemStack(Material.PAPER);
        ItemMeta meta = stack.getItemMeta();
        meta.setItemModel(NamespacedKey.fromString("excalibur:" + model));
        stack.setItemMeta(meta);

        ItemDisplay d = loc.getWorld().spawn(loc, ItemDisplay.class, e -> {
            e.setItemStack(stack);
            e.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            e.setBillboard(billboard);
            e.setBrightness(new Display.Brightness(15, 15)); // always fully lit, glows in the dark
            e.setViewRange(4.0f);                            // visible from far away
            e.setShadowRadius(0f);
            e.setPersistent(persistent);
            e.setTeleportDuration(1);
            e.setInterpolationDelay(0);
            e.setInterpolationDuration(0);
            e.setTransformation(initial);
        });
        if (!persistent) LIVE.add(d);
        return d;
    }

    /** Smoothly animate a display to a new transform over {@code ticks} ticks. */
    public static void set(ItemDisplay d, float tx, float ty, float tz, Quaternionf rot,
                           float sx, float sy, float sz, int ticks) {
        if (d == null || !d.isValid()) return;
        d.setInterpolationDuration(ticks);
        d.setInterpolationDelay(0);
        d.setTransformation(new Transformation(new Vector3f(tx, ty, tz), rot, new Vector3f(sx, sy, sz), new Quaternionf()));
    }

    /** Smoothly animate any display (e.g. a block display) to a ready-made transformation. */
    public static void setTransform(Display d, Transformation t, int ticks) {
        if (d == null || !d.isValid()) return;
        d.setInterpolationDuration(ticks);
        d.setInterpolationDelay(0);
        d.setTransformation(t);
    }

    /** Swap the model an existing display shows (used to play frame animations). */
    public static void setModel(ItemDisplay d, String model) {
        if (d == null || !d.isValid()) return;
        ItemStack stack = new ItemStack(Material.PAPER);
        ItemMeta meta = stack.getItemMeta();
        meta.setItemModel(NamespacedKey.fromString("excalibur:" + model));
        stack.setItemMeta(meta);
        d.setItemStack(stack);
    }

    public static void remove(ItemDisplay d) {
        if (d == null) return;
        LIVE.remove(d);
        if (d.isValid()) d.remove();
    }

    public static void removeAll() {
        for (ItemDisplay d : new ArrayList<>(LIVE)) {
            if (d.isValid()) d.remove();
        }
        LIVE.clear();
    }

    public static float easeInOut(float t) {
        t = Math.max(0f, Math.min(1f, t));
        return t * t * (3f - 2f * t);
    }

    public static float easeOutCubic(float t) {
        t = Math.max(0f, Math.min(1f, t));
        float u = 1f - t;
        return 1f - u * u * u;
    }
}
