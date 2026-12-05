package dev.excalibur;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.command.BlockCommandSender;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.UUID;

/**
 * The stone with Excalibur stuck in it: a small boulder built from block displays, the sword (a model),
 * and an invisible Interaction entity that catches the right click.
 * Every part is persistent, so the stone survives restarts, and every part carries the stone's id.
 */
public final class SwordStone {
    /** Sword size and how far the blade is buried. */
    static final float SWORD_SCALE = 2.2f;
    static final float TOP = 1.15f;        // height of the boulder's top face
    static final float DEPTH = 0.8f;       // how far the tip sinks into the stone (deep, so partial pulls stay buried)

    private static NamespacedKey STONE_KEY, SWORD_KEY, PROGRESS_KEY;

    private SwordStone() {}

    static void init(ExcaliburPlugin plugin) {
        STONE_KEY = new NamespacedKey(plugin, "stone_id");
        SWORD_KEY = new NamespacedKey(plugin, "stone_sword");
        PROGRESS_KEY = new NamespacedKey(plugin, "stone_progress");
    }

    // ------------------------------------------------------------------ queries
    static String idOf(Entity e) {
        return e.getPersistentDataContainer().get(STONE_KEY, PersistentDataType.STRING);
    }

    static boolean isStone(Entity e) { return idOf(e) != null; }

    /** How many successful pulls this stone has had so far (kept on the stone, so it survives restarts). */
    static int progressOf(Interaction in) {
        Integer v = in.getPersistentDataContainer().get(PROGRESS_KEY, PersistentDataType.INTEGER);
        return v == null ? 0 : v;
    }

    static void setProgress(Interaction in, int v) {
        in.getPersistentDataContainer().set(PROGRESS_KEY, PersistentDataType.INTEGER, v);
    }

    static ItemDisplay swordOf(Interaction in) {
        String u = in.getPersistentDataContainer().get(SWORD_KEY, PersistentDataType.STRING);
        if (u == null) return null;
        try {
            return Bukkit.getEntity(UUID.fromString(u)) instanceof ItemDisplay d ? d : null;
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    /** Location the sword entity sits at while stuck (its blade tip is exactly here). */
    static Location stuckTip(Location base) {
        return base.clone().add(0, TOP - DEPTH, 0);
    }

    static Transformation stuckTransform() {
        return new Transformation(
                new Vector3f(-SwordPose.tipSide(SWORD_SCALE), SwordPose.tipBelowCenter(SWORD_SCALE), 0f),
                new Quaternionf().rotateZ(SwordPose.DOWN_ROT),
                new Vector3f(SWORD_SCALE), new Quaternionf());
    }

    // ------------------------------------------------------------------ spawn
    /** Builds a stone with the sword in it standing on {@code base} (the ground point under its centre). */
    public static void spawn(Location base) {
        World w = base.getWorld();
        String id = UUID.randomUUID().toString();

        // boulder: stacked, slightly twisted slabs
        piece(base, id, Material.STONE,              0f,    0.175f,  0f,    1.80f, 0.35f, 1.70f,  10f);
        piece(base, id, Material.COBBLESTONE,        0.05f, 0.575f,  0f,    1.45f, 0.45f, 1.35f,  35f);
        piece(base, id, Material.ANDESITE,          -0.05f, 0.975f,  0.03f, 1.05f, 0.35f, 1.00f, -20f);
        piece(base, id, Material.MOSSY_COBBLESTONE,  0.75f, 0.25f,   0.45f, 0.50f, 0.50f, 0.50f,  20f);
        piece(base, id, Material.MOSSY_COBBLESTONE, -0.70f, 0.20f,  -0.50f, 0.45f, 0.40f, 0.45f,  55f);
        piece(base, id, Material.STONE,              0.55f, 0.15f,  -0.75f, 0.40f, 0.30f, 0.40f, -30f);
        piece(base, id, Material.COBBLESTONE,       -0.85f, 0.12f,   0.55f, 0.35f, 0.24f, 0.35f,  15f);

        ItemDisplay sword = ModelDisplay.spawnPersistent(stuckTip(base), "excalibur",
                Display.Billboard.VERTICAL, stuckTransform());
        sword.setTeleportDuration(3);
        tag(sword, id);

        Interaction in = w.spawn(base, Interaction.class, e -> {
            e.setInteractionWidth(1.9f);
            e.setInteractionHeight(3.0f);
            e.setResponsive(true);
            e.setPersistent(true);
            e.getPersistentDataContainer().set(STONE_KEY, PersistentDataType.STRING, id);
            e.getPersistentDataContainer().set(SWORD_KEY, PersistentDataType.STRING, sword.getUniqueId().toString());
        });
        in.setPersistent(true);

        w.playSound(base, Sound.BLOCK_BEACON_ACTIVATE, 1.5f, 1.4f);
        w.playSound(base, Sound.BLOCK_STONE_PLACE, 1.5f, 0.7f);
        w.playSound(base, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1.5f, 1.0f);
    }

    private static void piece(Location base, String id, Material m, float cx, float cy, float cz,
                              float sx, float sy, float sz, float yawDeg) {
        Quaternionf q = new Quaternionf().rotateY((float) Math.toRadians(yawDeg));
        // a block display scales/rotates around its corner, so shift it so the CENTRE lands on (cx,cy,cz)
        Vector3f half = q.transform(new Vector3f(sx / 2f, sy / 2f, sz / 2f));
        Transformation t = new Transformation(new Vector3f(cx - half.x, cy - half.y, cz - half.z),
                q, new Vector3f(sx, sy, sz), new Quaternionf());
        BlockDisplay d = base.getWorld().spawn(base, BlockDisplay.class, e -> {
            e.setBlock(m.createBlockData());
            e.setTransformation(t);
            e.setPersistent(true);
            e.setTeleportDuration(0);
            e.setInterpolationDelay(0);
            e.setInterpolationDuration(0);
            e.setViewRange(2.0f);
        });
        tag(d, id);
    }

    private static void tag(Entity e, String id) {
        e.getPersistentDataContainer().set(STONE_KEY, PersistentDataType.STRING, id);
    }

    /** Removes every stone (and leftover stone part) in all loaded chunks. Returns how many parts were removed. */
    public static int clearAll() {
        int n = 0;
        for (World w : Bukkit.getWorlds()) {
            for (Entity e : w.getEntities()) {
                if (isStone(e)) { e.remove(); n++; }
            }
        }
        return n;
    }

    // ------------------------------------------------------------------ command support
    /**
     * Shared by "/excalibur summon" and the "/summon excalibur" intercept.
     * @param coords optional x y z (each may be absolute or ~relative); may be empty
     */
    public static void summonFor(CommandSender s, String[] coords) {
        Location loc;
        try {
            loc = resolve(s, coords);
        } catch (IllegalArgumentException ex) {
            s.sendMessage(Component.text(ex.getMessage(), NamedTextColor.RED));
            return;
        }
        if (loc == null) {
            s.sendMessage(Component.text("Usage: /summon excalibur [x y z]", NamedTextColor.RED));
            return;
        }
        spawn(loc);
        s.sendMessage(Component.text("The sword in the stone has appeared.", NamedTextColor.GOLD));
    }

    private static Location resolve(CommandSender s, String[] a) {
        Location origin = null;
        if (s instanceof Player p) origin = p.getLocation();
        else if (s instanceof BlockCommandSender b) origin = b.getBlock().getLocation().add(0.5, 0, 0.5);

        if (a.length >= 3) {
            World w = origin != null ? origin.getWorld() : Bukkit.getWorlds().get(0);
            double ox = origin != null ? origin.getX() : 0, oy = origin != null ? origin.getY() : 0,
                    oz = origin != null ? origin.getZ() : 0;
            return new Location(w, coord(a[0], ox), coord(a[1], oy), coord(a[2], oz));
        }
        if (a.length != 0) throw new IllegalArgumentException("Usage: /summon excalibur [x y z]");

        if (s instanceof Player p) {
            // a few blocks in front of the player, dropped down onto the floor
            Vector dir = p.getLocation().getDirection().setY(0);
            if (dir.lengthSquared() < 1.0E-4) dir = new Vector(0, 0, 1);
            Location spot = p.getLocation().add(dir.normalize().multiply(2.6));
            RayTraceResult r = p.getWorld().rayTraceBlocks(spot.clone().add(0, 2, 0), new Vector(0, -1, 0), 8,
                    FluidCollisionMode.NEVER, true);
            if (r != null) {
                Location hit = r.getHitPosition().toLocation(p.getWorld());
                hit.setYaw(0f);
                return hit;
            }
            return spot;
        }
        if (s instanceof BlockCommandSender b) {
            Block blk = b.getBlock();
            return blk.getLocation().add(0.5, 1, 0.5);
        }
        return null; // console needs coordinates
    }

    private static double coord(String s, double origin) {
        try {
            if (s.startsWith("~")) return origin + (s.length() == 1 ? 0 : Double.parseDouble(s.substring(1)));
            return Double.parseDouble(s);
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("Invalid coordinate: " + s);
        }
    }
}
