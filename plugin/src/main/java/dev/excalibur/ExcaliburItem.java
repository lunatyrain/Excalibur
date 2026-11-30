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
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.List;

public final class ExcaliburItem {
    private static final NamespacedKey TAG = NamespacedKey.fromString("excalibur:is_excalibur");

    private ExcaliburItem() {}

    private static Component line(String s, TextColor c) {
        return Component.text(s, c).decoration(TextDecoration.ITALIC, false);
    }

    public static ItemStack create() {
        ItemStack item = new ItemStack(Material.NETHERITE_SWORD);
        ItemMeta m = item.getItemMeta();

        m.setItemModel(NamespacedKey.fromString("excalibur:excalibur")); // -> our longsword texture/model
        m.displayName(Component.text("Excalibur", TextColor.color(0xFFD866))
                .decoration(TextDecoration.BOLD, true).decoration(TextDecoration.ITALIC, false));
        m.lore(List.of(
                line("The sword of the once and future king.", NamedTextColor.GRAY),
                Component.empty(),
                line("Right Click  \u2736 Divine Judgement", TextColor.color(0xFFD866)),
                line("  A holy blade falls from the heavens.", NamedTextColor.DARK_GRAY),
                line("Left Click (air)  \u2736 Holy Slash", TextColor.color(0xFFD866)),
                line("  Launch a crescent wave of light.", NamedTextColor.DARK_GRAY),
                line("Shift + Right Click  \u2736 Avalon Sanctuary", TextColor.color(0xFFD866)),
                line("  A sacred circle heals allies, burns undead.", NamedTextColor.DARK_GRAY)
        ));
        m.setUnbreakable(true);
        m.addItemFlags(ItemFlag.HIDE_UNBREAKABLE);
        m.setEnchantmentGlintOverride(true);

        // Replacing the default modifiers, so we set both damage and speed (vanilla netherite: +7 / -2.4).
        m.addAttributeModifier(Attribute.ATTACK_DAMAGE, new AttributeModifier(
                NamespacedKey.minecraft("base_attack_damage"), 11.0,
                AttributeModifier.Operation.ADD_NUMBER, EquipmentSlotGroup.MAINHAND));
        m.addAttributeModifier(Attribute.ATTACK_SPEED, new AttributeModifier(
                NamespacedKey.minecraft("base_attack_speed"), -2.2,
                AttributeModifier.Operation.ADD_NUMBER, EquipmentSlotGroup.MAINHAND));

        m.getPersistentDataContainer().set(TAG, PersistentDataType.BYTE, (byte) 1);
        item.setItemMeta(m);
        return item;
    }

    public static boolean is(ItemStack item) {
        if (item == null || item.getType() != Material.NETHERITE_SWORD || !item.hasItemMeta()) return false;
        return item.getItemMeta().getPersistentDataContainer().has(TAG, PersistentDataType.BYTE);
    }
}
