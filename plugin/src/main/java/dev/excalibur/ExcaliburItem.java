package dev.excalibur;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

import java.util.ArrayList;
import java.util.List;

public final class ExcaliburItem {
    private static final NamespacedKey TAG = NamespacedKey.fromString("excalibur:is_excalibur");

    private static final TextColor GOLD = TextColor.color(0xFFD866);
    private static ExcaliburPlugin plugin;

    private ExcaliburItem() {}

    static void init(ExcaliburPlugin p) { plugin = p; }

    private static FileConfiguration cfg() {
        return plugin != null ? plugin.getConfig() : new YamlConfiguration(); // empty config -> defaults below
    }

    private static String num(double d) {
        return d == Math.floor(d) ? String.valueOf((long) d) : String.format("%.1f", d);
    }

    private static String hearts(double hp) { return num(hp / 2.0) + " \u2665"; }

    /** "Label  value" with a gold label and white value, like the Railgun's stat lines. */
    private static Component stat(String label, String value) {
        return Component.text(label + "  ", GOLD).decoration(TextDecoration.ITALIC, false)
                .append(Component.text(value, NamedTextColor.WHITE));
    }

    /** Ability name on top, its keybind underneath. */
    private static void header(List<Component> l, String keys, String name) {
        l.add(Component.text("\u2726 " + name + " \u2726", GOLD).decoration(TextDecoration.ITALIC, false));
        l.add(line(keys, NamedTextColor.WHITE));
    }

    private static List<Component> buildLore() {
        FileConfiguration c = cfg();
        List<Component> l = new ArrayList<>();

        header(l, "Right Click", "Divine Judgement");
        l.add(line("  A holy blade falls from the heavens", NamedTextColor.GRAY));
        l.add(line("  and a pillar of light erupts.", NamedTextColor.GRAY));
        l.add(stat("Damage", hearts(c.getDouble("divine-judgement.damage", 40.0))));
        l.add(stat("Range", num(c.getDouble("divine-judgement.range", 32)) + " blocks"));
        l.add(stat("Radius", num(c.getDouble("divine-judgement.radius", 4.5)) + " blocks"));
        l.add(stat("Impact", "Pillar of Light"));
        l.add(stat("Cooldown", num(c.getDouble("divine-judgement.cooldown", 25)) + "s"));
        l.add(Component.empty());

        header(l, "Crouch + Right Click", "Avalon Sanctuary");
        l.add(line("  A sacred circle follows you,", NamedTextColor.GRAY));
        l.add(line("  mending your wounds.", NamedTextColor.GRAY));
        l.add(stat("Healing", hearts(c.getDouble("avalon-sanctuary.heal-per-second", 2.0)) + " / sec"));
        l.add(stat("Duration", num(c.getDouble("avalon-sanctuary.duration", 8)) + "s"));
        l.add(stat("Cooldown", num(c.getDouble("avalon-sanctuary.cooldown", 40)) + "s"));
        l.add(Component.empty());

        l.add(line("\"The sword of the once and future king.\"", GOLD));
        return l;
    }

    private static Component line(String s, TextColor c) {
        return Component.text(s, c).decoration(TextDecoration.ITALIC, false);
    }

    public static ItemStack create() {
        ItemStack item = new ItemStack(Material.NETHERITE_SWORD);
        ItemMeta m = item.getItemMeta();

        m.setItemModel(NamespacedKey.fromString("excalibur:excalibur")); // -> our longsword texture/model
        m.displayName(Component.text("Excalibur", TextColor.color(0xFFD866))
                .decoration(TextDecoration.BOLD, true).decoration(TextDecoration.ITALIC, false));
        m.lore(buildLore());
        m.setUnbreakable(true);
        m.setEnchantmentGlintOverride(true);

        // Same stats as a vanilla netherite sword: +7 attack damage (8 total with the base 1) and -2.4 attack speed.
        m.addAttributeModifier(Attribute.ATTACK_DAMAGE, new AttributeModifier(
                NamespacedKey.minecraft("base_attack_damage"), 7.0,
                AttributeModifier.Operation.ADD_NUMBER, EquipmentSlotGroup.MAINHAND));
        m.addAttributeModifier(Attribute.ATTACK_SPEED, new AttributeModifier(
                NamespacedKey.minecraft("base_attack_speed"), -2.4,
                AttributeModifier.Operation.ADD_NUMBER, EquipmentSlotGroup.MAINHAND));

        m.getPersistentDataContainer().set(TAG, PersistentDataType.BYTE, (byte) 1);
        item.setItemMeta(m);
        return item;
    }

    /** Rebuilds the lore from the current config. @return true if the lore changed. */
    public static boolean refresh(ItemStack item) {
        if (!is(item)) return false;
        ItemMeta m = item.getItemMeta();
        List<Component> now = buildLore();
        if (now.equals(m.lore())) return false;
        m.lore(now);
        item.setItemMeta(m);
        return true;
    }

    /** Brings every Excalibur in the player's inventory (armor and offhand included) up to date with the config. */
    public static void refreshInventory(Player p) {
        PlayerInventory inv = p.getInventory();
        ItemStack[] contents = inv.getContents();
        for (int i = 0; i < contents.length; i++) {
            ItemStack it = contents[i];
            if (it != null && refresh(it)) inv.setItem(i, it);
        }
    }

    public static boolean is(ItemStack item) {
        if (item == null || item.getType() != Material.NETHERITE_SWORD || !item.hasItemMeta()) return false;
        return item.getItemMeta().getPersistentDataContainer().has(TAG, PersistentDataType.BYTE);
    }
}
