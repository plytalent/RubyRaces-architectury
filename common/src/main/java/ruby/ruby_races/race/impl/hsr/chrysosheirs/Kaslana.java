package ruby.ruby_races.race.impl.hsr.chrysosheirs;

import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.Unbreakable;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import ruby.ruby_races.race.PlayerData;
import ruby.ruby_races.race.RaceStats;
import ruby.ruby_races.race.impl.DamageDealRace;

import java.util.List;

public class Kaslana extends DamageDealRace {
    public Kaslana(String id, String name, RaceStats stats, double damageDeal) {
        super(id, name, stats, damageDeal);
    }

    @Override
    public void onTickEnd(ServerPlayer p, PlayerData d) {
        Inventory playerInventory = p.getInventory();
        ItemStack itemFirstSlot = playerInventory.getItem(0);
        if (itemFirstSlot == ItemStack.EMPTY){
            ItemStack madeDawnbringer  = new ItemStack(Items.IRON_SWORD);
            madeDawnbringer.set(
                    DataComponents.LORE,
                    new ItemLore(List.of(
                            Component.literal("A rare treasure")
                                    .withStyle(ChatFormatting.GRAY),
                            Component.literal("Created by Ruby")
                                    .withStyle(ChatFormatting.AQUA, ChatFormatting.ITALIC)
                    ))
            );
            double cycleLv = ((double)p.experienceLevel)/4d;
            madeDawnbringer.enchant((Holder<Enchantment>) Enchantments.VANISHING_CURSE, 0);
            madeDawnbringer.enchant((Holder<Enchantment>) Enchantments.BINDING_CURSE, 0);
            if (cycleLv > 0.5) {
                madeDawnbringer.enchant((Holder<Enchantment>) Enchantments.SHARPNESS, (int) Math.floor(cycleLv));
            }
            if (cycleLv > 2) {
                madeDawnbringer.enchant((Holder<Enchantment>) Enchantments.FIRE_ASPECT, 0);
            }
            madeDawnbringer.set(DataComponents.UNBREAKABLE, new Unbreakable(true));
            playerInventory.setItem(0, madeDawnbringer);
        }
        super.onTickEnd(p, d);
    }
}
