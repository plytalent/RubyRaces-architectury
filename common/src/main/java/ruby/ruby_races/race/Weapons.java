package ruby.ruby_races.race;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Weapon classes used by the race damage tables. Lists match the plugin's Material checks. */
public final class Weapons {
    private Weapons() {}

    /** wood/stone/iron/gold/diamond, plus netherite when asked (Celestial counted it; Dragon/Oven did not). */
    public static boolean isSword(ItemStack s, boolean includeNetherite) {
        return s.is(Items.WOODEN_SWORD) || s.is(Items.STONE_SWORD) || s.is(Items.IRON_SWORD)
                || s.is(Items.GOLDEN_SWORD) || s.is(Items.DIAMOND_SWORD)
                || (includeNetherite && s.is(Items.NETHERITE_SWORD));
    }

    public static boolean isTrident(ItemStack s) { return s.is(Items.TRIDENT); }
}
