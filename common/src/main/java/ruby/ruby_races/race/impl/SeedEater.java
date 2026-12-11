package ruby.ruby_races.race.impl;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import ruby.ruby_races.compat.Compat;
import ruby.ruby_races.race.PlayerData;
import ruby.ruby_races.race.Race;
import ruby.ruby_races.race.RaceStats;

import java.util.Set;

/**
 * Bird and Parrot: right-click seeds to eat one for +0.25 saturation.
 * In the plugin this used player.getActiveItem() (the item currently being used), which is never
 * a seed, so it never ran. Implemented as the code clearly intended.
 */
public final class SeedEater extends Race {
    private static final Set<Item> SEEDS =
            Set.of(Items.BEETROOT_SEEDS, Items.PUMPKIN_SEEDS, Items.MELON_SEEDS, Items.WHEAT_SEEDS);

    public SeedEater(String id, String name, RaceStats stats) { super(id, name, stats); }

    @Override
    public boolean onUseItem(ServerPlayer p, PlayerData d, ItemStack stack) {
        if (!SEEDS.contains(stack.getItem())) return false;
        if (!p.getAbilities().instabuild) stack.shrink(1);
        Compat.addSaturation(p, 0.25f);
        return true;
    }
}
