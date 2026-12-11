package ruby.ruby_races.race.impl;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import ruby.ruby_races.compat.Compat;
import ruby.ruby_races.race.PlayerData;
import ruby.ruby_races.race.Race;
import ruby.ruby_races.race.RaceStats;

/**
 * Elytrian: a "fake" glider. Space in mid-air starts a vanilla glide with no item on the player at all
 * (see Movement.glide and LivingEntityMixin). Nothing is equipped, nothing is given.
 * The only item code left deletes the "Elytrian Wings" elytra that an earlier build put in the chest slot.
 */
public final class Elytrian extends Race {
    public Elytrian(String id, String name, RaceStats stats) { super(id, name, stats); this.requiresCompanion=true; }

    @Override public void onRespawn(ServerPlayer p, PlayerData d) { removeLeftoverWings(p); }

    /** Deletes any elytra tagged ruby_glider (chest slot and inventory). Safe to call for any player. */
    public static void removeLeftoverWings(ServerPlayer p) {
        if (Compat.isGlider(Compat.chest(p))) Compat.setChest(p, ItemStack.EMPTY);
        Inventory inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            if (Compat.isGlider(inv.getItem(i))) inv.setItem(i, ItemStack.EMPTY);
        }
    }
}
