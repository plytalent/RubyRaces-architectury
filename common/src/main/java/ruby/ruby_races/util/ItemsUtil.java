package ruby.ruby_races.util;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public class ItemsUtil {
    public static ItemStack createItem(String itemId) {
        ResourceLocation id = ResourceLocation.parse(itemId);

        Item item = BuiltInRegistries.ITEM.get(id);

        if (item == null || item == net.minecraft.world.item.Items.AIR) {
            return ItemStack.EMPTY;
        }

        return new ItemStack(item);
    }
}
