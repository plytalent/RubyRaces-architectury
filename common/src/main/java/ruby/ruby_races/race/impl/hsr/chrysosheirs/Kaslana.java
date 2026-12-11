package ruby.ruby_races.race.impl.hsr.chrysosheirs;

import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.ItemLike;
import ruby.ruby_races.race.PlayerData;
import ruby.ruby_races.race.RaceStats;
import ruby.ruby_races.race.impl.DamageDealRace;

import java.util.List;
import java.util.Objects;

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
            madeDawnbringer.enchant((Holder<Enchantment>) Enchantments.VANISHING_CURSE, 0);
            madeDawnbringer.enchant((Holder<Enchantment>) Enchantments.BINDING_CURSE, 0);
            madeDawnbringer.enchant((Holder<Enchantment>) Enchantments.SHARPNESS, 1);
        }
        super.onTickEnd(p, d);
    }
}
