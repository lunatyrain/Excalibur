package dev.excalibur;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * The player pulls Excalibur from the stone.
 * <ol>
 *   <li>Four straining tugs: the player's arm swings, the stone rumbles, the sword inches up, a circle blooms.</li>
 *   <li>The final heave: the sword rips free, lightning flashes (visual only), a pillar of light erupts,
 *       the stone cracks apart a little, and the blade hovers above it, spinning.</li>
 *   <li>It flies to the player and is absorbed (the collect animation) - that is when they receive the item.</li>
 * </ol>
 */
public final class StonePull extends BukkitRunnable {
    private static final Map<String, StonePull> BY_STONE = new HashMap<>();
    private static final Map<UUID, StonePull> BY_PLAYER = new HashMap<>();

    // One right-click = one pull. A pull is: wind-up, a tug at TUG_AT, then it either works or not.
    private static final int TUG_AT = 8;        // the tug (arm swing, grinding, the blade moves)
    private static final int FAIL_AT = 16;      // a failed pull gives up here
    private static final int NOTCH_END = 22;    // a successful (non-final) pull ends here
    // the final pull also blooms the magic circle and then rips the sword out
    private static final int CIRCLE_AT = 14, RUNES_AT = 18;
    private static final int RIP = 38;          // sword leaves the stone
    private static final int PULL = 10;         // ticks of pulling straight up out of the stone before it turns over
    private static final int FLIP = 16;         // ticks it takes to turn from blade-down to blade-up
    private static final int REVEAL = RIP + PULL + FLIP; // upright: lightning, pillar of light, title
    private static final int COLLECT = REVEAL + 26;
    private static final float TOTAL_RAISE = 0.6f; // how far the sword has lifted just before it rips free (< stone depth)

    private static final class Piece {
        final BlockDisplay display;
        final Transformation original;
        final Vector3f outward;
        Piece(BlockDisplay d, Location base) {
            display = d;
            original = d.getTransformation();
            // every piece sits at the stone's base, so "outward" is its centre's direction from the stone's middle
            Vector3f half = new Vector3f(original.getScale()).mul(0.5f);
            original.getLeftRotation().transform(half);
            Vector3f c = new Vector3f(original.getTranslation()).add(half);
            outward = new Vector3f(c.x, 0f, c.z);
            if (outward.lengthSquared() > 1.0E-4f) outward.normalize(); else outward.set(0, 0, 0);
        }
    }

    private final ExcaliburPlugin plugin;
    private final Player player;
    private final String stoneId;
    private final Interaction interaction;
    private final ItemDisplay stuckSword;
    private final Location base;
    private final Location stuckTip;
    private final World world;
    private final List<Piece> pieces = new ArrayList<>();

    private ItemDisplay circle, runes, beam, freeSword;
    private final List<Ring> ringList = new ArrayList<>();

    private int tick = 0;
    private final int needed;          // successful pulls required (sword-stone.pulls-needed)
    private final float perPull;       // how far each successful pull lifts the sword
    private int progress;              // successful pulls so far, before this one
    private final boolean finalPull;   // this pull would free the sword if it succeeds
    private final boolean resetOnFail;
    private float spin = 0f;
    private boolean ripped = false;
    private boolean handedOver = false;
    private boolean given = false;
    private final boolean success;     // decided when the pull starts (sword-stone.success-chance)
    private boolean failed = false;
    private int failAt = 0;
    private static final float BEAM_W = 2.2f;

    // ------------------------------------------------------------------ entry points
    public static boolean isLocked(Player p) { return BY_PLAYER.containsKey(p.getUniqueId()); }

    public static void start(ExcaliburPlugin plugin, Player p, Interaction in) {
        String id = SwordStone.idOf(in);
        if (id == null || BY_STONE.containsKey(id) || BY_PLAYER.containsKey(p.getUniqueId())) return;
        ItemDisplay sword = SwordStone.swordOf(in);
        if (sword == null || !sword.isValid()) {
            // the sword is gone; this is just an empty stone now
            in.remove();
            return;
        }
        StonePull pull = new StonePull(plugin, p, id, in, sword);
        BY_STONE.put(id, pull);
        BY_PLAYER.put(p.getUniqueId(), pull);
        pull.runTaskTimer(plugin, 0L, 1L);
    }

    /** Called when a player quits or dies mid-pull. */
    public static void cancelFor(Player p) {
        StonePull pull = BY_PLAYER.get(p.getUniqueId());
        if (pull != null && !pull.ripped) pull.abort();
    }

    /** Plugin disable: put the sword back, or hand it over if it was already torn free. */
    static void abortAll() {
        for (StonePull p : new ArrayList<>(BY_STONE.values())) {
            if (p.ripped) { p.giveSword(); p.cleanup(); } else p.abort();
        }
    }

    private StonePull(ExcaliburPlugin plugin, Player p, String id, Interaction in, ItemDisplay sword) {
        this.plugin = plugin;
        this.player = p;
        this.stoneId = id;
        this.interaction = in;
        this.stuckSword = sword;
        this.base = in.getLocation().clone();
        this.world = base.getWorld();
        this.stuckTip = SwordStone.stuckTip(base);
        this.success = ThreadLocalRandom.current().nextDouble()
                < plugin.getConfig().getDouble("sword-stone.success-chance", 0.5);
        this.needed = Math.max(1, plugin.getConfig().getInt("sword-stone.pulls-needed", 4));
        this.progress = Math.max(0, Math.min(needed - 1, SwordStone.progressOf(in)));
        this.perPull = TOTAL_RAISE / needed;
        this.finalPull = progress + 1 >= needed;
        this.resetOnFail = plugin.getConfig().getBoolean("sword-stone.fail-resets-progress", false);

        for (Entity e : world.getNearbyEntities(base, 3, 3, 3)) {
            if (e instanceof BlockDisplay bd && id.equals(SwordStone.idOf(bd))) pieces.add(new Piece(bd, base));
        }
    }

    // ------------------------------------------------------------------ main loop
    @Override
    public void run() {
        try {
            tick++;
            if (failed) { failPhase(); return; }
            if (!ripped && (!player.isOnline() || player.isDead() || !player.getWorld().equals(world)
                    || player.getLocation().distanceSquared(base) > 144)) {
                abort();
                return;
            }

            if (tick == 1) begin();
            if (!ripped) tugPhase();
            if (tick == FAIL_AT && !success) { fail(); return; }
            if (tick == NOTCH_END && success && !finalPull) { notchDone(); return; }
            if (tick == RIP && success && finalPull) rip();
            if (tick == REVEAL && ripped) reveal();
            if (ripped) risePhase();

            animateCircle();
            for (Iterator<Ring> it = ringList.iterator(); it.hasNext(); ) {
                if (!it.next().tick()) it.remove();
            }
            if (beam != null) animateBeam();

            if (tick == COLLECT && ripped) handOver();
        } catch (Throwable t) {
            plugin.getLogger().warning("Sword stone error: " + t);
            if (ripped) { giveSword(); cleanup(); } else abort();
        }
    }

    private void begin() {
        stuckSword.setTeleportDuration(3);
        // look at the sword
        Location eye = player.getEyeLocation();
        Location look = eye.clone();
        look.setDirection(stuckTip.clone().add(0, 1.4, 0).toVector().subtract(eye.toVector()));
        player.setRotation(look.getYaw(), look.getPitch());
        world.playSound(base, Sound.ITEM_ARMOR_EQUIP_CHAIN, 1.5f, 0.6f);
    }

    // ------------------------------------------------------------------ phase 1: tugging
    private void tugPhase() {
        if (tick == TUG_AT) {
            float step = progress + 1;
            player.swingMainHand();
            world.playSound(base, Sound.BLOCK_GRINDSTONE_USE, 1.6f, 0.55f + 0.12f * step);
            world.playSound(base, Sound.BLOCK_STONE_HIT, 1.5f, 0.6f);
            world.playSound(base, Sound.BLOCK_CHAIN_PLACE, 1.2f, 0.5f + 0.1f * step);
        }
        // only the pull that is about to free the sword gets the big magic build-up
        if (finalPull && success) {
            if (tick == CIRCLE_AT) circle = spawnCircle();
            if (tick == RUNES_AT) runes = ModelDisplay.spawn(base.clone().add(0, 0.05, 0), "halo", Display.Billboard.FIXED);
            if (tick == 16 || tick == 26 || tick == 33) {
                ringList.add(new Ring(base.clone().add(0, 0.05, 0), 6.5f, 30, 6f));
                world.playSound(base, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1.8f, 0.7f + tick * 0.01f);
            }
        }

        float since = tick - TUG_AT;
        float amp = since < 0 ? 0f : Math.max(0f, 1f - since / 10f);

        // sword: a successful tug lifts it one notch; a failed tug only budges it, then it settles back
        float raise = raise(progress);
        if (since >= 0) {
            if (success) raise += perPull * ModelDisplay.easeOutCubic(since / 4f);
            else raise += 0.07f * (float) Math.sin(Math.min(1f, since / 6f) * Math.PI);
        }
        stuckSword.teleport(stuckTip.clone().add(0, raise, 0));
        float wob = (float) Math.sin(tick * 2.3) * 0.07f * amp;
        Transformation st = SwordStone.stuckTransform();
        ModelDisplay.set(stuckSword, st.getTranslation().x, st.getTranslation().y, st.getTranslation().z,
                new Quaternionf().rotateZ(SwordPose.DOWN_ROT + wob),
                SwordStone.SWORD_SCALE, SwordStone.SWORD_SCALE, SwordStone.SWORD_SCALE, 2);

        shakeStone(amp);
    }

    /** Height the sword has been lifted after this many successful pulls. */
    private float raise(int pulls) { return pulls * perPull; }

    /** A successful pull that does not free the sword yet: the sword stays one notch higher. */
    private void notchDone() {
        progress++;
        SwordStone.setProgress(interaction, progress);
        BY_PLAYER.remove(player.getUniqueId(), this);
        world.playSound(base, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1.8f, 0.8f + 0.15f * progress);
        world.playSound(base, Sound.BLOCK_ANVIL_PLACE, 0.6f, 0.5f);
        if (player.isOnline()) {
            player.sendActionBar(Component.text("The blade shifts... " + progress + "/" + needed,
                    TextColor.color(0xFFD866)));
        }
        restoreStatic();
        cleanup();
    }

    /** Put the sword and the stone at rest, with the sword at the height of the current progress. */
    private void restoreStatic() {
        if (stuckSword.isValid()) {
            stuckSword.teleport(stuckTip.clone().add(0, raise(progress), 0));
            stuckSword.setInterpolationDuration(0);
            stuckSword.setTransformation(SwordStone.stuckTransform());
        }
        for (Piece p : pieces) {
            if (p.display.isValid()) {
                p.display.setInterpolationDuration(0);
                p.display.setTransformation(p.original);
            }
        }
    }

    /** The stone shudders (amp 0..1). */
    private void shakeStone(float amp) {
        int idx = 0;
        for (Piece p : pieces) {
            float dx = (float) Math.sin(tick * 2.9 + idx) * 0.035f * amp;
            float dz = (float) Math.cos(tick * 3.3 + idx * 1.7) * 0.035f * amp;
            Vector3f t = new Vector3f(p.original.getTranslation()).add(dx, 0, dz);
            ModelDisplay.setTransform(p.display, new Transformation(t, p.original.getLeftRotation(),
                    p.original.getScale(), p.original.getRightRotation()), 2);
            idx++;
        }
    }

    // ------------------------------------------------------------------ a failed pull
    /** The blade will not come free: it slips back down into the stone and the player may try again. */
    private void fail() {
        failed = true;
        failAt = tick;
        BY_PLAYER.remove(player.getUniqueId(), this); // the player is free to move (and click again) right away

        if (resetOnFail && progress > 0) {
            progress = 0;
            SwordStone.setProgress(interaction, 0);
        }
        stuckSword.setTeleportDuration(3);
        stuckSword.teleport(stuckTip.clone().add(0, raise(progress), 0));

        world.playSound(base, Sound.BLOCK_ANVIL_LAND, 1.0f, 1.6f);
        world.playSound(base, Sound.BLOCK_STONE_PLACE, 2.0f, 0.5f);
        world.playSound(base, Sound.BLOCK_CHAIN_BREAK, 1.5f, 0.6f);
        if (player.isOnline()) {
            player.sendActionBar(Component.text("The stone holds... try again.", NamedTextColor.RED));
        }
        // the magic fizzles out
        if (circle != null) ModelDisplay.set(circle, 0, 0, 0, new Quaternionf().rotateY(tick * 0.05f), 0.01f, 1f, 0.01f, 8);
        if (runes != null) ModelDisplay.set(runes, 0, 0, 0, new Quaternionf().rotateY(-tick * 0.09f), 0.01f, 1f, 0.01f, 8);
    }

    private void failPhase() {
        int age = tick - failAt;
        float amp = Math.max(0f, 1f - age / 8f);
        float wob = (float) Math.sin(tick * 2.3) * 0.07f * amp;
        Transformation st = SwordStone.stuckTransform();
        ModelDisplay.set(stuckSword, st.getTranslation().x, st.getTranslation().y, st.getTranslation().z,
                new Quaternionf().rotateZ(SwordPose.DOWN_ROT + wob),
                SwordStone.SWORD_SCALE, SwordStone.SWORD_SCALE, SwordStone.SWORD_SCALE, 2);
        shakeStone(amp);
        for (Iterator<Ring> it = ringList.iterator(); it.hasNext(); ) {
            if (!it.next().tick()) it.remove();
        }
        if (age >= 10) abort(); // restores the stuck pose at the current progress, clears effects, frees the stone
    }

    // ------------------------------------------------------------------ phase 2: the heave
    private void rip() {
        ripped = true;

        float raise = raise(progress + 1);

        // Swap the persistent stuck sword for a temporary free-flying one (so a restart can never leave one in the
        // sky). It starts in EXACTLY the stuck pose (same billboard, same transform) so the swap is invisible.
        stuckSword.remove();
        interaction.remove();
        freeSword = ModelDisplay.spawn(stuckTip.clone().add(0, raise, 0), "excalibur", Display.Billboard.VERTICAL,
                SwordStone.stuckTransform());
        freeSword.setTeleportDuration(2);

        // the stone cracks: pieces shove outwards a touch and stay that way
        for (Piece p : pieces) {
            Vector3f t = new Vector3f(p.original.getTranslation()).add(
                    new Vector3f(p.outward).mul(0.12f)).add(0, 0.02f, 0);
            ModelDisplay.setTransform(p.display, new Transformation(t, p.original.getLeftRotation(),
                    p.original.getScale(), p.original.getRightRotation()), 4);
        }

        // the blade grinds free - the big light show waits until it is upright (see reveal())
        world.playSound(base, Sound.BLOCK_STONE_BREAK, 3f, 0.5f);
        world.playSound(base, Sound.ITEM_TRIDENT_RETURN, 2f, 0.8f);
        world.playSound(base, Sound.BLOCK_AMETHYST_CLUSTER_BREAK, 2.5f, 0.5f);
        world.playSound(base, Sound.ITEM_ARMOR_EQUIP_NETHERITE, 2f, 0.6f);
    }

    /** The sword is upright: lightning, pillar of light, rings, title. */
    private void reveal() {
        world.strikeLightningEffect(base);
        beam = ModelDisplay.spawn(base, "beam", Display.Billboard.FIXED);
        ModelDisplay.set(beam, 0, 24f, 0, new Quaternionf(), 0.3f, 48f, 0.3f, 0);
        ringList.add(new Ring(base.clone().add(0, 0.05, 0), 9f, 36, 10f));
        ringList.add(new Ring(base.clone().add(0, 0.05, 0), 6f, 30, 14f));
        if (circle != null) {
            float s = 5.5f * 1.2f;
            ModelDisplay.set(circle, 0, 0, 0, new Quaternionf().rotateY(tick * 0.05f), s, 1f, s, 2);
        }

        world.playSound(base, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 4f, 1.2f);
        world.playSound(base, Sound.ITEM_TRIDENT_THUNDER, 3f, 0.7f);
        world.playSound(base, Sound.BLOCK_BEACON_ACTIVATE, 3f, 1.5f);
        world.playSound(base, Sound.ENTITY_GENERIC_EXPLODE, 2f, 1.5f);

        player.showTitle(Title.title(
                Component.text("Excalibur", TextColor.color(0xFFD866)).decoration(TextDecoration.BOLD, true),
                Component.text("The sword of the once and future king.", NamedTextColor.GRAY),
                Title.Times.times(Duration.ofMillis(300), Duration.ofMillis(3000), Duration.ofMillis(1000))));
    }

    /**
     * The sword is dragged straight up out of the stone (blade still down), and only once its tip has cleared the
     * stone does it turn over, smoothly, from blade-down to blade-up. The display keeps its vertical billboard the
     * whole time, so nothing snaps; its pivot slides from "blade tip at the entity" to "sprite centre at the entity".
     */
    private void risePhase() {
        if (freeSword == null || !freeSword.isValid() || handedOver) return;
        int age = tick - RIP;
        float S = SwordStone.SWORD_SCALE;
        float tipBelow = SwordPose.tipBelowCenter(S);
        float tipSide = SwordPose.tipSide(S);

        float cy0 = (float) stuckTip.getY() + raise(progress + 1) + tipBelow;         // centre while stuck
        float cyClear = (float) base.getY() + SwordStone.TOP + 0.35f + tipBelow;           // tip just above the stone
        float cy1 = (float) base.getY() + 3.3f;                                            // hover height

        float cy;
        float flip;
        float after = Math.max(0, age - PULL);
        if (age <= PULL) {
            cy = cy0 + (cyClear - cy0) * ModelDisplay.easeInOut(age / (float) PULL);
            flip = 0f;
        } else {
            cy = cyClear + (cy1 - cyClear) * ModelDisplay.easeOutCubic(Math.min(1f, after / (FLIP + 10f)));
            flip = ModelDisplay.easeInOut(Math.min(1f, after / (float) FLIP));
        }
        if (tick > REVEAL + 6) cy += (float) Math.sin((tick - REVEAL) * 0.4) * 0.1f;

        // pivot offset fades out as the blade comes up; the entity moves so the centre stays on its path
        float tx = -tipSide * (1f - flip);
        float ty = tipBelow * (1f - flip);

        // spin only starts once the sword is upright, easing in
        float spinIn = ModelDisplay.easeInOut((tick - REVEAL + 4) / 12f);
        spin += (0.3f + 0.2f * Math.min(1f, (tick - REVEAL) / 20f)) * spinIn;

        float angle = SwordPose.DOWN_ROT - (float) Math.PI * flip;
        float sc = S * (1f - 0.2f * ModelDisplay.easeOutCubic(Math.min(1f, after / 28f)));

        // a little strain-tremble while it is being dragged out
        float tremble = age <= PULL ? (float) Math.sin(tick * 2.6) * 0.03f : 0f;

        freeSword.teleport(new Location(world, base.getX(), cy - ty, base.getZ()));
        ModelDisplay.set(freeSword, tx, ty, 0,
                new Quaternionf().rotateY(spin).rotateZ(angle + tremble), sc, sc, sc, 2);
    }

    // ------------------------------------------------------------------ visuals
    private ItemDisplay spawnCircle() {
        return ModelDisplay.spawn(base.clone().add(0, 0.03, 0),
                "magic_circle_" + (1 + ThreadLocalRandom.current().nextInt(5)), Display.Billboard.FIXED);
    }

    private void animateCircle() {
        if (circle != null && tick >= CIRCLE_AT && tick < COLLECT) {
            float s = 5.5f * ModelDisplay.easeOutCubic((tick - CIRCLE_AT) / 20f);
            if (tick >= REVEAL && tick - REVEAL < 4) s *= 1.2f;
            ModelDisplay.set(circle, 0, 0, 0, new Quaternionf().rotateY(tick * 0.05f), s, 1f, s, 2);
        }
        if (runes != null && tick >= RUNES_AT && tick < COLLECT) {
            float s = 4.4f * ModelDisplay.easeOutCubic((tick - RUNES_AT) / 20f);
            ModelDisplay.set(runes, 0, 0, 0, new Quaternionf().rotateY(-tick * 0.09f), s, 1f, s, 2);
        }
    }

    private void animateBeam() {
        int age = tick - REVEAL;
        if (age > 26) {
            ModelDisplay.remove(beam);
            beam = null;
            return;
        }
        float w;
        if (age < 3) w = BEAM_W * 0.3f + BEAM_W * (age / 3f);
        else if (age < 18) w = BEAM_W * 1.3f * 0.7f + (float) Math.sin(age * 1.3) * 0.15f;
        else w = Math.max(0.01f, BEAM_W * 0.9f * (1f - (age - 18) / 8f));
        ModelDisplay.set(beam, 0, 24f, 0, new Quaternionf().rotateY(age * 0.35f), w, 48f, w, 2);
    }

    // ------------------------------------------------------------------ phase 3: it chooses you
    private void handOver() {
        handedOver = true;
        BY_PLAYER.remove(player.getUniqueId(), this); // free the player right as the sword flies to them
        if (player.isOnline() && !player.isDead() && player.getWorld().equals(world)) {
            CollectAnimation.play(plugin, player, freeSword, this::giveSword, spin);
        } else {
            ModelDisplay.remove(freeSword);
            giveSword();
        }
        // let the circle fade out
        if (circle != null) ModelDisplay.set(circle, 0, 0, 0, new Quaternionf().rotateY(tick * 0.05f), 0.01f, 1f, 0.01f, 10);
        if (runes != null) ModelDisplay.set(runes, 0, 0, 0, new Quaternionf().rotateY(-tick * 0.09f), 0.01f, 1f, 0.01f, 10);
        Bukkit.getScheduler().runTaskLater(plugin, this::cleanup, 14L);
        if (!isCancelled()) cancel();
    }

    private void giveSword() {
        if (given) return;
        given = true;
        var item = ExcaliburItem.create();
        if (player.isOnline() && !player.isDead()) {
            Map<Integer, org.bukkit.inventory.ItemStack> left = player.getInventory().addItem(item);
            left.values().forEach(i -> player.getWorld().dropItem(player.getLocation(), i));
        } else {
            world.dropItem(base.clone().add(0, 1, 0), item);
        }
    }

    // ------------------------------------------------------------------ cleanup
    /** Cancelled before the sword came free: put everything back exactly as it was. */
    private void abort() {
        if (!isCancelled()) cancel();
        restoreStatic();
        cleanup();
    }

    private void cleanup() {
        if (!isCancelled()) cancel();
        BY_STONE.remove(stoneId, this);
        BY_PLAYER.remove(player.getUniqueId(), this);
        ModelDisplay.remove(circle);
        ModelDisplay.remove(runes);
        ModelDisplay.remove(beam);
        ringList.forEach(Ring::kill);
        ringList.clear();
        if (!handedOver) ModelDisplay.remove(freeSword);
    }
}
