package ruby.ruby_races.station;

import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import ruby.ruby_races.compat.Compat;
import ruby.ruby_races.gui.PagedPicker;
import ruby.ruby_races.gui.StationGui;
import ruby.ruby_races.util.ItemsUtil;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static ruby.ruby_races.RubyRaces.ironsSpellIntergation;

/**
 * Port of ArmoryGUI. The plugin's buttons never matched the handler's names, so none of them worked;
 * this implements the evident intent: pick a tool/weapon and any enchantments (at their maximum level)
 * and get a "Crystal Weapon". Not ported: "Apply Effect On Hit", which needed the separate
 * RubyCustomEnchantment plugin.
 * Columns: 0 weapon, 1 enchantments, 3 result.
 */
public final class Armory extends Station {
    private static Item[] WEAPONS = {
            Items.NETHERITE_PICKAXE, Items.DIAMOND_PICKAXE, Items.WOODEN_PICKAXE, Items.GOLDEN_PICKAXE, Items.STONE_PICKAXE, Items.IRON_PICKAXE,
            Items.NETHERITE_SHOVEL, Items.DIAMOND_SHOVEL, Items.WOODEN_SHOVEL, Items.GOLDEN_SHOVEL, Items.STONE_SHOVEL, Items.IRON_SHOVEL,
            Items.NETHERITE_SWORD, Items.DIAMOND_SWORD, Items.WOODEN_SWORD, Items.GOLDEN_SWORD, Items.STONE_SWORD, Items.IRON_SWORD,
            Items.NETHERITE_AXE, Items.DIAMOND_AXE, Items.WOODEN_AXE, Items.GOLDEN_AXE, Items.STONE_AXE, Items.IRON_AXE,
            Items.NETHERITE_HOE, Items.DIAMOND_HOE, Items.WOODEN_HOE, Items.GOLDEN_HOE, Items.STONE_HOE, Items.IRON_HOE
    };

    private Item weapon = Items.WOODEN_SWORD;
    private final Set<String> enchants = new HashSet<>();

    public Armory() {
        super("armory", 1);
        if(ironsSpellIntergation){
            Item staff = ItemsUtil.createItem("irons_spellbooks:artificer_cane").getItem();
            if (staff != Items.AIR && !Arrays.asList(WEAPONS).contains(staff)) {
                Item[] extended = Arrays.copyOf(WEAPONS, WEAPONS.length + 1);
                extended[WEAPONS.length] = staff;
                WEAPONS = extended;
            }
        }
    }

    @Override public Component title() { return Component.literal("Armory"); }
    @Override public Item keyItem() { return Items.ANVIL; }
    @Override public String keyName() { return "Open Armory UI"; }
    @Override public int guiRows() { return 3; }

    @Override
    public void layout(ServerPlayer p, Container box) {
        fillPanes(box);
        box.setItem(0, button(Items.NETHERITE_SWORD, "Weapon Selection", "Now: " + weapon.getDescriptionId()));
        box.setItem(1, button(Items.ENCHANTED_BOOK, "Enchantments Selection", enchants.size() + " selected (max level)"));
        box.setItem(3, result(p, 0));
    }

    @Override
    public void click(ServerPlayer p, int row, int col) {
        if (col == 0) {
            PagedPicker.open(p, Component.literal("Tools"), WEAPONS.length,
                    i -> Compat.named(new ItemStack(WEAPONS[i]), Component.literal(WEAPONS[i].getDescriptionId())),
                    0, (pl, i, pg) -> { weapon = WEAPONS[i]; StationGui.open(pl, this); },
                    pl -> StationGui.open(pl, this));
        } else if (col == 1) {
            openEnchantPicker(p, 0);
        }
    }

    private void openEnchantPicker(ServerPlayer p, int page) {
        List<Holder<Enchantment>> all = Compat.enchantments(p);
        PagedPicker.open(p, Component.literal("Enchantments"), all.size(), i -> {
            Holder<Enchantment> e = all.get(i);
            boolean on = enchants.contains(Compat.shortName(e));
            ItemStack icon = new ItemStack(on ? Items.ENCHANTED_BOOK : Items.BOOK);
            Compat.named(icon, Component.literal(Compat.shortName(e).replace('_', ' ').toUpperCase())
                    .withStyle(on ? ChatFormatting.GREEN : ChatFormatting.GRAY));
            return icon;
        }, page, (pl, i, pg) -> {
            String name = Compat.shortName(all.get(i));
            if (!enchants.remove(name)) enchants.add(name);
            openEnchantPicker(pl, pg); // stay on the same page so several can be toggled
        }, pl -> StationGui.open(pl, this));
    }

    @Override
    public ItemStack result(ServerPlayer p, int row) {
        ItemStack out = new ItemStack(weapon);
        for (Holder<Enchantment> e : Compat.enchantments(p)) {
            if (enchants.contains(Compat.shortName(e))) Compat.enchantMax(out, e);
        }

        Compat.named(out, Component.literal("Crystal Weapon").withStyle(ChatFormatting.LIGHT_PURPLE));
        return synced(out);
    }
}
