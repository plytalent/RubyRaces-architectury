package ruby.ruby_races.station;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import ruby.ruby_races.compat.Compat;

import java.util.List;

/**
 * One per-player crafting station (Alchemy, Cookery, Armory). Replaces the BaseGuiInterface /
 * GuiManager / GuiStateManager / SharedGuiHandler stack: the state lives in the station, the menu
 * is rebuilt from it whenever it opens, and sub-menus call back into it.
 */
public abstract class Station {
    public final String type;
    /** Number of independent recipe rows (each row has its own container/effect/duration state). */
    public final int rows;

    protected Station(String type, int rows) { this.type = type; this.rows = rows; }

    public abstract Component title();
    public abstract Item keyItem();
    public abstract String keyName();

    /** Rows shown in the chest menu (Armory shows 3 but only uses the first). */
    public int guiRows() { return rows; }

    /** Draw buttons and result previews. */
    public abstract void layout(ServerPlayer p, Container box);

    /** Handle a click on (row, column). May open a sub-menu. */
    public abstract void click(ServerPlayer p, int row, int col);

    /** The item this row produces; also what is mirrored to the hotbar. Never null. */
    public abstract ItemStack result(ServerPlayer p, int row);

    // ---- helpers ----------------------------------------------------------------------------

    protected static ItemStack pane() {
        return Compat.icon(Items.BLACK_STAINED_GLASS_PANE, Component.literal(" "), List.of());
    }

    protected static void fillPanes(Container box) {
        for (int i = 0; i < box.getContainerSize(); i++) box.setItem(i, pane());
    }

    protected static ItemStack button(Item item, String name, String... lore) {
        return Compat.icon(item, Component.literal(name),
                java.util.Arrays.stream(lore).<Component>map(Component::literal).toList());
    }

    /** Mark an item as station output: lets the hotbar sync recognise and refresh it safely. */
    protected static ItemStack synced(ItemStack s) {
        Compat.tag(s, "ruby_synced", 1);
        return s;
    }
}
